package com.spadewise.app

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.spadewise.cards.ProceduralTableSurface
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.explain.ExplanationSectionKey
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.tutor.MoveReview
import kotlin.math.round

/**
 * Post-Game Review screen listing 3 visual summary stats, clear move cards,
 * and smoothly animated plain-language "Why?" breakdowns in English or Bangla.
 */
@Composable
fun ReviewScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val str = UiStringsCatalog.forLocale(state.locale)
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = skin.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpadeLanguageToggle(
                            locale = state.locale,
                            onSelect = { onIntent(AppIntent.SetLocale(it)) },
                        )
                        SpadeSecondaryButton(
                            text = str.backBtn,
                            onClick = { onIntent(AppIntent.NavigateBack) },
                            tag = "btn_review_back",
                        )
                    }
                    BasicText(
                        text = str.postGameReviewTitle,
                        style = skin.typography.displayTitle.copy(color = skin.colors.textPrimary),
                    )
                }
            }

            item(key = "review_summary") {
                SpadePanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                    ) {
                        ReviewStatTile(
                            label = str.movesStat,
                            value = str.digits(state.reviewItems.size.toString()),
                            valueColor = skin.colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        ReviewStatTile(
                            label = str.mistakesStat,
                            value = str.digits((blunders + inaccuracies).toString()),
                            valueColor = if (blunders > 0) skin.colors.statusDanger else skin.colors.statusSuccess,
                            modifier = Modifier.weight(1f),
                        )
                        ReviewStatTile(
                            label = str.ptsCostStat,
                            value = str.digits(totalEvLoss.toString()),
                            valueColor = skin.colors.accentPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SpadeScrollableChipRow {
                        ReviewFilter.entries.forEach { f ->
                            SpadeChoiceChip(
                                label = str.reviewFilterLabel(f),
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
                            text = str.reviewEmpty,
                            style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                        )
                    }
                }
            } else {
                items(items = filtered, key = { it.stepIndex }) { review ->
                    ReviewMoveCard(
                        review = review,
                        expanded = state.expandedReviewStep == review.stepIndex,
                        names = names,
                        state = state,
                        str = str,
                        onToggle = { onIntent(AppIntent.ToggleReviewDetail(review.stepIndex)) },
                    )
                }
            }
            item(key = "review_bottom_spacer") {
                Box(modifier = Modifier.padding(bottom = skin.spacing.lg))
            }
        }
    }
}

@Composable
private fun ReviewMoveCard(
    review: MoveReview,
    expanded: Boolean,
    names: List<String>,
    state: AppUiState,
    str: UiStrings,
    onToggle: () -> Unit,
) {
    val skin = LocalSkinTokens.current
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
            val moveLabel = if (review.trickNumber == 0) str.callWord else "${str.trickLabel} ${review.trickNumber}"
            SpadePillBadge(
                text = str.digits("${str.roundLabel} ${review.roundNumber} · $moveLabel"),
                containerColor = skin.colors.surfaceInset,
                contentColor = statusColor,
            )
            SpadeSecondaryButton(
                text = if (expanded) str.hideWhyBtn else str.whyBtn,
                onClick = onToggle,
                highlighted = expanded,
                tag = "btn_review_why_${review.stepIndex}",
            )
        }
        BasicText(
            text = str.digits(ExplanationBuilder.formatReview(review, names, state.locale)),
            style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
        )
        SpadeAnimatedReveal(visible = expanded, reduceMotion = state.reduceMotion) {
            val formatted = ExplanationBuilder.format(
                review.insight,
                names,
                state.locale,
                level = state.explanationLevel,
            )
            Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.sm)) {
                SpadeDivider()
                BasicText(
                    text = str.digits(formatted.simpleReason),
                    style = skin.typography.bodyPrimary.copy(color = skin.colors.accentPrimary),
                )
                val reviewKeys = setOf(
                    ExplanationSectionKey.GUARANTEED_VS_PROBABLE,
                    ExplanationSectionKey.TURN_ORDER,
                )
                formatted.sections
                    .filter { it.key in reviewKeys }
                    .forEach { sec ->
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
            }
        }
    }
}

@Composable
private fun ReviewStatTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = modifier
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .padding(horizontal = skin.spacing.sm, vertical = skin.spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
    ) {
        BasicText(
            text = value,
            style = skin.typography.screenHeading.copy(color = valueColor),
            maxLines = 1,
        )
        BasicText(
            text = label,
            style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
            maxLines = 1,
        )
    }
}

/**
 * Offline Call Bridge strategy & terminology Guide screen (English & Bangla).
 */
@Composable
fun GlossaryScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val str = UiStringsCatalog.forLocale(state.locale)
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = skin.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpadeLanguageToggle(
                            locale = state.locale,
                            onSelect = { onIntent(AppIntent.SetLocale(it)) },
                        )
                        SpadeSecondaryButton(
                            text = str.backBtn,
                            onClick = { onIntent(AppIntent.NavigateBack) },
                            tag = "btn_glossary_back",
                        )
                    }
                    BasicText(
                        text = str.glossary,
                        style = skin.typography.displayTitle.copy(color = skin.colors.textPrimary),
                    )
                }
            }

            items(items = entries, key = { it.id }) { entry ->
                SpadePanel {
                    BasicText(
                        text = entry.term,
                        style = skin.typography.sectionTitle.copy(color = skin.colors.accentPrimary),
                    )
                    if (entry.oneSentenceTooltip != entry.summary) {
                        BasicText(
                            text = str.digits(entry.oneSentenceTooltip),
                            style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
                        )
                    }
                    BasicText(
                        text = entry.summary,
                        style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
                    )
                    BasicText(
                        text = "${str.examplePrefix}: ${entry.example}",
                        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                    )
                }
            }
            item(key = "glossary_bottom_spacer") {
                Box(modifier = Modifier.padding(bottom = skin.spacing.lg))
            }
        }
    }
}
