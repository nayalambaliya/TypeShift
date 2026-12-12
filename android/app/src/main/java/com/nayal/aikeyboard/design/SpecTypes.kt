package com.nayal.aikeyboard.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/** Shadow token. Light and dark use different opacities: dark mode needs deeper shadows to read. */
@Immutable
data class ElevationSpec(val y: Dp, val blur: Dp, val opacityLight: Float, val opacityDark: Float)

@Immutable
data class TypeSpec(val size: TextUnit, val lineHeight: TextUnit, val weight: Int, val tracking: TextUnit) {
    val fontWeight: FontWeight get() = FontWeight(weight)
}

/** Spring in Apple terms (response = period in seconds, damping = fraction of critical). */
@Immutable
data class SpringSpec(val response: Float, val damping: Float) {
    /** Compose stiffness for the same period: k = (2π / response)². */
    val stiffness: Float get() = (2f * Math.PI.toFloat() / response).let { it * it }
}

/** One material role. See docs/design-system.md §Materials. */
@Immutable
data class GlassSpec(
    val lensing: Boolean,
    val clear: Boolean,
    val blur: Dp,
    val refraction: Float,
    val edge: Dp,
    val tintLight: Float,
    val tintDark: Float,
    val saturation: Float,
    val highlight: Float,
    val elevation: ElevationSpec,
    val radius: Dp,
)
