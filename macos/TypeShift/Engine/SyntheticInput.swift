import AppKit
import Carbon.HIToolbox

/// Posts keyboard events on behalf of the user. Every event is tagged so our own event tap
/// ignores it, and uses a private event-source state so modifiers the user is physically
/// holding (e.g. ⌃⇧ from the hotkey) never leak into the synthetic shortcut.
nonisolated enum SyntheticInput {
    static let marker: Int64 = 0x5459_5045   // "TYPE"

    static func post(keyCode: CGKeyCode, flags: CGEventFlags = []) {
        let source = CGEventSource(stateID: .privateState)
        for down in [true, false] {
            guard let event = CGEvent(keyboardEventSource: source, virtualKey: keyCode, keyDown: down) else { continue }
            event.flags = flags
            event.setIntegerValueField(.eventSourceUserData, value: marker)
            event.post(tap: .cghidEventTap)
        }
    }

    static func paste() { post(keyCode: CGKeyCode(kVK_ANSI_V), flags: .maskCommand) }
    static func copy() { post(keyCode: CGKeyCode(kVK_ANSI_C), flags: .maskCommand) }
    static func selectAll() { post(keyCode: CGKeyCode(kVK_ANSI_A), flags: .maskCommand) }

    static func backspace(times: Int) {
        for _ in 0..<max(0, times) { post(keyCode: CGKeyCode(kVK_Delete)) }
    }
}

/// Saves and restores the whole general pasteboard (all items, all types) around a paste.
struct PasteboardSnapshot {
    private let items: [[NSPasteboard.PasteboardType: Data]]

    init(_ pasteboard: NSPasteboard = .general) {
        items = (pasteboard.pasteboardItems ?? []).map { item in
            var dict: [NSPasteboard.PasteboardType: Data] = [:]
            for type in item.types {
                if let data = item.data(forType: type) { dict[type] = data }
            }
            return dict
        }
    }

    func restore(to pasteboard: NSPasteboard = .general) {
        pasteboard.clearContents()
        let restored = items.map { dict -> NSPasteboardItem in
            let item = NSPasteboardItem()
            for (type, data) in dict { item.setData(data, forType: type) }
            return item
        }
        if !restored.isEmpty { pasteboard.writeObjects(restored) }
    }
}

enum Clipboard {
    /// Puts text on the pasteboard, runs `action` (typically ⌘V), then restores the previous
    /// contents — unless something else wrote to the pasteboard in the meantime.
    static func withTemporaryString(_ text: String, restoreAfter delay: Duration = .milliseconds(650), _ action: () -> Void) async {
        let pb = NSPasteboard.general
        let snapshot = PasteboardSnapshot(pb)
        pb.clearContents()
        pb.setString(text, forType: .string)
        let ourChange = pb.changeCount
        action()
        try? await Task.sleep(for: delay)
        if pb.changeCount == ourChange { snapshot.restore(to: pb) }
    }

    /// ⌘C the current selection and return it, restoring the pasteboard afterwards.
    static func copySelection(timeout: Duration = .milliseconds(450)) async -> String? {
        let pb = NSPasteboard.general
        let snapshot = PasteboardSnapshot(pb)
        let before = pb.changeCount
        SyntheticInput.copy()
        let clock = ContinuousClock()
        let deadline = clock.now + timeout
        while clock.now < deadline {
            try? await Task.sleep(for: .milliseconds(25))
            if pb.changeCount != before { break }
        }
        let text = pb.changeCount != before ? pb.string(forType: .string) : nil
        snapshot.restore(to: pb)
        return text
    }

    static func copy(_ text: String) {
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(text, forType: .string)
    }
}
