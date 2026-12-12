package com.nayal.aikeyboard.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nayal.aikeyboard.design.AtmosphereBackground
import com.nayal.aikeyboard.design.ButtonKind
import com.nayal.aikeyboard.design.GlassHost
import com.nayal.aikeyboard.design.Lens
import com.nayal.aikeyboard.design.LensButton
import com.nayal.aikeyboard.design.LensText
import com.nayal.aikeyboard.design.glassSurface
import com.nayal.aikeyboard.design.lensSpring
import com.nayal.aikeyboard.design.springOf
import com.nayal.aikeyboard.design.toTextStyle
import com.nayal.aikeyboard.generated.GlassRole
import com.nayal.aikeyboard.generated.ProviderCatalog
import com.nayal.aikeyboard.generated.Tokens
import com.nayal.aikeyboard.ui.AppViewModel
import kotlinx.coroutines.delay

private enum class Step(val title: String) { Welcome("Welcome"), Access("Access"), Provider("AI"), Try("Try it") }

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = Step.entries[stepIndex]
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val providerReady = remember(settings) { vm.settings.isConfigured(vm.settings.activeProvider) }

    BackHandler(enabled = stepIndex > 0) { stepIndex-- }

    val canContinue = when (step) {
        Step.Access -> vm.serviceEnabled
        Step.Provider -> providerReady
        else -> true
    }

    GlassHost(
        modifier = Modifier.fillMaxSize(),
        background = { AtmosphereBackground() },
        overlay = {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StepDots(stepIndex, Modifier.padding(top = Tokens.Space.xl))
                AnimatedContent(
                    targetState = stepIndex,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (fadeIn(springOf(Tokens.Motion.smooth)) + slideInHorizontally(springOf(Tokens.Motion.smooth)) { if (forward) it / 4 else -it / 4 }) togetherWith
                            (fadeOut(springOf(Tokens.Motion.smooth)) + slideOutHorizontally(springOf(Tokens.Motion.smooth)) { if (forward) -it / 4 else it / 4 })
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "step",
                ) { index ->
                    Box(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Tokens.Space.xl),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(Modifier.widthIn(max = 520.dp).padding(vertical = Tokens.Space.xl), horizontalAlignment = Alignment.CenterHorizontally) {
                            when (Step.entries[index]) {
                                Step.Welcome -> WelcomeStep()
                                Step.Access -> AccessStep(vm)
                                Step.Provider -> ProviderStep(vm)
                                Step.Try -> TryStep(vm)
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(horizontal = Tokens.Space.xl, vertical = Tokens.Space.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (stepIndex > 0) LensButton("Back", { stepIndex-- }, kind = ButtonKind.Glass)
                    Spacer(Modifier.weight(1f))
                    if (!canContinue) LensButton("Skip", { stepIndex++ }, kind = ButtonKind.Plain)
                    LensButton(
                        if (step == Step.Try) "Start" else "Continue",
                        { if (step == Step.Try) vm.completeOnboarding() else stepIndex++ },
                        enabled = canContinue,
                    )
                }
            }
        },
    )
}

@Composable
private fun StepDots(index: Int, modifier: Modifier = Modifier) {
    Row(modifier.semantics { contentDescription = "Step ${index + 1} of ${Step.entries.size}: ${Step.entries[index].title}" }, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s)) {
        Step.entries.forEachIndexed { i, _ ->
            val width by animateDpAsState(if (i == index) 28.dp else 8.dp, lensSpring(Tokens.Motion.snappy), label = "dot")
            Box(
                Modifier
                    .size(width = width, height = 8.dp)
                    .background(if (i <= index) Lens.colors.accent else Lens.colors.separator, RoundedCornerShape(50)),
            )
        }
    }
}

@Composable
private fun StepHeader(icon: ImageVector, title: String, detail: String) {
    val c = Lens.colors
    Box(Modifier.size(80.dp).glassSurface(GlassRole.Primary, shape = CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(38.dp))
    }
    Spacer(Modifier.height(Tokens.Space.xl))
    androidx.compose.material3.Text(
        title, style = Tokens.Typography.title.toTextStyle(), color = c.textPrimary, textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(Tokens.Space.s))
    androidx.compose.material3.Text(detail, style = Tokens.Typography.body.toTextStyle(), color = c.textSecondary, textAlign = TextAlign.Center)
    Spacer(Modifier.height(Tokens.Space.xl))
}

@Composable
private fun WelcomeStep() {
    StepHeader(Icons.Rounded.TextFields, "Rewrite text anywhere", "Type a command at the end of your text in any app. TypeShift replaces it in place.")
    TriggerDemo()
}

@Composable
private fun TriggerDemo() {
    val c = Lens.colors
    val reduce = Lens.reduceMotion
    var after by remember { mutableStateOf(reduce) }
    LaunchedEffect(reduce) {
        while (!reduce) {
            delay(2200)
            after = !after
        }
    }
    Box(Modifier.fillMaxWidth().glassSurface(GlassRole.Subtle).padding(Tokens.Space.l), contentAlignment = Alignment.CenterStart) {
        AnimatedContent(after, transitionSpec = { fadeIn(springOf(Tokens.Motion.smooth)) togetherWith fadeOut(springOf(Tokens.Motion.smooth)) }, label = "demo") { showAfter ->
            if (showAfter) LensText("I think we should meet tomorrow to discuss the plan.", Tokens.Typography.body)
            else Row {
                LensText("i think we shud meet tmrw to discus the plan ", Tokens.Typography.body)
                LensText("?fix", Tokens.Typography.body, color = c.accent, mono = true)
            }
        }
    }
}

@Composable
private fun AccessStep(vm: AppViewModel) {
    val context = LocalContext.current
    val c = Lens.colors
    if (vm.serviceEnabled) {
        StepHeader(Icons.Rounded.CheckCircle, "TypeShift is on", "It can now see commands you type and replace your text.")
    } else {
        StepHeader(
            Icons.Rounded.AccessibilityNew, "Turn on TypeShift",
            "Android asks you to approve apps that work with text in other apps. TypeShift never reads password fields, and your text goes only to the AI provider you choose.",
        )
        LensButton("Open Accessibility settings", {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }, icon = Icons.Rounded.TouchApp)
        Spacer(Modifier.height(Tokens.Space.m))
        LensText("Find TypeShift under Installed apps (or Downloaded apps), then turn it on.", Tokens.Typography.caption, color = c.textTertiary)
    }
}

@Composable
private fun ProviderStep(vm: AppViewModel) {
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    StepHeader(Icons.Rounded.Key, "Connect an AI provider", "Groq is free and fast. You can switch any time in Settings.")
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Tokens.Space.s),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ProviderCatalog.all.forEach { p ->
            LensButton(p.name, { vm.settings.setProvider(p.id) }, kind = if (p.id == settings.providerId) ButtonKind.Prominent else ButtonKind.Glass)
        }
    }
    Spacer(Modifier.height(Tokens.Space.l))
    androidx.compose.runtime.key(settings.providerId) { ProviderConfigCard(vm, vm.settings.activeProvider) }
}

@Composable
private fun TryStep(vm: AppViewModel) {
    StepHeader(Icons.Rounded.TextFields, "Try it here", "Add ?fix to the end and pause. Then try it in WhatsApp, Gmail or your browser.")
    Playground(vm, initialText = "hey can u send me the report by tmrw, thx")
}
