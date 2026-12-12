package com.nayal.aikeyboard.design

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.nayal.aikeyboard.generated.GlassRole
import com.nayal.aikeyboard.generated.Tokens

// ─────────────────────────────────────────────────────────────────────────────
// Lens glass for Android.
//
// Android has no system Liquid Glass, so lensing surfaces sample a *backdrop*: the screen content
// behind them is recorded once per frame into a GraphicsLayer (GlassBackdrop), and every glass
// surface redraws its own region of that layer through a RenderEffect:
//   Full     (API 33+)        blur → AGSL lens (edge refraction + saturation)
//   Reduced  (API 31–32, or Battery Saver)  blur only
//   Solid    (API ≤ 30, or no backdrop)      opaque tinted fill
// On top: tint, a top-leading specular sheen and a hairline rim — one light source everywhere.
// Content-layer roles (Subtle, Secondary) never lens (no glass on content), they get a quiet fill.
// ─────────────────────────────────────────────────────────────────────────────

enum class GlassTier { Full, Reduced, Solid }

/** The recorded backdrop that lensing surfaces sample. */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var originInRoot by mutableStateOf(Offset.Zero)
    internal var hasContent by mutableStateOf(false)
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/**
 * Hosts content that glass can float over. [background] is recorded as the backdrop; [overlay]
 * (bars, floating buttons) is drawn above it and may use lensing glass.
 */
@Composable
fun GlassHost(
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val backdrop = rememberGlassBackdrop()
    val tier = Lens.glassTier
    CompositionLocalProvider(LocalGlassBackdrop provides backdrop.takeIf { tier != GlassTier.Solid }) {
        Box(modifier) {
            Box(
                Modifier
                    .matchParentSize()
                    .then(if (tier != GlassTier.Solid) Modifier.glassBackdropSource(backdrop) else Modifier),
                content = background,
            )
            overlay()
        }
    }
}

fun Modifier.glassBackdropSource(backdrop: GlassBackdrop): Modifier = this
    .onGloballyPositioned { backdrop.originInRoot = it.positionInRoot() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        backdrop.hasContent = true
        drawLayer(backdrop.layer)
    }

/** Applies a material role. Pass [shape] to override the role's token radius. */
fun Modifier.glassSurface(
    role: GlassRole,
    shape: Shape? = null,
    selected: Boolean = false,
    tint: Color? = null,
): Modifier = composed {
    val spec = role.spec
    val resolvedShape = shape ?: if (spec.radius >= 900.dp) RoundedCornerShape(50) else RoundedCornerShape(spec.radius)
    val palette = Lens.colors
    val dark = Lens.isDark
    val tier = Lens.glassTier
    val backdrop = LocalGlassBackdrop.current
    val lensing = spec.lensing && tier != GlassTier.Solid && backdrop != null
    val sampleLayer = if (lensing) rememberGraphicsLayer() else null
    var positionInRoot by remember { mutableStateOf(Offset.Zero) }

    val elevation = spec.elevation
    val shadowAlpha = if (dark) elevation.opacityDark else elevation.opacityLight
    val tintAlpha = when {
        !lensing && spec.lensing -> 0.94f               // no backdrop: near-opaque so text stays legible
        lensing -> if (dark) spec.tintDark else spec.tintLight
        else -> 1f
    }
    val baseFill = when {
        lensing || spec.lensing -> palette.glassTint.copy(alpha = tintAlpha * if (spec.clear) 0.6f else 1f)
        else -> palette.surfaceContent
    }

    this
        .then(
            if (elevation.blur > 0.dp && shadowAlpha > 0f) Modifier.shadow(
                elevation = elevation.blur / 2,
                shape = resolvedShape,
                clip = false,
                ambientColor = palette.glassShadow.copy(alpha = shadowAlpha),
                spotColor = palette.glassShadow.copy(alpha = shadowAlpha),
            ) else Modifier,
        )
        .onGloballyPositioned { if (lensing) positionInRoot = it.positionInRoot() }
        .drawWithCache {
            // Rebuilt only when size, shape or tier change — the shader needs the real geometry.
            val outline = resolvedShape.createOutline(size, layoutDirection, this)
            val path = outline.toPath()
            val cornerPx = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
            val effect = if (lensing) glassEffect(
                blurPx = spec.blur.toPx(), refraction = spec.refraction, edgePx = spec.edge.toPx(),
                saturation = spec.saturation, width = size.width, height = size.height, cornerPx = cornerPx, tier = tier,
            ) else null
            val rimWidth = 1.dp.toPx()
            onDrawWithContent {
                if (sampleLayer != null && backdrop != null && backdrop.hasContent) {
                    val offset = positionInRoot - backdrop.originInRoot
                    sampleLayer.renderEffect = effect
                    sampleLayer.record {
                        translate(-offset.x, -offset.y) { drawLayer(backdrop.layer) }
                    }
                    clipPath(path) { drawLayer(sampleLayer) }
                }
                drawPath(path, baseFill)
                if (selected) drawPath(path, palette.accent.copy(alpha = Tokens.Interaction.selectedAccentTint))
                tint?.let { drawPath(path, it) }
                drawLighting(path, spec.highlight, spec.lensing, palette.glassHighlight, palette.glassRim, dark, rimWidth)
                if (selected) drawPath(path, palette.accent.copy(alpha = 0.55f), style = Stroke(rimWidth))
                drawContent()
            }
        }
}

