package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.GameEngine
import com.spadewise.engine.Rank
import com.spadewise.engine.RuleDiffItem
import com.spadewise.engine.Suit
import com.spadewise.engine.Trick
import com.spadewise.tutor.CallEvaluation
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.CardEvaluation
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.SuitOdds
import com.spadewise.tutor.TutorInsight

/**
 * Level 3 ("Table Math — doable live at a card table, NO calculator") formatter:
 * - ZERO decimals, ZERO exponents, ZERO C(n,k) notation
 * - Uses Count-to-13 suit counting (`13 - held - played = left out there`)
 * - Expresses all chances with simple round fractions strictly within 5pp of exact math
 * - Applies verified Rules of Thumb and assigns Safe / Risky / Avoid labels to every candidate
 */
internal object TableMathLevelFormatter {

    fun formatCall(insight: CallInsight, chosenEval: CallEvaluation, locale: ExplanationLocale): LevelExplanation {
        val suitOdds = pickSuit(insight, null)
        val countLine = suitCountingLine(suitOdds, insight.removedCardsCount, locale)
        val voidFrac = TableFractionMath.toRoundFraction(suitOdds.probSomeoneVoid).label(locale)
        val makeFrac = TableFractionMath.toRoundFraction(
            chosenEval.makeProbability,
            isProvenCertain = chosenEval.makeProbability >= 0.999,
        ).label(locale)
        val rulesUsed = applicableCallRules(insight, suitOdds, locale)

        val rec = insight.recommendedCall
        return when (locale) {
            ExplanationLocale.BN -> {
                val suitBn = BanglaExplanationTemplates.suitNameBn(suitOdds.suit)
                val oddsLine = "কারো হাতে $suitBn না থাকার সুযোগ $voidFrac, " +
                    "আর $rec কল সফল হওয়ার সম্ভাবনা $makeFrac।"
                val action = "$rec কল করুন কারণ টেবিলের হিসাবে এটিই সবচেয়ে নিরাপদ লাভ দেয়।"
                LevelExplanation(
                    level = ExplanationLevel.TABLE_MATH,
                    headline = "$rec কল করুন (সফলতা: $makeFrac)",
                    bodyParagraphs = listOf(countLine, oddsLine),
                    actionLine = action,
                    rulesOfThumbApplied = rulesUsed,
                )
            }
            else -> {
                val suitName = suitOdds.suit.displayName
                val oddsLine = "Chance someone holds zero $suitName: $voidFrac. " +
                    "Chance of making call $rec: $makeFrac."
                val action = "Call $rec because simple suit counting puts your make odds at $makeFrac."
                LevelExplanation(
                    level = ExplanationLevel.TABLE_MATH,
                    headline = "Call $rec (make odds: $makeFrac)",
                    bodyParagraphs = listOf(countLine, oddsLine),
                    actionLine = action,
                    rulesOfThumbApplied = rulesUsed,
                )
            }
        }
    }

