package com.spadewise.cards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import com.spadewise.cards.SuitPipRenderer.drawSuitPip
import com.spadewise.engine.Suit
import com.spadewise.skins.OrnamentLanguage
import com.spadewise.skins.SkinDefinition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private data class CrestFrame(
    val cx: Float,
    val cy: Float,
    val r: Float,
    val primary: Color,
    val secondary: Color,
    val stroke: Float,
)

/**
 * Procedural hero-card crest renderer for the Ace of Spades across all 8 [OrnamentLanguage] styles.
 */
object AceOfSpadesCrestRenderer {

    /** Draws the signature Ace of Spades filigree crest inside the card's interior canvas. */
    fun DrawScope.drawAceOfSpadesCrest(skin: SkinDefinition, fourColorDeck: Boolean) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseR = min(size.width, size.height) * 0.30f * skin.ornament.crestScale
        val primary = if (fourColorDeck) skin.colors.fourColorSpade else skin.colors.cardCrestPrimary
        val secondary = skin.colors.cardCrestSecondary
        val strokeThin = skin.sizes.strokeHairline.toPx()
        val frame = CrestFrame(cx, cy, baseR, primary, secondary, strokeThin)

        when (skin.ornament.language) {
            OrnamentLanguage.BAROQUE_FILIGREE_RIBBON -> drawBaroqueFiligree(frame, skin.ornament.filigreeRings)
            OrnamentLanguage.TECHNICAL_LINE_ART -> drawTechnicalBlueprint(frame)
            OrnamentLanguage.SWISS_MINIMAL_NEGATIVE -> drawMinimalSwissHalo(frame)
            OrnamentLanguage.BOTANICAL_BRIAR_LANTERN -> drawBotanicalBriar(frame)
            OrnamentLanguage.HOLLY_STARBURST_GARLAND -> drawHollyStarburst(frame)
            OrnamentLanguage.IRONWORK_GATE_LICHEN -> drawIronworkArch(frame)
            OrnamentLanguage.LANCET_ROSE_TRACERY -> drawLancetRose(frame)
            OrnamentLanguage.PCB_CHAMFERED_HEX -> drawPcbHexCrest(frame)
        }

        drawSuitPip(
            suit = Suit.SPADES,
            center = Offset(cx, cy - baseR * 0.04f),
            radius = baseR * 0.78f,
            color = primary,
            style = skin.suitGlyphStyle,
            outlineOnly = skin.ornament.language == OrnamentLanguage.TECHNICAL_LINE_ART,
            strokeWidthPx = skin.sizes.strokeMedium.toPx(),
        )

        val innerDiamond = Path().apply {
            val d = baseR * 0.24f
            moveTo(cx, cy - d * 1.15f)
            lineTo(cx + d * 0.72f, cy + d * 0.05f)
            lineTo(cx, cy + d * 0.72f)
            lineTo(cx - d * 0.72f, cy + d * 0.05f)
            close()
        }
        drawPath(innerDiamond, color = skin.colors.cardStock, style = Fill)
        drawPath(innerDiamond, color = secondary, style = Stroke(width = strokeThin))

