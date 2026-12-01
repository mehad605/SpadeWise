package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.explain.ExplanationLocale
import com.spadewise.explain.GlossaryEntry
import com.spadewise.skins.LocalSkinTokens

/**
 * Renders keyboard-focusable and tappable term pills for glossary concepts appearing in [text],
 * plus an accessible 1-sentence tooltip card when one is open.
 */
@Composable
internal fun GlossaryTermChipsRow(
    text: String,
    locale: ExplanationLocale,
    activeTermId: String?,
    str: UiStrings,
    onToggleTerm: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val allEntries = ExplanationBuilder.glossary(locale)
    val matched = remember(text, locale) { findMatchedEntries(text, allEntries) }
    if (matched.isEmpty()) return
    val skin = LocalSkinTokens.current
    val activeEntry = activeTermId?.let { id -> allEntries.firstOrNull { it.id == id } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(skin.spacing.xs),
        ) {
            matched.forEach { entry ->
                val isOpen = activeTermId == entry.id
                GlossaryTooltipChip(
                    entry = entry,
                    isOpen = isOpen,
                    hasOpenTooltip = activeTermId != null,
                    onToggle = { onToggleTerm(if (isOpen) null else entry.id) },
                    onDismiss = { onToggleTerm(null) },
                )
            }
        }
        if (activeEntry != null) {
            GlossaryTooltipPopup(
                entry = activeEntry,
                str = str,
                onDismiss = { onToggleTerm(null) },
            )
        }
    }
}

@Composable
private fun GlossaryTooltipChip(
    entry: GlossaryEntry,
    isOpen: Boolean,
    hasOpenTooltip: Boolean,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.badge)
    val bg = if (isOpen) skin.colors.accentPrimary else skin.colors.surfaceRaised
    val fg = if (isOpen) skin.colors.onAccentPrimary else skin.colors.accentPrimary
    val borderColor = if (isOpen) skin.colors.accentPrimary else skin.colors.borderSubtle
    Box(
        modifier = Modifier
            .testTag("glossary_tooltip_chip_${entry.id}")
            .defaultMinSize(minWidth = skin.sizes.touchTargetMin, minHeight = skin.sizes.touchTargetMin)
            .clip(shape)
            .background(bg)
            .border(skin.sizes.strokeHairline, borderColor, shape)
            .focusable()
            .onPreviewKeyEvent { event ->
                handleTooltipChipKey(event.type, event.key, hasOpenTooltip, onToggle, onDismiss)
            }
            .clickable(onClick = onToggle)
            .semantics {
                role = Role.Button
                selected = isOpen
                contentDescription = "${entry.term}: ${entry.oneSentenceTooltip}"
            }
            .padding(horizontal = skin.spacing.md, vertical = skin.spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "${entry.term} ?",
            style = skin.typography.labelSmall.copy(color = fg),
            maxLines = 1,
        )
    }
}

private fun handleTooltipChipKey(
    type: KeyEventType,
    key: Key,
    hasOpenTooltip: Boolean,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
): Boolean {
    if (type != KeyEventType.KeyDown) return false
    return when {
        key == Key.Enter || key == Key.Spacebar -> {
            onToggle()
            true
        }
        key == Key.Escape && hasOpenTooltip -> {
            onDismiss()
            true
        }
        else -> false
    }
}

@Composable
private fun GlossaryTooltipPopup(entry: GlossaryEntry, str: UiStrings, onDismiss: () -> Unit) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = Modifier
            .testTag("glossary_tooltip_popup")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceRaised)
            .border(skin.sizes.strokeMedium, skin.colors.accentPrimary, shape)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .semantics {
                paneTitle = entry.term
                liveRegion = LiveRegionMode.Polite
            }
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = entry.term,
                style = skin.typography.sectionTitle.copy(color = skin.colors.accentPrimary),
            )
            SpadeSecondaryButton(
                text = str.closeBtn,
                onClick = onDismiss,
                tag = "btn_dismiss_tooltip",
            )
        }
        BasicText(
            text = str.digits(entry.oneSentenceTooltip),
            style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
        )
    }
}

private fun findMatchedEntries(text: String, entries: List<GlossaryEntry>): List<GlossaryEntry> {
    if (text.isBlank()) return emptyList()
    val lower = text.lowercase()
    return entries.filter { entry ->
        val keywords = entry.matchKeywords.ifEmpty { listOf(entry.term.lowercase()) }
        keywords.any { kw -> lower.contains(kw.lowercase()) }
    }.take(6)
}