    fun formatPlay(insight: PlayInsight, locale: ExplanationLocale): LevelExplanation {
        val suitOdds = pickSuit(insight, insight.leadSuit ?: insight.recommendedCard.suit)
        val countLine = suitCountingLine(suitOdds, insight.removedCardsCount, locale)
        val trumpRiskLine = buildTrumpOrVoidLine(suitOdds, insight, locale)
        val assessments = insight.topCandidates.mapIndexed { idx, cand ->
            assessCandidate(cand, idx == 0, insight, locale)
        }
        val rulesUsed = applicablePlayRules(insight, suitOdds, locale)
        val bestCard = insight.recommendedCard.shortLabel
        val bestFrac = TableFractionMath.toRoundFraction(
            insight.recommendedWinProbability,
            isProvenCertain = insight.isRecommendedWinGuaranteed,
        ).label(locale)
        val isForcedOnly = insight.legalCards.size == 1
        val isSingletonClear = insight.currentTrickPlays.isEmpty() &&
            insight.recommendedCard.rank == Rank.KING &&
            insight.viewerHand.count { it.suit == insight.recommendedCard.suit } == 1 &&
            !insight.recommendedCard.suit.isTrump &&
            insight.viewerHand.any { it.suit.isTrump }
        val isLowSetup =
            !isForcedOnly && !insight.isRecommendedWinGuaranteed && insight.recommendedWinProbability < 0.25

        return when (locale) {
            ExplanationLocale.BN -> {
                val action = "$bestCard খেলুন (জেতার সুযোগ: $bestFrac)।"
                LevelExplanation(
                    level = ExplanationLevel.TABLE_MATH,
                    headline = "$bestCard খেলুন (হাত জেতা: $bestFrac)",
                    bodyParagraphs = listOf(countLine, trumpRiskLine),
                    actionLine = action,
                    playAssessments = assessments,
                    rulesOfThumbApplied = rulesUsed,
                )
            }
            else -> {
                val recSuitSingle = singularSuit(insight.recommendedCard.suit)
                val headline = when {
                    isForcedOnly -> "Play $bestCard (only legal card — win odds: $bestFrac)"
                    isSingletonClear ->
                        "Play $bestCard (plan ahead — clear ${insight.recommendedCard.suit.displayName})"
                    isLowSetup -> "Play $bestCard (keep high cards)"
                    else -> "Play $bestCard (win odds: $bestFrac)"
                }
                val action = when {
                    isForcedOnly ->
                        "Play $bestCard because it is your only legal $recSuitSingle."
                    isSingletonClear ->
                        "Play $bestCard because clearing your lone $recSuitSingle " +
                            "lets your Spades trump later."
                    isLowSetup ->
                        "Play $bestCard because keeping higher cards wins more tricks later."
                    else ->
                        "Play $bestCard because its win odds ($bestFrac) match your call best."
                }
                LevelExplanation(
                    level = ExplanationLevel.TABLE_MATH,
                    headline = headline,
                    bodyParagraphs = listOf(countLine, trumpRiskLine),
                    actionLine = action,
                    playAssessments = assessments,
                    rulesOfThumbApplied = rulesUsed,
                )
            }
        }
    }

    fun formatTrickOutcome(trick: Trick, winnerName: String, locale: ExplanationLocale): LevelExplanation {
        val winPlay = GameEngine.determineTrickWinner(trick.plays)
        val suit = trick.plays.first().card.suit
        val playedInLead = trick.plays.count { it.card.suit == suit }
        val spadesSeen = trick.plays.count { it.card.suit.isTrump }
        return if (locale == ExplanationLocale.BN) {
            val sName = BanglaExplanationTemplates.suitNameBn(suit)
            val s1 = "$winnerName ${winPlay.card.shortLabel} দিয়ে জিতেছেন — এই হাতে $playedInLead টি " +
                "$sName ও $spadesSeen টি ইস্কাবন খরচ হয়েছে।"
            LevelExplanation(
                level = ExplanationLevel.TABLE_MATH,
                headline = "$winnerName ${winPlay.card.shortLabel} দিয়ে জিতেছেন",
                bodyParagraphs = listOf(s1),
                actionLine = "আপনার কার্ড গোনার হিসাবে $playedInLead টি $sName ও $spadesSeen টি ইস্কাবন বাদ দিন।",
            )
        } else {
            val suitName = suit.displayName
            val spadeWord = if (spadesSeen == 1) "Spade" else "Spades"
            val leadVerb = if (winnerName.equals("You", ignoreCase = true)) "lead" else "leads"
            val s1 = "$winnerName won with ${winPlay.card.shortLabel}: subtract $playedInLead $suitName " +
                "and $spadesSeen $spadeWord from your 13-card suit count."
            LevelExplanation(
                level = ExplanationLevel.TABLE_MATH,
                headline = "$winnerName won with ${winPlay.card.shortLabel}",
                bodyParagraphs = listOf(s1),
                actionLine = "Track those $playedInLead $suitName out of 13 as $winnerName $leadVerb next.",
            )
        }
    }

