package com.spadewise.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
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
 * Calm, progressive-disclosure Setup screen: 1-tap EN/বাংলা switcher, inviting hero CTA,
 * deck skin picker, learning mode selector, and quick presets with an expandable rules drawer.
 */
@Composable
fun SetupScreen(state: AppUiState, onIntent: (AppIntent) -> Unit, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val str = UiStringsCatalog.forLocale(state.locale)

    Box(modifier = modifier.fillMaxSize()) {
        ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = skin.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
        ) {
            item(key = "top_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = skin.spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpadeLanguageToggle(
                        locale = state.locale,
                        onSelect = { onIntent(AppIntent.SetLocale(it)) },
                    )
                    SpadeSecondaryButton(
                        text = str.glossary,
                        onClick = { onIntent(AppIntent.OpenGlossary) },
                        tag = "btn_glossary_top",
                    )
                }
            }

            item(key = "hero") {
                SetupHeroPanel(state = state, skin = skin, str = str, onIntent = onIntent)
            }

            item(key = "skins") {
                SkinGalleryStrip(
                    title = str.deckStyle,
                    selectedSkinId = state.skinId,
                    onSelect = { onIntent(AppIntent.SelectSkin(it)) },
                )
            }

            item(key = "learning") {
                LearningModeCard(state = state, str = str, onIntent = onIntent)
            }

            item(key = "match_setup") {
                MatchSetupAccordionCard(state = state, str = str, onIntent = onIntent)
            }

            if (state.matchHistory.isNotEmpty()) {
                item(key = "history") {
                    RecentMatchesPanel(history = state.matchHistory, str = str)
                }
            }

            item(key = "bottom_spacer") {
                Box(modifier = Modifier.padding(bottom = skin.spacing.lg))
            }
        }
    }
}

@Composable
private fun SetupHeroPanel(state: AppUiState, skin: SkinDefinition, str: UiStrings, onIntent: (AppIntent) -> Unit) {
    SpadePanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    text = str.appTitle,
                    style = skin.typography.displayTitle.copy(color = skin.colors.textPrimary),
                )
                BasicText(
                    text = str.appSubtitle,
                    style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                )
            }
            AnimatedContent(
                targetState = skin,
                contentKey = { it.id },
                transitionSpec = {
                    val dur = if (state.reduceMotion) 0 else 220
                    fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                },
                label = "hero_cards_skin",
            ) { previewSkin ->
                Row(horizontalArrangement = Arrangement.spacedBy(previewSkin.spacing.xs)) {
                    PlayingCardView(
                        card = Card(Suit.SPADES, Rank.ACE),
                        skin = previewSkin,
                        fourColorDeck = state.fourColorDeck,
                        reduceMotion = state.reduceMotion,
                        cardWidth = previewSkin.sizes.trickCardWidth,
                        cardHeight = previewSkin.sizes.trickCardHeight,
                        modifier = Modifier.graphicsLayer { rotationZ = -4f },
                    )
                    PlayingCardView(
                        card = null,
                        faceDown = true,
                        skin = previewSkin,
                        reduceMotion = state.reduceMotion,
                        cardWidth = previewSkin.sizes.trickCardWidth,
                        cardHeight = previewSkin.sizes.trickCardHeight,
                        modifier = Modifier.graphicsLayer { rotationZ = 5f },
                    )
                }
            }
        }

        SpadePrimaryButton(
            text = str.dealAndPlay,
            onClick = { onIntent(AppIntent.StartMatch) },
            reduceMotion = state.reduceMotion,
            tag = "btn_start_match_top",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = skin.spacing.xs),
        )
    }
}

@Composable
private fun LearningModeCard(state: AppUiState, str: UiStrings, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    SpadePanel {
        SpadeSectionHeading(str.learningModeTitle)
        SpadeScrollableChipRow {
            LearningMode.entries.forEach { mode ->
                SpadeChoiceChip(
                    label = str.learningLabel(mode),
                    isSelected = state.learningMode == mode,
                    onClick = { onIntent(AppIntent.SetLearningMode(mode)) },
                    tag = "mode_${mode.name}",
                )
            }
        }
        AnimatedContent(
            targetState = state.learningMode,
            transitionSpec = {
                val dur = if (state.reduceMotion) 0 else 180
                fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
            },
            label = "learning_mode_desc",
        ) { mode ->
            BasicText(
                text = str.learningDesc(mode),
                style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
            )
        }
        SpadeDivider()
        ExplanationLevelSelectorRow(
            selectedLevel = state.explanationLevel,
            str = str,
            onSelect = { onIntent(AppIntent.SetExplanationLevel(it)) },
        )
    }
}

