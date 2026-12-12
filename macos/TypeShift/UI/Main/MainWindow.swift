import SwiftUI

struct MainWindow: View {
    @Environment(AppModel.self) private var model
    @Environment(\.openWindow) private var openWindow

    var body: some View {
        @Bindable var model = model
        NavigationSplitView {
            Sidebar(selection: $model.section)
                .navigationSplitViewColumnWidth(min: 200, ideal: Tokens.Layout.sidebarWidth, max: 300)
        } detail: {
            detail
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background { AtmosphereBackground().backgroundExtensionEffect() }
        }
        .overlay { ToastOverlay(center: model.toasts) }
        .frame(minWidth: 760, minHeight: 500)
        .onAppear { model.openWindowAction = openWindow }
    }

    @ViewBuilder
    private var detail: some View {
        switch model.section {
        case .home: HomeView()
        case .commands: CommandsView()
        case .activity: ActivityView()
        case .providers: ProvidersView()
        }
    }
}

struct Sidebar: View {
    @Binding var selection: AppSection
    @Environment(AppModel.self) private var model

    var body: some View {
        List(selection: Binding(get: { selection }, set: { if let s = $0 { selection = s } })) {
            ForEach(AppSection.allCases) { section in
                Label(section.title, systemImage: section.symbol)
                    .badge(section == .activity ? model.activity.todayCount : 0)
                    .tag(section)
            }
        }
        .listStyle(.sidebar)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            EngineStatusCard()
                .padding(Tokens.Space.m)
        }
    }
}

/// Live engine state + the one action that fixes it.
struct EngineStatusCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let status = model.engine.status
        VStack(alignment: .leading, spacing: Tokens.Space.s) {
            HStack(spacing: Tokens.Space.s) {
                StatusDot(color: color(for: status), pulsing: model.engine.isBusy)
                Text(model.engine.workingTitle.map { "\($0)…" } ?? status.title)
                    .textStyle(Tokens.Typography.label)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .lineLimit(2)
                    .contentTransition(.opacity)
            }
            if let action = action(for: status) {
                Button(action.title, action: action.run)
                    .buttonStyle(.glass)
                    .controlSize(.small)
            } else {
                Text("Shortcut \(GlobalHotKey.displayString) transforms a selection")
                    .textStyle(Tokens.Typography.caption)
                    .foregroundStyle(Tokens.Palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(Tokens.Space.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .glassSurface(.subtle)
        .motion(Tokens.Motion.smooth, value: status)
        .accessibilityElement(children: .contain)
        .accessibilityLabel("TypeShift status: \(status.title)")
    }

    private func color(for status: TransformEngine.Status) -> Color {
        switch status {
        case .ready: Tokens.Palette.success
        case .paused: Tokens.Palette.textTertiary
        case .needsProvider, .needsPermission, .tapUnavailable: Tokens.Palette.warning
        }
    }

    private struct StatusAction {
        let title: String
        let run: () -> Void
    }

    private func action(for status: TransformEngine.Status) -> StatusAction? {
        switch status {
        case .needsPermission:
            StatusAction(title: "Grant Access") {
                model.permission.requestPrompt()
                model.permission.openSystemSettings()
            }
        case .tapUnavailable:
            StatusAction(title: "Relaunch") { AccessibilityPermission.relaunch() }
        case .paused:
            StatusAction(title: "Resume") { model.settings.engineEnabled = true }
        case .needsProvider:
            StatusAction(title: "Add Provider") { model.section = .providers }
        case .ready:
            nil
        }
    }
}
