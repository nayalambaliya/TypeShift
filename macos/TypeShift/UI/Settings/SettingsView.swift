import ServiceManagement
import SwiftUI
import UniformTypeIdentifiers

/// The standard macOS Settings window (⌘,). Uses system grouped forms: this is a
/// preferences surface, so it follows platform convention rather than the app's own chrome.
struct SettingsView: View {
    private enum Tab: String { case general, typing, permissions, diagnostics, about }
    @AppStorage("settings_tab") private var tab: Tab = .general

    var body: some View {
        TabView(selection: $tab) {
            GeneralSettings()
                .tabItem { Label("General", systemImage: "gearshape") }
                .tag(Tab.general)
            TypingSettings()
                .tabItem { Label("Typing", systemImage: "keyboard") }
                .tag(Tab.typing)
            PermissionSettings()
                .tabItem { Label("Permissions", systemImage: "lock.shield") }
                .tag(Tab.permissions)
            DiagnosticsSettings()
                .tabItem { Label("Diagnostics", systemImage: "stethoscope") }
                .tag(Tab.diagnostics)
            AboutSettings()
                .tabItem { Label("About", systemImage: "info.circle") }
                .tag(Tab.about)
        }
        .frame(width: 560)
        .scenePadding()
    }
}

// MARK: - General

private struct GeneralSettings: View {
    @Environment(AppModel.self) private var model
    @State private var launchAtLogin = SMAppService.mainApp.status == .enabled
    @State private var loginError: String?

    var body: some View {
        @Bindable var settings = model.settings
        Form {
            Section {
                Toggle("Open TypeShift at login", isOn: $launchAtLogin)
                    .onChange(of: launchAtLogin) { _, enabled in setLaunchAtLogin(enabled) }
                if let loginError {
                    Text(loginError)
                        .font(.callout)
                        .foregroundStyle(Tokens.Palette.error)
                }
                Toggle("TypeShift is active", isOn: $settings.engineEnabled)
            }
            Section("Appearance") {
                Picker("Theme", selection: $settings.appearance) {
                    ForEach(AppearancePreference.allCases) { Text($0.title).tag($0) }
                }
                .pickerStyle(.segmented)
            }
            Section {
                Toggle("Show progress near the cursor", isOn: $settings.showsHUD)
                Toggle("Play sounds", isOn: $settings.playsSounds)
            } header: {
                Text("Feedback")
            } footer: {
                Text("The progress capsule floats beside your text while TypeShift works. Press Esc to cancel.")
                    .foregroundStyle(.secondary)
            }
        }
        .formStyle(.grouped)
        .frame(minHeight: 360)
    }

    private func setLaunchAtLogin(_ enabled: Bool) {
        do {
            if enabled { try SMAppService.mainApp.register() } else { try SMAppService.mainApp.unregister() }
            loginError = nil
        } catch {
            loginError = "Couldn't update login item: \(error.localizedDescription)"
            launchAtLogin = SMAppService.mainApp.status == .enabled
        }
    }
}

// MARK: - Typing

private struct TypingSettings: View {
    @Environment(AppModel.self) private var model
    @State private var selectedApp: String?

    var body: some View {
        @Bindable var settings = model.settings
        Form {
            Section {
                Picker("Rewrite", selection: $settings.triggerScope) {
                    ForEach(TriggerScope.allCases) { Text($0.title).tag($0) }
                }
            } header: {
                Text("Triggers")
            } footer: {
                Text("Type a trigger such as ?fix at the end of your text. “Current paragraph” only rewrites the text since the last blank line.")
                    .foregroundStyle(.secondary)
            }
            Section {
                Toggle(isOn: $settings.hotkeyEnabled) {
                    HStack {
                        Text("Transform selection")
                        Spacer()
                        Text(GlobalHotKey.displayString)
                            .font(.system(.body, design: .rounded).weight(.medium))
                            .foregroundStyle(.secondary)
                    }
                }
            } header: {
                Text("Keyboard shortcut")
            } footer: {
                Text("Select text in any app and press the shortcut to run your default command (\(model.library.defaultCommand.trigger)).")
                    .foregroundStyle(.secondary)
            }
            Section {
                if settings.excludedBundleIDs.isEmpty {
                    Text("TypeShift works in every app.")
                        .foregroundStyle(.secondary)
                } else {
                    List(selection: $selectedApp) {
                        ForEach(settings.excludedBundleIDs, id: \.self) { id in
                            ExcludedAppRow(bundleID: id).tag(id)
                        }
                    }
                    .frame(minHeight: 90)
                    .onDeleteCommand(perform: removeSelected)
                }
                HStack {
                    Button("Add App…", systemImage: "plus", action: addApp)
                    Button("Remove", systemImage: "minus", action: removeSelected)
                        .disabled(selectedApp == nil)
                }
                .labelStyle(.titleAndIcon)
            } header: {
                Text("Ignored apps")
            } footer: {
                Text("Triggers are ignored in these apps — useful for terminals or games.")
                    .foregroundStyle(.secondary)
            }
        }
        .formStyle(.grouped)
        .frame(minHeight: 420)
    }

    private func addApp() {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.application]
        panel.directoryURL = URL(fileURLWithPath: "/Applications")
        panel.allowsMultipleSelection = true
        panel.prompt = "Ignore"
        guard panel.runModal() == .OK else { return }
        let ids = panel.urls.compactMap { Bundle(url: $0)?.bundleIdentifier }
        for id in ids where !model.settings.excludedBundleIDs.contains(id) {
            model.settings.excludedBundleIDs.append(id)
        }
    }

    private func removeSelected() {
        guard let selectedApp else { return }
        model.settings.excludedBundleIDs.removeAll { $0 == selectedApp }
        self.selectedApp = nil
    }
}

