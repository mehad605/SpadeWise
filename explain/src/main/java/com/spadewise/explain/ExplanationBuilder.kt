package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.GameAction
import com.spadewise.engine.RuleDiffItem
import com.spadewise.engine.Trick
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.CardEvaluation
import com.spadewise.tutor.MoveReview
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.TutorInsight

/**
 * Semantic category of each section inside a [FormattedExplanation].
 */
enum class ExplanationSectionKey {
    GUARANTEED_VS_PROBABLE,
    SUIT_LENGTH_MATH,
    VOID_INFERENCE,
    TURN_ORDER,
    CALL_EV_COMPARISON,
    CANDIDATE_EV_TABLE,
    OPPONENT_PROFILE,
}

/**
 * A single structured block of human-readable tutor reasoning.
 */
data class ExplanationSection(val key: ExplanationSectionKey, val heading: String, val body: String)

/**
 * Tabular display row comparing a candidate call's EV and outcome odds.
 */
data class CallEvRow(
    val call: Int,
    val expectedScoreText: String,
    val makePctText: String,
    val isRecommended: Boolean,
    val makeProbability: Double = 0.0,
)

/**
 * Tabular display row comparing top candidate plays.
 */
data class CardEvRow(
    val card: Card,
    val expectedScoreText: String,
    val deltaText: String,
    val winTrickText: String,
    val isGuaranteed: Boolean,
)

/**
 * Complete formatted explanation displayed inside the expandable Tutor sheet.
 */
data class FormattedExplanation(
    val headline: String,
    val compactSummary: String,
    val sections: List<ExplanationSection>,
    val callEvRows: List<CallEvRow>,
    val cardEvRows: List<CardEvRow>,
    val simpleTitle: String = headline,
    val actionBadge: String = "",
    val simpleReason: String = compactSummary,
    val activeLevel: ExplanationLevel = ExplanationLevel.QUICK,
    val quickView: LevelExplanation? = null,
    val explainNewView: LevelExplanation? = null,
    val tableMathView: LevelExplanation? = null,
    val mentionedTerms: List<GlossaryTooltipRef> = emptyList(),
) {
    /** Returns the [LevelExplanation] matching [level], falling back to [quickView]. */
    fun viewFor(level: ExplanationLevel = activeLevel): LevelExplanation? = when (level) {
        ExplanationLevel.QUICK -> quickView
        ExplanationLevel.EXPLAIN_NEW -> explainNewView
        ExplanationLevel.TABLE_MATH -> tableMathView
    } ?: quickView
}

/**
 * Turns structured [TutorInsight] objects into plain-language, localized, claims-safe text
 * across all three user-selectable [ExplanationLevel]s in English, Bangla, and Spanish.
 */
object ExplanationBuilder {

    /** Formats a [TutorInsight] (bidding or card play) into a [FormattedExplanation]. */
    fun format(
        insight: TutorInsight,
        playerNames: List<String>,
        locale: ExplanationLocale = ExplanationLocale.EN,
        level: ExplanationLevel = ExplanationLevel.QUICK,
        buildAllLevels: Boolean = true,
    ): FormattedExplanation {
        val bundle = TemplateCatalog.forLocale(locale)
        return when (insight) {
            is CallInsight -> formatCall(insight, playerNames, bundle, locale, level, buildAllLevels)
            is PlayInsight -> formatPlay(insight, playerNames, bundle, locale, level, buildAllLevels)
        }
    }

    /** Formats a completed [trick] outcome for [level] and [locale]. */
    fun formatTrickOutcome(
        trick: Trick,
        winnerName: String,
        playerNames: List<String>,
        level: ExplanationLevel = ExplanationLevel.QUICK,
        locale: ExplanationLocale = ExplanationLocale.EN,
    ): LevelExplanation = when (level) {
        ExplanationLevel.QUICK -> QuickLevelFormatter.formatTrickOutcome(trick, winnerName, locale)
        ExplanationLevel.EXPLAIN_NEW ->
            ExplainNewLevelFormatter.formatTrickOutcome(trick, winnerName, playerNames, locale)
        ExplanationLevel.TABLE_MATH -> TableMathLevelFormatter.formatTrickOutcome(trick, winnerName, locale)
    }

