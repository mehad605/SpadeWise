package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.spadewise.cards.PlayingCardView
import com.spadewise.cards.ProceduralTableSurface
import com.spadewise.engine.Card
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.PlayDirection
import com.spadewise.engine.Rank
import com.spadewise.engine.RuleSet
import com.spadewise.engine.ScoringStrategy
import com.spadewise.engine.Suit
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinDefinition
import com.spadewise.skins.SkinRegistry

/**
 * Setup & Skin Studio screen configuring every [RuleSet] parameter, seat assignment, learning mode,
 * accessibility options, and live physical-deck skin preview.
 */
@Composable
fun SetupScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val rules = state.ruleSet

    Box(modifier = modifier.fillMaxSize()) {
        ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = skin.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
        ) {
            item(key = "hero") {
                SetupHeroHeader(state = state, skin = skin, onIntent = onIntent)
            }

            item(key = "skins") {
                SkinGalleryStrip(
                    selectedSkinId = state.skinId,
                    onSelect = { onIntent(AppIntent.SelectSkin(it)) },
                )
            }

            item(key = "learning") {
                SpadePanel {
                    SpadeSectionHeading("Teaching mode")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                    ) {
                        LearningMode.entries.forEach { mode ->
                            SpadeChoiceChip(
                                label = mode.label,
                                isSelected = state.learningMode == mode,
                                onClick = { onIntent(AppIntent.SetLearningMode(mode)) },
                                tag = "mode_${mode.name}",
                            )
                        }
                    }
                    BasicText(
                        text = when (state.learningMode) {
                            LearningMode.PLAY -> "Play freely and tap Why? any time for full Tutor reasoning."
                            LearningMode.COACH -> "Live Tutor highlights the top call and card with EV reasoning."
                            LearningMode.QUIZ -> "Pick your call or card first, then compare EV loss against the Tutor."
                        },
                        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                    )
                }
            }

            item(key = "seats") {
                SeatsConfigurationPanel(state = state, onIntent = onIntent)
            }

            item(key = "ruleset_core") {
                RuleSetCorePanel(rules = rules, onUpdate = { onIntent(AppIntent.UpdateRuleSet(it)) })
            }

            item(key = "ruleset_toggles") {
                RuleSetTogglesPanel(state = state, onIntent = onIntent)
            }

            if (state.matchHistory.isNotEmpty()) {
                item(key = "history") {
                    RecentMatchesPanel(history = state.matchHistory)
                }
            }

            item(key = "bottom_cta") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = skin.spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                ) {
                    SpadeSecondaryButton(
                        text = "Glossary",
                        onClick = { onIntent(AppIntent.OpenGlossary) },
                        tag = "btn_open_glossary",
                        modifier = Modifier.weight(0.38f),
                    )
                    SpadePrimaryButton(
                        text = "Deal & Play",
                        onClick = { onIntent(AppIntent.StartMatch) },
                        reduceMotion = state.reduceMotion,
                        tag = "btn_start_match",
                        modifier = Modifier.weight(0.62f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupHeroHeader(state: AppUiState, skin: SkinDefinition, onIntent: (AppIntent) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = skin.spacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = skin.spacing.md),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        ) {
            BasicText(
                text = "Call Bridge Tutor",
                style = skin.typography.displayTitle.copy(color = skin.colors.textPrimary),
            )
            BasicText(
                text = skin.tagline,
                style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                modifier = Modifier.padding(top = skin.spacing.sm),
            ) {
                SpadePrimaryButton(
                    text = "Deal & Play",
                    onClick = { onIntent(AppIntent.StartMatch) },
                    reduceMotion = state.reduceMotion,
                    tag = "btn_start_match_top",
                )
                SpadeSecondaryButton(
                    text = "Glossary",
                    onClick = { onIntent(AppIntent.OpenGlossary) },
                    tag = "btn_glossary_top",
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
            PlayingCardView(
                card = Card(Suit.SPADES, Rank.ACE),
                skin = skin,
                fourColorDeck = state.fourColorDeck,
                reduceMotion = state.reduceMotion,
                cardWidth = skin.sizes.trickCardWidth,
                cardHeight = skin.sizes.trickCardHeight,
            )
            PlayingCardView(
                card = null,
                faceDown = true,
                skin = skin,
                reduceMotion = state.reduceMotion,
                cardWidth = skin.sizes.trickCardWidth,
                cardHeight = skin.sizes.trickCardHeight,
            )
        }
    }
}

@Composable
private fun SkinGalleryStrip(selectedSkinId: String, onSelect: (String) -> Unit) {
    val activeSkin = LocalSkinTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(activeSkin.spacing.sm)) {
        SpadeSectionHeading("Physical deck skin")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(activeSkin.spacing.sm),
        ) {
            SkinRegistry.allSkins.forEach { candidate ->
                val isSelected = candidate.id == selectedSkinId
                val shape = RoundedCornerShape(activeSkin.radii.chip)
                Row(
                    modifier = Modifier
                        .testTag("skin_option_${candidate.id}")
                        .defaultMinSize(minHeight = activeSkin.sizes.touchTargetMin)
                        .clip(shape)
                        .background(if (isSelected) activeSkin.colors.accentMuted else activeSkin.colors.surfaceRaised)
                        .border(
                            width = if (isSelected) activeSkin.sizes.strokeMedium else activeSkin.sizes.strokeHairline,
                            color = if (isSelected) activeSkin.colors.accentPrimary else activeSkin.colors.borderSubtle,
                            shape = shape,
                        )
                        .clickable { onSelect(candidate.id) }
                        .semantics {
                            role = Role.Button
                            selected = isSelected
                            contentDescription = "Deck skin ${candidate.displayName}"
                        }
                        .padding(horizontal = activeSkin.spacing.md, vertical = activeSkin.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(activeSkin.spacing.sm),
                ) {
                    Box(
                        modifier = Modifier
                            .size(activeSkin.sizes.swatchSize)
                            .clip(RoundedCornerShape(activeSkin.radii.badge))
                            .background(candidate.colors.cardStock)
                            .border(
                                width = activeSkin.sizes.strokeMedium,
                                color = candidate.colors.accentPrimary,
                                shape = RoundedCornerShape(activeSkin.radii.badge),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = Suit.SPADES.symbol,
                            style = candidate.typography.labelMedium.copy(color = candidate.colors.spadeInk),
                        )
                    }
                    BasicText(
                        text = candidate.displayName,
                        style = activeSkin.typography.labelMedium.copy(color = activeSkin.colors.textPrimary),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SeatsConfigurationPanel(state: AppUiState, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val n = state.ruleSet.playerCount
    SpadePanel {
        SpadeSectionHeading("Seats & roles")
        for (seat in 0 until n) {
            val isUserSeat = seat == state.userSeatIndex
            val mode = state.seatModes.getOrElse(seat) { SeatControlMode.AI_OPPONENT }
            val seatName = state.playerNames.getOrElse(seat) { "Seat ${seat + 1}" }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
            ) {
                SpadeChoiceChip(
                    label = if (isUserSeat) "Seat ${seat + 1} ★" else "Seat ${seat + 1}",
                    isSelected = isUserSeat,
                    onClick = { onIntent(AppIntent.SelectUserSeat(seat)) },
                    tag = "select_seat_$seat",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = skin.sizes.touchTargetMin)
                        .clip(RoundedCornerShape(skin.radii.chip))
                        .background(skin.colors.surfaceInset)
                        .border(
                            width = skin.sizes.strokeHairline,
                            color = skin.colors.borderSubtle,
                            shape = RoundedCornerShape(skin.radii.chip),
                        )
                        .padding(horizontal = skin.spacing.md, vertical = skin.spacing.sm),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = seatName,
                        onValueChange = { onIntent(AppIntent.UpdatePlayerName(seat, it)) },
                        singleLine = true,
                        textStyle = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
                        cursorBrush = SolidColor(skin.colors.accentPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seat_name_$seat"),
                    )
                }
                val nextMode = SeatControlMode.entries[(mode.ordinal + 1) % SeatControlMode.entries.size]
                SpadeSecondaryButton(
                    text = mode.label,
                    onClick = { onIntent(AppIntent.UpdateSeatMode(seat, nextMode)) },
                    highlighted = mode == SeatControlMode.TUTOR_PLAYS,
                    tag = "seat_mode_$seat",
                )
            }
        }
    }
}

@Composable
private fun RuleSetCorePanel(rules: RuleSet, onUpdate: (RuleSet) -> Unit) {
    val skin = LocalSkinTokens.current
    SpadePanel {
        SpadeSectionHeading("Match & tolerance rules")

        // Player count 2..6
        BasicText(
            text = "Players (${rules.handSize} cards each, ${rules.removedCardCount} removed)",
            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
            for (n in RuleSet.MIN_PLAYERS..RuleSet.MAX_PLAYERS) {
                SpadeChoiceChip(
                    label = n.toString(),
                    isSelected = rules.playerCount == n,
                    onClick = {
                        val dealt = Card.DECK_SIZE / n
                        onUpdate(
                            rules.copy(
                                playerCount = n,
                                startingPlayerIndex = rules.startingPlayerIndex.coerceIn(0, n - 1),
                                minCall = rules.minCall.coerceAtMost(dealt),
                                maxCall = dealt,
                            ),
                        )
                    },
                    tag = "players_$n",
                )
            }
        }

        // Direction & starting seat
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        ) {
            PlayDirection.entries.forEach { dir ->
                SpadeChoiceChip(
                    label = if (dir == PlayDirection.CLOCKWISE) "Clockwise" else "Anticlockwise",
                    isSelected = rules.direction == dir,
                    onClick = { onUpdate(rules.copy(direction = dir)) },
                    tag = "dir_${dir.code}",
                )
            }
        }

        // Starting player & minCall
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "Opening leader: Seat ${rules.startingPlayerIndex + 1}",
                style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
            )
            SpadeSecondaryButton(
                text = "Cycle",
                onClick = {
                    onUpdate(rules.copy(startingPlayerIndex = (rules.startingPlayerIndex + 1) % rules.playerCount))
                },
                tag = "cycle_starter",
            )
        }

        // Minimum call
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "Minimum call: ${rules.minCall}",
                style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
                listOf(1, 2, 3).filter { it <= rules.maxCall }.forEach { mc ->
                    SpadeChoiceChip(
                        label = mc.toString(),
                        isSelected = rules.minCall == mc,
                        onClick = { onUpdate(rules.copy(minCall = mc)) },
                        tag = "min_call_$mc",
                    )
                }
            }
        }

        ToleranceAndScoringSelectors(rules = rules, onUpdate = onUpdate)
    }
}

