package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.GameEngine
import com.spadewise.engine.Rank
import com.spadewise.engine.RuleChangeTiming
import com.spadewise.engine.RuleDiffItem
import com.spadewise.engine.Suit
import com.spadewise.engine.Trick
import com.spadewise.tutor.CallEvaluation
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.PlayInsight
import kotlin.math.roundToInt

/**
 * Level 1 ("Quick — friend at the table") formatter:
 * - 1-3 short plain sentences, every sentence strictly < 20 words
 * - Names actual cards in the player's hand / trick
 * - Explains any game term inline, zero idioms, zero Latin abbreviations
 * - Ends with one clear action line ("Call X because Y." / "Play X because Y.")
 */
internal object QuickLevelFormatter {

    fun formatCall(insight: CallInsight, chosenEval: CallEvaluation, locale: ExplanationLocale): LevelExplanation =
        when (locale) {
            ExplanationLocale.BN -> formatCallBn(insight, chosenEval)
            ExplanationLocale.ES -> formatCallEs(insight, chosenEval)
            ExplanationLocale.EN -> formatCallEn(insight, chosenEval)
        }

    fun formatPlay(insight: PlayInsight, playerNames: List<String>, locale: ExplanationLocale): LevelExplanation =
        when (locale) {
            ExplanationLocale.BN -> formatPlayBn(insight, playerNames)
            ExplanationLocale.ES -> formatPlayEs(insight, playerNames)
            ExplanationLocale.EN -> formatPlayEn(insight, playerNames)
        }

    fun formatTrickOutcome(trick: Trick, winnerName: String, locale: ExplanationLocale): LevelExplanation {
        val winPlay = GameEngine.determineTrickWinner(trick.plays)
        val winLabel = winPlay.card.shortLabel
        return when (locale) {
            ExplanationLocale.BN -> {
                val s1 = "$winnerName $winLabel দিয়ে হাত ${trick.trickNumber} জিতেছেন।"
                val s2 = "পরের হাতের প্রথম চাল $winnerName দেবেন।"
                LevelExplanation(
                    level = ExplanationLevel.QUICK,
                    headline = s1,
                    bodyParagraphs = listOf(s1),
                    actionLine = s2,
                )
            }
            ExplanationLocale.ES -> {
                val s1 = "$winnerName ganó la baza ${trick.trickNumber} con $winLabel."
                val s2 = "$winnerName sale primero en la siguiente baza."
                LevelExplanation(
                    level = ExplanationLevel.QUICK,
                    headline = s1,
                    bodyParagraphs = listOf(s1),
                    actionLine = s2,
                )
            }
            ExplanationLocale.EN -> {
                val leadCard = trick.plays.first().card.shortLabel
                val s1 = if (winPlay.card == trick.plays.first().card) {
                    "$winnerName won trick ${trick.trickNumber} with $winLabel."
                } else {
                    "$winnerName won trick ${trick.trickNumber} with $winLabel over $leadCard."
                }
                val leadVerb = if (winnerName.equals("You", ignoreCase = true)) "lead" else "leads"
                val s2 = "$winnerName $leadVerb the next trick first."
                LevelExplanation(
                    level = ExplanationLevel.QUICK,
                    headline = s1,
                    bodyParagraphs = listOf(s1),
                    actionLine = s2,
                )
            }
        }
    }

    fun formatRuleChangeImpact(
        diffs: List<RuleDiffItem>,
        adviceChanged: Boolean,
        newAdviceSummary: String?,
        locale: ExplanationLocale,
    ): LevelExplanation {
        val first = diffs.firstOrNull()
        val timingEn = when (first?.timing) {
            RuleChangeTiming.NEXT_TRICK -> "from the next trick"
            RuleChangeTiming.NEXT_ROUND -> "from the next round"
            else -> "now"
        }
        val timingBn = when (first?.timing) {
            RuleChangeTiming.NEXT_TRICK -> "পরের হাত থেকে"
            RuleChangeTiming.NEXT_ROUND -> "পরের রাউন্ড থেকে"
            else -> "এখন থেকেই"
        }
        return when (locale) {
            ExplanationLocale.BN -> {
                val s1 = if (first != null) {
                    "${first.fieldName}: ${first.oldValue} থেকে ${first.newValue} হয়েছে।"
                } else {
                    "খেলার নিয়ম আপডেট করা হয়েছে।"
                }
                val s2 = "নতুন নিয়ম $timingBn কার্যকর হবে।"
                val action = if (adviceChanged && !newAdviceSummary.isNullOrBlank()) {
                    "নতুন নিয়মে পরামর্শ বদলেছে: $newAdviceSummary।"
                } else {
                    "নতুন নিয়মেও সেরা চাল একই রয়েছে।"
                }
                LevelExplanation(ExplanationLevel.QUICK, s1, listOf(s1, s2), action)
            }
            else -> {
                val s1 = if (first != null) {
                    "${first.fieldName} changed from ${first.oldValue} to ${first.newValue}."
                } else {
                    "Table rules updated."
                }
                val s2 = if (diffs.size > 1) {
                    "All ${diffs.size} changes apply $timingEn."
                } else {
                    "This rule change applies $timingEn."
                }
                val action = if (adviceChanged && !newAdviceSummary.isNullOrBlank()) {
                    "Advice changed to $newAdviceSummary because of the new rules."
                } else {
                    "Your best move stays the same under these rules."
                }
                LevelExplanation(ExplanationLevel.QUICK, s1, listOf(s1, s2), action)
            }
        }
    }

