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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import com.spadewise.engine.RuleChangePlan
import com.spadewise.engine.RuleChangeTiming
import com.spadewise.engine.RuleConflict
import com.spadewise.engine.RuleConflictKind
import com.spadewise.engine.RuleRepairAction
import com.spadewise.engine.RuleSet
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens

/**
 * Full mid-game rule editor exposing all 14 [RuleSet] fields alongside live change timing badges
 * and explicit conflict repair actions.
 */
@Composable
internal fun MidGameRulesEditorOverlay(
    draft: RuleSet,
    plan: RuleChangePlan?,
    locale: ExplanationLocale,
    str: UiStrings,
    onUpdateDraft: (RuleSet) -> Unit,
    onApply: (Map<RuleConflictKind, RuleRepairAction>) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val repairs = remember { mutableStateMapOf<RuleConflictKind, RuleRepairAction>() }

    SpadePanel(
        modifier = modifier
            .testTag("mid_game_rules_overlay")
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.editRulesBtn,
                style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
            )
            SpadeSecondaryButton(
                text = str.cancelBtn,
                onClick = onCancel,
                tag = "btn_cancel_mid_game_rules",
            )
        }
        SpadeDivider()

        RuleSetCoreSection(
            rules = draft,
            str = str,
            locale = locale,
            onUpdate = { updated -> onUpdateDraft(sanitizeMidGameRuleDraft(updated)) },
        )

        MaxCallSelector(draft = draft, str = str, onUpdate = onUpdateDraft)
        MidGameRuleToggles(draft = draft, str = str, onUpdate = onUpdateDraft)

        if (plan != null && plan.diffs.isNotEmpty()) {
            SpadeDivider()
            RuleDiffSummaryList(plan = plan, str = str)
        }
        if (plan != null && plan.conflicts.isNotEmpty()) {
            SpadeDivider()
            RuleConflictRepairList(
                conflicts = plan.conflicts,
                selectedRepairs = repairs,
                str = str,
                onSelectRepair = { kind, action -> repairs[kind] = action },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        ) {
            SpadeSecondaryButton(
                text = str.cancelBtn,
                onClick = onCancel,
                tag = "btn_mid_game_cancel_footer",
                modifier = Modifier.weight(1f),
            )
            SpadePrimaryButton(
                text = str.applyRulesBtn,
                onClick = { onApply(repairs.toMap()) },
                tag = "btn_apply_mid_game_rules",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MaxCallSelector(draft: RuleSet, str: UiStrings, onUpdate: (RuleSet) -> Unit) {
    val skin = LocalSkinTokens.current
    BasicText(
        text = str.digits("${str.maxCallLabel}: ${draft.maxCall}"),
        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
    )
    SpadeScrollableChipRow {
        for (mc in draft.minCall..draft.handSize) {
            SpadeChoiceChip(
                label = str.digits(mc.toString()),
                isSelected = draft.maxCall == mc,
                onClick = { onUpdate(draft.copy(maxCall = mc)) },
                tag = "mid_max_call_$mc",
            )
        }
    }
}

@Composable
private fun MidGameRuleToggles(draft: RuleSet, str: UiStrings, onUpdate: (RuleSet) -> Unit) {
    val skin = LocalSkinTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
        SpadeToggleRow(
            title = str.followSuitTitle,
            subtitle = str.followSuitSub,
            checked = draft.mustFollowSuit,
            onCheckedChange = { onUpdate(draft.copy(mustFollowSuit = it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "mid_toggle_follow_suit",
        )
        SpadeToggleRow(
            title = str.trumpVoidTitle,
            subtitle = str.trumpVoidSub,
            checked = draft.mustTrumpWhenVoid,
            onCheckedChange = { onUpdate(draft.copy(mustTrumpWhenVoid = it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "mid_toggle_trump_void",
        )
        SpadeToggleRow(
            title = str.mustBeatTitle,
            subtitle = str.mustBeatSub,
            checked = draft.mustBeatCurrentWinner,
            onCheckedChange = { onUpdate(draft.copy(mustBeatCurrentWinner = it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "mid_toggle_must_beat",
        )
        SpadeToggleRow(
            title = str.redealTitle,
            subtitle = str.redealSub,
            checked = draft.redealEnabled,
            onCheckedChange = { onUpdate(draft.copy(redealEnabled = it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "mid_toggle_redeal",
        )
        SpadeToggleRow(
            title = str.exposeRemovedTitle,
            subtitle = str.exposeRemovedSub,
            checked = draft.exposeRemovedCards,
            onCheckedChange = { onUpdate(draft.copy(exposeRemovedCards = it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "mid_toggle_expose_removed",
        )
    }
}

@Composable
private fun RuleDiffSummaryList(plan: RuleChangePlan, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.badge)
    plan.diffs.forEach { diff ->
        val badgeColor = when (diff.timing) {
            RuleChangeTiming.IMMEDIATE -> skin.colors.statusSuccess
            RuleChangeTiming.NEXT_TRICK -> skin.colors.statusInfo
            RuleChangeTiming.NEXT_ROUND -> skin.colors.statusWarning
        }
        val timingLabel = when (diff.timing) {
            RuleChangeTiming.IMMEDIATE -> "IMMEDIATE"
            RuleChangeTiming.NEXT_TRICK -> "NEXT TRICK"
            RuleChangeTiming.NEXT_ROUND -> "NEXT ROUND"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(skin.colors.surfaceInset)
                .padding(horizontal = skin.spacing.sm, vertical = skin.spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.digits("${diff.fieldName}: ${diff.oldValue} -> ${diff.newValue}"),
                style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
                modifier = Modifier.weight(1f),
            )
            SpadePillBadge(
                text = timingLabel,
                containerColor = badgeColor,
                contentColor = skin.colors.onAccentPrimary,
            )
        }
    }
}

@Composable
private fun RuleConflictRepairList(
    conflicts: List<RuleConflict>,
    selectedRepairs: Map<RuleConflictKind, RuleRepairAction>,
    str: UiStrings,
    onSelectRepair: (RuleConflictKind, RuleRepairAction) -> Unit,
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    SpadeSectionHeading(str.conflictsHeading)
    conflicts.forEach { conflict ->
        val chosen = selectedRepairs[conflict.kind]?.takeIf { it in conflict.options } ?: conflict.defaultOption
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(skin.colors.surfaceInset)
                .border(skin.sizes.strokeHairline, skin.colors.statusWarning, shape)
                .padding(skin.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        ) {
            BasicText(
                text = str.digits(conflict.description),
                style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
            )
            SpadeScrollableChipRow {
                conflict.options.forEach { action ->
                    SpadeChoiceChip(
                        label = repairActionLabel(action),
                        isSelected = chosen == action,
                        onClick = { onSelectRepair(conflict.kind, action) },
                        tag = "repair_${conflict.kind.name}_${action.name}",
                    )
                }
            }
        }
    }
}

private fun sanitizeMidGameRuleDraft(updated: RuleSet): RuleSet {
    val dealt = updated.handSize
    val minC = updated.minCall.coerceIn(1, dealt)
    val maxC = updated.maxCall.coerceIn(minC, dealt)
    val starter = updated.startingPlayerIndex.coerceIn(0, updated.playerCount - 1)
    return updated.copy(minCall = minC, maxCall = maxC, startingPlayerIndex = starter)
}

private fun repairActionLabel(action: RuleRepairAction): String = when (action) {
    RuleRepairAction.APPLY_NEXT_ROUND -> "Apply Next Round"
    RuleRepairAction.REDEAL_NOW_WITH_NEW_RULES -> "Redeal Now"
    RuleRepairAction.CLAMP_EXISTING_CALLS -> "Clamp Calls"
    RuleRepairAction.RESTART_BIDDING -> "Restart Bidding"
    RuleRepairAction.END_AFTER_THIS_ROUND -> "End After Round"
    RuleRepairAction.RAISE_TARGET_ABOVE_CURRENT -> "Raise Target"
}
