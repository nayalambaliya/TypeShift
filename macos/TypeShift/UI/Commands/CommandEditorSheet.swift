import SwiftUI

struct CommandEditorSheet: View {
    let isNew: Bool
    let onSave: (CustomCommandRecord) -> Void

    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var record: CustomCommandRecord
    @FocusState private var focus: Field?

    private enum Field { case name, trigger, prompt }

    init(record: CustomCommandRecord, isNew: Bool, onSave: @escaping (CustomCommandRecord) -> Void) {
        _record = State(initialValue: record)
        self.isNew = isNew
        self.onSave = onSave
    }

    private var validation: TriggerValidation {
        TriggerValidation.validate(record.trigger, existing: model.library.all, editingID: record.id)
    }

    private var canSave: Bool {
        guard case .valid = validation else { return false }
        return !record.name.trimmingCharacters(in: .whitespaces).isEmpty
            && !record.prompt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        VStack(spacing: 0) {
            Form {
                Section {
                    TextField("Name", text: $record.name, prompt: Text("Standup update"))
                        .focused($focus, equals: .name)
                    VStack(alignment: .leading, spacing: Tokens.Space.xxs) {
                        TextField("Trigger", text: $record.trigger, prompt: Text("?standup"))
                            .font(Tokens.Typography.mono.monoFont)
                            .focused($focus, equals: .trigger)
                        if case .invalid(let message) = validation, record.trigger.count > 1 {
                            Text(message)
                                .textStyle(Tokens.Typography.caption)
                                .foregroundStyle(Tokens.Palette.error)
                                .transition(.opacity)
                        }
                    }
                } header: {
                    Text(isNew ? "New Command" : "Edit Command")
                }

                Section {
                    TextEditor(text: $record.prompt)
                        .font(Tokens.Typography.body.font)
                        .frame(minHeight: 110)
                        .focused($focus, equals: .prompt)
                        .accessibilityLabel("Instruction")
                } header: {
                    Text("Instruction")
                } footer: {
                    Text("Describe what to do with the text, e.g. “Turn my notes into a short standup update with Yesterday / Today / Blockers.” TypeShift always returns only the result.")
                        .textStyle(Tokens.Typography.caption)
                        .foregroundStyle(Tokens.Palette.textSecondary)
                }
            }
            .formStyle(.grouped)
            .scrollDisabled(true)

            HStack {
                Spacer()
                Button("Cancel", role: .cancel) { dismiss() }
                    .keyboardShortcut(.cancelAction)
                Button(isNew ? "Create" : "Save") {
                    guard case .valid(let trigger) = validation else { return }
                    var saved = record
                    saved.trigger = trigger
                    saved.name = saved.name.trimmingCharacters(in: .whitespaces)
                    saved.prompt = saved.prompt.trimmingCharacters(in: .whitespacesAndNewlines)
                    onSave(saved)
                    dismiss()
                }
                .keyboardShortcut(.defaultAction)
                .buttonStyle(.glassProminent)
                .disabled(!canSave)
            }
            .padding(Tokens.Space.l)
        }
        .frame(width: 480)
        .motion(Tokens.Motion.snappy, value: validation)
        .onAppear { focus = record.name.isEmpty ? .name : .prompt }
    }
}
