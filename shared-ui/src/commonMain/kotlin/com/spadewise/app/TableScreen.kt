package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import com.spadewise.cards.LocalSharedShimmerPhase
import com.spadewise.cards.MaterialShimmer
import com.spadewise.cards.PlayingCardView
import com.spadewise.cards.ProceduralTableSurface
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.RuleChangeTiming
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.CoachPanelPlacement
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
    var wideCoachOpen by rememberSaveable { mutableStateOf(true) }

    CompositionLocalProvider(LocalSharedShimmerPhase provides sharedShimmer) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val isWideLayout = maxWidth >= skin.sizes.wideLayoutBreakpoint
            val hasBlockingOverlay = state.showScoreboard ||
                state.showTableMenu ||
                (!isWideLayout && state.tutorDrawerExpanded) ||
                state.showCheatCard ||
                state.showMidGameRulesEditor ||
                state.pendingDeckAction != null ||
                state.isDealingAnimationActive
            val focusModifier = if (hasBlockingOverlay) {
                Modifier
                    .focusProperties { canFocus = false }
                    .clearAndSetSemantics {}
            } else {
                Modifier
            }
            val contentModifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = skin.spacing.md, vertical = skin.spacing.sm)
                .then(focusModifier)

            if (isWideLayout) {
                val leftSide = skin.coachPanelPlacement == CoachPanelPlacement.LEFT_SIDECAR
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(skin.colors.surfaceBase)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = skin.spacing.md, vertical = skin.spacing.sm)
                        .then(focusModifier),
                    horizontalArrangement = Arrangement.spacedBy(skin.spacing.md),
                ) {
                    if (leftSide && wideCoachOpen) {
                        WideCoachSidePanel(
                            state = state,
                            str = str,
                            onIntent = onIntent,
                            onCollapse = { wideCoachOpen = false },
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)
                        TablePrimaryColumn(
                            state = state,
                            gs = gs,
                            userSeat = userSeat,
                            names = names,
                            str = str,
                            isWideLayout = true,
                            wideCoachOpen = wideCoachOpen,
                            onToggleCoach = { wideCoachOpen = !wideCoachOpen },
                            onOpenCoach = { wideCoachOpen = true },
                            onIntent = onIntent,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (!leftSide && wideCoachOpen) {
                        WideCoachSidePanel(
                            state = state,
                            str = str,
                            onIntent = onIntent,
                            onCollapse = { wideCoachOpen = false },
                        )
                    }
                }
            } else {
                ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)
                TablePrimaryColumn(
                    state = state,
                    gs = gs,
                    userSeat = userSeat,
                    names = names,
                    str = str,
                    isWideLayout = false,
                    wideCoachOpen = wideCoachOpen,
                    onToggleCoach = { onIntent(AppIntent.ToggleTutorDrawer) },
                    onOpenCoach = { onIntent(AppIntent.ToggleTutorDrawer) },
                    onIntent = onIntent,
                    modifier = contentModifier,
                )
            }

            TableOverlaysHost(
                state = state,
                gs = gs,
                names = names,
                str = str,
                onIntent = onIntent,
                showModalTutorDrawer = !isWideLayout && state.tutorDrawerExpanded,
            )
        }
    }
}

@Composable
private fun TablePrimaryColumn(
    state: AppUiState,
    gs: GameState,
    userSeat: Int,
    names: List<String>,
    str: UiStrings,
    isWideLayout: Boolean,
    wideCoachOpen: Boolean,
    onToggleCoach: () -> Unit,
    onOpenCoach: () -> Unit,
    onIntent: (AppIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        TableTopBar(
            state = state,
            gs = gs,
            str = str,
            userSeat = userSeat,
            isWideLayout = isWideLayout,
            wideCoachOpen = wideCoachOpen,
            onToggleCoach = onToggleCoach,
            onIntent = onIntent,
        )
        RuleStatusBanners(state = state, gs = gs, str = str, onIntent = onIntent)
        SpatialTableArena(
            gs = gs,
            userSeat = userSeat,
            names = names,
            state = state,
            str = str,
            modifier = Modifier.weight(1f),
        )
        ContextualActionStrip(state = state, gs = gs, userSeat = userSeat, str = str, onIntent = onIntent)
        PlayerHandSection(
            state = state,
            gs = gs,
            userSeat = userSeat,
            str = str,
            onOpenCoach = onOpenCoach,
            onIntent = onIntent,
        )
    }
}

