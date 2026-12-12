import AppKit
import ApplicationServices

/// Text read from the focused field around the caret.
struct TextSnapshot {
    static let window = 4000   // UTF-16 units read before the caret

    let element: AXElement
    /// Text before the caret (up to `window` units).
    let text: String
    /// Absolute UTF-16 offset of `text`'s first unit within the field.
    let start: Int

    func absolute(_ range: NSRange) -> CFRange { CFRange(location: start + range.location, length: range.length) }

    static func read(_ el: AXElement) -> TextSnapshot? {
        if let sel = el.selectedRange, sel.length == 0, sel.location > 0 {
            let caret = sel.location
            let from = max(0, caret - window)
            let range = CFRange(location: from, length: caret - from)
            if let s = el.string(in: range), !s.isEmpty {
                return TextSnapshot(element: el, text: s, start: from)
            }
            if let v = el.value {
                let ns = v as NSString
                if caret <= ns.length {
                    return TextSnapshot(element: el, text: ns.substring(with: NSRange(location: from, length: caret - from)), start: from)
                }
            }
        }
        // No caret info: assume the caret is at the end of the value.
        if let v = el.value, !v.isEmpty {
            let ns = v as NSString
            let from = max(0, ns.length - window)
            return TextSnapshot(element: el, text: ns.substring(from: from), start: from)
        }
        return nil
    }
}

/// Where a result should go.
struct ReplaceTarget {
    let element: AXElement?
    let pid: pid_t
    /// Absolute UTF-16 range to replace (ignored in clipboard mode).
    var range: CFRange
    /// The text currently expected in `range`.
    let expected: String
    /// The range is an active selection (hotkey/menu path) rather than text before the caret.
    let isSelection: Bool
    /// Text was obtained via ⌘A/⌘C; the only way back in is pasting over the selection.
    let clipboardOnly: Bool
}

enum ReplaceOutcome: Equatable {
    case replaced(method: String)
    /// The field changed while we were waiting (focus moved or the user kept typing).
    case stale
    case failed
}

/// Writes a result back into another app, choosing the least invasive method that works:
/// 1. AX selected-text replacement (keeps formatting, no clipboard), verified by reading back
/// 2. AX value replacement (plain-text fields only)
/// 3. Keyboard: delete + paste (works in browsers/Electron), clipboard restored afterwards
struct TextReplacer {
    let log: DiagnosticsLog

    func replace(_ target: ReplaceTarget, with result: String) async -> ReplaceOutcome {
        var target = target

        if target.clipboardOnly {
            guard await ensureFrontmost(target.pid) else { return .failed }
            await Clipboard.withTemporaryString(result) { SyntheticInput.paste() }
            return .replaced(method: "paste")
        }
        guard let el = target.element else { return .failed }

        // Re-validate: same focused element, same text where we expect it.
        if let focused = AXElement.focusedElement(pid: target.pid), !focused.isSameElement(as: el) {
            log.warning("Focus moved before the result arrived")
            return .stale
        }
        if let current = el.string(in: target.range) ?? substring(of: el.value, in: target.range), current != target.expected {
            guard let relocated = relocate(target.expected, in: el) else {
                log.warning("Text changed before the result arrived")
                return .stale
            }
            log.info("Text moved; relocated target range")
            target.range = relocated
        }

        // 1. AX selected-text replacement.
        // Some apps report success without moving the selection, so confirm it before relying on it.
        if el.setSelectedRange(target.range), let sel = el.selectedRange,
           sel.location == target.range.location, sel.length == target.range.length {
            if el.setSelectedText(result) {
                switch verify(el, location: target.range.location, expected: result, original: target) {
                case .yes, .unknown: return .replaced(method: "ax-selection")
                case .no: break   // reported success but nothing changed — fall through
                }
            }
            // Selection is set: pasting over it is safe.
            if await ensureFrontmost(target.pid) {
                await Clipboard.withTemporaryString(result) { SyntheticInput.paste() }
                return .replaced(method: "paste-selection")
            }
        }

        // 2. AX value replacement for plain-text fields.
        if let value = el.value, el.isSettable(kAXValueAttribute), Self.plainTextRoles.contains(el.role ?? "") {
            let ns = value as NSString
            let r = NSRange(location: target.range.location, length: target.range.length)
            if NSMaxRange(r) <= ns.length {
                let updated = ns.replacingCharacters(in: r, with: result)
                if el.setValue(updated), el.value == updated {
                    el.setSelectedRange(CFRange(location: r.location + (result as NSString).length, length: 0))
                    return .replaced(method: "ax-value")
                }
            }
        }

        // 3. Keyboard. Only safe when the caret sits at the end of the target (typed triggers).
        guard await ensureFrontmost(target.pid) else { return .failed }
        if target.isSelection {
            await Clipboard.withTemporaryString(result) { SyntheticInput.paste() }
            return .replaced(method: "paste")
        }
        let end = target.range.location + target.range.length
        if let caret = el.selectedRange, caret.length == 0, caret.location != end {
            guard el.setSelectedRange(CFRange(location: end, length: 0)) else { return .stale }
        }
        SyntheticInput.backspace(times: target.expected.count)   // graphemes ≈ backspaces
        try? await Task.sleep(for: .milliseconds(90))
        await Clipboard.withTemporaryString(result) { SyntheticInput.paste() }
        return .replaced(method: "keyboard")
    }

    // MARK: Helpers

    private static let plainTextRoles: Set<String> = ["AXTextField", "AXTextArea", "AXComboBox", "AXSearchField"]

    private enum Verification { case yes, no, unknown }

    private func verify(_ el: AXElement, location: Int, expected: String, original: ReplaceTarget) -> Verification {
        let len = (expected as NSString).length
        if let now = el.string(in: CFRange(location: location, length: len)) {
            if now == expected { return .yes }
            // Nothing changed at all → the app ignored the write.
            if el.string(in: original.range) == original.expected { return .no }
            return .yes  // changed, possibly normalized (smart quotes, formatting)
        }
        if let value = el.value {
            if value.contains(expected) { return .yes }
            if substring(of: value, in: original.range) == original.expected { return .no }
            return .yes
        }
        return .unknown
    }

    private func substring(of value: String?, in range: CFRange) -> String? {
        guard let value else { return nil }
        let ns = value as NSString
        let r = NSRange(location: range.location, length: range.length)
        guard r.location >= 0, NSMaxRange(r) <= ns.length else { return nil }
        return ns.substring(with: r)
    }

    /// Finds the last occurrence of `expected` in the text before the caret.
    private func relocate(_ expected: String, in el: AXElement) -> CFRange? {
        guard let snap = TextSnapshot.read(el) else { return nil }
        let ns = snap.text as NSString
        let found = ns.range(of: expected, options: .backwards)
        guard found.location != NSNotFound else { return nil }
        return snap.absolute(found)
    }

    private func ensureFrontmost(_ pid: pid_t) async -> Bool {
        if NSWorkspace.shared.frontmostApplication?.processIdentifier == pid { return true }
        guard let app = NSRunningApplication(processIdentifier: pid) else { return false }
        app.activate()
        for _ in 0..<24 {
            try? await Task.sleep(for: .milliseconds(25))
            if NSWorkspace.shared.frontmostApplication?.processIdentifier == pid {
                try? await Task.sleep(for: .milliseconds(80))   // let the field regain key focus
                return true
            }
        }
        return false
    }
}
