import AppKit
import Observation

/// Orchestrates detection → AI request → replacement, and reports state to the UI.
@Observable
final class TransformEngine {
    enum Status: Equatable {
        case needsPermission
        case tapUnavailable      // trusted, but macOS refused the event tap (stale grant) → relaunch
        case paused
        case needsProvider
        case ready

        var title: String {
            switch self {
            case .needsPermission: "Accessibility access needed"
            case .tapUnavailable: "Relaunch to finish setup"
            case .paused: "Paused"
            case .needsProvider: "Add an AI provider"
            case .ready: "Active in every app"
            }
        }
    }

    private(set) var status: Status = .needsPermission
    /// Title of the transform in flight, nil when idle.
    private(set) var workingTitle: String?
    var isBusy: Bool { workingTitle != nil }

    /// The last app the user was in other than TypeShift — target for menu bar actions.
    @ObservationIgnored var lastExternalApp: NSRunningApplication?
    /// Opens TypeShift at a section (wired by AppModel).
    @ObservationIgnored var openApp: ((AppSection) -> Void)?

    @ObservationIgnored private let settings: SettingsStore
    @ObservationIgnored private let library: CommandLibrary
    @ObservationIgnored private let history: ActivityStore
    @ObservationIgnored private let log: DiagnosticsLog
    @ObservationIgnored private let permission: AccessibilityPermission
    @ObservationIgnored let hud = HUDController()
    @ObservationIgnored private let service = TransformService()
    @ObservationIgnored private let tap = KeyEventTap()
    @ObservationIgnored private let hotKey = GlobalHotKey()
    @ObservationIgnored private lazy var replacer = TextReplacer(log: log)
    @ObservationIgnored private var keyGeneration = 0
    @ObservationIgnored private var currentTask: Task<Void, Never>?
    @ObservationIgnored private var undoStack: [UndoRecord] = []
    @ObservationIgnored private var manualAXPIDs: Set<pid_t> = []
    @ObservationIgnored private var hotKeyRegistered = false

    private struct UndoRecord {
        let element: AXElement
        let pid: pid_t
        let original: String
        let result: String
    }

    init(settings: SettingsStore, library: CommandLibrary, history: ActivityStore, log: DiagnosticsLog, permission: AccessibilityPermission) {
        self.settings = settings
        self.library = library
        self.history = history
        self.log = log
        self.permission = permission
        tap.onKeyDown = { [weak self] in self?.handle($0) }
        hotKey.onPress = { [weak self] in self?.transformSelection(commandID: nil, source: .hotkey) }
        hud.model.onUndo = { [weak self] in self?.undoLast() }
        hud.model.onCancel = { [weak self] in self?.cancel() }
    }

    // MARK: Lifecycle

    func start() {
        permission.onChange = { [weak self] trusted in
            self?.log.info(trusted ? "Accessibility granted" : "Accessibility revoked")
            self?.reconcile()
        }
        permission.startMonitoring()
        reconcile()
    }

    /// Brings tap/hotkey/status in line with permission + settings. Safe to call any time.
    func reconcile() {
        if !permission.isTrusted {
            if tap.isRunning { tap.stop() }
            status = .needsPermission
        } else if !settings.engineEnabled {
            if tap.isRunning { tap.stop() }
            status = .paused
        } else {
            if !tap.isRunning {
                if tap.start() {
                    log.info("Key listener started")
                } else {
                    log.error("macOS refused the key listener although access is granted — relaunch required")
                    status = .tapUnavailable
                    updateHotKey()
                    return
                }
            }
            status = settings.isProviderReady ? .ready : .needsProvider
        }
        updateHotKey()
    }

    private func updateHotKey() {
        let want = settings.hotkeyEnabled && permission.isTrusted && settings.engineEnabled
        if want && !hotKeyRegistered {
            hotKeyRegistered = hotKey.register()
            log.info(hotKeyRegistered ? "Shortcut \(GlobalHotKey.displayString) registered" : "Shortcut \(GlobalHotKey.displayString) unavailable (used by another app?)")
        } else if !want && hotKeyRegistered {
            hotKey.unregister()
            hotKeyRegistered = false
        }
    }

    func cancel() {
        guard let task = currentTask else { return }
        task.cancel()
        currentTask = nil
        workingTitle = nil
        hud.show(.info(message: "Cancelled", symbol: "xmark.circle"), autoHideAfter: 1.2)
        log.info("Transform cancelled")
    }

    // MARK: Typed triggers

