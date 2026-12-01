package com.spadewise.explain

import com.spadewise.engine.GameEngine
import com.spadewise.engine.RuleChangeTiming
import com.spadewise.engine.RuleDiffItem
import com.spadewise.engine.Suit
import com.spadewise.engine.Trick
import com.spadewise.tutor.CallEvaluation
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.SuitOdds
import com.spadewise.tutor.TutorInsight
import kotlin.math.roundToInt

/**
 * Level 2 ("Explain Like I'm New") formatter:
 * Always builds 7 numbered small steps assuming zero card or probability background.
 * Every number traces directly to visible cards, and each [MathStep] carries exact
 * [MathStep.highlightedCards] so tapping a step highlights those cards on screen.
 */
internal object ExplainNewLevelFormatter {

    fun formatCall(insight: CallInsight, chosenEval: CallEvaluation, locale: ExplanationLocale): LevelExplanation {
        val focusSuit = pickFocusSuit(insight, null)
        val steps = when (locale) {
            ExplanationLocale.BN -> buildCallStepsBn(insight, chosenEval, focusSuit)
            else -> buildCallStepsEn(insight, chosenEval, focusSuit)
        }
        val headline = if (locale == ExplanationLocale.BN) {
            "ধাপে ধাপে ব্যাখ্যা: কেন ${insight.recommendedCall} কল"
        } else {
            "Walkthrough: Why Call ${insight.recommendedCall}"
        }
        return toLevelExplanation(headline, steps, locale)
    }

    fun formatPlay(insight: PlayInsight, playerNames: List<String>, locale: ExplanationLocale): LevelExplanation {
        val focusSuit = pickFocusSuit(insight, insight.leadSuit ?: insight.recommendedCard.suit)
        val steps = when (locale) {
            ExplanationLocale.BN -> ExplainNewPlaySteps.buildBn(insight, focusSuit)
            else -> ExplainNewPlaySteps.buildEn(insight, playerNames, focusSuit)
        }
        val headline = if (locale == ExplanationLocale.BN) {
            "ধাপে ধাপে ব্যাখ্যা: কেন ${insight.recommendedCard.shortLabel}"
        } else {
            "Walkthrough: Why Play ${insight.recommendedCard.shortLabel}"
        }
        return toLevelExplanation(headline, steps, locale)
    }

    private fun toLevelExplanation(
        headline: String,
        steps: List<MathStep>,
        locale: ExplanationLocale,
    ): LevelExplanation {
        val summaryIntro = if (locale == ExplanationLocale.BN) {
            "চোখের সামনের কার্ড থেকে সহজ ৭টি ধাপ:"
        } else {
            "7 small steps traced from visible cards:"
        }
        return LevelExplanation(
            level = ExplanationLevel.EXPLAIN_NEW,
            headline = headline,
            bodyParagraphs = listOf(summaryIntro, steps[5].body),
            actionLine = steps.last().body,
            steps = steps,
        )
    }

