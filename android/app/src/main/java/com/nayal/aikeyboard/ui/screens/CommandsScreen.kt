package com.nayal.aikeyboard.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nayal.aikeyboard.design.ButtonKind
import com.nayal.aikeyboard.design.CommandGlyph
import com.nayal.aikeyboard.design.ContentCard
import com.nayal.aikeyboard.design.GlyphSize
import com.nayal.aikeyboard.design.Hairline
import com.nayal.aikeyboard.design.Lens
import com.nayal.aikeyboard.design.LensButton
import com.nayal.aikeyboard.design.LensText
import com.nayal.aikeyboard.design.PressableSurface
import com.nayal.aikeyboard.design.SectionHeader
import com.nayal.aikeyboard.design.TriggerChip
import com.nayal.aikeyboard.design.glassSurface
import com.nayal.aikeyboard.design.surface
import com.nayal.aikeyboard.design.materializeIn
import com.nayal.aikeyboard.design.materializeOut
import com.nayal.aikeyboard.design.toTextStyle
import com.nayal.aikeyboard.domain.Command
import com.nayal.aikeyboard.domain.CustomCommandRecord
import com.nayal.aikeyboard.domain.TriggerValidation
import com.nayal.aikeyboard.generated.CommandCatalog
import com.nayal.aikeyboard.generated.CommandIcons
import com.nayal.aikeyboard.generated.GlassRole
import com.nayal.aikeyboard.generated.Tokens
import com.nayal.aikeyboard.ui.AppViewModel
import com.nayal.aikeyboard.ui.WidthClass

fun Command.icon() = if (isCustom) CommandIcons.CUSTOM_COMMAND_ICON else CommandIcons.forId(id)

/** Commands: searchable grid. Compact → detail in a bottom sheet; Expanded → detail pane. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandsScreen(vm: AppViewModel, widthClass: WidthClass, padding: PaddingValues, modifier: Modifier = Modifier) {
    val custom by vm.commands.custom.collectAsStateWithLifecycle()
    val items by vm.activity.items.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<CustomCommandRecord?>(null) }
    var confirmDelete by remember { mutableStateOf<Command?>(null) }
    val sections = remember(query, custom) { vm.commands.sections(query) }
    val selected = selectedId?.let(vm.commands::command)
    val wide = widthClass == WidthClass.Expanded

    Row(modifier) {
        LazyVerticalGrid(
            // Rows, not tiles: one column on phones, two on wide screens.
            columns = GridCells.Adaptive(minSize = 320.dp),
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(Tokens.Space.xl),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LensText("Commands", Tokens.Typography.display, Modifier.weight(1f).padding(top = Tokens.Space.s))
                    LensButton("New", { editing = CustomCommandRecord(trigger = "", name = "", prompt = "") }, kind = ButtonKind.Glass, icon = Icons.Rounded.Add)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(top = Tokens.Space.l, bottom = Tokens.Space.s)) { SearchField(query, { query = it }, "Search commands") } }
            if (query.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-special") { CategoryHeader("Anywhere") }
                item(key = "undo") {
                    CommandRow(CommandCatalog.undoInfo.trigger, CommandCatalog.undoInfo.title, CommandCatalog.undoInfo.subtitle, 0, false) { vm.copy(CommandCatalog.undoInfo.trigger, "?undo") }
                }
                item(key = "translate") {
                    CommandRow("?translate:fr", CommandCatalog.translateInfo.title, CommandCatalog.translateInfo.subtitle, 0, false) { vm.copy("?translate:", "?translate:") }
                }
            }
            sections.forEach { (category, commands) ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-${category.id}") { CategoryHeader(category.title) }
                items(commands, key = { it.id }) { c ->
                    CommandRow(c.trigger, c.title, c.subtitle, items.count { it.commandId == c.id && it.succeeded }, selected = c.id == selectedId) { selectedId = c.id }
                }
            }
            if (sections.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                com.nayal.aikeyboard.design.EmptyState(Icons.Rounded.Search, "No matches", "Try another word, or create your own command.")
            }
        }

        if (wide) {
            AnimatedVisibility(selected != null, enter = materializeIn(), exit = materializeOut()) {
                Box(Modifier.width(360.dp).fillMaxHeight().padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding(), end = Tokens.Space.l)) {
                    selected?.let {
                        Column(Modifier.glassSurface(GlassRole.Subtle).padding(Tokens.Space.xl).verticalScroll(rememberScrollState())) {
                            CommandDetail(vm, it, onEdit = { editing = it.toRecord() }, onDelete = { confirmDelete = it }, onClose = { selectedId = null })
                        }
                    }
                }
            }
        }
    }

    if (!wide && selected != null) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedId = null },
            sheetState = sheet,
            containerColor = Lens.colors.backgroundElevated,
            shape = RoundedCornerShape(topStart = Tokens.Radius.xl, topEnd = Tokens.Radius.xl),
        ) {
            Column(Modifier.padding(horizontal = Tokens.Space.xl).padding(bottom = Tokens.Space.xxl)) {
                CommandDetail(vm, selected, onEdit = { editing = selected.toRecord() }, onDelete = { confirmDelete = selected }, onClose = { selectedId = null })
            }
        }
    }

    editing?.let { record ->
        CommandEditor(vm, record, onDismiss = { editing = null }, onSave = {
            vm.saveCommand(it)
            editing = null
            selectedId = it.id
        })
    }

    confirmDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${c.trigger}?") },
            text = { Text("“${c.title}” will be removed. This can't be undone.") },
            confirmButton = {
                TextButton({ vm.deleteCommand(c.id); confirmDelete = null; selectedId = null }) { Text("Delete", color = Lens.colors.error) }
            },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel") } },
            containerColor = Lens.colors.backgroundElevated,
        )
    }
}

private fun Command.toRecord() = CustomCommandRecord(id = id, trigger = trigger, name = title, prompt = instruction)

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    val c = Lens.colors
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.textTertiary) },
        placeholder = { Text(placeholder, color = c.textTertiary) },
        shape = RoundedCornerShape(50),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.accent, unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = Lens.surface, unfocusedContainerColor = Lens.surface,
        ),
    )
}

/** Category names in the display face: the page reads like a contents list, not a dashboard. */
@Composable
private fun CategoryHeader(title: String) {
    LensText(
        title, Tokens.Typography.title,
        Modifier.padding(top = Tokens.Space.xl, bottom = Tokens.Space.xs).semantics { heading() },
    )
}