    private func handle(_ event: KeyEventTap.KeyEvent) {
        guard !event.isSynthetic else { return }
        if isBusy {
            if event.keyCode == 53 { cancel() }   // Esc
            return
        }
        if event.flags.contains(.maskCommand) || event.flags.contains(.maskControl) { return }
        keyGeneration &+= 1
        let generation = keyGeneration
        // Check once typing pauses — the target app also needs a moment to update its value.
        Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(140))
            guard let self, generation == self.keyGeneration else { return }
            self.checkFocusedField()
        }
    }

    private func checkFocusedField() {
        guard status == .ready || status == .needsProvider, !isBusy else { return }
        guard let app = NSWorkspace.shared.frontmostApplication, isEligible(app) else { return }
        enableManualAccessibility(app.processIdentifier)
        guard let element = AXElement.focusedElement(pid: app.processIdentifier), !element.isSecure,
              let snapshot = TextSnapshot.read(element),
              let match = library.parser.match(in: snapshot.text, scope: settings.triggerScope)
        else { return }

        let replaceRange = snapshot.absolute(match.replaceRange)
        let anchor = caretRect(element, end: replaceRange.location + replaceRange.length)
        switch match.action {
        case .undo:
            log.info("?undo in \(app.localizedName ?? "app")")
            performTypedUndo(match: match, snapshot: snapshot, pid: app.processIdentifier, anchor: anchor)
        case .transform(let request):
            log.info("\(request.title) in \(app.localizedName ?? "app") — \(match.body.count) chars")
            let target = ReplaceTarget(element: element, pid: app.processIdentifier, range: replaceRange,
                                       expected: match.replacedText, isSelection: false, clipboardOnly: false)
            run(request, body: match.body, target: target, app: app, source: .typed, anchor: anchor)
        }
    }

    private func isEligible(_ app: NSRunningApplication) -> Bool {
        if app.processIdentifier == ProcessInfo.processInfo.processIdentifier { return false }
        if let id = app.bundleIdentifier, settings.excludedBundleIDs.contains(id) { return false }
        return true
    }

    private func enableManualAccessibility(_ pid: pid_t) {
        guard !manualAXPIDs.contains(pid) else { return }
        manualAXPIDs.insert(pid)
        AXElement.enableManualAccessibility(pid: pid)
    }

    private func caretRect(_ el: AXElement, end: Int) -> CGRect? {
        if end > 0, let r = el.bounds(for: CFRange(location: end - 1, length: 1)), r.width >= 0, r.height > 0 { return r }
        return el.frame.map { CGRect(x: $0.minX + 12, y: $0.maxY - 4, width: 1, height: 1) }
    }

    // MARK: Selection / whole-field (hotkey + menu bar)

    /// Transforms the selection (or whole field) in the frontmost app. With no command, uses a
    /// trigger found at the end of the text, else the default command.
    func transformSelection(commandID: String?, source: ActivityItem.Source) {
        guard !isBusy else { return }
        guard permission.isTrusted else {
            hud.show(.failure(message: "TypeShift needs Accessibility access", actionTitle: "Open"), autoHideAfter: 4)
            hud.model.onAction = { [weak self] in self?.openApp?(.home) }
            return
        }
        let app = source == .menu ? lastExternalApp : NSWorkspace.shared.frontmostApplication
        guard let app, isEligible(app) else {
            hud.show(.info(message: "Click into some text first", symbol: "cursorarrow.click"), autoHideAfter: 2)
            return
        }
        let pid = app.processIdentifier
        Task { [weak self] in
            guard let self else { return }
            if source == .menu {
                app.activate()
                try? await Task.sleep(for: .milliseconds(260))
            }
            self.enableManualAccessibility(pid)
            guard let captured = await self.captureSelection(pid: pid) else {
                self.hud.show(.info(message: "Select some text first", symbol: "text.cursor"), autoHideAfter: 2)
                return
            }
            let (text, target, anchor) = captured
            var request: TransformRequest
            var body = text
            if let id = commandID, let command = self.library.command(id: id) {
                request = TransformRequest(commandID: command.id, title: command.title, symbol: command.symbol, instruction: command.instruction)
            } else if let match = self.library.parser.match(in: text, scope: .field), case .transform(let r) = match.action {
                request = r
                body = match.body
            } else {
                let c = self.library.defaultCommand
                request = TransformRequest(commandID: c.id, title: c.title, symbol: c.symbol, instruction: c.instruction)
            }
            self.run(request, body: body, target: target, app: app, source: source, anchor: anchor)
        }
    }

    private func captureSelection(pid: pid_t) async -> (String, ReplaceTarget, CGRect?)? {
        let el = AXElement.focusedElement(pid: pid)
        if let el, !el.isSecure {
            if let sel = el.selectedRange, sel.length > 0,
               let text = el.selectedText ?? el.string(in: sel), !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                let target = ReplaceTarget(element: el, pid: pid, range: sel, expected: text, isSelection: true, clipboardOnly: false)
                return (text, target, el.bounds(for: sel))
            }
            if let value = el.value, !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                let range = CFRange(location: 0, length: (value as NSString).length)
                let target = ReplaceTarget(element: el, pid: pid, range: range, expected: value, isSelection: false, clipboardOnly: false)
                return (value, target, caretRect(el, end: range.length))
            }
            if el.isSecure { return nil }
        }
        // Last resort (browsers/web views that expose no text): copy the selection; if nothing is
        // selected and we're in an editable field, select the field's contents and copy that.
        var copied = await Clipboard.copySelection()
        if copied?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true, el?.isEditableText == true {
            SyntheticInput.selectAll()
            try? await Task.sleep(for: .milliseconds(80))
            copied = await Clipboard.copySelection()
        }
        guard let copied, !copied.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        let target = ReplaceTarget(element: el, pid: pid, range: CFRange(), expected: copied, isSelection: true, clipboardOnly: true)
        return (copied, target, el?.frame.map { CGRect(x: $0.minX + 12, y: $0.minY + 12, width: 1, height: 1) })
    }

    // MARK: Core

    private func run(_ request: TransformRequest, body: String, target: ReplaceTarget, app: NSRunningApplication, source: ActivityItem.Source, anchor: CGRect?) {
        let config = settings.activeConfig
        if let missing = config.missingRequirement {
            hud.model.onAction = { [weak self] in self?.openApp?(.providers) }
            hud.show(.failure(message: missing, actionTitle: "Set Up"), anchor: anchor, autoHideAfter: 5)
            log.warning("Provider not ready: \(missing)")
            return
        }

        workingTitle = request.title
        if settings.showsHUD {
            hud.show(.working(title: request.title, symbol: request.symbol), anchor: anchor)
        }
        let clock = ContinuousClock()
        let started = clock.now
        let appName = app.localizedName

        currentTask = Task { [weak self] in
            guard let self else { return }
            do {
                let result = try await self.service.run(request, text: body, config: config)
                try Task.checkCancellation()
                let ms = Self.milliseconds(clock.now - started)
                let outcome = await self.replacer.replace(target, with: result)
                self.workingTitle = nil
                self.currentTask = nil
                var item = ActivityItem(commandID: request.commandID, commandTitle: request.title, symbol: request.symbol,
                                        appName: appName, source: source, original: body, result: result, durationMs: ms)
                switch outcome {
                case .replaced(let method):
                    self.log.info("Replaced via \(method) in \(ms) ms")
                    if let el = target.element {
                        self.undoStack.append(UndoRecord(element: el, pid: target.pid, original: target.expected, result: result))
                        if self.undoStack.count > 20 { self.undoStack.removeFirst() }
                    }
                    self.feedbackSuccess(title: request.title, canUndo: target.element != nil && !target.clipboardOnly)
                case .stale:
                    Clipboard.copy(result)
                    item.errorMessage = "Text changed — result copied"
                    self.hud.show(.info(message: "Text changed while thinking — result copied", symbol: "doc.on.clipboard"), autoHideAfter: 3.5)
                case .failed:
                    Clipboard.copy(result)
                    item.errorMessage = "Couldn't insert — result copied"
                    self.hud.show(.failure(message: "Couldn't insert here — result copied, press ⌘V", actionTitle: nil), autoHideAfter: 4)
                    self.log.error("All replacement strategies failed")
                }
                self.history.add(item)
            } catch is CancellationError {
                return
            } catch {
                if Task.isCancelled { return }   // cancel() already updated the UI
                self.workingTitle = nil
                self.currentTask = nil
                let providerError = error as? ProviderError
                let message = providerError?.shortDescription ?? error.localizedDescription
                self.log.error("Request failed: \(providerError?.errorDescription ?? error.localizedDescription)")
                self.history.add(ActivityItem(commandID: request.commandID, commandTitle: request.title, symbol: request.symbol,
                                              appName: appName, source: source, original: body, result: nil, errorMessage: message))
                if case .unauthorized = providerError {
                    self.hud.model.onAction = { [weak self] in self?.openApp?(.providers) }
                    self.hud.show(.failure(message: message, actionTitle: "Fix"), autoHideAfter: 5)
                } else {
                    self.hud.show(.failure(message: message, actionTitle: nil), autoHideAfter: 4)
                }
                if self.settings.playsSounds { NSSound(named: "Basso")?.play() }
            }
        }
    }

    private func feedbackSuccess(title: String, canUndo: Bool) {
        if settings.showsHUD {
            hud.show(.success(title: "\(title) done", canUndo: canUndo), autoHideAfter: canUndo ? 3.5 : 1.6)
        }
        if settings.playsSounds { NSSound(named: "Pop")?.play() }
    }

    // MARK: Undo

    private func performTypedUndo(match: TriggerMatch, snapshot: TextSnapshot, pid: pid_t, anchor: CGRect?) {
        let ns = snapshot.text as NSString
        let before = ns.substring(to: match.replaceRange.location)
        let trimmedBefore = before.replacingOccurrences(of: "\\s+$", with: "", options: .regularExpression)
        guard let record = undoStack.last(where: { $0.pid == pid && trimmedBefore.hasSuffix($0.result) }) else {
            hud.show(.info(message: "Nothing to undo here", symbol: "arrow.uturn.backward"), anchor: anchor, autoHideAfter: 1.8)
            return
        }
        let resultStart = (trimmedBefore as NSString).length - (record.result as NSString).length
        let range = NSRange(location: resultStart, length: ns.length - resultStart)
        let target = ReplaceTarget(element: snapshot.element, pid: pid, range: snapshot.absolute(range),
                                   expected: ns.substring(with: range), isSelection: false, clipboardOnly: false)
        applyUndo(record, target: target, anchor: anchor)
    }

    /// Undo from the HUD button: finds the last result before the caret and restores the original.
    func undoLast() {
        guard let record = undoStack.last else { return }
        guard let snapshot = TextSnapshot.read(record.element) else {
            hud.show(.info(message: "Can't undo — the text field changed", symbol: "arrow.uturn.backward"), autoHideAfter: 2)
            return
        }
        let ns = snapshot.text as NSString
        let found = ns.range(of: record.result, options: .backwards)
        guard found.location != NSNotFound else {
            hud.show(.info(message: "Can't undo — the text changed", symbol: "arrow.uturn.backward"), autoHideAfter: 2)
            return
        }
        let target = ReplaceTarget(element: record.element, pid: record.pid, range: snapshot.absolute(found),
                                   expected: record.result, isSelection: false, clipboardOnly: false)
        applyUndo(record, target: target, anchor: nil)
    }

    private func applyUndo(_ record: UndoRecord, target: ReplaceTarget, anchor: CGRect?) {
        Task { [weak self] in
            guard let self else { return }
            let outcome = await self.replacer.replace(target, with: record.original)
            if case .replaced = outcome {
                self.undoStack.removeAll { $0.result == record.result && $0.pid == record.pid }
                self.hud.show(.info(message: "Restored original", symbol: "arrow.uturn.backward.circle.fill"), anchor: anchor, autoHideAfter: 1.6)
                self.log.info("Undo applied")
            } else {
                self.hud.show(.info(message: "Couldn't undo here", symbol: "arrow.uturn.backward"), anchor: anchor, autoHideAfter: 2)
            }
        }
    }

    private static func milliseconds(_ d: Duration) -> Int {
        Int(d.components.seconds * 1000 + d.components.attoseconds / 1_000_000_000_000_000)
    }

    // MARK: In-app (playground / try)

    /// Runs a command on text inside TypeShift itself (Home playground, command preview).
    func preview(_ request: TransformRequest, text: String) async throws -> String {
        let clock = ContinuousClock()
        let started = clock.now
        do {
            let result = try await service.run(request, text: text, config: settings.activeConfig)
            let ms = Self.milliseconds(clock.now - started)
            history.add(ActivityItem(commandID: request.commandID, commandTitle: request.title, symbol: request.symbol,
                                     appName: "TypeShift", source: .playground, original: text, result: result, durationMs: ms))
            return result
        } catch {
            history.add(ActivityItem(commandID: request.commandID, commandTitle: request.title, symbol: request.symbol, appName: "TypeShift",
                                     source: .playground, original: text, result: nil,
                                     errorMessage: (error as? ProviderError)?.shortDescription ?? error.localizedDescription))
            throw error
        }
    }
}
