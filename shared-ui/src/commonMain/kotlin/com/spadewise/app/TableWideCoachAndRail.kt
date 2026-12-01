package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.spadewise.skins.CoachPanelPlacement
import com.spadewise.skins.LocalSkinTokens

/** Segmented progress rail visualizing tricks won vs. bid target and overtrick tolerance. */
@Composable
internal fun TrickCounterRail(
    won: Int,
    call: Int?,
    handSize: Int,
    overTolerance: Int,
    str: UiStrings,
    modifier: Modifier = Modifier,
) {
    if (handSize <= 0) return
    val skin = LocalSkinTokens.current
    val slotShape = RoundedCornerShape(skin.radii.badge)
    val railDesc = str.digits("$won of ${call ?: "-"} ($handSize)")

    Row(
        modifier = modifier
            .testTag("trick_counter_rail")
            .fillMaxWidth()
            .semantics { contentDescription = railDesc },
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in 0 until handSize) {
            val isFilled = index < won
            val isCallTarget = call != null && call in 1..handSize && index == call - 1
            val fillColor = when {
                !isFilled -> skin.colors.surfaceInset
                call == null || index < call -> skin.colors.accentPrimary
                index < call + overTolerance -> skin.colors.statusSuccess
                else -> skin.colors.statusDanger
            }
            val borderColor = if (isCallTarget) skin.colors.accentPrimary else skin.colors.borderSubtle
            val borderWidth = if (isCallTarget) skin.sizes.strokeMedium else skin.sizes.strokeHairline

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(skin.sizes.trickRailSlotHeight)
                    .clip(slotShape)
                    .background(fillColor)
                    .border(width = borderWidth, color = borderColor, shape = slotShape),
            )
        }
    }
}

/** Persistent sidecar Coach panel rendered beside the table on wide viewports. */
@Composable
internal fun WideCoachSidePanel(
    state: AppUiState,
    str: UiStrings,
    onIntent: (AppIntent) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.sheet)
    val placementTag = if (skin.coachPanelPlacement == CoachPanelPlacement.LEFT_SIDECAR) {
        "coach_panel_left"
    } else {
        "coach_panel_right"
    }

    Column(
        modifier = modifier
            .testTag("wide_coach_side_panel")
            .width(skin.sizes.coachSidePanelWidth)
            .fillMaxHeight()
            .clip(shape)
            .background(skin.colors.surfaceOverlay)
            .border(width = skin.sizes.strokeMedium, color = skin.colors.borderStrong, shape = shape)
            .padding(skin.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
    ) {
        Row(
            modifier = Modifier
                .testTag(placementTag)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.tutorSheetTitle,
                style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = skin.spacing.sm),
            )
            SpadeSecondaryButton(
                text = str.hideCoachBtn,
                onClick = onCollapse,
                tag = "btn_collapse_wide_coach",
            )
        }

        if (state.learningMode == LearningMode.QUIZ && state.quizComparison == null) {
            QuizHiddenSidePanelBody(
                str = str,
                onOpenCheatCard = { onIntent(AppIntent.ToggleCheatCard) },
            )
        } else {
            ExplanationLevelSelectorRow(
                selectedLevel = state.explanationLevel,
                str = str,
                onSelect = { onIntent(AppIntent.SetExplanationLevel(it)) },
            )
            TutorDrawerScrollBody(
                explanation = state.activeExplanation,
                str = str,
                showDetailedMath = state.showDetailedMath,
                reduceMotion = state.reduceMotion,
                onToggleDetailedMath = { onIntent(AppIntent.ToggleDetailedMath) },
                explanationLevel = state.explanationLevel,
                selectedStepIndex = state.selectedMathStepIndex,
                showWorkedExample = state.showWorkedExample,
                activeTooltipTermId = state.activeTooltipTermId,
                lastTrickOutcome = state.lastTrickOutcome,
                locale = state.locale,
                onSelectStep = { onIntent(AppIntent.SelectMathStep(it)) },
                onToggleWorkedExample = { onIntent(AppIntent.ToggleWorkedExample) },
                onOpenCheatCard = { onIntent(AppIntent.ToggleCheatCard) },
                onToggleTooltip = { onIntent(AppIntent.OpenGlossaryTooltip(it)) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun QuizHiddenSidePanelBody(str: UiStrings, onOpenCheatCard: () -> Unit) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = Modifier
            .testTag("wide_coach_quiz_guard")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .border(width = skin.sizes.strokeHairline, color = skin.colors.borderSubtle, shape = shape)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
    ) {
        BasicText(
            text = str.quizSidePanelHiddenHint,
            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
        )
        SpadeSecondaryButton(
            text = str.cheatCardBtn,
            onClick = onOpenCheatCard,
            tag = "btn_wide_quiz_cheat_card",
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