    fun formatRuleChangeImpact(
        diffs: List<RuleDiffItem>,
        adviceChanged: Boolean,
        newAdviceSummary: String?,
        locale: ExplanationLocale,
    ): LevelExplanation {
        val diffLine = diffs.joinToString(", ") { "${it.fieldName}: ${it.oldValue} to ${it.newValue}" }
        return if (locale == ExplanationLocale.BN) {
            val action = if (adviceChanged && !newAdviceSummary.isNullOrBlank()) {
                "নতুন টেবিল পরামর্শ: $newAdviceSummary।"
            } else {
                "টেবিলের সহজ হিসাবেও সেরা চাল আগের মতোই আছে।"
            }
            LevelExplanation(
                level = ExplanationLevel.TABLE_MATH,
                headline = "নিয়ম পরিবর্তন: $diffLine",
                bodyParagraphs = listOf("আপডেট: $diffLine।"),
                actionLine = action,
            )
        } else {
            val action = if (adviceChanged && !newAdviceSummary.isNullOrBlank()) {
                val trimmed = newAdviceSummary.trim()
                val verbPhrase = if (trimmed.startsWith("Play ") || trimmed.startsWith("Call ")) {
                    trimmed
                } else {
                    "Play $trimmed"
                }
                "$verbPhrase because the updated table rules changed the best move."
            } else {
                "Keep your current plan because the table rules did not flip the top move."
            }
            LevelExplanation(
                level = ExplanationLevel.TABLE_MATH,
                headline = "Rules updated ($diffLine)",
                bodyParagraphs = listOf("Rule changes: $diffLine."),
                actionLine = action,
            )
        }
    }

    private fun suitCountingLine(
        odds: SuitOdds,
        @Suppress("UNUSED_PARAMETER") totalRemoved: Int,
        locale: ExplanationLocale,
    ): String {
        val held = odds.heldCount
        val played = odds.playedCount
        val knownRemoved = odds.removedKnownCount
        val left = odds.unseenRemainingCount
        return if (locale == ExplanationLocale.BN) {
            val sName = BanglaExplanationTemplates.suitNameBn(odds.suit)
            val gone = played + knownRemoved
            if (played == 0 && knownRemoved == 0) {
                "প্রতিটি রঙে ১৩টি কার্ড। হাতে $held টি $sName। ১৩ - $held = $left টি বাইরে আছে।"
            } else {
                "১৩টি $sName থেকে হাতে $held ও খেলা/বাদ $gone: ১৩ - $held - $gone = $left টি বাইরে।"
            }
        } else {
            val sName = odds.suit.displayName
            val heldLabel = pluralSuit(odds.suit, held)
            if (played == 0 && knownRemoved == 0) {
                "13 in each suit. You hold $held $heldLabel. 13 - $held = $left still unseen."
            } else {
                val gone = played + knownRemoved
                "13 in $sName: subtract $held in hand and $gone played or removed. 13 - $held - $gone = $left left."
            }
        }
    }

    private fun singularSuit(suit: com.spadewise.engine.Suit): String = when (suit) {
        com.spadewise.engine.Suit.SPADES -> "Spade"
        com.spadewise.engine.Suit.HEARTS -> "Heart"
        com.spadewise.engine.Suit.DIAMONDS -> "Diamond"
        com.spadewise.engine.Suit.CLUBS -> "Club"
    }

    private fun pluralSuit(suit: com.spadewise.engine.Suit, count: Int): String =
        if (count == 1) singularSuit(suit) else suit.displayName

    private fun buildTrumpOrVoidLine(suitOdds: SuitOdds, insight: PlayInsight, locale: ExplanationLocale): String {
        val spadeOdds = insight.suitOdds.firstOrNull { it.suit.isTrump }
        val spadesLeft = spadeOdds?.unseenRemainingCount ?: 0
        val trumpFrac = TableFractionMath.toRoundFraction(suitOdds.probOpponentCanTrumpLead).label(locale)
        val spadesPrefix = formatSpadesRemainingPrefix(spadesLeft, insight)
        if (locale == ExplanationLocale.BN) {
            return "বাইরে $spadesLeft টি ইস্কাবন বাকি। কেউ তুরুপ করার সুযোগ: $trumpFrac।"
        }
        return buildEnTrumpOrVoidLine(suitOdds, insight, spadesLeft, spadesPrefix, trumpFrac)
    }

