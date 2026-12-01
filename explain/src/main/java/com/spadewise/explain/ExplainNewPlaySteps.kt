package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.Rank
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.SuitOdds

/**
 * Play-phase 7-step builder extracted from [ExplainNewLevelFormatter] to keep methods small and clear.
 */
internal object ExplainNewPlaySteps {

    fun buildEn(insight: PlayInsight, playerNames: List<String>, focusSuit: SuitOdds): List<MathStep> {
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
            "10 out of 10 times (proven sure)"
        } else {
            TableFractionMath.toOutOfTenPhrase(
                insight.recommendedWinProbability,
                ExplanationLocale.EN,
                isProvenCertain = false,
            )
        }
        val unseenTotal = insight.cardsUnseenCount.coerceAtLeast(1)
        val tableDesc = buildTableDescEn(insight, playerNames, hand.size, suitCards.size, focusSuit.suit.displayName)
        val isForcedOnly = insight.legalCards.size == 1
        val isSingletonClear = isSingletonKingLead(insight, card, hand)
        val meaning = buildPlayMeaningEn(insight, isForcedOnly, isSingletonClear)
        val clearMove = buildPlayClearMoveEn(insight, isForcedOnly, isSingletonClear)
        val legalCount = insight.legalCards.size.coerceAtLeast(1)
        val choiceWord = if (legalCount == 1) "choice" else "choices"
        val playedVerb = if (focusSuit.playedCount == 1) "was" else "were"
        val step2Src = if (trickCards.isNotEmpty()) CardHighlightSource.CURRENT_TRICK else CardHighlightSource.HAND
        val trumpNote = if (insight.leadSuit != null &&
            !insight.leadSuit!!.isTrump &&
            insight.legalCards.all { it.suit.isTrump }
        ) {
            " (rules require playing a Spade because you hold zero ${insight.leadSuit!!.displayName})"
        } else {
            ""
        }

