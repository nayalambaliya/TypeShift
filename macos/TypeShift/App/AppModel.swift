import AppKit
import Observation
import SwiftUI

enum WindowID {
    static let main = "main"
    static let onboarding = "onboarding"
}

enum AppSection: String, CaseIterable, Identifiable, Hashable {
    case home, commands, activity, providers

    var id: String { rawValue }

    var title: String {
        switch self {
        case .home: "Home"
        case .commands: "Commands"
        case .activity: "Activity"
        case .providers: "AI Provider"
        }
    }

    var symbol: String {
        switch self {
        case .home: "house"
        case .commands: "command"
        case .activity: "clock.arrow.circlepath"
        case .providers: "cpu"
        }
    }

    var shortcut: KeyEquivalent {
        switch self {
        case .home: "1"
        case .commands: "2"
        case .activity: "3"
        case .providers: "4"
        }
    }
}

/// Composition root: owns every store and service; views get it from the environment.
@Observable
final class AppModel {
    static let shared = AppModel()

    /// Launched by the UI test target to capture screenshots: in-memory demo history, no
    /// persistence, and the window to show is chosen by launch arguments.
    static let isUITesting = ProcessInfo.processInfo.arguments.contains("--ui-testing")
    /// Launched as the host of the unit test bundle: don't start the engine or open windows.
    static let isUnitTesting = ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil

    let settings = SettingsStore()
    let library = CommandLibrary()
    let activity = AppModel.isUITesting ? ActivityStore.demo() : ActivityStore()
    let log = DiagnosticsLog()
    let permission = AccessibilityPermission()
    let toasts = ToastCenter()
    let engine: TransformEngine

    var section: AppSection = .home

    /// Captured from a long-lived view so non-view code can open windows.
    @ObservationIgnored var openWindowAction: OpenWindowAction?
    @ObservationIgnored private var launched = false

    private init() {
        engine = TransformEngine(settings: settings, library: library, history: activity, log: log, permission: permission)
    }

    func launch() {
        guard !launched, !Self.isUnitTesting else { return }
        launched = true
        if Self.isUITesting {
            launchForUITesting()
            return
        }
        log.info("TypeShift \(Bundle.main.shortVersion) launched")
        engine.openApp = { [weak self] section in self?.show(section) }
        trackFrontmostApp()
        engine.start()
        observeSettings()
        if !settings.onboardingCompleted {
            // Give the menu bar item a moment to appear first.
            Task { [weak self] in
                try? await Task.sleep(for: .milliseconds(400))
                self?.openWindow(WindowID.onboarding)
            }
        }
    }

    func show(_ section: AppSection) {
        self.section = section
        openWindow(WindowID.main)
    }

    func openWindow(_ id: String) {
        NSApp.setActivationPolicy(.regular)
        openWindowAction?(id: id)
        NSApp.activate()
    }

    func copy(_ text: String, label: String) {
        Clipboard.copy(text)
        toasts.show("Copied \(label)", symbol: "doc.on.doc.fill", kind: .info)
    }

    // MARK: UI testing

    /// `-ui_open main|onboarding` and `-ui_section home|commands|activity|providers`.
    private func launchForUITesting() {
        let defaults = UserDefaults.standard
        if let raw = defaults.string(forKey: "ui_section"), let s = AppSection(rawValue: raw) { section = s }
        let target = defaults.string(forKey: "ui_open") ?? WindowID.main
        engine.openApp = { [weak self] section in self?.show(section) }
        engine.start()
        Task { [weak self] in
            // Wait for the menu bar label to hand over `openWindow`.
            for _ in 0..<50 where self?.openWindowAction == nil {
                try? await Task.sleep(for: .milliseconds(100))
            }
            self?.openWindow(target)
        }
    }

    // MARK: Private

    private func trackFrontmostApp() {
        if let app = NSWorkspace.shared.frontmostApplication, app.bundleIdentifier != Bundle.main.bundleIdentifier {
            engine.lastExternalApp = app
        }
        NSWorkspace.shared.notificationCenter.addObserver(
            forName: NSWorkspace.didActivateApplicationNotification, object: nil, queue: .main
        ) { [weak self] note in
            let app = note.userInfo?[NSWorkspace.applicationUserInfoKey] as? NSRunningApplication
            MainActor.assumeIsolated {
                if let app, app.bundleIdentifier != Bundle.main.bundleIdentifier {
                    self?.engine.lastExternalApp = app
                }
            }
        }
    }

    /// Re-evaluates the engine whenever a setting it depends on changes.
    private func observeSettings() {
        withObservationTracking {
            _ = settings.engineEnabled
            _ = settings.hotkeyEnabled
            _ = settings.isProviderReady
        } onChange: { [weak self] in
            Task { @MainActor [weak self] in
                self?.engine.reconcile()
                self?.observeSettings()
            }
        }
    }
}

extension Bundle {
    var shortVersion: String { infoDictionary?["CFBundleShortVersionString"] as? String ?? "2.0" }
    var buildNumber: String { infoDictionary?["CFBundleVersion"] as? String ?? "1" }
}