    /** Formats a mid-game rule-change impact notice for [level] and [locale]. */
    fun formatRuleChangeImpact(
        diffs: List<RuleDiffItem>,
        adviceChanged: Boolean,
        newAdviceSummary: String?,
        level: ExplanationLevel = ExplanationLevel.QUICK,
        locale: ExplanationLocale = ExplanationLocale.EN,
    ): LevelExplanation = when (level) {
        ExplanationLevel.QUICK ->
            QuickLevelFormatter.formatRuleChangeImpact(diffs, adviceChanged, newAdviceSummary, locale)
        ExplanationLevel.EXPLAIN_NEW ->
            ExplainNewLevelFormatter.formatRuleChangeImpact(diffs, adviceChanged, newAdviceSummary, locale)
        ExplanationLevel.TABLE_MATH ->
            TableMathLevelFormatter.formatRuleChangeImpact(diffs, adviceChanged, newAdviceSummary, locale)
    }

    /** Returns the canonical 1/52 -> 1/42 worked deck probability example. */
    fun workedDeckExample(locale: ExplanationLocale = ExplanationLocale.EN): WorkedDeckExampleData =
        WorkedDeckExample.build(locale)

    /** Returns the 1-page scannable Table Math Cheat Card. */
    fun cheatCard(locale: ExplanationLocale = ExplanationLocale.EN): CheatCardData = TableCheatCardCatalog.build(locale)

    /** Formats a [MoveReview] into a warm, concise post-game coaching sentence. */
    fun formatReview(
        review: MoveReview,
        playerNames: List<String>,
        locale: ExplanationLocale = ExplanationLocale.EN,
    ): String {
        val chosenStr = actionLabel(review.chosenAction, locale)
        val bestStr = actionLabel(review.bestAction, locale)
        val seatName = playerNames.getOrElse(review.playerIndex) { "Seat ${review.playerIndex + 1}" }
        return when (locale) {
            ExplanationLocale.BN -> formatReviewBn(review, seatName, chosenStr, bestStr)
            ExplanationLocale.ES -> formatReviewEs(review, seatName, chosenStr, bestStr)
            ExplanationLocale.EN -> formatReviewEn(review, seatName, chosenStr, bestStr)
        }
    }

    /** Returns the offline Call Bridge & Tutor strategy glossary. */
    fun glossary(locale: ExplanationLocale = ExplanationLocale.EN): List<GlossaryEntry> =
        GlossaryCatalog.entries(locale)

    private fun formatReviewEn(review: MoveReview, seat: String, chosen: String, best: String): String {
        val tag = when {
            review.isBlunder -> "Big mistake"
            review.isInaccuracy -> "Small slip"
            else -> "Great move"
        }
        return if (review.chosenAction == review.bestAction) {
            "$tag ($seat): matched Tutor's pick $best (avg ${TemplateCatalog.fmt2(review.bestEv)} pts)."
        } else {
            "$tag ($seat): picked $chosen (avg ${TemplateCatalog.fmt2(review.chosenEv)}) " +
                "instead of $best (avg ${TemplateCatalog.fmt2(review.bestEv)}, " +
                "cost ${TemplateCatalog.fmt2(review.evLoss)} pts)."
        }
    }

    private fun formatReviewBn(review: MoveReview, seat: String, chosen: String, best: String): String {
        val tag = when {
            review.isBlunder -> "বড় ভুল"
            review.isInaccuracy -> "ছোট ভুল"
            else -> "চমৎকার চাল"
        }
        return if (review.chosenAction == review.bestAction) {
            "$tag ($seat): টিউটরের সেরা পছন্দ $best বেছে নিয়েছেন " +
                "(গড় ${TemplateCatalog.fmt2(review.bestEv)} পয়েন্ট)।"
        } else {
            "$tag ($seat): আপনি $chosen খেলেছেন (গড় ${TemplateCatalog.fmt2(review.chosenEv)}) — " +
                "সেরা চাল ছিল $best (গড় ${TemplateCatalog.fmt2(review.bestEv)}, " +
                "ক্ষতি ${TemplateCatalog.fmt2(review.evLoss)} পয়েন্ট)।"
        }
    }