        return listOf(
            MathStep(
                stepNumber = 1,
                title = "The question",
                body = "Which legal card gives the best result now from $legalCount $choiceWord$trumpNote?",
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
                    "${focusSuit.playedCount} $playedVerb played, leaving ${focusSuit.unseenRemainingCount} " +
                    "unseen in $unseenTotal hidden cards.",
                formula = "13 - ${focusSuit.heldCount} held - ${focusSuit.playedCount} played = " +
                    "${focusSuit.unseenRemainingCount} unseen",
                highlightedCards = suitCards.ifEmpty { listOf(card) },
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                stepNumber = 4,
                title = "Write count as a fraction",
                body = "Unseen ${focusSuit.suit.displayName} cards make up ${focusSuit.unseenRemainingCount} " +
                    "out of $unseenTotal (${focusSuit.unseenRemainingCount}/$unseenTotal) hidden cards. " +
                    "$cardStr wins this trick in $winPct out of 100 ($winPct/100) valid deals.",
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
                body = clearMove,
                highlightedCards = listOf(card),
                cardSource = CardHighlightSource.HAND,
            ),
        )
    }

    private fun buildTableDescEn(
        insight: PlayInsight,
        playerNames: List<String>,
        handSize: Int,
        suitCount: Int,
        suitDisplay: String,
    ): String {
        if (insight.currentTrickPlays.isEmpty()) {
            return "No cards are on the table yet — you lead this trick."
        }
        val trickPairs = insight.currentTrickPlays.joinToString(", ") { play ->
            val seatName = playerNames.getOrElse(play.playerIndex) { "Seat ${play.playerIndex + 1}" }
            "$seatName played ${play.card.shortLabel}"
        }
        val suitWord = if (suitCount == 1) "card" else "cards"
        return "Table shows: $trickPairs. You hold $handSize cards ($suitCount $suitWord in $suitDisplay)."
    }

    private fun isSingletonKingLead(insight: PlayInsight, card: Card, hand: List<Card>): Boolean =
        insight.currentTrickPlays.isEmpty() &&
            card.rank == Rank.KING &&
            hand.count { it.suit == card.suit } == 1 &&
            !card.suit.isTrump &&
            hand.any { it.suit.isTrump }

    private fun buildPlayMeaningEn(insight: PlayInsight, isForcedOnly: Boolean, isSingletonClear: Boolean): String {
        val card = insight.recommendedCard
        val cardStr = card.shortLabel
        return when {
            isForcedOnly ->
                "$cardStr is your only legal card now, so you must play it on this trick."
            insight.isRecommendedWinGuaranteed ->
                guaranteedWinMeaningEn(insight, card)
            isSingletonClear ->
                "Playing your lone $cardStr loses to the Ace now, clearing ${card.suit.displayName} " +
                    "so your Spades win tricks later."
            insight.recommendedWinProbability < 0.25 ->
                "Your win odds with $cardStr are low, so playing it keeps stronger cards for later tricks."
            insight.callContext.overtrickHeadroom == 0 && insight.callContext.tricksNeededToMake == 0 ->
                "You have zero extra-trick room left on your call of ${insight.callContext.myCall}, " +
                    "so avoid unneeded wins."
            else -> {
                val nNeed = insight.callContext.tricksNeededToMake
                val needWord = if (nNeed == 1) "trick" else "tricks"
                "$cardStr helps you reach the $nNeed more $needWord needed " +
                    "for your call of ${insight.callContext.myCall}."
            }
        }
    }

    private fun guaranteedWinMeaningEn(insight: PlayInsight, card: Card): String {
        val higherPlayed = insight.playedCards
            .filter { it.suit == card.suit && it.rank.strength > card.rank.strength }
            .sortedByDescending { it.rank.strength }
        return if (higherPlayed.isNotEmpty()) {
            val playedList = higherPlayed.joinToString(" ") { it.shortLabel }
            val prefix = if (higherPlayed.size == 1) {
                "Higher card ($playedList) was"
            } else {
                "Higher cards ($playedList) were"
            }
            "$prefix already played, so zero hidden cards can beat " +
                "${card.shortLabel} — it wins for sure."
        } else {
            "Zero hidden cards can beat ${card.shortLabel}, so playing it wins this trick for sure."
        }
    }

    private fun buildPlayClearMoveEn(insight: PlayInsight, isForcedOnly: Boolean, isSingletonClear: Boolean): String {
        val card = insight.recommendedCard
        val cardStr = card.shortLabel
        return when {
            isForcedOnly -> "Play $cardStr because it is your only legal card."
            insight.isRecommendedWinGuaranteed -> "Play $cardStr because no remaining card can beat it."
            isSingletonClear ->
                "Play $cardStr because clearing ${card.suit.displayName} lets your Spades win tricks later."
            insight.recommendedWinProbability < 0.25 ->
                "Play $cardStr because playing a low card keeps stronger cards for later tricks."
            card.suit.isTrump && insight.leadSuit != null && !insight.leadSuit!!.isTrump ->
                "Play $cardStr because playing a Spade beats the current top card."
            else ->
                "Play $cardStr because it gives your best chance to reach your call of ${insight.callContext.myCall}."
        }
    }

    fun buildBn(insight: PlayInsight, focusSuit: SuitOdds): List<MathStep> {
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
        val isForcedOnly = insight.legalCards.size == 1
        val meaningBn = if (isForcedOnly) {
            "এখন হাতে একমাত্র বৈধ কার্ড হলো ${card.shortLabel}, তাই এটিই খেলতে হবে।"
        } else {
            "আপনার কল ${insight.callContext.myCall} নিরাপদ রাখতে ${card.shortLabel} সেরা ভারসাম্য দেয়।"
        }
        val moveBn = if (isForcedOnly) {
            "${card.shortLabel} খেলুন কারণ এটিই আপনার একমাত্র বৈধ কার্ড।"
        } else {
            "${card.shortLabel} খেলুন কারণ এটি আপনার কল পূরণের সেরা সুযোগ দেয়।"
        }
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
                meaningBn,
                highlightedCards = cardOnly,
                cardSource = CardHighlightSource.HAND,
            ),
            MathStep(
                7,
                "চূড়ান্ত চাল",
                moveBn,
                highlightedCards = cardOnly,
                cardSource = CardHighlightSource.HAND,
            ),
        )
    }
}
