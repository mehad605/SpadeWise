package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.GameAction
import com.spadewise.tutor.CallEvaluation
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.CardEvaluation
import com.spadewise.tutor.MoveReview
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.SuitOdds
import com.spadewise.tutor.TurnOrderAnalysis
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
 * Term entry displayed on the in-app Glossary screen.
 */
data class GlossaryEntry(val id: String, val term: String, val summary: String, val example: String)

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
        if (locale == ExplanationLocale.ES) {
            listOf(
                GlossaryEntry(
                    id = "trump",
                    term = "Triunfo (Picas ♠)",
                    summary = "Las picas son el triunfo permanente y vencen a cualquier otro palo " +
                        "cuando no puedes asistir.",
                    example = "Un 2♠ gana a un A♥ si estás fallo en corazones.",
                ),
                GlossaryEntry(
                    id = "tolerance",
                    term = "Ventana de tolerancia",
                    summary = "El canto se cumple entre [canto, canto + sobre-tolerancia]; " +
                        "excederlo o quedar corto produce penalización.",
                    example = "Con canto 4 y sobre-tolerancia 2, ganar 7 bazas produce fallo (-4).",
                ),
            )
        } else {
            listOf(
                GlossaryEntry(
                    id = "trump",
                    term = "Permanent Trump (Spades ♠)",
                    summary = "Spades outrank every other suit. When void in the led suit, " +
                        "a Spade wins the trick unless beaten by a higher Spade.",
                    example = "Playing 2♠ when void in Hearts beats A♥.",
                ),
                GlossaryEntry(
                    id = "follow_beat",
                    term = "Follow Suit & Must Beat",
                    summary = "Players must follow the led suit if able, trump with a Spade if void, " +
                        "and beat the current winning card whenever a legal beating card is held.",
                    example = "If 8♥ leads and you hold 3♥ and 10♥, you must play 10♥.",
                ),
                GlossaryEntry(
                    id = "tolerance",
                    term = "Tolerance Window",
                    summary = "A call is made when tricks won land in [call, call + overTol]. " +
                        "Falling below call - underTol or exceeding call + overTol busts the round.",
                    example = "Call 4 with overTol 2 succeeds on 4, 5, or 6 tricks, but busts on 7 tricks.",
                ),
                GlossaryEntry(
                    id = "guaranteed_vs_probable",
                    term = "Guaranteed vs Probable Tricks",
                    summary = "A trick is called guaranteed only when proven across every legal opponent deal. " +
                        "An Ace of Hearts is probable, not guaranteed, if a rival can be void and hold a Spade.",
                    example = "Holding A♠ and K♠ guarantees 2 tricks; " +
                        "A♥ alone guarantees 0 tricks while Spades remain unseen.",
                ),
                GlossaryEntry(
                    id = "suit_odds",
                    term = "Suit-Length & Void Math",
                    summary = "Uses exact hypergeometric combinatorics over unseen cards and opponent hand sizes " +
                        "to measure the chance an opponent is void and ready to ruff.",
                    example = "Holding 7 Hearts leaves 6 among 3 rivals; P(someone void) rises steeply.",
                ),
                GlossaryEntry(
                    id = "void_inference",
                    term = "Inferred Voids & Rank Caps",
                    summary = "Whenever a player fails to follow suit, they are proven void. " +
                        "Under Must-Beat, failing to beat a card proves they hold no higher card in that suit.",
                    example = "Playing 5♦ under 9♦ proves the seat holds no Diamond above 8♦.",
                ),
                GlossaryEntry(
                    id = "ev_blunder",
                    term = "Expected Value (EV) & Blunders",
                    summary = "EV is the average round score across consistent deals under the active RuleSet. " +
                        "Moves losing >= 0.45 EV pts are flagged as blunders in Review.",
                    example = "Ducking at your over-tolerance cap avoids a -4.00 pt bust swing.",
                ),
                GlossaryEntry(
                    id = "removed_cards",
                    term = "Out-of-Play Removed Cards",
                    summary = "With 3, 5, or 6 players, 52 % n leftover cards are removed from the round " +
                        "so every player gets an equal hand.",
                    example = "In a 5-player game, 10 cards are dealt each and 2 cards stay out of play.",
                ),
            )
        }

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
            buildGuaranteedSection(insight, bundle),
            buildSuitMathSection(insight, primarySuit, bundle),
            buildVoidSection(insight, primarySuit, playerNames, bundle),
            buildTurnOrderSection(insight.turnOrder, bundle),
            buildCallEvSection(chosenEval, insight.neighboringCalls, bundle),
            buildOpponentSection(insight, playerNames, bundle),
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
            buildGuaranteedSection(insight, bundle),
            buildSuitMathSection(insight, primarySuit, bundle),
            buildVoidSection(insight, primarySuit, playerNames, bundle),
            buildTurnOrderSection(insight.turnOrder, bundle),
            ExplanationSection(
                key = ExplanationSectionKey.CALL_EV_COMPARISON,
                heading = bundle.callEvHeading,
                body = callProgressBody,
            ),
            buildOpponentSection(insight, playerNames, bundle),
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

    private fun buildGuaranteedSection(insight: TutorInsight, bundle: TemplateBundle): ExplanationSection {
        val body = if (insight.guaranteedTricks > 0) {
            val extraProbable = (insight.expectedTricks - insight.guaranteedTricks).coerceAtLeast(0.0)
            TemplateCatalog.render(
                bundle.guaranteedSome,
                mapOf(
                    "guaranteed" to insight.guaranteedTricks.toString(),
                    "cards" to insight.guaranteedCards.joinToString(", ") { it.shortLabel },
                    "probable" to TemplateCatalog.fmt2(extraProbable),
                    "expTricks" to TemplateCatalog.fmt2(insight.expectedTricks),
                ),
            )
        } else {
            TemplateCatalog.render(
                bundle.guaranteedNone,
                mapOf("expTricks" to TemplateCatalog.fmt2(insight.expectedTricks)),
            )
        }
        return ExplanationSection(ExplanationSectionKey.GUARANTEED_VS_PROBABLE, bundle.guaranteedHeading, body)
    }

    private fun buildSuitMathSection(
        insight: TutorInsight,
        suitOdds: SuitOdds,
        bundle: TemplateBundle,
    ): ExplanationSection {
        val base = TemplateCatalog.render(
            bundle.suitMathBody,
            mapOf(
                "held" to suitOdds.heldCount.toString(),
                "suit" to suitOdds.suit.displayName.lowercase(),
                "remaining" to suitOdds.unseenRemainingCount.toString(),
                "opponents" to suitOdds.activeOpponentCount.toString(),
                "voidPct" to TemplateCatalog.fmtPct(suitOdds.probSomeoneVoid),
                "trumpPct" to TemplateCatalog.fmtPct(suitOdds.probOpponentCanTrumpLead),
                "played" to insight.cardsPlayedCount.toString(),
                "unseen" to insight.cardsUnseenCount.toString(),
            ),
        )
        val removedNote = if (insight.removedCardsCount > 0) {
            TemplateCatalog.render(
                bundle.suitMathRemovedNote,
                mapOf("removed" to insight.removedCardsCount.toString()),
            )
        } else {
            ""
        }
        return ExplanationSection(ExplanationSectionKey.SUIT_LENGTH_MATH, bundle.suitMathHeading, base + removedNote)
    }

    private fun buildVoidSection(
        insight: TutorInsight,
        primarySuit: SuitOdds,
        playerNames: List<String>,
        bundle: TemplateBundle,
    ): ExplanationSection {
        val proven = insight.voidInferences.filter { it.isProven }
        val body = if (proven.isNotEmpty()) {
            proven.joinToString("; ") { inf ->
                TemplateCatalog.render(
                    bundle.voidProvenItem,
                    mapOf(
                        "player" to playerNames.getOrElse(inf.playerIndex) { "Seat ${inf.playerIndex + 1}" },
                        "suit" to inf.suit.displayName,
                        "reason" to inf.reason,
                    ),
                )
            }
        } else {
            val risky = insight.voidInferences.take(2)
            if (risky.isNotEmpty()) {
                risky.joinToString("; ") { inf ->
                    TemplateCatalog.render(
                        bundle.voidRiskItem,
                        mapOf(
                            "player" to playerNames.getOrElse(inf.playerIndex) { "Seat ${inf.playerIndex + 1}" },
                            "pct" to TemplateCatalog.fmtPct(inf.probability),
                            "suit" to inf.suit.displayName,
                        ),
                    )
                }
            } else {
                TemplateCatalog.render(
                    bundle.voidNoneBody,
                    mapOf(
                        "suit" to primarySuit.suit.displayName,
                        "pct" to TemplateCatalog.fmtPct(primarySuit.probSomeoneVoid),
                    ),
                )
            }
        }
        return ExplanationSection(ExplanationSectionKey.VOID_INFERENCE, bundle.voidHeading, body)
    }

    private fun buildTurnOrderSection(turn: TurnOrderAnalysis, bundle: TemplateBundle): ExplanationSection {
        val template = when (turn.summaryKey) {
            "BID_FIRST" -> bundle.turnOrderBidFirst
            "BID_MIDDLE" -> bundle.turnOrderBidMiddle
            "BID_LAST" -> bundle.turnOrderBidLast
            "PLAY_LEAD" -> bundle.turnOrderPlayLead
            "PLAY_LAST" -> bundle.turnOrderPlayLast
            else -> bundle.turnOrderPlayMiddle
        }
        val body = TemplateCatalog.render(
            template,
            mapOf(
                "pos" to turn.seatPositionInOrder.toString(),
                "total" to turn.totalSeats.toString(),
                "announced" to turn.announcedCallsSoFar.toString(),
                "sumBids" to turn.sumAnnouncedCalls.toString(),
                "handSize" to turn.handSize.toString(),
            ),
        )
        return ExplanationSection(ExplanationSectionKey.TURN_ORDER, bundle.turnOrderHeading, body)
    }

    private fun buildCallEvSection(
        chosen: CallEvaluation,
        neighbours: List<CallEvaluation>,
        bundle: TemplateBundle,
    ): ExplanationSection {
        val neighbourText = neighbours.joinToString(", ") { ev ->
            "call ${ev.call} = ${TemplateCatalog.fmt2(
                ev.expectedScore,
            )} pts (${TemplateCatalog.fmtPct(ev.makeProbability)}%)"
        }
        val body = TemplateCatalog.render(
            bundle.callEvSummary,
            mapOf(
                "call" to chosen.call.toString(),
                "ev" to TemplateCatalog.fmt2(chosen.expectedScore),
                "makePct" to TemplateCatalog.fmtPct(chosen.makeProbability),
                "underPct" to TemplateCatalog.fmtPct(chosen.bustUnderProbability),
                "overPct" to TemplateCatalog.fmtPct(chosen.bustOverProbability),
                "neighbours" to neighbourText,
            ),
        )
        return ExplanationSection(ExplanationSectionKey.CALL_EV_COMPARISON, bundle.callEvHeading, body)
    }

    private fun buildOpponentSection(
        insight: TutorInsight,
        playerNames: List<String>,
        bundle: TemplateBundle,
    ): ExplanationSection {
        val observed = insight.opponentNotes.filter { it.roundsObserved > 0 }
        val body = if (observed.isEmpty()) {
            bundle.opponentFirstRound
        } else {
            observed.joinToString(" · ") { note ->
                TemplateCatalog.render(
                    bundle.opponentProfileLine,
                    mapOf(
                        "player" to playerNames.getOrElse(note.playerIndex) { "Seat ${note.playerIndex + 1}" },
                        "policy" to (bundle.policyLabels[note.dominantPolicy] ?: note.dominantPolicy.name),
                        "rounds" to note.roundsObserved.toString(),
                        "bias" to TemplateCatalog.fmtSigned(note.meanBidBias),
                        "bustPct" to TemplateCatalog.fmtPct(note.bustRate),
                    ),
                )
            }
        }
        return ExplanationSection(ExplanationSectionKey.OPPONENT_PROFILE, bundle.opponentHeading, body)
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
