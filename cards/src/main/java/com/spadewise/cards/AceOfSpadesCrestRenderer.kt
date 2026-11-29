package com.spadewise.cards

import androidx.compose.ui.geometry.Offset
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

        when (skin.ornament.language) {
            OrnamentLanguage.BAROQUE_FILIGREE_RIBBON ->
                drawBaroqueFiligree(cx, cy, baseR, primary, secondary, strokeThin, skin.ornament.filigreeRings)
            OrnamentLanguage.TECHNICAL_LINE_ART ->
                drawTechnicalBlueprint(cx, cy, baseR, primary, secondary, strokeThin)
            OrnamentLanguage.SWISS_MINIMAL_NEGATIVE ->
                drawMinimalSwissHalo(cx, cy, baseR, primary, strokeThin)
            OrnamentLanguage.BOTANICAL_BRIAR_LANTERN ->
                drawBotanicalBriar(cx, cy, baseR, primary, secondary, strokeThin)
            OrnamentLanguage.HOLLY_STARBURST_GARLAND ->
                drawHollyStarburst(cx, cy, baseR, primary, secondary, strokeThin)
            OrnamentLanguage.IRONWORK_GATE_LICHEN ->
                drawIronworkArch(cx, cy, baseR, primary, secondary, strokeThin)
            OrnamentLanguage.LANCET_ROSE_TRACERY ->
                drawLancetRose(cx, cy, baseR, primary, secondary, strokeThin)
            OrnamentLanguage.PCB_CHAMFERED_HEX ->
                drawPcbHexCrest(cx, cy, baseR, primary, secondary, strokeThin)
        }

        // Hero central Spade emblem
        drawSuitPip(
            suit = Suit.SPADES,
            center = Offset(cx, cy - baseR * 0.04f),
            radius = baseR * 0.78f,
            color = primary,
            style = skin.suitGlyphStyle,
            outlineOnly = skin.ornament.language == OrnamentLanguage.TECHNICAL_LINE_ART,
            strokeWidthPx = skin.sizes.strokeMedium.toPx(),
        )

        // Inner geometric jewel cut inside the hero Spade (non-figurative filigree core)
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

    private fun DrawScope.drawBaroqueFiligree(
        cx: Float,
        cy: Float,
        r: Float,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
        rings: Int,
    ) {
        val petals = 16
        for (ring in 1..rings) {
            val rr = r * (0.95f + ring * 0.16f)
            val path = Path()
            for (i in 0 until petals) {
                val a0 = (2.0 * PI * i) / petals
                val aMid = (2.0 * PI * (i + 0.5)) / petals
                val a1 = (2.0 * PI * (i + 1)) / petals
                val p0 = Offset(cx + (cos(a0) * rr * 0.88f).toFloat(), cy + (sin(a0) * rr * 0.88f).toFloat())
                val ctrl = Offset(cx + (cos(aMid) * rr * 1.10f).toFloat(), cy + (sin(aMid) * rr * 1.10f).toFloat())
                val p1 = Offset(cx + (cos(a1) * rr * 0.88f).toFloat(), cy + (sin(a1) * rr * 0.88f).toFloat())
                if (i == 0) path.moveTo(p0.x, p0.y)
                path.quadraticTo(ctrl.x, ctrl.y, p1.x, p1.y)
            }
            path.close()
            val c = if (ring % 2 == 1) primary.copy(alpha = 0.65f) else secondary.copy(alpha = 0.55f)
            drawPath(path, color = c, style = Stroke(width = stroke))
        }
    }

    private fun DrawScope.drawTechnicalBlueprint(
        cx: Float,
        cy: Float,
        r: Float,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        drawCircle(secondary.copy(alpha = 0.55f), radius = r * 1.18f, center = Offset(cx, cy), style = Stroke(stroke))
        drawCircle(primary.copy(alpha = 0.70f), radius = r * 0.96f, center = Offset(cx, cy), style = Stroke(stroke))
        // Compass degree ticks
        for (i in 0 until 24) {
            val a = (2.0 * PI * i) / 24.0
            val inner = if (i % 6 == 0) r * 0.86f else r * 1.06f
            val outer = r * 1.24f
            drawLine(
                color = primary.copy(alpha = 0.65f),
                start = Offset(cx + (cos(a) * inner).toFloat(), cy + (sin(a) * inner).toFloat()),
                end = Offset(cx + (cos(a) * outer).toFloat(), cy + (sin(a) * outer).toFloat()),
                strokeWidth = stroke,
            )
        }
    }

    private fun DrawScope.drawMinimalSwissHalo(
        cx: Float,
        cy: Float,
        r: Float,
        primary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        drawCircle(
            color = primary.copy(alpha = 0.55f),
            radius = r * 1.10f,
            center = Offset(cx, cy),
            style = Stroke(width = stroke),
        )
    }

    private fun DrawScope.drawBotanicalBriar(
        cx: Float,
        cy: Float,
        r: Float,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        // Pointed botanical diamond wreath with thorn barbs
        val outer = Path().apply {
            moveTo(cx, cy - r * 1.32f)
            quadraticTo(cx + r * 0.95f, cy - r * 0.55f, cx + r * 1.12f, cy)
            quadraticTo(cx + r * 0.95f, cy + r * 0.55f, cx, cy + r * 1.28f)
            quadraticTo(cx - r * 0.95f, cy + r * 0.55f, cx - r * 1.12f, cy)
            quadraticTo(cx - r * 0.95f, cy - r * 0.55f, cx, cy - r * 1.32f)
            close()
        }
        drawPath(outer, color = secondary.copy(alpha = 0.70f), style = Stroke(width = stroke * 1.3f))
        for (i in 0 until 8) {
            val a = (2.0 * PI * i) / 8.0
            val p1 = Offset(cx + (cos(a) * r * 0.96f).toFloat(), cy + (sin(a) * r * 0.96f).toFloat())
            val p2 = Offset(cx + (cos(a) * r * 1.24f).toFloat(), cy + (sin(a) * r * 1.24f).toFloat())
            drawLine(primary.copy(alpha = 0.72f), p1, p2, strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }

    private fun DrawScope.drawHollyStarburst(
        cx: Float,
        cy: Float,
        r: Float,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val star = Path()
        val rays = 16
        for (i in 0 until rays * 2) {
            val rad = if (i % 2 == 0) r * 1.28f else r * 0.84f
            val a = -PI / 2.0 + (PI * i) / rays
            val x = cx + (cos(a) * rad).toFloat()
            val y = cy + (sin(a) * rad).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        drawPath(star, color = secondary.copy(alpha = 0.20f), style = Fill)
        drawPath(star, color = primary.copy(alpha = 0.75f), style = Stroke(width = stroke))
    }

    private fun DrawScope.drawIronworkArch(
        cx: Float,
        cy: Float,
        r: Float,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val arch = Path().apply {
            moveTo(cx, cy - r * 1.32f)
            cubicTo(cx + r * 0.65f, cy - r * 0.92f, cx + r * 1.04f, cy - r * 0.25f, cx + r * 0.96f, cy + r * 0.92f)
            lineTo(cx - r * 0.96f, cy + r * 0.92f)
            cubicTo(cx - r * 1.04f, cy - r * 0.25f, cx - r * 0.65f, cy - r * 0.92f, cx, cy - r * 1.32f)
            close()
        }
        drawPath(arch, color = secondary.copy(alpha = 0.65f), style = Stroke(width = stroke * 1.3f))
        drawLine(primary.copy(alpha = 0.45f), Offset(cx - r * 1.05f, cy), Offset(cx + r * 1.05f, cy), stroke)
    }

    private fun DrawScope.drawLancetRose(
        cx: Float,
        cy: Float,
        r: Float,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        drawCircle(primary.copy(alpha = 0.72f), radius = r * 1.22f, center = Offset(cx, cy), style = Stroke(stroke))
        drawCircle(secondary.copy(alpha = 0.65f), radius = r * 0.96f, center = Offset(cx, cy), style = Stroke(stroke))
        for (i in 0 until 12) {
            val a = (2.0 * PI * i) / 12.0
            drawLine(
                color = primary.copy(alpha = 0.55f),
                start = Offset(cx + (cos(a) * r * 0.72f).toFloat(), cy + (sin(a) * r * 0.72f).toFloat()),
                end = Offset(cx + (cos(a) * r * 1.22f).toFloat(), cy + (sin(a) * r * 1.22f).toFloat()),
                strokeWidth = stroke,
            )
        }
    }

    private fun DrawScope.drawPcbHexCrest(
        cx: Float,
        cy: Float,
        r: Float,
        primary: androidx.compose.ui.graphics.Color,
        secondary: androidx.compose.ui.graphics.Color,
        stroke: Float,
    ) {
        val hex = Path()
        for (i in 0 until 6) {
            val a = -PI / 2.0 + (2.0 * PI * i) / 6.0
            val x = cx + (cos(a) * r * 1.22f).toFloat()
            val y = cy + (sin(a) * r * 1.22f).toFloat()
            if (i == 0) hex.moveTo(x, y) else hex.lineTo(x, y)
            // Circuit trace radiating out from each hex corner
            val tx = cx + (cos(a) * r * 1.44f).toFloat()
            val ty = cy + (sin(a) * r * 1.44f).toFloat()
            drawLine(secondary.copy(alpha = 0.75f), Offset(x, y), Offset(tx, ty), strokeWidth = stroke)
        }
        hex.close()
        drawPath(hex, color = primary.copy(alpha = 0.80f), style = Stroke(width = stroke * 1.25f))
    }

    private fun DrawScope.drawRibbonBanner(
        cx: Float,
        cy: Float,
        halfWidth: Float,
        halfHeight: Float,
        fill: androidx.compose.ui.graphics.Color,
        stroke: androidx.compose.ui.graphics.Color,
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
    }
}
