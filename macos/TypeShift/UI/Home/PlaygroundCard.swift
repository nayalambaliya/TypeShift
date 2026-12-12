import SwiftUI

/// Try commands without leaving TypeShift. Typing a trigger runs it, exactly like in other apps;
/// the quick buttons run a command on whatever is in the box.
struct PlaygroundCard: View {
    var compact = false
    var initialText = ""

    @Environment(AppModel.self) private var model
    @State private var text = ""
    @State private var previous: String?
    @State private var runningTitle: String?
    @State private var errorMessage: String?
    @State private var task: Task<Void, Never>?
    @FocusState private var focused: Bool

    private var quickCommands: [Command] {
        ["fix", "improve", "shorter", "formal"].compactMap { model.library.command(id: $0) }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: Tokens.Space.m) {
            if !compact {
                SectionHeader(title: "Playground", detail: "Type a sentence and finish it with a command — try “this are a great idea ?fix”.")
            }
            editor
            HStack(spacing: Tokens.Space.s) {
                ForEach(quickCommands) { command in
                    Button {
                        run(TransformRequest(commandID: command.id, title: command.title, symbol: command.symbol, instruction: command.instruction),
                            body: text)
                    } label: {
                        Label(command.title, systemImage: command.symbol)
                    }
                    .buttonStyle(.glass)
                    .controlSize(.small)
                    .disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || runningTitle != nil)
                }
                Spacer(minLength: 0)
                if previous != nil, runningTitle == nil {
                    Button("Undo", systemImage: "arrow.uturn.backward") {
                        if let previous { withMotion(Tokens.Motion.smooth) { text = previous } }
                        previous = nil
                    }
                    .buttonStyle(.borderless)
                    .controlSize(.small)
                    .transition(.opacity)
                }
            }
        }
        .onAppear { if text.isEmpty { text = initialText } }
        .onChange(of: text) { _, newValue in detectTrigger(in: newValue) }
        .onDisappear { task?.cancel() }
    }

    private var editor: some View {
        ZStack(alignment: .topLeading) {
            TextEditor(text: $text)
                .font(Tokens.Typography.body.font)
                .scrollContentBackground(.hidden)
                .focused($focused)
                .padding(Tokens.Space.s)
                .frame(minHeight: compact ? 90 : 120, maxHeight: 220)
                .disabled(runningTitle != nil)
                .accessibilityLabel("Playground text")
            if text.isEmpty {
                Text("Write something, then add ?fix, ?formal, ?tldr…")
                    .textStyle(Tokens.Typography.body)
                    .foregroundStyle(Tokens.Palette.textTertiary)
                    .padding(.horizontal, Tokens.Space.m + 1)
                    .padding(.vertical, Tokens.Space.s + 1)
                    .allowsHitTesting(false)
            }
        }
        .glassSurface(.subtle)
        .overlay(alignment: .bottomTrailing) { status.padding(Tokens.Space.s) }
        .overlay {
            RoundedRectangle(cornerRadius: Tokens.Radius.m, style: .continuous)
                .strokeBorder(Tokens.Palette.focusRing.opacity(focused ? 0.6 : 0), lineWidth: Tokens.Interaction.focusRingWidth)
                .allowsHitTesting(false)
        }
        .motion(Tokens.Motion.snappy, value: focused)
    }

    @ViewBuilder
    private var status: some View {
        if let runningTitle {
            HStack(spacing: Tokens.Space.xs) {
                ProgressView().controlSize(.small)
                Text("\(runningTitle)…")
                    .textStyle(Tokens.Typography.caption)
                    .foregroundStyle(Tokens.Palette.textSecondary)
            }
            .padding(.horizontal, Tokens.Space.s)
            .padding(.vertical, Tokens.Space.xs)
            .glassSurface(.floating, in: Capsule(style: .continuous))
            .transition(.materialize)
        } else if let errorMessage {
            Label(errorMessage, systemImage: "exclamationmark.triangle.fill")
                .textStyle(Tokens.Typography.caption)
                .foregroundStyle(Tokens.Palette.warning)
                .padding(.horizontal, Tokens.Space.s)
                .padding(.vertical, Tokens.Space.xs)
                .glassSurface(.floating, in: Capsule(style: .continuous))
                .transition(.materialize)
        }
    }

    private func detectTrigger(in value: String) {
        guard runningTitle == nil, let match = model.library.parser.match(in: value, scope: .field),
              case .transform(let request) = match.action else { return }
        run(request, body: match.body)
    }

    private func run(_ request: TransformRequest, body: String) {
        let input = body.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !input.isEmpty else { return }
        let before = text
        errorMessage = nil
        withMotion(Tokens.Motion.snappy) { runningTitle = request.title }
        task = Task {
            do {
                let result = try await model.engine.preview(request, text: input)
                withMotion(Tokens.Motion.smooth) {
                    previous = before.replacingOccurrences(of: #"\s*\?[\w:-]+\s*$"#, with: "", options: .regularExpression)
                    text = result
                    runningTitle = nil
                }
            } catch {
                withMotion(Tokens.Motion.snappy) {
                    runningTitle = nil
                    errorMessage = (error as? ProviderError)?.shortDescription ?? "Something went wrong"
                }
            }
        }
    }
}
