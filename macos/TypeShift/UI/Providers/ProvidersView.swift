import SwiftUI

struct ProvidersView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Tokens.Space.xl) {
                SectionHeader(title: "AI Provider",
                              detail: "TypeShift works with any OpenAI-compatible service, including models running on your own machine. Keys are stored only on this Mac.")
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 190), spacing: Tokens.Space.m)], spacing: Tokens.Space.m) {
                    ForEach(ProviderCatalog.all) { preset in
                        ProviderTile(preset: preset,
                                     selected: model.settings.providerID == preset.id,
                                     configured: model.settings.isConfigured(preset)) {
                            withMotion(Tokens.Motion.snappy) { model.settings.providerID = preset.id }
                        }
                    }
                }
                ProviderConfigCard(preset: model.settings.activeProvider)
                    .id(model.settings.providerID)
                    .transition(.materialize)
                CreativityCard()
            }
            .padding(.horizontal, Tokens.Space.xxl)
            .padding(.vertical, Tokens.Space.xl)
            .frame(maxWidth: Tokens.Layout.contentMaxWidth + 80)
            .frame(maxWidth: .infinity)
        }
        .navigationTitle("AI Provider")
    }
}

private struct ProviderTile: View {
    let preset: ProviderPreset
    let selected: Bool
    let configured: Bool
    let action: () -> Void

    private var statusText: String {
        switch (configured, preset.needsKey) {
        case (true, true): "Key added"
        case (true, false): "No key needed"
        case (false, true): "Needs a key"
        case (false, false): "Needs a server URL"
        }
    }

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: Tokens.Space.xs) {
                HStack {
                    Text(preset.name)
                        .textStyle(Tokens.Typography.heading)
                        .foregroundStyle(Tokens.Palette.textPrimary)
                    Spacer()
                    Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                        .foregroundStyle(selected ? Tokens.Palette.accent : Tokens.Palette.textTertiary)
                        .contentTransition(.symbolEffect(.replace))
                        .accessibilityHidden(true)
                }
                Text(preset.tagline)
                    .textStyle(Tokens.Typography.callout)
                    .foregroundStyle(Tokens.Palette.textSecondary)
                    .lineLimit(2, reservesSpace: true)
                Label(statusText, systemImage: configured ? "checkmark" : "key")
                    .textStyle(Tokens.Typography.caption)
                    .foregroundStyle(configured ? Tokens.Palette.success : Tokens.Palette.textTertiary)
            }
            .padding(Tokens.Space.l)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .buttonStyle(TileButtonStyle(selected: selected))
        .accessibilityAddTraits(selected ? .isSelected : [])
        .accessibilityLabel("\(preset.name), \(configured ? "ready" : "not set up")")
    }
}

struct ProviderConfigCard: View {
    let preset: ProviderPreset
    @Environment(AppModel.self) private var model
    @State private var apiKey = ""
    @State private var modelName = ""
    @State private var endpoint = ""
    @State private var revealKey = false
    @State private var test: TestState = .idle

    private enum TestState: Equatable {
        case idle, running, success(String), failure(String)
    }

    var body: some View {
        ContentCard(padding: Tokens.Space.xl) {
            VStack(alignment: .leading, spacing: Tokens.Space.l) {
                HStack {
                    Text("\(preset.name) settings")
                        .textStyle(Tokens.Typography.heading)
                        .foregroundStyle(Tokens.Palette.textPrimary)
                    Spacer()
                    if let url = URL(string: preset.keyURL), !preset.keyURL.isEmpty {
                        Link(destination: url) {
                            Label(preset.needsKey ? "Get an API key" : "Learn more", systemImage: "arrow.up.right")
                                .textStyle(Tokens.Typography.callout)
                        }
                    }
                }

                Grid(alignment: .leadingFirstTextBaseline, horizontalSpacing: Tokens.Space.l, verticalSpacing: Tokens.Space.m) {
                    if preset.needsKey || preset.editableEndpoint {
                        GridRow {
                            fieldLabel("API key")
                            HStack(spacing: Tokens.Space.s) {
                                Group {
                                    if revealKey {
                                        TextField("API key", text: $apiKey, prompt: Text(preset.keyHint))
                                    } else {
                                        SecureField("API key", text: $apiKey, prompt: Text(preset.keyHint))
                                    }
                                }
                                .textFieldStyle(.roundedBorder)
                                .font(Tokens.Typography.mono.monoFont)
                                .onSubmit(save)
                                Button(revealKey ? "Hide" : "Show", systemImage: revealKey ? "eye.slash" : "eye") { revealKey.toggle() }
                                    .labelStyle(.iconOnly)
                                    .buttonStyle(.borderless)
                                    .help(revealKey ? "Hide key" : "Show key")
                            }
                        }
                    }
                    GridRow {
                        fieldLabel("Model")
                        TextField("Model", text: $modelName, prompt: Text(preset.model.isEmpty ? "model-name" : preset.model))
                            .textFieldStyle(.roundedBorder)
                            .onSubmit(save)
                    }
                    if preset.editableEndpoint {
                        GridRow {
                            fieldLabel("Server URL")
                            TextField("Server URL", text: $endpoint, prompt: Text("http://localhost:11434/v1/chat/completions"))
                                .textFieldStyle(.roundedBorder)
                                .onSubmit(save)
                        }
                    }
                }

                HStack(spacing: Tokens.Space.m) {
                    Button("Save & Test") {
                        save()
                        runTest()
                    }
                    .buttonStyle(.glassProminent)
                    .disabled(test == .running)
                    .keyboardShortcut(.return, modifiers: .command)
                    testStatus
                    Spacer(minLength: 0)
                }
            }
        }
        .onAppear(perform: load)
        .onDisappear(perform: save)
    }

