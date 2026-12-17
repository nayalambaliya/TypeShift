package com.nayal.aikeyboard.design

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import com.nayal.aikeyboard.R
import com.nayal.aikeyboard.generated.Palette
import com.nayal.aikeyboard.generated.Tokens

val LocalPalette = staticCompositionLocalOf { Tokens.LightPalette }
val LocalIsDark = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalGlassTier = staticCompositionLocalOf { GlassTier.Solid }

/** Shorthand for the current palette: `Lens.colors.accent`. */
object Lens {
    val colors: Palette @Composable get() = LocalPalette.current
    val isDark: Boolean @Composable get() = LocalIsDark.current
    val reduceMotion: Boolean @Composable get() = LocalReduceMotion.current
    val glassTier: GlassTier @Composable get() = LocalGlassTier.current
}

/**
 * Two faces. Instrument Serif (one weight) sets display and title — the "edited page" voice;
 * DM Sans sets everything you read or tap. Both are bundled (OFL) so every phone looks the same.
 */
object LensFonts {
    val Display = FontFamily(
        Font(R.font.instrument_serif, FontWeight.Normal),
        Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
    )
    val Text = FontFamily(
        Font(R.font.dm_sans_regular, FontWeight.Normal),
        Font(R.font.dm_sans_medium, FontWeight.Medium),
        Font(R.font.dm_sans_semibold, FontWeight.SemiBold),
        Font(R.font.dm_sans_semibold, FontWeight.Bold),
    )
}

private fun TypeSpec.isDisplayFace() = this == Tokens.Typography.display || this == Tokens.Typography.title

fun TypeSpec.toTextStyle() = TextStyle(
    fontFamily = if (isDisplayFace()) LensFonts.Display else LensFonts.Text,
    fontSize = size,
    lineHeight = lineHeight,
    fontWeight = fontWeight,
    letterSpacing = tracking,
)

private val LensTypography = Typography(
    displaySmall = Tokens.Typography.display.toTextStyle(),
    headlineSmall = Tokens.Typography.title.toTextStyle(),
    titleLarge = Tokens.Typography.title.toTextStyle(),
    titleMedium = Tokens.Typography.heading.toTextStyle(),
    titleSmall = Tokens.Typography.label.toTextStyle(),
    bodyLarge = Tokens.Typography.body.toTextStyle(),
    bodyMedium = Tokens.Typography.callout.toTextStyle(),
    bodySmall = Tokens.Typography.caption.toTextStyle(),
    labelLarge = Tokens.Typography.label.toTextStyle(),
    labelMedium = Tokens.Typography.caption.toTextStyle(),
    labelSmall = Tokens.Typography.caption.toTextStyle(),
)

/**
 * The app theme. Light and dark palettes are tuned separately (tokens.json), and Material
 * components are mapped onto them so system controls (switches, sliders, fields) match.
 */
@Composable
fun LensTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (darkTheme) Tokens.DarkPalette else Tokens.LightPalette
    val scheme = if (darkTheme) darkColorScheme(
        primary = palette.accent, onPrimary = palette.onAccent,
        primaryContainer = palette.accentSoft, onPrimaryContainer = palette.textPrimary,
        secondary = palette.accent, onSecondary = palette.onAccent,
        secondaryContainer = palette.accentSoft, onSecondaryContainer = palette.textPrimary,
        background = palette.backgroundBase, onBackground = palette.textPrimary,
        surface = palette.backgroundElevated, onSurface = palette.textPrimary,
        surfaceVariant = palette.backgroundElevated, onSurfaceVariant = palette.textSecondary,
        surfaceContainer = palette.backgroundElevated, surfaceContainerHigh = palette.backgroundElevated,
        surfaceContainerLow = palette.backgroundElevated, surfaceContainerHighest = palette.backgroundElevated,
        outline = palette.textTertiary, outlineVariant = palette.separator,
        error = palette.error,
    ) else lightColorScheme(
        primary = palette.accent, onPrimary = palette.onAccent,
        primaryContainer = palette.accentSoft, onPrimaryContainer = palette.textPrimary,
        secondary = palette.accent, onSecondary = palette.onAccent,
        secondaryContainer = palette.accentSoft, onSecondaryContainer = palette.textPrimary,
        background = palette.backgroundBase, onBackground = palette.textPrimary,
        surface = palette.backgroundElevated, onSurface = palette.textPrimary,
        surfaceVariant = palette.backgroundElevated, onSurfaceVariant = palette.textSecondary,
        surfaceContainer = palette.backgroundElevated, surfaceContainerHigh = palette.backgroundElevated,
        surfaceContainerLow = palette.backgroundElevated, surfaceContainerHighest = palette.backgroundElevated,
        outline = palette.textTertiary, outlineVariant = palette.separator,
        error = palette.error,
    )

    val context = LocalContext.current
    val reduceMotion = remember { animationsDisabled(context) }
    val tier = rememberGlassTier()

    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalIsDark provides darkTheme,
        LocalReduceMotion provides reduceMotion,
        LocalGlassTier provides tier,
    ) {
        MaterialTheme(colorScheme = scheme, typography = LensTypography, content = content)
    }
}

/** "Remove animations" (Accessibility) sets the animator scale to 0. */
private fun animationsDisabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/**
 * Performance tier for glass, re-evaluated when Battery Saver toggles.
 * Full: blur + AGSL lens (API 33+). Reduced: blur only (API 31–32, or Battery Saver). Solid: tinted fill.
 */
@Composable
private fun rememberGlassTier(): GlassTier {
    val context = LocalContext.current
    var powerSave by remember { mutableStateOf(context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                powerSave = c.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return when {
        Build.VERSION.SDK_INT >= 33 && !powerSave -> GlassTier.Full
        Build.VERSION.SDK_INT >= 31 -> GlassTier.Reduced
        else -> GlassTier.Solid
    }
}