@Composable
private fun RuleStatusBanners(state: AppUiState, gs: GameState, str: UiStrings, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val banner = state.ruleChangeBanner
    val hasPending = gs.pendingNextTrickRules != null || gs.pendingNextRoundRules != null
    if (banner == null && !hasPending) return
    val shape = RoundedCornerShape(skin.radii.chip)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = skin.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
    ) {
        if (banner != null) {
            val timingTag = when (banner.diffs.firstOrNull()?.timing) {
                RuleChangeTiming.NEXT_TRICK -> "NEXT TRICK"
                RuleChangeTiming.NEXT_ROUND -> "NEXT ROUND"
                else -> "IMMEDIATE"
            }
            Row(
                modifier = Modifier
                    .testTag("rule_change_banner")
                    .fillMaxWidth()
                    .clip(shape)
                    .background(skin.colors.surfaceRaised)
                    .border(skin.sizes.strokeHairline, skin.colors.accentPrimary, shape)
                    .padding(horizontal = skin.spacing.sm, vertical = skin.spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BilingualText(
                        text = "${str.rulesChangedTitle} ($timingTag)" +
                            if (banner.adviceChanged) " | ${str.adviceUpdatedBadge}" else "",
                        style = skin.typography.labelMedium.copy(color = skin.colors.accentPrimary),
                    )
                    BilingualText(
                        text = str.digits(banner.explanation.headline),
                        style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SpadeSecondaryButton(
                    text = str.closeBtn,
                    onClick = { onIntent(AppIntent.DismissRuleChangeBanner) },
                    tag = "btn_dismiss_rule_banner",
                )
            }
        }
        if (hasPending) {
            val timingLabel = if (gs.pendingNextRoundRules != null) "NEXT ROUND" else "NEXT TRICK"
            SpadePillBadge(
                text = "${str.pendingRulesNotice}: $timingLabel",
                containerColor = skin.colors.surfaceRaised,
                contentColor = skin.colors.statusWarning,
            )
        }
    }
}

@Composable
private fun TableTopBar(
    state: AppUiState,
    gs: GameState,
    str: UiStrings,
    userSeat: Int,
    isWideLayout: Boolean,
    wideCoachOpen: Boolean,
    onToggleCoach: () -> Unit,
    onIntent: (AppIntent) -> Unit,
) {
    val skin = LocalSkinTokens.current
    val myMode = state.seatModes.getOrElse(userSeat) { SeatControlMode.HUMAN }
    val nextMode = SeatControlMode.entries[(myMode.ordinal + 1) % SeatControlMode.entries.size]
    val nextLocale = if (state.locale == ExplanationLocale.BN) ExplanationLocale.EN else ExplanationLocale.BN
    val coachBtnText = when {
        !isWideLayout -> str.whyBtn
        wideCoachOpen -> str.hideCoachBtn
        else -> str.showCoachBtn
    }

    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpadeSecondaryButton(
                text = "< ${str.setupBtn}",
                onClick = { onIntent(AppIntent.ReturnToSetup) },
                tag = "btn_back_setup",
            )
            BilingualText(
                text = str.digits(
                    "${str.roundLabel} ${gs.roundNumber} | " +
                        "${str.trickLabel} ${gs.currentTrick.trickNumber}/${gs.ruleSet.handSize}",
                ),
                style = skin.typography.tabularValue.copy(color = skin.colors.textPrimary),
                maxLines = 1,
                modifier = Modifier.testTag("table_round_status"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
                if (!(isWideLayout && wideCoachOpen)) {
                    SpadePrimaryButton(
                        text = coachBtnText,
                        onClick = onToggleCoach,
                        reduceMotion = state.reduceMotion,
                        tag = "btn_why_tutor",
                    )
                }
                SpadeSecondaryButton(
                    text = str.menuBtn,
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
                text = if (state.locale == ExplanationLocale.BN) "EN" else "BN",
                onClick = { onIntent(AppIntent.SetLocale(nextLocale)) },
                tag = "btn_table_lang_toggle",
            )
        }
    }
}

@Composable
private fun PlayerHandSection(
    state: AppUiState,
    gs: GameState,
    userSeat: Int,
    str: UiStrings,
    onOpenCoach: () -> Unit,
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
            "${state.playerNames[userSeat]} | ${str.callWord} $myCallText | " +
                "${str.wonWord} ${gs.tricksWon[userSeat]} | ${str.scoreWord} ${gs.cumulativeScores[userSeat]}",
        )
        BilingualText(
            text = statusLine,
            style = skin.typography.tabularValue.copy(color = skin.colors.textPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        TrickCounterRail(
            won = gs.tricksWon[userSeat],
            call = gs.calls[userSeat],
            handSize = gs.ruleSet.handSize,
            overTolerance = gs.ruleSet.overTolerance,
            str = str,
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
                        .clickable { onOpenCoach() }
                        .padding(horizontal = skin.spacing.md, vertical = skin.spacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BilingualText(
                        text = str.digits(exp.compactSummary),
                        style = skin.typography.labelSmall.copy(color = skin.colors.textPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = skin.spacing.sm),
                    )
                    BilingualText(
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
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs, Alignment.CenterHorizontally),
        ) {
            items(items = myHand, key = { it.id }) { card ->
                val playable = card in legalMoves
                PlayingCardView(
                    card = card,
                    skin = skin,
                    fourColorDeck = state.fourColorDeck,
                    isPlayable = playable || gs.phase == GamePhase.BIDDING,
                    isSelected = state.selectedCard == card,
                    isHighlightedBest = (bestCard == card && playable) || card in state.highlightedStepCards,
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
