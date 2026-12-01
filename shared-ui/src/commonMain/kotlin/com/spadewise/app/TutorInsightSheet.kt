package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.spadewise.explain.CallEvRow
import com.spadewise.explain.CardEvRow
import com.spadewise.explain.ExplanationSection
import com.spadewise.explain.ExplanationSectionKey
import com.spadewise.explain.FormattedExplanation
import com.spadewise.skins.LocalSkinTokens

/**
 * Progressive-disclosure Tutor "Why?" sheet:
 * Layer 1 shows a warm, plain-language recommendation + clear decision table.
 * Layer 2 expands smoothly to show full suit-length probability math, voids, and opponent profiles.
 */
@Composable
fun TutorInsightDrawer(
    explanation: FormattedExplanation?,
    str: UiStrings,
    showDetailedMath: Boolean,
    reduceMotion: Boolean,
    onToggleDetailedMath: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.sheet)

    Column(
        modifier = modifier
            .testTag("tutor_insight_drawer")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceOverlay)
            .border(width = skin.sizes.strokeMedium, color = skin.colors.borderStrong, shape = shape)
            .padding(skin.spacing.lg)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.tutorSheetTitle,
                style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
            )
            SpadeSecondaryButton(
                text = str.closeBtn,
                onClick = onClose,
                tag = "btn_close_tutor_drawer",
            )
        }

        if (explanation == null) {
            BasicText(
                text = str.tutorEmptyHint,
                style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
            )
            return
        }

        SimpleTakeawayHero(explanation = explanation, str = str)

        val isPlayPhase = explanation.cardEvRows.isNotEmpty()
        if (isPlayPhase) {
            SpadeSectionHeading(str.bestCardsHeading)
            CardEvTable(rows = explanation.cardEvRows, str = str)
        } else if (explanation.callEvRows.isNotEmpty()) {
            SpadeSectionHeading(str.compareCallsHeading)
            CallEvTable(
                rows = explanation.callEvRows,
                isPlayPhase = false,
                str = str,
                reduceMotion = reduceMotion,
            )
        }

        val quickKeys = setOf(
            ExplanationSectionKey.GUARANTEED_VS_PROBABLE,
            ExplanationSectionKey.TURN_ORDER,
        )
        val quickSections = explanation.sections.filter { it.key in quickKeys }
        val detailSections = explanation.sections.filter {
            it.key !in quickKeys && it.key != ExplanationSectionKey.CANDIDATE_EV_TABLE
        }

        quickSections.forEach { sec -> ExplanationNoteBlock(sec, str) }

        SpadeSecondaryButton(
            text = if (showDetailedMath) str.hideMathBtn else str.showMathBtn,
            onClick = onToggleDetailedMath,
            highlighted = showDetailedMath,
            tag = "btn_toggle_detailed_math",
            modifier = Modifier.fillMaxWidth(),
        )

        SpadeAnimatedReveal(visible = showDetailedMath, reduceMotion = reduceMotion) {
            Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.md)) {
                if (isPlayPhase && explanation.callEvRows.isNotEmpty()) {
                    SpadeSectionHeading(str.compareCallsHeading)
                    CallEvTable(
                        rows = explanation.callEvRows,
                        isPlayPhase = true,
                        str = str,
                        reduceMotion = reduceMotion,
                    )
                }
                detailSections.forEach { sec -> ExplanationNoteBlock(sec, str) }
            }
        }
    }
}

@Composable
private fun SimpleTakeawayHero(explanation: FormattedExplanation, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    val badgeLower = explanation.actionBadge.lowercase()
    val badgeBg = when {
        badgeLower.contains("guaranteed") || badgeLower.contains("নিশ্চিত") -> skin.colors.statusSuccess
        badgeLower.contains("save") || badgeLower.contains("বাঁচা") -> skin.colors.statusInfo
        else -> skin.colors.accentPrimary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .border(skin.sizes.strokeHairline, skin.colors.accentPrimary, shape)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.digits(explanation.simpleTitle),
                style = skin.typography.screenHeading.copy(color = skin.colors.accentPrimary),
                modifier = Modifier.testTag("tutor_headline"),
            )
            if (explanation.actionBadge.isNotBlank()) {
                SpadePillBadge(
                    text = str.digits(explanation.actionBadge),
                    containerColor = badgeBg,
                    contentColor = skin.colors.onAccentPrimary,
                )
            }
        }
        BasicText(
            text = str.quickTakeaway,
            style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
        )
        BasicText(
            text = str.digits(explanation.simpleReason),
            style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
        )
    }
}

