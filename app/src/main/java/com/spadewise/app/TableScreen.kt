package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import com.spadewise.cards.LocalSharedShimmerPhase
import com.spadewise.cards.MaterialShimmer
import com.spadewise.cards.PlayingCardView
import com.spadewise.cards.ProceduralTableSurface
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinRegistry

/**
 * Live Call Bridge table screen with procedural surface, opponent seats, trick arena,
 * mid-game seat-mode switcher, bidding bar, playable card hand, Quiz compare panel,
 * and 1-tap expandable Tutor "Why?" drawer.
 */
@Composable
fun TableScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val gs = state.gameState ?: return
    val userSeat = state.userSeatIndex.coerceIn(0, gs.ruleSet.playerCount - 1)
    val names = state.playerNames.take(gs.ruleSet.playerCount)
    val sharedShimmer = MaterialShimmer.rememberShimmerPhaseState(skin = skin, reduceMotion = state.reduceMotion)

    CompositionLocalProvider(LocalSharedShimmerPhase provides sharedShimmer) {
        Box(modifier = modifier.fillMaxSize()) {
            ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = skin.spacing.md, vertical = skin.spacing.sm),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // 1. Compact Top Controls Bar (1 tap to "Why?", mid-game seat switch, scoreboard, skin)
                TableTopBar(state = state, gs = gs, userSeat = userSeat, onIntent = onIntent)

                // 2. Opponent Seats Row + Optional Out-of-Play Removed Cards
                OpponentSeatsStrip(gs = gs, userSeat = userSeat, names = names, state = state)

                // 3. Central Trick Arena & Call-Lock Stamp
                TrickArenaSection(
                    gs = gs,
                    names = names,
                    state = state,
                    modifier = Modifier.weight(1f),
                )

                // 4. Contextual Action Strip (Quiz compare, Bidding bar, Tutor/Bot step, or Round/Match Over)
                ContextualActionStrip(
                    state = state,
                    gs = gs,
                    userSeat = userSeat,
                    onIntent = onIntent,
                )

                // 5. Compact Tutor Summary Ribbon + Player's Hand Fan
                PlayerHandSection(
                    state = state,
                    gs = gs,
                    userSeat = userSeat,
                    onIntent = onIntent,
                )
            }

            // Overlay Scoreboard
            if (state.showScoreboard) {
                ScoreboardOverlay(
                    gs = gs,
                    names = names,
                    onClose = { onIntent(AppIntent.ToggleScoreboard) },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(skin.spacing.lg),
                )
            }

            // Expandable Tutor "Why?" Sheet (1 tap from table)
            if (state.tutorDrawerExpanded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(skin.colors.scrim)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(skin.spacing.md),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    TutorInsightDrawer(
                        explanation = state.activeExplanation,
                        onClose = { onIntent(AppIntent.ToggleTutorDrawer) },
                        modifier = Modifier.fillMaxHeight(0.72f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TableTopBar(state: AppUiState, gs: GameState, userSeat: Int, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val myMode = state.seatModes.getOrElse(userSeat) { SeatControlMode.HUMAN }
    val nextMode = SeatControlMode.entries[(myMode.ordinal + 1) % SeatControlMode.entries.size]
    val nextSkinIdx = (SkinRegistry.allSkins.indexOfFirst { it.id == state.skinId } + 1) % SkinRegistry.allSkins.size

    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpadeSecondaryButton(
                text = "Setup",
                onClick = { onIntent(AppIntent.ReturnToSetup) },
                tag = "btn_back_setup",
            )
            BasicText(
                text = "Rd ${gs.roundNumber} · Tr ${gs.currentTrick.trickNumber}/${gs.ruleSet.handSize}",
                style = skin.typography.tabularValue.copy(color = skin.colors.textPrimary),
                modifier = Modifier.testTag("table_round_status"),
            )
            SpadePrimaryButton(
                text = "Why?",
                onClick = { onIntent(AppIntent.ToggleTutorDrawer) },
                reduceMotion = state.reduceMotion,
                tag = "btn_why_tutor",
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        ) {
            SpadeSecondaryButton(
                text = "My Seat: ${myMode.label}",
                onClick = { onIntent(AppIntent.UpdateSeatMode(userSeat, nextMode)) },
                highlighted = myMode == SeatControlMode.TUTOR_PLAYS,
                tag = "btn_switch_my_seat_mode",
            )
            SpadeSecondaryButton(
                text = "Scores",
                onClick = { onIntent(AppIntent.ToggleScoreboard) },
                tag = "btn_toggle_scores",
            )
            SpadeSecondaryButton(
                text = "Skin",
                onClick = { onIntent(AppIntent.SelectSkin(SkinRegistry.allSkins[nextSkinIdx].id)) },
                tag = "btn_cycle_skin",
            )
            SpadeSecondaryButton(
                text = "Glossary",
                onClick = { onIntent(AppIntent.OpenGlossary) },
                tag = "btn_table_glossary",
            )
        }
    }
}

@Composable
private fun OpponentSeatsStrip(gs: GameState, userSeat: Int, names: List<String>, state: AppUiState) {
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
private fun TrickArenaSection(gs: GameState, names: List<String>, state: AppUiState, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        ) {
            val trickPlays = gs.currentTrick.plays
            if (trickPlays.isEmpty()) {
                val turnName = names.getOrElse(gs.currentPlayerIndex) { "Seat" }
                val phasePrompt = when (gs.phase) {
                    GamePhase.BIDDING -> "$turnName to call (${gs.ruleSet.minCall}..${gs.ruleSet.maxCall})"
                    GamePhase.PLAYING -> "$turnName leads trick ${gs.currentTrick.trickNumber}"
                    GamePhase.ROUND_OVER -> "Round ${gs.roundNumber} complete"
                    GamePhase.MATCH_OVER -> "Match complete"
                }
                BasicText(
                    text = phasePrompt,
                    style = skin.typography.sectionTitle.copy(color = skin.colors.textPrimary),
                    modifier = Modifier.testTag("arena_status_prompt"),
                )
            } else {
                val winningSeat = GameEngine.determineTrickWinner(trickPlays).playerIndex
                Row(
                    horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    trickPlays.forEach { play ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
                        ) {
                            PlayingCardView(
                                card = play.card,
                                skin = skin,
                                fourColorDeck = state.fourColorDeck,
                                isHighlightedBest = play.playerIndex == winningSeat,
                                reduceMotion = state.reduceMotion,
                                cardWidth = skin.sizes.trickCardWidth,
                                cardHeight = skin.sizes.trickCardHeight,
                            )
                            BasicText(
                                text = names.getOrElse(play.playerIndex) { "S${play.playerIndex + 1}" },
                                style = skin.typography.labelSmall.copy(
                                    color = if (play.playerIndex == winningSeat) {
                                        skin.colors.accentPrimary
                                    } else {
                                        skin.colors.textSecondary
                                    },
                                ),
                            )
                        }
                    }
                }
            }

            state.lastCallStampText?.let { stamp ->
                val badgeShape = RoundedCornerShape(skin.radii.badge)
                Box(
                    modifier = Modifier
                        .clip(badgeShape)
                        .background(skin.colors.surfaceRaised)
                        .border(skin.sizes.strokeHairline, skin.colors.borderStrong, badgeShape)
                        .padding(horizontal = skin.spacing.md, vertical = skin.spacing.xs),
                ) {
                    BasicText(
                        text = stamp,
                        style = skin.typography.labelSmall.copy(color = skin.colors.accentPrimary),
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextualActionStrip(state: AppUiState, gs: GameState, userSeat: Int, onIntent: (AppIntent) -> Unit) {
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
private fun PlayerHandSection(state: AppUiState, gs: GameState, userSeat: Int, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val myHand = gs.hands[userSeat]
    val myCallText = gs.calls[userSeat]?.toString() ?: "—"
    val legalMoves = if (gs.phase == GamePhase.PLAYING && gs.currentPlayerIndex == userSeat) {
        GameEngine.legalMoves(gs, userSeat).toSet()
    } else {
        emptySet()
    }
    val bestCard = GameSessionController.recommendedCardOrNull(state)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = skin.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val statusLine = "${state.playerNames[userSeat]} · Call $myCallText · " +
                "Won ${gs.tricksWon[userSeat]} · Score ${gs.cumulativeScores[userSeat]}"
            BasicText(
                text = statusLine,
                style = skin.typography.tabularValue.copy(color = skin.colors.textPrimary),
            )
        }

        state.activeExplanation?.let { exp ->
            BasicText(
                text = exp.compactSummary,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                maxLines = 1,
            )
        }

        LazyRow(
            modifier = Modifier
                .testTag("player_hand_row")
                .fillMaxWidth()
                .padding(vertical = skin.spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        ) {
            items(items = myHand, key = { it.id }) { card ->
                val playable = card in legalMoves
                PlayingCardView(
                    card = card,
                    skin = skin,
                    fourColorDeck = state.fourColorDeck,
                    isPlayable = playable || gs.phase == GamePhase.BIDDING,
                    isSelected = state.selectedCard == card,
                    isHighlightedBest = bestCard == card && playable,
                    reduceMotion = state.reduceMotion,
                    onClick = if (playable) {
                        { onIntent(AppIntent.TapHandCard(card)) }
                    } else {
                        null
                    },
                    modifier = Modifier.testTag("hand_card_${card.code}"),
                )
            }
        }
    }
}

@Composable
private fun ScoreboardOverlay(gs: GameState, names: List<String>, onClose: () -> Unit, modifier: Modifier = Modifier) {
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
