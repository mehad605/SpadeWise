package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import com.spadewise.skins.LocalSkinTokens

/**
 * Non-scrim-dismissable confirmation dialog explaining the exact difference and impact
 * between Reshuffle Remaining Cards and Redeal Whole Round.
 */
@Composable
internal fun DeckActionConfirmDialog(
    kind: DeckActionKind,
    str: UiStrings,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val isBn = str.useBengaliDigits
    val title = when (kind) {
        DeckActionKind.RESHUFFLE_REMAINING -> str.reshuffleBtn
        DeckActionKind.REDEAL_ROUND -> str.redealBtn
    }
    val summary = deckSummaryText(kind, isBn)
    val rows = deckImpactRows(kind, str, isBn)

    SpadePanel(modifier = modifier.testTag("deck_confirm_dialog")) {
        BasicText(
            text = title,
            style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
        )
        BasicText(
            text = summary,
            style = skin.typography.bodyPrimary.copy(color = skin.colors.textSecondary),
        )
        SpadeDivider()
        rows.forEach { (label, impact) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(skin.radii.badge))
                    .background(skin.colors.surfaceInset)
                    .padding(horizontal = skin.spacing.sm, vertical = skin.spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = label,
                    style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
                )
                BasicText(
                    text = impact,
                    style = skin.typography.bodySecondary.copy(color = skin.colors.accentPrimary),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        ) {
            SpadeSecondaryButton(
                text = str.cancelBtn,
                onClick = onCancel,
                tag = "btn_cancel_deck_action",
                modifier = Modifier.weight(1f),
            )
            SpadePrimaryButton(
                text = str.confirmBtn,
                onClick = onConfirm,
                tag = "btn_confirm_deck_action",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun deckSummaryText(kind: DeckActionKind, isBn: Boolean): String = when (kind) {
    DeckActionKind.RESHUFFLE_REMAINING -> if (isBn) {
        "শুধু হাতে থাকা ও অদেখা কার্ড নতুন করে মেশানো হবে; খেলা হয়ে যাওয়া হাত, কল এবং স্কোর একই থাকবে।"
    } else {
        "Shuffles only unplayed hidden cards while keeping your tricks won, bids, score, and current turn unchanged."
    }
    DeckActionKind.REDEAL_ROUND -> if (isBn) {
        "এই রাউন্ডের সব হাত ও কল বাতিল করে নতুন তাস দেওয়া হবে, তবে আগের রাউন্ডগুলোর মোট স্কোর থাকবে।"
    } else {
        "Deals fresh hands and restarts bidding for this round while keeping earlier rounds' cumulative scores."
    }
}

private fun deckImpactRows(kind: DeckActionKind, str: UiStrings, isBn: Boolean): List<Pair<String, String>> =
    when (kind) {
        DeckActionKind.RESHUFFLE_REMAINING -> if (isBn) {
            listOf(
                str.impactScoreLabel to "অপরিবর্তিত থাকবে",
                str.impactTricksLabel to "অপরিবর্তিত থাকবে",
                str.impactBidsLabel to "অপরিবর্তিত থাকবে",
                str.impactTurnLabel to "একই খেলোয়াড়ের চাল থাকবে",
            )
        } else {
            listOf(
                str.impactScoreLabel to "Kept as is",
                str.impactTricksLabel to "Kept as is",
                str.impactBidsLabel to "Kept as is",
                str.impactTurnLabel to "Same player keeps turn",
            )
        }
        DeckActionKind.REDEAL_ROUND -> if (isBn) {
            listOf(
                str.impactScoreLabel to "আগের রাউন্ডের স্কোর থাকবে",
                str.impactTricksLabel to "০-এ রিসেট হবে",
                str.impactBidsLabel to "নতুন করে কল করতে হবে",
                str.impactTurnLabel to "রাউন্ডের প্রথম খেলোয়াড় শুরু করবেন",
            )
        } else {
            listOf(
                str.impactScoreLabel to "Prior rounds kept",
                str.impactTricksLabel to "Reset to 0",
                str.impactBidsLabel to "Cleared for new bidding",
                str.impactTurnLabel to "Resets to round leader",
            )
        }
    }
