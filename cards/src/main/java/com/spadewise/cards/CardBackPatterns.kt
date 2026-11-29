package com.spadewise.cards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Shared bounds and ink parameters passed to procedural card-back tessellation drawers. */
internal data class TessellationBox(
    val x0: Float,
    val y0: Float,
    val w: Float,
    val h: Float,
    val density: Int,
    val primary: Color,
    val secondary: Color,
    val stroke: Float,
)

/** Procedural tessellation pattern renderers invoked by [CardBackRenderer]. */
internal object CardBackPatterns {

    fun DrawScope.drawDiamondLattice(box: TessellationBox) {
        val step = box.w / box.density.coerceAtLeast(3)
        val rows = (box.h / step).toInt() + 2
        for (r in -1..rows) {
            for (c in -1..box.density + 1) {
                val cx = box.x0 + c * step + if (r % 2 == 0) 0f else step * 0.5f
                val cy = box.y0 + r * step * 0.72f
                val d = step * 0.44f
                val path = diamondPath(cx, cy, d, d)
                drawPath(path, color = box.secondary.copy(alpha = 0.25f), style = Fill)
                drawPath(path, color = box.primary.copy(alpha = 0.78f), style = Stroke(width = box.stroke))
                drawCircle(box.primary.copy(alpha = 0.75f), radius = box.stroke * 1.1f, center = Offset(cx, cy))
            }
        }
    }

    fun DrawScope.drawIsometricGrid(box: TessellationBox) {
        val step = box.w / box.density.coerceAtLeast(4)
        var x = box.x0 - box.h
        while (x < box.x0 + box.w + box.h) {
            drawLine(
                box.secondary.copy(alpha = 0.55f),
                Offset(x, box.y0),
                Offset(x + box.h * 0.65f, box.y0 + box.h),
                box.stroke,
            )
            drawLine(
                box.primary.copy(alpha = 0.50f),
                Offset(x + box.h * 0.65f, box.y0),
                Offset(x, box.y0 + box.h),
                box.stroke,
            )
            x += step
        }
        var y = box.y0
        while (y <= box.y0 + box.h) {
            drawLine(
                box.primary.copy(alpha = 0.30f),
                Offset(box.x0, y),
                Offset(box.x0 + box.w, y),
                box.stroke * 0.8f,
            )
            y += step * 0.9f
        }
    }

    fun DrawScope.drawMinimalLozenge(box: TessellationBox) {
        val cx = box.x0 + box.w * 0.5f
        val cy = box.y0 + box.h * 0.5f
        for (i in 1..4) {
            val scale = i * 0.22f
            val diamond = diamondPath(cx, cy, box.w * scale, box.h * scale)
            val col = if (i % 2 == 0) box.primary else box.secondary
            drawPath(diamond, color = col.copy(alpha = 0.82f), style = Stroke(width = box.stroke))
        }
    }

    fun DrawScope.drawBriarInterlace(box: TessellationBox) {
        val step = box.w / box.density.coerceAtLeast(3)
        val rows = (box.h / (step * 0.72f)).toInt() + 2
        for (r in 0..rows) {
            val y = box.y0 + r * step * 0.72f
            val waveA = sineWavePath(box.x0, box.w, y, step, startUp = r % 2 == 0)
            val waveB = sineWavePath(box.x0, box.w, y, step, startUp = r % 2 != 0)
            drawPath(waveA, color = box.primary.copy(alpha = 0.74f), style = Stroke(box.stroke))
            drawPath(waveB, color = box.secondary.copy(alpha = 0.70f), style = Stroke(box.stroke))
            var nx = box.x0 + step * 0.5f
            while (nx < box.x0 + box.w) {
                val bud = box.stroke * 2.2f
                drawPath(diamondPath(nx, y, bud, bud), color = box.primary.copy(alpha = 0.75f), style = Fill)
                nx += step
            }
        }
    }

