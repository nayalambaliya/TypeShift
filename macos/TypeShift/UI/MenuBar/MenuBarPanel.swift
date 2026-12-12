import SwiftUI

/// The menu bar item's label. It is always alive, so it is also where the app captures
/// `openWindow` for non-view code (onboarding at first launch, HUD actions).
struct MenuBarLabel: View {
    @Environment(AppModel.self) private var model
    @Environment(\.openWindow) private var openWindow

    var body: some View {
        let busy = model.engine.isBusy
        let paused = model.engine.status != .ready && !busy
        Image(systemName: "character.cursor.ibeam")
            .symbolEffect(.pulse, options: .repeating, isActive: busy)
            .opacity(paused ? 0.55 : 1)
            .accessibilityLabel(busy ? "TypeShift, working" : "TypeShift, \(model.engine.status.title)")
            .onAppear { model.openWindowAction = openWindow }
    }
}

/// The menu bar window: status, quick transforms for the app you were just in, recent results.
struct MenuBarPanel: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss

    private static let quickIDs = ["fix", "improve", "shorter", "formal", "casual", "emoji"]

    var body: some View {
        VStack(alignment: .leading, spacing: Tokens.Space.m) {
            header
            quickActions
            recent
            Divider().padding(.horizontal, -Tokens.Space.l)
            footer
        }
        .padding(Tokens.Space.l)
        .frame(width: 320)
    }

    // MARK: Header

    private var header: some View {
        @Bindable var settings = model.settings
        let status = model.engine.status
        return HStack(spacing: Tokens.Space.s) {
            Image(nsImage: NSApp.applicationIconImage)
                .resizable()
                .frame(width: 30, height: 30)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 1) {
                Text("TypeShift")
                    .textStyle(Tokens.Typography.heading)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                HStack(spacing: Tokens.Space.xs) {
                    StatusDot(color: statusColor(status), pulsing: model.engine.isBusy)
                    Text(model.engine.workingTitle.map { "\($0)…" } ?? status.title)
                        .textStyle(Tokens.Typography.caption)
                        .foregroundStyle(Tokens.Palette.textSecondary)
                        .contentTransition(.opacity)
                }
            }
            Spacer()
            Toggle("Active", isOn: $settings.engineEnabled)
                .toggleStyle(.switch)
                .labelsHidden()
                .controlSize(.small)
                .help(settings.engineEnabled ? "Pause TypeShift (⌘⇧P)" : "Resume TypeShift (⌘⇧P)")
                .accessibilityLabel("TypeShift active")
        }
        .accessibilityElement(children: .contain)
    }

    // MARK: Quick actions

    @ViewBuilder
    private var quickActions: some View {
        let appName = model.engine.lastExternalApp?.localizedName
        VStack(alignment: .leading, spacing: Tokens.Space.s) {
            HStack {
                Text(appName.map { "Transform selection in \($0)" } ?? "Transform selection")
                    .textStyle(Tokens.Typography.label)
                    .foregroundStyle(Tokens.Palette.textSecondary)
                    .lineLimit(1)
                Spacer()
                Menu {
                    ForEach(model.library.sections(), id: \.category.id) { section in
                        Section(section.category.title) {
                            ForEach(section.commands) { command in
                                Button(command.title, systemImage: command.symbol) { run(command.id) }
                            }
                        }
                    }
                } label: {
                    Text("All")
                }
                .menuStyle(.borderlessButton)
                .menuIndicator(.visible)
                .fixedSize()
                .help("All commands")
            }
            GlassEffectContainer(spacing: Tokens.Space.s) {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: Tokens.Space.s), count: 3), spacing: Tokens.Space.s) {
                    ForEach(Self.quickIDs.compactMap(model.library.command(id:))) { command in
                        QuickCommandButton(command: command) { run(command.id) }
                    }
                }
            }
            .disabled(model.engine.status != .ready || model.engine.isBusy)
        }
    }

    // MARK: Recent

    @ViewBuilder
    private var recent: some View {
        let items = Array(model.activity.succeeded.prefix(3))
        if !items.isEmpty {
            VStack(alignment: .leading, spacing: Tokens.Space.xs) {
                Text("Recent")
                    .textStyle(Tokens.Typography.label)
                    .foregroundStyle(Tokens.Palette.textSecondary)
                ForEach(items) { item in
                    Button {
                        if let result = item.result { model.copy(result, label: "result") }
                    } label: {
                        HStack(spacing: Tokens.Space.s) {
                            Image(systemName: item.symbol)
                                .frame(width: 18)
                                .foregroundStyle(Tokens.Palette.accent)
                                .symbolRenderingMode(.hierarchical)
                            Text(item.result ?? item.original)
                                .lineLimit(1)
                                .truncationMode(.tail)
                                .foregroundStyle(Tokens.Palette.textPrimary)
                            Spacer(minLength: Tokens.Space.s)
                            Image(systemName: "doc.on.doc")
                                .foregroundStyle(Tokens.Palette.textTertiary)
                                .imageScale(.small)
                        }
                        .textStyle(Tokens.Typography.callout)
                        .padding(.vertical, Tokens.Space.xs)
                        .padding(.horizontal, Tokens.Space.s)
                        .contentShape(.rect(cornerRadius: Tokens.Radius.s))
                    }
                    .buttonStyle(MenuRowButtonStyle())
                    .help("Copy result")
                    .accessibilityLabel("\(item.commandTitle): \(item.result ?? ""). Copy")
                }
            }
        }
    }

    // MARK: Footer

    private var footer: some View {
        HStack(spacing: Tokens.Space.xs) {
            Button("Open TypeShift") {
                dismiss()
                model.show(model.section)
            }
            .keyboardShortcut("o")
            Spacer()
            SettingsLink {
                Image(systemName: "gearshape")
            }
            .help("Settings (⌘,)")
            .accessibilityLabel("Settings")
            Button {
                NSApp.terminate(nil)
            } label: {
                Image(systemName: "power")
            }
            .keyboardShortcut("q")
            .help("Quit TypeShift (⌘Q)")
            .accessibilityLabel("Quit TypeShift")
        }
        .buttonStyle(MenuRowButtonStyle())
        .textStyle(Tokens.Typography.callout)
    }

    // MARK: Helpers

    private func run(_ id: String) {
        dismiss()
        model.engine.transformSelection(commandID: id, source: .menu)
    }

    private func statusColor(_ status: TransformEngine.Status) -> Color {
        switch status {
        case .ready: Tokens.Palette.success
        case .paused: Tokens.Palette.textTertiary
        default: Tokens.Palette.warning
        }
    }
}

