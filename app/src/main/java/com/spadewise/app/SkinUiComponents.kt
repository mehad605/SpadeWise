package com.spadewise.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinDefinition

/**
 * Primary skin-tokenized call-to-action button honoring 48dp minimum touch target and tactile press scale.
 */
@Composable
fun SpadePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    reduceMotion: Boolean = false,
    tag: String = "",
) {
    val skin = LocalSkinTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) skin.motion.pressScale else 1f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 100),
        label = "primary_btn_scale",
    )
    val shape = RoundedCornerShape(skin.radii.button)
    Box(
        modifier = modifier
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .defaultMinSize(minWidth = skin.sizes.touchTargetMin, minHeight = skin.sizes.touchTargetMin)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(shape)
            .background(skin.colors.accentPrimary)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics {
                role = Role.Button
                contentDescription = text
            }
            .padding(horizontal = skin.spacing.lg, vertical = skin.spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = skin.typography.labelMedium.copy(color = skin.colors.onAccentPrimary),
            maxLines = 1,
        )
    }
}

/**
 * Outlined secondary skin-tokenized button (48dp touch target, hairline skin border).
 */
@Composable
fun SpadeSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    tag: String = "",
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.button)
    val bg = if (highlighted) skin.colors.accentMuted else skin.colors.surfaceRaised
    val borderColor = if (highlighted) skin.colors.accentPrimary else skin.colors.borderSubtle
    Box(
        modifier = modifier
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .defaultMinSize(minWidth = skin.sizes.touchTargetMin, minHeight = skin.sizes.touchTargetMin)
            .clip(shape)
            .background(bg)
            .border(width = skin.sizes.strokeHairline, color = borderColor, shape = shape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = text
            }
            .padding(horizontal = skin.spacing.md, vertical = skin.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
            maxLines = 1,
        )
    }
}

/**
 * Selectable token chip with >= 48dp touch target and explicit selected semantics.
 */
@Composable
fun SpadeChoiceChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "",
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    val bg = if (isSelected) skin.colors.accentPrimary else skin.colors.surfaceRaised
    val fg = if (isSelected) skin.colors.onAccentPrimary else skin.colors.textPrimary
    val borderColor = if (isSelected) skin.colors.accentPrimary else skin.colors.borderSubtle
    Box(
        modifier = modifier
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .defaultMinSize(minWidth = skin.sizes.touchTargetMin, minHeight = skin.sizes.touchTargetMin)
            .clip(shape)
            .background(bg)
            .border(width = skin.sizes.strokeHairline, color = borderColor, shape = shape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                selected = isSelected
                contentDescription = label
            }
            .padding(horizontal = skin.spacing.md, vertical = skin.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = skin.typography.labelMedium.copy(color = fg),
            maxLines = 1,
        )
    }
}

/**
 * Clean toggle row with 48dp hit target, accessible state announcement, and no generic Material chrome clash.
 */
@Composable
fun SpadeToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "",
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Row(
        modifier = modifier
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .fillMaxWidth()
            .defaultMinSize(minHeight = skin.sizes.touchTargetMin)
            .clip(shape)
            .clickable { onCheckedChange(!checked) }
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                stateDescription = if (checked) "On" else "Off"
            }
            .padding(vertical = skin.spacing.sm, horizontal = skin.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = skin.spacing.md),
            verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
        ) {
            BasicText(
                text = title,
                style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
            )
            BasicText(
                text = subtitle,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
            )
        }
        val pillShape = RoundedCornerShape(skin.radii.badge)
        Box(
            modifier = Modifier
                .clip(pillShape)
                .background(if (checked) skin.colors.accentPrimary else skin.colors.surfaceInset)
                .border(
                    width = skin.sizes.strokeHairline,
                    color = if (checked) skin.colors.accentPrimary else skin.colors.borderSubtle,
                    shape = pillShape,
                )
                .padding(horizontal = skin.spacing.md, vertical = skin.spacing.xs),
        ) {
            BasicText(
                text = if (checked) "ON" else "OFF",
                style = skin.typography.tabularValue.copy(
                    color = if (checked) skin.colors.onAccentPrimary else skin.colors.textSecondary,
                ),
            )
        }
    }
}

/**
 * Quiet surface container (never nested inside another panel; obeys concentric radii and hairline borders).
 */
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

/** Section heading without AI-slop eyebrow kickers or decorative numbers. */
@Composable
fun SpadeSectionHeading(text: String, modifier: Modifier = Modifier) {
    val skin = LocalSkinTokens.current
    BasicText(
        text = text,
        style = skin.typography.sectionTitle.copy(color = skin.colors.textPrimary),
        modifier = modifier.padding(top = skin.spacing.sm),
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
        BasicText(
            text = label,
            style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
        )
        trailing()
    }
}