    private fun formatCallEn(insight: CallInsight, chosenEval: CallEvaluation): LevelExplanation {
        val hand = insight.viewerHand
        val spades = hand.filter { it.suit == Suit.SPADES }.sortedByDescending { it.rank.strength }
        val gCards = insight.guaranteedCards
        val sentence1 = when {
            gCards.isNotEmpty() -> {
                val names = gCards.take(4).joinToString(" ") { it.shortLabel }
                val n = insight.guaranteedTricks
                val word = if (n == 1) "sure trick" else "sure tricks"
                "You hold $names, giving $n $word because nothing beats them."
            }
            spades.isEmpty() ->
                "You hold zero Spades, the trump suit that beats other suits."
            else -> {
                val high = hand.sortedByDescending { it.rank.strength }.take(3).joinToString(" ") { it.shortLabel }
                "You hold $high with ${spades.size} Spades, which trump other suits."
            }
        }

        val sentence2 = buildCallRiskSentenceEn(hand, spades, insight)
        val rec = insight.recommendedCall
        val makePct = (chosenEval.makeProbability * 100.0).roundToInt()
        val action = when {
            insight.guaranteedTricks >= rec && rec > 0 ->
                "Call $rec because your top Spades make $rec tricks safe."
            spades.isEmpty() ->
                "Call $rec because zero Spades leaves your side cards at risk of being trumped."
            makePct >= 70 ->
                "Call $rec because it matches your hand with low risk of missing your bid."
            else ->
                "Call $rec because it balances trick gains against losing points."
        }
        return LevelExplanation(
            level = ExplanationLevel.QUICK,
            headline = "Call $rec",
            bodyParagraphs = listOf(sentence1, sentence2),
            actionLine = action,
        )
    }

    private fun buildCallRiskSentenceEn(hand: List<Card>, spades: List<Card>, insight: CallInsight): String {
        val longSuitOdds = insight.suitOdds.firstOrNull { !it.suit.isTrump && it.heldCount >= 7 }
        if (longSuitOdds != null) {
            val cardsInSuit = hand.filter { it.suit == longSuitOdds.suit }.sortedByDescending { it.rank.strength }
            val top = cardsInSuit.first()
            val others = cardsInSuit.size - 1
            val suitWord = longSuitOdds.suit.displayName.lowercase()
            return "Your ${top.shortLabel} and $others other $suitWord may be trumped by a Spade."
        }
        val voidSuit = Suit.entries.firstOrNull { s -> !s.isTrump && hand.none { it.suit == s } }
        if (voidSuit != null && spades.isNotEmpty()) {
            val suitWord = voidSuit.displayName.lowercase()
            val lowSpade = spades.last().shortLabel
            return "You hold zero $suitWord, so you can trump them with $lowSpade."
        }
        val singletonKing = findSingletonKing(hand)
        if (singletonKing != null) {
            return "Your lone ${singletonKing.shortLabel} loses if a rival holds the Ace or Spades."
        }
        val expWhole = insight.expectedTricks.roundToInt()
        val trickWord = if (expWhole == 1) "trick" else "tricks"
        return "Expect around $expWhole $trickWord total from your hand."
    }

    private fun formatPlayEn(insight: PlayInsight, playerNames: List<String>): LevelExplanation {
        val card = insight.recommendedCard
        val cardStr = card.shortLabel
        val ctx = insight.callContext
        val hand = insight.viewerHand

        if (insight.legalCards.size == 1) {
            return formatSingleLegalCardPlayEn(
                card,
                insight.leadSuit,
                hand,
                ctx.tricksNeededToMake,
                ctx.overtrickHeadroom,
                ctx.myCall,
            )
        }

        val sentence1 = buildPlayCoreSentenceEn(insight, card, hand, playerNames)
        val sentence2 = callStatusShortEn(ctx.tricksNeededToMake, ctx.overtrickHeadroom, ctx.myCall)
        val action = buildPlayActionLineEn(insight, card, hand)
        return LevelExplanation(
            level = ExplanationLevel.QUICK,
            headline = "Play $cardStr",
            bodyParagraphs = listOf(sentence1, sentence2),
            actionLine = action,
        )
    }

