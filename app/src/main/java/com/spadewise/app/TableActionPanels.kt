package com.spadewise.app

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.skins.LocalSkinTokens

@Composable
internal fun OpponentSeatsStrip(gs: GameState, userSeat: Int, names: List<String>, state: AppUiState) {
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
                    modifier = if (opponents.size <= 3) Modifier.weight(1f) else Modifier,
                )
            }
        }

        if (gs.removedCards.isNotEmpty() && gs.ruleSet.exposeRemovedCards) {
            BasicText(
                text = "Out of play: ${gs.removedCards.joinToString(" ") { it.shortLabel }}",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier.testTag("out_of_play_strip"),
            )
        }
    }
}

@Composable
private fun OpponentSeatChip(
    seat: Int,
    gs: GameState,
    name: String,
    mode: SeatControlMode,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val isTurn = gs.currentPlayerIndex == seat &&
        (gs.phase == GamePhase.BIDDING || gs.phase == GamePhase.PLAYING)
    val shape = RoundedCornerShape(skin.radii.chip)
    val callText = gs.calls[seat]?.toString() ?: "—"
    val roleTag = when (mode) {
        SeatControlMode.AI_OPPONENT -> ""
        SeatControlMode.TUTOR_PLAYS -> " · Tutor"
        SeatControlMode.HUMAN -> " · You"
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (isTurn) skin.colors.accentMuted else skin.colors.surfaceRaised)
            .border(
                width = if (isTurn) skin.sizes.strokeMedium else skin.sizes.strokeHairline,
                color = if (isTurn) skin.colors.accentPrimary else skin.colors.borderSubtle,
                shape = shape,
            )
            .padding(horizontal = skin.spacing.sm, vertical = skin.spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "$name$roleTag",
            style = skin.typography.labelSmall.copy(
                color = if (isTurn) skin.colors.accentPrimary else skin.colors.textPrimary,
            ),
            maxLines = 1,
        )
        BasicText(
            text = "C$callText · W${gs.tricksWon[seat]} · ${gs.hands[seat].size}",
            style = skin.typography.tabularValue.copy(color = skin.colors.textSecondary),
            maxLines = 1,
        )
    }
}

@Composable
internal fun ContextualActionStrip(state: AppUiState, gs: GameState, userSeat: Int, onIntent: (AppIntent) -> Unit) {
    val activeMode = state.seatModes.getOrElse(gs.currentPlayerIndex) { SeatControlMode.AI_OPPONENT }
    state.quizComparison?.let { quiz ->
        QuizComparePanel(quiz = quiz, onIntent = onIntent)
        return
    }
    when (gs.phase) {
        GamePhase.BIDDING -> BiddingActionStrip(state, gs, activeMode, onIntent)
        GamePhase.PLAYING -> {
            if (activeMode != SeatControlMode.HUMAN) {
                SpadePrimaryButton(
                    text = if (activeMode == SeatControlMode.TUTOR_PLAYS) "Let Tutor Play" else "Advance Bot Play",
                    onClick = { onIntent(AppIntent.StepBotOrTutor) },
                    tag = "btn_step_turn",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        GamePhase.ROUND_OVER -> RoundOverActionStrip(gs, userSeat, onIntent)
        GamePhase.MATCH_OVER -> MatchOverActionStrip(onIntent)
    }
}

@Composable
private fun QuizComparePanel(quiz: QuizComparison, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    SpadePanel(modifier = Modifier.testTag("quiz_compare_panel")) {
        BasicText(
            text = if (quiz.matchedTutor) {
                "Matched Tutor choice (0.00 EV loss)"
            } else {
                "Tutor preferred ${formatShortAction(quiz.tutorAction)} (EV loss ${quiz.evLoss})"
            },
            style = skin.typography.sectionTitle.copy(
                color = if (quiz.matchedTutor) skin.colors.statusSuccess else skin.colors.statusWarning,
            ),
        )
        BasicText(
            text = quiz.explanation.compactSummary,
            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm)) {
            SpadePrimaryButton(
                text = "Confirm my move",
                onClick = { onIntent(AppIntent.ConfirmQuizPlay) },
                tag = "btn_confirm_quiz",
            )
            SpadeSecondaryButton(
                text = "Why?",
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
    onIntent: (AppIntent) -> Unit,
) {
    val skin = LocalSkinTokens.current
    if (activeMode != SeatControlMode.HUMAN) {
        SpadePrimaryButton(
            text = if (activeMode == SeatControlMode.TUTOR_PLAYS) "Let Tutor Call" else "Advance Bot Call",
            onClick = { onIntent(AppIntent.StepBotOrTutor) },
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
            text = if (recCall != null) "Choose your call (Tutor suggests $recCall)" else "Choose your call",
            style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        ) {
            for (c in GameEngine.legalCalls(gs)) {
                SpadeChoiceChip(
                    label = if (c == recCall) "$c ★" else c.toString(),
                    isSelected = c == recCall,
                    onClick = { onIntent(AppIntent.SubmitCall(c)) },
                    tag = "bid_call_$c",
                )
            }
        }
    }
}

@Composable
private fun RoundOverActionStrip(gs: GameState, userSeat: Int, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val summary = gs.roundHistory.lastOrNull()
    val myDelta = summary?.roundScores?.getOrElse(userSeat) { 0.0 } ?: 0.0
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpadeSecondaryButton(
            text = "Review ($myDelta pts)",
            onClick = { onIntent(AppIntent.OpenReview) },
            tag = "btn_open_review",
            modifier = Modifier.weight(1f),
        )
        SpadePrimaryButton(
            text = "Next Round",
            onClick = { onIntent(AppIntent.StartNextRound) },
            tag = "btn_next_round",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MatchOverActionStrip(onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
    ) {
        SpadePrimaryButton(
            text = "Post-Game Review",
            onClick = { onIntent(AppIntent.OpenReview) },
            tag = "btn_open_review",
            modifier = Modifier.weight(1f),
        )
        SpadeSecondaryButton(
            text = "New Match",
            onClick = { onIntent(AppIntent.ReturnToSetup) },
            tag = "btn_new_match",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun ScoreboardOverlay(
    gs: GameState,
    names: List<String>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    SpadePanel(modifier = modifier.testTag("scoreboard_overlay")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText("Scoreboard", style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary))
            SpadeSecondaryButton("Close", onClick = onClose, tag = "btn_close_scores")
        }
        SpadeDivider()
        for (seat in 0 until gs.ruleSet.playerCount) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText(names[seat], style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary))
                val scoreRow = "Call ${gs.calls[seat] ?: "—"} · " +
                    "Tricks ${gs.tricksWon[seat]} · Total ${gs.cumulativeScores[seat]}"
                BasicText(
                    text = scoreRow,
                    style = skin.typography.tabularValue.copy(color = skin.colors.accentPrimary),
                )
            }
        }
    }
}

private fun formatShortAction(action: GameAction): String = when (action) {
    is GameAction.PlaceCall -> "Call ${action.call}"
    is GameAction.PlayCard -> action.card.shortLabel
    GameAction.StartNextRound -> "Next Round"
}