private struct ExcludedAppRow: View {
    let bundleID: String

    var body: some View {
        let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: bundleID)
        HStack(spacing: Tokens.Space.s) {
            if let url {
                Image(nsImage: NSWorkspace.shared.icon(forFile: url.path))
                    .resizable()
                    .frame(width: 20, height: 20)
            } else {
                Image(systemName: "app.dashed").frame(width: 20, height: 20)
            }
            Text(url.map { FileManager.default.displayName(atPath: $0.path).replacingOccurrences(of: ".app", with: "") } ?? bundleID)
        }
    }
}

// MARK: - Permissions

private struct PermissionSettings: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let trusted = model.permission.isTrusted
        let status = model.engine.status
        Form {
            Section {
                HStack(spacing: Tokens.Space.m) {
                    Image(systemName: trusted ? "checkmark.shield.fill" : "exclamationmark.shield.fill")
                        .font(.system(size: 28))
                        .foregroundStyle(trusted ? Tokens.Palette.success : Tokens.Palette.warning)
                        .symbolRenderingMode(.hierarchical)
                        .contentTransition(.symbolEffect(.replace))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(trusted ? "Accessibility access granted" : "Accessibility access needed")
                            .font(.headline)
                        Text(trusted
                             ? "TypeShift can read the text field you're typing in and replace your text."
                             : "TypeShift needs Accessibility access to see triggers and replace text. It never reads password fields.")
                            .font(.callout)
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(.vertical, Tokens.Space.xs)
                .accessibilityElement(children: .combine)

                HStack {
                    Button("Open Privacy & Security") { model.permission.openSystemSettings() }
                    if !trusted {
                        Button("Request Access") { model.permission.requestPrompt() }
                    }
                    Spacer()
                    Button("Relaunch TypeShift") { AccessibilityPermission.relaunch() }
                }
            }
            if status == .tapUnavailable {
                Section {
                    Label("macOS reports access as granted but isn't delivering key events. This happens after reinstalling. Relaunch TypeShift; if it persists, remove TypeShift from the Accessibility list and add it again.",
                          systemImage: "exclamationmark.triangle.fill")
                        .foregroundStyle(Tokens.Palette.warning)
                }
            }
            Section("Privacy") {
                LabeledContent("Text you type", value: "Sent only to your AI provider")
                LabeledContent("API keys", value: "Stored on this Mac")
                LabeledContent("Secure fields", value: "Never read")
            }
        }
        .formStyle(.grouped)
        .frame(minHeight: 360)
    }
}

// MARK: - Diagnostics

private struct DiagnosticsSettings: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        VStack(alignment: .leading, spacing: Tokens.Space.m) {
            HStack {
                Text("Engine events")
                    .font(.headline)
                Spacer()
                Button("Copy", systemImage: "doc.on.doc") { Clipboard.copy(model.log.exportText) }
                    .disabled(model.log.entries.isEmpty)
                Button("Clear", systemImage: "trash") { model.log.clear() }
                    .disabled(model.log.entries.isEmpty)
            }
            .labelStyle(.titleAndIcon)

            List(model.log.entries.reversed()) { entry in
                HStack(alignment: .firstTextBaseline, spacing: Tokens.Space.s) {
                    Image(systemName: symbol(entry.level))
                        .foregroundStyle(color(entry.level))
                        .accessibilityLabel(entry.level.rawValue)
                    Text(entry.date, format: .dateTime.hour().minute().second())
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(.secondary)
                    Text(entry.message)
                        .font(.callout)
                        .textSelection(.enabled)
                }
            }
            .listStyle(.bordered(alternatesRowBackgrounds: true))
            .overlay {
                if model.log.entries.isEmpty {
                    ContentUnavailableView("No events yet", systemImage: "waveform.path.ecg",
                                           description: Text("Type a trigger in any app and events will appear here."))
                }
            }
            Text("The log contains events and timings only — never the text you type or your API keys.")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .frame(minHeight: 420)
    }

    private func symbol(_ level: DiagnosticsLog.Entry.Level) -> String {
        switch level {
        case .info: "info.circle"
        case .warning: "exclamationmark.triangle"
        case .error: "xmark.octagon"
        }
    }

    private func color(_ level: DiagnosticsLog.Entry.Level) -> Color {
        switch level {
        case .info: Tokens.Palette.textTertiary
        case .warning: Tokens.Palette.warning
        case .error: Tokens.Palette.error
        }
    }
}

// MARK: - About

private struct AboutSettings: View {
    var body: some View {
        VStack(spacing: Tokens.Space.m) {
            Image(nsImage: NSApp.applicationIconImage)
                .resizable()
                .frame(width: 96, height: 96)
                .accessibilityHidden(true)
            Text("TypeShift")
                .textStyle(Tokens.Typography.title)
            Text("Version \(Bundle.main.shortVersion) (\(Bundle.main.buildNumber))")
                .foregroundStyle(.secondary)
            Text("Rewrite text anywhere on your Mac. Type a trigger like ?fix at the end of your text.")
                .multilineTextAlignment(.center)
                .foregroundStyle(.secondary)
                .frame(maxWidth: 360)
            if let url = URL(string: "https://github.com/nayalambaliya/TypeShift") {
                Link("TypeShift on GitHub", destination: url)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 320)
    }
}