@Composable
private fun ToleranceAndScoringSelectors(rules: RuleSet, onUpdate: (RuleSet) -> Unit) {
    val skin = LocalSkinTokens.current
    BasicText(
        text = "Under-tolerance (0..3): fail if tricks < call - ${rules.underTolerance}",
        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
        for (t in 0..RuleSet.MAX_TOLERANCE) {
            SpadeChoiceChip(
                label = t.toString(),
                isSelected = rules.underTolerance == t,
                onClick = { onUpdate(rules.copy(underTolerance = t)) },
                tag = "under_tol_$t",
            )
        }
    }
    BasicText(
        text = "Over-tolerance (0..3): made in [call, call + ${rules.overTolerance}]",
        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
        for (t in 0..RuleSet.MAX_TOLERANCE) {
            SpadeChoiceChip(
                label = t.toString(),
                isSelected = rules.overTolerance == t,
                onClick = { onUpdate(rules.copy(overTolerance = t)) },
                tag = "over_tol_$t",
            )
        }
    }
    BasicText(
        text = "Match length",
        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        val endPresets = listOf(
            "3 Rounds" to GameEndCondition.BestOfRounds(3),
            "5 Rounds" to GameEndCondition.BestOfRounds(5),
            "First to 15" to GameEndCondition.FirstToPoints(15.0),
            "First to 30" to GameEndCondition.FirstToPoints(30.0),
        )
        endPresets.forEach { (label, cond) ->
            SpadeChoiceChip(
                label = label,
                isSelected = rules.gameEndCondition == cond,
                onClick = { onUpdate(rules.copy(gameEndCondition = cond)) },
                tag = "end_${cond.code}",
            )
        }
    }
    BasicText(
        text = "Scoring formula",
        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        val strategies = listOf(
            "Decimal (+0.1)" to ScoringStrategy.StandardDecimal,
            "Flat Point" to ScoringStrategy.FlatPoint,
            "Exact Bonus" to ScoringStrategy.ExactCallBonus(),
            "8+ Double" to ScoringStrategy.HighBidDouble(),
        )
        strategies.forEach { (label, strat) ->
            SpadeChoiceChip(
                label = label,
                isSelected = rules.scoringStrategy == strat,
                onClick = { onUpdate(rules.copy(scoringStrategy = strat)) },
                tag = "score_${strat.code}",
            )
        }
    }
}

