package com.nayal.aikeyboard.ui.screens

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nayal.aikeyboard.data.ActivityRepository
import com.nayal.aikeyboard.design.ButtonKind
import com.nayal.aikeyboard.design.CommandGlyph
import com.nayal.aikeyboard.design.ContentCard
import com.nayal.aikeyboard.design.EmptyState
import com.nayal.aikeyboard.design.GlyphSize
import com.nayal.aikeyboard.design.Hairline
import com.nayal.aikeyboard.design.IconAction
import com.nayal.aikeyboard.design.Lens
import com.nayal.aikeyboard.design.LensButton
import com.nayal.aikeyboard.design.LensText
import com.nayal.aikeyboard.design.glassSurface
import com.nayal.aikeyboard.design.materializeIn
import com.nayal.aikeyboard.design.materializeOut
import com.nayal.aikeyboard.domain.ActivityItem
import com.nayal.aikeyboard.generated.CommandIcons
import com.nayal.aikeyboard.generated.GlassRole
import com.nayal.aikeyboard.generated.Tokens
import com.nayal.aikeyboard.ui.AppViewModel
import com.nayal.aikeyboard.ui.WidthClass

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(vm: AppViewModel, widthClass: WidthClass, padding: PaddingValues, modifier: Modifier = Modifier) {
    val items by vm.activity.items.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val groups = remember(items, query) { ActivityRepository.grouped(items, query) }
    val selected = items.firstOrNull { it.id == selectedId }
    val wide = widthClass == WidthClass.Expanded

    Row(modifier) {
        LazyColumn(
            Modifier.weight(1f).fillMaxHeight(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(Tokens.Space.m),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LensText("Activity", Tokens.Typography.display, Modifier.weight(1f))
                    if (items.isNotEmpty()) IconAction(Icons.Rounded.DeleteSweep, "Clear history", { confirmClear = true })
                }
            }
            if (items.isNotEmpty()) item { SearchField(query, { query = it }, "Search activity") }
            if (items.isEmpty()) item {
                EmptyState(Icons.Rounded.History, "No activity yet", "Transformations you make in any app will appear here.")
            }
            groups.forEach { (day, dayItems) ->
                item(key = "d-$day") {
                    LensText(dayTitle(day), Tokens.Typography.label, color = Lens.colors.textSecondary, modifier = Modifier.padding(top = Tokens.Space.s))
                }
                item(key = "g-$day") {
                    ContentCard(padding = PaddingValues(horizontal = Tokens.Space.l, vertical = Tokens.Space.xs)) {
                        dayItems.forEachIndexed { i, item ->
                            ActivityRow(item, selected = item.id == selectedId) { selectedId = item.id }
                            if (i < dayItems.lastIndex) Hairline(Modifier.padding(start = 48.dp))
                        }
                    }
                }
            }
        }
        if (wide) {
            AnimatedVisibility(selected != null, enter = materializeIn(), exit = materializeOut()) {
                Box(Modifier.width(380.dp).fillMaxHeight().padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding(), end = Tokens.Space.l)) {
                    selected?.let {
                        Column(Modifier.glassSurface(GlassRole.Subtle).padding(Tokens.Space.xl).verticalScroll(rememberScrollState())) {
                            ActivityDetail(vm, it) { selectedId = null }
                        }
                    }
                }
            }
        }
    }

    if (!wide && selected != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Lens.colors.backgroundElevated,
            shape = RoundedCornerShape(topStart = Tokens.Radius.xl, topEnd = Tokens.Radius.xl),
        ) {
            Column(Modifier.padding(horizontal = Tokens.Space.xl).padding(bottom = Tokens.Space.xxl).verticalScroll(rememberScrollState())) {
                ActivityDetail(vm, selected) { selectedId = null }
            }
        }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear all activity?") },
        text = { Text("Your history on this device will be deleted. Commands and settings are kept.") },
        confirmButton = { TextButton({ vm.activity.clear(); confirmClear = false; vm.showToast("History cleared") }) { Text("Clear", color = Lens.colors.error) } },
        dismissButton = { TextButton({ confirmClear = false }) { Text("Cancel") } },
        containerColor = Lens.colors.backgroundElevated,
    )
}

fun dayTitle(day: Long): String = when {
    DateUtils.isToday(day) -> "Today"
    DateUtils.isToday(day + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
    else -> java.text.SimpleDateFormat("EEE, MMM d", java.util.Locale.getDefault()).format(java.util.Date(day))
}

@Composable
fun ActivityRow(item: ActivityItem, selected: Boolean = false, onClick: () -> Unit) {
    val c = Lens.colors
    com.nayal.aikeyboard.design.ListRow(
        title = item.commandTitle + (item.appLabel?.let { " · $it" } ?: ""),
        subtitle = item.result ?: item.errorMessage ?: item.original,
        leading = {
            if (item.succeeded) CommandGlyph(CommandIcons.forId(item.commandId), size = GlyphSize.Small)
            else Icon(Icons.Rounded.ErrorOutline, null, tint = c.error, modifier = Modifier.width(28.dp))
        },
        trailing = {
            LensText(DateUtils.getRelativeTimeSpanString(item.timestamp, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                Tokens.Typography.caption, color = if (selected) c.accent else c.textTertiary, maxLines = 1)
        },
        onClick = onClick,
    )
}

@Composable
private fun ActivityDetail(vm: AppViewModel, item: ActivityItem, onClose: () -> Unit) {
    val c = Lens.colors
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.Space.l)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m)) {
            CommandGlyph(CommandIcons.forId(item.commandId), size = GlyphSize.Large)
            Column(Modifier.weight(1f)) {
                LensText(item.commandTitle, Tokens.Typography.title)
                LensText(
                    listOfNotNull(item.appLabel, item.source.title, item.durationMs?.let { "$it ms" }).joinToString(" · "),
                    Tokens.Typography.caption, color = c.textSecondary,
                )
            }
        }
        TextBlock("Before", item.original)
        item.result?.let { TextBlock("After", it, accent = true) }
        item.errorMessage?.let { TextBlock("Error", it) }
        Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s)) {
            item.result?.let { r -> LensButton("Copy result", { vm.copy(r, "result") }, icon = Icons.Rounded.ContentCopy) }
            LensButton("Copy original", { vm.copy(item.original, "original") }, kind = ButtonKind.Glass)
        }
        LensButton("Delete", { vm.activity.delete(item.id); onClose() }, kind = ButtonKind.Plain, icon = Icons.Rounded.Delete)
    }
}

@Composable
private fun TextBlock(label: String, text: String, accent: Boolean = false) {
    val c = Lens.colors
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.Space.xs)) {
        LensText(label, Tokens.Typography.label, color = if (accent) c.accent else c.textSecondary)
        ContentCard(padding = PaddingValues(Tokens.Space.m)) {
            androidx.compose.foundation.text.selection.SelectionContainer {
                LensText(text, Tokens.Typography.body, Modifier.fillMaxWidth())
            }
        }
    }
}