@Composable
private fun MatchSetupAccordionCard(state: AppUiState, str: UiStrings, onIntent: (AppIntent) -> Unit) {
    val skin = LocalSkinTokens.current
    val presets = listOf(
        GamePreset.CLASSIC_4P to str.presetClassic,
        GamePreset.QUICK_3RD to str.presetQuick,
        GamePreset.STRICT_EXACT to str.presetStrict,
    )
    SpadePanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpadeSectionHeading(str.gameSetupTitle)
            SpadePillBadge(
                text = str.ruleSummary(state.ruleSet, state.locale),
                containerColor = skin.colors.surfaceInset,
                contentColor = skin.colors.accentPrimary,
            )
        }

        SpadeScrollableChipRow {
            presets.forEach { (preset, label) ->
                val isActive = state.ruleSet == preset.toRuleSet()
                SpadeChoiceChip(
                    label = label,
                    isSelected = isActive,
                    onClick = { onIntent(AppIntent.ApplyPreset(preset)) },
                    tag = "preset_${preset.name}",
                )
            }
        }

        SpadeDivider()
        SpadeSectionHeading(str.aiStrengthTitle)
        SpadeScrollableChipRow {
            AiDifficulty.entries.forEach { difficulty ->
                SpadeChoiceChip(
                    label = str.aiDifficultyLabel(difficulty),
                    isSelected = state.aiDifficulty == difficulty,
                    onClick = { onIntent(AppIntent.SetAiDifficulty(difficulty)) },
                    tag = "ai_difficulty_${difficulty.name}",
                )
            }
        }

        SpadeSecondaryButton(
            text = if (state.showCustomizeRules) str.customizeRulesHide else str.customizeRulesShow,
            onClick = { onIntent(AppIntent.ToggleCustomizeRules) },
            highlighted = state.showCustomizeRules,
            tag = "btn_toggle_customize_rules",
            modifier = Modifier.fillMaxWidth(),
        )

        SpadeAnimatedReveal(visible = state.showCustomizeRules, reduceMotion = state.reduceMotion) {
            Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.md)) {
                SpadeDivider()
                SeatsConfigurationSection(state = state, str = str, onIntent = onIntent)
                SpadeDivider()
                RuleSetCoreSection(
                    rules = state.ruleSet,
                    str = str,
                    locale = state.locale,
                    onUpdate = { onIntent(AppIntent.UpdateRuleSet(it)) },
                )
                SpadeDivider()
                RuleSetTogglesSection(state = state, str = str, onIntent = onIntent)
            }
        }
    }
}

@Composable
internal fun SkinGalleryStrip(title: String, selectedSkinId: String, onSelect: (String) -> Unit) {
    val activeSkin = LocalSkinTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(activeSkin.spacing.sm)) {
        SpadeSectionHeading(title)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(activeSkin.spacing.sm),
        ) {
            SkinRegistry.allSkins.forEach { candidate ->
                val isSelected = candidate.id == selectedSkinId
                val shape = RoundedCornerShape(activeSkin.radii.chip)
                val bg by animateColorAsState(
                    targetValue = if (isSelected) activeSkin.colors.accentMuted else activeSkin.colors.surfaceRaised,
                    animationSpec = tween(180),
                    label = "skin_chip_bg",
                )
                val borderCol by animateColorAsState(
                    targetValue = if (isSelected) activeSkin.colors.accentPrimary else activeSkin.colors.borderSubtle,
                    animationSpec = tween(180),
                    label = "skin_chip_border",
                )
                Row(
                    modifier = Modifier
                        .testTag("skin_option_${candidate.id}")
                        .defaultMinSize(minHeight = activeSkin.sizes.touchTargetMin)
                        .clip(shape)
                        .background(bg)
                        .border(
                            width = if (isSelected) activeSkin.sizes.strokeMedium else activeSkin.sizes.strokeHairline,
                            color = borderCol,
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
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(activeSkin.spacing.xxs),
                        ) {
                            val w = size.width
                            val h = size.height
                            val spade = Path().apply {
                                moveTo(w * 0.50f, h * 0.08f)
                                cubicTo(w * 0.88f, h * 0.42f, w * 0.94f, h * 0.68f, w * 0.72f, h * 0.76f)
                                cubicTo(w * 0.60f, h * 0.80f, w * 0.54f, h * 0.72f, w * 0.53f, h * 0.67f)
                                lineTo(w * 0.63f, h * 0.92f)
                                lineTo(w * 0.37f, h * 0.92f)
                                lineTo(w * 0.47f, h * 0.67f)
                                cubicTo(w * 0.46f, h * 0.72f, w * 0.40f, h * 0.80f, w * 0.28f, h * 0.76f)
                                cubicTo(w * 0.06f, h * 0.68f, w * 0.12f, h * 0.42f, w * 0.50f, h * 0.08f)
                                close()
                            }
                            drawPath(path = spade, color = candidate.colors.spadeInk)
                        }
                    }
                    BasicText(
                        text = candidate.displayName,
                        style = activeSkin.typography.labelMedium.copy(
                            color = activeSkin.colors.textPrimary,
                            fontFamily = activeSkin.typography.monoFamily,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