    fun formatTrickOutcome(
        trick: Trick,
        winnerName: String,
        playerNames: List<String>,
        locale: ExplanationLocale,
    ): LevelExplanation {
        val plays = trick.plays
        val leadCard = plays.first().card
        val winPlay = GameEngine.determineTrickWinner(plays)
        val cardsList = plays.map { it.card }
        val spadesInTrick = plays.count { it.card.suit.isTrump }
        val playedSummary = plays.joinToString(", ") { play ->
            val seatName = playerNames.getOrElse(play.playerIndex) { "Seat ${play.playerIndex + 1}" }
            "$seatName ${play.card.shortLabel}"
        }
        val winCardList = listOf(winPlay.card)
        val steps = if (locale == ExplanationLocale.BN) {
            listOf(
                MathStep(1, "মূল প্রশ্ন", "হাত ${trick.trickNumber} কে জিতল এবং কেন?"),
                MathStep(
                    2,
                    "টেবিলের কার্ড",
                    "সবাই মিলে খেলেছে: $playedSummary।",
                    highlightedCards = cardsList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(
                    3,
                    "ধাপে ধাপে গণনা",
                    "প্রথম চাল ছিল ${leadCard.shortLabel}। মোট ${plays.size}টি কার্ড ও ${spadesInTrick}টি ইস্কাবন।",
                    highlightedCards = listOf(leadCard),
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(
                    4,
                    "তুলনা ভগ্নাংশ",
                    "${plays.size}টি কার্ডের মধ্যে সেরা ১টি কার্ড (${winPlay.card.shortLabel}) জিতেছে।",
                    highlightedCards = winCardList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(5, "নিয়ম অনুযায়ী মান", "জয়ের হার ১০-এ ১০ (১০০%) — হাত শেষ হয়েছে।"),
                MathStep(
                    6,
                    "এর অর্থ",
                    "$winnerName সর্বোচ্চ কার্ড ${winPlay.card.shortLabel} দিয়ে হাত জিতেছে।",
                    highlightedCards = winCardList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(
                    7,
                    "পরের পদক্ষেপ",
                    "পরের হাতের প্রথম চাল দেবেন $winnerName।",
                    highlightedCards = winCardList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
            )
        } else {
            val isYou = winnerName.equals("You", ignoreCase = true)
            val winVerb = if (isYou) "win" else "wins"
            val leadVerb = if (isYou) "lead" else "leads"
            val spadeNoun = if (spadesInTrick == 1) "Spade" else "Spades"
            val cardNoun = if (plays.size == 1) "card" else "cards"
            listOf(
                MathStep(1, "The question", "Who won trick ${trick.trickNumber} and why?"),
                MathStep(
                    2,
                    "Visible table cards",
                    "Played cards on table: $playedSummary.",
                    highlightedCards = cardsList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(
                    3,
                    "Count step by step",
                    "${leadCard.shortLabel} led ${leadCard.suit.displayName}. " +
                        "${plays.size} $cardNoun played, with $spadesInTrick $spadeNoun.",
                    highlightedCards = listOf(leadCard),
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(
                    4,
                    "Exact winning fraction",
                    "Out of ${plays.size} cards played, 1 strongest card wins: ${winPlay.card.shortLabel}.",
                    highlightedCards = winCardList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(5, "Result certainty", "Result is 10 out of 10 (100% finished)."),
                MathStep(
                    6,
                    "What it means",
                    "$winnerName played the strongest card (${winPlay.card.shortLabel}), so $winnerName $winVerb.",
                    highlightedCards = winCardList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(
                    7,
                    "Next step",
                    "$winnerName $leadVerb the next trick first.",
                    highlightedCards = winCardList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
            )
        }
        val outcomeHeadline = if (locale == ExplanationLocale.BN) {
            "ধাপে ধাপে ব্যাখ্যা: হাত ${trick.trickNumber}-এর ফল"
        } else {
            "Walkthrough: Trick ${trick.trickNumber} Result"
        }
        return toLevelExplanation(outcomeHeadline, steps, locale)
    }

    fun formatRuleChangeImpact(
        diffs: List<RuleDiffItem>,
        adviceChanged: Boolean,
        newAdviceSummary: String?,
        locale: ExplanationLocale,
    ): LevelExplanation {
        val diffText = diffs.joinToString("; ") { "${it.fieldName}: ${it.oldValue} -> ${it.newValue}" }
        val firstTiming = diffs.firstOrNull()?.timing ?: RuleChangeTiming.IMMEDIATE
        val immediateCount = diffs.count { it.timing == RuleChangeTiming.IMMEDIATE }
        val total = diffs.size.coerceAtLeast(1)
        val pct = TableFractionMath.toWholePercent(immediateCount.toDouble() / total.toDouble())
        val outOf10 = TableFractionMath.toOutOfTenPhrase(
            immediateCount.toDouble() / total.toDouble(),
            locale,
            isProvenCertain = immediateCount == total,
        )
        val steps = if (locale == ExplanationLocale.BN) {
            listOf(
                MathStep(1, "মূল প্রশ্ন", "নতুন নিয়ম আমাদের খেলার ওপর কী প্রভাব ফেলছে?"),
                MathStep(2, "পরিবর্তিত নিয়ম", "পরিবর্তনসমূহ: $diffText।"),
                MathStep(
                    3,
                    "ধাপে ধাপে গণনা",
                    "মোট ${diffs.size}টি নিয়ম বদলেছে, যার মধ্যে ${immediateCount}টি এখনই কার্যকর।",
                ),
                MathStep(4, "ভগ্নাংশ", "তাৎক্ষণিক পরিবর্তনের হার: $immediateCount / $total।"),
                MathStep(5, "শতকরা হিসাব", "$outOf10 ($pct%) পরিবর্তন এখনই চালু হয়েছে।"),
                MathStep(
                    6,
                    "এর অর্থ",
                    if (adviceChanged) {
                        "এই নিয়মে আপনার সেরা চালের হিসাব বদলেছে।"
                    } else {
                        "আপনার বর্তমান সেরা চাল একই আছে।"
                    },
                ),
                MathStep(7, "পরামর্শ", newAdviceSummary ?: "নতুন নিয়ম অনুযায়ী খেলা চালিয়ে যান।"),
            )
        } else {
            val timingLabel = when (firstTiming) {
                RuleChangeTiming.NEXT_TRICK -> "starting on the next trick"
                RuleChangeTiming.NEXT_ROUND -> "starting next round"
                RuleChangeTiming.IMMEDIATE -> "immediately"
            }
            val meaning = if (adviceChanged) {
                "Because rules changed $timingLabel, expected scores shifted and updated your best move."
            } else {
                "Even with these new rules ($timingLabel), your best move remains the same."
            }
            val ruleNoun = if (diffs.size == 1) "rule" else "rules"
            val applyVerb = if (immediateCount == 1) "applies" else "apply"
            listOf(
                MathStep(1, "The question", "How does this rule edit affect your current hand and advice?"),
                MathStep(2, "What changed", "Updated rules: $diffText."),
                MathStep(
                    3,
                    "Count step by step",
                    "${diffs.size} $ruleNoun edited; $immediateCount $applyVerb now.",
                ),
                MathStep(4, "Write count as a fraction", "Immediate rule share: $immediateCount / $total."),
                MathStep(5, "Percent and out of 10", "That is $outOf10 ($pct% apply right away)."),
                MathStep(6, "What it means", meaning),
                MathStep(7, "Action line", newAdviceSummary ?: "Continue playing under the updated rules."),
            )
        }
        val impactHeadline = if (locale == ExplanationLocale.BN) {
            "ধাপে ধাপে ব্যাখ্যা: নিয়ম বদলের প্রভাব"
        } else {
            "Walkthrough: Rule Change Impact"
        }
        return toLevelExplanation(impactHeadline, steps, locale)
    }

    private fun buildCallStepsEn(
        insight: CallInsight,
        chosenEval: CallEvaluation,
        focusSuit: SuitOdds,
    ): List<MathStep> {
        val hand = insight.viewerHand
        val suitCards = hand.filter { it.suit == focusSuit.suit }
        val spades = hand.filter { it.suit == Suit.SPADES }
        val gCards = insight.guaranteedCards
            .ifEmpty { spades.take(2) }
            .ifEmpty { hand.sortedByDescending { it.rank.strength }.take(3) }
        val visibleHandSummary = if (hand.isEmpty()) {
            "Your hand has ${insight.turnOrder.handSize} cards."
        } else {
            val listText = suitCards.joinToString(" ") { it.shortLabel }.ifEmpty { "none" }
            "You hold ${hand.size} cards, including ${suitCards.size} ${focusSuit.suit.displayName} " +
                "($listText) and ${spades.size} Spades."
        }
        val unseenTotal = insight.cardsUnseenCount.coerceAtLeast(1)
        val removedNote = if (insight.removedCardsCount > 0) {
            " minus ${insight.removedCardsCount} set aside"
        } else {
            ""
        }
        val focusName = focusSuit.suit.displayName
        val voidFracDen = 100
        val voidFracNum = TableFractionMath.toWholePercent(focusSuit.probSomeoneVoid)
        val makeFracNum = TableFractionMath.toWholePercent(chosenEval.makeProbability)
        val makeOutOf10 = TableFractionMath.toOutOfTenPhrase(
            chosenEval.makeProbability,
            ExplanationLocale.EN,
            isProvenCertain = chosenEval.makeProbability >= 0.995,
        )
        val rec = insight.recommendedCall
        val sureWord = if (insight.guaranteedTricks == 1) "sure trick" else "sure tricks"
        val expWhole = insight.expectedTricks.roundToInt()
        val expWord = if (expWhole == 1) "trick" else "tricks"
        val pctArticle = if (makeFracNum in 80..89 || makeFracNum in setOf(8, 11, 18)) {
            "an"
        } else {
            "a"
        }

        return listOf(
            MathStep(
                stepNumber = 1,
                title = "The question",
                body = "How many tricks (rounds won) can your hand safely win if you call (bid) $rec?",
            ),
            MathStep(
                stepNumber = 2,
                title = "What we see in your cards",
                body = visibleHandSummary,
                highlightedCards = (gCards + spades + suitCards).distinct(),
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 3,
                title = "Count step by step",
                body = "Every suit has 13 cards. You hold ${focusSuit.heldCount} $focusName$removedNote, " +
                    "leaving ${focusSuit.unseenRemainingCount} $focusName hidden inside $unseenTotal unseen cards.",
                formula = "13 - ${focusSuit.heldCount} held = ${focusSuit.unseenRemainingCount} $focusName out",
                highlightedCards = suitCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 4,
                title = "Write counts as fractions",
                body = "Unseen $focusName cards are ${focusSuit.unseenRemainingCount} out of $unseenTotal " +
                    "(${focusSuit.unseenRemainingCount}/$unseenTotal). Chance someone has zero $focusName " +
                    "is $voidFracNum out of $voidFracDen ($voidFracNum/$voidFracDen), and chance to win " +
                    "enough tricks for call $rec is $makeFracNum out of $voidFracDen " +
                    "($makeFracNum/$voidFracDen).",
                formula = "Suit share = ${focusSuit.unseenRemainingCount}/$unseenTotal · " +
                    "Call success = $makeFracNum/$voidFracDen",
                highlightedCards = suitCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 5,
                title = "About X out of 10 and percent",
                body = "Calling $rec succeeds $makeOutOf10 ($makeFracNum%). " +
                    "You have ${insight.guaranteedTricks} $sureWord and expect about $expWhole $expWord overall.",
                formula = "$makeFracNum% = $makeOutOf10",
                highlightedCards = gCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 6,
                title = "What this means for your bid",
                body = if (insight.guaranteedTricks > 0) {
                    "Your sure cards (${gCards.joinToString(" ") { it.shortLabel }}) cannot be beaten. " +
                        "Combined with $focusName odds, $rec stays within the safe extra-trick room your rules allow."
                } else {
                    "Because no single trick is 100% safe against rival Spades, calling $rec avoids overbidding."
                },
                highlightedCards = gCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 7,
                title = "Your clear move",
                body = "Call $rec because it gives $pctArticle $makeFracNum% ($makeOutOf10) chance to make your bid.",
                highlightedCards = gCards,
                cardSource = CardHighlightSource.HAND,
            ),
        )
    }

    private fun buildCallStepsBn(
        insight: CallInsight,
        chosenEval: CallEvaluation,
        focusSuit: SuitOdds,
    ): List<MathStep> {
        val suitCards = insight.viewerHand.filter { it.suit == focusSuit.suit }
        val suitName = BanglaExplanationTemplates.suitNameBn(focusSuit.suit)
        val makePct = TableFractionMath.toWholePercent(chosenEval.makeProbability)
        val outOf10 = TableFractionMath.toOutOfTenPhrase(chosenEval.makeProbability, ExplanationLocale.BN)
        val unseenTotal = insight.cardsUnseenCount.coerceAtLeast(1)
        val rec = insight.recommendedCall
        val keyCards = insight.guaranteedCards
            .ifEmpty { insight.viewerHand.sortedByDescending { it.rank.strength }.take(3) }
        val hi = suitCards.ifEmpty { keyCards }
        return listOf(
            MathStep(1, "মূল প্রশ্ন", "এই হাত নিয়ে $rec কল করা কেন সবচেয়ে নিরাপদ?"),
            MathStep(
                2,
                "চোখের সামনে যা দেখছেন",
                "আপনার হাতে ${insight.viewerHand.size}টি কার্ড আছে, যার মধ্যে ${suitCards.size}টি $suitName।",
                highlightedCards = hi,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                3,
                "ধাপে ধাপে গণনা",
                "প্রতিটি রঙে ১৩টি কার্ড। হাতে ${focusSuit.heldCount}টি থাকায় বাইরে অজানা " +
                    "${focusSuit.unseenRemainingCount}টি $suitName (মোট অজানা ${unseenTotal}টি)।",
                highlightedCards = suitCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                4,
                "ভগ্নাংশ হিসাব",
                "$suitName-এর অজানা অংশ ${focusSuit.unseenRemainingCount}/$unseenTotal এবং " +
                    "$rec কল পূরণের হার $makePct/১০০।",
                highlightedCards = suitCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                5,
                "১০-এ কত এবং শতকরা",
                "$rec কল সফল হয় $outOf10 ($makePct%)। নিশ্চিত হাত ${insight.guaranteedTricks}টি।",
                highlightedCards = keyCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                6,
                "এর অর্থ কী",
                "গড় ${insight.expectedTricks.roundToInt()}টি হাতের আশায় $rec কল নিরাপদ সীমার মধ্যে থাকে।",
                highlightedCards = keyCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                7,
                "চূড়ান্ত চাল",
                "$rec কল করুন কারণ সফল হওয়ার সম্ভাবনা $makePct%।",
                highlightedCards = keyCards,
                cardSource = CardHighlightSource.HAND,
            ),
        )
    }

    private fun pickFocusSuit(insight: TutorInsight, preferredSuit: Suit?): SuitOdds =
        preferredSuit?.let { s -> insight.suitOdds.firstOrNull { it.suit == s } }
            ?: insight.suitOdds.firstOrNull { !it.suit.isTrump && it.heldCount > 0 }
            ?: insight.suitOdds.first()
}
