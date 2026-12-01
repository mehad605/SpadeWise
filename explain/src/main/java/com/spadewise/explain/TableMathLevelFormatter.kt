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
                val action = "Play $bestCard because its win odds ($bestFrac) fit your call best."
                LevelExplanation(
                    level = ExplanationLevel.TABLE_MATH,
                    headline = "Play $bestCard (win odds: $bestFrac)",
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
            val s1 = "$winnerName won with ${winPlay.card.shortLabel}: subtract $playedInLead $suitName " +
                "and $spadesSeen Spade(s) from your 13-card suit count."
            LevelExplanation(
                level = ExplanationLevel.TABLE_MATH,
                headline = "$winnerName won with ${winPlay.card.shortLabel}",
                bodyParagraphs = listOf(s1),
                actionLine = "Track those $playedInLead $suitName out of 13 as $winnerName leads next.",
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
                "Play $newAdviceSummary because the updated table rules changed the best move."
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
            if (played == 0 && knownRemoved == 0) {
                "13 in each suit. You hold $held $sName. 13 - $held = $left left out there."
            } else {
                val gone = played + knownRemoved
                "13 in $sName: subtract $held in hand and $gone played or removed. 13 - $held - $gone = $left left."
            }
        }
    }

    private fun buildTrumpOrVoidLine(suitOdds: SuitOdds, insight: PlayInsight, locale: ExplanationLocale): String {
        val spadeOdds = insight.suitOdds.firstOrNull { it.suit.isTrump }
        val spadesLeft = spadeOdds?.unseenRemainingCount ?: 0
        val trumpFrac = TableFractionMath.toRoundFraction(suitOdds.probOpponentCanTrumpLead).label(locale)
        return if (locale == ExplanationLocale.BN) {
            "বাইরে $spadesLeft টি ইস্কাবন বাকি। কেউ তুরুপ করার সুযোগ: $trumpFrac।"
        } else {
            "$spadesLeft Spades remain out there. Chance a rival can trump this suit: $trumpFrac."
        }
    }

    private fun assessCandidate(
        cand: CardEvaluation,
        isTopBest: Boolean,
        @Suppress("UNUSED_PARAMETER") insight: PlayInsight,
        locale: ExplanationLocale,
    ): TableMathPlayAssessment {
        val winFrac = TableFractionMath.toRoundFraction(
            cand.winCurrentTrickProbability,
            isProvenCertain = cand.isGuaranteedTrickWin,
        ).label(locale)
        val label = when {
            isTopBest -> RiskLabel.SAFE
            cand.evDeltaFromBest <= -0.45 -> RiskLabel.AVOID
            cand.evDeltaFromBest <= -0.15 -> RiskLabel.RISKY
            else -> RiskLabel.SAFE
        }
        val reason = buildCandidateReason(cand, isTopBest, label, winFrac, locale)
        return TableMathPlayAssessment(
            card = cand.card,
            label = label,
            reason = reason,
            estimatedWinFraction = winFrac,
        )
    }

    private fun buildCandidateReason(
        cand: CardEvaluation,
        isTopBest: Boolean,
        label: RiskLabel,
        winFrac: String,
        locale: ExplanationLocale,
    ): String {
        if (locale == ExplanationLocale.BN) {
            return when {
                cand.isGuaranteedTrickWin -> "${cand.card.shortLabel}: নিশ্চিত জয় — কোনো কার্ড এটিকে হারাতে পারবে না"
                label == RiskLabel.SAFE -> "${cand.card.shortLabel}: জয়ের সুযোগ $winFrac — নিরাপদ পছন্দ"
                label == RiskLabel.RISKY -> "${cand.card.shortLabel}: জয়ের সুযোগ $winFrac — ঝুঁকিপূর্ণ চাল"
                else -> "${cand.card.shortLabel}: জয়ের সুযোগ $winFrac — পয়েন্ট হারানোর ঝুঁকি, এড়িয়ে চলুন"
            }
        }
        return when {
            cand.isGuaranteedTrickWin -> "Wins for sure — zero unseen cards can beat ${cand.card.shortLabel}"
            label == RiskLabel.SAFE && isTopBest -> "Best table choice with win odds $winFrac"
            label == RiskLabel.SAFE -> "Close backup play with win odds $winFrac"
            label == RiskLabel.RISKY -> "Costs points against the top line (win odds $winFrac)"
            else -> "Loses real value against the top play — avoid here (win odds $winFrac)"
        }
    }

    private fun applicableCallRules(
        insight: CallInsight,
        focusSuit: SuitOdds,
        locale: ExplanationLocale,
    ): List<String> = buildList {
        val hand = insight.viewerHand
        val isBn = locale == ExplanationLocale.BN
        if (insight.guaranteedTricks > 0) {
            add(
                if (isBn) {
                    "টানা বড় ইস্কাবন = ${insight.guaranteedTricks}টি নিশ্চিত হাত"
                } else {
                    "Top Spades chain = ${insight.guaranteedTricks} sure trick(s)"
                },
            )
        }
        if (focusSuit.heldCount >= 7) {
            add(
                if (isBn) {
                    "৭+ কার্ডের লম্বা রং = প্রতিপক্ষের হাতে কম, তুরুপের ঝুঁকি বেশি"
                } else {
                    "Hold 7+ of a side suit = rivals have few; high cards face heavy trump danger"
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
                    "Zero in a side suit + Spades = strong chance to win by trumping"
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
                    "Zero headroom left = avoid winning extra tricks to protect your bid"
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
            cards.any { it.rank == Rank.ACE } && cards.any { it.rank == Rank.KING }
        }

    private fun pickSuit(insight: TutorInsight, preferred: Suit?): SuitOdds =
        preferred?.let { s -> insight.suitOdds.firstOrNull { it.suit == s } }
            ?: insight.suitOdds.firstOrNull { !it.suit.isTrump && it.heldCount > 0 }
            ?: insight.suitOdds.first()
}