/// One of the six quick transforms: an interactive glass tile.
private struct QuickCommandButton: View {
    let command: Command
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: Tokens.Space.xs) {
                Image(systemName: command.symbol)
                    .font(.system(size: 16, weight: .medium))
                    .symbolRenderingMode(.hierarchical)
                    .foregroundStyle(Tokens.Palette.accent)
                Text(command.title)
                    .textStyle(Tokens.Typography.caption)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
            }
            .frame(maxWidth: .infinity, minHeight: 52)
            .contentShape(.rect(cornerRadius: Tokens.Radius.m))
        }
        .buttonStyle(.plain)
        .glassEffect(.regular.interactive(), in: .rect(cornerRadius: Tokens.Radius.m))
        .help("\(command.subtitle) (\(command.trigger))")
        .accessibilityLabel(command.title)
        .accessibilityHint("Transforms the selected text in the app you were using")
    }
}

/// Borderless row/icon button with a quiet hover highlight, like native menu rows.
private struct MenuRowButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        RowBody(configuration: configuration)
    }

    private struct RowBody: View {
        let configuration: ButtonStyleConfiguration
        @State private var hovering = false
        @Environment(\.isEnabled) private var isEnabled

        var body: some View {
            configuration.label
                .padding(.horizontal, Tokens.Space.xs)
                .padding(.vertical, Tokens.Space.xxs)
                .background {
                    RoundedRectangle(cornerRadius: Tokens.Radius.s, style: .continuous)
                        .fill(Tokens.Palette.textPrimary.opacity(configuration.isPressed ? 0.12 : hovering ? 0.07 : 0))
                }
                .opacity(isEnabled ? 1 : 0.45)
                .onHover { hovering = $0 }
                .animation(.easeOut(duration: Tokens.Motion.fast), value: hovering)
        }
    }
}
