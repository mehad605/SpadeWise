package com.spadewise.explain

import com.spadewise.engine.Suit
import com.spadewise.tutor.CallEvaluation
import com.spadewise.tutor.SuitOdds
import com.spadewise.tutor.TurnOrderAnalysis
import com.spadewise.tutor.TutorInsight

/**
 * Structured section formatters invoked by [ExplanationBuilder].
 */
internal object ExplanationSections {

    fun localizedSuitName(suit: Suit, locale: ExplanationLocale): String = when (locale) {
        ExplanationLocale.BN -> BanglaExplanationTemplates.suitNameBn(suit)
        else -> suit.displayName
    }

    fun buildGuaranteedSection(insight: TutorInsight, bundle: TemplateBundle): ExplanationSection {
        val body = if (insight.guaranteedTricks > 0) {
            val extraProbable = (insight.expectedTricks - insight.guaranteedTricks).coerceAtLeast(0.0)
            TemplateCatalog.render(
                bundle.guaranteedSome,
                mapOf(
                    "guaranteed" to insight.guaranteedTricks.toString(),
                    "gPlural" to if (insight.guaranteedTricks == 1) "" else "s",
                    "cards" to insight.guaranteedCards.joinToString(", ") { it.shortLabel },
                    "probable" to TemplateCatalog.fmt1(extraProbable),
                    "expTricks" to TemplateCatalog.fmt1(insight.expectedTricks),
                ),
            )
        } else {
            TemplateCatalog.render(
                bundle.guaranteedNone,
                mapOf("expTricks" to TemplateCatalog.fmt1(insight.expectedTricks)),
            )
        }
        return ExplanationSection(ExplanationSectionKey.GUARANTEED_VS_PROBABLE, bundle.guaranteedHeading, body)
    }

    fun buildSuitMathSection(
        insight: TutorInsight,
        suitOdds: SuitOdds,
        bundle: TemplateBundle,
        locale: ExplanationLocale,
    ): ExplanationSection {
        val suitLabel = if (locale == ExplanationLocale.BN) {
            BanglaExplanationTemplates.suitNameBn(suitOdds.suit)
        } else {
            suitOdds.suit.displayName
        }
        val base = TemplateCatalog.render(
            bundle.suitMathBody,
            mapOf(
                "held" to suitOdds.heldCount.toString(),
                "suit" to suitLabel,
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

    fun buildVoidSection(
        insight: TutorInsight,
        primarySuit: SuitOdds,
        playerNames: List<String>,
        bundle: TemplateBundle,
        locale: ExplanationLocale,
    ): ExplanationSection {
        val proven = insight.voidInferences.filter { it.isProven }
        val body = if (proven.isNotEmpty()) {
            proven.joinToString("; ") { inf ->
                TemplateCatalog.render(
                    bundle.voidProvenItem,
                    mapOf(
                        "player" to playerNames.getOrElse(inf.playerIndex) { "Seat ${inf.playerIndex + 1}" },
                        "suit" to localizedSuitName(inf.suit, locale),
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
                            "suit" to localizedSuitName(inf.suit, locale),
                        ),
                    )
                }
            } else {
                TemplateCatalog.render(
                    bundle.voidNoneBody,
                    mapOf(
                        "suit" to localizedSuitName(primarySuit.suit, locale),
                        "pct" to TemplateCatalog.fmtPct(primarySuit.probSomeoneVoid),
                    ),
                )
            }
        }
        return ExplanationSection(ExplanationSectionKey.VOID_INFERENCE, bundle.voidHeading, body)
    }

    fun buildTurnOrderSection(turn: TurnOrderAnalysis, bundle: TemplateBundle): ExplanationSection {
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

    fun buildCallEvSection(
        chosen: CallEvaluation,
        neighbours: List<CallEvaluation>,
        bundle: TemplateBundle,
        locale: ExplanationLocale,
    ): ExplanationSection {
        val neighbourText = neighbours.joinToString(", ") { ev ->
            val pct = TemplateCatalog.fmtPct(ev.makeProbability)
            val pts = TemplateCatalog.fmt2(ev.expectedScore)
            if (locale == ExplanationLocale.BN) {
                "${ev.call} কল = $pts ($pct%)"
            } else {
                "call ${ev.call} = $pts pts ($pct%)"
            }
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

    fun buildOpponentSection(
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
}
