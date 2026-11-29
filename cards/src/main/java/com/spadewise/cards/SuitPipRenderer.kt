package com.spadewise.cards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.spadewise.engine.Suit
import com.spadewise.skins.SkinDefinition
import com.spadewise.skins.SuitGlyphStyle

/**
 * Pure vector procedural pip renderer for all 4 playing-card suits across every [SuitGlyphStyle].
 *
 * Uses proportional geometry with zero hardcoded dimensions or colours.
 */
object SuitPipRenderer {

    /** Resolves the WCAG-verified ink colour for [suit] under [skin] and [fourColorDeck] mode. */
    fun suitColor(skin: SkinDefinition, suit: Suit, fourColorDeck: Boolean): Color {
        val c = skin.colors
        return if (fourColorDeck) {
            when (suit) {
                Suit.SPADES -> c.fourColorSpade
                Suit.HEARTS -> c.fourColorHeart
                Suit.DIAMONDS -> c.fourColorDiamond
                Suit.CLUBS -> c.fourColorClub
            }
        } else {
            when (suit) {
                Suit.SPADES -> c.spadeInk
                Suit.HEARTS -> c.heartInk
                Suit.DIAMONDS -> c.diamondInk
                Suit.CLUBS -> c.clubInk
            }
        }
    }

    /** Draws a procedural vector pip for [suit] centered at [center] with half-size [radius]. */
    fun DrawScope.drawSuitPip(
        suit: Suit,
        center: Offset,
        radius: Float,
        color: Color,
        style: SuitGlyphStyle,
        inverted: Boolean = false,
        outlineOnly: Boolean = false,
        strokeWidthPx: Float = radius * 0.14f,
    ) {
        val path = buildSuitPath(suit, radius, style)
        withTransform({
            translate(center.x, center.y)
            if (inverted) rotate(180f, Offset.Zero)
        }) {
            val drawStyle = if (outlineOnly || style == SuitGlyphStyle.GEOMETRIC_LINE) {
                Stroke(width = strokeWidthPx)
            } else {
                Fill
            }
            drawPath(path = path, color = color, style = drawStyle)
            if (style == SuitGlyphStyle.GEOMETRIC_LINE && !outlineOnly) {
                drawPath(path = path, color = color.copy(alpha = 0.24f), style = Fill)
            }
        }
    }

    /** Builds a centered vector [Path] for [suit] scaled to [r] in the chosen [style]. */
    fun buildSuitPath(suit: Suit, r: Float, style: SuitGlyphStyle): Path = when (suit) {
        Suit.SPADES -> buildSpadePath(r, style)
        Suit.HEARTS -> buildHeartPath(r, style)
        Suit.DIAMONDS -> buildDiamondPath(r, style)
        Suit.CLUBS -> buildClubPath(r, style)
    }

    private fun buildSpadePath(r: Float, style: SuitGlyphStyle): Path = Path().apply {
        val sharp = style == SuitGlyphStyle.CHAMFERED_TECH ||
            style == SuitGlyphStyle.LANCET_GOTHIC ||
            style == SuitGlyphStyle.BOTANICAL_SHARP
        if (sharp) {
            moveTo(0f, -r)
            lineTo(r * 0.86f, r * 0.12f)
            lineTo(r * 0.56f, r * 0.56f)
            lineTo(r * 0.15f, r * 0.36f)
            lineTo(r * 0.32f, r * 0.96f)
            lineTo(-r * 0.32f, r * 0.96f)
            lineTo(-r * 0.15f, r * 0.36f)
            lineTo(-r * 0.56f, r * 0.56f)
            lineTo(-r * 0.86f, r * 0.12f)
            close()
        } else {
            val belly = if (style == SuitGlyphStyle.MINIMAL_OVERSIZED) 0.95f else 0.88f
            moveTo(0f, -r)
            cubicTo(r * 0.35f, -r * 0.42f, r * belly, -r * 0.08f, r * belly, r * 0.26f)
            cubicTo(r * belly, r * 0.58f, r * 0.46f, r * 0.66f, r * 0.14f, r * 0.42f)
            lineTo(r * 0.30f, r * 0.96f)
            lineTo(-r * 0.30f, r * 0.96f)
            lineTo(-r * 0.14f, r * 0.42f)
            cubicTo(-r * 0.46f, r * 0.66f, -r * belly, r * 0.58f, -r * belly, r * 0.26f)
            cubicTo(-r * belly, -r * 0.08f, -r * 0.35f, -r * 0.42f, 0f, -r)
            close()
        }
    }