@Composable
private fun RuleSetTogglesPanel(state: AppUiState, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val rules = state.ruleSet
    SpadePanel {
        SpadeSectionHeading("Play rules & accessibility")
        SpadeToggleRow(
            title = "Follow lead suit",
            subtitle = "Players must play the led suit when able.",
            checked = rules.mustFollowSuit,
            onCheckedChange = { onIntent(AppIntent.UpdateRuleSet(rules.copy(mustFollowSuit = it))) },
            tag = "toggle_follow_suit",
        )
        SpadeToggleRow(
            title = "Trump when void",
            subtitle = "Must play a Spade when unable to follow lead suit.",
            checked = rules.mustTrumpWhenVoid,
            onCheckedChange = { onIntent(AppIntent.UpdateRuleSet(rules.copy(mustTrumpWhenVoid = it))) },
            tag = "toggle_trump_void",
        )
        SpadeToggleRow(
            title = "Must beat current winner",
            subtitle = "Play a higher legal card than the current trick winner when able.",
            checked = rules.mustBeatCurrentWinner,
            onCheckedChange = { onIntent(AppIntent.UpdateRuleSet(rules.copy(mustBeatCurrentWinner = it))) },
            tag = "toggle_must_beat",
        )
        SpadeToggleRow(
            title = "Redeal weak hands",
            subtitle = "Redeal if any player has zero Spades or zero honor cards.",
            checked = rules.redealEnabled,
            onCheckedChange = { onIntent(AppIntent.UpdateRuleSet(rules.copy(redealEnabled = it))) },
            tag = "toggle_redeal",
        )
        SpadeDivider()
        SpadeToggleRow(
            title = "4-colour deck",
            subtitle = "Distinct suit hues (Spades, Hearts, Diamonds, Clubs) for instant scanning.",
            checked = state.fourColorDeck,
            onCheckedChange = { onIntent(AppIntent.SetFourColorDeck(it)) },
            tag = "toggle_four_color",
        )
        SpadeToggleRow(
            title = "Reduce motion",
            subtitle = "Freeze foil shimmer drift and shorten card transitions.",
            checked = state.reduceMotion,
            onCheckedChange = { onIntent(AppIntent.SetReduceMotion(it)) },
            tag = "toggle_reduce_motion",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "Explanation language",
                style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
                ExplanationLocale.entries.forEach { loc ->
                    SpadeChoiceChip(
                        label = loc.name,
                        isSelected = state.locale == loc,
                        onClick = { onIntent(AppIntent.SetLocale(loc)) },
                        tag = "locale_${loc.name}",
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentMatchesPanel(history: List<MatchRecord>) {
    val skin = LocalSkinTokens.current
    SpadePanel {
        SpadeSectionHeading("Recent offline matches")
        history.take(4).forEach { rec ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = "${rec.playerCount}P · ${rec.roundsPlayed} rd · Seed ${rec.seed}",
                    style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                )
                BasicText(
                    text = "${if (rec.wonMatch) "Won" else "Finished"} (${rec.userScore} pts)",
                    style = skin.typography.tabularValue.copy(
                        color = if (rec.wonMatch) skin.colors.statusSuccess else skin.colors.textPrimary,
                    ),
                )
            }
        }
    }
}