    private fun formatReviewEs(review: MoveReview, seat: String, chosen: String, best: String): String {
        val tag = when {
            review.isBlunder -> "Error grave"
            review.isInaccuracy -> "Imprecisión"
            else -> "Buena jugada"
        }
        return if (review.chosenAction == review.bestAction) {
            "$tag ($seat): coincidiste con el Tutor $best (VE ${TemplateCatalog.fmt2(review.bestEv)} pts)."
        } else {
            "$tag ($seat): elegiste $chosen (VE ${TemplateCatalog.fmt2(review.chosenEv)}) " +
                "vs Tutor $best (VE ${TemplateCatalog.fmt2(review.bestEv)}, " +
                "pérdida ${TemplateCatalog.fmt2(review.evLoss)} pts)."
        }
    }

    private fun formatCall(
        insight: CallInsight,
        playerNames: List<String>,
        bundle: TemplateBundle,
        locale: ExplanationLocale,
        level: ExplanationLevel,
        buildAllLevels: Boolean,
    ): FormattedExplanation {
        val chosenEval = insight.callEvTable.first { it.call == insight.recommendedCall }
        val headline = TemplateCatalog.render(
            bundle.bidHeadline,
            mapOf(
                "call" to insight.recommendedCall.toString(),
                "ev" to TemplateCatalog.fmt2(chosenEval.expectedScore),
                "expTricks" to TemplateCatalog.fmt1(insight.expectedTricks),
            ),
        )
        val primarySuit = insight.suitOdds.firstOrNull { !it.suit.isTrump && it.heldCount > 0 }
            ?: insight.suitOdds.first()

        val sections = listOf(
            ExplanationSections.buildGuaranteedSection(insight, bundle),
            ExplanationSections.buildSuitMathSection(insight, primarySuit, bundle, locale),
            ExplanationSections.buildVoidSection(insight, primarySuit, playerNames, bundle, locale),
            ExplanationSections.buildTurnOrderSection(insight.turnOrder, bundle),
            ExplanationSections.buildCallEvSection(chosenEval, insight.neighboringCalls, bundle, locale),
            ExplanationSections.buildOpponentSection(insight, playerNames, bundle),
        )
        val callRows = insight.neighboringCalls.map { ev ->
            CallEvRow(
                call = ev.call,
                expectedScoreText = TemplateCatalog.fmt2(ev.expectedScore),
                makePctText = "${TemplateCatalog.fmtPct(ev.makeProbability)}%",
                isRecommended = ev.call == insight.recommendedCall,
                makeProbability = ev.makeProbability,
            )
        }
        val makePct = TemplateCatalog.fmtPct(chosenEval.makeProbability)
        val exp1 = TemplateCatalog.fmt1(insight.expectedTricks)
        val simpleTitle = when (locale) {
            ExplanationLocale.BN -> "${insight.recommendedCall} কল করুন"
            ExplanationLocale.ES -> "Cantar ${insight.recommendedCall}"
            ExplanationLocale.EN -> "Call ${insight.recommendedCall}"
        }
        val badge = when (locale) {
            ExplanationLocale.BN -> "$makePct% সফলতার সম্ভাবনা"
            ExplanationLocale.ES -> "$makePct% éxito"
            ExplanationLocale.EN -> "$makePct% make chance"
        }
        val compact = when (locale) {
            ExplanationLocale.BN -> "টিউটর পরামর্শ: ${insight.recommendedCall} কল ($makePct% নিরাপদ · ~$exp1 হাত)"
            ExplanationLocale.ES -> "Sugerencia: Cantar ${insight.recommendedCall} ($makePct% · ~$exp1 bazas)"
            ExplanationLocale.EN -> "Coach tip: Call ${insight.recommendedCall} ($makePct% safe · ~$exp1 tricks)"
        }
        val pack = buildLevelPack(
            level = level,
            buildAllLevels = buildAllLevels,
            buildQuick = { QuickLevelFormatter.formatCall(insight, chosenEval, locale) },
            buildExplainNew = { ExplainNewLevelFormatter.formatCall(insight, chosenEval, locale) },
            buildTableMath = { TableMathLevelFormatter.formatCall(insight, chosenEval, locale) },
        )
        return FormattedExplanation(
            headline = headline,
            compactSummary = compact,
            sections = sections,
            callEvRows = callRows,
            cardEvRows = emptyList(),
            simpleTitle = simpleTitle,
            actionBadge = badge,
            simpleReason = pack.quickFullText,
            activeLevel = level,
            quickView = pack.quick,
            explainNewView = pack.explainNew,
            tableMathView = pack.tableMath,
            mentionedTerms = GlossaryCatalog.findMentionedTerms(pack.activeFullText, locale),
        )
    }

