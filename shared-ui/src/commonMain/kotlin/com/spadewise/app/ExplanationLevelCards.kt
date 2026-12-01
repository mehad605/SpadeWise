package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import com.spadewise.engine.Card
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.explain.ExplanationLevel
import com.spadewise.explain.ExplanationLocale
import com.spadewise.explain.LevelExplanation
import com.spadewise.explain.MathStep
import com.spadewise.explain.RiskLabel
import com.spadewise.explain.TableMathPlayAssessment
import com.spadewise.skins.LocalSkinTokens

/** 3-level segmented selector shared between Setup, Table Menu, and Tutor Drawer. */
@Composable
internal fun ExplanationLevelSelectorRow(
    selectedLevel: ExplanationLevel,
    str: UiStrings,
    onSelect: (ExplanationLevel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        BasicText(
            text = str.explanationLevelTitle,
            style = skin.typography.labelMedium.copy(color = skin.colors.textSecondary),
        )
        SpadeScrollableChipRow {
            ExplanationLevel.entries.forEach { level ->
                val label = when (level) {
                    ExplanationLevel.QUICK -> str.levelQuick
                    ExplanationLevel.EXPLAIN_NEW -> str.levelExplainNew
                    ExplanationLevel.TABLE_MATH -> str.levelTableMath
                }
                SpadeChoiceChip(
                    label = label,
                    isSelected = selectedLevel == level,
                    onClick = { onSelect(level) },
                    tag = "level_chip_${level.name.lowercase()}",
                )
            }
        }
    }
}

/** Renders the active [LevelExplanation] for Level 1 (Quick), Level 2 (7 Steps), or Level 3 (Table Math). */
@Composable
internal fun ActiveLevelExplanationCard(
    levelExp: LevelExplanation,
    selectedStepIndex: Int?,
    showWorkedExample: Boolean,
    locale: ExplanationLocale,
    str: UiStrings,
    activeTooltipTermId: String?,
    onSelectStep: (Int?) -> Unit,
    onToggleWorkedExample: () -> Unit,
    onOpenCheatCard: () -> Unit,
    onToggleTooltip: (String?) -> Unit,
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    val combinedText = buildString {
        append(levelExp.headline)
        append(' ')
        append(levelExp.bodyParagraphs.joinToString(" "))
        append(' ')
        append(levelExp.actionLine)
        levelExp.steps.forEach { step ->
            append(' ')
            append(step.body)
        }
    }

    Column(
        modifier = Modifier
            .testTag("active_level_explanation_card")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .border(skin.sizes.strokeHairline, skin.colors.borderSubtle, shape)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
    ) {
        BasicText(
            text = str.digits(levelExp.headline),
            style = skin.typography.sectionTitle.copy(color = skin.colors.textPrimary),
        )
        when (levelExp.level) {
            ExplanationLevel.QUICK -> QuickLevelBody(levelExp = levelExp, str = str)
            ExplanationLevel.EXPLAIN_NEW -> ExplainNewLevelBody(
                levelExp = levelExp,
                selectedStepIndex = selectedStepIndex,
                showWorkedExample = showWorkedExample,
                locale = locale,
                str = str,
                onSelectStep = onSelectStep,
                onToggleWorkedExample = onToggleWorkedExample,
            )
            ExplanationLevel.TABLE_MATH -> TableMathLevelBody(
                levelExp = levelExp,
                str = str,
                onOpenCheatCard = onOpenCheatCard,
            )
        }
        GlossaryTermChipsRow(
            text = combinedText,
            locale = locale,
            activeTermId = activeTooltipTermId,
            str = str,
            onToggleTerm = onToggleTooltip,
        )
    }
}

@Composable
private fun QuickLevelBody(levelExp: LevelExplanation, str: UiStrings) {
    val skin = LocalSkinTokens.current
    levelExp.bodyParagraphs.forEach { line ->
        BasicText(
            text = str.digits(line),
            style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
        )
    }
    ActionHighlightBox(text = str.digits(levelExp.actionLine))
}