    private fun buildEnTrumpOrVoidLine(
        suitOdds: SuitOdds,
        insight: PlayInsight,
        spadesLeft: Int,
        spadesPrefix: String,
        trumpFrac: String,
    ): String {
        val isLowSideCard = !insight.recommendedCard.suit.isTrump &&
            insight.recommendedCard.suit == suitOdds.suit &&
            !insight.isRecommendedWinGuaranteed &&
            insight.recommendedWinProbability < 0.25
        val isNonLastTrumpOverVoid = !insight.turnOrder.isLastToAct &&
            insight.recommendedCard.suit.isTrump &&
            insight.leadSuit != null &&
            !insight.leadSuit!!.isTrump
        return when {
            suitOdds.suit.isTrump && spadesLeft == 0 ->
                "Zero Spades remain unseen. Spades are the trump suit, so no other suit can beat your Spade."
            suitOdds.suit.isTrump ->
                "$spadesPrefix Spades are the trump suit, so no other suit can trump this play."
            spadesLeft == 0 ->
                "Zero Spades remain unseen, so nobody can trump this suit."
            suitOdds.probOpponentCanTrumpLead <= 0.001 && isLowSideCard ->
                "$spadesPrefix With ${suitOdds.unseenRemainingCount} ${suitOdds.suit.displayName} unseen, " +
                    "rival trump danger is near zero; higher unseen ${suitOdds.suit.displayName} are the real threat."
            suitOdds.probOpponentCanTrumpLead <= 0.001 ->
                "$spadesPrefix With ${suitOdds.unseenRemainingCount} ${suitOdds.suit.displayName} unseen, " +
                    "rival trump danger is near zero."
            isNonLastTrumpOverVoid ->
                "$spadesPrefix Chance a later player holds zero ${suitOdds.suit.displayName} to overtrump is " +
                    "$trumpFrac, so ${insight.recommendedCard.shortLabel} is safer than lower Spades even though " +
                    "all trumps win most deals."
            else ->
                "$spadesPrefix Chance a rival can trump ${suitOdds.suit.displayName}: $trumpFrac."
        }
    }

    private fun formatSpadesRemainingPrefix(spadesLeft: Int, insight: PlayInsight): String {
        val basePrefix = if (spadesLeft == 1) "1 Spade remains unseen." else "$spadesLeft Spades remain unseen."
        val isGuaranteedSpade = insight.isRecommendedWinGuaranteed && insight.recommendedCard.suit.isTrump
        if (spadesLeft <= 0 || !isGuaranteedSpade) return basePrefix
        val higherSpades = insight.playedCards
            .filter { it.suit.isTrump && it.rank.strength > insight.recommendedCard.rank.strength }
            .sortedByDescending { it.rank.strength }
        if (higherSpades.isEmpty()) return basePrefix
        val baseNoDot = basePrefix.removeSuffix(".")
        val playedList = higherSpades.joinToString(" ") { it.shortLabel }
        val recLabel = insight.recommendedCard.shortLabel
        if (spadesLeft == 1 && insight.removedCardsCount == 0) {
            val remainingSpades = Rank.entries
                .map { Card(Suit.SPADES, it) }
                .filter { it !in insight.viewerHand && it !in insight.playedCards }
            if (remainingSpades.size == 1) {
                return "$baseNoDot ($playedList already played; the last unseen Spade is " +
                    "${remainingSpades.first().shortLabel}, which is lower than $recLabel)."
            }
        }
        return "$baseNoDot ($playedList already played; every unseen Spade is lower than $recLabel)."
    }

    private fun assessCandidate(
        cand: CardEvaluation,
        isTopBest: Boolean,
        insight: PlayInsight,
        locale: ExplanationLocale,
    ): TableMathPlayAssessment {
        val winFrac = TableFractionMath.toRoundFraction(
            cand.winCurrentTrickProbability,
            isProvenCertain = cand.isGuaranteedTrickWin,
        ).label(locale)
        val isHonorLowWin = isTopBest &&
            !cand.isGuaranteedTrickWin &&
            cand.winCurrentTrickProbability < 0.20 &&
            cand.card.rank.isHonor
        val isRiskyZeroLead = isRiskyZeroWinLead(cand, isTopBest, insight)
        val isLowerTrumpBackup = isLowerTrumpBackup(cand, isTopBest, insight)
        val label = when {
            isHonorLowWin || isRiskyZeroLead || isLowerTrumpBackup -> RiskLabel.RISKY
            isTopBest -> RiskLabel.SAFE
            cand.evDeltaFromBest <= -0.45 -> RiskLabel.AVOID
            cand.evDeltaFromBest <= -0.15 -> RiskLabel.RISKY
            else -> RiskLabel.SAFE
        }
        val reason = buildCandidateReason(cand, isTopBest, insight, label, winFrac, locale)
        return TableMathPlayAssessment(
            card = cand.card,
            label = label,
            reason = reason,
            estimatedWinFraction = winFrac,
        )
    }

    private fun isRiskyZeroWinLead(cand: CardEvaluation, isTopBest: Boolean, insight: PlayInsight): Boolean {
        if (isTopBest || cand.isGuaranteedTrickWin) return false
        return cand.winCurrentTrickProbability < 0.05 && insight.callContext.tricksNeededToMake > 0
    }

