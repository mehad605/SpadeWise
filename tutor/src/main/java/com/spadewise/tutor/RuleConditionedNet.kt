package com.spadewise.tutor

import com.spadewise.engine.GamePhase
import com.spadewise.engine.PlayDirection
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.RuleSet
import com.spadewise.engine.ScoringStrategy
import com.spadewise.engine.Suit
import kotlin.math.exp

/**
 * Pure-Kotlin, zero-dependency, rule-conditioned neural network inference hook (< 0.2ms forward pass).
 *
 * Encodes all 16 [com.spadewise.engine.RuleSet] parameters, viewer hand (52), played cards (52),
 * and 8 game-state scalars into a 128-element feature vector matching the Kaggle trainer 1:1.
 */
object RuleConditionedNet {
    const val FEATURE_COUNT: Int = RuleConditionedNetWeights.FEATURE_COUNT
    const val HIDDEN1: Int = RuleConditionedNetWeights.HIDDEN1
    const val HIDDEN2: Int = RuleConditionedNetWeights.HIDDEN2
    const val POLICY_OUTPUTS: Int = RuleConditionedNetWeights.POLICY_OUTPUTS
    const val VALUE_OUTPUTS: Int = RuleConditionedNetWeights.VALUE_OUTPUTS

    /**
     * Extracts the exact 128-element feature vector from [view].
     * Optional [candidateCall] overrides the viewer's call feature during bidding evaluation.
     */
    @Suppress("MagicNumber")
    fun extractFeatures(view: PublicGameView, candidateCall: Int? = null): FloatArray {
        val features = FloatArray(FEATURE_COUNT)
        encodeRuleFeatures(features, view.ruleSet)
        for (card in view.viewerHand) {
            if (card.id in 0 until 52) features[16 + card.id] = 1f
        }
        for (card in view.playedCards) {
            if (card.id in 0 until 52) features[68 + card.id] = 1f
        }
        encodeScalarFeatures(features, view, candidateCall)
        return features
    }

    @Suppress("MagicNumber")
    private fun encodeRuleFeatures(features: FloatArray, rules: RuleSet) {
        features[0] = rules.playerCount / 6f
        features[1] = rules.handSize / 26f
        features[2] = if (rules.mustFollowSuit) 1f else 0f
        features[3] = if (rules.mustTrumpWhenVoid) 1f else 0f
        features[4] = if (rules.mustBeatCurrentWinner) 1f else 0f
        features[5] = rules.underTolerance / 3f
        features[6] = rules.overTolerance / 3f
        features[7] = if (rules.scoringStrategy is ScoringStrategy.StandardDecimal) 1f else 0f
        features[8] = if (rules.scoringStrategy is ScoringStrategy.FlatPoint) 1f else 0f
        features[9] = if (rules.scoringStrategy is ScoringStrategy.ExactCallBonus) 1f else 0f
        features[10] = if (rules.scoringStrategy is ScoringStrategy.HighBidDouble) 1f else 0f
        features[11] = rules.minCall / 13f
        features[12] = rules.maxCall / 13f
        features[13] = if (rules.direction == PlayDirection.CLOCKWISE) 1f else 0f
        features[14] = if (rules.exposeRemovedCards) 1f else 0f
        features[15] = if (rules.redealEnabled) 1f else 0f
    }

    @Suppress("MagicNumber")
    private fun encodeScalarFeatures(features: FloatArray, view: PublicGameView, candidateCall: Int?) {
        val rules = view.ruleSet
        val handSize = rules.handSize.coerceAtLeast(1)
        val playerCount = rules.playerCount.coerceAtLeast(1)
        val leadSuit = view.currentTrick.leadSuit
        val leadSuitOrd = leadSuit?.ordinal ?: -1
        val myCall = candidateCall ?: view.calls.getOrElse(view.viewerIndex) { null } ?: 0
        val seatOffset = (view.viewerIndex - view.roundLeaderIndex + playerCount) % playerCount
        features[120] = if (view.phase == GamePhase.PLAYING) 1f else 0f
        features[121] = view.tricksWon.getOrElse(view.viewerIndex) { 0 }.toFloat() / handSize
        features[122] = myCall.toFloat() / handSize
        features[123] = view.currentTrick.plays.size.toFloat() / playerCount
        features[124] = if (leadSuitOrd < 0) 0f else leadSuitOrd / 3f
        features[125] = if (leadSuit != null && view.viewerHand.any { it.suit == leadSuit }) 1f else 0f
        features[126] = view.viewerHand.count { it.suit == Suit.SPADES }.toFloat() / 13f
        features[127] = seatOffset.toFloat() / (playerCount - 1).coerceAtLeast(1)
    }

