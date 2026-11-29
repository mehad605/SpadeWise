package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Compact (< 15 KB) offline-trained call-conditioned residual trick-distribution model (Phase 2 v2).
 *
 * Given a candidate call `c` and its CRN call-conditioned playout histogram `callCondProb[0..13]`
 * alongside unrestricted max-effort rollout statistics and rich hand/bidding features, applies a
 * residual 2-layer MLP (`48 -> 40 LeakyReLU -> 14 softmax`) to calibrate `P(actualTricks = k | hand, c)`.
 *
 * Strictly preserves Gate G3 safety by forcing probability `0.0` below `guaranteedMin`.
 */
object SelfPlayBidModel {
    const val FEATURE_COUNT: Int = 48
    const val HIDDEN_COUNT: Int = 40
    const val OUTPUT_CLASSES: Int = 14

    private const val SUIT_MASK: Long = 0x1FFFL
    private const val EPS: Double = 1e-4
    private const val LEAKY_SLOPE: Double = 0.05

    /** Extracts the 48-element call-conditioned feature vector for a 4-player bidding state. */
    @Suppress("LongParameterList")
    fun extractCallConditionedFeatures(
        view: PublicGameView,
        belief: BeliefState,
        rawRolloutProb: DoubleArray,
        callCondProb: DoubleArray,
        candidateCall: Int,
        guaranteedMin: Int,
    ): FloatArray {
        val f = FloatArray(FEATURE_COUNT)
        val rules = view.ruleSet
        var condMean = 0.0
        var rawMean = 0.0
        var pUnder = 0.0
        var pOver = 0.0
        for (k in 0 until OUTPUT_CLASSES) {
            val pc = if (k < callCondProb.size) callCondProb[k] else 0.0
            val pr = if (k < rawRolloutProb.size) rawRolloutProb[k] else 0.0
            f[k] = pc.toFloat()
            condMean += k * pc
            rawMean += k * pr
            if (k < candidateCall - rules.underTolerance) pUnder += pc
            if (k > candidateCall + rules.overTolerance) pOver += pc
        }
        var condVar = 0.0
        var rawVar = 0.0
        for (k in 0 until OUTPUT_CLASSES) {
            val pc = if (k < callCondProb.size) callCondProb[k] else 0.0
            val pr = if (k < rawRolloutProb.size) rawRolloutProb[k] else 0.0
            val dc = k - condMean
            val dr = k - rawMean
            condVar += pc * dc * dc
            rawVar += pr * dr * dr
        }
        f[14] = (condMean / 13.0).toFloat()
        f[15] = (sqrt(condVar.coerceAtLeast(0.0)) / 4.0).toFloat()
        f[16] = (rawMean / 13.0).toFloat()
        f[17] = (sqrt(rawVar.coerceAtLeast(0.0)) / 4.0).toFloat()
        f[18] = ((rawMean - condMean) / 4.0).toFloat()
        f[19] = (candidateCall / 13.0).toFloat()
        f[20] = ((candidateCall + rules.overTolerance) / 13.0).toFloat()
        f[21] = (guaranteedMin / 13.0).toFloat()
        f[22] = pUnder.toFloat()
        f[23] = pOver.toFloat()

        fillHandFeatures(f, belief.viewerHandMask, rules.playerCount)
        fillContextFeatures(f, view)
        return f
    }

    private fun fillHandFeatures(f: FloatArray, handMask: Long, playerCount: Int) {
        val spades = (handMask ushr (Suit.SPADES.ordinal * Card.RANKS_PER_SUIT)) and SUIT_MASK
        val spadeCount = java.lang.Long.bitCount(spades)
        f[24] = spadeCount / 13f
        f[25] = hasRankBit(spades, Rank.ACE)
        f[26] = hasRankBit(spades, Rank.KING)
        f[27] = hasRankBit(spades, Rank.QUEEN)
        f[28] = hasRankBit(spades, Rank.JACK)
        f[29] = hasRankBit(spades, Rank.TEN)

        var sideAces = 0
        var guardedKings = 0
        var guardedQueens = 0
        var akCombos = 0
        var voids = 0
        var singletons = 0
        var longestSide = 0
        for (suit in Suit.entries) {
            if (suit.isTrump) continue
            val bits = (handMask ushr (suit.ordinal * Card.RANKS_PER_SUIT)) and SUIT_MASK
            val cnt = java.lang.Long.bitCount(bits)
            if (cnt == 0) voids++
            if (cnt == 1) singletons++
            if (cnt > longestSide) longestSide = cnt
            val hasA = (bits and (1L shl Rank.ACE.ordinal)) != 0L
            val hasK = (bits and (1L shl Rank.KING.ordinal)) != 0L
            val hasQ = (bits and (1L shl Rank.QUEEN.ordinal)) != 0L
            if (hasA) sideAces++
            if (hasK && cnt >= 2) guardedKings++
            if (hasQ && cnt >= 3) guardedQueens++
            if (hasA && hasK) akCombos++
        }
        f[30] = sideAces / 3f
        f[31] = guardedKings / 3f
        f[32] = guardedQueens / 3f
        f[33] = akCombos / 3f
        f[34] = voids / 3f
        f[35] = singletons / 3f
        f[36] = longestSide / 13f
        f[37] = (BeliefSampler.estimateHandStrengthTricks(handMask, playerCount) / 13.0).toFloat()
    }

