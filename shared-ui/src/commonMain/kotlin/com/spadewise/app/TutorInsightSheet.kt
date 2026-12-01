package com.spadewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.spadewise.explain.CallEvRow
import com.spadewise.explain.CardEvRow
import com.spadewise.explain.ExplanationLevel
import com.spadewise.explain.ExplanationLocale
import com.spadewise.explain.ExplanationSection
import com.spadewise.explain.ExplanationSectionKey
import com.spadewise.explain.FormattedExplanation
import com.spadewise.explain.LevelExplanation
import com.spadewise.skins.LocalSkinTokens

/**
 * Progressive-disclosure Tutor "Why?" sheet:
 * Layer 1 shows a warm, plain-language recommendation + clear decision table.
 * Layer 2 expands smoothly to show full suit-length probability math, voids, and opponent profiles.
 */
@Composable
fun TutorInsightDrawer(
    explanation: FormattedExplanation?,
    str: UiStrings,
    showDetailedMath: Boolean,
    reduceMotion: Boolean,
    onToggleDetailedMath: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    explanationLevel: ExplanationLevel = ExplanationLevel.QUICK,
    selectedStepIndex: Int? = null,
    showWorkedExample: Boolean = false,
    activeTooltipTermId: String? = null,
    lastTrickOutcome: LevelExplanation? = null,
    locale: ExplanationLocale = ExplanationLocale.EN,
    onSelectLevel: (ExplanationLevel) -> Unit = {},
    onSelectStep: (Int?) -> Unit = {},
    onToggleWorkedExample: () -> Unit = {},
    onOpenCheatCard: () -> Unit = {},
    onToggleTooltip: (String?) -> Unit = {},
) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.sheet)

    Column(
        modifier = modifier
            .testTag("tutor_insight_drawer")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceOverlay)
            .border(width = skin.sizes.strokeMedium, color = skin.colors.borderStrong, shape = shape)
            .padding(skin.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.tutorSheetTitle,
                style = skin.typography.screenHeading.copy(color = skin.colors.textPrimary),
            )
            SpadeSecondaryButton(
                text = str.closeBtn,
                onClick = onClose,
                tag = "btn_close_tutor_drawer",
            )
        }

        ExplanationLevelSelectorRow(
            selectedLevel = explanationLevel,
            str = str,
            onSelect = onSelectLevel,
        )

        TutorDrawerScrollBody(
            explanation = explanation,
            str = str,
            showDetailedMath = showDetailedMath,
            reduceMotion = reduceMotion,
            onToggleDetailedMath = onToggleDetailedMath,
            explanationLevel = explanationLevel,
            selectedStepIndex = selectedStepIndex,
            showWorkedExample = showWorkedExample,
            activeTooltipTermId = activeTooltipTermId,
            lastTrickOutcome = lastTrickOutcome,
            locale = locale,
            onSelectStep = onSelectStep,
            onToggleWorkedExample = onToggleWorkedExample,
            onOpenCheatCard = onOpenCheatCard,
            onToggleTooltip = onToggleTooltip,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
internal fun TutorDrawerScrollBody(
    explanation: FormattedExplanation?,
    str: UiStrings,
    showDetailedMath: Boolean,
    reduceMotion: Boolean,
    onToggleDetailedMath: () -> Unit,
    explanationLevel: ExplanationLevel,
    selectedStepIndex: Int?,
    showWorkedExample: Boolean,
    activeTooltipTermId: String?,
    lastTrickOutcome: LevelExplanation?,
    locale: ExplanationLocale,
    onSelectStep: (Int?) -> Unit,
    onToggleWorkedExample: () -> Unit,
    onOpenCheatCard: () -> Unit,
    onToggleTooltip: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkinTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
    ) {
        if (lastTrickOutcome != null) {
            LastTrickOutcomeSummary(outcome = lastTrickOutcome, str = str)
        }

        if (explanation == null) {
            BasicText(
                text = str.tutorEmptyHint,
                style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
            )
            return@Column
        }

        val levelView = explanation.viewFor(explanationLevel)
        SimpleTakeawayHero(explanation = explanation, str = str, showReasonBody = levelView == null)

        if (levelView != null) {
            ActiveLevelExplanationCard(
                levelExp = levelView,
                selectedStepIndex = selectedStepIndex,
                showWorkedExample = showWorkedExample,
                locale = locale,
                str = str,
                activeTooltipTermId = activeTooltipTermId,
                onSelectStep = onSelectStep,
                onToggleWorkedExample = onToggleWorkedExample,
                onOpenCheatCard = onOpenCheatCard,
                onToggleTooltip = onToggleTooltip,
            )
        }

        val isPlayPhase = explanation.cardEvRows.isNotEmpty()
        if (isPlayPhase) {
            SpadeSectionHeading(str.bestCardsHeading)
            CardEvTable(rows = explanation.cardEvRows, str = str)
        } else if (explanation.callEvRows.isNotEmpty()) {
            SpadeSectionHeading(str.compareCallsHeading)
            CallEvTable(
                rows = explanation.callEvRows,
                isPlayPhase = false,
                str = str,
                reduceMotion = reduceMotion,
            )
        }

        val quickKeys = setOf(
            ExplanationSectionKey.GUARANTEED_VS_PROBABLE,
            ExplanationSectionKey.TURN_ORDER,
        )
        val quickSections = explanation.sections.filter { it.key in quickKeys }
        val detailSections = explanation.sections.filter {
            it.key !in quickKeys && it.key != ExplanationSectionKey.CANDIDATE_EV_TABLE
        }

        quickSections.forEach { sec -> ExplanationNoteBlock(sec, str) }

        SpadeSecondaryButton(
            text = if (showDetailedMath) str.hideMathBtn else str.showMathBtn,
            onClick = onToggleDetailedMath,
            highlighted = showDetailedMath,
            tag = "btn_toggle_detailed_math",
            modifier = Modifier.fillMaxWidth(),
        )

        SpadeAnimatedReveal(visible = showDetailedMath, reduceMotion = reduceMotion) {
            Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.md)) {
                MathWalkthroughCard(
                    explanation = explanation,
                    isPlayPhase = isPlayPhase,
                    str = str,
                )
                if (isPlayPhase && explanation.callEvRows.isNotEmpty()) {
                    SpadeSectionHeading(str.compareCallsHeading)
                    CallEvTable(
                        rows = explanation.callEvRows,
                        isPlayPhase = true,
                        str = str,
                        reduceMotion = reduceMotion,
                    )
                }
                detailSections.forEach { sec -> ExplanationNoteBlock(sec, str) }
            }
        }
    }
}

