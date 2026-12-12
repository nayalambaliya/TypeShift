import Foundation

nonisolated struct CommandCategory: Identifiable, Hashable, Sendable {
    let id: String
    let title: String

    static let custom = CommandCategory(id: "custom", title: "My Commands")
}

/// A transformation the user can trigger. Built-ins come from shared/commands.json (generated);
/// custom ones from the user's library.
nonisolated struct Command: Identifiable, Hashable, Sendable {
    let id: String
    let trigger: String
    let categoryID: String
    let title: String
    let subtitle: String
    let symbol: String
    let instruction: String
    let isCustom: Bool

    static let customSymbol = "sparkles"
}

nonisolated struct SpecialCommandInfo: Sendable {
    let trigger: String
    let title: String
    let subtitle: String
    let symbol: String
}

/// Persisted custom command. The JSON schema (`id`, `trigger`, `name`, `prompt`) is shared with
/// v1 and with Android, so existing users keep their commands.
nonisolated struct CustomCommandRecord: Codable, Identifiable, Hashable, Sendable {
    var id: String = UUID().uuidString
    var trigger: String
    var name: String
    var prompt: String
}

extension Command {
    init(custom record: CustomCommandRecord) {
        self.init(
            id: record.id,
            trigger: record.trigger,
            categoryID: CommandCategory.custom.id,
            title: record.name,
            subtitle: record.prompt,
            symbol: Command.customSymbol,
            instruction: record.prompt,
            isCustom: true
        )
    }
}

nonisolated enum TriggerValidation: Equatable, Sendable {
    case valid(String)
    case invalid(String)

    /// Normalizes and validates a trigger typed by the user.
    static func validate(_ raw: String, existing: [Command], editingID: String?) -> TriggerValidation {
        var t = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if !t.hasPrefix("?") { t = "?" + t }
        let word = t.dropFirst()
        guard word.count >= 2 else { return .invalid("Use at least two characters after “?”.") }
        guard word.count <= 24 else { return .invalid("Keep it under 24 characters.") }
        guard word.allSatisfy({ $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" }) else {
            return .invalid("Use letters, numbers, - or _ only.")
        }
        if t == CommandCatalog.undoInfo.trigger || t.hasPrefix(CommandCatalog.translateInfo.trigger) {
            return .invalid("“\(t)” is reserved.")
        }
        if let clash = existing.first(where: { $0.trigger.lowercased() == t && $0.id != editingID }) {
            return .invalid("“\(t)” is already used by \(clash.title).")
        }
        return .valid(t)
    }
}
