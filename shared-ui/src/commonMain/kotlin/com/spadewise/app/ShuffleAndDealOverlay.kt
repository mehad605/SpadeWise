package com.spadewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.spadewise.cards.PlayingCardView
import com.spadewise.skins.LocalSkinTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Compose shuffle and deal overlay driven solely by [Animatable] and [graphicsLayer]:
 * - Full sequence (< 3.0s): appear -> split -> riffle -> square up -> arc-deal to seats.
 * - Reduce-motion fallback: fast settle <= 180ms (strictly <= 350ms).
 * - Immediately skippable from frame 0 via visible Skip button, tap anywhere, or Escape key.
 */
@Composable
internal fun ShuffleAndDealOverlay(
    nonce: Int,
    playerCount: Int,
    mode: DealAnimationMode,
    reduceMotion: Boolean,
    str: UiStrings,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val progress = remember(nonce) { Animatable(0f) }
    var finished by remember(nonce) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val skipFocusRequester = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }

    val finishOnce: (Boolean) -> Unit = { isSkip ->
        if (!finished) {
            finished = true
            if (isSkip) onSkip() else onComplete()
        }
    }

    LaunchedEffect(nonce, reduceMotion, mode) {
        runCatching { skipFocusRequester.requestFocus() }
        val durationMs = when {
            reduceMotion -> 160
            mode == DealAnimationMode.RESHUFFLE -> 1300
            else -> 2100
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = LinearOutSlowInEasing),
        )
        finishOnce(false)
    }

    val p = progress.value
    val statusText = when {
        reduceMotion || p < 0.12f -> if (mode == DealAnimationMode.RESHUFFLE) str.reshuffleBtn else str.dealAndPlay
        p < 0.72f -> if (str.useBengaliDigits) "তাস মেশানো হচ্ছে..." else "Shuffling deck..."
        else -> if (str.useBengaliDigits) "তাস বাটোয়ারা হচ্ছে..." else "Dealing hands..."
    }

    Box(
        modifier = modifier
            .testTag("shuffle_deal_overlay")
            .fillMaxSize()
            .background(skin.colors.scrim)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    finishOnce(true)
                    true
                } else {
                    false
                }
            }
            .semantics { isTraversalGroup = true }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { finishOnce(true) },
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(skin.spacing.lg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = statusText,
                style = skin.typography.sectionTitle.copy(color = skin.colors.onAccentPrimary),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            SpadeSecondaryButton(
                text = str.skipBtn,
                onClick = { finishOnce(true) },
                tag = "btn_skip_deal_animation",
                modifier = Modifier
                    .focusRequester(skipFocusRequester)
                    .focusable(),
            )
        }

        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center,
        ) {
            if (reduceMotion) {
                PlayingCardView(
                    card = null,
                    faceDown = true,
                    skin = skin,
                    fourColorDeck = false,
                    reduceMotion = true,
                    cardWidth = skin.sizes.trickCardWidth,
                    cardHeight = skin.sizes.trickCardHeight,
                    modifier = Modifier.graphicsLayer {
                        alpha = (p * 3f).coerceIn(0.35f, 1f)
                        scaleX = 0.94f + 0.06f * p
                        scaleY = 0.94f + 0.06f * p
                    },
                )
            } else {
                AnimatedShuffleDeck(
                    progress = p,
                    playerCount = playerCount.coerceIn(2, 6),
                )
            }
        }
    }
}

@Composable
private fun AnimatedShuffleDeck(progress: Float, playerCount: Int) {
    val skin = LocalSkinTokens.current
    val cardCount = playerCount.coerceAtLeast(4)
    val splitFraction = computeSplitFraction(progress)
    val dealFraction = ((progress - 0.72f) / 0.28f).coerceIn(0f, 1f)
    val appearAlpha = (progress / 0.12f).coerceIn(0f, 1f)

    Box(contentAlignment = Alignment.Center) {
        for (i in 0 until cardCount) {
            val isLeftHalf = i % 2 == 0
            val sideSign = if (isLeftHalf) -1f else 1f
            val riffleWave = if (progress in 0.28f..0.60f) {
                val localT = (progress - 0.28f) / 0.32f
                sin(localT * PI.toFloat() * 4f + i * 0.7f) * 18f
            } else {
                0f
            }
            val splitX = sideSign * splitFraction * 68f
            val seatAngle = (PI / 2.0) - (2.0 * PI * (i % playerCount) / playerCount.toDouble())
            val dealX = (cos(seatAngle) * 150.0 * dealFraction).toFloat()
            val dealY = (sin(seatAngle) * 150.0 * dealFraction).toFloat()
            val rotZ = sideSign * splitFraction * 8f * (1f - dealFraction) + dealFraction * sideSign * 14f
            val scale = (0.90f + 0.10f * appearAlpha) * (1f - 0.15f * dealFraction)

            PlayingCardView(
                card = null,
                faceDown = true,
                skin = skin,
                fourColorDeck = false,
                reduceMotion = true,
                cardWidth = skin.sizes.trickCardWidth,
                cardHeight = skin.sizes.trickCardHeight,
                modifier = Modifier.graphicsLayer {
                    translationX = splitX * (1f - dealFraction) + dealX
                    translationY = (-i * 1.5f + riffleWave) * (1f - dealFraction) + dealY
                    rotationZ = rotZ
                    scaleX = scale
                    scaleY = scale
                    alpha = appearAlpha * (1f - 0.35f * dealFraction)
                },
            )
        }
    }
}

private fun computeSplitFraction(progress: Float): Float = when {
    progress < 0.12f -> 0f
    progress < 0.28f -> (progress - 0.12f) / 0.16f
    progress < 0.60f -> 1f - 0.35f * ((progress - 0.28f) / 0.32f)
    progress < 0.72f -> 0.65f * (1f - (progress - 0.60f) / 0.12f)
    else -> 0f
}