@Composable
private fun LastTrickOutcomeSummary(outcome: LevelExplanation, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = Modifier
            .testTag("last_trick_outcome_card")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .border(skin.sizes.strokeHairline, skin.colors.borderSubtle, shape)
            .padding(skin.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs),
    ) {
        BasicText(
            text = "${str.lastTrickTitle}: ${str.digits(outcome.headline)}",
            style = skin.typography.labelMedium.copy(color = skin.colors.accentPrimary),
        )
        outcome.bodyParagraphs.firstOrNull()?.let { firstLine ->
            BasicText(
                text = str.digits(firstLine),
                style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
            )
        }
    }
}

@Composable
private fun MathWalkthroughCard(explanation: FormattedExplanation, isPlayPhase: Boolean, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    val isBn = str.digits("1") == "১"

    val heading = if (isBn) {
        "কীভাবে এই হিসাব বের করা হলো (গণিতের ধাপ)"
    } else {
        "How We Arrived at This Answer (The Math)"
    }

    val steps = if (isBn) {
        listOf(
            "১. অজানা কার্ডের হিসাব (Hypergeometric): বাকি থাকা অদেখা কার্ড ও প্রতিপক্ষের না থাকা স্যুট (void) ধরে সঠিক কম্বিনেশন C(n, k) দিয়ে স্পেড কাটার ও হাত জেতার সম্ভাবনা বের করা হয়।",
            "২. শত শত সম্ভাব্য ডিল সিমুলেশন (Monte Carlo PIMC): আপনার হাত ও আগের খেলা তথ্য ঠিক রেখে শত শত বৈধ প্রতিপক্ষের হাত তৈরি করে পুরো রাউন্ড সিমুলেট করা হয়।",
            if (isPlayPhase) {
                "৩. প্রত্যাশিত স্কোর (EV): প্রতিটি বৈধ কার্ডের জন্য গড় রাউন্ড স্কোর EV = Sum[ P(k হাত) x Score(কল, k) ] হিসাব করে সবচেয়ে বেশি EV-যুক্ত কার্ড বাছা হয়েছে।"
            } else {
                "৩. প্রত্যাশিত স্কোর (EV): প্রতিটি কলের জন্য EV = Sum[ P(k হাত) x Score(কল, k) ] হিসাব করা হয়—বাস্ট (-কল) ঝুঁকি ও নিরাপদ ওভারট্রিক (+0.1) মিলিয়ে সেরা কলটি বাছা হয়েছে।"
            },
        )
    } else {
        listOf(
            "1. Exact Unseen-Card Odds (Hypergeometric): Using remaining unseen cards and proven opponent voids, we compute exact binomial combinations C(n, k) to measure suit-split and Spade-ruff risk.",
            "2. Consistent Deal Simulations (Monte Carlo PIMC): We sample hundreds of hidden opponent deals that strictly obey every observed void, rank cap, and call, then simulate full rounds to the end.",
            if (isPlayPhase) {
                "3. Expected Value (EV): For each legal card, we compute EV = Sum[ P(k tricks) x Score(call, k) ] across all simulated deals and pick the card with the highest expected round score."
            } else {
                "3. Expected Value (EV): For each call c, we compute EV(c) = Sum[ P(k tricks) x Score(c, k) ], balancing bust penalty (-c) against safe makes (+c + 0.1 per overtrick) to pick the optimal call."
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .border(skin.sizes.strokeHairline, skin.colors.accentPrimary.copy(alpha = 0.55f), shape)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        BasicText(
            text = heading,
            style = skin.typography.sectionTitle.copy(color = skin.colors.accentPrimary),
        )
        steps.forEach { step ->
            BasicText(
                text = str.digits(step),
                style = skin.typography.bodySecondary.copy(color = skin.colors.textPrimary),
            )
        }
        val bestCardRow = explanation.cardEvRows.firstOrNull()
        val runnerUpRow = explanation.cardEvRows.getOrNull(1)
        if (isPlayPhase && bestCardRow != null && runnerUpRow != null) {
            val compareLine = if (isBn) {
                "ফলাফল: ${bestCardRow.card.shortLabel} (EV ${bestCardRow.expectedScoreText}) পরবর্তী সেরা কার্ড ${runnerUpRow.card.shortLabel} (EV ${runnerUpRow.expectedScoreText})-এর চেয়ে এগিয়ে।"
            } else {
                "Result: ${bestCardRow.card.shortLabel} (EV ${bestCardRow.expectedScoreText}) outperforms runner-up ${runnerUpRow.card.shortLabel} (EV ${runnerUpRow.expectedScoreText})."
            }
            BasicText(
                text = str.digits(compareLine),
                style = skin.typography.labelMedium.copy(color = skin.colors.statusSuccess),
            )
        }
    }
}

@Composable
private fun SimpleTakeawayHero(explanation: FormattedExplanation, str: UiStrings, showReasonBody: Boolean = true) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    val badgeLower = explanation.actionBadge.lowercase()
    val badgeBg = when {
        badgeLower.contains("guaranteed") || badgeLower.contains("নিশ্চিত") -> skin.colors.statusSuccess
        badgeLower.contains("save") || badgeLower.contains("বাঁচা") -> skin.colors.statusInfo
        else -> skin.colors.accentPrimary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .border(skin.sizes.strokeHairline, skin.colors.accentPrimary, shape)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = str.digits(explanation.simpleTitle),
                style = skin.typography.screenHeading.copy(color = skin.colors.accentPrimary),
                modifier = Modifier.testTag("tutor_headline"),
            )
            if (explanation.actionBadge.isNotBlank()) {
                SpadePillBadge(
                    text = str.digits(explanation.actionBadge),
                    containerColor = badgeBg,
                    contentColor = skin.colors.onAccentPrimary,
                )
            }
        }
        if (showReasonBody && explanation.simpleReason.isNotBlank()) {
            BasicText(
                text = str.quickTakeaway,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
            )
            BasicText(
                text = str.digits(explanation.simpleReason),
                style = skin.typography.bodyPrimary.copy(color = skin.colors.textPrimary),
            )
        }
    }
}

