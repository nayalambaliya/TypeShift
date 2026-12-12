import Foundation

/// One transformation attempt, shown in Activity and used for stats.
nonisolated struct ActivityItem: Codable, Identifiable, Hashable, Sendable {
    nonisolated enum Source: String, Codable, Sendable {
        case typed, hotkey, menu, playground

        var title: String {
            switch self {
            case .typed: "Typed command"
            case .hotkey: "Shortcut"
            case .menu: "Menu bar"
            case .playground: "Playground"
            }
        }
    }

    var id = UUID()
    var date = Date()
    var commandID: String
    var commandTitle: String
    var symbol: String
    var appName: String?
    var source: Source
    var original: String
    var result: String?
    var errorMessage: String?
    var durationMs: Int?

    var succeeded: Bool { result != nil }
}
