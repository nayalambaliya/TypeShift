import SwiftUI

struct HomeView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Tokens.Space.xl) {
                HomeHero()
                PlaygroundCard()
                StatsRow()
                PopularCommands()
                RecentActivityCard()
            }
            .padding(.horizontal, Tokens.Space.xxl)
            .padding(.vertical, Tokens.Space.xl)
            .frame(maxWidth: Tokens.Layout.contentMaxWidth + 80)
            .frame(maxWidth: .infinity)
        }
        .navigationTitle("Home")
    }
}

// MARK: - Hero

private struct HomeHero: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        HStack(alignment: .center, spacing: Tokens.Space.l) {
            VStack(alignment: .leading, spacing: Tokens.Space.xs) {
                Text(headline)
                    .textStyle(Tokens.Typography.display)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .accessibilityAddTraits(.isHeader)
                Text(detail)
                    .textStyle(Tokens.Typography.body)
                    .foregroundStyle(Tokens.Palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: Tokens.Space.l)
            if let action = primaryAction {
                Button(action.0, action: action.1)
                    .buttonStyle(.glassProminent)
                    .controlSize(.large)
            }
        }
        .motion(value: model.engine.status)
    }

    private var headline: String {
        switch model.engine.status {
        case .ready: "Ready when you are"
        case .needsPermission: "One permission to go"
        case .tapUnavailable: "Almost there"
        case .needsProvider: "Connect an AI provider"
        case .paused: "TypeShift is paused"
        }
    }

    private var detail: String {
        let provider = model.settings.activeProvider
        switch model.engine.status {
        case .ready:
            return "End any text with a command like ?fix — in Mail, Messages, Slack, your browser, anywhere. Using \(provider.name) · \(model.settings.model(for: provider))."
        case .needsPermission:
            return "TypeShift needs Accessibility access to see the command you type and replace the text in place."
        case .tapUnavailable:
            return "Access is granted, but macOS needs TypeShift to restart before it can listen for commands."
        case .needsProvider:
            return model.settings.activeConfig.missingRequirement ?? "Choose an AI provider to power your commands."
        case .paused:
            return "Commands you type are ignored until you resume."
        }
    }

    private var primaryAction: (String, () -> Void)? {
        switch model.engine.status {
        case .ready: nil
        case .needsPermission:
            ("Grant Access", {
                model.permission.requestPrompt()
                model.permission.openSystemSettings()
            })
        case .tapUnavailable: ("Relaunch TypeShift", { AccessibilityPermission.relaunch() })
        case .needsProvider: ("Set Up Provider", { model.section = .providers })
        case .paused: ("Resume", { model.settings.engineEnabled = true })
        }
    }
}

// MARK: - Stats

private struct StatsRow: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let favorite = model.activity.topCommandIDs(limit: 1).first.flatMap { id in
            model.library.command(id: id)?.title ?? (id == "translate" ? "Translate" : nil)
        }
        ViewThatFits(in: .horizontal) {
            HStack(spacing: Tokens.Space.m) { cards(favorite) }
            VStack(spacing: Tokens.Space.m) { cards(favorite) }
        }
    }

    @ViewBuilder
    private func cards(_ favorite: String?) -> some View {
        ContentCard { LabeledValue(label: "Today", value: "\(model.activity.todayCount)") }
        ContentCard { LabeledValue(label: "All time", value: "\(model.activity.totalCount)") }
        ContentCard { LabeledValue(label: "Most used", value: favorite ?? "—") }
    }
}

// MARK: - Popular commands

private struct PopularCommands: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let ids = model.activity.topCommandIDs(limit: 8)
        let used = ids.compactMap { model.library.command(id: $0) }
        let fill = model.library.builtins.filter { c in !used.contains(where: { $0.id == c.id }) }
        let commands = Array((used + fill).prefix(8))

        VStack(alignment: .leading, spacing: Tokens.Space.m) {
            SectionHeader(title: "Your commands", detail: "Click to copy a trigger. Type it after any text.") {
                Button("See All") { model.section = .commands }
                    .buttonStyle(.link)
            }
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 170), spacing: Tokens.Space.s)], spacing: Tokens.Space.s) {
                ForEach(commands) { command in
                    Button {
                        model.copy(command.trigger, label: command.trigger)
                    } label: {
                        HStack(spacing: Tokens.Space.s) {
                            CommandGlyph(symbol: command.symbol, size: .small)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(command.title)
                                    .textStyle(Tokens.Typography.label)
                                    .foregroundStyle(Tokens.Palette.textPrimary)
                                Text(command.trigger)
                                    .textStyle(Tokens.Typography.caption, mono: true)
                                    .foregroundStyle(Tokens.Palette.textTertiary)
                            }
                            .lineLimit(1)
                            Spacer(minLength: 0)
                        }
                        .padding(.horizontal, Tokens.Space.s + 2)
                        .padding(.vertical, Tokens.Space.s)
                    }
                    .buttonStyle(TileButtonStyle())
                    .draggable(command.trigger)
                    .help("Copy \(command.trigger)")
                }
            }
        }
    }
}

// MARK: - Recent

private struct RecentActivityCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let recent = Array(model.activity.items.prefix(4))
        if !recent.isEmpty {
            VStack(alignment: .leading, spacing: Tokens.Space.m) {
                SectionHeader(title: "Recent") {
                    Button("Show Activity") { model.section = .activity }
                        .buttonStyle(.link)
                }
                ContentCard(padding: Tokens.Space.xs) {
                    VStack(spacing: 0) {
                        ForEach(Array(recent.enumerated()), id: \.element.id) { index, item in
                            ActivityRow(item: item)
                                .padding(.horizontal, Tokens.Space.m)
                                .padding(.vertical, Tokens.Space.s)
                            if index < recent.count - 1 {
                                Divider().padding(.leading, 52)
                            }
                        }
                    }
                }
            }
        }
    }
}