    /**
     * Predicts calibrated trick-count probability distribution `0..handSize` when trained weights
     * are present, or returns `null` when [RuleConditionedNetWeights.IS_TRAINED] is `false`.
     */
    fun predictValueDistributionOrNull(view: PublicGameView, candidateCall: Int? = null): DoubleArray? {
        if (!RuleConditionedNetWeights.IS_TRAINED) return null
        val h2 = forwardTrunk(extractFeatures(view, candidateCall)) ?: return null
        val logits = linearInt8(
            input = h2,
            weights = RuleConditionedNetWeights.WV,
            scales = RuleConditionedNetWeights.SV,
            biases = RuleConditionedNetWeights.BV,
            outDim = VALUE_OUTPUTS,
        )
        val handSize = view.ruleSet.handSize.coerceIn(1, VALUE_OUTPUTS - 1)
        val dist = DoubleArray(handSize + 1)
        var maxLogit = Float.NEGATIVE_INFINITY
        for (k in 0..handSize) {
            if (logits[k] > maxLogit) maxLogit = logits[k]
        }
        var sum = 0.0
        for (k in 0..handSize) {
            val e = exp((logits[k] - maxLogit).toDouble())
            dist[k] = e
            sum += e
        }
        if (sum <= 0.0) return null
        for (k in 0..handSize) dist[k] /= sum
        return dist
    }

    /**
     * Predicts 52-card policy logits when trained weights are present, or returns `null`.
     */
    fun predictPolicyLogitsOrNull(view: PublicGameView): FloatArray? {
        if (!RuleConditionedNetWeights.IS_TRAINED) return null
        val h2 = forwardTrunk(extractFeatures(view)) ?: return null
        return linearInt8(
            input = h2,
            weights = RuleConditionedNetWeights.WP,
            scales = RuleConditionedNetWeights.SP,
            biases = RuleConditionedNetWeights.BP,
            outDim = POLICY_OUTPUTS,
        )
    }

    private fun forwardTrunk(features: FloatArray): FloatArray? {
        if (RuleConditionedNetWeights.W1.size != HIDDEN1 * FEATURE_COUNT ||
            RuleConditionedNetWeights.W2.size != HIDDEN2 * HIDDEN1
        ) {
            return null
        }
        val h1 = linearInt8(
            input = features,
            weights = RuleConditionedNetWeights.W1,
            scales = RuleConditionedNetWeights.S1,
            biases = RuleConditionedNetWeights.B1,
            outDim = HIDDEN1,
            relu = true,
        )
        return linearInt8(
            input = h1,
            weights = RuleConditionedNetWeights.W2,
            scales = RuleConditionedNetWeights.S2,
            biases = RuleConditionedNetWeights.B2,
            outDim = HIDDEN2,
            relu = true,
        )
    }

    private fun linearInt8(
        input: FloatArray,
        weights: ByteArray,
        scales: FloatArray,
        biases: FloatArray,
        outDim: Int,
        relu: Boolean = false,
    ): FloatArray {
        val inDim = input.size
        val out = FloatArray(outDim)
        for (r in 0 until outDim) {
            val rowOffset = r * inDim
            var acc = 0f
            for (c in 0 until inDim) {
                acc += weights[rowOffset + c].toFloat() * input[c]
            }
            val v = acc * scales[r] + biases[r]
            out[r] = if (relu && v < 0f) 0f else v
        }
        return out
    }
}
