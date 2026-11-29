package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.GameEngine
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.Suit
import kotlin.math.round

/**
 * Pure statistical & tactical analysis helpers used by [TutorEngine].
 *
 * Isolates trick-distribution calibration, call EV aggregation, candidate pruning,
 * suit-void inference summaries, and turn-order metadata from the rollout search loop.
 */
internal object TutorAnalytics {
    private const val TOP_CANDIDATES_COUNT: Int = 3

    fun selectStrategicCandidates(legal: List<Card>, belief: BeliefState): List<Card> {
        if (legal.size <= TOP_CANDIDATES_COUNT) return legal
        val bySuit = legal.groupBy { it.suit }
        val reduced = mutableListOf<Card>()
        for ((suit, cards) in bySuit) {
            val sorted = cards.sortedBy { it.rank.strength }
            var prev: Card? = null
            for (card in sorted) {
                if (prev == null || hasUnseenBetween(belief, suit, prev.rank.ordinal, card.rank.ordinal)) {
                    reduced += card
                }
                prev = card
            }
        }
        return if (reduced.size >= TOP_CANDIDATES_COUNT || reduced.size == legal.size) {
            reduced
        } else {
            val extra = legal.filterNot { it in reduced }.take(TOP_CANDIDATES_COUNT - reduced.size)
            reduced + extra
        }
    }

    private fun hasUnseenBetween(belief: BeliefState, suit: Suit, lowOrd: Int, highOrd: Int): Boolean {
        val shift = suit.ordinal * Card.RANKS_PER_SUIT
        for (ord in (lowOrd + 1) until highOrd) {
            if ((belief.unseenMask and (1L shl (shift + ord))) != 0L) return true
        }
        return false
    }

    fun winsTrickInWorld(belief: BeliefState, world: SampledWorld, card: Card): Boolean {
        val view = belief.view
        val n = view.ruleSet.playerCount
        val plays = view.currentTrick.plays
        val leadSuit = plays.firstOrNull()?.card?.suit ?: card.suit
        var winCardId = if (plays.isNotEmpty()) GameEngine.determineTrickWinner(plays).card.id else card.id
        var viewerWinning = if (plays.isEmpty()) {
            true
        } else {
            FastPlayout.beats(card.id, winCardId, leadSuit.ordinal)
        }
        if (viewerWinning) winCardId = card.id

        val remaining = n - 1 - plays.size
        var seat = view.viewerIndex
        repeat(remaining) {
            seat = view.ruleSet.direction.advance(seat, n)
            val oppLegal = FastPlayout.legalMoveMask(world.handMasks[seat], leadSuit.ordinal, winCardId, view.ruleSet)
            val oppBeating = FastPlayout.beatingMask(oppLegal, winCardId)
            if (oppBeating != 0L) {
                viewerWinning = false
                winCardId = java.lang.Long.numberOfTrailingZeros(oppBeating)
            }
        }
        return viewerWinning
    }

    fun calibrateDistribution(rawHistogram: DoubleArray, totalWeight: Double, guaranteedMin: Int): DoubleArray {
        val size = rawHistogram.size
        val minK = guaranteedMin.coerceIn(0, size - 1)
        val norm = if (totalWeight > 0.0) totalWeight else 1.0
        val raw = DoubleArray(size)
        var rawSum = 0.0
        for (k in minK until size) {
            raw[k] = rawHistogram[k] / norm
            rawSum += raw[k]
        }
        if (rawSum <= 0.0) {
            raw[minK] = 1.0
            return raw
        }
        for (k in minK until size) raw[k] /= rawSum

        // Mild 3-point discrete kernel smoothing preserves mean & hard guaranteedMin floor
        // while reducing Monte Carlo bin variance and avoiding zero-probability tail blind spots.
        val smoothed = DoubleArray(size)
        var sum = 0.0
        for (k in minK until size) {
            val left = if (k - 1 >= minK) raw[k - 1] else 0.0
            val right = if (k + 1 < size) raw[k + 1] else 0.0
            val p = 0.84 * raw[k] + 0.08 * left + 0.08 * right
            smoothed[k] = p
            sum += p
        }
        for (k in minK until size) {
            smoothed[k] /= sum
        }
        return smoothed
    }

    fun buildCallEvaluations(view: PublicGameView, distribution: DoubleArray): List<CallEvaluation> {
        val rules = view.ruleSet
        val evals = ArrayList<CallEvaluation>(rules.maxCall - rules.minCall + 1)
        for (call in rules.minCall..rules.maxCall) {
            var ev = 0.0
            var pMake = 0.0
            var pBustUnder = 0.0
            var pBustOver = 0.0
            for (k in distribution.indices) {
                val pk = distribution[k]
                if (pk <= 0.0) continue
                ev += pk * rules.scoreRound(call, k)
                val outcome = rules.classifyOutcome(call, k)
                if (outcome.isMade) pMake += pk
                if (k < call - rules.underTolerance) pBustUnder += pk
                if (k > call + rules.overTolerance) pBustOver += pk
            }
            evals += CallEvaluation(
                call = call,
                expectedScore = round4(ev),
                makeProbability = pMake.coerceIn(0.0, 1.0),
                bustUnderProbability = pBustUnder.coerceIn(0.0, 1.0),
                bustOverProbability = pBustOver.coerceIn(0.0, 1.0),
            )
        }
        return evals
    }

