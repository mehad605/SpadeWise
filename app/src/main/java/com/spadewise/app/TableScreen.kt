package com.spadewise.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.spadewise.cards.LocalSharedShimmerPhase
import com.spadewise.cards.MaterialShimmer
import com.spadewise.cards.PlayingCardView
import com.spadewise.cards.ProceduralTableSurface
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens

/**
 * Calm, decluttered Call Bridge table screen with animated trick play, human-readable seats,
 * tappable Coach tips, 1-tap Why? drawer, and live skin/language options sheet.
 */
@Composable
fun TableScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val gs = state.gameState ?: return
    val str = UiStringsCatalog.forLocale(state.locale)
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
                TableTopBar(state = state, gs = gs, str = str, userSeat = userSeat, onIntent = onIntent)
                OpponentSeatsStrip(gs = gs, userSeat = userSeat, names = names, state = state, str = str)
                TrickArenaSection(
                    gs = gs,
                    names = names,
                    state = state,
                    str = str,
                    modifier = Modifier.weight(1f),
                )
                ContextualActionStrip(state = state, gs = gs, userSeat = userSeat, str = str, onIntent = onIntent)
                PlayerHandSection(state = state, gs = gs, userSeat = userSeat, str = str, onIntent = onIntent)
            }

            TableOverlaysHost(state = state, gs = gs, names = names, str = str, onIntent = onIntent)
        }
    }
}

@Composable
private fun TableTopBar(
    state: AppUiState,
    gs: GameState,
    str: UiStrings,
    userSeat: Int,
    onIntent: (AppIntent) -> Unit,
) {
    val skin = LocalSkinTokens.current
    val myMode = state.seatModes.getOrElse(userSeat) { SeatControlMode.HUMAN }
    val nextMode = SeatControlMode.entries[(myMode.ordinal + 1) % SeatControlMode.entries.size]
    val nextLocale = if (state.locale == ExplanationLocale.BN) ExplanationLocale.EN else ExplanationLocale.BN

    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpadeSecondaryButton(
                text = "‹ ${str.setupBtn}",
                onClick = { onIntent(AppIntent.ReturnToSetup) },
                tag = "btn_back_setup",
            )
            BasicText(
                text = str.digits(
                    "${str.roundLabel} ${gs.roundNumber} · " +
                        "${str.trickLabel} ${gs.currentTrick.trickNumber}/${gs.ruleSet.handSize}",
                ),
                style = skin.typography.tabularValue.copy(color = skin.colors.textPrimary),
                maxLines = 1,
                modifier = Modifier.testTag("table_round_status"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
                SpadePrimaryButton(
                    text = str.whyBtn,
                    onClick = { onIntent(AppIntent.ToggleTutorDrawer) },
                    reduceMotion = state.reduceMotion,
                    tag = "btn_why_tutor",
                )
                SpadeSecondaryButton(
                    text = "⋯",
                    onClick = { onIntent(AppIntent.ToggleTableMenu) },
                    highlighted = state.showTableMenu,
                    tag = "btn_table_menu",
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
                SpadeSecondaryButton(
                    text = "${str.myControlPrefix}: ${str.roleLabel(myMode)}",
                    onClick = { onIntent(AppIntent.UpdateSeatMode(userSeat, nextMode)) },
                    highlighted = myMode == SeatControlMode.TUTOR_PLAYS,
                    tag = "btn_switch_my_seat_mode",
                )
                SpadeSecondaryButton(
                    text = str.scoresBtn,
                    onClick = { onIntent(AppIntent.ToggleScoreboard) },
                    highlighted = state.showScoreboard,
                    tag = "btn_toggle_scores",
                )
            }
            SpadeSecondaryButton(
                text = if (state.locale == ExplanationLocale.BN) "EN" else "বাংলা",
                onClick = { onIntent(AppIntent.SetLocale(nextLocale)) },
                tag = "btn_table_lang_toggle",
            )
        }
    }
}

@Composable
private fun TrickArenaSection(
    gs: GameState,
    names: List<String>,
    state: AppUiState,
    str: UiStrings,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        ) {
            val trickPlays = gs.currentTrick.plays
            if (trickPlays.isEmpty()) {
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
            } else {
                val winningSeat = GameEngine.determineTrickWinner(trickPlays).playerIndex
                Row(
                    horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    trickPlays.forEach { play ->
                        key(play.card.id) {
                            AnimatedTrickCard(
                                play = play,
                                playerName = names.getOrElse(play.playerIndex) { "S${play.playerIndex + 1}" },
                                isWinning = play.playerIndex == winningSeat,
                                state = state,
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = gs.phase == GamePhase.BIDDING && state.lastCallStampText != null,
                enter = fadeIn(tween(if (state.reduceMotion) 0 else 180)),
                exit = fadeOut(tween(if (state.reduceMotion) 0 else 120)),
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
}

@Composable
private fun PlayerHandSection(
    state: AppUiState,
    gs: GameState,
    userSeat: Int,
    str: UiStrings,
    onIntent: (AppIntent) -> Unit,
) {
    val skin = LocalSkinTokens.current
    val myHand = gs.hands[userSeat]
    val myCallText = gs.calls[userSeat]?.toString() ?: str.waitingBid
    val isUserTurn = gs.currentPlayerIndex == userSeat &&
        (gs.phase == GamePhase.BIDDING || gs.phase == GamePhase.PLAYING)
    val legalMoves = if (gs.phase == GamePhase.PLAYING && gs.currentPlayerIndex == userSeat) {
        GameEngine.legalMoves(gs, userSeat).toSet()
    } else {
        emptySet()
    }
    val bestCard = GameSessionController.recommendedCardOrNull(state)
    val showCoachTip = isUserTurn &&
        state.activeExplanation != null &&
        !(state.learningMode == LearningMode.QUIZ && state.quizComparison == null)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = skin.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        val statusLine = str.digits(
            "${state.playerNames[userSeat]} · ${str.callWord} $myCallText · " +
                "${str.wonWord} ${gs.tricksWon[userSeat]} · ${str.scoreWord} ${gs.cumulativeScores[userSeat]}",
        )
        BasicText(
            text = statusLine,
            style = skin.typography.tabularValue.copy(color = skin.colors.textPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (showCoachTip) {
            state.activeExplanation?.let { exp ->
                val tipShape = RoundedCornerShape(skin.radii.chip)
                Row(
                    modifier = Modifier
                        .testTag("btn_coach_tip_why")
                        .fillMaxWidth()
                        .clip(tipShape)
                        .background(skin.colors.surfaceRaised)
                        .border(skin.sizes.strokeHairline, skin.colors.borderSubtle, tipShape)
                        .clickable { onIntent(AppIntent.ToggleTutorDrawer) }
                        .padding(horizontal = skin.spacing.md, vertical = skin.spacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = str.digits(exp.compactSummary),
                        style = skin.typography.labelSmall.copy(color = skin.colors.textPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = skin.spacing.sm),
                    )
                    BasicText(
                        text = str.tapForWhyHint,
                        style = skin.typography.labelSmall.copy(color = skin.colors.accentPrimary),
                        maxLines = 1,
                    )
                }
            }
        }

        LazyRow(
            modifier = Modifier
                .testTag("player_hand_row")
                .fillMaxWidth()
                .padding(top = skin.spacing.sm, bottom = skin.spacing.xs),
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
