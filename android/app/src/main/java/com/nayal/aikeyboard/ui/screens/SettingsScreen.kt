package com.nayal.aikeyboard.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nayal.aikeyboard.BuildConfig
import com.nayal.aikeyboard.data.AppearancePreference
import com.nayal.aikeyboard.data.DiagnosticsLog
import com.nayal.aikeyboard.design.ButtonKind
import com.nayal.aikeyboard.design.ContentCard
import com.nayal.aikeyboard.design.EmptyState
import com.nayal.aikeyboard.design.Hairline
import com.nayal.aikeyboard.design.IconAction
import com.nayal.aikeyboard.design.Lens
import com.nayal.aikeyboard.design.LensButton
import com.nayal.aikeyboard.design.LensText
import com.nayal.aikeyboard.design.ListRow
import com.nayal.aikeyboard.design.PressableSurface
import com.nayal.aikeyboard.design.SectionHeader
import com.nayal.aikeyboard.design.SegmentedControl
import com.nayal.aikeyboard.design.SwitchRow
import com.nayal.aikeyboard.domain.ProviderPreset
import com.nayal.aikeyboard.domain.TriggerScope
import com.nayal.aikeyboard.generated.ProviderCatalog
import com.nayal.aikeyboard.generated.Tokens
import com.nayal.aikeyboard.service.ProviderError
import com.nayal.aikeyboard.ui.AppViewModel
import com.nayal.aikeyboard.ui.SubScreen
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(vm: AppViewModel, padding: PaddingValues, modifier: Modifier = Modifier) {
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = Lens.colors
    LazyColumn(modifier, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Tokens.Space.xl)) {
        item { LensText("Settings", Tokens.Typography.display) }

        item {
            SectionHeader("AI")
            ContentCard(Modifier.padding(top = Tokens.Space.m), padding = PaddingValues(horizontal = Tokens.Space.l, vertical = Tokens.Space.xs)) {
                val p = vm.settings.activeProvider
                ListRow(
                    "AI provider",
                    subtitle = "${p.name} · ${vm.settings.model(p).ifBlank { "no model" }}",
                    leading = { Icon(Icons.Rounded.Memory, null, tint = c.accent) },
                    trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary) },
                    onClick = { vm.subScreen = SubScreen.Provider },
                )
                Hairline()
                CreativitySlider(settings.temperature, vm.settings::setTemperature)
            }
        }

        item {
            SectionHeader("Typing", detail = "What a trigger rewrites")
            ContentCard(Modifier.padding(top = Tokens.Space.m)) {
                SegmentedControl(TriggerScope.entries, settings.triggerScope, { it.title }, vm.settings::setTriggerScope)
                LensText(settings.triggerScope.detail, Tokens.Typography.caption, color = c.textSecondary, modifier = Modifier.padding(top = Tokens.Space.s))
            }
        }

        item {
            SectionHeader("Feedback")
            ContentCard(Modifier.padding(top = Tokens.Space.m), padding = PaddingValues(horizontal = Tokens.Space.l, vertical = Tokens.Space.xs)) {
                SwitchRow("TypeShift is active", settings.engineEnabled, vm.settings::setEngineEnabled, subtitle = "Pause to ignore triggers everywhere")
                Hairline()
                SwitchRow("Progress pill", settings.overlayEnabled, vm.settings::setOverlayEnabled, subtitle = "Floats above the field while TypeShift works")
                Hairline()
                SwitchRow("Haptics", settings.hapticsEnabled, vm.settings::setHapticsEnabled, subtitle = "A light tap when text is replaced")
            }
        }

        item {
            SectionHeader("Appearance")
            ContentCard(Modifier.padding(top = Tokens.Space.m)) {
                SegmentedControl(AppearancePreference.entries, settings.appearance, { it.title }, vm.settings::setAppearance)
            }
        }

        item {
            SectionHeader("Permissions & privacy")
            ContentCard(Modifier.padding(top = Tokens.Space.m), padding = PaddingValues(horizontal = Tokens.Space.l, vertical = Tokens.Space.xs)) {
                ListRow(
                    "Accessibility service",
                    subtitle = if (vm.serviceEnabled) "On — TypeShift can see triggers" else "Off — tap to turn on",
                    leading = { Icon(Icons.Rounded.AccessibilityNew, null, tint = if (vm.serviceEnabled) c.success else c.warning) },
                    trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = c.textTertiary) },
                    onClick = { context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                )
                Hairline()
                LensText(
                    "Text is read only after you type a command, is sent only to your AI provider, and password fields are never read. API keys stay on this device.",
                    Tokens.Typography.caption, color = c.textSecondary, modifier = Modifier.padding(vertical = Tokens.Space.m),
                )
            }
        }

        item {
            SectionHeader("Help")
            ContentCard(Modifier.padding(top = Tokens.Space.m), padding = PaddingValues(horizontal = Tokens.Space.l, vertical = Tokens.Space.xs)) {
                ListRow(
                    "Diagnostics", subtitle = "Engine events, for troubleshooting",
                    leading = { Icon(Icons.Rounded.MonitorHeart, null, tint = c.accent) },
                    trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary) },
                    onClick = { vm.subScreen = SubScreen.Diagnostics },
                )
                Hairline()
                ListRow(
                    "Show welcome again", leading = { Icon(Icons.Rounded.Info, null, tint = c.accent) },
                    onClick = { vm.settings.setOnboardingCompleted(false) },
                )
            }
        }

        item {
            LensText(
                "TypeShift ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                Tokens.Typography.caption, color = c.textTertiary, modifier = Modifier.fillMaxWidth().padding(vertical = Tokens.Space.l),
            )
        }
    }
}

