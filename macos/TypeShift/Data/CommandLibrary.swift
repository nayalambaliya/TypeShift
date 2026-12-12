import Foundation
import Observation

/// Built-in commands (generated from shared/commands.json) + the user's custom commands.
@Observable
final class CommandLibrary {
    private static let storageKey = "custom_commands"   // v1 + Android schema — keep

    @ObservationIgnored private let defaults: UserDefaults
    private(set) var customRecords: [CustomCommandRecord]

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        if let data = defaults.data(forKey: Self.storageKey),
           let records = try? JSONDecoder().decode([CustomCommandRecord].self, from: data) {
            customRecords = records
        } else {
            customRecords = []
        }
    }

    var builtins: [Command] { CommandCatalog.builtins }
    var custom: [Command] { customRecords.map(Command.init(custom:)) }
    var all: [Command] { builtins + custom }

    var parser: TriggerParser { TriggerParser(commands: all) }

    var defaultCommand: Command {
        builtins.first { $0.id == CommandCatalog.defaultCommandID } ?? builtins[0]
    }

    func command(id: String) -> Command? { all.first { $0.id == id } }

    /// Sections in display order: built-in categories, then "My Commands" if any.
    func sections(matching query: String = "") -> [(category: CommandCategory, commands: [Command])] {
        let q = query.trimmingCharacters(in: .whitespaces).lowercased()
        func matches(_ c: Command) -> Bool {
            q.isEmpty || c.title.lowercased().contains(q) || c.trigger.contains(q) || c.subtitle.lowercased().contains(q)
        }
        var result: [(CommandCategory, [Command])] = CommandCatalog.categories.compactMap { cat in
            let items = builtins.filter { $0.categoryID == cat.id && matches($0) }
            return items.isEmpty ? nil : (cat, items)
        }
        let mine = custom.filter(matches)
        if !mine.isEmpty { result.append((CommandCategory.custom, mine)) }
        return result
    }

    // MARK: Mutations

    func save(_ record: CustomCommandRecord) {
        if let i = customRecords.firstIndex(where: { $0.id == record.id }) {
            customRecords[i] = record
        } else {
            customRecords.append(record)
        }
        persist()
    }

    func delete(id: String) {
        customRecords.removeAll { $0.id == id }
        persist()
    }

    func move(fromOffsets: IndexSet, toOffset: Int) {
        customRecords.move(fromOffsets: fromOffsets, toOffset: toOffset)
        persist()
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(customRecords) {
            defaults.set(data, forKey: Self.storageKey)
        }
    }
}
