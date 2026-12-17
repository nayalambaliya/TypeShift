package com.nayal.aikeyboard.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nayal.aikeyboard.data.ActivityRepository
import com.nayal.aikeyboard.design.ButtonKind
import com.nayal.aikeyboard.design.ContentCard
import com.nayal.aikeyboard.design.Lens
import com.nayal.aikeyboard.design.LensButton
import com.nayal.aikeyboard.design.LensText
import com.nayal.aikeyboard.design.RewriteDemo
import com.nayal.aikeyboard.design.heroSurface
import com.nayal.aikeyboard.design.surface
import com.nayal.aikeyboard.design.SectionHeader
import com.nayal.aikeyboard.design.StatusDot
import com.nayal.aikeyboard.design.TriggerChip
import com.nayal.aikeyboard.design.toTextStyle
import com.nayal.aikeyboard.design.materializeIn
import com.nayal.aikeyboard.design.materializeOut
import com.nayal.aikeyboard.domain.TransformRequest
import com.nayal.aikeyboard.domain.TriggerAction
import com.nayal.aikeyboard.domain.TriggerScope
import com.nayal.aikeyboard.generated.CommandIcons
import com.nayal.aikeyboard.generated.Tokens
import com.nayal.aikeyboard.service.ProviderError
import com.nayal.aikeyboard.ui.AppViewModel
import com.nayal.aikeyboard.ui.Destination
import com.nayal.aikeyboard.ui.SubScreen
import com.nayal.aikeyboard.ui.WidthClass
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the engine needs before it can work, in the order the user should fix it. */
enum class EngineStatus(val title: String, val detail: String) {
    NeedsService("Turn on TypeShift", "Allow TypeShift in Accessibility settings so it can see triggers in other apps."),
    NeedsProvider("Add an AI provider", "Connect Groq (free) or another provider to start transforming text."),
    Paused("Paused", "Triggers are ignored until you resume."),
    Ready("Active in every app", "Type a command like ?fix at the end of any text."),
}

@Composable
fun rememberEngineStatus(vm: AppViewModel): EngineStatus {
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val ready = remember(settings) { vm.settings.isConfigured(vm.settings.activeProvider) }
    return when {
        !vm.serviceEnabled -> EngineStatus.NeedsService
        !ready -> EngineStatus.NeedsProvider
        !settings.engineEnabled -> EngineStatus.Paused
        else -> EngineStatus.Ready
    }
}

@Composable
fun HomeScreen(vm: AppViewModel, widthClass: WidthClass, padding: PaddingValues, modifier: Modifier = Modifier) {
    val items by vm.activity.items.collectAsStateWithLifecycle()
    // Observed so the quick commands refresh when custom commands change.
    vm.commands.custom.collectAsStateWithLifecycle()
    LazyColumn(
        modifier,
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(Tokens.Space.xxl),
    ) {
        item { HomeHeader(vm) }
        item { Hero(vm) }
        item { StatsRow(items) }
        item {
            SectionHeader("Try it", detail = "Type, then add a command like ?fix — or tap one below.")
            Box(Modifier.padding(top = Tokens.Space.m)) { Playground(vm) }
        }
        item {
            val top = ActivityRepository.topCommandIds(items, 6).mapNotNull(vm.commands::command)
            val popular = (top + vm.commands.builtins).distinctBy { it.id }.take(10)
            SectionHeader("Commands to try", action = {
                LensButton("All", { vm.navigate(Destination.Commands) }, kind = ButtonKind.Plain)
            })
            FlowRow(
                Modifier.padding(top = Tokens.Space.m),
                horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s),
                verticalArrangement = Arrangement.spacedBy(Tokens.Space.s),
            ) {
                popular.forEach { c -> TriggerPill(c.trigger, c.title) { vm.copy(c.trigger, c.trigger) } }
            }
        }
        val recent = items.filter { it.succeeded }.take(3)
        if (recent.isNotEmpty()) item {
            SectionHeader("Recent", action = { LensButton("See all", { vm.navigate(Destination.Activity) }, kind = ButtonKind.Plain) })
            ContentCard(Modifier.padding(top = Tokens.Space.m), padding = PaddingValues(horizontal = Tokens.Space.l, vertical = Tokens.Space.xs)) {
                recent.forEachIndexed { i, item ->
                    ActivityRow(item, onClick = { vm.navigate(Destination.Activity) })
                    if (i < recent.lastIndex) com.nayal.aikeyboard.design.Hairline()
                }
            }
        }
    }
}

