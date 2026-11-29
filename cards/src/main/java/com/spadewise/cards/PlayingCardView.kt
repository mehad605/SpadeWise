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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.spadewise.cards.CardBackRenderer.drawCardBack
import com.spadewise.cards.CardFaceArtwork.drawCardFaceChrome
import com.spadewise.cards.CardFaceArtwork.drawCardInteriorArt
import com.spadewise.cards.MaterialShimmer.drawCachedFoilOverlay
import com.spadewise.engine.Card
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinDefinition
import kotlin.math.roundToInt

/**
 * Pure vector playing card composable reading 100% of its appearance from [SkinDefinition].
 *
 * Caches static procedural card artwork per `(size, skin, card)` via [drawWithCache] and overlays
 * a zero-allocation draw-phase shimmer layer driven by [LocalSharedShimmerPhase].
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
): State<Float> {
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
    shimmerPhaseState: State<Float>,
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
    color: Color,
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
