import SwiftUI

struct CommandsView: View {
    @Environment(AppModel.self) private var model
    @State private var query = ""
    @State private var selectedID: Command.ID?
    @State private var showInspector = false
    @State private var editing: CustomCommandRecord?
    @State private var pendingDelete: Command?

    private var selected: Command? { selectedID.flatMap { model.library.command(id: $0) } }

    var body: some View {
        let sections = model.library.sections(matching: query)
        ScrollView {
            LazyVStack(alignment: .leading, spacing: Tokens.Space.xl) {
                specialCommands
                ForEach(sections, id: \.category.id) { section in
                    VStack(alignment: .leading, spacing: Tokens.Space.m) {
                        SectionHeader(title: section.category.title)
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 220, maximum: 360), spacing: Tokens.Space.m)],
                                  spacing: Tokens.Space.m) {
                            ForEach(section.commands) { command in
                                CommandTile(command: command, selected: command.id == selectedID,
                                            usage: model.activity.usageCount(commandID: command.id)) {
                                    select(command)
                                }
                                .contextMenu { contextMenu(for: command) }
                            }
                        }
                    }
                }
                if query.isEmpty && model.library.custom.isEmpty {
                    customEmptyState
                }
            }
            .padding(Tokens.Space.xl)
        }
        .overlay {
            if sections.isEmpty && !query.isEmpty {
                ContentUnavailableView.search(text: query)
            }
        }
        .navigationTitle("Commands")
        .searchable(text: $query, placement: .toolbar, prompt: "Search commands")
        .toolbar {
            ToolbarItem {
                Button("New Command", systemImage: "plus") { newCommand() }
                    .help("New custom command (⌘N)")
            }
            ToolbarItem {
                Button("Inspector", systemImage: "sidebar.trailing") {
                    withMotion { showInspector.toggle() }
                }
                .help("Show or hide details")
            }
        }
        .inspector(isPresented: $showInspector) {
            Group {
                if let selected {
                    CommandInspector(command: selected,
                                     onEdit: { editing = record(for: selected) },
                                     onDuplicate: { duplicate(selected) },
                                     onDelete: { pendingDelete = selected })
                } else {
                    ContentUnavailableView("No Command Selected", systemImage: "command",
                                           description: Text("Select a command to see how it works."))
                }
            }
            .inspectorColumnWidth(min: 280, ideal: 320, max: 420)
        }
        .sheet(item: $editing) { record in
            CommandEditorSheet(record: record, isNew: model.library.customRecords.allSatisfy { $0.id != record.id }) { saved in
                model.library.save(saved)
                selectedID = saved.id
                showInspector = true
                model.toasts.show("Saved \(saved.trigger)")
            }
        }
        .confirmationDialog("Delete “\(pendingDelete?.title ?? "")”?", isPresented: Binding(
            get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }
        ), presenting: pendingDelete) { command in
            Button("Delete", role: .destructive) { delete(command) }
        } message: { command in
            Text("\(command.trigger) will stop working in every app.")
        }
        .onReceive(NotificationCenter.default.publisher(for: .newCustomCommand)) { _ in newCommand() }
        .onDeleteCommand { if let selected, selected.isCustom { pendingDelete = selected } }
        .onExitCommand { if showInspector { withMotion { showInspector = false } } }
    }

    // MARK: Sections

    private var specialCommands: some View {
        HStack(spacing: Tokens.Space.m) {
            ForEach([CommandCatalog.undoInfo, CommandCatalog.translateInfo], id: \.trigger) { info in
                HStack(spacing: Tokens.Space.s) {
                    CommandGlyph(symbol: info.symbol, size: .small)
                    VStack(alignment: .leading, spacing: 0) {
                        Text(info.title)
                            .textStyle(Tokens.Typography.label)
                            .foregroundStyle(Tokens.Palette.textPrimary)
                        Text(info.subtitle)
                            .textStyle(Tokens.Typography.caption)
                            .foregroundStyle(Tokens.Palette.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 0)
                    TriggerChip(trigger: info.trigger == "?translate:" ? "?translate:xx" : info.trigger)
                }
                .padding(Tokens.Space.m)
                .glassSurface(.subtle)
                .accessibilityElement(children: .combine)
            }
        }
    }

    private var customEmptyState: some View {
        ContentCard {
            HStack(spacing: Tokens.Space.l) {
                CommandGlyph(symbol: Command.customSymbol, size: .large)
                VStack(alignment: .leading, spacing: Tokens.Space.xs) {
                    Text("Make your own")
                        .textStyle(Tokens.Typography.heading)
                        .foregroundStyle(Tokens.Palette.textPrimary)
                    Text("Turn any instruction into a trigger — like ?standup for “turn my notes into a standup update”.")
                        .textStyle(Tokens.Typography.callout)
                        .foregroundStyle(Tokens.Palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: Tokens.Space.m)
                Button("New Command", systemImage: "plus") { newCommand() }
                    .buttonStyle(.glassProminent)
            }
        }
    }

    @ViewBuilder
    private func contextMenu(for command: Command) -> some View {
        Button("Copy Trigger", systemImage: "doc.on.doc") { model.copy(command.trigger, label: command.trigger) }
        Button("Show Details", systemImage: "info.circle") { select(command) }
        Divider()
        if command.isCustom {
            Button("Edit…", systemImage: "pencil") { editing = record(for: command) }
            Button("Duplicate", systemImage: "plus.square.on.square") { duplicate(command) }
            Button("Delete…", systemImage: "trash", role: .destructive) { pendingDelete = command }
        } else {
            Button("Duplicate & Customize…", systemImage: "plus.square.on.square") { duplicate(command) }
        }
    }

    // MARK: Actions

    private func select(_ command: Command) {
        withMotion(Tokens.Motion.snappy) {
            selectedID = command.id
            showInspector = true
        }
    }

    private func newCommand() {
        editing = CustomCommandRecord(trigger: "?", name: "", prompt: "")
    }

    private func duplicate(_ command: Command) {
        var base = command.trigger.dropFirst().description + "2"
        while model.library.all.contains(where: { $0.trigger == "?" + base }) { base += "x" }
        editing = CustomCommandRecord(trigger: "?" + base, name: command.isCustom ? command.title + " Copy" : command.title,
                                      prompt: command.instruction)
    }

    private func record(for command: Command) -> CustomCommandRecord? {
        model.library.customRecords.first { $0.id == command.id }
    }

    private func delete(_ command: Command) {
        withMotion {
            model.library.delete(id: command.id)
            if selectedID == command.id { selectedID = nil }
        }
        model.toasts.show("Deleted \(command.trigger)", symbol: "trash.fill", kind: .info)
    }
}

// MARK: - Tile

struct CommandTile: View {
    let command: Command
    let selected: Bool
    let usage: Int
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: Tokens.Space.m) {
                HStack(alignment: .top, spacing: Tokens.Space.m) {
                    CommandGlyph(symbol: command.symbol)
                    VStack(alignment: .leading, spacing: Tokens.Space.xxs) {
                        Text(command.title)
                            .textStyle(Tokens.Typography.heading)
                            .foregroundStyle(Tokens.Palette.textPrimary)
                            .lineLimit(1)
                        Text(command.subtitle)
                            .textStyle(Tokens.Typography.callout)
                            .foregroundStyle(Tokens.Palette.textSecondary)
                            .lineLimit(2, reservesSpace: true)
                    }
                    Spacer(minLength: 0)
                }
                HStack {
                    TriggerChip(trigger: command.trigger)
                    Spacer()
                    if usage > 0 {
                        Text("\(usage)×")
                            .textStyle(Tokens.Typography.caption)
                            .foregroundStyle(Tokens.Palette.textTertiary)
                            .accessibilityLabel("Used \(usage) times")
                    }
                }
            }
            .padding(Tokens.Space.l)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .buttonStyle(TileButtonStyle(selected: selected))
        .draggable(command.trigger)
        .accessibilityHint("Shows details for \(command.trigger)")
    }
}
