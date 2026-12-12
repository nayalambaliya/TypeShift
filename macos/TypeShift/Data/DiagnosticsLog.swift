import Foundation
import Observation
import os

/// In-app engine log (Settings › Diagnostics) mirrored to the unified log
/// (`log stream --predicate 'subsystem == "com.nayal.typeshift.mac"'`).
/// Never logs typed text or API keys — only events and lengths.
@Observable
final class DiagnosticsLog {
    nonisolated struct Entry: Identifiable, Sendable {
        nonisolated enum Level: String, Sendable { case info, warning, error }
        let id = UUID()
        let date = Date()
        let level: Level
        let message: String
    }

    static let capacity = 400
    private(set) var entries: [Entry] = []
    @ObservationIgnored private let logger = Logger(subsystem: "com.nayal.typeshift.mac", category: "engine")

    func info(_ message: String) { append(.info, message) }
    func warning(_ message: String) { append(.warning, message) }
    func error(_ message: String) { append(.error, message) }

    func clear() { entries.removeAll() }

    var exportText: String {
        let f = ISO8601DateFormatter()
        return entries.map { "\(f.string(from: $0.date)) [\($0.level.rawValue)] \($0.message)" }.joined(separator: "\n")
    }

    private func append(_ level: Entry.Level, _ message: String) {
        switch level {
        case .info: logger.info("\(message, privacy: .public)")
        case .warning: logger.warning("\(message, privacy: .public)")
        case .error: logger.error("\(message, privacy: .public)")
        }
        entries.append(Entry(level: level, message: message))
        if entries.count > Self.capacity { entries.removeFirst(entries.count - Self.capacity) }
    }
}