/** Wordmark on the left; the master switch on the right once there is something to switch. */
@Composable
private fun HomeHeader(vm: AppViewModel) {
    val status = rememberEngineStatus(vm)
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val c = Lens.colors
    Row(Modifier.padding(top = Tokens.Space.s), verticalAlignment = Alignment.CenterVertically) {
        LensText("TypeShift", Tokens.Typography.display, Modifier.weight(1f))
        if (status == EngineStatus.Ready || status == EngineStatus.Paused) {
            Switch(
                checked = settings.engineEnabled,
                onCheckedChange = vm.settings::setEngineEnabled,
                colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
                modifier = Modifier.semantics { contentDescription = "TypeShift is active" },
            )
        }
    }
}

/**
 * The one loud element: the brand gradient with a live rewrite. Its footer carries the engine
 * status, or the single action the user needs to take next.
 */
@Composable
private fun Hero(vm: AppViewModel) {
    val status = rememberEngineStatus(vm)
    val engine by vm.engine.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = Lens.colors
    Column(
        Modifier.fillMaxWidth().heroSurface().padding(Tokens.Space.xl),
        verticalArrangement = Arrangement.spacedBy(Tokens.Space.l),
    ) {
        RewriteDemo()
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.onHero.copy(alpha = 0.18f)))
        AnimatedContent(status, transitionSpec = { materializeInStatic() togetherWith materializeOutStatic() }, label = "status") { s ->
            Column(verticalArrangement = Arrangement.spacedBy(Tokens.Space.m)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s)) {
                    StatusDot(
                        when (s) {
                            EngineStatus.Ready -> c.mark
                            EngineStatus.Paused -> c.onHero.copy(alpha = 0.5f)
                            else -> c.mark
                        },
                        pulsing = engine.workingTitle != null || s == EngineStatus.NeedsService || s == EngineStatus.NeedsProvider,
                    )
                    LensText(
                        engine.workingTitle?.let { "$it…" } ?: s.title,
                        Tokens.Typography.heading,
                        Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        color = c.onHero,
                    )
                }
                val detail = if (s == EngineStatus.Ready) "Type a command at the end of any text. Using ${vm.settings.activeProvider.name}." else s.detail
                LensText(detail, Tokens.Typography.callout, color = c.onHero.copy(alpha = 0.78f))
                when (s) {
                    EngineStatus.NeedsService -> LensButton("Open Accessibility settings", {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }, kind = ButtonKind.OnHero, icon = Icons.Rounded.AccessibilityNew)
                    EngineStatus.NeedsProvider -> LensButton("Add provider", { vm.navigate(Destination.Settings); vm.subScreen = SubScreen.Provider }, kind = ButtonKind.OnHero, icon = Icons.Rounded.Key)
                    EngineStatus.Paused -> LensButton("Resume", { vm.settings.setEngineEnabled(true) }, kind = ButtonKind.OnHero, icon = Icons.Rounded.PlayArrow)
                    EngineStatus.Ready -> {}
                }
            }
        }
    }
}

// AnimatedContent's transitionSpec isn't composable; these mirror materializeIn/Out without reading locals.
private fun materializeInStatic() = androidx.compose.animation.fadeIn(com.nayal.aikeyboard.design.springOf(Tokens.Motion.smooth)) +
    androidx.compose.animation.scaleIn(com.nayal.aikeyboard.design.springOf(Tokens.Motion.lively), initialScale = 0.96f)
private fun materializeOutStatic() = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(Tokens.Motion.fastMillis))

/** Three numbers set large in the display face — no tiles. */
@Composable
private fun StatsRow(items: List<com.nayal.aikeyboard.domain.ActivityItem>) {
    val today = ActivityRepository.todayCount(items)
    val total = items.count { it.succeeded }
    val avg = items.mapNotNull { it.durationMs }.takeIf { it.isNotEmpty() }?.average()?.toLong()
    Row(Modifier.fillMaxWidth().padding(horizontal = Tokens.Space.xs)) {
        Stat("rewrites today", today.toString(), Modifier.weight(1f))
        Stat("all time", total.toString(), Modifier.weight(1f))
        Stat("average", avg?.let { if (it < 1000) "$it ms" else "%.1f s".format(it / 1000.0) } ?: "—", Modifier.weight(1f))
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        LensText(value, Tokens.Typography.title, maxLines = 1)
        LensText(label, Tokens.Typography.caption, color = Lens.colors.textSecondary, maxLines = 1)
    }
}