/** Trigger, name and description on one line of the list, divided by hairlines. */
@Composable
private fun CommandRow(trigger: String, title: String, subtitle: String, uses: Int, selected: Boolean, onClick: () -> Unit) {
    val c = Lens.colors
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Tokens.Radius.m))
                .background(if (selected) c.accentSoft else Color.Transparent)
                .clickable(onClickLabel = "Show $title", role = Role.Button, onClick = onClick)
                .padding(vertical = Tokens.Space.m, horizontal = Tokens.Space.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m),
        ) {
            TriggerChip(trigger, Modifier.width(104.dp))
            Column(Modifier.weight(1f)) {
                LensText(title, Tokens.Typography.label, maxLines = 1)
                LensText(subtitle, Tokens.Typography.caption, color = c.textSecondary, maxLines = 1)
            }
            if (uses > 0) LensText("${uses}×", Tokens.Typography.caption, color = c.textTertiary)
        }
        Hairline()
    }
}

@Composable
private fun CommandDetail(vm: AppViewModel, c: Command, onEdit: () -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val col = Lens.colors
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.Space.l)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m)) {
            CommandGlyph(c.icon(), size = GlyphSize.Large)
            Column(Modifier.weight(1f)) {
                LensText(c.title, Tokens.Typography.title)
                LensText(c.subtitle, Tokens.Typography.callout, color = col.textSecondary, maxLines = 2)
            }
        }
        ContentCard(padding = PaddingValues(Tokens.Space.l)) {
            LensText("How to use", Tokens.Typography.label, color = col.textSecondary)
            LensText("Type your text, then ${c.trigger} — TypeShift replaces it in place.", Tokens.Typography.body, Modifier.padding(top = Tokens.Space.xs))
        }
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.Space.xs)) {
            LensText("Instruction", Tokens.Typography.label, color = col.textSecondary)
            LensText(c.instruction, Tokens.Typography.callout)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s)) {
            LensButton("Copy ${c.trigger}", { vm.copy(c.trigger, c.trigger) }, icon = Icons.Rounded.ContentCopy)
            if (c.isCustom) {
                LensButton("Edit", onEdit, kind = ButtonKind.Glass, icon = Icons.Rounded.Edit)
                LensButton("Delete", onDelete, kind = ButtonKind.Plain, icon = Icons.Rounded.Delete)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommandEditor(vm: AppViewModel, initial: CustomCommandRecord, onDismiss: () -> Unit, onSave: (CustomCommandRecord) -> Unit) {
    val c = Lens.colors
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var trigger by rememberSaveable { mutableStateOf(initial.trigger.removePrefix("?")) }
    var prompt by rememberSaveable { mutableStateOf(initial.prompt) }
    val isNew = initial.trigger.isBlank()
    val validation = TriggerValidation.validate(trigger, vm.commands.all, initial.id.takeUnless { isNew })
    val canSave = name.isNotBlank() && prompt.isNotBlank() && validation is TriggerValidation.Valid
    val fieldColors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.separator)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.backgroundElevated,
        shape = RoundedCornerShape(topStart = Tokens.Radius.xl, topEnd = Tokens.Radius.xl),
    ) {
        Column(
            Modifier.padding(horizontal = Tokens.Space.xl).padding(bottom = Tokens.Space.xxl).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Tokens.Space.l),
        ) {
            LensText(if (isNew) "New command" else "Edit command", Tokens.Typography.title)
            OutlinedTextField(
                name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next), colors = fieldColors,
            )
            OutlinedTextField(
                trigger, { trigger = it.replace(" ", "").lowercase() }, Modifier.fillMaxWidth(),
                label = { Text("Trigger") }, prefix = { Text("?", color = c.accent) }, singleLine = true,
                isError = trigger.isNotEmpty() && validation is TriggerValidation.Invalid,
                supportingText = {
                    val msg = (validation as? TriggerValidation.Invalid)?.message
                    if (trigger.isNotEmpty() && msg != null) Text(msg) else Text("Type it at the end of any text, like ?${trigger.ifBlank { "pirate" }}")
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), colors = fieldColors,
                textStyle = Tokens.Typography.body.toTextStyle().copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, color = c.textPrimary),
            )
            OutlinedTextField(
                prompt, { prompt = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                label = { Text("What should it do?") },
                placeholder = { Text("Rewrite the text like a pirate.", color = c.textTertiary) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), colors = fieldColors,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s, Alignment.End)) {
                LensButton("Cancel", onDismiss, kind = ButtonKind.Plain)
                LensButton("Save", {
                    val t = (validation as? TriggerValidation.Valid)?.trigger ?: return@LensButton
                    onSave(initial.copy(trigger = t, name = name.trim(), prompt = prompt.trim()))
                }, enabled = canSave)
            }
        }
    }
}
