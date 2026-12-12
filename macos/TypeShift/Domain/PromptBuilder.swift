import Foundation

nonisolated enum PromptBuilder {
    static func systemPrompt(instruction: String) -> String {
        CommandCatalog.systemPromptTemplate.replacingOccurrences(of: "{instruction}", with: instruction)
    }

    static func translateInstruction(language: String) -> String {
        CommandCatalog.translateInstructionTemplate.replacingOccurrences(of: "{language}", with: language)
    }

    /// "fr" → "French", "pt-br" → "Portuguese (Brazil)", "hindi" → "Hindi".
    static func languageName(for token: String) -> String {
        let english = Locale(identifier: "en")
        if token.count <= 3 || token.contains("-") {
            let id = token.replacingOccurrences(of: "-", with: "_")
            if let name = english.localizedString(forIdentifier: id), !name.isEmpty, name.lowercased() != id.lowercased() {
                return name
            }
        }
        return token.prefix(1).uppercased() + token.dropFirst()
    }

    /// Removes wrapping the model sometimes adds despite instructions: code fences, surrounding
    /// quotes, and a "Here's the …:" preamble line.
    static func cleanOutput(_ raw: String, input: String) -> String {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines)

        if s.hasPrefix("```"), s.hasSuffix("```"), s.count > 6 {
            s = String(s.dropFirst(3).dropLast(3))
            if let newline = s.firstIndex(of: "\n"), !s[s.startIndex..<newline].contains(" ") {
                s = String(s[s.index(after: newline)...])  // drop a language tag line
            }
            s = s.trimmingCharacters(in: .whitespacesAndNewlines)
        }

        let lines = s.split(separator: "\n", maxSplits: 1, omittingEmptySubsequences: false)
        if lines.count == 2 {
            let first = lines[0].lowercased()
            let preambles = ["here's", "here is", "sure", "certainly", "okay", "ok,"]
            if first.hasSuffix(":"), preambles.contains(where: { first.hasPrefix($0) }) {
                s = String(lines[1]).trimmingCharacters(in: .whitespacesAndNewlines)
            }
        }

        let pairs: [(Character, Character)] = [("\"", "\""), ("“", "”"), ("'", "'"), ("«", "»")]
        let trimmedInput = input.trimmingCharacters(in: .whitespacesAndNewlines)
        for (open, close) in pairs where s.count >= 2 && s.first == open && s.last == close {
            let inner = s.dropFirst().dropLast()
            if trimmedInput.first != open, !inner.contains(close) {
                s = String(inner).trimmingCharacters(in: .whitespacesAndNewlines)
            }
            break
        }
        return s
    }
}
