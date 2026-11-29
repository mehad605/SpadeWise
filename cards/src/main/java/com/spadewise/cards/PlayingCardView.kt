package com.spadewise.cards

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.spadewise.cards.AceOfSpadesCrestRenderer.drawAceOfSpadesCrest
import com.spadewise.cards.CardBackRenderer.drawCardBack
import com.spadewise.cards.CourtEmblemRenderer.drawCourtEmblem
import com.spadewise.cards.MaterialShimmer.drawCachedFoilOverlay
import com.spadewise.cards.SuitPipRenderer.drawSuitPip
import com.spadewise.engine.Card
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinDefinition
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure vector playing card composable reading 100% of its appearance from [SkinDefinition].
 *
 * Supports face-up cards (2..10 pip grids, Ace of Spades hero filigree crest, allowlisted
 * non-figurative J/Q/K court emblems), procedural seeded card backs, 4-colour deck mode,
 * AGSL shimmer (with fallback), TalkBack semantics, and reduced motion.
 */
@Composable
fun PlayingCardView(
    card: Card?,
    modifier: Modifier = Modifier,
    skin: SkinDefinition = LocalSkinTokens.current,
    faceDown: Boolean = false,
    fourColorDeck: Boolean = false,
    isPlayable: Boolean = true,
    isSelected: Boolean = false,
    isHighlightedBest: Boolean = false,
    reduceMotion: Boolean = false,
    tiltOffset: Float = 0f,
    cardWidth: Dp = skin.sizes.cardWidth,
    cardHeight: Dp = skin.sizes.cardHeight,
    onClick: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val isHighlighted = isHighlightedBest || isSelected
    val shimmerPhaseState = resolveCardShimmerState(
        skin = skin,
        reduceMotion = reduceMotion,
        animate = isPlayable || faceDown || isHighlighted,
        tiltOffset = tiltOffset,
    )
    val shaderHolder = MaterialShimmer.rememberFoilShaderOrNull()

    val animDuration = if (reduceMotion) skin.motion.reducedMotionFadeMs else skin.motion.playDurationMs
    val liftDp by animateDpAsState(
        targetValue = if (isSelected) skin.sizes.handSelectedLift else skin.spacing.none,
        animationSpec = tween(durationMillis = animDuration),
        label = "card_lift",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null && isPlayable) skin.motion.pressScale else 1f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 110),
        label = "card_press_scale",
    )

    val spoken = buildCardSemanticsLabel(card, faceDown, isPlayable, isHighlightedBest)
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            enabled = isPlayable,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(width = cardWidth, height = cardHeight)
            .graphicsLayer {
                translationY = if (reduceMotion) 0f else -liftDp.toPx()
                scaleX = scale
                scaleY = scale
                alpha = if (!faceDown && !isPlayable) 0.56f else 1f
            }
            .then(clickMod)
            .clearAndSetSemantics {
                contentDescription = spoken
                if (onClick != null) role = Role.Button
                if (!isPlayable) disabled()
                if (isSelected) selected = true
            },
    ) {
        CardStaticArtworkLayer(
            skin = skin,
            card = card,
            faceDown = faceDown,
            fourColorDeck = fourColorDeck,
            isHighlighted = isHighlighted,
        )

        CardShimmerOverlayLayer(
            skin = skin,
            shimmerPhaseState = shimmerPhaseState,
            tiltOffset = tiltOffset,
            shaderHolder = shaderHolder,
        )

        if (!faceDown && card != null) {
            val ink = SuitPipRenderer.suitColor(skin, card.suit, fourColorDeck)
            CornerIndexBadge(
                rankLabel = card.rank.label,
                suitSymbol = card.suit.symbol,
                color = ink,
                skin = skin,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = skin.spacing.xs, top = skin.spacing.xs),
            )
            CornerIndexBadge(
                rankLabel = card.rank.label,
                suitSymbol = card.suit.symbol,
                color = ink,
                skin = skin,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = skin.spacing.xs, bottom = skin.spacing.xs)
                    .graphicsLayer { rotationZ = 180f },
            )
        }
    }
}

@Composable
private fun resolveCardShimmerState(
    skin: SkinDefinition,
    reduceMotion: Boolean,
    animate: Boolean,
    tiltOffset: Float,
): androidx.compose.runtime.State<Float> {
    val active = !reduceMotion && animate
    val shared = LocalSharedShimmerPhase.current
    return if (active && shared != null) {
        shared
    } else {
        MaterialShimmer.rememberShimmerPhaseState(skin, !active, tiltOffset)
    }
}

@Composable
private fun CardStaticArtworkLayer(
    skin: SkinDefinition,
    card: Card?,
    faceDown: Boolean,
    fourColorDeck: Boolean,
    isHighlighted: Boolean,
) {
    key(skin.id, card?.id, faceDown, fourColorDeck, isHighlighted) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width.roundToInt().coerceAtLeast(1)
                    val h = size.height.roundToInt().coerceAtLeast(1)
                    val cachedBitmap = ImageBitmap(w, h)
                    val drawCanvas = Canvas(cachedBitmap)
                    val offscreen = CanvasDrawScope()
                    offscreen.draw(
                        density = this,
                        layoutDirection = layoutDirection,
                        canvas = drawCanvas,
                        size = size,
                    ) {
                        if (faceDown || card == null) {
                            drawCardBack(skin)
                        } else {
                            drawCardFaceChrome(skin = skin, isHighlighted = isHighlighted)
                            drawCardInteriorArt(skin = skin, card = card, fourColorDeck = fourColorDeck)
                        }
                    }
                    val dstSize = IntSize(w, h)
                    onDrawBehind {
                        drawImage(image = cachedBitmap, dstSize = dstSize)
                    }
                },
        )
    }
}