@Composable
private fun ExplanationNoteBlock(sec: ExplanationSection, str: UiStrings) {
    val skin = LocalSkinTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs)) {
        BasicText(
            text = sec.heading,
            style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
        )
        BasicText(
            text = str.digits(sec.body),
            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
        )
    }
}

@Composable
private fun CardEvTable(rows: List<CardEvRow>, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = Modifier
            .testTag("tutor_card_ev_table")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                str.colCard,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier.weight(0.24f),
            )
            BasicText(
                str.colAvgScore,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.26f),
            )
            BasicText(
                str.colDiff,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.24f),
            )
            BasicText(
                str.colWinChance,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.26f),
            )
        }
        SpadeDivider()
        rows.forEachIndexed { idx, row ->
            val highlight = idx == 0
            val textColor = if (highlight) skin.colors.accentPrimary else skin.colors.textPrimary
            Row(modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    row.card.shortLabel,
                    style = skin.typography.tabularValue.copy(color = textColor),
                    modifier = Modifier.weight(0.24f),
                )
                BasicText(
                    str.digits(row.expectedScoreText),
                    style = skin.typography.tabularValue.copy(color = textColor, textAlign = TextAlign.End),
                    modifier = Modifier.weight(0.26f),
                )
                BasicText(
                    str.digits(row.deltaText),
                    style = skin.typography.tabularValue.copy(
                        color = skin.colors.textSecondary,
                        textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.weight(0.24f),
                )
                BasicText(
                    text = if (row.isGuaranteed) str.sureLabel else str.digits(row.winTrickText),
                    style = skin.typography.tabularValue.copy(
                        color = if (row.isGuaranteed) skin.colors.statusSuccess else skin.colors.textPrimary,
                        textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.weight(0.26f),
                )
            }
        }
    }
}

@Composable
private fun CallEvTable(rows: List<CallEvRow>, isPlayPhase: Boolean, str: UiStrings, reduceMotion: Boolean) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = Modifier
            .testTag("tutor_call_ev_table")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                str.colCall,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier.weight(0.38f),
            )
            BasicText(
                str.colAvgScore,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.32f),
            )
            BasicText(
                str.colMakeChance,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.30f),
            )
        }
        SpadeDivider()
        val tag = if (isPlayPhase) "(${str.tagYours})" else "(${str.tagBest})"
        rows.forEach { row ->
            val color = if (row.isRecommended) skin.colors.accentPrimary else skin.colors.textPrimary
            Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    BasicText(
                        text = str.digits(if (row.isRecommended) "${row.call} $tag" else row.call.toString()),
                        style = skin.typography.tabularValue.copy(color = color),
                        modifier = Modifier.weight(0.38f),
                    )
                    BasicText(
                        str.digits(row.expectedScoreText),
                        style = skin.typography.tabularValue.copy(color = color, textAlign = TextAlign.End),
                        modifier = Modifier.weight(0.32f),
                    )
                    BasicText(
                        str.digits(row.makePctText),
                        style = skin.typography.tabularValue.copy(
                            color = skin.colors.textSecondary,
                            textAlign = TextAlign.End,
                        ),
                        modifier = Modifier.weight(0.30f),
                    )
                }
                SpadeProgressBar(
                    fraction = row.makeProbability.toFloat(),
                    fillColor = if (row.isRecommended) skin.colors.accentPrimary else skin.colors.borderStrong,
                    reduceMotion = reduceMotion,
                )
            }
        }
    }
}
