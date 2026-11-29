package com.spadewise.cards

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import com.spadewise.cards.AceOfSpadesCrestRenderer.drawAceOfSpadesCrest
import com.spadewise.cards.CourtEmblemRenderer.drawCourtEmblem
import com.spadewise.cards.SuitPipRenderer.drawSuitPip
import com.spadewise.engine.Card
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import com.spadewise.skins.SkinDefinition
import com.spadewise.skins.SuitGlyphStyle
import kotlin.math.min

/**
 * Pure vector card-face chrome, court card framing, and numbered pip-grid renderers.
 * Zero hardcoded color/dimension tokens: all styling is read from [SkinDefinition].
 */
internal object CardFaceArtwork {

    fun DrawScope.drawCardFaceChrome(skin: SkinDefinition, isHighlighted: Boolean) {
        val c = skin.colors
        val outerR = skin.radii.cardOuter.toPx()
        val inset = skin.ornament.frameInsetDp.toPx()
        val innerR = skin.radii.cardInner.toPx()
        val edgeStroke = if (isHighlighted) skin.sizes.strokeThick.toPx() else skin.sizes.strokeHairline.toPx()

        val shadowOffset = skin.sizes.strokeMedium.toPx()
        drawRoundRect(
            color = c.cardShadow,
            topLeft = Offset(0f, shadowOffset),
            size = size,
            cornerRadius = CornerRadius(outerR, outerR),
        )
        drawRoundRect(
            color = c.cardStock,
            cornerRadius = CornerRadius(outerR, outerR),
        )
        drawRoundRect(
            color = if (isHighlighted) c.accentPrimary else c.cardStockEdge,
            cornerRadius = CornerRadius(outerR, outerR),
            style = Stroke(width = edgeStroke),
        )

        val frameW = (size.width - inset * 2f).coerceAtLeast(1f)
        val frameH = (size.height - inset * 2f).coerceAtLeast(1f)
        drawRoundRect(
            color = c.cardInnerFrame.copy(alpha = 0.45f),
            topLeft = Offset(inset, inset),
            size = Size(frameW, frameH),
            cornerRadius = CornerRadius(innerR, innerR),
            style = Stroke(width = skin.sizes.strokeHairline.toPx()),
        )
    }

    fun DrawScope.drawCardInteriorArt(skin: SkinDefinition, card: Card, fourColorDeck: Boolean) {
        val ink = SuitPipRenderer.suitColor(skin, card.suit, fourColorDeck)
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f

        when {
            card.suit == Suit.SPADES && card.rank == Rank.ACE -> {
                drawAceOfSpadesCrest(skin = skin, fourColorDeck = fourColorDeck)
            }
            card.rank == Rank.ACE -> {
                val r = min(size.width, size.height) * 0.25f
                drawCircle(
                    color = skin.colors.cardOrnament.copy(alpha = 0.24f),
                    radius = r * 1.25f,
                    center = Offset(cx, cy),
                    style = Stroke(width = skin.sizes.strokeHairline.toPx()),
                )
                drawSuitPip(
                    suit = card.suit,
                    center = Offset(cx, cy),
                    radius = r,
                    color = ink,
                    style = skin.suitGlyphStyle,
                )
            }
            card.rank.isCourt -> drawCourtCardArtwork(skin, card, ink)
            else -> drawNumberedPipGrid(skin, card, ink)
        }
    }

    private fun DrawScope.drawCourtCardArtwork(skin: SkinDefinition, card: Card, suitInk: Color) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val courtW = size.width * 0.56f
        val courtH = size.height * 0.58f
        val left = cx - courtW * 0.5f
        val top = cy - courtH * 0.5f
        val cornerR = skin.radii.cardInner.toPx()

        drawRoundRect(
            color = skin.colors.cardOrnament.copy(alpha = 0.14f),
            topLeft = Offset(left, top),
            size = Size(courtW, courtH),
            cornerRadius = CornerRadius(cornerR, cornerR),
            style = Fill,
        )
        drawRoundRect(
            color = skin.colors.cardInnerFrame.copy(alpha = 0.72f),
            topLeft = Offset(left, top),
            size = Size(courtW, courtH),
            cornerRadius = CornerRadius(cornerR, cornerR),
            style = Stroke(width = skin.sizes.strokeHairline.toPx()),
        )