@Composable
fun CreativitySlider(value: Float, onChange: (Float) -> Unit) {
    val c = Lens.colors
    var local by remember(value) { mutableStateOf(value) }
    val label = when {
        local < 0.35f -> "Precise"
        local < 0.9f -> "Balanced"
        else -> "Creative"
    }
    Column(Modifier.padding(vertical = Tokens.Space.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LensText("Response style", Tokens.Typography.body, Modifier.weight(1f))
            LensText(label, Tokens.Typography.label, color = c.accent)
        }
        Slider(
            value = local,
            onValueChange = { local = (it * 10).toInt() / 10f },
            onValueChangeFinished = { onChange(local) },
            valueRange = ProviderCatalog.TEMPERATURE_MIN..ProviderCatalog.TEMPERATURE_MAX,
            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.separator),
            modifier = Modifier.semantics { stateDescription = "$label, temperature $local" },
        )
        Row {
            LensText("Precise", Tokens.Typography.caption, color = c.textTertiary, modifier = Modifier.weight(1f))
            LensText("Creative", Tokens.Typography.caption, color = c.textTertiary)
        }
    }
}

// ── Provider ────────────────────────────────────────────────────────────────

@Composable
fun SubScreenHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, tint = Lens.colors.textPrimary)
        LensText(title, Tokens.Typography.title, Modifier.padding(start = Tokens.Space.xs))
    }
}

@Composable
fun ProviderScreen(vm: AppViewModel, padding: PaddingValues, modifier: Modifier = Modifier) {
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        modifier = modifier,
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m),
        verticalArrangement = Arrangement.spacedBy(Tokens.Space.m),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(Tokens.Space.s)) {
                SubScreenHeader("AI provider") { vm.subScreen = null }
                LensText("Any OpenAI-compatible service works, including models on your own computer. Keys are stored only on this device.",
                    Tokens.Typography.callout, color = Lens.colors.textSecondary)
            }
        }
        items(ProviderCatalog.all, key = { it.id }) { p ->
            val configured = remember(settings) { vm.settings.isConfigured(p) }
            PressableSurface(
                onClick = { vm.settings.setProvider(p.id) },
                selected = p.id == settings.providerId,
                onClickLabel = "Use ${p.name}",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Tokens.Space.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LensText(p.name, Tokens.Typography.heading, Modifier.weight(1f), maxLines = 1)
                        if (p.id == settings.providerId) Icon(Icons.Rounded.CheckCircle, "Selected", tint = Lens.colors.accent, modifier = Modifier.size(20.dp))
                    }
                    LensText(p.tagline, Tokens.Typography.caption, color = Lens.colors.textSecondary, maxLines = 2)
                    LensText(
                        when {
                            configured && p.needsKey -> "Key added"
                            configured -> "No key needed"
                            p.needsKey -> "Needs a key"
                            else -> "Needs a server URL"
                        },
                        Tokens.Typography.caption, color = if (configured) Lens.colors.success else Lens.colors.textTertiary,
                    )
                }
            }
        }
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "config-${settings.providerId}") {
            ProviderConfigCard(vm, vm.settings.activeProvider)
        }
    }
}

private sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Ok(val ms: Long) : TestState
    data class Failed(val message: String) : TestState
}