/** Top-leading light: a soft specular sheen (lensing only) and a rim that fades toward bottom-trailing. */
private fun DrawScope.drawLighting(path: Path, highlight: Float, lensing: Boolean, sheen: Color, rim: Color, dark: Boolean, rimWidth: Float) {
    if (lensing) {
        drawPath(
            path,
            Brush.linearGradient(
                0f to sheen.copy(alpha = highlight * if (dark) 0.10f else 0.32f),
                0.45f to sheen.copy(alpha = 0f),
                start = Offset.Zero,
                end = Offset(size.width * 0.6f, size.height),
            ),
        )
    }
    drawPath(
        path,
        Brush.linearGradient(
            0f to rim.copy(alpha = (rim.alpha * (0.6f + highlight)).coerceAtMost(1f)),
            // Never fade to zero: the trailing edge must still read as an edge (dark mode especially).
            1f to rim.copy(alpha = rim.alpha * 0.35f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        style = Stroke(width = rimWidth),
    )
}

private fun Outline.toPath(): Path = when (this) {
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
    is Outline.Generic -> path
}

private fun glassEffect(
    blurPx: Float, refraction: Float, edgePx: Float, saturation: Float,
    width: Float, height: Float, cornerPx: Float, tier: GlassTier,
): RenderEffect? {
    if (Build.VERSION.SDK_INT < 31 || width <= 0f || height <= 0f) return null
    return if (tier == GlassTier.Full && Build.VERSION.SDK_INT >= 33) {
        LensShader.effect(blurPx, refraction, edgePx, saturation, width, height, cornerPx)
    } else {
        BlurEffect(blurPx, blurPx, TileMode.Clamp)
    }
}

/** AGSL lens: bends samples near the edge inward (magnifying the rim) and lifts saturation. */
@RequiresApi(33)
private object LensShader {
    private const val SOURCE = """
        uniform shader content;
        uniform float2 size;
        uniform float radius;
        uniform float edge;
        uniform float refraction;
        uniform float saturation;

        float sdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        half4 main(float2 coord) {
            float2 h = size * 0.5;
            float2 p = coord - h;
            float r = min(radius, min(h.x, h.y));
            float d = -sdRoundRect(p, h, r);
            float2 at = coord;
            if (d > 0.0 && d < edge) {
                float2 n = normalize(float2(
                    sdRoundRect(p + float2(1.0, 0.0), h, r) - sdRoundRect(p - float2(1.0, 0.0), h, r),
                    sdRoundRect(p + float2(0.0, 1.0), h, r) - sdRoundRect(p - float2(0.0, 1.0), h, r)) + 1e-4);
                float t = 1.0 - d / edge;
                at = coord - n * refraction * edge * t * t;
            }
            half4 c = content.eval(at);
            half l = dot(c.rgb, half3(0.2126, 0.7152, 0.0722));
            c.rgb = mix(half3(l), c.rgb, half(saturation));
            return c;
        }
    """

    fun effect(blurPx: Float, refraction: Float, edgePx: Float, saturation: Float, width: Float, height: Float, cornerPx: Float): RenderEffect {
        val shader = RuntimeShader(SOURCE).apply {
            setFloatUniform("size", width, height)
            setFloatUniform("radius", cornerPx)
            setFloatUniform("edge", edgePx)
            setFloatUniform("refraction", refraction)
            setFloatUniform("saturation", saturation)
        }
        val blur = android.graphics.RenderEffect.createBlurEffect(blurPx, blurPx, android.graphics.Shader.TileMode.CLAMP)
        val lens = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        return android.graphics.RenderEffect.createChainEffect(lens, blur).asComposeRenderEffect()
    }
}