@Composable
private fun ExplainNewLevelBody(
    levelExp: LevelExplanation,
    selectedStepIndex: Int?,
    showWorkedExample: Boolean,
    locale: ExplanationLocale,
    str: UiStrings,
    onSelectStep: (Int?) -> Unit,
    onToggleWorkedExample: () -> Unit,
) {
    val skin = LocalSkinTokens.current
    BasicText(
        text = str.stepTapHint,
        style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
    )
    levelExp.steps.forEach { step ->
        MathStepRow(
            step = step,
            isSelected = selectedStepIndex == step.stepNumber,
            str = str,
            onClick = { onSelectStep(step.stepNumber) },
        )
    }
    ActionHighlightBox(text = str.digits(levelExp.actionLine))
    SpadeSecondaryButton(
        text = if (showWorkedExample) str.hideWorkedExampleBtn else str.workedExampleBtn,
        onClick = onToggleWorkedExample,
        highlighted = showWorkedExample,
        tag = "btn_toggle_worked_example",
        modifier = Modifier.fillMaxWidth(),
    )
    if (showWorkedExample) {
        WorkedDeckExampleCard(locale = locale, str = str)
    }
}

@Composable
private fun MathStepRow(step: MathStep, isSelected: Boolean, str: UiStrings, onClick: () -> Unit) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.badge)
    val bg = if (isSelected) skin.colors.accentMuted else skin.colors.surfaceRaised
    val borderColor = if (isSelected) skin.colors.accentPrimary else skin.colors.borderSubtle
    val borderWidth = if (isSelected) skin.sizes.strokeMedium else skin.sizes.strokeHairline
    Column(
        modifier = Modifier
            .testTag("math_step_${step.stepNumber}")
            .fillMaxWidth()
            .defaultMinSize(minHeight = skin.sizes.touchTargetMin)
            .clip(shape)
            .background(bg)
            .border(borderWidth, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(skin.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
    ) {
        BasicText(
            text = str.digits("${step.stepNumber}. ${step.title}"),
            style = skin.typography.labelMedium.copy(color = skin.colors.accentPrimary),
        )
        BasicText(
            text = str.digits(step.body),
            style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
        )
        if (step.formula.isNotBlank()) {
            BasicText(
                text = str.digits(step.formula),
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
            )
        }
        if (step.highlightedCards.isNotEmpty()) {
            val cardsText = step.highlightedCards.joinToString(" ") { it.shortLabel }
            BasicText(
                text = cardsText,
                style = skin.typography.tabularValue.copy(color = skin.colors.statusSuccess),
            )
        }
    }
}

@Composable
private fun WorkedDeckExampleCard(locale: ExplanationLocale, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    val example = ExplanationBuilder.workedDeckExample(locale)
    Column(
        modifier = Modifier
            .testTag("worked_deck_example_card")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceRaised)
            .border(skin.sizes.strokeHairline, skin.colors.accentPrimary, shape)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        BasicText(
            text = str.digits(example.title),
            style = skin.typography.sectionTitle.copy(color = skin.colors.accentPrimary),
        )
        BasicText(
            text = str.digits("${example.baseNumerator}/${example.baseDenominator} · ${example.basePercentLabel}"),
            style = skin.typography.tabularValue.copy(color = skin.colors.textPrimary),
        )
        BasicText(
            text = str.digits(
                "${example.followUpTitle}: 1/${example.followUpDenominator} · ${example.followUpPercentLabel}",
            ),
            style = skin.typography.tabularValue.copy(color = skin.colors.textSecondary),
        )
        WorkedDeckSuitRows(suitRows = example.suitRows, targetCard = example.targetCard)
        example.steps.forEach { step ->
            BasicText(
                text = str.digits("${step.stepNumber}. ${step.title}: ${step.body}"),
                style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
            )
        }
    }
}