        if (skin.ornament.hasRibbonBanner) {
            drawRibbonBanner(
                cx = cx,
                cy = cy + baseR * 1.02f,
                halfWidth = baseR * 1.05f,
                halfHeight = baseR * 0.19f,
                fill = secondary,
                stroke = primary,
                strokeWidth = strokeThin,
            )
        }
    }

    private fun DrawScope.drawBaroqueFiligree(f: CrestFrame, rings: Int) {
        val petals = 16
        for (ring in 1..rings) {
            val rr = f.r * (0.95f + ring * 0.16f)
            val path = Path()
            for (i in 0 until petals) {
                val a0 = (2.0 * PI * i) / petals
                val aMid = (2.0 * PI * (i + 0.5)) / petals
                val a1 = (2.0 * PI * (i + 1)) / petals
                val p0 = Offset(f.cx + (cos(a0) * rr * 0.88f).toFloat(), f.cy + (sin(a0) * rr * 0.88f).toFloat())
                val ctrl = Offset(f.cx + (cos(aMid) * rr * 1.10f).toFloat(), f.cy + (sin(aMid) * rr * 1.10f).toFloat())
                val p1 = Offset(f.cx + (cos(a1) * rr * 0.88f).toFloat(), f.cy + (sin(a1) * rr * 0.88f).toFloat())
                if (i == 0) path.moveTo(p0.x, p0.y)
                path.quadraticTo(ctrl.x, ctrl.y, p1.x, p1.y)
            }
            path.close()
            val c = if (ring % 2 == 1) f.primary.copy(alpha = 0.65f) else f.secondary.copy(alpha = 0.55f)
            drawPath(path, color = c, style = Stroke(width = f.stroke))
        }
    }

    private fun DrawScope.drawTechnicalBlueprint(f: CrestFrame) {
        drawCircle(
            f.secondary.copy(alpha = 0.55f),
            radius = f.r * 1.18f,
            center = Offset(f.cx, f.cy),
            style = Stroke(f.stroke),
        )
        drawCircle(
            f.primary.copy(alpha = 0.70f),
            radius = f.r * 0.96f,
            center = Offset(f.cx, f.cy),
            style = Stroke(f.stroke),
        )
        for (i in 0 until 24) {
            val a = (2.0 * PI * i) / 24.0
            val inner = if (i % 6 == 0) f.r * 0.86f else f.r * 1.06f
            val outer = f.r * 1.24f
            drawLine(
                color = f.primary.copy(alpha = 0.65f),
                start = Offset(f.cx + (cos(a) * inner).toFloat(), f.cy + (sin(a) * inner).toFloat()),
                end = Offset(f.cx + (cos(a) * outer).toFloat(), f.cy + (sin(a) * outer).toFloat()),
                strokeWidth = f.stroke,
            )
        }
    }

    private fun DrawScope.drawMinimalSwissHalo(f: CrestFrame) {
        drawCircle(
            color = f.primary.copy(alpha = 0.55f),
            radius = f.r * 1.10f,
            center = Offset(f.cx, f.cy),
            style = Stroke(width = f.stroke),
        )
    }

    private fun DrawScope.drawBotanicalBriar(f: CrestFrame) {
        val outer = Path().apply {
            moveTo(f.cx, f.cy - f.r * 1.32f)
            quadraticTo(f.cx + f.r * 0.95f, f.cy - f.r * 0.55f, f.cx + f.r * 1.12f, f.cy)
            quadraticTo(f.cx + f.r * 0.95f, f.cy + f.r * 0.55f, f.cx, f.cy + f.r * 1.28f)
            quadraticTo(f.cx - f.r * 0.95f, f.cy + f.r * 0.55f, f.cx - f.r * 1.12f, f.cy)
            quadraticTo(f.cx - f.r * 0.95f, f.cy - f.r * 0.55f, f.cx, f.cy - f.r * 1.32f)
            close()
        }
        drawPath(outer, color = f.secondary.copy(alpha = 0.70f), style = Stroke(width = f.stroke * 1.3f))
        for (i in 0 until 8) {
            val a = (2.0 * PI * i) / 8.0
            val p1 = Offset(f.cx + (cos(a) * f.r * 0.96f).toFloat(), f.cy + (sin(a) * f.r * 0.96f).toFloat())
            val p2 = Offset(f.cx + (cos(a) * f.r * 1.24f).toFloat(), f.cy + (sin(a) * f.r * 1.24f).toFloat())
            drawLine(f.primary.copy(alpha = 0.72f), p1, p2, strokeWidth = f.stroke, cap = StrokeCap.Round)
        }
    }

    private fun DrawScope.drawHollyStarburst(f: CrestFrame) {
        val star = Path()
        val rays = 16
        for (i in 0 until rays * 2) {
            val rad = if (i % 2 == 0) f.r * 1.28f else f.r * 0.84f
            val a = -PI / 2.0 + (PI * i) / rays
            val x = f.cx + (cos(a) * rad).toFloat()
            val y = f.cy + (sin(a) * rad).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        drawPath(star, color = f.secondary.copy(alpha = 0.20f), style = Fill)
        drawPath(star, color = f.primary.copy(alpha = 0.75f), style = Stroke(width = f.stroke))
    }

    private fun DrawScope.drawIronworkArch(f: CrestFrame) {
        val arch = lancetArchPath(f.cx, f.cy, f.r, scale = 1.0f)
        val innerArch = lancetArchPath(f.cx, f.cy, f.r, scale = 0.86f)
        drawPath(arch, color = f.secondary.copy(alpha = 0.72f), style = Stroke(width = f.stroke * 1.35f))
        drawPath(innerArch, color = f.primary.copy(alpha = 0.42f), style = Stroke(width = f.stroke * 0.85f))
        drawLine(
            f.primary.copy(alpha = 0.48f),
            Offset(f.cx - f.r * 1.06f, f.cy),
            Offset(f.cx + f.r * 1.06f, f.cy),
            f.stroke,
        )
        val k = f.r * 0.11f
        val keystone = Path().apply {
            moveTo(f.cx, f.cy - f.r * 1.48f)
            lineTo(f.cx + k, f.cy - f.r * 1.34f)
            lineTo(f.cx, f.cy - f.r * 1.20f)
            lineTo(f.cx - k, f.cy - f.r * 1.34f)
            close()
        }
        drawPath(keystone, color = f.secondary.copy(alpha = 0.85f), style = Fill)
    }

    private fun lancetArchPath(cx: Float, cy: Float, r: Float, scale: Float): Path = Path().apply {
        val s = r * scale
        moveTo(cx, cy - s * 1.34f)
        cubicTo(cx + s * 0.66f, cy - s * 0.94f, cx + s * 1.05f, cy - s * 0.26f, cx + s * 0.96f, cy + s * 0.94f)
        lineTo(cx - s * 0.96f, cy + s * 0.94f)
        cubicTo(cx - s * 1.05f, cy - s * 0.26f, cx - s * 0.66f, cy - s * 0.94f, cx, cy - s * 1.34f)
        close()
    }

    private fun DrawScope.drawLancetRose(f: CrestFrame) {
        drawCircle(
            f.primary.copy(alpha = 0.75f),
            radius = f.r * 1.24f,
            center = Offset(f.cx, f.cy),
            style = Stroke(f.stroke),
        )
        drawCircle(
            f.secondary.copy(alpha = 0.68f),
            radius = f.r * 0.98f,
            center = Offset(f.cx, f.cy),
            style = Stroke(f.stroke),
        )
        drawCircle(
            f.primary.copy(alpha = 0.42f),
            radius = f.r * 1.32f,
            center = Offset(f.cx, f.cy),
            style = Stroke(f.stroke * 0.8f),
        )
        for (i in 0 until 12) {
            val a = (2.0 * PI * i) / 12.0
            drawLine(
                color = f.primary.copy(alpha = 0.58f),
                start = Offset(f.cx + (cos(a) * f.r * 0.72f).toFloat(), f.cy + (sin(a) * f.r * 0.72f).toFloat()),
                end = Offset(f.cx + (cos(a) * f.r * 1.24f).toFloat(), f.cy + (sin(a) * f.r * 1.24f).toFloat()),
                strokeWidth = f.stroke,
            )
            val node = Offset(f.cx + (cos(a) * f.r * 1.28f).toFloat(), f.cy + (sin(a) * f.r * 1.28f).toFloat())
            drawCircle(f.secondary.copy(alpha = 0.78f), radius = f.stroke * 1.5f, center = node)
        }
    }

    private fun DrawScope.drawPcbHexCrest(f: CrestFrame) {
        val hex = Path()
        val innerHex = Path()
        for (i in 0 until 6) {
            val a = -PI / 2.0 + (2.0 * PI * i) / 6.0
            val x = f.cx + (cos(a) * f.r * 1.22f).toFloat()
            val y = f.cy + (sin(a) * f.r * 1.22f).toFloat()
            val ix = f.cx + (cos(a) * f.r * 1.04f).toFloat()
            val iy = f.cy + (sin(a) * f.r * 1.04f).toFloat()
            if (i == 0) {
                hex.moveTo(x, y)
                innerHex.moveTo(ix, iy)
            } else {
                hex.lineTo(x, y)
                innerHex.lineTo(ix, iy)
            }
            val tx = f.cx + (cos(a) * f.r * 1.44f).toFloat()
            val ty = f.cy + (sin(a) * f.r * 1.44f).toFloat()
            drawLine(f.secondary.copy(alpha = 0.78f), Offset(x, y), Offset(tx, ty), strokeWidth = f.stroke)
            drawCircle(f.secondary.copy(alpha = 0.90f), radius = f.stroke * 2.0f, center = Offset(tx, ty))
        }
        hex.close()
        innerHex.close()
        drawPath(hex, color = f.primary.copy(alpha = 0.85f), style = Stroke(width = f.stroke * 1.25f))
        drawPath(innerHex, color = f.primary.copy(alpha = 0.36f), style = Stroke(width = f.stroke * 0.8f))
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawRibbonBanner(
        cx: Float,
        cy: Float,
        halfWidth: Float,
        halfHeight: Float,
        fill: Color,
        stroke: Color,
        strokeWidth: Float,
    ) {
        val ribbon = Path().apply {
            moveTo(cx - halfWidth, cy - halfHeight * 0.55f)
            quadraticTo(cx, cy - halfHeight * 1.25f, cx + halfWidth, cy - halfHeight * 0.55f)
            lineTo(cx + halfWidth * 0.86f, cy)
            lineTo(cx + halfWidth, cy + halfHeight * 0.75f)
            quadraticTo(cx, cy + halfHeight * 0.10f, cx - halfWidth, cy + halfHeight * 0.75f)
            lineTo(cx - halfWidth * 0.86f, cy)
            close()
        }
        drawPath(ribbon, color = fill.copy(alpha = 0.85f), style = Fill)
        drawPath(ribbon, color = stroke, style = Stroke(width = strokeWidth))
        val stitch = Path().apply {
            moveTo(cx - halfWidth * 0.72f, cy - halfHeight * 0.08f)
            quadraticTo(cx, cy - halfHeight * 0.52f, cx + halfWidth * 0.72f, cy - halfHeight * 0.08f)
        }
        drawPath(stitch, color = stroke.copy(alpha = 0.55f), style = Stroke(width = strokeWidth * 0.75f))
    }
}