    private fun fillContextFeatures(f: FloatArray, view: PublicGameView) {
        val turn = TutorAnalytics.buildBiddingTurnOrder(view)
        val n = view.ruleSet.playerCount.coerceAtLeast(2)
        val oppCalls = (0 until n).filter { it != view.viewerIndex }.mapNotNull { view.calls[it] }
        val maxOpp = oppCalls.maxOrNull() ?: 0
        val minOpp = oppCalls.minOrNull() ?: 0
        f[38] = ((turn.seatPositionInOrder - 1).toFloat() / (n - 1).toFloat()).coerceIn(0f, 1f)
        f[39] = (turn.announcedCallsSoFar.toFloat() / (n - 1).toFloat()).coerceIn(0f, 1f)
        f[40] = (turn.sumAnnouncedCalls / 13f).coerceIn(0f, 1.5f)
        f[41] = (maxOpp / 13f).coerceIn(0f, 1f)
        f[42] = (minOpp / 13f).coerceIn(0f, 1f)
        f[43] = if (turn.announcedCallsSoFar > 0) {
            ((view.ruleSet.handSize - turn.sumAnnouncedCalls) / 13f).coerceIn(-0.5f, 1.5f)
        } else {
            0.5f
        }
        f[44] = if (maxOpp >= 5) 1f else 0f
        f[45] = view.ruleSet.handSize / 13f
        f[46] = view.ruleSet.overTolerance / 3f
        f[47] = view.ruleSet.underTolerance / 3f
    }

    /**
     * Predicts calibrated trick-count distribution for 4-player hands (`handSize == 13`)
     * conditioned on [candidateCall] and its CRN playout histogram [callCondProb].
     *
     * Returns `null` when v2 weights are not enabled or for non-4-player rule configurations.
     */
    @Suppress("LongParameterList")
    fun predictCallConditionedOrNull(
        view: PublicGameView,
        belief: BeliefState,
        rawRolloutProb: DoubleArray,
        callCondProb: DoubleArray,
        candidateCall: Int,
        guaranteedMin: Int,
    ): DoubleArray? {
        if (!SelfPlayBidWeights.IS_V2_TRAINED || view.ruleSet.playerCount != 4 || view.ruleSet.handSize != 13) {
            return null
        }
        val features = extractCallConditionedFeatures(
            view = view,
            belief = belief,
            rawRolloutProb = rawRolloutProb,
            callCondProb = callCondProb,
            candidateCall = candidateCall,
            guaranteedMin = guaranteedMin,
        )
        val hidden = DoubleArray(HIDDEN_COUNT)
        for (h in 0 until HIDDEN_COUNT) {
            var acc = SelfPlayBidWeights.B1[h].toDouble()
            val rowOff = h * FEATURE_COUNT
            for (i in 0 until FEATURE_COUNT) {
                acc += SelfPlayBidWeights.W1[rowOff + i].toDouble() * features[i].toDouble()
            }
            hidden[h] = if (acc >= 0.0) acc else acc * LEAKY_SLOPE
        }

        val minK = guaranteedMin.coerceIn(0, OUTPUT_CLASSES - 1)
        val logits = DoubleArray(OUTPUT_CLASSES)
        var maxLogit = Double.NEGATIVE_INFINITY
        for (k in minK until OUTPUT_CLASSES) {
            var delta = SelfPlayBidWeights.B2[k].toDouble()
            val rowOff = k * HIDDEN_COUNT
            for (h in 0 until HIDDEN_COUNT) {
                delta += SelfPlayBidWeights.W2[rowOff + h].toDouble() * hidden[h]
            }
            val baseP = if (k < callCondProb.size) callCondProb[k] else 0.0
            val logit = ln(baseP.coerceAtLeast(0.0) + EPS) * SelfPlayBidWeights.LOGIT_TEMP + delta
            logits[k] = logit
            if (logit > maxLogit) maxLogit = logit
        }

        val probs = DoubleArray(OUTPUT_CLASSES)
        var sum = 0.0
        for (k in minK until OUTPUT_CLASSES) {
            val e = exp((logits[k] - maxLogit).coerceIn(-30.0, 0.0))
            probs[k] = e
            sum += e
        }
        if (sum <= 0.0) {
            probs[minK] = 1.0
            return probs
        }
        for (k in minK until OUTPUT_CLASSES) probs[k] /= sum
        return probs
    }

    /** Legacy unconditioned entry point delegating when v2 weights are active. */
    fun predictDistributionOrNull(
        view: PublicGameView,
        belief: BeliefState,
        rawRolloutProb: DoubleArray,
        guaranteedMin: Int,
    ): DoubleArray? = predictCallConditionedOrNull(
        view = view,
        belief = belief,
        rawRolloutProb = rawRolloutProb,
        callCondProb = rawRolloutProb,
        candidateCall = view.ruleSet.handSize,
        guaranteedMin = guaranteedMin,
    )

    private fun hasRankBit(suitBits: Long, rank: Rank): Float =
        if ((suitBits and (1L shl rank.ordinal)) != 0L) 1f else 0f
}