@Composable
private fun WorkedDeckSuitRows(suitRows: List<Pair<Suit, List<Rank>>>, targetCard: Card) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.badge)
    Column(
        modifier = Modifier
            .testTag("worked_deck_suit_rows")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .border(skin.sizes.strokeHairline, skin.colors.borderSubtle, shape)
            .padding(skin.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        suitRows.sortedByDescending { it.first.ordinal }.forEach { (suit, ranks) ->
            WorkedDeckSuitRow(suit = suit, ranks = ranks, targetCard = targetCard)
        }
    }
}

@Composable
private fun WorkedDeckSuitRow(suit: Suit, ranks: List<Rank>, targetCard: Card) {
    val skin = LocalSkinTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = suit.symbol,
            style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
            modifier = Modifier.padding(end = skin.spacing.xs),
        )
        ranks.forEach { rank ->
            val isTarget = suit == targetCard.suit && rank == targetCard.rank
            val cellShape = RoundedCornerShape(skin.radii.badge)
            val cellBg = if (isTarget) skin.colors.accentPrimary else skin.colors.surfaceRaised
            val cellFg = if (isTarget) skin.colors.onAccentPrimary else skin.colors.textPrimary
            val cellBorder = if (isTarget) skin.colors.accentPrimary else skin.colors.borderSubtle
            val cellLabel = if (isTarget) "${rank.label}${suit.symbol}" else rank.label
            Box(
                modifier = Modifier
                    .clip(cellShape)
                    .background(cellBg)
                    .border(skin.sizes.strokeHairline, cellBorder, cellShape)
                    .padding(horizontal = skin.spacing.xs, vertical = skin.spacing.xxs),
            ) {
                BasicText(
                    text = cellLabel,
                    style = skin.typography.labelSmall.copy(color = cellFg),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TableMathLevelBody(levelExp: LevelExplanation, str: UiStrings, onOpenCheatCard: () -> Unit) {
    val skin = LocalSkinTokens.current
    levelExp.bodyParagraphs.forEach { line ->
        BasicText(
            text = str.digits(line),
            style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
        )
    }
    if (levelExp.playAssessments.isNotEmpty()) {
        levelExp.playAssessments.forEach { item ->
            RiskAssessmentRow(item = item, str = str)
        }
    }
    if (levelExp.rulesOfThumbApplied.isNotEmpty()) {
        levelExp.rulesOfThumbApplied.forEach { rule ->
            BasicText(
                text = "• ${str.digits(rule)}",
                style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
            )
        }
    }
    ActionHighlightBox(text = str.digits(levelExp.actionLine))
    SpadeSecondaryButton(
        text = str.cheatCardBtn,
        onClick = onOpenCheatCard,
        tag = "btn_open_cheat_card",
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RiskAssessmentRow(item: TableMathPlayAssessment, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.badge)
    val badgeColor = when (item.label) {
        RiskLabel.SAFE -> skin.colors.statusSuccess
        RiskLabel.RISKY -> skin.colors.statusWarning
        RiskLabel.AVOID -> skin.colors.statusDanger
    }
    val labelText = when (item.label) {
        RiskLabel.SAFE -> "SAFE"
        RiskLabel.RISKY -> "RISKY"
        RiskLabel.AVOID -> "AVOID"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceRaised)
            .padding(skin.spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpadePillBadge(
            text = "${item.card.shortLabel} · $labelText",
            containerColor = badgeColor,
            contentColor = skin.colors.onAccentPrimary,
        )
        BasicText(
            text = str.digits(item.reason),
            style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ActionHighlightBox(text: String) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.badge)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.accentMuted)
            .border(skin.sizes.strokeHairline, skin.colors.accentPrimary, shape)
            .padding(skin.spacing.sm),
    ) {
        BasicText(
            text = text,
            style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
        )
    }
}
