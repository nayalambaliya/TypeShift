import Foundation

extension ActivityStore {
    /// In-memory history used only for UI-test screenshots (never written to disk).
    static func demo() -> ActivityStore {
        let store = ActivityStore(fileURL: nil)
        let now = Date()
        let samples: [(String, String, String, String?, Double, Int)] = [
            ("fix", "i think we shud meet tmrw to discus the plan",
             "I think we should meet tomorrow to discuss the plan.", "Slack", 4 * 60, 412),
            ("formal", "hey can u send me the report by tmrw thx",
             "Could you please send me the report by tomorrow? Thank you.", "Mail", 38 * 60, 655),
            ("shorter", "I wanted to reach out and let you know that unfortunately I won't be able to make it to the meeting that we had scheduled for Thursday afternoon.",
             "Sorry, I can't make Thursday afternoon's meeting.", "Notes", 3 * 3600, 530),
            ("emoji", "Launch went great, thanks everyone",
             "Launch went great 🚀 thanks everyone 🙌", "Slack", 5 * 3600, 388),
            ("improve", "Our app make writing more faster for people",
             "Our app helps people write faster.", "Safari", 26 * 3600, 702),
            ("tldr", "The quarterly review covered revenue growth of 12%, two new hires on the platform team, and a plan to migrate the billing service by March.",
             "Revenue +12%, two platform hires, billing migration by March.", "Notion", 27 * 3600, 811),
        ]
        for (id, original, result, app, ago, ms) in samples.reversed() {
            guard let command = CommandCatalog.builtins.first(where: { $0.id == id }) else { continue }
            store.add(ActivityItem(
                date: now.addingTimeInterval(-ago),
                commandID: command.id, commandTitle: command.title, symbol: command.symbol,
                appName: app, source: .typed, original: original, result: result, durationMs: ms
            ))
        }
        return store
    }
}