    private fun isLowerTrumpBackup(cand: CardEvaluation, isTopBest: Boolean, insight: PlayInsight): Boolean {
        val leadSuit = insight.leadSuit ?: return false
        return !isTopBest &&
            cand.card.suit.isTrump &&
            !cand.isGuaranteedTrickWin &&
            !insight.turnOrder.isLastToAct &&
            !leadSuit.isTrump &&
            cand.card.rank.strength < insight.recommendedCard.rank.strength
    }

    private fun buildCandidateReason(
        cand: CardEvaluation,
        isTopBest: Boolean,
        insight: PlayInsight,
        label: RiskLabel,
        winFrac: String,
        locale: ExplanationLocale,
    ): String {
        if (locale == ExplanationLocale.BN) {
            return buildCandidateReasonBn(cand.card, label, winFrac, cand.isGuaranteedTrickWin)
        }
        if (insight.legalCards.size == 1) {
            return "Only legal card ($winFrac win odds) — rules require playing ${cand.card.shortLabel}"
        }
        val isSingletonClear = isSingletonKingClearance(insight, cand.card)
        val leadSuit = insight.leadSuit
        val isLowerTrumpBackup = isLowerTrumpBackup(cand, isTopBest, insight)
        return when {
            cand.isGuaranteedTrickWin -> "Wins for sure — zero unseen cards can beat ${cand.card.shortLabel}"
            isTopBest && isSingletonClear ->
                "Clear this suit — loses now to clear ${cand.card.suit.displayName} so Spades win later"
            isLowerTrumpBackup && leadSuit != null ->
                "Lower trump backup — a later player with zero ${leadSuit.displayName} " +
                    "could beat ${cand.card.shortLabel} with a higher Spade"
            cand.winCurrentTrickProbability < 0.20 ->
                lowWinReason(isTopBest, insight, label, winFrac)
            label == RiskLabel.SAFE && isTopBest -> "Best table choice with win odds $winFrac"
            label == RiskLabel.SAFE -> "Close backup play with win odds $winFrac"
            label == RiskLabel.RISKY -> "Costs points against the top line (win odds $winFrac)"
            else -> "Loses real value against the top play — avoid here (win odds $winFrac)"
        }
    }

    private fun lowWinReason(isTopBest: Boolean, insight: PlayInsight, label: RiskLabel, winFrac: String): String {
        val isLeading = insight.currentTrickPlays.isEmpty()
        return when {
            isLeading && !isTopBest && insight.callContext.tricksNeededToMake > 0 ->
                "Low lead ($winFrac now) — loses the lead while you still need tricks"
            isTopBest || label == RiskLabel.SAFE -> {
                val actionNoun = if (isLeading) "Low lead" else "Low discard"
                "$actionNoun ($winFrac now) — keeps higher cards for later tricks"
            }
            label == RiskLabel.RISKY -> "Costs points against the top line (win odds $winFrac)"
            else -> "Loses real value against the top play — avoid here (win odds $winFrac)"
        }
    }

    private fun buildCandidateReasonBn(card: Card, label: RiskLabel, winFrac: String, isGuaranteed: Boolean): String =
        when {
            isGuaranteed -> "${card.shortLabel}: নিশ্চিত জয় — কোনো কার্ড এটিকে হারাতে পারবে না"
            label == RiskLabel.SAFE -> "${card.shortLabel}: জয়ের সুযোগ $winFrac — নিরাপদ পছন্দ"
            label == RiskLabel.RISKY -> "${card.shortLabel}: জয়ের সুযোগ $winFrac — ঝুঁকিপূর্ণ চাল"
            else -> "${card.shortLabel}: জয়ের সুযোগ $winFrac — পয়েন্ট হারানোর ঝুঁকি, এড়িয়ে চলুন"
        }

    private fun isSingletonKingClearance(insight: PlayInsight, card: Card): Boolean =
        insight.currentTrickPlays.isEmpty() &&
            card.rank == Rank.KING &&
            insight.viewerHand.count { it.suit == card.suit } == 1 &&
            !card.suit.isTrump &&
            insight.viewerHand.any { it.suit.isTrump }

