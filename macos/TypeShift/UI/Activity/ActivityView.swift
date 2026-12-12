import SwiftUI

struct ActivityView: View {
    @Environment(AppModel.self) private var model
    @State private var query = ""
    @State private var selection: ActivityItem.ID?
    @State private var showInspector = false
    @State private var confirmClear = false

    private var selected: ActivityItem? { selection.flatMap { id in model.activity.items.first { $0.id == id } } }

    var body: some View {
        let groups = model.activity.grouped(matching: query)
        List(selection: $selection) {
            ForEach(groups, id: \.day) { group in
                Section(Self.dayTitle(group.day)) {
                    ForEach(group.items) { item in
                        ActivityRow(item: item, showsPreview: true)
                            .padding(.vertical, Tokens.Space.xxs)
                            .tag(item.id)
                            .contextMenu { menu(for: item) }
                    }
                }
            }
        }
        .listStyle(.inset)
        .scrollContentBackground(.hidden)
        .overlay {
            if model.activity.items.isEmpty {
                ContentUnavailableView {
                    Label("No Activity Yet", systemImage: "clock.arrow.circlepath")
                } description: {
                    Text("Every command you run — in any app — shows up here, so you can copy or compare results.")
                } actions: {
                    Button("Try the Playground") { model.section = .home }
                        .buttonStyle(.glass)
                }
            } else if groups.isEmpty {
                ContentUnavailableView.search(text: query)
            }
        }
        .navigationTitle("Activity")
        .searchable(text: $query, placement: .toolbar, prompt: "Search activity")
        .toolbar {
            ToolbarItem {
                Button("Clear History", systemImage: "trash") { confirmClear = true }
                    .disabled(model.activity.items.isEmpty)
                    .help("Clear all activity")
            }
            ToolbarItem {
                Button("Inspector", systemImage: "sidebar.trailing") { withMotion { showInspector.toggle() } }
            }
        }
        .onChange(of: selection) { _, new in if new != nil { withMotion { showInspector = true } } }
        .inspector(isPresented: $showInspector) {
            Group {
                if let selected {
                    ActivityDetail(item: selected)
                } else {
                    ContentUnavailableView("Nothing Selected", systemImage: "text.magnifyingglass",
                                           description: Text("Select an entry to compare before and after."))
                }
            }
            .inspectorColumnWidth(min: 300, ideal: 360, max: 480)
        }
        .confirmationDialog("Clear all activity?", isPresented: $confirmClear) {
            Button("Clear History", role: .destructive) {
                withMotion { model.activity.clear() }
                selection = nil
            }
        } message: {
            Text("This removes \(model.activity.items.count) entries from this Mac. It can't be undone.")
        }
        .onDeleteCommand {
            if let id = selection {
                withMotion { model.activity.delete(id: id) }
                selection = nil
            }
        }
    }

    @ViewBuilder
    private func menu(for item: ActivityItem) -> some View {
        if let result = item.result {
            Button("Copy Result", systemImage: "doc.on.doc") { model.copy(result, label: "result") }
        }
        Button("Copy Original", systemImage: "doc.on.doc") { model.copy(item.original, label: "original") }
        Divider()
        Button("Delete", systemImage: "trash", role: .destructive) {
            withMotion { model.activity.delete(id: item.id) }
        }
    }

    static func dayTitle(_ day: Date) -> String {
        let cal = Calendar.current
        if cal.isDateInToday(day) { return "Today" }
        if cal.isDateInYesterday(day) { return "Yesterday" }
        return day.formatted(.dateTime.weekday(.wide).month(.abbreviated).day())
    }
}

/// Compact row used in Activity and on Home.
struct ActivityRow: View {
    let item: ActivityItem
    var showsPreview = false

    var body: some View {
        HStack(alignment: .top, spacing: Tokens.Space.m) {
            CommandGlyph(symbol: item.symbol, size: .regular)
            VStack(alignment: .leading, spacing: Tokens.Space.xxs) {
                HStack(spacing: Tokens.Space.xs) {
                    Text(item.commandTitle)
                        .textStyle(Tokens.Typography.label)
                        .foregroundStyle(Tokens.Palette.textPrimary)
                    if let app = item.appName {
                        Text("· \(app)")
                            .textStyle(Tokens.Typography.caption)
                            .foregroundStyle(Tokens.Palette.textSecondary)
                    }
                    Spacer(minLength: Tokens.Space.s)
                    Text(item.date, format: .dateTime.hour().minute())
                        .textStyle(Tokens.Typography.caption)
                        .foregroundStyle(Tokens.Palette.textTertiary)
                        .monospacedDigit()
                }
                if let error = item.errorMessage, item.result == nil {
                    Label(error, systemImage: "exclamationmark.triangle.fill")
                        .textStyle(Tokens.Typography.callout)
                        .foregroundStyle(Tokens.Palette.warning)
                        .lineLimit(1)
                } else {
                    Text(item.result ?? item.original)
                        .textStyle(Tokens.Typography.callout)
                        .foregroundStyle(Tokens.Palette.textSecondary)
                        .lineLimit(showsPreview ? 2 : 1)
                }
            }
        }
        .accessibilityElement(children: .combine)
    }
}

struct ActivityDetail: View {
    let item: ActivityItem
    @Environment(AppModel.self) private var model

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Tokens.Space.l) {
                HStack(spacing: Tokens.Space.m) {
                    CommandGlyph(symbol: item.symbol, size: .large)
                    VStack(alignment: .leading, spacing: Tokens.Space.xxs) {
                        Text(item.commandTitle)
                            .textStyle(Tokens.Typography.title)
                            .foregroundStyle(Tokens.Palette.textPrimary)
                        Text(meta)
                            .textStyle(Tokens.Typography.caption)
                            .foregroundStyle(Tokens.Palette.textSecondary)
                    }
                }
                block(title: "Before", text: item.original, highlighted: false)
                if let result = item.result {
                    block(title: "After", text: result, highlighted: true)
                    HStack {
                        Button("Copy Result", systemImage: "doc.on.doc") { model.copy(result, label: "result") }
                            .buttonStyle(.glassProminent)
                        Button("Copy Original") { model.copy(item.original, label: "original") }
                            .buttonStyle(.glass)
                    }
                } else if let error = item.errorMessage {
                    Label(error, systemImage: "exclamationmark.triangle.fill")
                        .textStyle(Tokens.Typography.callout)
                        .foregroundStyle(Tokens.Palette.warning)
                }
            }
            .padding(Tokens.Space.l)
        }
    }

    private var meta: String {
        var parts = [item.date.formatted(date: .abbreviated, time: .shortened), item.source.title]
        if let app = item.appName { parts.insert(app, at: 1) }
        if let ms = item.durationMs { parts.append(ms < 1000 ? "\(ms) ms" : String(format: "%.1f s", Double(ms) / 1000)) }
        return parts.joined(separator: " · ")
    }

    private func block(title: String, text: String, highlighted: Bool) -> some View {
        VStack(alignment: .leading, spacing: Tokens.Space.xs) {
            Text(title)
                .textStyle(Tokens.Typography.label)
                .foregroundStyle(Tokens.Palette.textSecondary)
            Text(text)
                .textStyle(Tokens.Typography.body)
                .foregroundStyle(Tokens.Palette.textPrimary)
                .textSelection(.enabled)
                .fixedSize(horizontal: false, vertical: true)
                .padding(Tokens.Space.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .glassSurface(.subtle, cornerRadius: Tokens.Radius.s, selected: highlighted)
        }
    }
}
