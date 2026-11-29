package com.spadewise.cards

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinDefinition
import com.spadewise.skins.TableTextureKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Procedural zero-raster card-table surface driven entirely by [SkinDefinition.tableTexture].
 *
 * Pre-computes gradients, paths, and point buffers once per `(size, skin)` inside [drawWithCache]
 * and isolates rendering in a [graphicsLayer] RenderNode for zero per-frame allocations and
 * minimal heap/startup cost.
 */
@Composable
fun ProceduralTableSurface(modifier: Modifier = Modifier, skin: SkinDefinition = LocalSkinTokens.current) {
    key(skin.id) {
        Spacer(
            modifier = modifier
                .graphicsLayer()
                .drawWithCache {
                    val c = skin.colors
                    val tex = skin.tableTexture
                    val maxDim = max(size.width, size.height).coerceAtLeast(1f)
                    val bgBrush = Brush.radialGradient(
                        colors = listOf(c.tableSecondary, c.tableBase, c.tableVignette),
                        center = Offset(size.width * 0.5f, size.height * 0.42f),
                        radius = maxDim * 0.85f,
                    )
                    val stroke = skin.sizes.strokeHairline.toPx()
                    val accent = c.tableTextureAccent
                    val cached = buildTableGeometry(tex.kind, size.width, size.height, size.minDimension)
                    val ringCenter = Offset(size.width * 0.5f, size.height * 0.44f)
                    val ringRadius = size.minDimension * 0.30f
                    val ringColor = accent.copy(alpha = 0.14f)
                    val ringStroke = Stroke(width = stroke)

                    onDrawBehind {
                        drawRect(brush = bgBrush)
                        drawCachedTexture(
                            kind = tex.kind,
                            cached = cached,
                            accent = accent,
                            intensity = tex.grainIntensity,
                            stroke = stroke,
                        )
                        drawCircle(
                            color = ringColor,
                            radius = ringRadius,
                            center = ringCenter,
                            style = ringStroke,
                        )
                    }
                },
        )
    }
}

private class CachedTableGeometry(
    val points: List<Offset> = emptyList(),
    val primaryPath: Path = Path(),
    val secondaryPath: Path = Path(),
    val ringRadii: FloatArray = FloatArray(0),
    val center: Offset = Offset.Zero,
)

private fun buildTableGeometry(
    kind: TableTextureKind,
    width: Float,
    height: Float,
    minDim: Float,
): CachedTableGeometry = when (kind) {
    TableTextureKind.BAIZE_GOLD_GRAIN -> buildFeltPoints(width, height)
    TableTextureKind.MATTE_CARBON_MICRO -> buildCarbonGridPath(width, height, minDim)
    TableTextureKind.SATIN_ONYX_SHEEN -> CachedTableGeometry(
        ringRadii = floatArrayOf(minDim * 0.36f, minDim * 0.50f, minDim * 0.64f),
        center = Offset(width * 0.5f, height * 0.44f),
    )
    TableTextureKind.WROUGHT_EMBER_GRAIN,
    TableTextureKind.SPRUCE_VELVET_WEAVE,
    -> buildDiagonalWeavePath(width, height, minDim)
    TableTextureKind.SLATE_FROST_NOISE -> buildFrostLatticePath(width, height, minDim)
    TableTextureKind.VELLUM_CROSSHATCH -> buildCrosshatchPath(width, height, minDim)
    TableTextureKind.SCANLINE_HEX_GRID -> buildScanlineHexPath(width, height, minDim)
}

private fun DrawScope.drawCachedTexture(
    kind: TableTextureKind,
    cached: CachedTableGeometry,
    accent: androidx.compose.ui.graphics.Color,
    intensity: Float,
    stroke: Float,
) {
    when (kind) {
        TableTextureKind.BAIZE_GOLD_GRAIN -> {
            val alpha = (intensity * 0.45f).coerceIn(0.02f, 0.12f)
            drawPoints(
                points = cached.points,
                pointMode = PointMode.Points,
                color = accent.copy(alpha = alpha),
                strokeWidth = stroke * 1.5f,
                cap = StrokeCap.Round,
            )
        }
        TableTextureKind.SATIN_ONYX_SHEEN -> {
            val alpha = (intensity * 1.1f).coerceIn(0.04f, 0.14f)
            cached.ringRadii.forEachIndexed { idx, r ->
                drawCircle(
                    color = accent.copy(alpha = alpha / (idx + 1)),
                    radius = r,
                    center = cached.center,
                    style = Stroke(width = stroke),
                )
            }
        }
        TableTextureKind.SCANLINE_HEX_GRID -> {
            val alpha = (intensity * 0.65f).coerceIn(0.04f, 0.12f)
            drawPath(cached.primaryPath, color = accent.copy(alpha = alpha * 0.55f), style = Stroke(stroke * 0.6f))
            drawPath(cached.secondaryPath, color = accent.copy(alpha = alpha * 1.4f), style = Stroke(stroke))
        }
        TableTextureKind.WROUGHT_EMBER_GRAIN,
        TableTextureKind.SPRUCE_VELVET_WEAVE,
        -> {
            val alpha = (intensity * 0.45f).coerceIn(0.03f, 0.10f)
            drawPath(cached.primaryPath, color = accent.copy(alpha = alpha), style = Stroke(stroke * 0.7f))
            drawPath(cached.secondaryPath, color = accent.copy(alpha = alpha * 0.65f), style = Stroke(stroke * 0.7f))
        }
        else -> {
            val alpha = (intensity * 0.48f).coerceIn(0.03f, 0.10f)
            drawPath(cached.primaryPath, color = accent.copy(alpha = alpha), style = Stroke(stroke * 0.7f))
        }
    }
}