    private fun formatSingleLegalCardPlayEn(
        card: Card,
        lead: Suit?,
        hand: List<Card>,
        tricksNeededToMake: Int,
        overtrickHeadroom: Int,
        myCall: Int,
    ): LevelExplanation {
        val cardStr = card.shortLabel
        val s1 = when {
            lead != null && card.suit == lead && hand.count { it.suit == lead } > 1 ->
                "Only $cardStr is legal because rules require beating the top card."
            lead != null && card.suit == lead ->
                "Only $cardStr is legal because you must play ${lead.displayName}, the suit played first."
            lead != null && card.suit.isTrump && !lead.isTrump ->
                "Only $cardStr is legal because rules require trumping with a Spade."
            else ->
                "Only $cardStr is the last card left in your hand."
        }
        val s2 = callStatusShortEn(tricksNeededToMake, overtrickHeadroom, myCall)
        return LevelExplanation(
            level = ExplanationLevel.QUICK,
            headline = "Play $cardStr",
            bodyParagraphs = listOf(s1, s2),
            actionLine = "Play $cardStr because it is your only legal card.",
        )
    }

    private fun buildPlayActionLineEn(insight: PlayInsight, card: Card, hand: List<Card>): String {
        val cardStr = card.shortLabel
        val ctx = insight.callContext
        val isSingletonLead = insight.currentTrickPlays.isEmpty() &&
            card.rank == Rank.KING &&
            hand.count { it.suit == card.suit } == 1 &&
            !card.suit.isTrump &&
            hand.any { it.suit.isTrump }
        return when {
            insight.isRecommendedWinGuaranteed ->
                "Play $cardStr because no remaining card can beat it."
            isSingletonLead ->
                "Play $cardStr because clearing ${card.suit.displayName} lets your Spades win tricks later."
            insight.recommendedWinProbability < 0.25 ->
                "Play $cardStr because saving stronger cards helps win later tricks."
            card.suit.isTrump && insight.leadSuit != null && !insight.leadSuit!!.isTrump ->
                "Play $cardStr because trumping with a Spade beats the current winner."
            ctx.overtrickHeadroom == 0 && ctx.tricksNeededToMake == 0 ->
                "Play $cardStr because winning too many extra tricks costs your bid."
            else ->
                "Play $cardStr because it gives the best chance to make ${ctx.myCall}."
        }
    }

    private fun buildPlayCoreSentenceEn(
        insight: PlayInsight,
        card: Card,
        hand: List<Card>,
        playerNames: List<String>,
    ): String {
        val cardStr = card.shortLabel
        val trick = insight.currentTrickPlays
        val leadSuit = insight.leadSuit
        val provenVoid = insight.voidInferences.firstOrNull { it.isProven }
        val sameSuitCount = hand.count { it.suit == card.suit }

        return when {
            insight.isRecommendedWinGuaranteed ->
                "$cardStr is the highest remaining card and wins this trick."
            trick.isEmpty() && provenVoid != null && provenVoid.suit == card.suit -> {
                val rival = playerNames.getOrElse(provenVoid.playerIndex) { "A rival" }
                "$rival has zero ${card.suit.displayName}, so they can trump this suit."
            }
            trick.isEmpty() && card.rank == Rank.KING && sameSuitCount == 1 && !card.suit.isTrump ->
                "Your lone $cardStr loses to the Ace now and clears ${card.suit.displayName}."
            leadSuit != null && card.suit.isTrump && !leadSuit.isTrump -> {
                val winCard = GameEngine.determineTrickWinner(trick).card.shortLabel
                "You have zero ${leadSuit.displayName}, so $cardStr, a trump Spade, beats $winCard."
            }
            insight.recommendedWinProbability < 0.25 -> {
                val strong = hand.filter { it != card }.maxByOrNull { it.rank.strength }?.shortLabel ?: "top cards"
                "Playing low $cardStr keeps stronger cards like $strong for later tricks."
            }
            trick.isEmpty() -> {
                val sLabel = if (sameSuitCount == 1) card.suit.displayName.dropLast(1) else card.suit.displayName
                "Leading $cardStr from your $sameSuitCount $sLabel pushes rivals to spend high cards."
            }
            else -> {
                val winCard = GameEngine.determineTrickWinner(trick).card.shortLabel
                "$cardStr competes cleanly against $winCard on the table now."
            }
        }
    }

    private fun callStatusShortEn(needed: Int, headroom: Int, myCall: Int): String = when {
        needed > 0 -> {
            val word = if (needed == 1) "trick" else "tricks"
            "You still need $needed more $word to reach your call of $myCall."
        }
        headroom == 0 -> "You have zero extra-trick room left without losing points."
        else -> {
            val word = if (headroom == 1) "trick" else "tricks"
            "Your call of $myCall is safe with room for $headroom more $word."
        }
    }