        val watermarkR = min(courtW, courtH) * 0.42f
        drawSuitPip(
            suit = card.suit,
            center = Offset(cx, cy),
            radius = watermarkR,
            color = suitInk.copy(alpha = 0.18f),
            style = skin.suitGlyphStyle,
        )

        val emblemR = min(courtW, courtH) * 0.38f
        drawCourtEmblem(
            skin = skin,
            rank = card.rank,
            center = Offset(cx, cy),
            radius = emblemR,
            primaryColor = suitInk,
            secondaryColor = skin.colors.cardOrnament,
        )
    }

    private fun DrawScope.drawNumberedPipGrid(skin: SkinDefinition, card: Card, ink: Color) {
        val coords = PIP_COORDS[card.rank.strength] ?: return
        val isDense = card.rank.strength >= 9
        val left = size.width * (if (isDense) 0.33f else 0.30f)
        val right = size.width * (if (isDense) 0.67f else 0.70f)
        val top = size.height * (if (isDense) 0.25f else 0.22f)
        val bottom = size.height * (if (isDense) 0.75f else 0.78f)
        val spanX = right - left
        val spanY = bottom - top
        val isOversized = skin.suitGlyphStyle == SuitGlyphStyle.MINIMAL_OVERSIZED
        val baseScale = if (isOversized) 0.104f else 0.088f
        val densityFactor = when {
            card.rank.strength >= 9 -> if (isOversized) 0.56f else 0.64f
            card.rank.strength >= 6 -> if (isOversized) 0.76f else 0.82f
            else -> 1.0f
        }
        val pipR = min(size.width, size.height) * baseScale * densityFactor

        for ((nx, ny) in coords) {
            val x = left + nx * spanX
            val y = top + ny * spanY
            drawSuitPip(
                suit = card.suit,
                center = Offset(x, y),
                radius = pipR,
                color = ink,
                style = skin.suitGlyphStyle,
                inverted = ny > 0.55f,
            )
        }
    }

    private val PIP_COORDS: Map<Int, List<Pair<Float, Float>>> = mapOf(
        2 to listOf(0.5f to 0.05f, 0.5f to 0.95f),
        3 to listOf(0.5f to 0.05f, 0.5f to 0.50f, 0.5f to 0.95f),
        4 to listOf(0.18f to 0.08f, 0.82f to 0.08f, 0.18f to 0.92f, 0.82f to 0.92f),
        5 to listOf(0.18f to 0.08f, 0.82f to 0.08f, 0.50f to 0.50f, 0.18f to 0.92f, 0.82f to 0.92f),
        6 to listOf(
            0.18f to 0.06f,
            0.82f to 0.06f,
            0.18f to 0.50f,
            0.82f to 0.50f,
            0.18f to 0.94f,
            0.82f to 0.94f,
        ),
        7 to listOf(
            0.18f to 0.06f,
            0.82f to 0.06f,
            0.50f to 0.28f,
            0.18f to 0.50f,
            0.82f to 0.50f,
            0.18f to 0.94f,
            0.82f to 0.94f,
        ),
        8 to listOf(
            0.18f to 0.06f,
            0.82f to 0.06f,
            0.50f to 0.28f,
            0.18f to 0.50f,
            0.82f to 0.50f,
            0.50f to 0.72f,
            0.18f to 0.94f,
            0.82f to 0.94f,
        ),
        9 to listOf(
            0.18f to 0.04f,
            0.82f to 0.04f,
            0.18f to 0.35f,
            0.82f to 0.35f,
            0.50f to 0.50f,
            0.18f to 0.65f,
            0.82f to 0.65f,
            0.18f to 0.96f,
            0.82f to 0.96f,
        ),
        10 to listOf(
            0.18f to 0.04f,
            0.82f to 0.04f,
            0.50f to 0.20f,
            0.18f to 0.35f,
            0.82f to 0.35f,
            0.18f to 0.65f,
            0.82f to 0.65f,
            0.50f to 0.80f,
            0.18f to 0.96f,
            0.82f to 0.96f,
        ),
    )
}
