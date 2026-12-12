import AppKit
import CoreGraphics

/// Listen-only CGEventTap for key-down events.
///
/// Why not `NSEvent.addGlobalMonitorForEvents`? Global monitors silently receive nothing when
/// Accessibility is granted while the app is running (v1's "permission granted but nothing
/// happens" bug). A tap is created *after* trust is confirmed, reports failure explicitly,
/// lets us ignore our own synthetic events, and can be re-enabled if the system disables it.
final class KeyEventTap {
    nonisolated struct KeyEvent: Sendable {
        let keyCode: Int64
        let flags: CGEventFlags
        let isSynthetic: Bool
    }

    var onKeyDown: ((KeyEvent) -> Void)?
    private(set) var isRunning = false
    private var tap: CFMachPort?
    private var source: CFRunLoopSource?

    /// Returns false if the system refused to create the tap (permission not effective yet).
    @discardableResult
    func start() -> Bool {
        guard tap == nil else { return true }
        let mask = CGEventMask(1 << CGEventType.keyDown.rawValue)
        let refcon = Unmanaged.passUnretained(self).toOpaque()
        guard let tap = CGEvent.tapCreate(
            tap: .cgSessionEventTap,
            place: .headInsertEventTap,
            options: .listenOnly,
            eventsOfInterest: mask,
            callback: { _, type, event, refcon in
                // Runs on the main run loop (we add the source there).
                guard let refcon else { return Unmanaged.passUnretained(event) }
                let keyCode = event.getIntegerValueField(.keyboardEventKeycode)
                let flags = event.flags
                let synthetic = event.getIntegerValueField(.eventSourceUserData) == SyntheticInput.marker
                let rawType = type.rawValue
                MainActor.assumeIsolated {
                    let me = Unmanaged<KeyEventTap>.fromOpaque(refcon).takeUnretainedValue()
                    me.handle(rawType: rawType, event: KeyEvent(keyCode: keyCode, flags: flags, isSynthetic: synthetic))
                }
                return Unmanaged.passUnretained(event)
            },
            userInfo: refcon
        ) else {
            return false
        }
        let source = CFMachPortCreateRunLoopSource(kCFAllocatorDefault, tap, 0)
        CFRunLoopAddSource(CFRunLoopGetMain(), source, .commonModes)
        CGEvent.tapEnable(tap: tap, enable: true)
        self.tap = tap
        self.source = source
        isRunning = true
        return true
    }

    func stop() {
        if let tap { CGEvent.tapEnable(tap: tap, enable: false) }
        if let source { CFRunLoopRemoveSource(CFRunLoopGetMain(), source, .commonModes) }
        if let tap { CFMachPortInvalidate(tap) }
        tap = nil
        source = nil
        isRunning = false
    }

    private func handle(rawType: UInt32, event: KeyEvent) {
        if rawType == CGEventType.tapDisabledByTimeout.rawValue || rawType == CGEventType.tapDisabledByUserInput.rawValue {
            if let tap { CGEvent.tapEnable(tap: tap, enable: true) }
            return
        }
        guard rawType == CGEventType.keyDown.rawValue else { return }
        onKeyDown?(event)
    }
}
