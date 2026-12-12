import AppKit

/// Launch + activation policy. TypeShift is a menu bar app (LSUIElement) that becomes a regular
/// app (Dock icon, ⌘-Tab, app menu) only while one of its windows is open.
final class AppDelegate: NSObject, NSApplicationDelegate {
    private var observers: [NSObjectProtocol] = []

    func applicationDidFinishLaunching(_ notification: Notification) {
        NSApp.setActivationPolicy(.accessory)
        AppModel.shared.launch()

        let center = NotificationCenter.default
        for name in [NSWindow.didBecomeKeyNotification, NSWindow.willCloseNotification, NSWindow.didMiniaturizeNotification] {
            observers.append(center.addObserver(forName: name, object: nil, queue: .main) { _ in
                MainActor.assumeIsolated {
                    // Defer so a closing window is no longer counted.
                    DispatchQueue.main.async { AppDelegate.updateActivationPolicy() }
                }
            })
        }
    }

    func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows flag: Bool) -> Bool {
        if !flag { AppModel.shared.show(AppModel.shared.section) }
        return true
    }

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool { false }

    static func updateActivationPolicy() {
        let hasAppWindow = NSApp.windows.contains { window in
            window.isVisible && !window.isMiniaturized && window.styleMask.contains(.titled)
                && !(window is NSPanel) && window.level == .normal
        }
        let desired: NSApplication.ActivationPolicy = hasAppWindow ? .regular : .accessory
        if NSApp.activationPolicy() != desired {
            NSApp.setActivationPolicy(desired)
        }
    }
}
