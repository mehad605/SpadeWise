package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.Suit

/**
 * Exact combinatorial probability helpers for suit distributions, voids, and trump threats.
 *
 * Uses a precomputed 53x53 Pascal's triangle so binomial coefficients up to C(52, k) are
 * exact and allocation-free.
 */
object ProbabilityMath {
    private const val MAX_N: Int = Card.DECK_SIZE

    private val PASCAL: Array<DoubleArray> = Array(MAX_N + 1) { n ->
        DoubleArray(MAX_N + 1).also { row ->
            row[0] = 1.0
        }
    }.also { table ->
        for (n in 1..MAX_N) {
            table[n][0] = 1.0
            for (k in 1..n) {
                table[n][k] = table[n - 1][k - 1] + table[n - 1][k]
            }
        }
    }

    /** Returns binomial coefficient C(n, k), or `0.0` when outside `0 <= k <= n`. */
    fun comb(n: Int, k: Int): Double {
        if (n !in 0..MAX_N || k !in 0..n) return 0.0
        return PASCAL[n][k]
    }

    /**
     * Exact probability (via Inclusion-Exclusion on multivariate hypergeometric draws) that
     * at least one opponent in [eligibleHandSizes] holds zero cards of a suit with
     * [remainingInSuit] unseen cards distributed across [totalUnseenPool] slots.
     */
    fun exactProbAtLeastOneVoid(remainingInSuit: Int, totalUnseenPool: Int, eligibleHandSizes: IntArray): Double {
        val k = eligibleHandSizes.size
        if (k == 0) return 0.0
        if (remainingInSuit <= 0) return 1.0
        if (totalUnseenPool < remainingInSuit) return 1.0
        val denom = comb(totalUnseenPool, remainingInSuit)
        if (denom == 0.0) return 0.0

        var prob = 0.0
        val subsetLimit = 1 shl k
        for (mask in 1 until subsetLimit) {
            var excludedSlots = 0
            var bits = 0
            for (i in 0 until k) {
                if ((mask and (1 shl i)) != 0) {
                    excludedSlots += eligibleHandSizes[i]
                    bits++
                }
            }
            val avail = totalUnseenPool - excludedSlots
            val term = if (avail < remainingInSuit) 0.0 else comb(avail, remainingInSuit) / denom
            prob += if ((bits and 1) == 1) term else -term
        }
        return prob.coerceIn(0.0, 1.0)
    }

    /**
     * Exact probability that a single opponent holding [opponentHandSize] cards out of
     * [totalUnseenPool] unseen cards is void in a suit with [remainingInSuit] unseen cards.
     */
    fun exactProbSingleOpponentVoid(remainingInSuit: Int, totalUnseenPool: Int, opponentHandSize: Int): Double {
        if (opponentHandSize <= 0) return 1.0
        if (remainingInSuit <= 0) return 1.0
        val denom = comb(totalUnseenPool, remainingInSuit)
        if (denom == 0.0) return 0.0
        val avail = totalUnseenPool - opponentHandSize
        return (comb(avail, remainingInSuit) / denom).coerceIn(0.0, 1.0)
    }

    /**
     * Exact probability that a single opponent holding [opponentHandSize] cards out of
     * [totalUnseenPool] unseen cards is void in a non-trump suit ([remainingInLead]) AND
     * holds at least one Spade ([remainingSpades]).
     */
    fun exactProbSingleOpponentCanTrump(
        remainingInLead: Int,
        remainingSpades: Int,
        totalUnseenPool: Int,
        opponentHandSize: Int,
    ): Double {
        if (opponentHandSize <= 0 || remainingSpades <= 0) return 0.0
        val denom = comb(totalUnseenPool, opponentHandSize)
        if (denom == 0.0) return 0.0
        // Ways opponent gets 0 lead cards
        val waysVoidLead = comb(totalUnseenPool - remainingInLead, opponentHandSize)
        // Ways opponent gets 0 lead cards AND 0 spades
        val waysVoidBoth = comb(totalUnseenPool - remainingInLead - remainingSpades, opponentHandSize)
        return ((waysVoidLead - waysVoidBoth) / denom).coerceIn(0.0, 1.0)
    }

    /**
     * Computes exact combinatorial [SuitOdds] for [suit] under [belief].
     *
     * When sampled consistent [worlds] are provided and opponents have cross-suit voids/rank-caps,
     * blends/uses empirical world probabilities so mid-game constraints remain calibrated.
     */
    fun computeSuitOdds(belief: BeliefState, suit: Suit, worlds: List<SampledWorld> = emptyList()): SuitOdds {
        val suitBitMask = BeliefState.suitMask(suit)
        val heldCount = java.lang.Long.bitCount(belief.viewerHandMask and suitBitMask)
        val playedCount = java.lang.Long.bitCount(belief.playedMask and suitBitMask)
        val removedKnownCount = java.lang.Long.bitCount(belief.exposedRemovedMask and suitBitMask)
        val unseenRemainingCount = java.lang.Long.bitCount(belief.unseenMask and suitBitMask)

        val scan = scanOpponentSuitState(belief, suit)
        val (probVoid, probTrump) = resolveVoidAndTrumpProbabilities(
            belief = belief,
            suit = suit,
            unseenRemainingCount = unseenRemainingCount,
            scan = scan,
            worlds = worlds,
        )

        return SuitOdds(
            suit = suit,
            heldCount = heldCount,
            playedCount = playedCount,
            removedKnownCount = removedKnownCount,
            unseenRemainingCount = unseenRemainingCount,
            activeOpponentCount = scan.activeOpponents.size,
            knownVoidOpponentIndices = scan.knownVoidOpponents,
            probSomeoneVoid = probVoid,
            probOpponentCanTrumpLead = probTrump,
        )
    }

