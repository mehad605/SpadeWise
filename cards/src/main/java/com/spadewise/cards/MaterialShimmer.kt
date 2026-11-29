package com.spadewise.cards

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import com.spadewise.skins.SkinDefinition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Optional screen-level shared shimmer animation clock so all cards share a single
 * [rememberInfiniteTransition] rather than running one clock per card.
 */
val LocalSharedShimmerPhase = compositionLocalOf<State<Float>?> { null }

/**
 * Animated metallic foil & micro-glitter shimmer overlay.
 *
 * Uses a native AGSL [RuntimeShader] on Android 13+ (API 33+) and gracefully falls back to a
 * zero-allocation translated [Brush.linearGradient] specular sweep on API < 33. Respects [reduceMotion].
 */
object MaterialShimmer {
    private const val FOIL_AGSL = """
        uniform float2 uResolution;
        uniform float uPhase;
        uniform float uAngleRad;
        uniform float uIntensity;
        uniform float uGlitter;
        uniform half4 uSheenColor;

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
            float2 dir = float2(cos(uAngleRad), sin(uAngleRad));
            float proj = dot(uv - 0.5, dir);
            float center = (uPhase * 2.4) - 1.2;
            float band = exp(-pow((proj - center) * 6.5, 2.0));
            float2 cell = floor(uv * 36.0);
            float sparkle = step(0.92, hash21(cell + floor(uPhase * 6.0))) * uGlitter * band;
            float alpha = clamp((band * 0.32 + sparkle * 0.48) * uIntensity, 0.0, 0.52);
            return half4(uSheenColor.rgb * alpha, alpha);
        }
    """

    /**
     * Pre-allocated fallback sweep cache built once inside `drawWithCache` per `(size, skin)`
     * so 60 FPS specular animation performs zero heap or SkShader allocations per frame.
     */
    class CachedSweepBrush(
        val brush: Brush,
        val dx: Float,
        val dy: Float,
        val angleRad: Float,
        val cornerRadiusPx: Float,
        val shaderBrush: ShaderBrush?,
    )

    /** Builds a reusable [CachedSweepBrush] for a card of dimensions [size]. */
    fun buildCachedSweep(
        skin: SkinDefinition,
        size: Size,
        cornerRadiusPx: Float,
        shaderHolder: Any?,
    ): CachedSweepBrush {
        val mat = skin.material
        val angleRad = (mat.specularAngleDeg * PI / 180.0).toFloat()
        val dx = cos(angleRad) * size.width
        val dy = sin(angleRad) * size.height
        val peakAlpha = (0.28f * mat.shimmerIntensity).coerceIn(0f, 0.35f)
        val sweepColor = mat.metallicSweepColor
        val brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to skin.colors.transparent,
                0.38f to skin.colors.transparent,
                0.50f to sweepColor.copy(alpha = peakAlpha),
                0.62f to skin.colors.transparent,
                1.0f to skin.colors.transparent,
            ),
            start = Offset(size.width * 0.5f - dx, size.height * 0.5f - dy),
            end = Offset(size.width * 0.5f + dx, size.height * 0.5f + dy),
        )
        val sb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shaderHolder is RuntimeShader) {
            ShaderBrush(shaderHolder)
        } else {
            null
        }
        return CachedSweepBrush(
            brush = brush,
            dx = dx,
            dy = dy,
            angleRad = angleRad,
            cornerRadiusPx = cornerRadiusPx,
            shaderBrush = sb,
        )
    }

    /**
     * Produces a continuous shimmer sweep phase [State] (`0f..1f`), or a static highlight angle when
     * [reduceMotion] is enabled so reduced-motion users see zero drifting animation.
     *
     * Returning [State] lets callers defer reads into the draw phase (`drawBehind`), avoiding
     * 60 FPS recompositions across card hands.
     */
    @Composable
    fun rememberShimmerPhaseState(skin: SkinDefinition, reduceMotion: Boolean, tiltOffset: Float = 0f): State<Float> {
        if (reduceMotion || skin.material.shimmerIntensity <= 0.02f) {
            val staticVal = (0.38f + tiltOffset * 0.25f).coerceIn(0f, 1f)
            return remember(staticVal) { mutableFloatStateOf(staticVal) }
        }
        val transition = rememberInfiniteTransition(label = "foil_shimmer")
        return transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = skin.motion.shimmerCycleMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "foil_phase",
        )
    }

    /** Backwards-compatible scalar helper returning the current shimmer phase. */
    @Composable
    fun rememberShimmerPhase(skin: SkinDefinition, reduceMotion: Boolean, tiltOffset: Float = 0f): Float =
        (rememberShimmerPhaseState(skin, reduceMotion, tiltOffset).value + tiltOffset * 0.35f) % 1f

    /** Creates a cached AGSL shader on API 33+, or `null` on older APIs. */
    @Composable
    fun rememberFoilShaderOrNull(): Any? = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            createShaderApi33()
        } else {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun createShaderApi33(): RuntimeShader? = runCatching {
        RuntimeShader(FOIL_AGSL)
    }.getOrNull()

    /** Zero-allocation shimmer draw using a pre-built [CachedSweepBrush]. */
    fun DrawScope.drawCachedFoilOverlay(
        skin: SkinDefinition,
        phase: Float,
        shaderHolder: Any?,
        cached: CachedSweepBrush,
    ) {
        val mat = skin.material
        if (mat.shimmerIntensity <= 0.01f) return

        val shaderBrush = cached.shaderBrush
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (shaderHolder is RuntimeShader &&
                shaderBrush != null &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                drawAgslFoil(
                    shader = shaderHolder,
                    shaderBrush = shaderBrush,
                    skin = skin,
                    phase = phase,
                    angleRad = cached.angleRad,
                    cornerRadiusPx = cached.cornerRadiusPx,
                )
                return
            }
        }

        val shift = (phase * 2.2f - 1.1f)
        val tx = shift * cached.dx
        val ty = shift * cached.dy
        translate(left = tx, top = ty) {
            drawRect(
                brush = cached.brush,
                topLeft = Offset(-tx, -ty),
                size = size,
            )
        }
    }

    /** Draws the metallic foil / specular sheen onto a rounded card rectangle (convenience overload). */
    fun DrawScope.drawFoilOverlay(skin: SkinDefinition, phase: Float, shaderHolder: Any?, cornerRadiusPx: Float) {
        if (skin.material.shimmerIntensity <= 0.01f) return
        val cached = buildCachedSweep(skin, size, cornerRadiusPx, shaderHolder)
        drawCachedFoilOverlay(skin, phase, shaderHolder, cached)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun DrawScope.drawAgslFoil(
        shader: RuntimeShader,
        shaderBrush: ShaderBrush,
        skin: SkinDefinition,
        phase: Float,
        angleRad: Float,
        cornerRadiusPx: Float,
    ) {
        val mat = skin.material
        val sheen = mat.metallicSweepColor
        shader.setFloatUniform("uResolution", size.width, size.height)
        shader.setFloatUniform("uPhase", phase)
        shader.setFloatUniform("uAngleRad", angleRad)
        shader.setFloatUniform("uIntensity", mat.shimmerIntensity)
        shader.setFloatUniform("uGlitter", mat.glitterDensity)
        shader.setFloatUniform("uSheenColor", sheen.red, sheen.green, sheen.blue, 1f)
        drawRoundRect(
            brush = shaderBrush,
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
        )
    }
}
