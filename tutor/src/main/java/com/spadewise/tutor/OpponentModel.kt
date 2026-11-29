package com.spadewise.tutor

import com.spadewise.engine.RoundSummary

/**
 * Policy archetypes modeled for potentially suboptimal opponents.
 */
enum class BotPolicy {
    /** Tolerance-aware tactical play approximating strong Call Bridge strategy. */
    OPTIMAL,

    /** Always tries to win the current trick aggressively, ignoring overtrick risk. */
    GREEDY,

    /** Plays conservatively to avoid busting and protects high trumps. */
    CAUTIOUS,

    /** Mixes tactical play with occasional noisy suboptimal moves. */
    NOISY,
}

/**
 * Behavioral profile for a single opponent estimated purely from completed rounds in the match.
 */
data class OpponentProfile(
    val playerIndex: Int,
    val roundsObserved: Int,
    val meanBidBias: Double,
    val bustRate: Double,
    val overtrickRate: Double,
    val dominantPolicy: BotPolicy,
    val policyMix: Map<BotPolicy, Double>,
)

/**
 * Pure, immutable opponent profile table derived from [RoundSummary] history.
 */
data class OpponentProfileStore(val profiles: List<OpponentProfile>) {
    /** Returns the profile for [playerIndex]. */
    operator fun get(playerIndex: Int): OpponentProfile = profiles[playerIndex]

    companion object {
        /** Builds opponent profiles purely from completed [roundHistory]. */
        fun fromHistory(playerCount: Int, roundHistory: List<RoundSummary>): OpponentProfileStore {
            val profiles = List(playerCount) { seat ->
                if (roundHistory.isEmpty()) {
                    OpponentProfile(
                        playerIndex = seat,
                        roundsObserved = 0,
                        meanBidBias = 0.0,
                        bustRate = 0.0,
                        overtrickRate = 0.0,
                        dominantPolicy = BotPolicy.OPTIMAL,
                        policyMix = mapOf(
                            BotPolicy.OPTIMAL to 0.55,
                            BotPolicy.GREEDY to 0.25,
                            BotPolicy.CAUTIOUS to 0.10,
                            BotPolicy.NOISY to 0.10,
                        ),
                    )
                } else {
                    val rounds = roundHistory.size
                    val bidBias = roundHistory.sumOf { it.calls[seat] - it.tricksWon[seat] }.toDouble() / rounds
                    val busts = roundHistory.count { it.outcomes[seat].isFailure }.toDouble() / rounds
                    val overtricks = roundHistory.count {
                        it.tricksWon[seat] > it.calls[seat]
                    }.toDouble() / rounds

                    val wGreedy = (0.20 + (if (bidBias > 0.3) 0.30 else 0.0) + overtricks * 0.25).coerceIn(0.05, 0.70)
                    val wCautious = (0.15 + (if (bidBias < -0.3) 0.30 else 0.0)).coerceIn(0.05, 0.60)
                    val wNoisy = (0.10 + busts * 0.35).coerceIn(0.05, 0.50)
                    val wOptimal = (0.55 - busts * 0.25).coerceIn(0.15, 0.75)
                    val sum = wOptimal + wGreedy + wCautious + wNoisy
                    val mix = mapOf(
                        BotPolicy.OPTIMAL to wOptimal / sum,
                        BotPolicy.GREEDY to wGreedy / sum,
                        BotPolicy.CAUTIOUS to wCautious / sum,
                        BotPolicy.NOISY to wNoisy / sum,
                    )
                    val dominant = mix.maxBy { it.value }.key
                    OpponentProfile(
                        playerIndex = seat,
                        roundsObserved = rounds,
                        meanBidBias = bidBias,
                        bustRate = busts,
                        overtrickRate = overtricks,
                        dominantPolicy = dominant,
                        policyMix = mix,
                    )
                }
            }
            return OpponentProfileStore(profiles)
        }
    }
}
