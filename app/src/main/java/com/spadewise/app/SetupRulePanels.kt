package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import com.spadewise.engine.Card
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.PlayDirection
import com.spadewise.engine.RuleSet
import com.spadewise.engine.ScoringStrategy
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens

@Composable
internal fun SeatsConfigurationSection(state: AppUiState, str: UiStrings, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val n = state.ruleSet.playerCount
    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.sm)) {
        SpadeSectionHeading(str.seatsAndRoles)
        for (seat in 0 until n) {
            val isUserSeat = seat == state.userSeatIndex
            val mode = state.seatModes.getOrElse(seat) { SeatControlMode.AI_OPPONENT }
            val seatName = state.playerNames.getOrElse(seat) { "${str.seatPrefix} ${seat + 1}" }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
            ) {
                SpadeChoiceChip(
                    label = str.digits(if (isUserSeat) "${seat + 1} ★" else "${seat + 1}"),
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
                    text = str.roleLabel(mode),
                    onClick = { onIntent(AppIntent.UpdateSeatMode(seat, nextMode)) },
                    highlighted = mode == SeatControlMode.TUTOR_PLAYS,
                    tag = "seat_mode_$seat",
                )
            }
        }
    }
}

@Composable
internal fun RuleSetCoreSection(
    rules: RuleSet,
    str: UiStrings,
    locale: ExplanationLocale,
    onUpdate: (RuleSet) -> Unit,
) {
    val skin = LocalSkinTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.sm)) {
        SpadeSectionHeading(str.rulesAndScoring)
        BasicText(
            text = str.digits(
                "${str.playersLabel} (${rules.handSize} ${str.cardsEachUnit}, " +
                    "${rules.removedCardCount} ${str.removedUnit})",
            ),
            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
            for (n in RuleSet.MIN_PLAYERS..RuleSet.MAX_PLAYERS) {
                SpadeChoiceChip(
                    label = str.digits(n.toString()),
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        ) {
            PlayDirection.entries.forEach { dir ->
                SpadeChoiceChip(
                    label = if (dir == PlayDirection.CLOCKWISE) str.directionCw else str.directionCcw,
                    isSelected = rules.direction == dir,
                    onClick = { onUpdate(rules.copy(direction = dir)) },
                    tag = "dir_${dir.code}",
                )
            }
        }

        SpadeLabeledRow(label = "${str.openingLeader}: ${str.seatPrefix} ${rules.startingPlayerIndex + 1}") {
            SpadeSecondaryButton(
                text = str.cycleBtn,
                onClick = {
                    onUpdate(rules.copy(startingPlayerIndex = (rules.startingPlayerIndex + 1) % rules.playerCount))
                },
                tag = "cycle_starter",
            )
        }

        SpadeLabeledRow(label = "${str.minCallLabel}: ${rules.minCall}") {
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

        ToleranceAndScoringSelectors(rules = rules, str = str, locale = locale, onUpdate = onUpdate)
    }
}

@Composable
private fun ToleranceAndScoringSelectors(
    rules: RuleSet,
    str: UiStrings,
    locale: ExplanationLocale,
    onUpdate: (RuleSet) -> Unit,
) {
    val skin = LocalSkinTokens.current
    val bn = locale == ExplanationLocale.BN

    BasicText(
        text = "${str.underTolLabel}: ${rules.underTolerance}",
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
        text = "${str.overTolLabel}: +${rules.overTolerance}",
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
        text = str.matchLengthLabel,
        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
    )
    SpadeScrollableChipRow {
        val endPresets = if (bn) {
            listOf(
                "৩ রাউন্ড" to GameEndCondition.BestOfRounds(3),
                "৫ রাউন্ড" to GameEndCondition.BestOfRounds(5),
                "১৫ পয়েন্ট" to GameEndCondition.FirstToPoints(15.0),
                "৩০ পয়েন্ট" to GameEndCondition.FirstToPoints(30.0),
            )
        } else {
            listOf(
                "3 Rounds" to GameEndCondition.BestOfRounds(3),
                "5 Rounds" to GameEndCondition.BestOfRounds(5),
                "First to 15" to GameEndCondition.FirstToPoints(15.0),
                "First to 30" to GameEndCondition.FirstToPoints(30.0),
            )
        }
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
        text = str.scoringLabel,
        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
    )
    SpadeScrollableChipRow {
        val strategies = if (bn) {
            listOf(
                "দশমিক (+০.১)" to ScoringStrategy.StandardDecimal,
                "সমান পয়েন্ট" to ScoringStrategy.FlatPoint,
                "সঠিক বোনাস" to ScoringStrategy.ExactCallBonus(),
                "৮+ দ্বিগুণ" to ScoringStrategy.HighBidDouble(),
            )
        } else {
            listOf(
                "Decimal (+0.1)" to ScoringStrategy.StandardDecimal,
                "Flat Point" to ScoringStrategy.FlatPoint,
                "Exact Bonus" to ScoringStrategy.ExactCallBonus(),
                "8+ Double" to ScoringStrategy.HighBidDouble(),
            )
        }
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
internal fun RuleSetTogglesSection(state: AppUiState, str: UiStrings, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val rules = state.ruleSet
    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
        SpadeSectionHeading(str.displayAndAccess)
        SpadeToggleRow(
            title = str.followSuitTitle,
            subtitle = str.followSuitSub,
            checked = rules.mustFollowSuit,
            onCheckedChange = { onIntent(AppIntent.UpdateRuleSet(rules.copy(mustFollowSuit = it))) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "toggle_follow_suit",
        )
        SpadeToggleRow(
            title = str.trumpVoidTitle,
            subtitle = str.trumpVoidSub,
            checked = rules.mustTrumpWhenVoid,
            onCheckedChange = { onIntent(AppIntent.UpdateRuleSet(rules.copy(mustTrumpWhenVoid = it))) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "toggle_trump_void",
        )
        SpadeToggleRow(
            title = str.mustBeatTitle,
            subtitle = str.mustBeatSub,
            checked = rules.mustBeatCurrentWinner,
            onCheckedChange = { onIntent(AppIntent.UpdateRuleSet(rules.copy(mustBeatCurrentWinner = it))) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "toggle_must_beat",
        )
        SpadeToggleRow(
            title = str.redealTitle,
            subtitle = str.redealSub,
            checked = rules.redealEnabled,
            onCheckedChange = { onIntent(AppIntent.UpdateRuleSet(rules.copy(redealEnabled = it))) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "toggle_redeal",
        )
        SpadeDivider()
        SpadeToggleRow(
            title = str.fourColorTitle,
            subtitle = str.fourColorSub,
            checked = state.fourColorDeck,
            onCheckedChange = { onIntent(AppIntent.SetFourColorDeck(it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "toggle_four_color",
        )
        SpadeToggleRow(
            title = str.reduceMotionTitle,
            subtitle = str.reduceMotionSub,
            checked = state.reduceMotion,
            onCheckedChange = { onIntent(AppIntent.SetReduceMotion(it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "toggle_reduce_motion",
        )
        SpadeLabeledRow(label = str.languageTitle) {
            Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
                listOf(
                    ExplanationLocale.EN to "EN",
                    ExplanationLocale.BN to "বাংলা",
                    ExplanationLocale.ES to "ES",
                ).forEach { (loc, label) ->
                    SpadeChoiceChip(
                        label = label,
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
internal fun RecentMatchesPanel(history: List<MatchRecord>, str: UiStrings) {
    val skin = LocalSkinTokens.current
    SpadePanel {
        SpadeSectionHeading(str.recentMatches)
        history.take(4).forEach { rec ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = "${rec.playerCount}P · ${rec.roundsPlayed} ${str.roundLabel} · #${rec.seed}",
                    style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                )
                BasicText(
                    text = "${if (rec.wonMatch) str.wonLabel else str.finishedLabel} (${rec.userScore})",
                    style = skin.typography.tabularValue.copy(
                        color = if (rec.wonMatch) skin.colors.statusSuccess else skin.colors.textPrimary,
                    ),
                )
            }
        }
    }
}
