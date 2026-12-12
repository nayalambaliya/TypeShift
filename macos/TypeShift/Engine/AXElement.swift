import AppKit
import ApplicationServices

/// Thin, typed wrapper over AXUIElement. All ranges are UTF-16 (CFRange), matching AX.
/// Every element gets a short messaging timeout so an unresponsive app can never hang TypeShift.
struct AXElement {
    let raw: AXUIElement

    private static let messagingTimeout: Float = 0.35

    init(_ raw: AXUIElement) {
        self.raw = raw
        AXUIElementSetMessagingTimeout(raw, Self.messagingTimeout)
    }

    static func application(pid: pid_t) -> AXElement { AXElement(AXUIElementCreateApplication(pid)) }

    /// The focused UI element of an app (by pid), falling back to the system-wide focus.
    static func focusedElement(pid: pid_t?) -> AXElement? {
        if let pid {
            let app = application(pid: pid)
            if let el: AXUIElement = app.copy(kAXFocusedUIElementAttribute) { return AXElement(el) }
        }
        let system = AXElement(AXUIElementCreateSystemWide())
        if let el: AXUIElement = system.copy(kAXFocusedUIElementAttribute) { return AXElement(el) }
        return nil
    }

    /// Chromium/Electron apps only build their accessibility tree when asked to.
    static func enableManualAccessibility(pid: pid_t) {
        let app = application(pid: pid)
        AXUIElementSetAttributeValue(app.raw, "AXManualAccessibility" as CFString, kCFBooleanTrue)
    }

    // MARK: Generic access

    func copy<T>(_ attribute: String) -> T? {
        var ref: CFTypeRef?
        guard AXUIElementCopyAttributeValue(raw, attribute as CFString, &ref) == .success, let ref else { return nil }
        // AXUIElement and AXValue are CF types; `as?` bridging handles String/Number/Bool.
        if T.self == AXUIElement.self, CFGetTypeID(ref) == AXUIElementGetTypeID() { return (ref as! T) }
        if T.self == AXValue.self, CFGetTypeID(ref) == AXValueGetTypeID() { return (ref as! T) }
        return ref as? T
    }

    func isSettable(_ attribute: String) -> Bool {
        var settable: DarwinBoolean = false
        return AXUIElementIsAttributeSettable(raw, attribute as CFString, &settable) == .success && settable.boolValue
    }

    @discardableResult
    func set(_ attribute: String, _ value: CFTypeRef) -> Bool {
        AXUIElementSetAttributeValue(raw, attribute as CFString, value) == .success
    }

    // MARK: Properties

    var pid: pid_t? {
        var pid: pid_t = 0
        return AXUIElementGetPid(raw, &pid) == .success ? pid : nil
    }

    var role: String? { copy(kAXRoleAttribute) }
    var subrole: String? { copy(kAXSubroleAttribute) }

    var isSecure: Bool {
        subrole == (kAXSecureTextFieldSubrole as String) || role == "AXSecureTextField"
    }

    /// True for elements that accept typed text (native fields and web `contenteditable`s).
    var isEditableText: Bool {
        guard let role else { return false }
        if ["AXTextField", "AXTextArea", "AXComboBox", "AXSearchField"].contains(role) { return true }
        return isSettable(kAXValueAttribute) || isSettable(kAXSelectedTextAttribute)
    }

    var value: String? { copy(kAXValueAttribute) }
    var selectedText: String? { copy(kAXSelectedTextAttribute) }
    var characterCount: Int? { copy(kAXNumberOfCharactersAttribute) }

    var selectedRange: CFRange? {
        guard let v: AXValue = copy(kAXSelectedTextRangeAttribute) else { return nil }
        var range = CFRange()
        return AXValueGetValue(v, .cfRange, &range) ? range : nil
    }

    func string(in range: CFRange) -> String? {
        guard range.length >= 0 else { return nil }
        if range.length == 0 { return "" }
        var r = range
        guard let param = AXValueCreate(.cfRange, &r) else { return nil }
        var ref: CFTypeRef?
        guard AXUIElementCopyParameterizedAttributeValue(raw, kAXStringForRangeParameterizedAttribute as CFString, param, &ref) == .success
        else { return nil }
        return ref as? String
    }

    /// Screen rect (AX coordinates: origin top-left of the primary display) of a text range.
    func bounds(for range: CFRange) -> CGRect? {
        var r = range
        guard let param = AXValueCreate(.cfRange, &r) else { return nil }
        var ref: CFTypeRef?
        guard AXUIElementCopyParameterizedAttributeValue(raw, kAXBoundsForRangeParameterizedAttribute as CFString, param, &ref) == .success,
              let ref, CFGetTypeID(ref) == AXValueGetTypeID()
        else { return nil }
        var rect = CGRect.zero
        return AXValueGetValue(ref as! AXValue, .cgRect, &rect) ? rect : nil
    }

    /// Frame of the element itself (AX coordinates).
    var frame: CGRect? {
        guard let posValue: AXValue = copy(kAXPositionAttribute), let sizeValue: AXValue = copy(kAXSizeAttribute) else { return nil }
        var point = CGPoint.zero
        var size = CGSize.zero
        guard AXValueGetValue(posValue, .cgPoint, &point), AXValueGetValue(sizeValue, .cgSize, &size) else { return nil }
        return CGRect(origin: point, size: size)
    }

    // MARK: Mutations

    @discardableResult
    func setSelectedRange(_ range: CFRange) -> Bool {
        var r = range
        guard let v = AXValueCreate(.cfRange, &r) else { return false }
        return set(kAXSelectedTextRangeAttribute, v)
    }

    @discardableResult
    func setSelectedText(_ text: String) -> Bool { set(kAXSelectedTextAttribute, text as CFString) }

    @discardableResult
    func setValue(_ text: String) -> Bool { set(kAXValueAttribute, text as CFString) }

    func isSameElement(as other: AXElement) -> Bool { CFEqual(raw, other.raw) }
}