    fun DrawScope.drawStarburstQuilt(box: TessellationBox) {
        val step = box.w / box.density.coerceAtLeast(3)
        val rows = (box.h / step).toInt() + 2
        for (r in 0..rows) {
            for (c in 0..box.density) {
                val cx = box.x0 + c * step + if (r % 2 == 0) 0f else step * 0.5f
                val cy = box.y0 + r * step * 0.85f
                val sr = step * 0.34f
                for (k in 0 until 4) {
                    val a = (PI * k) / 4.0
                    drawLine(
                        color = box.primary.copy(alpha = 0.82f),
                        start = Offset(cx - (cos(a) * sr).toFloat(), cy - (sin(a) * sr).toFloat()),
                        end = Offset(cx + (cos(a) * sr).toFloat(), cy + (sin(a) * sr).toFloat()),
                        strokeWidth = box.stroke,
                    )
                }
                drawCircle(
                    box.secondary.copy(alpha = 0.50f),
                    radius = sr * 0.32f,
                    center = Offset(cx, cy),
                    style = Stroke(box.stroke),
                )
            }
        }
    }

    fun DrawScope.drawIronGateOgee(box: TessellationBox) {
        val step = box.w / box.density.coerceAtLeast(4)
        for (c in 0..box.density) {
            val x = box.x0 + c * step
            drawLine(box.secondary.copy(alpha = 0.65f), Offset(x, box.y0), Offset(x, box.y0 + box.h), box.stroke)
        }
        val rows = (box.h / (step * 1.2f)).toInt() + 1
        for (r in 0..rows) {
            val cy = box.y0 + r * step * 1.2f
            for (c in 0 until box.density) {
                val cx = box.x0 + (c + 0.5f) * step
                val ogee = diamondPath(cx, cy, step * 0.42f, step * 0.55f)
                drawPath(ogee, color = box.primary.copy(alpha = 0.72f), style = Stroke(box.stroke))
            }
        }
    }

    fun DrawScope.drawCathedralRoseMatrix(box: TessellationBox) {
        val step = box.w / box.density.coerceAtLeast(3)
        val rows = (box.h / step).toInt() + 1
        for (r in 0..rows) {
            for (c in 0..box.density) {
                val cx = box.x0 + (c + 0.5f) * step
                val cy = box.y0 + (r + 0.5f) * step
                val rad = step * 0.42f
                drawCircle(
                    box.primary.copy(alpha = 0.72f),
                    radius = rad,
                    center = Offset(cx, cy),
                    style = Stroke(box.stroke),
                )
                drawCircle(
                    box.secondary.copy(alpha = 0.72f),
                    radius = rad * 0.52f,
                    center = Offset(cx, cy),
                    style = Stroke(box.stroke),
                )
            }
        }
    }

    fun DrawScope.drawHexCircuitMesh(box: TessellationBox, seed: Long) {
        val step = box.w / box.density.coerceAtLeast(4)
        val rows = (box.h / (step * 0.86f)).toInt() + 2
        for (r in 0..rows) {
            for (c in 0..box.density + 1) {
                val cx = box.x0 + c * step + if (r % 2 == 0) 0f else step * 0.5f
                val cy = box.y0 + r * step * 0.86f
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
                val col = if (hash == 0L) box.secondary else box.primary
                drawPath(hex, color = col.copy(alpha = 0.68f), style = Stroke(box.stroke))
                if (hash == 1L) {
                    drawCircle(box.secondary.copy(alpha = 0.80f), radius = box.stroke * 1.4f, center = Offset(cx, cy))
                }
            }
        }
    }

    private fun diamondPath(cx: Float, cy: Float, rx: Float, ry: Float): Path = Path().apply {
        moveTo(cx, cy - ry)
        lineTo(cx + rx, cy)
        lineTo(cx, cy + ry)
        lineTo(cx - rx, cy)
        close()
    }

    private fun sineWavePath(x0: Float, w: Float, y: Float, step: Float, startUp: Boolean): Path = Path().apply {
        moveTo(x0, y)
        var x = x0
        var up = startUp
        while (x < x0 + w + step) {
            val midX = x + step * 0.5f
            val ctrlY = if (up) y - step * 0.44f else y + step * 0.44f
            quadraticTo(midX, ctrlY, x + step, y)
            x += step
            up = !up
        }
    }
}
