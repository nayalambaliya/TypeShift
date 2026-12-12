import AppKit
import ApplicationServices
import Observation

/// Tracks the Accessibility (TCC) grant and notices changes without a relaunch.
@Observable
final class AccessibilityPermission {
    private(set) var isTrusted: Bool = AXIsProcessTrusted()
    @ObservationIgnored var onChange: ((Bool) -> Void)?
    @ObservationIgnored private var timer: Timer?

    func startMonitoring() {
        schedule()
    }

    private func schedule() {
        timer?.invalidate()
        // Poll quickly while waiting for the grant, slowly afterwards (to notice revocation).
        let interval: TimeInterval = isTrusted ? 4 : 1
        timer = Timer.scheduledTimer(withTimeInterval: interval, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.refresh() }
        }
    }

    func refresh() {
        let now = AXIsProcessTrusted()
        guard now != isTrusted else { return }
        isTrusted = now
        schedule()
        onChange?(now)
    }

    /// Shows the system prompt that adds TypeShift to the Accessibility list.
    func requestPrompt() {
        let key = "AXTrustedCheckOptionPrompt"  // kAXTrustedCheckOptionPrompt (a mutable C global)
        _ = AXIsProcessTrustedWithOptions([key: true] as CFDictionary)
    }

    func openSystemSettings() {
        if let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_Accessibility") {
            NSWorkspace.shared.open(url)
        }
    }

    /// Relaunches the app — the reliable fix when macOS keeps a stale grant for a rebuilt binary.
    static func relaunch() {
        let path = Bundle.main.bundleURL.path
        let task = Process()
        task.executableURL = URL(fileURLWithPath: "/bin/sh")
        task.arguments = ["-c", "sleep 0.6; /usr/bin/open \"\(path)\""]
        try? task.run()
        NSApp.terminate(nil)
    }
}
