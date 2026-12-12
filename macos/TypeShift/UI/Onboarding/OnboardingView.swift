import SwiftUI

/// First-run setup: what TypeShift does → Accessibility → AI provider → try it.
/// Each step shows live state, so the user sees the result of what they just did.
struct OnboardingView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismissWindow) private var dismissWindow
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var step: Step = .welcome
    @State private var forward = true

    enum Step: Int, CaseIterable {
        case welcome, access, provider, tryIt

        var title: String {
            switch self {
            case .welcome: "Welcome"
            case .access: "Access"
            case .provider: "AI"
            case .tryIt: "Try it"
            }
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            StepIndicator(current: step)
                .padding(.top, Tokens.Space.xl)

            ZStack {
                content
                    .id(step)
                    .transition(reduceMotion ? .opacity : .asymmetric(
                        insertion: .move(edge: forward ? .trailing : .leading).combined(with: .opacity),
                        removal: .move(edge: forward ? .leading : .trailing).combined(with: .opacity)))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .padding(.horizontal, Tokens.Space.xxxl)
            .clipped()

            navigation
                .padding(.horizontal, Tokens.Space.xxl)
                .padding(.bottom, Tokens.Space.xl)
        }
        .frame(width: 640, height: 560)
        .background { AtmosphereBackground(intensity: 1.2) }
        .onAppear { model.permission.refresh() }
    }

    @ViewBuilder
    private var content: some View {
        switch step {
        case .welcome: WelcomeStep()
        case .access: AccessStep()
        case .provider: ProviderStep()
        case .tryIt: TryItStep()
        }
    }

    private var navigation: some View {
        HStack {
            if step != .welcome {
                Button("Back") { go(-1) }
                    .buttonStyle(.glass)
                    .keyboardShortcut(.leftArrow, modifiers: .command)
            }
            Spacer()
            if step == .access && !model.permission.isTrusted || step == .provider && !model.settings.isProviderReady {
                Button("Skip for Now") { go(1) }
                    .buttonStyle(.borderless)
                    .foregroundStyle(Tokens.Palette.textSecondary)
            }
            Button(step == .tryIt ? "Start Using TypeShift" : "Continue") {
                step == .tryIt ? finish() : go(1)
            }
            .buttonStyle(.glassProminent)
            .keyboardShortcut(.defaultAction)
            .disabled(!canContinue)
        }
        .controlSize(.large)
    }

    private var canContinue: Bool {
        switch step {
        case .access: model.permission.isTrusted
        case .provider: model.settings.isProviderReady
        default: true
        }
    }

    private func go(_ delta: Int) {
        guard let next = Step(rawValue: step.rawValue + delta) else { return }
        forward = delta > 0
        withMotion(Tokens.Motion.smooth) { step = next }
    }

    private func finish() {
        model.settings.onboardingCompleted = true
        model.log.info("Onboarding completed")
        dismissWindow(id: WindowID.onboarding)
    }
}

// MARK: - Step indicator

private struct StepIndicator: View {
    let current: OnboardingView.Step

    var body: some View {
        HStack(spacing: Tokens.Space.s) {
            ForEach(OnboardingView.Step.allCases, id: \.self) { step in
                Capsule()
                    .fill(step.rawValue <= current.rawValue ? Tokens.Palette.accent : Tokens.Palette.separator)
                    .frame(width: step == current ? 28 : 8, height: 8)
            }
        }
        .motion(Tokens.Motion.snappy, value: current)
        .accessibilityElement()
        .accessibilityLabel("Step \(current.rawValue + 1) of \(OnboardingView.Step.allCases.count): \(current.title)")
    }
}

// MARK: - Step scaffold

private struct StepLayout<Content: View>: View {
    let symbol: String
    let title: String
    let detail: String
    @ViewBuilder var content: Content

    var body: some View {
        VStack(spacing: Tokens.Space.l) {
            Spacer(minLength: Tokens.Space.l)
            Image(systemName: symbol)
                .font(.system(size: 34, weight: .medium))
                .symbolRenderingMode(.hierarchical)
                .foregroundStyle(Tokens.Palette.accent)
                .frame(width: 72, height: 72)
                .glassEffect(.regular, in: .circle)
                .accessibilityHidden(true)
            VStack(spacing: Tokens.Space.s) {
                Text(title)
                    .textStyle(Tokens.Typography.title)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .accessibilityAddTraits(.isHeader)
                Text(detail)
                    .textStyle(Tokens.Typography.body)
                    .foregroundStyle(Tokens.Palette.textSecondary)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: Tokens.Layout.readableLineWidth - 160)
                    .fixedSize(horizontal: false, vertical: true)
            }
            content
            Spacer(minLength: Tokens.Space.l)
        }
        .frame(maxWidth: .infinity)
    }
}

// MARK: - Welcome

private struct WelcomeStep: View {
    var body: some View {
        StepLayout(symbol: "character.cursor.ibeam",
                   title: "Rewrite text anywhere",
                   detail: "Type a command at the end of your text in any app. TypeShift replaces it in place.") {
            TriggerDemo()
                .padding(.top, Tokens.Space.s)
        }
    }
}

