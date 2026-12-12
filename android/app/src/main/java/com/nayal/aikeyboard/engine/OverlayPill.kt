package com.nayal.aikeyboard.engine

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nayal.aikeyboard.design.LensTheme
import com.nayal.aikeyboard.design.LensText
import com.nayal.aikeyboard.design.Lens
import com.nayal.aikeyboard.design.glassSurface
import com.nayal.aikeyboard.design.materializeIn
import com.nayal.aikeyboard.design.materializeOut
import com.nayal.aikeyboard.generated.GlassRole
import com.nayal.aikeyboard.generated.Tokens

/**
 * The floating status pill shown over other apps while a transform runs.
 *
 * It can't sample the other app's pixels (Android doesn't allow that), so the Floating role falls
 * back to its near-opaque tint. Padding around the pill leaves room for its shadow inside the
 * WRAP_CONTENT window. Announces each phase through a polite live region for TalkBack.
 */
@Composable
internal fun OverlayPill(
    phase: OverlayPhase?,
    onCancel: () -> Unit,
    onUndo: () -> Unit,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Keep the last phase so the pill still has content while its exit animation plays.
    var lastPhase by remember { mutableStateOf(phase) }
    if (phase != null) lastPhase = phase
    LensTheme {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            AnimatedVisibility(visible = phase != null, enter = materializeIn(), exit = materializeOut()) {
                val shown = lastPhase ?: return@AnimatedVisibility
                Row(
                    Modifier
                        .widthIn(max = 360.dp)
                        .glassSurface(GlassRole.Floating)
                        .padding(start = Tokens.Space.l, end = Tokens.Space.s, top = Tokens.Space.s, bottom = Tokens.Space.s)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m),
                ) {
                    AnimatedContent(
                        targetState = shown,
                        contentKey = { it::class },
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "pill",
                    ) { p -> PillBody(p, onCancel, onUndo, onAction, onDismiss) }
                }
            }
        }
    }
}

@Composable
private fun PillBody(
    p: OverlayPhase,
    onCancel: () -> Unit,
    onUndo: () -> Unit,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Lens.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Space.m)) {
        when (p) {
            is OverlayPhase.Working -> {
                if (Lens.reduceMotion) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                } else {
                    CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                }
                LensText(p.title, Tokens.Typography.label, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                PillAction(icon = { Icon(Icons.Rounded.Close, null, tint = c.textSecondary, modifier = Modifier.size(18.dp)) }, label = "Cancel", onClick = onCancel)
            }
            is OverlayPhase.Success -> {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(18.dp))
                LensText(p.title, Tokens.Typography.label, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                if (p.canUndo) PillTextAction("Undo", c.accent, onUndo, icon = { Icon(Icons.AutoMirrored.Rounded.Undo, null, tint = c.accent, modifier = Modifier.size(16.dp)) })
                else PillAction(icon = { Icon(Icons.Rounded.Close, null, tint = c.textSecondary, modifier = Modifier.size(18.dp)) }, label = "Dismiss", onClick = onDismiss)
            }
            is OverlayPhase.Info -> {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                LensText(p.message, Tokens.Typography.label, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
                PillAction(icon = { Icon(Icons.Rounded.Close, null, tint = c.textSecondary, modifier = Modifier.size(18.dp)) }, label = "Dismiss", onClick = onDismiss)
            }
            is OverlayPhase.Failure -> {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = c.error, modifier = Modifier.size(18.dp))
                LensText(p.message, Tokens.Typography.label, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
                if (p.actionTitle != null) PillTextAction(p.actionTitle, c.accent, onAction)
                else PillAction(icon = { Icon(Icons.Rounded.Close, null, tint = c.textSecondary, modifier = Modifier.size(18.dp)) }, label = "Dismiss", onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun PillAction(icon: @Composable () -> Unit, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(Tokens.Layout.minTouchTarget)
            .clip(RoundedCornerShape(50))
            .focusProperties { canFocus = false }   // never steal focus from the field being typed in
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { this.contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { icon() }
}

@Composable
private fun PillTextAction(text: String, color: Color, onClick: () -> Unit, icon: (@Composable () -> Unit)? = null) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .focusProperties { canFocus = false }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Tokens.Space.m, vertical = Tokens.Space.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Tokens.Space.xs),
    ) {
        icon?.invoke()
        LensText(text, Tokens.Typography.label, color = color, maxLines = 1)
    }
}