    private func fieldLabel(_ text: String) -> some View {
        Text(text)
            .textStyle(Tokens.Typography.label)
            .foregroundStyle(Tokens.Palette.textSecondary)
            .gridColumnAlignment(.trailing)
    }

    @ViewBuilder
    private var testStatus: some View {
        switch test {
        case .idle:
            EmptyView()
        case .running:
            HStack(spacing: Tokens.Space.xs) {
                ProgressView().controlSize(.small)
                Text("Testing…").textStyle(Tokens.Typography.callout).foregroundStyle(Tokens.Palette.textSecondary)
            }
        case .success(let detail):
            Label(detail, systemImage: "checkmark.circle.fill")
                .textStyle(Tokens.Typography.callout)
                .foregroundStyle(Tokens.Palette.success)
                .transition(.materialize)
        case .failure(let message):
            Label(message, systemImage: "xmark.octagon.fill")
                .textStyle(Tokens.Typography.callout)
                .foregroundStyle(Tokens.Palette.error)
                .lineLimit(2)
                .transition(.materialize)
        }
    }

    private func load() {
        apiKey = model.settings.apiKey(for: preset)
        let stored = model.settings.model(for: preset)
        modelName = stored == preset.model ? "" : stored
        let ep = model.settings.endpoint(for: preset)
        endpoint = ep == preset.endpoint ? "" : ep
        if preset.editableEndpoint && endpoint.isEmpty { endpoint = preset.endpoint }
    }

    private func save() {
        model.settings.setAPIKey(apiKey, for: preset)
        model.settings.setModel(modelName, for: preset)
        if preset.editableEndpoint { model.settings.setEndpoint(endpoint, for: preset) }
    }

    private func runTest() {
        withMotion(Tokens.Motion.snappy) { test = .running }
        let config = model.settings.config(for: preset)
        Task {
            do {
                let elapsed = try await ProviderClient().testConnection(config: config)
                let ms = Int(elapsed.components.seconds) * 1000 + Int(elapsed.components.attoseconds / 1_000_000_000_000_000)
                withMotion(Tokens.Motion.lively) { test = .success("Connected · \(ms) ms") }
                model.log.info("Provider test OK (\(preset.name), \(ms) ms)")
            } catch {
                let message = (error as? ProviderError)?.errorDescription ?? error.localizedDescription
                withMotion(Tokens.Motion.snappy) { test = .failure(message) }
                model.log.warning("Provider test failed (\(preset.name)): \(message)")
            }
        }
    }
}

private struct CreativityCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        @Bindable var settings = model.settings
        ContentCard(padding: Tokens.Space.xl) {
            VStack(alignment: .leading, spacing: Tokens.Space.m) {
                HStack {
                    Text("Response style")
                        .textStyle(Tokens.Typography.heading)
                        .foregroundStyle(Tokens.Palette.textPrimary)
                    Spacer()
                    Text(label(for: settings.temperature))
                        .textStyle(Tokens.Typography.label)
                        .foregroundStyle(Tokens.Palette.accent)
                        .contentTransition(.opacity)
                }
                Slider(value: $settings.temperature, in: ProviderCatalog.temperatureRange, step: 0.1) {
                    Text("Response style")
                } minimumValueLabel: {
                    Text("Precise").textStyle(Tokens.Typography.caption)
                } maximumValueLabel: {
                    Text("Creative").textStyle(Tokens.Typography.caption)
                }
                .accessibilityValue(Text(verbatim: "\(label(for: settings.temperature)), " + String(format: "%.1f", settings.temperature)))
                Text("Lower keeps fixes faithful to your words. Higher gives more varied rewrites.")
                    .textStyle(Tokens.Typography.caption)
                    .foregroundStyle(Tokens.Palette.textSecondary)
            }
        }
    }

    private func label(for t: Double) -> String {
        switch t {
        case ..<0.35: "Precise"
        case ..<0.9: "Balanced"
        default: "Creative"
        }
    }
}