@Composable
private fun ExplanationNoteBlock(sec: ExplanationSection, str: UiStrings) {
    val skin = LocalSkinTokens.current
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

@Composable
private fun CardEvTable(rows: List<CardEvRow>, str: UiStrings) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = Modifier
            .testTag("tutor_card_ev_table")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.xs),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                str.colCard,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier.weight(0.24f),
            )
            BasicText(
                str.colAvgScore,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.26f),
            )
            BasicText(
                str.colDiff,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.24f),
            )
            BasicText(
                str.colWinChance,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.26f),
            )
        }
        SpadeDivider()
        rows.forEachIndexed { idx, row ->
            val highlight = idx == 0
            val textColor = if (highlight) skin.colors.accentPrimary else skin.colors.textPrimary
            Row(modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    row.card.shortLabel,
                    style = skin.typography.tabularValue.copy(color = textColor),
                    modifier = Modifier.weight(0.24f),
                )
                BasicText(
                    str.digits(row.expectedScoreText),
                    style = skin.typography.tabularValue.copy(color = textColor, textAlign = TextAlign.End),
                    modifier = Modifier.weight(0.26f),
                )
                BasicText(
                    str.digits(row.deltaText),
                    style = skin.typography.tabularValue.copy(
                        color = skin.colors.textSecondary,
                        textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.weight(0.24f),
                )
                BasicText(
                    text = if (row.isGuaranteed) str.sureLabel else str.digits(row.winTrickText),
                    style = skin.typography.tabularValue.copy(
                        color = if (row.isGuaranteed) skin.colors.statusSuccess else skin.colors.textPrimary,
                        textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.weight(0.26f),
                )
            }
        }
    }
}