    private data class OpponentSuitScan(
        val activeOpponents: List<Int>,
        val knownVoidOpponents: List<Int>,
        val hasOtherSuitConstraints: Boolean,
    )

    private fun scanOpponentSuitState(belief: BeliefState, suit: Suit): OpponentSuitScan {
        val active = mutableListOf<Int>()
        val knownVoid = mutableListOf<Int>()
        var hasOther = false
        for (p in 0 until belief.view.ruleSet.playerCount) {
            if (p == belief.view.viewerIndex || belief.handSizes[p] <= 0) continue
            active += p
            if (belief.knownVoid[p][suit.ordinal]) knownVoid += p
            if (Suit.entries.any { s -> s != suit && belief.knownVoid[p][s.ordinal] }) {
                hasOther = true
            }
        }
        return OpponentSuitScan(active, knownVoid, hasOther)
    }

    private fun resolveVoidAndTrumpProbabilities(
        belief: BeliefState,
        suit: Suit,
        unseenRemainingCount: Int,
        scan: OpponentSuitScan,
        worlds: List<SampledWorld>,
    ): Pair<Double, Double> {
        if (scan.knownVoidOpponents.isNotEmpty()) {
            return 1.0 to computeTrumpThreatFromWorldsOrExact(belief, suit, scan.activeOpponents, worlds)
        }
        if (scan.hasOtherSuitConstraints && worlds.isNotEmpty()) {
            return empiricalVoidAndTrump(suit, scan.activeOpponents, worlds)
        }
        val sizes = IntArray(scan.activeOpponents.size) { belief.handSizes[scan.activeOpponents[it]] }
        val probVoid = exactProbAtLeastOneVoid(unseenRemainingCount, belief.unseenCards.size, sizes)
        val probTrump = computeTrumpThreatFromWorldsOrExact(belief, suit, scan.activeOpponents, worlds)
        return probVoid to probTrump
    }

    private fun empiricalVoidAndTrump(
        suit: Suit,
        activeOpponents: List<Int>,
        worlds: List<SampledWorld>,
    ): Pair<Double, Double> {
        val suitBitMask = BeliefState.suitMask(suit)
        val spadeMask = BeliefState.suitMask(Suit.SPADES)
        var totalW = 0.0
        var voidW = 0.0
        var trumpW = 0.0
        for (world in worlds) {
            totalW += world.weight
            val someoneVoid = activeOpponents.any { p -> (world.handMasks[p] and suitBitMask) == 0L }
            val someoneCanTrump = !suit.isTrump &&
                activeOpponents.any { p ->
                    val pm = world.handMasks[p]
                    (pm and suitBitMask) == 0L && (pm and spadeMask) != 0L
                }
            if (someoneVoid) voidW += world.weight
            if (someoneCanTrump) trumpW += world.weight
        }
        if (totalW <= 0.0) return 0.0 to 0.0
        return (voidW / totalW).coerceIn(0.0, 1.0) to (trumpW / totalW).coerceIn(0.0, 1.0)
    }

    private fun computeTrumpThreatFromWorldsOrExact(
        belief: BeliefState,
        suit: Suit,
        activeOpponents: List<Int>,
        worlds: List<SampledWorld>,
    ): Double {
        if (suit.isTrump || activeOpponents.isEmpty()) return 0.0
        val unseenSpades = belief.unseenCountInSuit(Suit.SPADES)
        if (unseenSpades == 0) return 0.0
        if (worlds.isNotEmpty()) {
            val suitBitMask = BeliefState.suitMask(suit)
            val spadeMask = BeliefState.suitMask(Suit.SPADES)
            var totalW = 0.0
            var threatW = 0.0
            for (world in worlds) {
                totalW += world.weight
                var threatened = false
                for (p in activeOpponents) {
                    val pm = world.handMasks[p]
                    if ((pm and suitBitMask) == 0L && (pm and spadeMask) != 0L) {
                        threatened = true
                        break
                    }
                }
                if (threatened) threatW += world.weight
            }
            if (totalW > 0.0) return (threatW / totalW).coerceIn(0.0, 1.0)
        }
        // Fallback analytical bound when no worlds passed
        val totalUnseen = belief.unseenCards.size
        val remSuit = belief.unseenCountInSuit(suit)
        var probNoThreat = 1.0
        for (p in activeOpponents) {
            val pThreat = if (belief.knownVoid[p][Suit.SPADES.ordinal]) {
                0.0
            } else if (belief.knownVoid[p][suit.ordinal]) {
                1.0 - exactProbSingleOpponentVoid(unseenSpades, totalUnseen, belief.handSizes[p])
            } else {
                exactProbSingleOpponentCanTrump(remSuit, unseenSpades, totalUnseen, belief.handSizes[p])
            }
            probNoThreat *= (1.0 - pThreat)
        }
        return (1.0 - probNoThreat).coerceIn(0.0, 1.0)
    }
}