private fun buildFeltPoints(width: Float, height: Float): CachedTableGeometry {
    val cols = 12
    val rows = 18
    val dx = width / cols
    val dy = height / rows
    val pts = ArrayList<Offset>(rows * cols)
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            val h = ((r * 73 + c * 37) xor (r * c + 19)) and 7
            val ox = (h - 3.5f) * dx * 0.08f
            val oy = ((h * 3) % 7 - 3f) * dy * 0.08f
            pts += Offset(c * dx + dx * 0.5f + ox, r * dy + dy * 0.5f + oy)
        }
    }
    return CachedTableGeometry(points = pts)
}

private fun buildCarbonGridPath(width: Float, height: Float, minDim: Float): CachedTableGeometry {
    val step = (minDim / 14f).coerceAtLeast(18f)
    val path = Path()
    var x = 0f
    while (x < width) {
        path.moveTo(x, 0f)
        path.lineTo(x, height)
        x += step
    }
    var y = 0f
    while (y < height) {
        path.moveTo(0f, y)
        path.lineTo(width, y)
        y += step
    }
    return CachedTableGeometry(primaryPath = path)
}

private fun buildDiagonalWeavePath(width: Float, height: Float, minDim: Float): CachedTableGeometry {
    val step = (minDim / 12f).coerceAtLeast(22f)
    val fwd = Path()
    val rev = Path()
    var x = -height
    while (x < width + height) {
        fwd.moveTo(x, 0f)
        fwd.lineTo(x + height, height)
        rev.moveTo(x + height, 0f)
        rev.lineTo(x, height)
        x += step
    }
    return CachedTableGeometry(primaryPath = fwd, secondaryPath = rev)
}

private fun buildFrostLatticePath(width: Float, height: Float, minDim: Float): CachedTableGeometry {
    val step = (minDim / 9f).coerceAtLeast(28f)
    val d = step * 0.24f
    val path = Path()
    var y = 0f
    var row = 0
    while (y < height + step) {
        var x = if (row % 2 == 0) 0f else step * 0.5f
        while (x < width + step) {
            path.moveTo(x - d, y)
            path.lineTo(x + d, y)
            path.moveTo(x, y - d)
            path.lineTo(x, y + d)
            x += step
        }
        y += step
        row++
    }
    return CachedTableGeometry(primaryPath = path)
}

private fun buildCrosshatchPath(width: Float, height: Float, minDim: Float): CachedTableGeometry {
    val step = (minDim / 16f).coerceAtLeast(16f)
    val path = Path()
    var y = 0f
    while (y < height) {
        path.moveTo(0f, y)
        path.lineTo(width, y)
        y += step
    }
    return CachedTableGeometry(primaryPath = path)
}

private fun buildScanlineHexPath(width: Float, height: Float, minDim: Float): CachedTableGeometry {
    val lines = Path()
    val stepY = (height / 42f).coerceAtLeast(8f)
    var y = 0f
    while (y < height) {
        lines.moveTo(0f, y)
        lines.lineTo(width, y)
        y += stepY
    }
    val hexR = (minDim / 7f).coerceAtLeast(28f)
    val cx = width * 0.5f
    val cy = height * 0.44f
    val hex = Path()
    for (i in 0 until 6) {
        val a = -PI / 2.0 + (2.0 * PI * i) / 6.0
        val px = cx + (cos(a) * hexR * 2.2f).toFloat()
        val py = cy + (sin(a) * hexR * 2.2f).toFloat()
        if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
    }
    hex.close()
    return CachedTableGeometry(primaryPath = lines, secondaryPath = hex)
}