    private fun applicableCallRules(
        insight: CallInsight,
        focusSuit: SuitOdds,
        locale: ExplanationLocale,
    ): List<String> = buildList {
        val hand = insight.viewerHand
        val isBn = locale == ExplanationLocale.BN
        if (insight.guaranteedTricks > 0) {
            val gWord = if (insight.guaranteedTricks == 1) "sure trick" else "sure tricks"
            add(
                if (isBn) {
                    "টানা বড় ইস্কাবন = ${insight.guaranteedTricks}টি নিশ্চিত হাত"
                } else {
                    "Top Spades chain = ${insight.guaranteedTricks} $gWord"
                },
            )
        }
        if (focusSuit.heldCount >= 7) {
            add(
                if (isBn) {
                    "৭+ কার্ডের লম্বা রং = প্রতিপক্ষের হাতে কম, তুরুপের ঝুঁকি বেশি"
                } else {
                    "Hold 7+ of a non-Spade suit = rivals have few; high cards face trump danger"
                },
            )
        }
        if (Suit.entries.any { s -> !s.isTrump && hand.none { it.suit == s } } &&
            hand.any { it.suit.isTrump }
        ) {
            add(
                if (isBn) {
                    "একটি রং শূন্য + হাতে ইস্কাবন = তুরুপ করে হাত জেতার বড় সুযোগ"
                } else {
                    "Zero in a non-Spade suit + Spades = strong chance to win by trumping"
                },
            )
        }
        if (hasSingletonKing(hand)) {
            add(
                if (isBn) {
                    "একা কিং = টেক্কা বেরিয়ে গেলে বা কেউ না কাটলে তবেই জেতে"
                } else {
                    "Singleton King = only wins if Ace is already gone or no one can trump"
                },
            )
        }
        if (hasAceAndKingInSameSuit(hand)) {
            add(
                if (isBn) {
                    "একই রঙে A ও K থাকলে সাধারণত অন্তত ১টি হাত নিরাপদ"
                } else {
                    "Ace and King together = almost sure trick when opponents hold that suit"
                },
            )
        }
    }

    private fun applicablePlayRules(
        insight: PlayInsight,
        focusSuit: SuitOdds,
        locale: ExplanationLocale,
    ): List<String> = buildList {
        val isBn = locale == ExplanationLocale.BN
        if (insight.isRecommendedWinGuaranteed) {
            add(
                if (isBn) {
                    "শীর্ষ কার্ড = কোনো তুরুপ বা বড় কার্ড বাকি নেই"
                } else {
                    "Top remaining card = sure trick when no higher cards or trumps remain"
                },
            )
        }
        if (insight.turnOrder.isLastToAct) {
            add(
                if (isBn) {
                    "শেষে খেলা = সবচেয়ে ছোট জয়ী কার্ডে জিতুন বা বড় কার্ড বাঁচান"
                } else {
                    "Playing last = win with your cheapest card or save high cards"
                },
            )
        }
        if (focusSuit.heldCount >= 7) {
            add(
                if (isBn) {
                    "৭+ কার্ডের লম্বা রং = ইস্কাবন কাটার ঝুঁকি বেশি"
                } else {
                    "Hold 7+ of a suit = opponents hold few; watch for trumps"
                },
            )
        }
        if (insight.callContext.tricksNeededToMake == 0 && insight.callContext.overtrickHeadroom == 0) {
            add(
                if (isBn) {
                    "অতিরিক্ত সীমা ০ = অতিরিক্ত হাত এড়িয়ে চলুন"
                } else {
                    "Zero extra tricks allowed = avoid winning extra tricks to protect your bid"
                },
            )
        }
    }

    private fun hasSingletonKing(hand: List<Card>): Boolean = Suit.entries
        .filter { !it.isTrump }
        .any { s ->
            val cards = hand.filter { it.suit == s }
            cards.size == 1 && cards.first().rank == Rank.KING
        }

    private fun hasAceAndKingInSameSuit(hand: List<Card>): Boolean = Suit.entries
        .filter { !it.isTrump }
        .any { s ->
            val cards = hand.filter { it.suit == s }
            cards.size <= 5 && cards.any { it.rank == Rank.ACE } && cards.any { it.rank == Rank.KING }
        }

    private fun pickSuit(insight: TutorInsight, preferred: Suit?): SuitOdds =
        preferred?.let { s -> insight.suitOdds.firstOrNull { it.suit == s } }
            ?: insight.suitOdds.firstOrNull { !it.suit.isTrump && it.heldCount > 0 }
            ?: insight.suitOdds.first()
}
