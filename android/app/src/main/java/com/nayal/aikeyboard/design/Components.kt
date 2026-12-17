package com.nayal.aikeyboard.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nayal.aikeyboard.generated.GlassRole
import com.nayal.aikeyboard.generated.Tokens

// ── Background ──────────────────────────────────────────────────────────────

/**
 * A calm base with one light source: a single brand-coloured glow behind the top of the screen,
 * where the hero sits. Static on purpose: animated backgrounds cost battery.
 */
@Composable
fun AtmosphereBackground(modifier: Modifier = Modifier) {
    val c = Lens.colors
    val glow = if (Lens.isDark) 0.22f else 0.10f
    Canvas(modifier.fillMaxSize()) {
        drawRect(c.backgroundBase)
        drawRect(Brush.radialGradient(listOf(c.heroStart.copy(alpha = glow), Color.Transparent), Offset(size.width * 0.15f, size.height * 0.05f), size.width * 1.1f))
    }
}

/** The one loud surface in the app: the brand gradient from the launcher icon, lit from the top-left. */
fun Modifier.heroSurface(shape: Shape = RoundedCornerShape(Tokens.Radius.xl)): Modifier = composed {
    val c = Lens.colors
    this
        .shadow(18.dp, shape, clip = false, ambientColor = c.heroEnd, spotColor = c.heroEnd)
        .background(Brush.linearGradient(listOf(c.heroStart, c.heroEnd)), shape)
        .drawWithCache {
            val sheen = Brush.radialGradient(
                listOf(c.onHero.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(size.width * 0.12f, 0f),
                radius = size.maxDimension * 0.8f,
            )
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawBehind { drawOutline(outline, sheen) }
        }
}

/** Quiet fill for grouped content: no outline, no shadow. Hierarchy comes from type and space. */
val Lens.surface: Color
    @Composable get() = if (isDark) colors.textPrimary.copy(alpha = 0.055f) else colors.backgroundElevated

// ── Text ────────────────────────────────────────────────────────────────────

@Composable
fun LensText(
    text: String,
    spec: TypeSpec,
    modifier: Modifier = Modifier,
    color: Color = Lens.colors.textPrimary,
    maxLines: Int = Int.MAX_VALUE,
    mono: Boolean = false,
) {
    Text(
        text = text,
        modifier = modifier,
        style = spec.toTextStyle().let { if (mono) it.copy(fontFamily = FontFamily.Monospace) else it },
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, detail: String? = null, action: (@Composable RowScope.() -> Unit)? = null) {
    // Centered: the action's 48dp touch target would otherwise sit above the title's baseline.
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Tokens.Space.xxs)) {
            LensText(title, Tokens.Typography.heading, Modifier.semantics { heading() })
            if (detail != null) LensText(detail, Tokens.Typography.callout, color = Lens.colors.textSecondary)
        }
        action?.invoke(this)
    }
}

// ── Surfaces ────────────────────────────────────────────────────────────────

/** Grouped content on the content layer (non-lensing Subtle role). */
@Composable
fun ContentCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(Tokens.Space.l),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Lens.surface, RoundedCornerShape(Tokens.Radius.l))
            .padding(padding),
        content = content,
    )
}

/**
 * A pressable card: scales slightly and brightens on press (spring), announces as a button,
 * and keeps a 48dp minimum touch target.
 */
@Composable
fun PressableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: GlassRole = GlassRole.Subtle,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(Tokens.Space.l),
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) Tokens.Interaction.pressedScale else 1f, lensSpring(Tokens.Motion.snappy), label = "press")
    val c = Lens.colors
    val shape = RoundedCornerShape(role.spec.radius)
    val surface = if (role == GlassRole.Subtle) {
        Modifier
            .background(if (selected) c.accentSoft else Lens.surface, shape)
            .then(if (selected) Modifier.border(1.5.dp, c.accent, shape) else Modifier)
            .then(if (pressed) Modifier.background(c.textPrimary.copy(alpha = 0.05f), shape) else Modifier)
    } else {
        Modifier.glassSurface(role, shape = shape, selected = selected, tint = if (pressed) c.textPrimary.copy(alpha = 0.05f) else null)
    }
    Box(
        modifier
            .scale(scale)
            .defaultMinSize(minHeight = Tokens.Layout.minTouchTarget)
            .then(surface)
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .padding(contentPadding),
        content = content,
    )
}

// ── Buttons ─────────────────────────────────────────────────────────────────

/** Prominent: solid accent. Glass: quiet tonal fill. Plain: text only. OnHero: white, for the hero panel. */
enum class ButtonKind { Prominent, Glass, Plain, OnHero }

