package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.GameAction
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
data class CallEvRow(val call: Int, val expectedScoreText: String, val makePctText: String, val isRecommended: Boolean)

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
)

/**
 * Turns structured [TutorInsight] objects into localized, claims-safe text via [TemplateCatalog].
 */
object ExplanationBuilder {

    /** Formats a [TutorInsight] (bidding or card play) into a [FormattedExplanation]. */
    fun format(
        insight: TutorInsight,
        playerNames: List<String>,
        locale: ExplanationLocale = ExplanationLocale.EN,
    ): FormattedExplanation {
        val bundle = TemplateCatalog.forLocale(locale)
        return when (insight) {
            is CallInsight -> formatCall(insight, playerNames, bundle)
            is PlayInsight -> formatPlay(insight, playerNames, bundle)
        }
    }

    /** Formats a [MoveReview] into a concise post-game feedback line. */
    fun formatReview(
        review: MoveReview,
        playerNames: List<String>,
        locale: ExplanationLocale = ExplanationLocale.EN,
    ): String {
        val chosenStr = actionLabel(review.chosenAction)
        val bestStr = actionLabel(review.bestAction)
        val tag = when {
            review.isBlunder -> "Blunder"
            review.isInaccuracy -> "Inaccuracy"
            else -> "Solid"
        }
        val seatName = playerNames.getOrElse(review.playerIndex) { "Seat ${review.playerIndex + 1}" }
        return if (review.chosenAction == review.bestAction) {
            "$tag ($seatName): matched Tutor choice $bestStr (EV ${TemplateCatalog.fmt2(review.bestEv)} pts)."
        } else {
            val base = "$tag ($seatName): chose $chosenStr (EV ${TemplateCatalog.fmt2(review.chosenEv)}) " +
                "vs Tutor $bestStr (EV ${TemplateCatalog.fmt2(
                    review.bestEv,
                )}, loss ${TemplateCatalog.fmt2(review.evLoss)} pts)."
            if (locale == ExplanationLocale.ES) {
                "$tag ($seatName): elegiste $chosenStr (VE ${TemplateCatalog.fmt2(review.chosenEv)}) " +
                    "vs Tutor $bestStr (VE ${TemplateCatalog.fmt2(
                        review.bestEv,
                    )}, pérdida ${TemplateCatalog.fmt2(review.evLoss)} pts)."
            } else {
                base
            }
        }
    }

    /** Returns the offline Call Bridge & Tutor strategy glossary. */
    fun glossary(locale: ExplanationLocale = ExplanationLocale.EN): List<GlossaryEntry> =
        GlossaryCatalog.entries(locale)

    private fun formatCall(
        insight: CallInsight,
        playerNames: List<String>,
        bundle: TemplateBundle,
    ): FormattedExplanation {
        val chosenEval = insight.callEvTable.first { it.call == insight.recommendedCall }
        val headline = TemplateCatalog.render(
            bundle.bidHeadline,
            mapOf(
                "call" to insight.recommendedCall.toString(),
                "ev" to TemplateCatalog.fmt2(chosenEval.expectedScore),
                "expTricks" to TemplateCatalog.fmt2(insight.expectedTricks),
            ),
        )
        val primarySuit = insight.suitOdds.firstOrNull { !it.suit.isTrump && it.heldCount > 0 }
            ?: insight.suitOdds.first()

        val sections = listOf(
            ExplanationSections.buildGuaranteedSection(insight, bundle),
            ExplanationSections.buildSuitMathSection(insight, primarySuit, bundle),
            ExplanationSections.buildVoidSection(insight, primarySuit, playerNames, bundle),
            ExplanationSections.buildTurnOrderSection(insight.turnOrder, bundle),
            ExplanationSections.buildCallEvSection(chosenEval, insight.neighboringCalls, bundle),
            ExplanationSections.buildOpponentSection(insight, playerNames, bundle),
        )
        val callRows = insight.neighboringCalls.map { ev ->
            CallEvRow(
                call = ev.call,
                expectedScoreText = TemplateCatalog.fmt2(ev.expectedScore),
                makePctText = "${TemplateCatalog.fmtPct(ev.makeProbability)}%",
                isRecommended = ev.call == insight.recommendedCall,
            )
        }
        val compact =
            "${insight.guaranteedTricks} guaranteed · ~${TemplateCatalog.fmt2(insight.expectedTricks)} exp tricks · " +
                "P(${primarySuit.suit.displayName} void) ${TemplateCatalog.fmtPct(primarySuit.probSomeoneVoid)}%"
        return FormattedExplanation(
            headline = headline,
            compactSummary = compact,
            sections = sections,
            callEvRows = callRows,
            cardEvRows = emptyList(),
        )
    }

    private fun formatPlay(
        insight: PlayInsight,
        playerNames: List<String>,
        bundle: TemplateBundle,
    ): FormattedExplanation {
        val bestEval = insight.topCandidates.first()
        val headline = if (insight.isRecommendedWinGuaranteed) {
            TemplateCatalog.render(
                bundle.playHeadlineGuaranteed,
                mapOf(
                    "card" to insight.recommendedCard.shortLabel,
                    "ev" to TemplateCatalog.fmt2(bestEval.expectedScore),
                ),
            )
        } else {
            TemplateCatalog.render(
                bundle.playHeadlineProbable,
                mapOf(
                    "card" to insight.recommendedCard.shortLabel,
                    "winPct" to TemplateCatalog.fmtPct(insight.recommendedWinProbability),
                    "ev" to TemplateCatalog.fmt2(bestEval.expectedScore),
                ),
            )
        }

        val primarySuit = insight.suitOdds.firstOrNull { it.suit == insight.leadSuit }
            ?: insight.suitOdds.firstOrNull { it.suit == insight.recommendedCard.suit }
            ?: insight.suitOdds.first()

        val cardRows = insight.topCandidates.map { toCardEvRow(it) }
        val callRows = insight.callContext.neighboringCallEvs.map { ev ->
            CallEvRow(
                call = ev.call,
                expectedScoreText = TemplateCatalog.fmt2(ev.expectedScore),
                makePctText = "${TemplateCatalog.fmtPct(ev.makeProbability)}%",
                isRecommended = ev.call == insight.callContext.myCall,
            )
        }

        val candidatesBody = insight.topCandidates.joinToString(" | ") { cand ->
            val winStr = if (cand.isGuaranteedTrickWin) {
                "guaranteed win"
            } else {
                "${TemplateCatalog.fmtPct(cand.winCurrentTrickProbability)}% win"
            }
            "${cand.card.shortLabel}: EV ${TemplateCatalog.fmt2(cand.expectedScore)} " +
                "(${TemplateCatalog.fmtSigned(cand.evDeltaFromBest)}), $winStr"
        }

        val neighboursText = insight.callContext.neighboringCallEvs.joinToString(", ") {
            "call ${it.call} = ${TemplateCatalog.fmt2(it.expectedScore)}"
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
            ExplanationSections.buildSuitMathSection(insight, primarySuit, bundle),
            ExplanationSections.buildVoidSection(insight, primarySuit, playerNames, bundle),
            ExplanationSections.buildTurnOrderSection(insight.turnOrder, bundle),
            ExplanationSection(
                key = ExplanationSectionKey.CALL_EV_COMPARISON,
                heading = bundle.callEvHeading,
                body = callProgressBody,
            ),
            ExplanationSections.buildOpponentSection(insight, playerNames, bundle),
        )
        val winTag = if (insight.isRecommendedWinGuaranteed) {
            "guaranteed trick"
        } else {
            "${TemplateCatalog.fmtPct(insight.recommendedWinProbability)}% win"
        }
        val compact = "${insight.recommendedCard.shortLabel} ($winTag) · ${insight.guaranteedTricks} proven · " +
            "EV ${TemplateCatalog.fmt2(bestEval.expectedScore)}"
        return FormattedExplanation(
            headline = headline,
            compactSummary = compact,
            sections = sections,
            callEvRows = callRows,
            cardEvRows = cardRows,
        )
    }

    private fun toCardEvRow(eval: CardEvaluation): CardEvRow = CardEvRow(
        card = eval.card,
        expectedScoreText = TemplateCatalog.fmt2(eval.expectedScore),
        deltaText = TemplateCatalog.fmtSigned(eval.evDeltaFromBest),
        winTrickText = if (eval.isGuaranteedTrickWin) {
            "100%*"
        } else {
            "${TemplateCatalog.fmtPct(eval.winCurrentTrickProbability)}%"
        },
        isGuaranteed = eval.isGuaranteedTrickWin,
    )

    private fun actionLabel(action: GameAction): String = when (action) {
        is GameAction.PlaceCall -> "Call ${action.call}"
        is GameAction.PlayCard -> action.card.shortLabel
        GameAction.StartNextRound -> "Next Round"
    }
}
