package com.spadewise.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.spadewise.cards.ProceduralTableSurface
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.skins.LocalSkinTokens
import kotlin.math.round

/**
 * Post-Game Review screen listing per-move EV loss, flagged blunders, and expandable "Why?" detail.
 */
@Composable
fun ReviewScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val names = state.playerNames.take(state.ruleSet.playerCount)
    val blunders = state.reviewItems.count { it.isBlunder }
    val inaccuracies = state.reviewItems.count { it.isInaccuracy }
    val totalEvLoss = round(state.reviewItems.sumOf { it.evLoss } * 100.0) / 100.0
    val filtered = when (state.reviewFilter) {
        ReviewFilter.ALL -> state.reviewItems
        ReviewFilter.BLUNDERS -> state.reviewItems.filter { it.isBlunder }
        ReviewFilter.INACCURACIES -> state.reviewItems.filter { it.isInaccuracy }
    }

    Box(modifier = modifier.fillMaxSize()) {
        ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)

        LazyColumn(
            modifier = Modifier
                .testTag("review_screen_list")
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = skin.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
        ) {
            item(key = "review_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = skin.spacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "Post-Game Review",
                        style = skin.typography.displayTitle.copy(color = skin.colors.textPrimary),
                    )
                    SpadeSecondaryButton(
                        text = "Back",
                        onClick = { onIntent(AppIntent.NavigateBack) },
                        tag = "btn_review_back",
                    )
                }
            }

            item(key = "review_summary") {
                SpadePanel {
                    BasicText(
                        text = "Decisions: ${state.reviewItems.size} · Blunders: $blunders · " +
                            "Inaccuracies: $inaccuracies · Total EV loss: $totalEvLoss pts",
                        style = skin.typography.tabularValue.copy(color = skin.colors.accentPrimary),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
                        ReviewFilter.entries.forEach { f ->
                            SpadeChoiceChip(
                                label = f.label,
                                isSelected = state.reviewFilter == f,
                                onClick = { onIntent(AppIntent.SetReviewFilter(f)) },
                                tag = "review_filter_${f.name}",
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty_review") {
                    SpadePanel {
                        BasicText(
                            text = "No moves match this filter yet.",
                            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                        )
                    }
                }
            } else {
                items(items = filtered, key = { it.stepIndex }) { review ->
                    val expanded = state.expandedReviewStep == review.stepIndex
                    val statusColor = when {
                        review.isBlunder -> skin.colors.statusDanger
                        review.isInaccuracy -> skin.colors.statusWarning
                        else -> skin.colors.statusSuccess
                    }
                    SpadePanel {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val moveLabel = if (review.trickNumber == 0) "Call" else "Trick ${review.trickNumber}"
                            BasicText(
                                text = "Rd ${review.roundNumber} · $moveLabel",
                                style = skin.typography.tabularValue.copy(color = statusColor),
                            )
                            SpadeSecondaryButton(
                                text = if (expanded) "Hide why" else "Why?",
                                onClick = { onIntent(AppIntent.ToggleReviewDetail(review.stepIndex)) },
                                tag = "btn_review_why_${review.stepIndex}",
                            )
                        }
                        BasicText(
                            text = ExplanationBuilder.formatReview(review, names, state.locale),
                            style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
                        )
                        if (expanded) {
                            val formatted = ExplanationBuilder.format(review.insight, names, state.locale)
                            SpadeDivider()
                            formatted.sections.forEach { sec ->
                                Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs)) {
                                    BasicText(
                                        text = sec.heading,
                                        style = skin.typography.labelMedium.copy(color = skin.colors.accentPrimary),
                                    )
                                    BasicText(
                                        text = sec.body,
                                        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Offline Call Bridge strategy & terminology Glossary screen.
 */
@Composable
fun GlossaryScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val entries = ExplanationBuilder.glossary(state.locale)

    Box(modifier = modifier.fillMaxSize()) {
        ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)

        LazyColumn(
            modifier = Modifier
                .testTag("glossary_screen_list")
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = skin.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
        ) {
            item(key = "glossary_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = skin.spacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "Glossary",
                        style = skin.typography.displayTitle.copy(color = skin.colors.textPrimary),
                    )
                    SpadeSecondaryButton(
                        text = "Back",
                        onClick = { onIntent(AppIntent.NavigateBack) },
                        tag = "btn_glossary_back",
                    )
                }
            }

            items(items = entries, key = { it.id }) { entry ->
                SpadePanel {
                    BasicText(
                        text = entry.term,
                        style = skin.typography.sectionTitle.copy(color = skin.colors.accentPrimary),
                    )
                    BasicText(
                        text = entry.summary,
                        style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
                    )
                    BasicText(
                        text = "Example: ${entry.example}",
                        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                    )
                }
            }
        }
    }
}
