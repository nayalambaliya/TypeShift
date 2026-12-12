package com.nayal.aikeyboard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nayal.aikeyboard.design.AtmosphereBackground
import com.nayal.aikeyboard.design.GlassHost
import com.nayal.aikeyboard.design.Lens
import com.nayal.aikeyboard.design.LensText
import com.nayal.aikeyboard.design.ToastPill
import com.nayal.aikeyboard.design.glassSurface
import com.nayal.aikeyboard.design.lensSpring
import com.nayal.aikeyboard.design.springOf
import androidx.compose.animation.core.tween
import com.nayal.aikeyboard.generated.GlassRole
import com.nayal.aikeyboard.generated.Tokens
import com.nayal.aikeyboard.ui.screens.ActivityScreen
import com.nayal.aikeyboard.ui.screens.CommandsScreen
import com.nayal.aikeyboard.ui.screens.DiagnosticsScreen
import com.nayal.aikeyboard.ui.screens.HomeScreen
import com.nayal.aikeyboard.ui.screens.OnboardingScreen
import com.nayal.aikeyboard.ui.screens.ProviderScreen
import com.nayal.aikeyboard.ui.screens.SettingsScreen

/** Window-width classes from tokens (Material breakpoints). */
enum class WidthClass { Compact, Medium, Expanded }

private val Destination.icon: ImageVector
    get() = when (this) {
        Destination.Home -> Icons.Rounded.Home
        Destination.Commands -> Icons.Rounded.Bolt
        Destination.Activity -> Icons.Rounded.History
        Destination.Settings -> Icons.Rounded.Settings
    }

@Composable
fun TypeShiftRoot(vm: AppViewModel) {
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    AnimatedContent(
        targetState = settings.onboardingCompleted,
        transitionSpec = { fadeIn(springOf(Tokens.Motion.smooth)) togetherWith fadeOut(springOf(Tokens.Motion.smooth)) },
        label = "root",
    ) { onboarded ->
        if (onboarded) AppShell(vm) else OnboardingScreen(vm)
    }
}