@Composable
fun LensButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Prominent,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val c = Lens.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) Tokens.Interaction.pressedScale else 1f, lensSpring(Tokens.Motion.snappy), label = "press")
    val shape = RoundedCornerShape(50)
    val fg = when (kind) {
        ButtonKind.Prominent -> c.onAccent
        ButtonKind.Glass -> c.textPrimary
        ButtonKind.Plain -> c.accent
        ButtonKind.OnHero -> c.heroEnd
    }
    val surface = when (kind) {
        ButtonKind.Prominent -> Modifier.background(
            Brush.verticalGradient(listOf(c.accent.copy(alpha = if (pressed) 0.85f else 1f), c.accent.copy(alpha = if (pressed) 0.75f else 0.9f))), shape,
        )
        ButtonKind.Glass -> Modifier.background(c.textPrimary.copy(alpha = if (pressed) 0.12f else 0.07f), shape)
        ButtonKind.Plain -> Modifier
        ButtonKind.OnHero -> Modifier.background(c.onHero.copy(alpha = if (pressed) 0.85f else 1f), shape)
    }
    Row(
        modifier
            .scale(scale)
            .defaultMinSize(minHeight = Tokens.Layout.minTouchTarget, minWidth = Tokens.Layout.minTouchTarget)
            .then(surface)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Tokens.Space.xl, vertical = Tokens.Space.m)
            .alpha(if (enabled) 1f else Tokens.Interaction.disabledAlpha),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        LensText(text, Tokens.Typography.label, color = fg, maxLines = 1)
    }
}

@Composable
fun IconAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Lens.colors.textSecondary) {
    Box(
        modifier
            .size(Tokens.Layout.minTouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(22.dp))
    }
}

// ── Small pieces ────────────────────────────────────────────────────────────

/** A trigger as the user types it: accent-coloured text, set in the UI face — not a code chip. */
@Composable
fun TriggerChip(trigger: String, modifier: Modifier = Modifier) {
    val c = Lens.colors
    Text(
        trigger,
        modifier = modifier,
        style = Tokens.Typography.label.toTextStyle().copy(fontWeight = FontWeight.SemiBold),
        color = c.accent,
        maxLines = 1,
    )
}

enum class GlyphSize(val side: Dp, val icon: Dp) { Small(28.dp, 16.dp), Regular(36.dp, 20.dp), Large(56.dp, 30.dp) }

/** Small and regular glyphs are bare icons; the large one (detail headers) gets the hero treatment. */
@Composable
fun CommandGlyph(icon: ImageVector, modifier: Modifier = Modifier, size: GlyphSize = GlyphSize.Regular) {
    val c = Lens.colors
    val large = size == GlyphSize.Large
    Box(
        modifier
            .size(size.side)
            .then(if (large) Modifier.heroSurface(CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (large) c.onHero else c.accent, modifier = Modifier.size(size.icon))
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, pulsing: Boolean = false) {
    val alpha = if (pulsing && !Lens.reduceMotion) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse").value
    } else 1f
    Box(modifier.size(8.dp).background(color.copy(alpha = alpha), CircleShape))
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val c = Lens.colors
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Tokens.Layout.minTouchTarget)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = Tokens.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Tokens.Space.m)) {
            LensText(title, Tokens.Typography.body)
            if (subtitle != null) LensText(subtitle, Tokens.Typography.caption, color = c.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
        )
    }
}

@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Lens.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(c.textPrimary.copy(alpha = 0.06f), RoundedCornerShape(Tokens.Radius.s))
            .padding(Tokens.Space.xxs),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Space.xxs),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 40.dp)
                    .then(if (isSelected) Modifier.glassSurface(GlassRole.Secondary, shape = RoundedCornerShape(Tokens.Radius.s - 2.dp)) else Modifier)
                    .clip(RoundedCornerShape(Tokens.Radius.s - 2.dp))
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = Tokens.Space.s),
                contentAlignment = Alignment.Center,
            ) {
                LensText(label(option), Tokens.Typography.label, color = if (isSelected) c.textPrimary else c.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = Lens.colors
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = Tokens.Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            LensText(title, Tokens.Typography.body, maxLines = 1)
            if (subtitle != null) LensText(subtitle, Tokens.Typography.caption, color = c.textSecondary, maxLines = 2)
        }
        trailing?.invoke()
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Lens.colors.separator))
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier) {
    val c = Lens.colors
    Column(
        modifier.fillMaxWidth().padding(Tokens.Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.Space.s),
    ) {
        Icon(icon, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(40.dp))
        LensText(title, Tokens.Typography.heading)
        LensText(message, Tokens.Typography.callout, color = c.textSecondary, modifier = Modifier.widthIn(max = 320.dp))
    }
}

// ── Toast ───────────────────────────────────────────────────────────────────

@Composable
fun ToastPill(message: String?, icon: ImageVector?, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = message != null, modifier = modifier, enter = materializeIn(), exit = materializeOut()) {
        Row(
            Modifier
                .glassSurface(GlassRole.Floating)
                .padding(horizontal = Tokens.Space.l, vertical = Tokens.Space.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Tokens.Space.s),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = Lens.colors.accent, modifier = Modifier.size(18.dp))
            LensText(message ?: "", Tokens.Typography.label, maxLines = 2)
        }
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))