    fun buildCallProgressContext(view: PublicGameView, trickDistribution: DoubleArray): CallProgressContext {
        val myCall = view.calls[view.viewerIndex] ?: view.ruleSet.minCall
        val won = view.tricksWon[view.viewerIndex]
        val needed = (myCall - won).coerceAtLeast(0)
        val headroom = (myCall + view.ruleSet.overTolerance - won).coerceAtLeast(0)
        val remaining = view.viewerHand.size
        val allEvals = buildCallEvaluations(view, trickDistribution)
        val neighbours = allEvals.filter { it.call in (myCall - 1)..(myCall + 1) }
        return CallProgressContext(
            myCall = myCall,
            tricksWonSoFar = won,
            tricksRemainingInRound = remaining,
            underTolerance = view.ruleSet.underTolerance,
            overTolerance = view.ruleSet.overTolerance,
            tricksNeededToMake = needed,
            overtrickHeadroom = headroom,
            neighboringCallEvs = neighbours,
        )
    }

    fun computeKeySuitOdds(belief: BeliefState, worlds: List<SampledWorld>): List<SuitOdds> {
        val leadSuit = belief.view.currentTrick.leadSuit
        val all = Suit.entries.map { ProbabilityMath.computeSuitOdds(belief, it, worlds) }
        return all.sortedWith(
            compareByDescending<SuitOdds> { it.suit == leadSuit }
                .thenByDescending { it.heldCount }
                .thenByDescending { it.suit.isTrump },
        )
    }

    fun buildVoidInferences(belief: BeliefState, suitOdds: List<SuitOdds>): List<VoidInference> {
        val proven = belief.provenOpponentVoids().toMutableList()
        val provenKeys = proven.map { it.playerIndex to it.suit }.toSet()
        val primarySuit = suitOdds.firstOrNull { !it.suit.isTrump && it.heldCount > 0 } ?: suitOdds.first()
        if (primarySuit.probSomeoneVoid >= 0.25 && primarySuit.knownVoidOpponentIndices.isEmpty()) {
            val totalUnseen = belief.unseenCards.size
            for (p in 0 until belief.view.ruleSet.playerCount) {
                if (p == belief.view.viewerIndex || belief.handSizes[p] <= 0) continue
                if ((p to primarySuit.suit) in provenKeys) continue
                val singleP = ProbabilityMath.exactProbSingleOpponentVoid(
                    remainingInSuit = primarySuit.unseenRemainingCount,
                    totalUnseenPool = totalUnseen,
                    opponentHandSize = belief.handSizes[p],
                )
                if (singleP >= 0.15) {
                    proven += VoidInference(
                        playerIndex = p,
                        suit = primarySuit.suit,
                        isProven = false,
                        probability = singleP,
                        reason = "Suit-length distribution (${primarySuit.unseenRemainingCount} unseen)",
                    )
                }
            }
        }
        return proven
    }

    fun buildBiddingTurnOrder(view: PublicGameView): TurnOrderAnalysis {
        val n = view.ruleSet.playerCount
        var pos = 1
        var seat = view.roundLeaderIndex
        while (seat != view.viewerIndex && pos <= n) {
            seat = view.ruleSet.direction.advance(seat, n)
            pos++
        }
        val announced = view.calls.filterNotNull()
        val key = when {
            pos == 1 -> "BID_FIRST"
            pos == n -> "BID_LAST"
            else -> "BID_MIDDLE"
        }
        return TurnOrderAnalysis(
            seatPositionInOrder = pos,
            totalSeats = n,
            isLeading = pos == 1,
            isLastToAct = pos == n,
            announcedCallsSoFar = announced.size,
            sumAnnouncedCalls = announced.sum(),
            handSize = view.ruleSet.handSize,
            summaryKey = key,
        )
    }

    fun buildPlayTurnOrder(view: PublicGameView): TurnOrderAnalysis {
        val n = view.ruleSet.playerCount
        val played = view.currentTrick.plays.size
        val pos = played + 1
        val announced = view.calls.filterNotNull()
        val key = when {
            played == 0 -> "PLAY_LEAD"
            played == n - 1 -> "PLAY_LAST"
            else -> "PLAY_MIDDLE"
        }
        return TurnOrderAnalysis(
            seatPositionInOrder = pos,
            totalSeats = n,
            isLeading = played == 0,
            isLastToAct = played == n - 1,
            announcedCallsSoFar = announced.size,
            sumAnnouncedCalls = announced.sum(),
            handSize = view.ruleSet.handSize,
            summaryKey = key,
        )
    }

    fun buildOpponentNotes(view: PublicGameView, profiles: OpponentProfileStore): List<OpponentNote> =
        (0 until view.ruleSet.playerCount)
            .filter { it != view.viewerIndex }
            .map { seat ->
                val p = profiles[seat]
                OpponentNote(
                    playerIndex = seat,
                    roundsObserved = p.roundsObserved,
                    meanBidBias = round2(p.meanBidBias),
                    bustRate = round2(p.bustRate),
                    dominantPolicy = p.dominantPolicy,
                )
            }

    fun expectedTricksOf(dist: DoubleArray): Double {
        var mean = 0.0
        for (k in dist.indices) mean += k * dist[k]
        return round2(mean)
    }

    fun round2(value: Double): Double = round(value * 100.0) / 100.0

    fun round4(value: Double): Double = round(value * 10_000.0) / 10_000.0
}