    private fun formatPlay(
        insight: PlayInsight,
        playerNames: List<String>,
        bundle: TemplateBundle,
        locale: ExplanationLocale,
        level: ExplanationLevel,
        buildAllLevels: Boolean,
    ): FormattedExplanation {
        val bestEval = insight.topCandidates.first()
        val cardLabel = insight.recommendedCard.shortLabel
        val evStr = TemplateCatalog.fmt2(bestEval.expectedScore)
        val winPct = TemplateCatalog.fmtPct(insight.recommendedWinProbability)
        val headline = when {
            insight.isRecommendedWinGuaranteed -> TemplateCatalog.render(
                bundle.playHeadlineGuaranteed,
                mapOf("card" to cardLabel, "ev" to evStr),
            )
            insight.recommendedWinProbability < 0.25 -> TemplateCatalog.render(
                bundle.playHeadlineSave,
                mapOf("card" to cardLabel, "ev" to evStr),
            )
            else -> TemplateCatalog.render(
                bundle.playHeadlineProbable,
                mapOf("card" to cardLabel, "winPct" to winPct, "ev" to evStr),
            )
        }

        val primarySuit = insight.suitOdds.firstOrNull { it.suit == insight.leadSuit }
            ?: insight.suitOdds.firstOrNull { it.suit == insight.recommendedCard.suit }
            ?: insight.suitOdds.first()

        val cardRows = insight.topCandidates.map { toCardEvRow(it, locale) }
        val callRows = insight.callContext.neighboringCallEvs.map { ev ->
            CallEvRow(
                call = ev.call,
                expectedScoreText = TemplateCatalog.fmt2(ev.expectedScore),
                makePctText = "${TemplateCatalog.fmtPct(ev.makeProbability)}%",
                isRecommended = ev.call == insight.callContext.myCall,
                makeProbability = ev.makeProbability,
            )
        }

        val candidatesBody = insight.topCandidates.joinToString(" | ") { cand ->
            val winStr = if (cand.isGuaranteedTrickWin) {
                if (locale == ExplanationLocale.BN) "নিশ্চিত জয়" else "guaranteed win"
            } else {
                "${TemplateCatalog.fmtPct(cand.winCurrentTrickProbability)}%"
            }
            "${cand.card.shortLabel}: ${TemplateCatalog.fmt2(cand.expectedScore)} " +
                "(${TemplateCatalog.fmtSigned(cand.evDeltaFromBest)}), $winStr"
        }

        val neighboursText = insight.callContext.neighboringCallEvs.joinToString(", ") {
            if (locale == ExplanationLocale.BN) {
                "${it.call} কল = ${TemplateCatalog.fmt2(it.expectedScore)}"
            } else {
                "call ${it.call} = ${TemplateCatalog.fmt2(it.expectedScore)}"
            }
        }
        val callProgressBody = TemplateCatalog.render(
            bundle.callProgressSummary,
            mapOf(
                "call" to insight.callContext.myCall.toString(),
                "won" to insight.callContext.tricksWonSoFar.toString(),
                "needed" to insight.callContext.tricksNeededToMake.toString(),
                "headroom" to insight.callContext.overtrickHeadroom.toString(),
                "remaining" to insight.callContext.tricksRemainingInRound.toString(),
                "neighbours" to neighboursText.ifEmpty { "n/a" },
            ),
        )

        val sections = listOf(
            ExplanationSection(
                key = ExplanationSectionKey.CANDIDATE_EV_TABLE,
                heading = bundle.candidatesHeading,
                body = candidatesBody,
            ),
            ExplanationSections.buildGuaranteedSection(insight, bundle),
            ExplanationSections.buildSuitMathSection(insight, primarySuit, bundle, locale),
            ExplanationSections.buildVoidSection(insight, primarySuit, playerNames, bundle, locale),
            ExplanationSections.buildTurnOrderSection(insight.turnOrder, bundle),
            ExplanationSection(
                key = ExplanationSectionKey.CALL_EV_COMPARISON,
                heading = bundle.callEvHeading,
                body = callProgressBody,
            ),
            ExplanationSections.buildOpponentSection(insight, playerNames, bundle),
        )

        val simpleTitle = when (locale) {
            ExplanationLocale.BN -> "$cardLabel খেলুন"
            ExplanationLocale.ES -> "Jugar $cardLabel"
            ExplanationLocale.EN -> "Play $cardLabel"
        }
        val pack = buildLevelPack(
            level = level,
            buildAllLevels = buildAllLevels,
            buildQuick = { QuickLevelFormatter.formatPlay(insight, playerNames, locale) },
            buildExplainNew = { ExplainNewLevelFormatter.formatPlay(insight, playerNames, locale) },
            buildTableMath = { TableMathLevelFormatter.formatPlay(insight, locale) },
        )
        return FormattedExplanation(
            headline = headline,
            compactSummary = SimpleReasonFormatter.compactPlayTip(insight, cardLabel, winPct, locale),
            sections = sections,
            callEvRows = callRows,
            cardEvRows = cardRows,
            simpleTitle = simpleTitle,
            actionBadge = SimpleReasonFormatter.playBadge(insight, winPct, locale),
            simpleReason = pack.quickFullText,
            activeLevel = level,
            quickView = pack.quick,
            explainNewView = pack.explainNew,
            tableMathView = pack.tableMath,
            mentionedTerms = GlossaryCatalog.findMentionedTerms(pack.activeFullText, locale),
        )
    }

