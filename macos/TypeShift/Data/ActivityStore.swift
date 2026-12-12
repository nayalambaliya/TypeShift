import Foundation
import Observation

/// Recent transformations, newest first. Stored as JSON in Application Support, capped.
@Observable
final class ActivityStore {
    static let capacity = 300

    private(set) var items: [ActivityItem] = []
    @ObservationIgnored private let fileURL: URL?
    @ObservationIgnored private var saveTask: Task<Void, Never>?

    init(fileURL: URL? = ActivityStore.defaultURL()) {
        self.fileURL = fileURL
        if let fileURL, let data = try? Data(contentsOf: fileURL) {
            let decoder = JSONDecoder()
            decoder.dateDecodingStrategy = .iso8601
            items = (try? decoder.decode([ActivityItem].self, from: data)) ?? []
        }
    }

    static func defaultURL() -> URL? {
        guard let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else { return nil }
        let dir = base.appendingPathComponent("TypeShift", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("activity.json")
    }

    func add(_ item: ActivityItem) {
        items.insert(item, at: 0)
        if items.count > Self.capacity { items.removeLast(items.count - Self.capacity) }
        scheduleSave()
    }

    func delete(id: ActivityItem.ID) {
        items.removeAll { $0.id == id }
        scheduleSave()
    }

    func clear() {
        items.removeAll()
        scheduleSave()
    }

    // MARK: Stats

    var succeeded: [ActivityItem] { items.filter(\.succeeded) }

    var todayCount: Int {
        let cal = Calendar.current
        return succeeded.filter { cal.isDateInToday($0.date) }.count
    }

    var totalCount: Int { succeeded.count }

    func usageCount(commandID: String) -> Int { succeeded.filter { $0.commandID == commandID }.count }

    /// Most used command ids, most frequent first.
    func topCommandIDs(limit: Int) -> [String] {
        var counts: [String: Int] = [:]
        for item in succeeded { counts[item.commandID, default: 0] += 1 }
        return counts.sorted { $0.value == $1.value ? $0.key < $1.key : $0.value > $1.value }.prefix(limit).map(\.key)
    }

    /// Items grouped by calendar day for display.
    func grouped(matching query: String) -> [(day: Date, items: [ActivityItem])] {
        let q = query.trimmingCharacters(in: .whitespaces).lowercased()
        let filtered = q.isEmpty ? items : items.filter {
            $0.commandTitle.lowercased().contains(q) || $0.original.lowercased().contains(q)
                || ($0.result?.lowercased().contains(q) ?? false) || ($0.appName?.lowercased().contains(q) ?? false)
        }
        let cal = Calendar.current
        let groups = Dictionary(grouping: filtered) { cal.startOfDay(for: $0.date) }
        return groups.keys.sorted(by: >).map { ($0, groups[$0] ?? []) }
    }

    // MARK: Persistence

    private func scheduleSave() {
        saveTask?.cancel()
        let snapshot = items
        let url = fileURL
        saveTask = Task {
            try? await Task.sleep(for: .milliseconds(400))
            guard !Task.isCancelled, let url else { return }
            let encoder = JSONEncoder()
            encoder.dateEncodingStrategy = .iso8601
            if let data = try? encoder.encode(snapshot) {
                try? data.write(to: url, options: .atomic)
            }
        }
    }
}
