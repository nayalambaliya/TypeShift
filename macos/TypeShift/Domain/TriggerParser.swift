import Foundation

nonisolated enum TriggerScope: String, CaseIterable, Codable, Sendable, Identifiable {
    /// Transform the paragraph the trigger ends (text since the last blank line). Safe default:
    /// typing `?fix` at the end of a long document never rewrites the whole document.
    case paragraph
    /// Transform everything before the trigger in the field.
    case field

    var id: String { rawValue }
    var title: String {
        switch self {
        case .paragraph: "Current paragraph"
        case .field: "Entire text field"
        }
    }
}

nonisolated enum TriggerAction: Equatable, Sendable {
    case transform(TransformRequest)
    case undo
}

nonisolated struct TransformRequest: Equatable, Sendable {
    let commandID: String
    let title: String
    let symbol: String
    let instruction: String
}

/// A trigger found at the end of the analysed text. All ranges are UTF-16 offsets into that text
/// (the unit AX uses), never `Character` counts.
nonisolated struct TriggerMatch: Equatable, Sendable {
    let action: TriggerAction
    /// The text to transform (trimmed). Empty for `.undo`.
    let body: String
    /// Where the transformed region starts.
    let bodyRange: NSRange
    /// Everything that gets replaced: body + trigger + trailing whitespace up to the end.
    let replaceRange: NSRange
    /// The exact text currently in `replaceRange` — used to re-validate before replacing.
    let replacedText: String
}

nonisolated struct TriggerParser: Sendable {
    let commands: [Command]

    /// Looks for `?trigger` as the last token of `text` (ignoring trailing whitespace).
    func match(in text: String, scope: TriggerScope) -> TriggerMatch? {
        let ns = text as NSString
        let length = ns.length
        guard length > 1 else { return nil }

        // End of meaningful text (skip trailing spaces/newlines the user may have typed).
        var end = length
        while end > 0, Self.isWhitespace(ns.character(at: end - 1)) { end -= 1 }
        guard end > 0 else { return nil }

        // Start of the last whitespace-free token.
        var tokenStart = end
        while tokenStart > 0, !Self.isWhitespace(ns.character(at: tokenStart - 1)) { tokenStart -= 1 }
        // Within that token, the trigger starts at its last "?".
        let tokenRange = NSRange(location: tokenStart, length: end - tokenStart)
        let q = ns.range(of: "?", options: .backwards, range: tokenRange)
        guard q.location != NSNotFound else { return nil }

        let triggerText = ns.substring(with: NSRange(location: q.location, length: end - q.location)).lowercased()
        let replaceEnd = length

        if triggerText == CommandCatalog.undoInfo.trigger {
            let range = NSRange(location: q.location, length: replaceEnd - q.location)
            return TriggerMatch(action: .undo, body: "", bodyRange: NSRange(location: q.location, length: 0),
                                replaceRange: range, replacedText: ns.substring(with: range))
        }

        let request: TransformRequest
        if triggerText.hasPrefix(CommandCatalog.translateInfo.trigger) {
            let language = String(triggerText.dropFirst(CommandCatalog.translateInfo.trigger.count))
            guard Self.isLanguageToken(language) else { return nil }
            let name = PromptBuilder.languageName(for: language)
            request = TransformRequest(
                commandID: "translate",
                title: "Translate to \(name)",
                symbol: CommandCatalog.translateInfo.symbol,
                instruction: PromptBuilder.translateInstruction(language: name)
            )
        } else if let command = commands.first(where: { $0.trigger.lowercased() == triggerText }) {
            request = TransformRequest(commandID: command.id, title: command.title, symbol: command.symbol, instruction: command.instruction)
        } else {
            return nil
        }

        // Body: text before the trigger, bounded by scope, trimmed on both sides.
        var bodyEnd = q.location
        while bodyEnd > 0, Self.isWhitespace(ns.character(at: bodyEnd - 1)) { bodyEnd -= 1 }
        var bodyStart = 0
        if scope == .paragraph, bodyEnd > 0 {
            let blank = Self.lastBlankLineEnd(in: ns, before: bodyEnd)
            bodyStart = blank
        }
        while bodyStart < bodyEnd, Self.isWhitespace(ns.character(at: bodyStart)) { bodyStart += 1 }
        guard bodyEnd > bodyStart else { return nil }

        let bodyRange = NSRange(location: bodyStart, length: bodyEnd - bodyStart)
        let replaceRange = NSRange(location: bodyStart, length: replaceEnd - bodyStart)
        return TriggerMatch(
            action: .transform(request),
            body: ns.substring(with: bodyRange),
            bodyRange: bodyRange,
            replaceRange: replaceRange,
            replacedText: ns.substring(with: replaceRange)
        )
    }

    /// Finds the end of the last blank line ("\n" + optional spaces + "\n") before `index`.
    private static func lastBlankLineEnd(in ns: NSString, before index: Int) -> Int {
        var i = index - 1
        while i > 0 {
            if isNewline(ns.character(at: i)) {
                var j = i - 1
                while j >= 0, isHorizontalSpace(ns.character(at: j)) { j -= 1 }
                if j >= 0, isNewline(ns.character(at: j)) { return i + 1 }
            }
            i -= 1
        }
        return 0
    }

    private static func isLanguageToken(_ s: String) -> Bool {
        guard (2...24).contains(s.count), let first = s.first, first.isLetter else { return false }
        return s.allSatisfy { $0.isLetter || $0 == "-" }
    }

    private static func isWhitespace(_ c: unichar) -> Bool { isNewline(c) || isHorizontalSpace(c) }
    private static func isNewline(_ c: unichar) -> Bool { c == 0x0A || c == 0x0D || c == 0x2028 || c == 0x2029 }
    private static func isHorizontalSpace(_ c: unichar) -> Bool { c == 0x20 || c == 0x09 || c == 0xA0 }
}