    private class LevelPack(
        val quick: LevelExplanation,
        val explainNew: LevelExplanation?,
        val tableMath: LevelExplanation?,
        val quickFullText: String,
        val activeFullText: String,
    )

    private inline fun buildLevelPack(
        level: ExplanationLevel,
        buildAllLevels: Boolean,
        buildQuick: () -> LevelExplanation,
        buildExplainNew: () -> LevelExplanation,
        buildTableMath: () -> LevelExplanation,
    ): LevelPack {
        val quick = buildQuick()
        val explainNew = if (buildAllLevels || level == ExplanationLevel.EXPLAIN_NEW) buildExplainNew() else null
        val tableMath = if (buildAllLevels || level == ExplanationLevel.TABLE_MATH) buildTableMath() else null
        val quickText = (quick.bodyParagraphs + quick.actionLine).joinToString(" ")
        val active = when (level) {
            ExplanationLevel.QUICK -> quick
            ExplanationLevel.EXPLAIN_NEW -> explainNew ?: quick
            ExplanationLevel.TABLE_MATH -> tableMath ?: quick
        }
        val activeText = (active.bodyParagraphs + active.actionLine).joinToString(" ")
        return LevelPack(quick, explainNew, tableMath, quickText, activeText)
    }

    private fun toCardEvRow(eval: CardEvaluation, locale: ExplanationLocale): CardEvRow = CardEvRow(
        card = eval.card,
        expectedScoreText = TemplateCatalog.fmt2(eval.expectedScore),
        deltaText = TemplateCatalog.fmtSigned(eval.evDeltaFromBest),
        winTrickText = if (eval.isGuaranteedTrickWin) {
            if (locale == ExplanationLocale.BN) "নিশ্চিত" else "Sure"
        } else {
            "${TemplateCatalog.fmtPct(eval.winCurrentTrickProbability)}%"
        },
        isGuaranteed = eval.isGuaranteedTrickWin,
    )

    private fun actionLabel(action: GameAction, locale: ExplanationLocale): String = when (action) {
        is GameAction.PlaceCall -> when (locale) {
            ExplanationLocale.BN -> "${action.call} কল"
            ExplanationLocale.ES -> "Canto ${action.call}"
            ExplanationLocale.EN -> "Call ${action.call}"
        }
        is GameAction.PlayCard -> action.card.shortLabel
        GameAction.StartNextRound -> if (locale == ExplanationLocale.BN) "পরের রাউন্ড" else "Next Round"
    }
}