/** A command as a light pill: trigger in accent, name after it. Tap copies the trigger. */
@Composable
private fun TriggerPill(trigger: String, title: String, onClick: () -> Unit) {
    val c = Lens.colors
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Lens.surface)
            .clickable(onClickLabel = "Copy $trigger", role = Role.Button, onClick = onClick)
            .padding(horizontal = Tokens.Space.l, vertical = Tokens.Space.s + Tokens.Space.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s),
    ) {
        TriggerChip(trigger)
        LensText(title, Tokens.Typography.callout, color = c.textSecondary, maxLines = 1)
    }
}

/** In-app playground: same trigger rules as the engine, plus quick-action chips. */
@Composable
fun Playground(vm: AppViewModel, initialText: String = "", modifier: Modifier = Modifier) {
    val c = Lens.colors
    val scope = rememberCoroutineScope()
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length))) }
    var previous by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun run(request: TransformRequest, body: String, keepPrefix: String) {
        job?.cancel()
        error = null
        running = request.title
        job = scope.launch {
            try {
                val result = vm.preview(request, body)
                previous = value.text
                val text = keepPrefix + result
                value = TextFieldValue(text, TextRange(text.length))
            } catch (e: ProviderError) {
                error = e.message
            } finally {
                running = null
            }
        }
    }

    // Detect a typed trigger after a short pause.
    LaunchedEffect(value.text) {
        delay(450)
        val match = vm.commands.parser.match(value.text, TriggerScope.Field) ?: return@LaunchedEffect
        when (val action = match.action) {
            is TriggerAction.Transform -> run(action.request, match.body, value.text.substring(0, match.replaceStart))
            TriggerAction.Undo -> previous?.let {
                value = TextFieldValue(it, TextRange(it.length)); previous = null
            }
        }
    }

    ContentCard(modifier, padding = PaddingValues(Tokens.Space.l)) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it; error = null },
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            placeholder = { LensText("i think we shud meet tmrw ?fix", Tokens.Typography.body, color = c.textTertiary) },
            textStyle = Tokens.Typography.body.toTextStyle().copy(color = c.textPrimary),
            enabled = running == null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = RoundedCornerShape(Tokens.Radius.m),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.accent, unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = c.textPrimary.copy(alpha = 0.03f), unfocusedContainerColor = c.textPrimary.copy(alpha = 0.04f),
                disabledContainerColor = c.textPrimary.copy(alpha = 0.04f), disabledTextColor = c.textSecondary, disabledBorderColor = Color.Transparent,
            ),
        )
        AnimatedVisibility(running != null || error != null, enter = materializeIn(), exit = materializeOut()) {
            Row(
                Modifier.padding(top = Tokens.Space.s).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s),
            ) {
                if (running != null) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = c.accent, strokeWidth = 2.dp)
                    LensText("$running…", Tokens.Typography.callout, color = c.textSecondary)
                } else {
                    LensText(error ?: "", Tokens.Typography.callout, color = c.error)
                }
            }
        }
        FlowRow(
            Modifier.padding(top = Tokens.Space.m),
            horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s),
            verticalArrangement = Arrangement.spacedBy(Tokens.Space.s),
        ) {
            listOf("fix", "improve", "shorter", "formal").mapNotNull(vm.commands::command).forEach { cmd ->
                LensButton(cmd.title, {
                    val body = value.text.trim()
                    if (body.isNotEmpty()) run(com.nayal.aikeyboard.domain.TransformRequest(cmd.id, cmd.title, cmd.instruction), body, "")
                }, kind = ButtonKind.Glass, enabled = running == null && value.text.isNotBlank(), icon = CommandIcons.forId(cmd.id))
            }
            if (previous != null) LensButton("Undo", {
                previous?.let { value = TextFieldValue(it, TextRange(it.length)) }
                previous = null
            }, kind = ButtonKind.Plain, icon = Icons.AutoMirrored.Rounded.Undo)
        }
    }
}
