package com.spadewise.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import com.spadewise.engine.GameState
import com.spadewise.skins.LocalSkinTokens

/** Animated host for Scoreboard, Table Options sheet, and bottom-gliding Tutor "Why?" drawer. */
@Composable
internal fun TableOverlaysHost(
    state: AppUiState,
    gs: GameState,
    names: List<String>,
    str: UiStrings,
    onIntent: (AppIntent) -> Unit,
) {
    val skin = LocalSkinTokens.current
    val animMs = if (state.reduceMotion) 0 else 220

    AnimatedVisibility(
        visible = state.showScoreboard,
        enter = fadeIn(tween(animMs)) + scaleIn(tween(animMs), initialScale = 0.94f),
        exit = fadeOut(tween(animMs / 2)) + scaleOut(tween(animMs / 2), targetScale = 0.96f),
    ) {
        ModalScrim(onDismiss = { onIntent(AppIntent.ToggleScoreboard) }) {
            ScoreboardOverlay(
                gs = gs,
                names = names,
                str = str,
                onClose = { onIntent(AppIntent.ToggleScoreboard) },
            )
        }
    }

    AnimatedVisibility(
        visible = state.showTableMenu,
        enter = fadeIn(tween(animMs)) + scaleIn(tween(animMs), initialScale = 0.94f),
        exit = fadeOut(tween(animMs / 2)) + scaleOut(tween(animMs / 2), targetScale = 0.96f),
    ) {
        ModalScrim(onDismiss = { onIntent(AppIntent.ToggleTableMenu) }) {
            TableOptionsSheet(state = state, str = str, onIntent = onIntent)
        }
    }

    AnimatedVisibility(
        visible = state.tutorDrawerExpanded,
        enter = fadeIn(tween(animMs)) + slideInVertically(tween(animMs)) { it / 3 },
        exit = fadeOut(tween(animMs / 2)) + slideOutVertically(tween(animMs)) { it / 3 },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(skin.colors.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onIntent(AppIntent.ToggleTutorDrawer) },
                    ),
            )
            TutorInsightDrawer(
                explanation = state.activeExplanation,
                str = str,
                showDetailedMath = state.showDetailedMath,
                reduceMotion = state.reduceMotion,
                onToggleDetailedMath = { onIntent(AppIntent.ToggleDetailedMath) },
                onClose = { onIntent(AppIntent.ToggleTutorDrawer) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(skin.spacing.md)
                    .fillMaxHeight(0.82f),
            )
        }
    }
}

@Composable
private fun ModalScrim(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val skin = LocalSkinTokens.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(skin.colors.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        Box(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(skin.spacing.lg)
                .pointerInput(Unit) { detectTapGestures {} },
        ) {
            content()
        }
    }
}

/** Localized Scoreboard overlay shown from the Table screen. */
@Composable
internal fun ScoreboardOverlay(
    gs: GameState,
    names: List<String>,
    str: UiStrings,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    SpadePanel(modifier = modifier.testTag("scoreboard_overlay")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.scoreboardTitle,
                style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
            )
            SpadeSecondaryButton(text = str.closeBtn, onClick = onClose, tag = "btn_close_scores")
        }
        SpadeDivider()
        for (seat in 0 until gs.ruleSet.playerCount) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = names.getOrElse(seat) { "${str.seatPrefix} ${seat + 1}" },
                    style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
                )
                val callStr = gs.calls[seat]?.toString() ?: str.waitingBid
                val scoreRow = str.digits(
                    "${str.callWord} $callStr · " +
                        "${str.wonWord} ${gs.tricksWon[seat]} · ${str.totalWord} ${gs.cumulativeScores[seat]}",
                )
                BasicText(
                    text = scoreRow,
                    style = skin.typography.tabularValue.copy(color = skin.colors.accentPrimary),
                )
            }
        }
    }
}

/**
 * Clean Table Options sheet consolidating deck skin switching, language toggle,
 * accessibility toggles, and Guide navigation out of the primary Table bar.
 */
@Composable
internal fun TableOptionsSheet(
    state: AppUiState,
    str: UiStrings,
    onIntent: (AppIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    SpadePanel(modifier = modifier.testTag("table_options_sheet")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.optionsTitle,
                style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
            )
            SpadeSecondaryButton(
                text = str.closeBtn,
                onClick = { onIntent(AppIntent.ToggleTableMenu) },
                tag = "btn_close_table_menu",
            )
        }
        SpadeDivider()

        SpadeLabeledRow(label = str.languageTitle) {
            SpadeLanguageToggle(
                locale = state.locale,
                onSelect = { onIntent(AppIntent.SetLocale(it)) },
            )
        }

        SkinGalleryStrip(
            title = str.deckStyle,
            selectedSkinId = state.skinId,
            onSelect = { onIntent(AppIntent.SelectSkin(it)) },
        )

        SpadeDivider()

        SpadeToggleRow(
            title = str.fourColorTitle,
            subtitle = str.fourColorSub,
            checked = state.fourColorDeck,
            onCheckedChange = { onIntent(AppIntent.SetFourColorDeck(it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "menu_four_color",
        )
        SpadeToggleRow(
            title = str.reduceMotionTitle,
            subtitle = str.reduceMotionSub,
            checked = state.reduceMotion,
            onCheckedChange = { onIntent(AppIntent.SetReduceMotion(it)) },
            onLabel = str.toggleOn,
            offLabel = str.toggleOff,
            tag = "menu_reduce_motion",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        ) {
            SpadeSecondaryButton(
                text = str.glossary,
                onClick = { onIntent(AppIntent.OpenGlossary) },
                tag = "btn_table_glossary",
                modifier = Modifier.weight(1f),
            )
            SpadeSecondaryButton(
                text = str.setupBtn,
                onClick = { onIntent(AppIntent.ReturnToSetup) },
                tag = "btn_menu_setup",
                modifier = Modifier.weight(1f),
            )
        }
    }
}
