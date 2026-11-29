package com.spadewise.cards

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import com.spadewise.skins.SkinDefinition
import com.spadewise.skins.TessellationKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Deterministic procedural card-back tessellation generator driven purely by `(skin.cardBack, seed)`.
 */
object CardBackRenderer {

    /** Draws the complete procedural card back inside the current [DrawScope] bounds. */
    fun DrawScope.drawCardBack(skin: SkinDefinition) {
        val c = skin.colors
        val params = skin.cardBack
        val outerR = skin.radii.cardOuter.toPx()
        val inset = skin.ornament.frameInsetDp.toPx()
        val innerR = skin.radii.cardInner.toPx()
        val stroke = params.strokeWidth.toPx()

        // Card back stock & double frame
        drawRoundRect(
            color = c.cardBackBase,
            cornerRadius = CornerRadius(outerR, outerR),
        )
        drawRoundRect(
            color = c.cardBackBorder,
            cornerRadius = CornerRadius(outerR, outerR),
            style = Stroke(width = skin.sizes.strokeMedium.toPx()),
        )

        val fieldLeft = inset * 1.4f
        val fieldTop = inset * 1.4f
        val fieldW = (size.width - fieldLeft * 2f).coerceAtLeast(1f)
        val fieldH = (size.height - fieldTop * 2f).coerceAtLeast(1f)

        clipRect(fieldLeft, fieldTop, fieldLeft + fieldW, fieldTop + fieldH) {
            drawTessellationField(
                skin = skin,
                x0 = fieldLeft,
                y0 = fieldTop,
                w = fieldW,
                h = fieldH,
                stroke = stroke,
            )
        }

        // Crisp inner hairline border framing the tessellation
        drawRoundRect(
            color = c.cardBackPatternPrimary,
            topLeft = Offset(fieldLeft, fieldTop),
            size = Size(fieldW, fieldH),
            cornerRadius = CornerRadius(innerR, innerR),
            style = Stroke(width = stroke),
        )

        if (params.hasCentralMedallion) {
            drawCentralMedallion(
                cx = size.width * 0.5f,
                cy = size.height * 0.5f,
                r = min(fieldW, fieldH) * 0.28f,
                folds = params.symmetryFold,
                base = c.cardBackBase,
                primary = c.cardBackPatternPrimary,
                secondary = c.cardBackPatternSecondary,
                stroke = stroke,
            )
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawTessellationField(
        skin: SkinDefinition,
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        stroke: Float,
    ) {
        val c = skin.colors
        val params = skin.cardBack
        val primary = c.cardBackPatternPrimary
        val secondary = c.cardBackPatternSecondary
        when (params.tessellation) {
            TessellationKind.BAROQUE_DIAMOND_LATTICE ->
                drawDiamondLattice(x0, y0, w, h, params.gridDensity, primary, secondary, stroke)
            TessellationKind.ISOMETRIC_LINE_GRID ->
                drawIsometricGrid(x0, y0, w, h, params.gridDensity, primary, secondary, stroke)
            TessellationKind.MINIMAL_CONCENTRIC_LOZENGE ->
                drawMinimalLozenge(x0, y0, w, h, primary, secondary, stroke)
            TessellationKind.BRIAR_INTERLACE ->
                drawBriarInterlace(x0, y0, w, h, params.gridDensity, primary, secondary, stroke)
            TessellationKind.STARBURST_QUILT ->
                drawStarburstQuilt(x0, y0, w, h, params.gridDensity, primary, secondary, stroke)
            TessellationKind.IRON_GATE_OGEE ->
                drawIronGateOgee(x0, y0, w, h, params.gridDensity, primary, secondary, stroke)
            TessellationKind.CATHEDRAL_ROSE_MATRIX ->
                drawCathedralRoseMatrix(x0, y0, w, h, params.gridDensity, primary, secondary, stroke)
            TessellationKind.HEX_CIRCUIT_MESH ->
                drawHexCircuitMesh(x0, y0, w, h, params.gridDensity, params.seed, primary, secondary, stroke)
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawDiamondLattice(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        density: Int,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val step = w / density.coerceAtLeast(3)
        val rows = (h / step).toInt() + 2
        for (r in -1..rows) {
            for (c in -1..density + 1) {
                val cx = x0 + c * step + if (r % 2 == 0) 0f else step * 0.5f
                val cy = y0 + r * step * 0.72f
                val d = step * 0.44f
                val path = Path().apply {
                    moveTo(cx, cy - d)
                    lineTo(cx + d, cy)
                    lineTo(cx, cy + d)
                    lineTo(cx - d, cy)
                    close()
                }
                drawPath(path, color = secondary.copy(alpha = 0.25f), style = Fill)
                drawPath(path, color = primary.copy(alpha = 0.78f), style = Stroke(width = stroke))
                drawCircle(primary.copy(alpha = 0.75f), radius = stroke * 1.1f, center = Offset(cx, cy))
            }
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawIsometricGrid(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        density: Int,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val step = w / density.coerceAtLeast(4)
        var x = x0 - h
        while (x < x0 + w + h) {
            drawLine(secondary.copy(alpha = 0.55f), Offset(x, y0), Offset(x + h * 0.65f, y0 + h), stroke)
            drawLine(primary.copy(alpha = 0.50f), Offset(x + h * 0.65f, y0), Offset(x, y0 + h), stroke)
            x += step
        }
        var y = y0
        while (y <= y0 + h) {
            drawLine(primary.copy(alpha = 0.30f), Offset(x0, y), Offset(x0 + w, y), stroke * 0.8f)
            y += step * 0.9f
        }
    }

    private fun DrawScope.drawMinimalLozenge(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val cx = x0 + w * 0.5f
        val cy = y0 + h * 0.5f
        for (i in 1..4) {
            val scale = i * 0.22f
            val rx = w * scale
            val ry = h * scale
            val diamond = Path().apply {
                moveTo(cx, cy - ry)
                lineTo(cx + rx, cy)
                lineTo(cx, cy + ry)
                lineTo(cx - rx, cy)
                close()
            }
            val col = if (i % 2 == 0) primary else secondary
            drawPath(diamond, color = col.copy(alpha = 0.82f), style = Stroke(width = stroke))
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawBriarInterlace(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        density: Int,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val step = w / density.coerceAtLeast(3)
        val rows = (h / (step * 0.72f)).toInt() + 2
        for (r in 0..rows) {
            val y = y0 + r * step * 0.72f
            val waveA = Path().apply {
                moveTo(x0, y)
                var x = x0
                var up = r % 2 == 0
                while (x < x0 + w + step) {
                    val midX = x + step * 0.5f
                    val ctrlY = if (up) y - step * 0.44f else y + step * 0.44f
                    quadraticTo(midX, ctrlY, x + step, y)
                    x += step
                    up = !up
                }
            }
            val waveB = Path().apply {
                moveTo(x0, y)
                var x = x0
                var up = r % 2 != 0
                while (x < x0 + w + step) {
                    val midX = x + step * 0.5f
                    val ctrlY = if (up) y - step * 0.44f else y + step * 0.44f
                    quadraticTo(midX, ctrlY, x + step, y)
                    x += step
                    up = !up
                }
            }
            drawPath(waveA, color = primary.copy(alpha = 0.74f), style = Stroke(stroke))
            drawPath(waveB, color = secondary.copy(alpha = 0.70f), style = Stroke(stroke))
            var nx = x0 + step * 0.5f
            while (nx < x0 + w) {
                val bud = stroke * 2.2f
                val diamond = Path().apply {
                    moveTo(nx, y - bud)
                    lineTo(nx + bud, y)
                    lineTo(nx, y + bud)
                    lineTo(nx - bud, y)
                    close()
                }
                drawPath(diamond, color = primary.copy(alpha = 0.75f), style = Fill)
                nx += step
            }
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawStarburstQuilt(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        density: Int,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val step = w / density.coerceAtLeast(3)
        val rows = (h / step).toInt() + 2
        for (r in 0..rows) {
            for (c in 0..density) {
                val cx = x0 + c * step + if (r % 2 == 0) 0f else step * 0.5f
                val cy = y0 + r * step * 0.85f
                val sr = step * 0.34f
                for (k in 0 until 4) {
                    val a = (PI * k) / 4.0
                    drawLine(
                        color = primary.copy(alpha = 0.82f),
                        start = Offset(cx - (cos(a) * sr).toFloat(), cy - (sin(a) * sr).toFloat()),
                        end = Offset(cx + (cos(a) * sr).toFloat(), cy + (sin(a) * sr).toFloat()),
                        strokeWidth = stroke,
                    )
                }
                drawCircle(
                    secondary.copy(alpha = 0.50f),
                    radius = sr * 0.32f,
                    center = Offset(cx, cy),
                    style = Stroke(stroke),
                )
            }
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawIronGateOgee(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        density: Int,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val step = w / density.coerceAtLeast(4)
        for (c in 0..density) {
            val x = x0 + c * step
            drawLine(secondary.copy(alpha = 0.65f), Offset(x, y0), Offset(x, y0 + h), stroke)
        }
        val rows = (h / (step * 1.2f)).toInt() + 1
        for (r in 0..rows) {
            val cy = y0 + r * step * 1.2f
            for (c in 0 until density) {
                val cx = x0 + (c + 0.5f) * step
                val ogee = Path().apply {
                    moveTo(cx, cy - step * 0.55f)
                    lineTo(cx + step * 0.42f, cy)
                    lineTo(cx, cy + step * 0.55f)
                    lineTo(cx - step * 0.42f, cy)
                    close()
                }
                drawPath(ogee, color = primary.copy(alpha = 0.72f), style = Stroke(stroke))
            }
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawCathedralRoseMatrix(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        density: Int,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val step = w / density.coerceAtLeast(3)
        val rows = (h / step).toInt() + 1
        for (r in 0..rows) {
            for (c in 0..density) {
                val cx = x0 + (c + 0.5f) * step
                val cy = y0 + (r + 0.5f) * step
                val rad = step * 0.42f
                drawCircle(primary.copy(alpha = 0.72f), radius = rad, center = Offset(cx, cy), style = Stroke(stroke))
                drawCircle(
                    secondary.copy(alpha = 0.72f),
                    radius = rad * 0.52f,
                    center = Offset(cx, cy),
                    style = Stroke(stroke),
                )
            }
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawHexCircuitMesh(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        density: Int,
        seed: Long,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val step = w / density.coerceAtLeast(4)
        val rows = (h / (step * 0.86f)).toInt() + 2
        for (r in 0..rows) {
            for (c in 0..density + 1) {
                val cx = x0 + c * step + if (r % 2 == 0) 0f else step * 0.5f
                val cy = y0 + r * step * 0.86f
                val rad = step * 0.46f
                val hex = Path()
                for (k in 0 until 6) {
                    val a = -PI / 2.0 + (2.0 * PI * k) / 6.0
                    val px = cx + (cos(a) * rad).toFloat()
                    val py = cy + (sin(a) * rad).toFloat()
                    if (k == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                }
                hex.close()
                val hash = ((r * 31L + c * 17L) xor seed) and 3L
                val col = if (hash == 0L) secondary else primary
                drawPath(hex, color = col.copy(alpha = 0.68f), style = Stroke(stroke))
                if (hash == 1L) {
                    drawCircle(secondary.copy(alpha = 0.80f), radius = stroke * 1.4f, center = Offset(cx, cy))
                }
            }
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawCentralMedallion(
        cx: Float,
        cy: Float,
        r: Float,
        folds: Int,
        base: androidx.compose.ui.graphics.Color,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val star = Path()
        val pts = (folds * 2).coerceIn(8, 16)
        for (i in 0 until pts) {
            val rad = if (i % 2 == 0) r else r * 0.64f
            val a = -PI / 2.0 + (2.0 * PI * i) / pts
            val x = cx + (cos(a) * rad).toFloat()
            val y = cy + (sin(a) * rad).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        drawPath(star, color = base, style = Fill)
        drawPath(star, color = primary, style = Stroke(width = stroke * 1.3f))
        drawCircle(secondary, radius = r * 0.32f, center = Offset(cx, cy), style = Stroke(stroke))
    }
}