    private fun formatCallBn(insight: CallInsight, chosenEval: CallEvaluation): LevelExplanation {
        val spades = insight.viewerHand.filter { it.suit == Suit.SPADES }.sortedByDescending { it.rank.strength }
        val gCards = insight.guaranteedCards.take(4).joinToString(" ") { it.shortLabel }
        val s1 = when {
            insight.guaranteedTricks > 0 ->
                "আপনার হাতে $gCards আছে — ${insight.guaranteedTricks}টি হাত নিশ্চিত।"
            spades.isEmpty() ->
                "আপনার হাতে কোনো ইস্কাবন (তুরুপ) নেই।"
            else ->
                "আপনার হাতে ${spades.size}টি ইস্কাবন তুরুপ আছে।"
        }
        val makePct = (chosenEval.makeProbability * 100.0).roundToInt()
        val s2 = "মোট প্রায় ${insight.expectedTricks.roundToInt()}টি হাত জেতার সম্ভাবনা ($makePct% নিরাপদ)।"
        val action = "${insight.recommendedCall} কল করুন কারণ এটি সবচেয়ে নিরাপদ।"
        return LevelExplanation(ExplanationLevel.QUICK, "${insight.recommendedCall} কল", listOf(s1, s2), action)
    }

    private fun formatPlayBn(insight: PlayInsight, playerNames: List<String>): LevelExplanation {
        val cardStr = insight.recommendedCard.shortLabel
        val ctx = insight.callContext
        val provenVoid = insight.voidInferences.firstOrNull { it.isProven }
        val s1 = when {
            insight.legalCards.size == 1 -> "নিয়ম অনুযায়ী এখন শুধু $cardStr খেলা যাবে।"
            insight.isRecommendedWinGuaranteed -> "$cardStr খেললে এই হাত নিশ্চিত জিতবেন।"
            provenVoid != null -> {
                val rival = playerNames.getOrElse(provenVoid.playerIndex) { "প্রতিপক্ষ" }
                "$rival-এর হাতে ${BanglaExplanationTemplates.suitNameBn(provenVoid.suit)} নেই।"
            }
            insight.recommendedWinProbability < 0.25 -> "ছোট কার্ড $cardStr ছেড়ে বড় কার্ড বাঁচিয়ে রাখুন।"
            else -> "$cardStr এখনকার সবচেয়ে শক্তিশালী চাল।"
        }
        val s2 = if (ctx.tricksNeededToMake > 0) {
            "কল পূরণে আরও ${ctx.tricksNeededToMake}টি হাত দরকার।"
        } else {
            "কল নিরাপদ, অতিরিক্ত সীমা ${ctx.overtrickHeadroom}টি বাকি।"
        }
        val action = "$cardStr খেলুন কারণ এতে আপনার কল নিরাপদ থাকবে।"
        return LevelExplanation(ExplanationLevel.QUICK, "$cardStr খেলুন", listOf(s1, s2), action)
    }

    private fun formatCallEs(insight: CallInsight, chosenEval: CallEvaluation): LevelExplanation {
        val rec = insight.recommendedCall
        val pct = (chosenEval.makeProbability * 100.0).roundToInt()
        val s1 = if (insight.guaranteedTricks > 0) {
            val gStr = insight.guaranteedCards.joinToString(" ") { it.shortLabel }
            "Tienes ${insight.guaranteedTricks} bazas seguras con $gStr."
        } else {
            "Tu mano espera alrededor de ${insight.expectedTricks.roundToInt()} bazas."
        }
        val action = "Canta $rec porque ofrece $pct% de éxito seguro."
        return LevelExplanation(ExplanationLevel.QUICK, "Cantar $rec", listOf(s1), action)
    }

    private fun formatPlayEs(
        insight: PlayInsight,
        @Suppress("UNUSED_PARAMETER") playerNames: List<String>,
    ): LevelExplanation {
        val cardStr = insight.recommendedCard.shortLabel
        val s1 = if (insight.isRecommendedWinGuaranteed) {
            "$cardStr gana esta baza sin respuesta rival."
        } else {
            "$cardStr protege mejor tu canto de ${insight.callContext.myCall}."
        }
        val action = "Juega $cardStr porque maximiza tu puntaje esperado."
        return LevelExplanation(ExplanationLevel.QUICK, "Jugar $cardStr", listOf(s1), action)
    }

    private fun findSingletonKing(hand: List<Card>): Card? = Suit.entries
        .filter { !it.isTrump }
        .firstNotNullOfOrNull { suit ->
            val cards = hand.filter { it.suit == suit }
            if (cards.size == 1 && cards.first().rank == Rank.KING) cards.first() else null
        }
}