    private fun buildHeartPath(r: Float, style: SuitGlyphStyle): Path = Path().apply {
        if (style == SuitGlyphStyle.CHAMFERED_TECH) {
            moveTo(0f, r * 0.94f)
            lineTo(-r * 0.88f, -r * 0.06f)
            lineTo(-r * 0.88f, -r * 0.54f)
            lineTo(-r * 0.44f, -r * 0.90f)
            lineTo(0f, -r * 0.46f)
            lineTo(r * 0.44f, -r * 0.90f)
            lineTo(r * 0.88f, -r * 0.54f)
            lineTo(r * 0.88f, -r * 0.06f)
            close()
        } else {
            moveTo(0f, r * 0.95f)
            cubicTo(-r * 0.96f, r * 0.30f, -r * 0.98f, -r * 0.62f, -r * 0.46f, -r * 0.88f)
            cubicTo(-r * 0.16f, -r * 1.00f, 0f, -r * 0.72f, 0f, -r * 0.46f)
            cubicTo(0f, -r * 0.72f, r * 0.16f, -r * 1.00f, r * 0.46f, -r * 0.88f)
            cubicTo(r * 0.98f, -r * 0.62f, r * 0.96f, r * 0.30f, 0f, r * 0.95f)
            close()
        }
    }

    private fun buildDiamondPath(r: Float, style: SuitGlyphStyle): Path = Path().apply {
        val waist = if (style == SuitGlyphStyle.LANCET_GOTHIC ||
            style == SuitGlyphStyle.BOTANICAL_SHARP
        ) {
            0.68f
        } else {
            0.78f
        }
        if (style == SuitGlyphStyle.CLASSIC_SERIF || style == SuitGlyphStyle.FESTIVE_ROUNDED) {
            moveTo(0f, -r)
            quadraticTo(r * 0.34f, -r * 0.34f, r * waist, 0f)
            quadraticTo(r * 0.34f, r * 0.34f, 0f, r)
            quadraticTo(-r * 0.34f, r * 0.34f, -r * waist, 0f)
            quadraticTo(-r * 0.34f, -r * 0.34f, 0f, -r)
            close()
        } else {
            moveTo(0f, -r)
            lineTo(r * waist, 0f)
            lineTo(0f, r)
            lineTo(-r * waist, 0f)
            close()
        }
    }

    private fun buildClubPath(r: Float, style: SuitGlyphStyle): Path = Path().apply {
        if (style == SuitGlyphStyle.CHAMFERED_TECH) {
            // Faceted geometric trefoil
            moveTo(0f, -r)
            lineTo(r * 0.38f, -r * 0.56f)
            lineTo(r * 0.22f, -r * 0.16f)
            lineTo(r * 0.76f, -r * 0.24f)
            lineTo(r * 0.90f, r * 0.24f)
            lineTo(r * 0.44f, r * 0.54f)
            lineTo(r * 0.14f, r * 0.32f)
            lineTo(r * 0.28f, r * 0.95f)
            lineTo(-r * 0.28f, r * 0.95f)
            lineTo(-r * 0.14f, r * 0.32f)
            lineTo(-r * 0.44f, r * 0.54f)
            lineTo(-r * 0.90f, r * 0.24f)
            lineTo(-r * 0.76f, -r * 0.24f)
            lineTo(-r * 0.22f, -r * 0.16f)
            lineTo(-r * 0.38f, -r * 0.56f)
            close()
        } else {
            val lobe = r * 0.42f
            // Top lobe
            addOval(androidx.compose.ui.geometry.Rect(-lobe, -r * 0.96f, lobe, -r * 0.96f + lobe * 2f))
            // Right lobe
            addOval(
                androidx.compose.ui.geometry.Rect(
                    r * 0.04f,
                    -r * 0.16f,
                    r * 0.04f + lobe * 2f,
                    -r * 0.16f + lobe * 2f,
                ),
            )
            // Left lobe
            addOval(
                androidx.compose.ui.geometry.Rect(
                    -r * 0.04f - lobe * 2f,
                    -r * 0.16f,
                    -r * 0.04f,
                    -r * 0.16f + lobe * 2f,
                ),
            )
            // Stem
            moveTo(0f, r * 0.05f)
            lineTo(r * 0.30f, r * 0.96f)
            lineTo(-r * 0.30f, r * 0.96f)
            close()
        }
    }
}
