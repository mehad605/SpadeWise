package com.spadewise.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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

/**
 * Primary skin-tokenized call-to-action button honoring 48dp minimum touch target and spring press feedback.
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
        animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMedium),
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
        BilingualText(
            text = text,
            style = skin.typography.labelMedium.copy(color = skin.colors.onAccentPrimary),
            maxLines = 1,
        )
    }
}

/**
 * Outlined secondary skin-tokenized button (48dp touch target, animated highlight & tactile press).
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) skin.motion.pressScale else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "secondary_btn_scale",
    )
    val shape = RoundedCornerShape(skin.radii.button)
    val bg by animateColorAsState(
        targetValue = if (highlighted) skin.colors.accentMuted else skin.colors.surfaceRaised,
        animationSpec = tween(160),
        label = "secondary_btn_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) skin.colors.accentPrimary else skin.colors.borderSubtle,
        animationSpec = tween(160),
        label = "secondary_btn_border",
    )
    Box(
        modifier = modifier
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .defaultMinSize(minWidth = skin.sizes.touchTargetMin, minHeight = skin.sizes.touchTargetMin)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            .border(width = skin.sizes.strokeHairline, color = borderColor, shape = shape)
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
            .padding(horizontal = skin.spacing.md, vertical = skin.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        BilingualText(
            text = text,
            style = skin.typography.labelMedium.copy(color = skin.colors.textPrimary),
            maxLines = 1,
        )
    }
}

/**
 * Selectable token chip with >= 48dp touch target, smooth animated selection color, and semantics.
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
    val bg by animateColorAsState(
        targetValue = if (isSelected) skin.colors.accentPrimary else skin.colors.surfaceRaised,
        animationSpec = tween(180),
        label = "chip_bg",
    )
    val fg by animateColorAsState(
        targetValue = if (isSelected) skin.colors.onAccentPrimary else skin.colors.textPrimary,
        animationSpec = tween(180),
        label = "chip_fg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) skin.colors.accentPrimary else skin.colors.borderSubtle,
        animationSpec = tween(180),
        label = "chip_border",
    )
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
        BilingualText(
            text = label,
            style = skin.typography.labelMedium.copy(color = fg),
            maxLines = 1,
        )
    }
}

/**
 * Clean toggle row with 48dp hit target, animated state pill, and accessible switch semantics.
 */
@Composable
fun SpadeToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onLabel: String = "ON",
    offLabel: String = "OFF",
    tag: String = "",
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    val pillBg by animateColorAsState(
        targetValue = if (checked) skin.colors.accentPrimary else skin.colors.surfaceInset,
        animationSpec = tween(160),
        label = "toggle_bg",
    )
    val pillFg by animateColorAsState(
        targetValue = if (checked) skin.colors.onAccentPrimary else skin.colors.textSecondary,
        animationSpec = tween(160),
        label = "toggle_fg",
    )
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
            BilingualText(
                text = title,
                style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
            )
            BilingualText(
                text = subtitle,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
            )
        }
        val pillShape = RoundedCornerShape(skin.radii.badge)
        Box(
            modifier = Modifier
                .clip(pillShape)
                .background(pillBg)
                .border(
                    width = skin.sizes.strokeHairline,
                    color = if (checked) skin.colors.accentPrimary else skin.colors.borderSubtle,
                    shape = pillShape,
                )
                .padding(horizontal = skin.spacing.md, vertical = skin.spacing.xs),
        ) {
            BasicText(
                text = if (checked) onLabel else offLabel,
                style = skin.typography.tabularValue.copy(color = pillFg),
            )
        }
    }
}