/// A looping before → after demo of a typed trigger. Static when Reduce Motion is on.
private struct TriggerDemo: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var showResult = false

    private let before = "i think we shud meet tmrw to discus the plan"
    private let after = "I think we should meet tomorrow to discuss the plan."

    var body: some View {
        HStack(spacing: 0) {
            if showResult {
                Text(after)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .transition(.materialize)
            } else {
                Group {
                    Text(before).foregroundStyle(Tokens.Palette.textPrimary)
                        + Text(" ?fix").foregroundStyle(Tokens.Palette.accent).fontWeight(.semibold)
                }
                .transition(.materialize)
            }
        }
        .textStyle(Tokens.Typography.body)
        .lineLimit(1)
        .padding(.horizontal, Tokens.Space.l)
        .padding(.vertical, Tokens.Space.m)
        .frame(width: 460)
        .glassSurface(.subtle, cornerRadius: Tokens.Radius.m)
        .accessibilityElement()
        .accessibilityLabel("Example: typing \(before) question mark fix becomes \(after)")
        .task {
            guard !reduceMotion else { showResult = true; return }
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(2.2))
                withMotion(Tokens.Motion.smooth) { showResult.toggle() }
            }
        }
    }
}

// MARK: - Accessibility

private struct AccessStep: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let trusted = model.permission.isTrusted
        StepLayout(symbol: trusted ? "checkmark.shield" : "lock.shield",
                   title: trusted ? "Access granted" : "Allow Accessibility access",
                   detail: trusted
                    ? "TypeShift can now see triggers and replace your text."
                    : "macOS asks you to approve apps that work with text in other apps. TypeShift never reads password fields, and your text goes only to the AI provider you choose.") {
            if trusted {
                Label("You're all set", systemImage: "checkmark.circle.fill")
                    .textStyle(Tokens.Typography.heading)
                    .foregroundStyle(Tokens.Palette.success)
                    .transition(.materialize)
            } else {
                VStack(spacing: Tokens.Space.m) {
                    Button("Open System Settings") {
                        model.permission.requestPrompt()
                        model.permission.openSystemSettings()
                    }
                    .buttonStyle(.glassProminent)
                    .controlSize(.large)
                    Text("Turn on TypeShift under Privacy & Security › Accessibility. This page updates automatically.")
                        .textStyle(Tokens.Typography.caption)
                        .foregroundStyle(Tokens.Palette.textTertiary)
                        .multilineTextAlignment(.center)
                    HStack(spacing: Tokens.Space.xs) {
                        ProgressView().controlSize(.small)
                        Text("Waiting for access…")
                            .textStyle(Tokens.Typography.caption)
                            .foregroundStyle(Tokens.Palette.textSecondary)
                    }
                }
            }
        }
        .motion(Tokens.Motion.lively, value: trusted)
    }
}

// MARK: - Provider

private struct ProviderStep: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        @Bindable var settings = model.settings
        VStack(spacing: Tokens.Space.l) {
            VStack(spacing: Tokens.Space.s) {
                Text("Connect an AI provider")
                    .textStyle(Tokens.Typography.title)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .accessibilityAddTraits(.isHeader)
                Text("Groq is free and fast. You can switch providers any time.")
                    .textStyle(Tokens.Typography.body)
                    .foregroundStyle(Tokens.Palette.textSecondary)
            }
            .padding(.top, Tokens.Space.xl)
            Picker("Provider", selection: $settings.providerID) {
                ForEach(ProviderCatalog.all) { Text($0.name).tag($0.id) }
            }
            .frame(maxWidth: 280)
            ProviderConfigCard(preset: settings.activeProvider)
                .id(settings.providerID)
            Spacer(minLength: 0)
        }
    }
}

// MARK: - Try it

private struct TryItStep: View {
    var body: some View {
        VStack(spacing: Tokens.Space.l) {
            VStack(spacing: Tokens.Space.s) {
                Text("Try it here")
                    .textStyle(Tokens.Typography.title)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .accessibilityAddTraits(.isHeader)
                Text("Add ?fix to the end and pause. Then try it in Mail, Notes, Slack or your browser.")
                    .textStyle(Tokens.Typography.body)
                    .foregroundStyle(Tokens.Palette.textSecondary)
                    .multilineTextAlignment(.center)
            }
            .padding(.top, Tokens.Space.xl)
            PlaygroundCard(compact: true, initialText: "hey can u send me the report by tmrw, thx")
            HStack(spacing: Tokens.Space.l) {
                Label("\(GlobalHotKey.displayString) transforms a selection", systemImage: "keyboard")
                Label("?undo reverts", systemImage: "arrow.uturn.backward")
            }
            .textStyle(Tokens.Typography.caption)
            .foregroundStyle(Tokens.Palette.textSecondary)
            Spacer(minLength: 0)
        }
    }
}