@Composable
fun ProviderConfigCard(vm: AppViewModel, preset: ProviderPreset) {
    val c = Lens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember(preset.id) { mutableStateOf(vm.settings.apiKey(preset)) }
    var model by remember(preset.id) { mutableStateOf(vm.settings.model(preset).takeIf { it != preset.model } ?: "") }
    var endpoint by remember(preset.id) { mutableStateOf(vm.settings.endpoint(preset).takeIf { it != preset.endpoint } ?: "") }
    var reveal by remember { mutableStateOf(false) }
    var test by remember(preset.id) { mutableStateOf<TestState>(TestState.Idle) }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.separator)

    fun save() {
        vm.settings.setApiKey(preset, key)
        vm.settings.setModel(preset, model)
        if (preset.editableEndpoint) vm.settings.setEndpoint(preset, endpoint)
    }

    ContentCard(padding = PaddingValues(Tokens.Space.xl)) {
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LensText("${preset.name} settings", Tokens.Typography.heading, Modifier.weight(1f))
                if (preset.keyUrl.isNotBlank()) LensButton(if (preset.needsKey) "Get a key" else "Learn more", {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(preset.keyUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }, kind = ButtonKind.Plain, icon = Icons.AutoMirrored.Rounded.OpenInNew)
            }
            if (preset.needsKey || preset.editableEndpoint) OutlinedTextField(
                key, { key = it.trim() }, Modifier.fillMaxWidth(),
                label = { Text(if (preset.needsKey) "API key" else "API key (optional)") },
                placeholder = { Text(preset.keyHint, color = c.textTertiary) },
                singleLine = true,
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                trailingIcon = {
                    IconAction(if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (reveal) "Hide key" else "Show key", { reveal = !reveal })
                },
                colors = colors,
            )
            OutlinedTextField(
                model, { model = it.trim() }, Modifier.fillMaxWidth(),
                label = { Text("Model") }, placeholder = { Text(preset.model.ifBlank { "model-name" }, color = c.textTertiary) },
                singleLine = true, colors = colors,
            )
            if (preset.editableEndpoint) OutlinedTextField(
                endpoint, { endpoint = it.trim() }, Modifier.fillMaxWidth(),
                label = { Text("Server URL") },
                placeholder = { Text("http://192.168.1.10:11434/v1/chat/completions", color = c.textTertiary) },
                supportingText = { if (preset.id == "local") Text("Use your computer's network address — “localhost” is this phone.") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), colors = colors,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m)) {
                LensButton("Save & test", {
                    save()
                    test = TestState.Running
                    scope.launch {
                        test = vm.testConnection(preset).fold(
                            onSuccess = { TestState.Ok(it) },
                            onFailure = { TestState.Failed((it as? ProviderError)?.message ?: "Couldn't connect") },
                        )
                    }
                }, enabled = test != TestState.Running)
                AnimatedContent(test, label = "test", modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) { t ->
                    when (t) {
                        TestState.Idle -> {}
                        TestState.Running -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s)) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = c.accent, strokeWidth = 2.dp)
                            LensText("Testing…", Tokens.Typography.callout, color = c.textSecondary)
                        }
                        is TestState.Ok -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.xs)) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = c.success, modifier = Modifier.size(18.dp))
                            LensText("Connected · ${t.ms} ms", Tokens.Typography.callout, color = c.success)
                        }
                        is TestState.Failed -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.xs)) {
                            Icon(Icons.Rounded.Error, null, tint = c.error, modifier = Modifier.size(18.dp))
                            LensText(t.message, Tokens.Typography.callout, color = c.error, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

// ── Diagnostics ─────────────────────────────────────────────────────────────

@Composable
fun DiagnosticsScreen(vm: AppViewModel, padding: PaddingValues, modifier: Modifier = Modifier) {
    val entries by vm.log.entries.collectAsStateWithLifecycle()
    val engine by vm.engine.state.collectAsStateWithLifecycle()
    val c = Lens.colors
    LazyColumn(modifier, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Tokens.Space.s)) {
        item { SubScreenHeader("Diagnostics") { vm.subScreen = null } }
        item {
            ContentCard {
                LensText("Service: ${if (engine.serviceConnected) "connected" else if (vm.serviceEnabled) "enabled, not running" else "off"}", Tokens.Typography.callout)
                LensText("The log holds events and timings only — never your text or keys.", Tokens.Typography.caption, color = c.textSecondary)
                Row(Modifier.padding(top = Tokens.Space.s), horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s)) {
                    LensButton("Copy", { vm.copy(vm.log.exportText(), "log") }, kind = ButtonKind.Glass, icon = Icons.Rounded.ContentCopy, enabled = entries.isNotEmpty())
                    LensButton("Clear", { vm.log.clear() }, kind = ButtonKind.Plain, icon = Icons.Rounded.Delete, enabled = entries.isNotEmpty())
                }
            }
        }
        if (entries.isEmpty()) item { EmptyState(Icons.Rounded.MonitorHeart, "No events yet", "Type a trigger in any app and events will appear here.") }
        items(entries.asReversed(), key = { it.id }) { e ->
            Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s), verticalAlignment = Alignment.Top) {
                Icon(
                    when (e.level) { DiagnosticsLog.Level.Info -> Icons.Rounded.Info; DiagnosticsLog.Level.Warning -> Icons.Rounded.Warning; DiagnosticsLog.Level.Error -> Icons.Rounded.Error },
                    contentDescription = e.level.name,
                    tint = when (e.level) { DiagnosticsLog.Level.Info -> c.textTertiary; DiagnosticsLog.Level.Warning -> c.warning; DiagnosticsLog.Level.Error -> c.error },
                    modifier = Modifier.size(16.dp),
                )
                LensText(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(e.timestamp)), Tokens.Typography.caption, color = c.textTertiary, mono = true)
                LensText(e.message, Tokens.Typography.callout, Modifier.weight(1f))
            }
        }
    }
}