@Composable
private fun AppShell(vm: AppViewModel) {
    BackHandler(enabled = vm.subScreen != null || vm.destination != Destination.Home) { vm.back() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthClass = when {
            maxWidth < Tokens.Breakpoint.medium -> WidthClass.Compact
            maxWidth < Tokens.Breakpoint.expanded -> WidthClass.Medium
            else -> WidthClass.Expanded
        }
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val ltr = LocalLayoutDirection.current

        when (widthClass) {
            WidthClass.Compact -> {
                // Content scrolls under a floating glass tab bar, so it is part of the backdrop.
                val tabBarSpace = 64.dp + Tokens.Space.l * 2
                GlassHost(
                    modifier = Modifier.fillMaxSize(),
                    background = {
                        AtmosphereBackground()
                        DestinationContent(
                            vm, widthClass,
                            PaddingValues(
                                start = insets.calculateStartPadding(ltr) + Tokens.Space.l,
                                end = insets.calculateEndPadding(ltr) + Tokens.Space.l,
                                top = insets.calculateTopPadding() + Tokens.Space.m,
                                bottom = insets.calculateBottomPadding() + tabBarSpace,
                            ),
                        )
                    },
                    overlay = {
                        FloatingTabBar(
                            selected = vm.destination,
                            onSelect = vm::navigate,
                            badge = 0,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(bottom = Tokens.Space.l),
                        )
                        ToastPill(
                            vm.toast, Icons.Rounded.CheckCircle,
                            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = Tokens.Space.s),
                        )
                    },
                )
            }
            WidthClass.Medium, WidthClass.Expanded -> {
                GlassHost(
                    modifier = Modifier.fillMaxSize(),
                    background = { AtmosphereBackground() },
                    overlay = {
                        Row(Modifier.fillMaxSize()) {
                            if (widthClass == WidthClass.Medium) {
                                NavRail(vm.destination, vm::navigate, Modifier.fillMaxHeight().padding(insets.let {
                                    PaddingValues(start = it.calculateStartPadding(ltr) + Tokens.Space.m, top = it.calculateTopPadding() + Tokens.Space.m, bottom = it.calculateBottomPadding() + Tokens.Space.m)
                                }))
                            } else {
                                Sidebar(vm.destination, vm::navigate, Modifier.fillMaxHeight().padding(insets.let {
                                    PaddingValues(start = it.calculateStartPadding(ltr) + Tokens.Space.m, top = it.calculateTopPadding() + Tokens.Space.m, bottom = it.calculateBottomPadding() + Tokens.Space.m)
                                }))
                            }
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                DestinationContent(
                                    vm, widthClass,
                                    PaddingValues(
                                        start = Tokens.Space.xl,
                                        end = insets.calculateEndPadding(ltr) + Tokens.Space.xl,
                                        top = insets.calculateTopPadding() + Tokens.Space.l,
                                        bottom = insets.calculateBottomPadding() + Tokens.Space.l,
                                    ),
                                )
                                ToastPill(vm.toast, Icons.Rounded.CheckCircle, Modifier.align(Alignment.TopCenter).padding(top = insets.calculateTopPadding() + Tokens.Space.s))
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun DestinationContent(vm: AppViewModel, widthClass: WidthClass, padding: PaddingValues) {
    val key = vm.subScreen?.name ?: vm.destination.name
    val reduceMotion = Lens.reduceMotion
    AnimatedContent(
        targetState = key,
        transitionSpec = {
            val pushing = vm.subScreen != null
            val spring = springOf<Float>(Tokens.Motion.smooth)
            if (reduceMotion) fadeIn(tween(Tokens.Motion.reducedMotionMillis)) togetherWith fadeOut(tween(Tokens.Motion.reducedMotionMillis))
            else (fadeIn(spring) + slideInHorizontally(springOf(Tokens.Motion.smooth)) { if (pushing) it / 6 else -it / 12 }) togetherWith
                (fadeOut(spring) + slideOutHorizontally(springOf(Tokens.Motion.smooth)) { if (pushing) -it / 12 else it / 6 })
        },
        label = "destination",
    ) { target ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val inner = Modifier.fillMaxSize().widthIn(max = Tokens.Layout.contentMaxWidth + 160.dp)
            when (target) {
                SubScreen.Provider.name -> ProviderScreen(vm, padding, inner)
                SubScreen.Diagnostics.name -> DiagnosticsScreen(vm, padding, inner)
                Destination.Home.name -> HomeScreen(vm, widthClass, padding, inner)
                Destination.Commands.name -> CommandsScreen(vm, widthClass, padding, Modifier.fillMaxSize())
                Destination.Activity.name -> ActivityScreen(vm, widthClass, padding, Modifier.fillMaxSize())
                Destination.Settings.name -> SettingsScreen(vm, padding, inner)
            }
        }
    }
}

// ── Navigation chrome ───────────────────────────────────────────────────────

/** Compact: a floating Liquid-Glass tab bar (Navigation role) with a sliding selection lens. */
@Composable
private fun FloatingTabBar(selected: Destination, onSelect: (Destination) -> Unit, badge: Int, modifier: Modifier = Modifier) {
    val items = Destination.entries
    val itemWidth = 76.dp
    val index = items.indexOf(selected)
    val lensOffset by animateDpAsState(itemWidth * index, lensSpring(Tokens.Motion.lively), label = "tab")
    Box(
        modifier
            .glassSurface(GlassRole.Navigation, shape = RoundedCornerShape(50))
            .padding(Tokens.Space.xs),
    ) {
        // Selection lens slides between tabs.
        Box(
            Modifier
                .offset(x = lensOffset)
                .size(width = itemWidth, height = 56.dp)
                .background(Lens.colors.accent.copy(alpha = if (Lens.isDark) 0.22f else 0.14f), RoundedCornerShape(50)),
        )
        Row {
            items.forEach { d ->
                val isSelected = d == selected
                Column(
                    Modifier
                        .size(width = itemWidth, height = 56.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Tab) { onSelect(d) }
                        .semantics { this.selected = isSelected; contentDescription = d.title },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val tint = if (isSelected) Lens.colors.accent else Lens.colors.textSecondary
                    Icon(d.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                    LensText(d.title, Tokens.Typography.caption, color = tint, maxLines = 1)
                }
            }
        }
    }
}

/** Medium: a glass navigation rail. */
@Composable
private fun NavRail(selected: Destination, onSelect: (Destination) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .width(80.dp)
            .glassSurface(GlassRole.Navigation)
            .padding(vertical = Tokens.Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.Space.s),
    ) {
        Destination.entries.forEach { d ->
            val isSelected = d == selected
            Column(
                Modifier
                    .size(width = 64.dp, height = 60.dp)
                    .clip(RoundedCornerShape(Tokens.Radius.m))
                    .background(if (isSelected) Lens.colors.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(d) }
                    .semantics { this.selected = isSelected },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val tint = if (isSelected) Lens.colors.accent else Lens.colors.textSecondary
                Icon(d.icon, contentDescription = null, tint = tint)
                LensText(d.title, Tokens.Typography.caption, color = tint, maxLines = 1)
            }
        }
    }
}

/** Expanded (tablets, foldables, desktop windows): a glass sidebar like macOS. */
@Composable
private fun Sidebar(selected: Destination, onSelect: (Destination) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .width(Tokens.Layout.sidebarWidth)
            .glassSurface(GlassRole.Navigation)
            .padding(Tokens.Space.m),
        verticalArrangement = Arrangement.spacedBy(Tokens.Space.xxs),
    ) {
        LensText("TypeShift", Tokens.Typography.title, Modifier.padding(Tokens.Space.m))
        Spacer(Modifier.height(Tokens.Space.s))
        Destination.entries.forEach { d ->
            val isSelected = d == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(Tokens.Layout.minTouchTarget)
                    .clip(RoundedCornerShape(Tokens.Radius.s))
                    .background(if (isSelected) Lens.colors.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(d) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = Tokens.Space.m),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m),
            ) {
                val tint = if (isSelected) Lens.colors.accent else Lens.colors.textSecondary
                Icon(d.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                LensText(d.title, Tokens.Typography.label, color = if (isSelected) Lens.colors.textPrimary else Lens.colors.textSecondary)
            }
        }
    }
}

