import AppKit
import Carbon.HIToolbox

/// System-wide hotkey via Carbon `RegisterEventHotKey`: the keystroke is consumed (no stray
/// space typed into the document) and it needs no extra permission.
final class GlobalHotKey {
    static let defaultKeyCode = UInt32(kVK_Space)
    static let defaultModifiers = UInt32(controlKey | shiftKey)
    static let displayString = "⌃⇧Space"

    var onPress: (() -> Void)?
    private var hotKeyRef: EventHotKeyRef?
    private var handlerRef: EventHandlerRef?

    func register(keyCode: UInt32 = GlobalHotKey.defaultKeyCode, modifiers: UInt32 = GlobalHotKey.defaultModifiers) -> Bool {
        unregister()
        var spec = EventTypeSpec(eventClass: OSType(kEventClassKeyboard), eventKind: UInt32(kEventHotKeyPressed))
        let refcon = Unmanaged.passUnretained(self).toOpaque()
        let status = InstallEventHandler(
            GetApplicationEventTarget(),
            { _, _, refcon in
                guard let refcon else { return noErr }
                MainActor.assumeIsolated {
                    Unmanaged<GlobalHotKey>.fromOpaque(refcon).takeUnretainedValue().onPress?()
                }
                return noErr
            },
            1, &spec, refcon, &handlerRef
        )
        guard status == noErr else { return false }
        let id = EventHotKeyID(signature: OSType(0x5459_5348), id: 1)  // "TYSH"
        return RegisterEventHotKey(keyCode, modifiers, id, GetApplicationEventTarget(), 0, &hotKeyRef) == noErr
    }

    func unregister() {
        if let hotKeyRef { UnregisterEventHotKey(hotKeyRef) }
        if let handlerRef { RemoveEventHandler(handlerRef) }
        hotKeyRef = nil
        handlerRef = nil
    }
}
