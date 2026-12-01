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
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens

/** 1-page scannable Table Math Cheat Card overlay. */
@Composable
internal fun TableCheatCardOverlay(
    locale: ExplanationLocale,
    str: UiStrings,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val data = ExplanationBuilder.cheatCard(locale)
    val boxShape = RoundedCornerShape(skin.radii.chip)

    SpadePanel(
        modifier = modifier
            .testTag("cheat_card_overlay")
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = data.title,
                style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
                modifier = Modifier.weight(1f),
            )
            SpadeSecondaryButton(
                text = str.closeBtn,
                onClick = onClose,
                tag = "btn_close_cheat_card",
            )
        }
        BasicText(
            text = str.digits(data.subtitle),
            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(boxShape)
                .background(skin.colors.accentMuted)
                .border(skin.sizes.strokeHairline, skin.colors.accentPrimary, boxShape)
                .padding(skin.spacing.sm),
        ) {
            BasicText(
                text = str.digits(data.suitCountFormula),
                style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
            )
        }
        SpadeDivider()
        data.rulesOfThumb.forEach { rule ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(boxShape)
                    .background(skin.colors.surfaceInset)
                    .padding(skin.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
            ) {
                BasicText(
                    text = str.digits(rule.title),
                    style = skin.typography.labelMedium.copy(color = skin.colors.accentPrimary),
                )
                BasicText(
                    text = str.digits(rule.ruleText),
                    style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
                )
                BasicText(
                    text = str.digits(rule.mathBacking),
                    style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                )
            }
        }
        SpadeDivider()
        data.fractionTable.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = str.digits(row.fractionLabel),
                    style = skin.typography.tabularValue.copy(color = skin.colors.accentPrimary),
                )
                BasicText(
                    text = str.digits(row.meaning),
                    style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                )
            }
        }
    }
}
