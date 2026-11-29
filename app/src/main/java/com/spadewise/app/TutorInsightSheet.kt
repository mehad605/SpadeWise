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
import com.spadewise.explain.FormattedExplanation
import com.spadewise.skins.LocalSkinTokens

/**
 * Expandable Tutor "Why?" sheet displaying verified mathematical reasoning, tabular EV tables,
 * suit-length odds, inferred voids, turn-order context, and opponent notes.
 */
@Composable
fun TutorInsightDrawer(explanation: FormattedExplanation?, onClose: () -> Unit, modifier: Modifier = Modifier) {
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
                text = "Tutor reasoning",
                style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
            )
            SpadeSecondaryButton(
                text = "Close",
                onClick = onClose,
                tag = "btn_close_tutor_drawer",
            )
        }

        if (explanation == null) {
            BasicText(
                text = "Tap Why? during your call or play turn to inspect suit-length math and EV tables.",
                style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
            )
            return
        }

        BasicText(
            text = explanation.headline,
            style = skin.typography.sectionTitle.copy(color = skin.colors.accentPrimary),
            modifier = Modifier.testTag("tutor_headline"),
        )

        if (explanation.cardEvRows.isNotEmpty()) {
            CardEvTable(rows = explanation.cardEvRows)
        }

        if (explanation.callEvRows.isNotEmpty()) {
            CallEvTable(
                rows = explanation.callEvRows,
                isPlayPhase = explanation.cardEvRows.isNotEmpty(),
            )
        }

        SpadeDivider()

        explanation.sections.forEach { sec ->
            Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs)) {
                BasicText(
                    text = sec.heading,
                    style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
                )
                BasicText(
                    text = sec.body,
                    style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                )
            }
        }
    }
}

@Composable
private fun CardEvTable(rows: List<CardEvRow>) {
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
                "Card",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier.weight(0.24f),
            )
            BasicText(
                "EV pts",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.26f),
            )
            BasicText(
                "Delta",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.24f),
            )
            BasicText(
                "Win trick",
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
                    row.expectedScoreText,
                    style = skin.typography.tabularValue.copy(color = textColor, textAlign = TextAlign.End),
                    modifier = Modifier.weight(0.26f),
                )
                BasicText(
                    row.deltaText,
                    style = skin.typography.tabularValue.copy(
                        color = skin.colors.textSecondary,
                        textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.weight(0.24f),
                )
                BasicText(
                    text = if (row.isGuaranteed) "Proven" else row.winTrickText,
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
private fun CallEvTable(rows: List<CallEvRow>, isPlayPhase: Boolean) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = Modifier
            .testTag("tutor_call_ev_table")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                "Call",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier.weight(0.38f),
            )
            BasicText(
                "Expected pts",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.32f),
            )
            BasicText(
                "Make odds",
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.30f),
            )
        }
        SpadeDivider()
        val tag = if (isPlayPhase) "(yours)" else "(best)"
        rows.forEach { row ->
            val color = if (row.isRecommended) skin.colors.accentPrimary else skin.colors.textPrimary
            Row(modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    text = if (row.isRecommended) "${row.call} $tag" else row.call.toString(),
                    style = skin.typography.tabularValue.copy(color = color),
                    modifier = Modifier.weight(0.38f),
                )
                BasicText(
                    row.expectedScoreText,
                    style = skin.typography.tabularValue.copy(color = color, textAlign = TextAlign.End),
                    modifier = Modifier.weight(0.32f),
                )
                BasicText(
                    row.makePctText,
                    style = skin.typography.tabularValue.copy(
                        color = skin.colors.textSecondary,
                        textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.weight(0.30f),
                )
            }
        }
    }
}
