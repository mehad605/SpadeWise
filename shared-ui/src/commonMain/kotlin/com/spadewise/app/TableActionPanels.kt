package com.spadewise.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.spadewise.cards.PlayingCardView
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.PlayedCard
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens

@Composable
internal fun OpponentSeatsStrip(gs: GameState, userSeat: Int, names: List<String>, state: AppUiState, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val opponents = (0 until gs.ruleSet.playerCount).filter { it != userSeat }
    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
        val rowModifier = if (opponents.size <= 3) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        }
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        ) {
            opponents.forEach { seat ->
                OpponentSeatChip(
                    seat = seat,
                    gs = gs,
                    name = names[seat],
                    mode = state.seatModes.getOrElse(seat) { SeatControlMode.AI_OPPONENT },
                    str = str,
                    reduceMotion = state.reduceMotion,
                    modifier = if (opponents.size <= 3) Modifier.weight(1f) else Modifier,
                )
            }
        }

        if (gs.removedCards.isNotEmpty() && gs.ruleSet.exposeRemovedCards) {
            BasicText(
                text = "${str.outOfPlayPrefix}: ${gs.removedCards.joinToString(" ") { it.shortLabel }}",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier.testTag("out_of_play_strip"),
            )
        }
    }
}

@Composable
internal fun OpponentSeatChip(
    seat: Int,
    gs: GameState,
    name: String,
    mode: SeatControlMode,
    str: UiStrings,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val isTurn = gs.currentPlayerIndex == seat &&
        (gs.phase == GamePhase.BIDDING || gs.phase == GamePhase.PLAYING)
    val shape = RoundedCornerShape(skin.radii.chip)
    val callVal = gs.calls[seat]
    val won = gs.tricksWon[seat]
    val roleTag = when (mode) {
        SeatControlMode.AI_OPPONENT -> ""
        SeatControlMode.TUTOR_PLAYS -> " · ${str.roleTutor}"
        SeatControlMode.HUMAN -> " · ${str.roleHuman}"
    }
    val bg by animateColorAsState(
        targetValue = if (isTurn) skin.colors.accentMuted else skin.colors.surfaceRaised,
        animationSpec = tween(if (reduceMotion) 0 else 180),
        label = "seat_bg",
    )
    val borderCol by animateColorAsState(
        targetValue = if (isTurn) skin.colors.accentPrimary else skin.colors.borderSubtle,
        animationSpec = tween(if (reduceMotion) 0 else 180),
        label = "seat_border",
    )
    val progress = if (callVal != null && callVal > 0) (won.toFloat() / callVal.toFloat()).coerceIn(0f, 1f) else 0f
    val barColor = if (callVal != null && won >= callVal) skin.colors.statusSuccess else skin.colors.accentPrimary

    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(
                width = if (isTurn) skin.sizes.strokeMedium else skin.sizes.strokeHairline,
                color = borderCol,
                shape = shape,
            )
            .padding(horizontal = skin.spacing.sm, vertical = skin.spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
    ) {
        BasicText(
            text = "$name$roleTag",
            style = skin.typography.labelSmall.copy(
                color = if (isTurn) skin.colors.accentPrimary else skin.colors.textPrimary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = if (callVal != null) str.digits("$won / $callVal") else "${str.callWord} ${str.waitingBid}",
            style = skin.typography.tabularValue.copy(color = skin.colors.textSecondary),
            maxLines = 1,
        )
        SpadeProgressBar(
            fraction = progress,
            fillColor = barColor,
            reduceMotion = reduceMotion,
        )
    }
}

@Composable
internal fun ContextualActionStrip(
    state: AppUiState,
    gs: GameState,
    userSeat: Int,
    str: UiStrings,
    onIntent: (AppIntent) -> Unit,
) {
    val activeMode = state.seatModes.getOrElse(gs.currentPlayerIndex) { SeatControlMode.AI_OPPONENT }
    state.quizComparison?.let { quiz ->
        QuizComparePanel(quiz = quiz, str = str, locale = state.locale, onIntent = onIntent)
        return
    }
    when (gs.phase) {
        GamePhase.BIDDING -> BiddingActionStrip(state, gs, activeMode, str, onIntent)
        GamePhase.PLAYING -> {
            if (activeMode != SeatControlMode.HUMAN) {
                SpadePrimaryButton(
                    text = if (activeMode == SeatControlMode.TUTOR_PLAYS) str.letTutorPlay else str.advanceBotPlay,
                    onClick = { onIntent(AppIntent.StepBotOrTutor) },
                    reduceMotion = state.reduceMotion,
                    tag = "btn_step_turn",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        GamePhase.ROUND_OVER -> RoundOverActionStrip(gs, userSeat, str, state.reduceMotion, onIntent)
        GamePhase.MATCH_OVER -> MatchOverActionStrip(str, state.reduceMotion, onIntent)
    }
}

@Composable
private fun QuizComparePanel(
    quiz: QuizComparison,
    str: UiStrings,
    locale: ExplanationLocale,
    onIntent: (AppIntent) -> Unit,
) {
    val skin = LocalSkinTokens.current
    SpadePanel(modifier = Modifier.testTag("quiz_compare_panel")) {
        BasicText(
            text = if (quiz.matchedTutor) {
                str.quizMatched
            } else {
                "${str.quizPreferred} ${formatShortAction(quiz.tutorAction, locale)} (-${quiz.evLoss})"
            },
            style = skin.typography.sectionTitle.copy(
                color = if (quiz.matchedTutor) skin.colors.statusSuccess else skin.colors.statusWarning,
            ),
        )
        BasicText(
            text = quiz.explanation.simpleReason,
            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm)) {
            SpadePrimaryButton(
                text = str.confirmMoveBtn,
                onClick = { onIntent(AppIntent.ConfirmQuizPlay) },
                tag = "btn_confirm_quiz",
            )
            SpadeSecondaryButton(
                text = str.whyBtn,
                onClick = { onIntent(AppIntent.ToggleTutorDrawer) },
                tag = "btn_quiz_why",
            )
        }
    }
}

@Composable
private fun BiddingActionStrip(
    state: AppUiState,
    gs: GameState,
    activeMode: SeatControlMode,
    str: UiStrings,
    onIntent: (AppIntent) -> Unit,
) {
    val skin = LocalSkinTokens.current
    if (activeMode != SeatControlMode.HUMAN) {
        SpadePrimaryButton(
            text = if (activeMode == SeatControlMode.TUTOR_PLAYS) str.letTutorCall else str.advanceBotCall,
            onClick = { onIntent(AppIntent.StepBotOrTutor) },
            reduceMotion = state.reduceMotion,
            tag = "btn_step_turn",
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    val recCall = GameSessionController.recommendedCallOrNull(state)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        BasicText(
            text = if (recCall != null) {
                str.digits("${str.chooseCallPrompt} (${str.tutorSuggestsPrefix}: $recCall ★)")
            } else {
                str.chooseCallPrompt
            },
            style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
        )
        SpadeScrollableChipRow {
            for (c in GameEngine.legalCalls(gs)) {
                SpadeChoiceChip(
                    label = str.digits(if (c == recCall) "$c ★" else c.toString()),
                    isSelected = c == recCall,
                    onClick = { onIntent(AppIntent.SubmitCall(c)) },
                    tag = "bid_call_$c",
                )
            }
        }
    }
}

@Composable
private fun RoundOverActionStrip(
    gs: GameState,
    userSeat: Int,
    str: UiStrings,
    reduceMotion: Boolean,
    onIntent: (AppIntent) -> Unit,
) {
    val skin = LocalSkinTokens.current
    val summary = gs.roundHistory.lastOrNull()
    val myDelta = summary?.roundScores?.getOrElse(userSeat) { 0.0 } ?: 0.0
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpadeSecondaryButton(
            text = "${str.reviewBtn} ($myDelta)",
            onClick = { onIntent(AppIntent.OpenReview) },
            tag = "btn_open_review",
            modifier = Modifier.weight(1f),
        )
        SpadePrimaryButton(
            text = str.nextRoundBtn,
            onClick = { onIntent(AppIntent.StartNextRound) },
            reduceMotion = reduceMotion,
            tag = "btn_next_round",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MatchOverActionStrip(str: UiStrings, reduceMotion: Boolean, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
    ) {
        SpadePrimaryButton(
            text = str.postGameReviewTitle,
            onClick = { onIntent(AppIntent.OpenReview) },
            reduceMotion = reduceMotion,
            tag = "btn_open_review",
            modifier = Modifier.weight(1f),
        )
        SpadeSecondaryButton(
            text = str.newMatchBtn,
            onClick = { onIntent(AppIntent.ReturnToSetup) },
            tag = "btn_new_match",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun AnimatedTrickCard(play: PlayedCard, playerName: String, isWinning: Boolean, state: AppUiState) {
    val skin = LocalSkinTokens.current
    var appeared by remember { mutableStateOf(state.reduceMotion) }
    LaunchedEffect(Unit) { appeared = true }
    val scale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.84f,
        animationSpec = if (state.reduceMotion) {
            tween(0)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "trick_card_entry",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        PlayingCardView(
            card = play.card,
            skin = skin,
            fourColorDeck = state.fourColorDeck,
            isHighlightedBest = isWinning,
            reduceMotion = state.reduceMotion,
            cardWidth = skin.sizes.trickCardWidth,
            cardHeight = skin.sizes.trickCardHeight,
        )
        BasicText(
            text = playerName,
            style = skin.typography.labelSmall.copy(
                color = if (isWinning) skin.colors.accentPrimary else skin.colors.textSecondary,
            ),
            maxLines = 1,
        )
    }
}

private fun formatShortAction(action: GameAction, locale: ExplanationLocale): String = when (action) {
    is GameAction.PlaceCall -> if (locale == ExplanationLocale.BN) "${action.call} কল" else "Call ${action.call}"
    is GameAction.PlayCard -> action.card.shortLabel
    GameAction.StartNextRound -> if (locale == ExplanationLocale.BN) "পরের রাউন্ড" else "Next Round"
}
