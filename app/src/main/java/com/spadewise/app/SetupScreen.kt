package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.spadewise.cards.PlayingCardView
import com.spadewise.cards.ProceduralTableSurface
import com.spadewise.engine.Card
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinDefinition
import com.spadewise.skins.SkinRegistry

/**
 * Setup & Skin Studio screen configuring every [com.spadewise.engine.RuleSet] parameter,
 * seat assignment, learning mode, accessibility options, and live physical-deck skin preview.
 */
@Composable
fun SetupScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val rules = state.ruleSet

    Box(modifier = modifier.fillMaxSize()) {
        ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = skin.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
        ) {
            item(key = "hero") {
                SetupHeroHeader(state = state, skin = skin, onIntent = onIntent)
            }

            item(key = "skins") {
                SkinGalleryStrip(
                    selectedSkinId = state.skinId,
                    onSelect = { onIntent(AppIntent.SelectSkin(it)) },
                )
            }

            item(key = "learning") {
                SpadePanel {
                    SpadeSectionHeading("Teaching mode")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                    ) {
                        LearningMode.entries.forEach { mode ->
                            SpadeChoiceChip(
                                label = mode.label,
                                isSelected = state.learningMode == mode,
                                onClick = { onIntent(AppIntent.SetLearningMode(mode)) },
                                tag = "mode_${mode.name}",
                            )
                        }
                    }
                    BasicText(
                        text = when (state.learningMode) {
                            LearningMode.PLAY -> "Play freely and tap Why? any time for full Tutor reasoning."
                            LearningMode.COACH -> "Live Tutor highlights the top call and card with EV reasoning."
                            LearningMode.QUIZ -> "Pick your call or card first, then compare EV loss against the Tutor."
                        },
                        style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                    )
                }
            }

            item(key = "seats") {
                SeatsConfigurationPanel(state = state, onIntent = onIntent)
            }

            item(key = "ruleset_core") {
                RuleSetCorePanel(rules = rules, onUpdate = { onIntent(AppIntent.UpdateRuleSet(it)) })
            }

            item(key = "ruleset_toggles") {
                RuleSetTogglesPanel(state = state, onIntent = onIntent)
            }

            if (state.matchHistory.isNotEmpty()) {
                item(key = "history") {
                    RecentMatchesPanel(history = state.matchHistory)
                }
            }

            item(key = "bottom_cta") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = skin.spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                ) {
                    SpadeSecondaryButton(
                        text = "Glossary",
                        onClick = { onIntent(AppIntent.OpenGlossary) },
                        tag = "btn_open_glossary",
                        modifier = Modifier.weight(0.38f),
                    )
                    SpadePrimaryButton(
                        text = "Deal & Play",
                        onClick = { onIntent(AppIntent.StartMatch) },
                        reduceMotion = state.reduceMotion,
                        tag = "btn_start_match",
                        modifier = Modifier.weight(0.62f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupHeroHeader(state: AppUiState, skin: SkinDefinition, onIntent: (AppIntent) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = skin.spacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = skin.spacing.md),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        ) {
            BasicText(
                text = "Call Bridge Tutor",
                style = skin.typography.displayTitle.copy(color = skin.colors.textPrimary),
            )
            BasicText(
                text = skin.tagline,
                style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm),
                modifier = Modifier.padding(top = skin.spacing.sm),
            ) {
                SpadePrimaryButton(
                    text = "Deal & Play",
                    onClick = { onIntent(AppIntent.StartMatch) },
                    reduceMotion = state.reduceMotion,
                    tag = "btn_start_match_top",
                )
                SpadeSecondaryButton(
                    text = "Glossary",
                    onClick = { onIntent(AppIntent.OpenGlossary) },
                    tag = "btn_glossary_top",
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs)) {
            PlayingCardView(
                card = Card(Suit.SPADES, Rank.ACE),
                skin = skin,
                fourColorDeck = state.fourColorDeck,
                reduceMotion = state.reduceMotion,
                cardWidth = skin.sizes.trickCardWidth,
                cardHeight = skin.sizes.trickCardHeight,
            )
            PlayingCardView(
                card = null,
                faceDown = true,
                skin = skin,
                reduceMotion = state.reduceMotion,
                cardWidth = skin.sizes.trickCardWidth,
                cardHeight = skin.sizes.trickCardHeight,
            )
        }
    }
}

@Composable
private fun SkinGalleryStrip(selectedSkinId: String, onSelect: (String) -> Unit) {
    val activeSkin = LocalSkinTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(activeSkin.spacing.sm)) {
        SpadeSectionHeading("Physical deck skin")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(activeSkin.spacing.sm),
        ) {
            SkinRegistry.allSkins.forEach { candidate ->
                val isSelected = candidate.id == selectedSkinId
                val shape = RoundedCornerShape(activeSkin.radii.chip)
                Row(
                    modifier = Modifier
                        .testTag("skin_option_${candidate.id}")
                        .defaultMinSize(minHeight = activeSkin.sizes.touchTargetMin)
                        .clip(shape)
                        .background(if (isSelected) activeSkin.colors.accentMuted else activeSkin.colors.surfaceRaised)
                        .border(
                            width = if (isSelected) activeSkin.sizes.strokeMedium else activeSkin.sizes.strokeHairline,
                            color = if (isSelected) activeSkin.colors.accentPrimary else activeSkin.colors.borderSubtle,
                            shape = shape,
                        )
                        .clickable { onSelect(candidate.id) }
                        .semantics {
                            role = Role.Button
                            selected = isSelected
                            contentDescription = "Deck skin ${candidate.displayName}"
                        }
                        .padding(horizontal = activeSkin.spacing.md, vertical = activeSkin.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(activeSkin.spacing.sm),
                ) {
                    Box(
                        modifier = Modifier
                            .size(activeSkin.sizes.swatchSize)
                            .clip(RoundedCornerShape(activeSkin.radii.badge))
                            .background(candidate.colors.cardStock)
                            .border(
                                width = activeSkin.sizes.strokeMedium,
                                color = candidate.colors.accentPrimary,
                                shape = RoundedCornerShape(activeSkin.radii.badge),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = Suit.SPADES.symbol,
                            style = candidate.typography.labelMedium.copy(color = candidate.colors.spadeInk),
                        )
                    }
                    BasicText(
                        text = candidate.displayName,
                        style = activeSkin.typography.labelMedium.copy(color = activeSkin.colors.textPrimary),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
