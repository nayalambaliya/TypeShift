import SwiftUI

struct CommandInspector: View {
    let command: Command
    let onEdit: () -> Void
    let onDuplicate: () -> Void
    let onDelete: () -> Void

    @Environment(AppModel.self) private var model
    @State private var sample = ""
    @State private var output: String?
    @State private var running = false
    @State private var error: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Tokens.Space.xl) {
                header
                usage
                prompt
                tryIt
                actions
            }
            .padding(Tokens.Space.l)
        }
        .id(command.id)
        .onChange(of: command.id) { _, _ in
            output = nil
            error = nil
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: Tokens.Space.m) {
            CommandGlyph(symbol: command.symbol, size: .large)
            VStack(alignment: .leading, spacing: Tokens.Space.xxs) {
                Text(command.title)
                    .textStyle(Tokens.Typography.title)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                if !command.isCustom {
                    Text(command.subtitle)
                        .textStyle(Tokens.Typography.body)
                        .foregroundStyle(Tokens.Palette.textSecondary)
                }
            }
            HStack(spacing: Tokens.Space.s) {
                TriggerChip(trigger: command.trigger, prominent: true)
                Button("Copy", systemImage: "doc.on.doc") { model.copy(command.trigger, label: command.trigger) }
                    .labelStyle(.iconOnly)
                    .buttonStyle(.borderless)
                    .help("Copy \(command.trigger)")
            }
        }
    }

    private var usage: some View {
        VStack(alignment: .leading, spacing: Tokens.Space.xs) {
            Text("How to use")
                .textStyle(Tokens.Typography.label)
                .foregroundStyle(Tokens.Palette.textSecondary)
            (Text("Type your text, then ") + Text(command.trigger).font(Tokens.Typography.mono.monoFont).foregroundColor(Tokens.Palette.accent)
                + Text(" and keep typing — TypeShift replaces it in place. Or select text and press \(GlobalHotKey.displayString)."))
                .textStyle(Tokens.Typography.callout)
                .foregroundStyle(Tokens.Palette.textPrimary)
                .fixedSize(horizontal: false, vertical: true)
            let count = model.activity.usageCount(commandID: command.id)
            if count > 0 {
                Text("Used \(count) time\(count == 1 ? "" : "s")")
                    .textStyle(Tokens.Typography.caption)
                    .foregroundStyle(Tokens.Palette.textTertiary)
            }
        }
    }

    private var prompt: some View {
        VStack(alignment: .leading, spacing: Tokens.Space.xs) {
            Text("Instruction")
                .textStyle(Tokens.Typography.label)
                .foregroundStyle(Tokens.Palette.textSecondary)
            Text(command.instruction)
                .textStyle(Tokens.Typography.callout)
                .foregroundStyle(Tokens.Palette.textPrimary)
                .textSelection(.enabled)
                .fixedSize(horizontal: false, vertical: true)
                .padding(Tokens.Space.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .glassSurface(.subtle, cornerRadius: Tokens.Radius.s)
        }
    }

    private var tryIt: some View {
        VStack(alignment: .leading, spacing: Tokens.Space.s) {
            Text("Try it")
                .textStyle(Tokens.Typography.label)
                .foregroundStyle(Tokens.Palette.textSecondary)
            HStack(spacing: Tokens.Space.s) {
                TextField("Sample text", text: $sample, axis: .vertical)
                    .textFieldStyle(.roundedBorder)
                    .lineLimit(1...4)
                    .onSubmit(run)
                Button(action: run) {
                    if running { ProgressView().controlSize(.small) } else { Image(systemName: "arrow.up") }
                }
                .buttonStyle(.glassProminent)
                .disabled(sample.trimmingCharacters(in: .whitespaces).isEmpty || running)
                .accessibilityLabel("Run \(command.title)")
                .keyboardShortcut(.return, modifiers: .command)
            }
            if let output {
                Text(output)
                    .textStyle(Tokens.Typography.callout)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .textSelection(.enabled)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(Tokens.Space.m)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .glassSurface(.subtle, cornerRadius: Tokens.Radius.s, selected: true)
                    .transition(.materialize)
            }
            if let error {
                Label(error, systemImage: "exclamationmark.triangle.fill")
                    .textStyle(Tokens.Typography.caption)
                    .foregroundStyle(Tokens.Palette.warning)
            }
        }
    }

    @ViewBuilder
    private var actions: some View {
        if command.isCustom {
            HStack {
                Button("Edit…", systemImage: "pencil", action: onEdit)
                    .buttonStyle(.glass)
                Spacer()
                Button("Delete…", systemImage: "trash", role: .destructive, action: onDelete)
                    .buttonStyle(.borderless)
                    .foregroundStyle(Tokens.Palette.error)
            }
        } else {
            Button("Duplicate & Customize…", systemImage: "plus.square.on.square", action: onDuplicate)
                .buttonStyle(.glass)
        }
    }

    private func run() {
        let text = sample.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, !running else { return }
        running = true
        error = nil
        Task {
            do {
                let request = TransformRequest(commandID: command.id, title: command.title, symbol: command.symbol, instruction: command.instruction)
                let result = try await model.engine.preview(request, text: text)
                withMotion { output = result }
            } catch {
                self.error = (error as? ProviderError)?.shortDescription ?? "Something went wrong"
            }
            running = false
        }
    }
}
