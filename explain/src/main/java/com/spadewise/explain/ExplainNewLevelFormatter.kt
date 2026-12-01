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
        return LevelExplanation(
            level = ExplanationLevel.EXPLAIN_NEW,
            headline = steps.first().body,
            bodyParagraphs = steps.dropLast(1).map { "${it.stepNumber}. ${it.title}: ${it.body}" },
            actionLine = steps.last().body,
            steps = steps,
        )
    }

    fun formatPlay(insight: PlayInsight, playerNames: List<String>, locale: ExplanationLocale): LevelExplanation {
        val focusSuit = pickFocusSuit(insight, insight.leadSuit ?: insight.recommendedCard.suit)
        val steps = when (locale) {
            ExplanationLocale.BN -> buildPlayStepsBn(insight, playerNames, focusSuit)
            else -> buildPlayStepsEn(insight, playerNames, focusSuit)
        }
        return LevelExplanation(
            level = ExplanationLevel.EXPLAIN_NEW,
            headline = steps.first().body,
            bodyParagraphs = steps.dropLast(1).map { "${it.stepNumber}. ${it.title}: ${it.body}" },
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
                        "${plays.size} cards played, with $spadesInTrick Spade(s).",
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
                    "$winnerName played the strongest card (${winPlay.card.shortLabel}), so $winnerName wins.",
                    highlightedCards = winCardList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
                MathStep(
                    7,
                    "Next step",
                    "$winnerName leads the next trick first.",
                    highlightedCards = winCardList,
                    cardSource = CardHighlightSource.CURRENT_TRICK,
                ),
            )
        }
        return LevelExplanation(
            level = ExplanationLevel.EXPLAIN_NEW,
            headline = steps.first().body,
            bodyParagraphs = steps.dropLast(1).map { "${it.stepNumber}. ${it.title}: ${it.body}" },
            actionLine = steps.last().body,
            steps = steps,
        )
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
        val outOf10 = TableFractionMath.toOutOfTenPhrase(immediateCount.toDouble() / total.toDouble(), locale)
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
            listOf(
                MathStep(1, "The question", "How does this rule edit affect your current hand and advice?"),
                MathStep(2, "What changed", "Updated rules: $diffText."),
                MathStep(3, "Count step by step", "${diffs.size} rule(s) edited; $immediateCount apply right now."),
                MathStep(4, "Turn count into fraction", "Immediate rule share: $immediateCount / $total."),
                MathStep(5, "Percent and out of 10", "That is $outOf10 ($pct% apply right away)."),
                MathStep(6, "What it means", meaning),
                MathStep(7, "Action line", newAdviceSummary ?: "Continue playing under the updated rules."),
            )
        }
        return LevelExplanation(
            level = ExplanationLevel.EXPLAIN_NEW,
            headline = steps.first().body,
            bodyParagraphs = steps.dropLast(1).map { "${it.stepNumber}. ${it.title}: ${it.body}" },
            actionLine = steps.last().body,
            steps = steps,
        )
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
        val makeOutOf10 = TableFractionMath.toOutOfTenPhrase(chosenEval.makeProbability, ExplanationLocale.EN)
        val rec = insight.recommendedCall

        return listOf(
            MathStep(
                stepNumber = 1,
                title = "The question",
                body = "How many tricks can your hand safely win if you call $rec?",
            ),
            MathStep(
                stepNumber = 2,
                title = "What we see in your cards",
                body = visibleHandSummary,
                highlightedCards = (gCards + suitCards).distinct(),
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
                title = "Turn counts into fractions",
                body = "Unseen $focusName cards are ${focusSuit.unseenRemainingCount}/$unseenTotal of remaining " +
                    "cards. Void risk is $voidFracNum/$voidFracDen, and call $rec make chance is " +
                    "$makeFracNum/$voidFracDen.",
                formula = "Suit share = ${focusSuit.unseenRemainingCount}/$unseenTotal · " +
                    "Make chance = $makeFracNum/$voidFracDen",
                highlightedCards = suitCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 5,
                title = "About X out of 10 and percent",
                body = "Calling $rec succeeds $makeOutOf10 ($makeFracNum%). " +
                    "You have ${insight.guaranteedTricks} sure tricks and expect about " +
                    "${insight.expectedTricks.roundToInt()} tricks overall.",
                formula = "$makeFracNum% = $makeOutOf10",
                highlightedCards = gCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 6,
                title = "What this means for your bid",
                body = if (insight.guaranteedTricks > 0) {
                    "Your sure cards (${gCards.joinToString(" ") { it.shortLabel }}) cannot be beaten. " +
                        "Combined with $focusName odds, $rec stays safely inside your tolerance limit."
                } else {
                    "Because no single trick is 100% safe against rival Spades, calling $rec avoids overbidding."
                },
                highlightedCards = gCards,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 7,
                title = "Your clear move",
                body = "Call $rec because it gives a $makeFracNum% ($makeOutOf10) chance to make your bid.",
                highlightedCards = gCards,
                cardSource = CardHighlightSource.HAND,
            ),
        )
    }

    private fun buildPlayStepsEn(
        insight: PlayInsight,
        playerNames: List<String>,
        focusSuit: SuitOdds,
    ): List<MathStep> {
        val card = insight.recommendedCard
        val cardStr = card.shortLabel
        val hand = insight.viewerHand
        val suitCards = hand.filter { it.suit == focusSuit.suit }
        val trickCards = insight.currentTrickPlays.map { it.card }
        val winPct = if (insight.isRecommendedWinGuaranteed) {
            100
        } else {
            TableFractionMath.toWholePercent(insight.recommendedWinProbability)
        }
        val winOutOf10 = if (insight.isRecommendedWinGuaranteed) {
            "10 out of 10 times (proven guaranteed)"
        } else {
            TableFractionMath.toOutOfTenPhrase(insight.recommendedWinProbability, ExplanationLocale.EN)
        }
        val unseenTotal = insight.cardsUnseenCount.coerceAtLeast(1)
        val tableDesc = if (trickCards.isEmpty()) {
            "No cards are on the table yet — you lead this trick."
        } else {
            val trickPairs = insight.currentTrickPlays.joinToString(", ") { play ->
                val seatName = playerNames.getOrElse(play.playerIndex) { "Seat ${play.playerIndex + 1}" }
                "$seatName played ${play.card.shortLabel}"
            }
            "Table shows: $trickPairs. You hold ${hand.size} cards " +
                "(${suitCards.size} in ${focusSuit.suit.displayName})."
        }

        val meaning = when {
            insight.isRecommendedWinGuaranteed ->
                "Zero hidden cards can beat $cardStr, so playing it wins this trick for sure."
            insight.recommendedWinProbability < 0.25 ->
                "Your win odds with $cardStr are low, so playing it preserves stronger cards for later tricks."
            insight.callContext.overtrickHeadroom == 0 && insight.callContext.tricksNeededToMake == 0 ->
                "You have zero extra-trick headroom left on your call of ${insight.callContext.myCall}, " +
                    "so avoid unneeded wins."
            else ->
                "$cardStr helps you reach the ${insight.callContext.tricksNeededToMake} more tricks needed " +
                    "for your call of ${insight.callContext.myCall}."
        }
        val legalCount = insight.legalCards.size.coerceAtLeast(1)
        val step2Src = if (trickCards.isNotEmpty()) CardHighlightSource.CURRENT_TRICK else CardHighlightSource.HAND

        return listOf(
            MathStep(
                stepNumber = 1,
                title = "The question",
                body = "Which legal card gives the best result right now from $legalCount choice(s)?",
            ),
            MathStep(
                stepNumber = 2,
                title = "What we see on screen",
                body = tableDesc,
                highlightedCards = trickCards.ifEmpty { suitCards.ifEmpty { listOf(card) } },
                cardSource = step2Src,
            ),
            MathStep(
                stepNumber = 3,
                title = "Count step by step",
                body = "From 13 ${focusSuit.suit.displayName}, you hold ${focusSuit.heldCount} and " +
                    "${focusSuit.playedCount} were played, leaving ${focusSuit.unseenRemainingCount} " +
                    "unseen in $unseenTotal hidden cards.",
                formula = "13 - ${focusSuit.heldCount} held - ${focusSuit.playedCount} played = " +
                    "${focusSuit.unseenRemainingCount} unseen",
                highlightedCards = suitCards.ifEmpty { listOf(card) },
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 4,
                title = "Turn count into a fraction",
                body = "Unseen ${focusSuit.suit.displayName} cards make up " +
                    "${focusSuit.unseenRemainingCount}/$unseenTotal of hidden cards. " +
                    "$cardStr wins this trick in $winPct/100 of valid deals.",
                formula = "Suit share = ${focusSuit.unseenRemainingCount}/$unseenTotal · Win = $winPct/100",
                highlightedCards = listOf(card),
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 5,
                title = "About X out of 10 and percent",
                body = "$cardStr wins this trick $winOutOf10 ($winPct%).",
                formula = "$winPct% = $winOutOf10",
                highlightedCards = listOf(card),
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 6,
                title = "What it means for this play",
                body = meaning,
                highlightedCards = listOf(card),
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 7,
                title = "Your clear move",
                body = "Play $cardStr because it gives your highest expected round score.",
                highlightedCards = listOf(card),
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

    private fun buildPlayStepsBn(
        insight: PlayInsight,
        @Suppress("UNUSED_PARAMETER") playerNames: List<String>,
        focusSuit: SuitOdds,
    ): List<MathStep> {
        val card = insight.recommendedCard
        val suitName = BanglaExplanationTemplates.suitNameBn(focusSuit.suit)
        val winPct = if (insight.isRecommendedWinGuaranteed) {
            100
        } else {
            TableFractionMath.toWholePercent(insight.recommendedWinProbability)
        }
        val probForPhrase = if (insight.isRecommendedWinGuaranteed) 1.0 else insight.recommendedWinProbability
        val outOf10 = TableFractionMath.toOutOfTenPhrase(probForPhrase, ExplanationLocale.BN)
        val unseenTotal = insight.cardsUnseenCount.coerceAtLeast(1)
        val trickCards = insight.currentTrickPlays.map { it.card }
        val cardOnly = listOf(card)
        val step2Desc = if (trickCards.isEmpty()) {
            "আপনি প্রথম চাল দিচ্ছেন।"
        } else {
            "টেবিলে ${trickCards.size}টি কার্ড পড়েছে: ${trickCards.joinToString(" ") { it.shortLabel }}।"
        }
        val step2Src = if (trickCards.isNotEmpty()) CardHighlightSource.CURRENT_TRICK else CardHighlightSource.HAND
        return listOf(
            MathStep(1, "মূল প্রশ্ন", "এখন কোন কার্ডটি খেললে সবচেয়ে ভালো ফল আসবে?"),
            MathStep(
                2,
                "চোখের সামনে কার্ড",
                step2Desc,
                highlightedCards = trickCards.ifEmpty { cardOnly },
                cardSource = step2Src,
            ),
            MathStep(
                3,
                "ধাপে ধাপে গণনা",
                "১৩টি $suitName থেকে হাতে ${focusSuit.heldCount}টি ও খেলা হয়েছে ${focusSuit.playedCount}টি, " +
                    "বাকি অজানা ${focusSuit.unseenRemainingCount}টি।",
                highlightedCards = cardOnly,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                4,
                "ভগ্নাংশ হিসাব",
                "অজানা অংশ ${focusSuit.unseenRemainingCount}/$unseenTotal এবং " +
                    "${card.shortLabel} জয়ের হার $winPct/১০০।",
                highlightedCards = cardOnly,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                5,
                "১০-এ কত এবং শতকরা",
                "${card.shortLabel} এই হাত জেতে $outOf10 ($winPct%)।",
                highlightedCards = cardOnly,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                6,
                "এর অর্থ কী",
                "আপনার কল ${insight.callContext.myCall} নিরাপদ রাখতে ${card.shortLabel} সেরা ভারসাম্য দেয়।",
                highlightedCards = cardOnly,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                7,
                "চূড়ান্ত চাল",
                "${card.shortLabel} খেলুন কারণ এটি সর্বোচ্চ গড় স্কোর দেয়।",
                highlightedCards = cardOnly,
                cardSource = CardHighlightSource.HAND,
            ),
        )
    }

    private fun pickFocusSuit(insight: TutorInsight, preferredSuit: Suit?): SuitOdds =
        preferredSuit?.let { s -> insight.suitOdds.firstOrNull { it.suit == s } }
            ?: insight.suitOdds.firstOrNull { !it.suit.isTrump && it.heldCount > 0 }
            ?: insight.suitOdds.first()
}
