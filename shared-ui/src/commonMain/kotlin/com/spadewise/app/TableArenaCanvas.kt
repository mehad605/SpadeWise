package com.spadewise.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import com.spadewise.cards.PlayingCardView
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.PlayedCard
import com.spadewise.skins.LocalSkinTokens
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Spatial Call Bridge card table arena.
 *
 * Places opponent seat badges around the felt perimeter (Right, Top, Left for 4 players;
 * evenly distributed around the oval for 2–6 players) and animates every played card flying
 * onto the center felt directly from its player's side of the table.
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

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val minDimPx = minOf(widthPx, heightPx).coerceAtLeast(1f)

        // Subtle felt table oval framing the trick area
        Canvas(modifier = Modifier.fillMaxSize()) {
            val insetX = size.width * 0.08f
            val insetY = size.height * 0.10f
            val ovalSize = Size(
                width = (size.width - insetX * 2f).coerceAtLeast(1f),
                height = (size.height - insetY * 2f).coerceAtLeast(1f),
            )
            drawOval(
                color = skin.colors.surfaceInset.copy(alpha = 0.22f),
                topLeft = Offset(insetX, insetY),
                size = ovalSize,
            )
            drawOval(
                color = skin.colors.borderSubtle.copy(alpha = 0.45f),
                topLeft = Offset(insetX, insetY),
                size = ovalSize,
                style = Stroke(width = skin.sizes.strokeHairline.toPx()),
            )
        }

        // Opponent seats positioned around the table rim
        val seatRadiusX = widthPx * 0.37f
        val seatRadiusY = heightPx * 0.39f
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
                    .widthIn(max = maxWidth * 0.34f),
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

        // Center trick cards flying in from each player's seat direction
        val trickPlays = gs.currentTrick.plays
        if (trickPlays.isEmpty()) {
            CenterPhasePrompt(gs = gs, names = names, state = state, str = str)
        } else {
            val winningSeat = GameEngine.determineTrickWinner(trickPlays).playerIndex
            val trickRadiusX = (minDimPx * 0.21f).coerceAtLeast(1f)
            val trickRadiusY = (minDimPx * 0.17f).coerceAtLeast(1f)
            val launchRadiusX = widthPx * 0.46f
            val launchRadiusY = heightPx * 0.46f

            trickPlays.forEach { play ->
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
                        angleRad = angle,
                        landedX = (cos(angle) * trickRadiusX).toFloat(),
                        landedY = (sin(angle) * trickRadiusY).toFloat(),
                        launchX = (cos(angle) * launchRadiusX).toFloat(),
                        launchY = (sin(angle) * launchRadiusY).toFloat(),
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

/**
 * Polar angle in screen coordinates (0 = Right, +PI/2 = Bottom, PI = Left, -PI/2 = Top).
 * Anchors [userSeat] at the bottom (+PI/2) and places subsequent seats counter-clockwise
 * around the table: Right -> Top -> Left for 4 players.
 */
private fun seatAngleRad(seat: Int, userSeat: Int, playerCount: Int): Double {
    val rel = (seat - userSeat).mod(playerCount)
    return PI / 2.0 - (2.0 * PI * rel.toDouble() / playerCount.toDouble())
}

@Composable
private fun CenterPhasePrompt(
    gs: GameState,
    names: List<String>,
    state: AppUiState,
    str: UiStrings,
) {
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
    angleRad: Double,
    landedX: Float,
    landedY: Float,
    launchX: Float,
    launchY: Float,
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
    val curX = launchX + (landedX - launchX) * p
    val curY = launchY + (landedY - launchY) * p
    val curRot = launchTiltDeg + (restingTiltDeg - launchTiltDeg) * p
    val winBoost = if (isWinning) 1.05f else 0.96f
    val curScale = (1.14f + (winBoost - 1.14f) * p).coerceAtLeast(0.85f)
    val curAlpha = (p * 1.8f).coerceIn(0f, 1f)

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
            isHighlightedBest = isWinning,
            reduceMotion = state.reduceMotion,
            modifier = Modifier.testTag("trick_card_${play.card.code}"),
        )
        val badgeShape = RoundedCornerShape(skin.radii.chip)
        BasicText(
            text = if (isWinning) "★ $playerName" else playerName,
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
