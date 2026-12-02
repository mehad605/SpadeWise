package com.spadewise.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinDefinition

/**
 * Compact segmented English / Bangla language toggle pill (1 tap from Setup, Table, or Review).
 */
@Composable
fun SpadeLanguageToggle(
    locale: ExplanationLocale,
    onSelect: (ExplanationLocale) -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    val outerShape = RoundedCornerShape(skin.radii.chip)
    Row(
        modifier = modifier
            .clip(outerShape)
            .background(skin.colors.surfaceInset)
            .border(skin.sizes.strokeHairline, skin.colors.borderSubtle, outerShape)
            .padding(skin.spacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LanguageSegment(
            label = "EN",
            isSelected = locale != ExplanationLocale.BN,
            onClick = { onSelect(ExplanationLocale.EN) },
            tag = "btn_lang_en",
        )
        LanguageSegment(
            label = "BN",
            isSelected = locale == ExplanationLocale.BN,
            onClick = { onSelect(ExplanationLocale.BN) },
            tag = "btn_lang_bn",
        )
    }
}

@Composable
private fun LanguageSegment(label: String, isSelected: Boolean, onClick: () -> Unit, tag: String) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.badge)
    val bg by animateColorAsState(
        targetValue = if (isSelected) skin.colors.accentPrimary else skin.colors.surfaceInset,
        animationSpec = tween(160),
        label = "lang_bg",
    )
    val fg by animateColorAsState(
        targetValue = if (isSelected) skin.colors.onAccentPrimary else skin.colors.textSecondary,
        animationSpec = tween(160),
        label = "lang_fg",
    )
    Box(
        modifier = Modifier
            .testTag(tag)
            .defaultMinSize(minWidth = skin.sizes.touchTargetMin, minHeight = skin.sizes.touchTargetMin)
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                selected = isSelected
                contentDescription = label
            }
            .padding(horizontal = skin.spacing.md, vertical = skin.spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = skin.typography.labelMedium.copy(
                color = fg,
                fontFamily = skin.typography.monoFamily,
            ),
            maxLines = 1,
        )
    }
}

/** Smoothly animated progressive-disclosure container respecting [reduceMotion]. */
@Composable
fun SpadeAnimatedReveal(visible: Boolean, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val dur = if (reduceMotion) 0 else 220
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(dur)) + expandVertically(tween(dur)),
        exit = fadeOut(tween(dur / 2)) + shrinkVertically(tween(dur)),
    ) {
        content()
    }
}

/** Sleek animated progress bar reading height and radii purely from [LocalSkinTokens]. */
@Composable
fun SpadeProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = LocalSkinTokens.current.colors.accentPrimary,
    reduceMotion: Boolean = false,
) {
    val skin = LocalSkinTokens.current
    val clamped = fraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 260),
        label = "progress_fill",
    )
    val shape = RoundedCornerShape(skin.radii.badge)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(skin.sizes.progressBarHeight)
            .clip(shape)
            .background(skin.colors.surfaceInset),
    ) {
        if (animated > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(fillColor),
            )
        }
    }
}

/** Compact pill badge used for action tags, statuses, and summaries. */
@Composable
fun SpadePillBadge(text: String, containerColor: Color, contentColor: Color, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.badge)
    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .padding(horizontal = skin.spacing.sm, vertical = skin.spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        BilingualText(
            text = text,
            style = skin.typography.labelSmall.copy(color = contentColor),
            maxLines = 1,
        )
    }
}

/** Quiet surface container (never nested inside another panel; obeys concentric radii and hairline borders). */
@Composable
fun SpadePanel(
    modifier: Modifier = Modifier,
    skin: SkinDefinition = LocalSkinTokens.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(skin.radii.sheet)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceRaised)
            .border(width = skin.sizes.strokeHairline, color = skin.colors.borderSubtle, shape = shape)
            .padding(skin.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
        content = content,
    )
}

/** Section heading without decorative clutter. */
@Composable
fun SpadeSectionHeading(text: String, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    BilingualText(
        text = text,
        style = skin.typography.sectionTitle.copy(color = skin.colors.textPrimary),
        modifier = modifier.padding(top = skin.spacing.xxs),
    )
}

/** Hairline horizontal divider sourced from skin border tokens. */
@Composable
fun SpadeDivider(modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(skin.sizes.dividerThickness)
            .background(skin.colors.borderSubtle),
    )
}

/** Horizontally scrollable full-width chip/button strip using skin spacing tokens. */
@Composable
fun SpadeScrollableChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val skin = LocalSkinTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        content = content,
    )
}

/** Full-width label + trailing control row aligned vertically with skin typography. */
@Composable
fun SpadeLabeledRow(label: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    val skin = LocalSkinTokens.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BilingualText(
            text = label,
            style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
        )
        trailing()
    }
}