@Composable
private fun CardShimmerOverlayLayer(
    skin: SkinDefinition,
    shimmerPhaseState: androidx.compose.runtime.State<Float>,
    tiltOffset: Float,
    shaderHolder: Any?,
) {
    key(skin.id) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(skin.radii.cardOuter))
                .drawWithCache {
                    val cachedSweep = MaterialShimmer.buildCachedSweep(
                        skin = skin,
                        size = size,
                        cornerRadiusPx = skin.radii.cardOuter.toPx(),
                        shaderHolder = shaderHolder,
                    )
                    onDrawBehind {
                        val phase = (shimmerPhaseState.value + tiltOffset * 0.35f) % 1f
                        drawCachedFoilOverlay(
                            skin = skin,
                            phase = phase,
                            shaderHolder = shaderHolder,
                            cached = cachedSweep,
                        )
                    }
                },
        )
    }
}

@Composable
private fun CornerIndexBadge(
    rankLabel: String,
    suitSymbol: String,
    color: androidx.compose.ui.graphics.Color,
    skin: SkinDefinition,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = rankLabel,
            style = skin.typography.cardIndexRank.copy(color = color),
            maxLines = 1,
        )
        BasicText(
            text = suitSymbol,
            style = skin.typography.cardIndexSuit.copy(color = color),
            maxLines = 1,
        )
    }
}

private fun buildCardSemanticsLabel(
    card: Card?,
    faceDown: Boolean,
    isPlayable: Boolean,
    isHighlightedBest: Boolean,
): String {
    if (faceDown || card == null) return "Face-down playing card"
    val parts = mutableListOf(card.spokenName)
    if (card.suit.isTrump) parts += "trump"
    if (isHighlightedBest) parts += "tutor recommended"
    parts += if (isPlayable) "playable" else "not legal right now"
    return parts.joinToString(", ")
}

private fun DrawScope.drawCardFaceChrome(skin: SkinDefinition, isHighlighted: Boolean) {
    val c = skin.colors
    val outerR = skin.radii.cardOuter.toPx()
    val inset = skin.ornament.frameInsetDp.toPx()
    val innerR = skin.radii.cardInner.toPx()
    val edgeStroke = if (isHighlighted) skin.sizes.strokeThick.toPx() else skin.sizes.strokeHairline.toPx()

    // Subtle directional card drop shadow
    val shadowOffset = skin.sizes.strokeMedium.toPx()
    drawRoundRect(
        color = c.cardShadow,
        topLeft = Offset(0f, shadowOffset),
        size = size,
        cornerRadius = CornerRadius(outerR, outerR),
    )

    // Physical card stock
    drawRoundRect(
        color = c.cardStock,
        cornerRadius = CornerRadius(outerR, outerR),
    )

    // Outer card edge / highlight border
    drawRoundRect(
        color = if (isHighlighted) c.accentPrimary else c.cardStockEdge,
        cornerRadius = CornerRadius(outerR, outerR),
        style = Stroke(width = edgeStroke),
    )

    // Concentric inner filigree frame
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

private fun DrawScope.drawCardInteriorArt(skin: SkinDefinition, card: Card, fourColorDeck: Boolean) {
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
        card.rank.isCourt -> {
            drawCourtCardArtwork(skin, card, ink)
        }
        else -> {
            drawNumberedPipGrid(skin, card, ink)
        }
    }
}

private fun DrawScope.drawCourtCardArtwork(
    skin: SkinDefinition,
    card: Card,
    suitInk: androidx.compose.ui.graphics.Color,
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val courtW = size.width * 0.56f
    val courtH = size.height * 0.58f
    val left = cx - courtW * 0.5f
    val top = cy - courtH * 0.5f
    val cornerR = skin.radii.cardInner.toPx()

    // Ornamental heraldic court frame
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

    // Subtle background suit watermark behind heraldic emblem
    val watermarkR = min(courtW, courtH) * 0.42f
    drawSuitPip(
        suit = card.suit,
        center = Offset(cx, cy),
        radius = watermarkR,
        color = suitInk.copy(alpha = 0.18f),
        style = skin.suitGlyphStyle,
    )

    // Allowlisted non-figurative per-rank heraldic emblem (Gate G5 enforced)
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

private fun DrawScope.drawNumberedPipGrid(skin: SkinDefinition, card: Card, ink: androidx.compose.ui.graphics.Color) {
    val coords = PIP_COORDS[card.rank.strength] ?: return
    val isDense = card.rank.strength >= 9
    val left = size.width * (if (isDense) 0.33f else 0.30f)
    val right = size.width * (if (isDense) 0.67f else 0.70f)
    val top = size.height * (if (isDense) 0.25f else 0.22f)
    val bottom = size.height * (if (isDense) 0.75f else 0.78f)
    val spanX = right - left
    val spanY = bottom - top
    val isOversized = skin.suitGlyphStyle == com.spadewise.skins.SuitGlyphStyle.MINIMAL_OVERSIZED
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
