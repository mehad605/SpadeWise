package com.spadewise.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import com.spadewise.cards.PlayingCardView
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.PlayedCard
import com.spadewise.engine.Trick
import com.spadewise.skins.LocalSkinTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Spatial Call Bridge card table arena.
 *
 * Places opponent seat badges compactly around the felt rim, animates every played card flying
 * in from its player's side of the table, holds all 4 cards so the winning card is clearly
 * highlighted, and then sweeps all 4 cards together toward the trick winner's side.
 */
@Composable
internal fun SpatialTableArena(
    gs: GameState,
    userSeat: Int,
    names: List<String>,
    state: AppUiState,
    str: UiStrings,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val playerCount = gs.ruleSet.playerCount
    val density = LocalDensity.current

    // Hold just-completed trick so the 4th card lands, winner highlights, then all 4 sweep to winner
    var lastCompletedCount by remember(gs.roundNumber) { mutableIntStateOf(gs.completedTricks.size) }
    var settlingTrick by remember(gs.roundNumber) { mutableStateOf<Trick?>(null) }
    val sweepProgress = remember(gs.roundNumber) { Animatable(0f) }

    LaunchedEffect(gs.completedTricks.size, gs.roundNumber) {
        val count = gs.completedTricks.size
        if (count > lastCompletedCount) {
            lastCompletedCount = count
            val finished = gs.completedTricks.lastOrNull()
            if (finished != null) {
                settlingTrick = finished
                sweepProgress.snapTo(0f)
                if (!state.reduceMotion) {
                    // Wait for 4th card to land + winner highlight beat
                    delay(1100L)
                    // Sweep all 4 cards together to the winner's side
                    sweepProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                    )
                } else {
                    delay(100L)
                }
                settlingTrick = null
                sweepProgress.snapTo(0f)
            }
        } else {
            lastCompletedCount = count
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val minDimPx = minOf(widthPx, heightPx).coerceAtLeast(1f)

        // Opponent seats positioned compactly around the table rim
        val seatRadiusX = minOf(widthPx * 0.34f, minDimPx * 0.56f)
        val seatRadiusY = heightPx * 0.36f
        val seatChipWidth = skin.sizes.cardWidth * 1.9f
        for (seat in 0 until playerCount) {
            if (seat == userSeat) continue
            val angle = seatAngleRad(seat = seat, userSeat = userSeat, playerCount = playerCount)
            val ox = (cos(angle) * seatRadiusX).roundToInt()
            val oy = (sin(angle) * seatRadiusY).roundToInt()
            OpponentSeatChip(
                seat = seat,
                gs = gs,
                name = names.getOrElse(seat) { "S${seat + 1}" },
                mode = state.seatModes.getOrElse(seat) { SeatControlMode.AI_OPPONENT },
                str = str,
                reduceMotion = state.reduceMotion,
                modifier = Modifier
                    .offset { IntOffset(ox, oy) }
                    .widthIn(min = seatChipWidth * 0.72f, max = seatChipWidth),
            )
        }

        // Optional exposed removed cards strip at top-left
        if (gs.removedCards.isNotEmpty() && gs.ruleSet.exposeRemovedCards) {
            BasicText(
                text = "${str.outOfPlayPrefix}: ${gs.removedCards.joinToString(" ") { it.shortLabel }}",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(skin.spacing.xs)
                    .testTag("out_of_play_strip"),
            )
        }

        // Show settling completed trick (all 4 cards + winner highlight + sweep) OR active trick plays
        val activeSettling = settlingTrick
        val displayedPlays = activeSettling?.plays ?: gs.currentTrick.plays

        if (displayedPlays.isEmpty()) {
            CenterPhasePrompt(gs = gs, names = names, state = state, str = str)
        } else {
            val winningSeat = activeSettling?.winnerIndex
                ?: GameEngine.determineTrickWinner(displayedPlays).playerIndex
            val trickRadiusX = (minDimPx * 0.21f).coerceAtLeast(1f)
            val trickRadiusY = (minDimPx * 0.17f).coerceAtLeast(1f)
            val launchRadiusX = widthPx * 0.44f
            val launchRadiusY = heightPx * 0.44f

            val winnerAngle = seatAngleRad(
                seat = winningSeat,
                userSeat = userSeat,
                playerCount = playerCount,
            )
            val sweepTargetX = (cos(winnerAngle) * launchRadiusX).toFloat()
            val sweepTargetY = (sin(winnerAngle) * launchRadiusY).toFloat()
            val curSweep = if (activeSettling != null) sweepProgress.value else 0f

            displayedPlays.forEach { play ->
                key(play.card.id) {
                    val angle = seatAngleRad(
                        seat = play.playerIndex,
                        userSeat = userSeat,
                        playerCount = playerCount,
                    )
                    DirectionalTrickCard(
                        play = play,
                        playerName = names.getOrElse(play.playerIndex) { "S${play.playerIndex + 1}" },
                        isWinning = play.playerIndex == winningSeat,
                        isTrickSettling = activeSettling != null,
                        angleRad = angle,
                        landedX = (cos(angle) * trickRadiusX).toFloat(),
                        landedY = (sin(angle) * trickRadiusY).toFloat(),
                        launchX = (cos(angle) * launchRadiusX).toFloat(),
                        launchY = (sin(angle) * launchRadiusY).toFloat(),
                        sweepTargetX = sweepTargetX,
                        sweepTargetY = sweepTargetY,
                        sweepFraction = curSweep,
                        state = state,
                    )
                }
            }
        }

        // Bidding stamp pill
        AnimatedVisibility(
            visible = gs.phase == GamePhase.BIDDING && state.lastCallStampText != null,
            enter = fadeIn(tween(if (state.reduceMotion) 0 else 180)),
            exit = fadeOut(tween(if (state.reduceMotion) 0 else 120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = skin.spacing.sm),
        ) {
            state.lastCallStampText?.let { stamp ->
                SpadePillBadge(
                    text = stamp,
                    containerColor = skin.colors.surfaceRaised,
                    contentColor = skin.colors.accentPrimary,
                )
            }
        }
    }
}

private fun seatAngleRad(seat: Int, userSeat: Int, playerCount: Int): Double {
    val rel = (seat - userSeat).mod(playerCount)
    return PI / 2.0 - (2.0 * PI * rel.toDouble() / playerCount.toDouble())
}

@Composable
private fun CenterPhasePrompt(gs: GameState, names: List<String>, state: AppUiState, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val turnName = names.getOrElse(gs.currentPlayerIndex) { str.seatPrefix }
    val phasePrompt = str.digits(
        when (gs.phase) {
            GamePhase.BIDDING ->
                "$turnName ${str.toCallPrompt} (${gs.ruleSet.minCall}–${gs.ruleSet.maxCall})"
            GamePhase.PLAYING -> "$turnName ${str.leadsTrickPrompt} ${gs.currentTrick.trickNumber}"
            GamePhase.ROUND_OVER -> "${str.roundCompletePrompt} (${str.roundLabel} ${gs.roundNumber})"
            GamePhase.MATCH_OVER -> str.matchCompletePrompt
        },
    )
    val pillShape = RoundedCornerShape(skin.radii.chip)
    Box(
        modifier = Modifier
            .clip(pillShape)
            .background(skin.colors.surfaceRaised.copy(alpha = 0.88f))
            .border(skin.sizes.strokeHairline, skin.colors.borderSubtle, pillShape)
            .padding(horizontal = skin.spacing.md, vertical = skin.spacing.xs),
    ) {
        AnimatedContent(
            targetState = phasePrompt,
            transitionSpec = {
                val dur = if (state.reduceMotion) 0 else 180
                fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
            },
            label = "arena_prompt",
        ) { prompt ->
            BasicText(
                text = prompt,
                style = skin.typography.sectionTitle.copy(color = skin.colors.textPrimary),
                modifier = Modifier.testTag("arena_status_prompt"),
            )
        }
    }
}

@Composable
private fun DirectionalTrickCard(
    play: PlayedCard,
    playerName: String,
    isWinning: Boolean,
    isTrickSettling: Boolean,
    angleRad: Double,
    landedX: Float,
    landedY: Float,
    launchX: Float,
    launchY: Float,
    sweepTargetX: Float,
    sweepTargetY: Float,
    sweepFraction: Float,
    state: AppUiState,
) {
    val skin = LocalSkinTokens.current
    val horizontalBias = cos(angleRad).toFloat()
    val restingTiltDeg = horizontalBias * 5.5f
    val launchTiltDeg = horizontalBias * 18f

    val progress = remember(play.card.id) {
        Animatable(if (state.reduceMotion) 1f else 0f)
    }

    LaunchedEffect(play.card.id, state.reduceMotion) {
        if (state.reduceMotion) {
            progress.snapTo(1f)
        } else {
            launch {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }
    }

    val p = progress.value
    val baseX = launchX + (landedX - launchX) * p
    val baseY = launchY + (landedY - launchY) * p
    val curX = baseX + (sweepTargetX - baseX) * sweepFraction
    val curY = baseY + (sweepTargetY - baseY) * sweepFraction

    val curRot = (launchTiltDeg + (restingTiltDeg - launchTiltDeg) * p) * (1f - sweepFraction)
    val winBoost = when {
        isWinning && isTrickSettling -> 1.10f
        isWinning -> 1.05f
        else -> 0.96f
    }
    val landedScale = (1.14f + (winBoost - 1.14f) * p).coerceAtLeast(0.85f)
    val curScale = landedScale * (1f - 0.45f * sweepFraction)
    val curAlpha = ((p * 1.8f).coerceIn(0f, 1f)) * (1f - sweepFraction)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
        modifier = Modifier
            .graphicsLayer {
                translationX = curX
                translationY = curY
                rotationZ = curRot
                scaleX = curScale
                scaleY = curScale
                alpha = curAlpha
            },
    ) {
        PlayingCardView(
            card = play.card,
            skin = skin,
            fourColorDeck = state.fourColorDeck,
            isPlayable = true,
            isHighlightedBest = isWinning || play.card in state.highlightedStepCards,
            reduceMotion = state.reduceMotion,
            modifier = Modifier.testTag("trick_card_${play.card.code}"),
        )
        val badgeShape = RoundedCornerShape(skin.radii.chip)
        BasicText(
            text = if (isWinning) "WIN | $playerName" else playerName,
            style = skin.typography.labelSmall.copy(
                color = if (isWinning) skin.colors.onAccentPrimary else skin.colors.textPrimary,
            ),
            modifier = Modifier
                .clip(badgeShape)
                .background(
                    if (isWinning) skin.colors.accentPrimary else skin.colors.surfaceRaised.copy(alpha = 0.86f),
                )
                .padding(horizontal = skin.spacing.xs, vertical = skin.spacing.xxs),
        )
    }
}
