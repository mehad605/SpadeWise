package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Compact (< 20 KB) offline-trained self-play residual trick-distribution model (Phase 2).
 *
 * Refines the empirical PIMC bidding rollout histogram with a residual 2-layer MLP
 * (`36 -> 32 ReLU -> 14 softmax`) trained on disjoint self-play rounds to calibrate
 * trick-count probabilities and close the fast-playout vs full-search skill gap.
 *
 * Strictly preserves Gate G3 safety by forcing probability 0.0 below `guaranteedMin`.
 */
object SelfPlayBidModel {
    const val FEATURE_COUNT: Int = 36
    const val HIDDEN_COUNT: Int = 32
    const val OUTPUT_CLASSES: Int = 14

    private const val SUIT_MASK: Long = 0x1FFFL
    private const val EPS: Double = 1e-4

    /** Extracts the 36-element normalized feature vector for a 4-player bidding state. */
    fun extractFeatures(
        view: PublicGameView,
        belief: BeliefState,
        rawRolloutProb: DoubleArray,
        guaranteedMin: Int,
    ): FloatArray {
        val f = FloatArray(FEATURE_COUNT)
        var mean = 0.0
        for (k in 0 until OUTPUT_CLASSES) {
            val p = if (k < rawRolloutProb.size) rawRolloutProb[k] else 0.0
            f[k] = p.toFloat()
            mean += k * p
        }
        var variance = 0.0
        for (k in 0 until OUTPUT_CLASSES) {
            val p = if (k < rawRolloutProb.size) rawRolloutProb[k] else 0.0
            val d = k - mean
            variance += p * d * d
        }
        f[14] = (mean / 13.0).toFloat()
        f[15] = (sqrt(variance.coerceAtLeast(0.0)) / 4.0).toFloat()
        f[16] = (guaranteedMin / 13.0).toFloat()

        fillHandFeatures(f, belief.viewerHandMask, view.ruleSet.playerCount)
        fillContextFeatures(f, view)
        return f
    }

    private fun fillHandFeatures(f: FloatArray, handMask: Long, playerCount: Int) {
        val spades = (handMask ushr (Suit.SPADES.ordinal * Card.RANKS_PER_SUIT)) and SUIT_MASK
        val spadeCount = java.lang.Long.bitCount(spades)
        f[17] = spadeCount / 13f
        f[18] = hasRankBit(spades, Rank.ACE)
        f[19] = hasRankBit(spades, Rank.KING)
        f[20] = hasRankBit(spades, Rank.QUEEN)
        f[21] = hasRankBit(spades, Rank.JACK)
        f[22] = hasRankBit(spades, Rank.TEN)

        var sideAces = 0
        var guardedKings = 0
        var guardedQueens = 0
        var voids = 0
        var singletons = 0
        for (suit in Suit.entries) {
            if (suit.isTrump) continue
            val bits = (handMask ushr (suit.ordinal * Card.RANKS_PER_SUIT)) and SUIT_MASK
            val cnt = java.lang.Long.bitCount(bits)
            if (cnt == 0) voids++
            if (cnt == 1) singletons++
            if ((bits and (1L shl Rank.ACE.ordinal)) != 0L) sideAces++
            if ((bits and (1L shl Rank.KING.ordinal)) != 0L && cnt >= 2) guardedKings++
            if ((bits and (1L shl Rank.QUEEN.ordinal)) != 0L && cnt >= 3) guardedQueens++
        }
        f[23] = sideAces / 3f
        f[24] = guardedKings / 3f
        f[25] = guardedQueens / 3f
        f[26] = voids / 3f
        f[27] = singletons / 3f
        f[28] = (BeliefSampler.estimateHandStrengthTricks(handMask, playerCount) / 13.0).toFloat()
    }

    private fun fillContextFeatures(f: FloatArray, view: PublicGameView) {
        val turn = TutorAnalytics.buildBiddingTurnOrder(view)
        val n = view.ruleSet.playerCount.coerceAtLeast(2)
        f[29] = ((turn.seatPositionInOrder - 1).toFloat() / (n - 1).toFloat()).coerceIn(0f, 1f)
        f[30] = (turn.announcedCallsSoFar.toFloat() / (n - 1).toFloat()).coerceIn(0f, 1f)
        f[31] = (turn.sumAnnouncedCalls / 13f).coerceIn(0f, 1.5f)
        f[32] = if (turn.announcedCallsSoFar > 0) {
            ((view.ruleSet.handSize - turn.sumAnnouncedCalls) / 13f).coerceIn(-0.5f, 1.5f)
        } else {
            0.5f
        }
        f[33] = view.ruleSet.handSize / 13f
        f[34] = view.ruleSet.overTolerance / 3f
        f[35] = view.ruleSet.underTolerance / 3f
    }

    /**
     * Predicts calibrated trick-count distribution for 4-player hands (`handSize == 13`).
     * Returns `null` when weights are not enabled or for non-4-player rule configurations.
     */
    fun predictDistributionOrNull(
        view: PublicGameView,
        belief: BeliefState,
        rawRolloutProb: DoubleArray,
        guaranteedMin: Int,
    ): DoubleArray? {
        if (!SelfPlayBidWeights.IS_TRAINED || view.ruleSet.playerCount != 4 || view.ruleSet.handSize != 13) return null
        val features = extractFeatures(view, belief, rawRolloutProb, guaranteedMin)
        val hidden = DoubleArray(HIDDEN_COUNT)
        for (h in 0 until HIDDEN_COUNT) {
            var acc = SelfPlayBidWeights.B1[h].toDouble()
            val rowOff = h * FEATURE_COUNT
            for (i in 0 until FEATURE_COUNT) {
                acc += SelfPlayBidWeights.W1[rowOff + i].toDouble() * features[i].toDouble()
            }
            hidden[h] = if (acc > 0.0) acc else 0.0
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
            val baseP = if (k < rawRolloutProb.size) rawRolloutProb[k] else 0.0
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

    private fun hasRankBit(suitBits: Long, rank: Rank): Float =
        if ((suitBits and (1L shl rank.ordinal)) != 0L) 1f else 0f
}