@Composable
private fun CallEvTable(rows: List<CallEvRow>, isPlayPhase: Boolean, str: UiStrings, reduceMotion: Boolean) {
    val skin = LocalSkinTokens.current
    val shape = RoundedCornerShape(skin.radii.chip)
    Column(
        modifier = Modifier
            .testTag("tutor_call_ev_table")
            .fillMaxWidth()
            .clip(shape)
            .background(skin.colors.surfaceInset)
            .padding(skin.spacing.md),
        verticalArrangement = Arrangement.spacedBy(skin.spacing.sm),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                str.colCall,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary),
                modifier = Modifier.weight(0.38f),
            )
            BasicText(
                str.colAvgScore,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.32f),
            )
            BasicText(
                str.colMakeChance,
                style = skin.typography.labelSmall.copy(color = skin.colors.textSecondary, textAlign = TextAlign.End),
                modifier = Modifier.weight(0.30f),
            )
        }
        SpadeDivider()
        val tag = if (isPlayPhase) "(${str.tagYours})" else "(${str.tagBest})"
        rows.forEach { row ->
            val color = if (row.isRecommended) skin.colors.accentPrimary else skin.colors.textPrimary
            Column(verticalArrangement = Arrangement.spacedBy(skin.spacing.xxs)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    BasicText(
                        text = str.digits(if (row.isRecommended) "${row.call} $tag" else row.call.toString()),
                        style = skin.typography.tabularValue.copy(color = color),
                        modifier = Modifier.weight(0.38f),
                    )
                    BasicText(
                        str.digits(row.expectedScoreText),
                        style = skin.typography.tabularValue.copy(color = color, textAlign = TextAlign.End),
                        modifier = Modifier.weight(0.32f),
                    )
                    BasicText(
                        str.digits(row.makePctText),
                        style = skin.typography.tabularValue.copy(
                            color = skin.colors.textSecondary,
                            textAlign = TextAlign.End,
                        ),
                        modifier = Modifier.weight(0.30f),
                    )
                }
                SpadeProgressBar(
                    fraction = row.makeProbability.toFloat(),
                    fillColor = if (row.isRecommended) skin.colors.accentPrimary else skin.colors.borderStrong,
                    reduceMotion = reduceMotion,
                )
            }
        }
    }
}
