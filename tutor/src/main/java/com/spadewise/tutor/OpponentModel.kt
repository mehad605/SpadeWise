package com.spadewise.tutor

import com.spadewise.engine.GameEngine
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.Rank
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
 * Behavioral profile for a single opponent estimated purely from completed rounds and
 * public in-round plays (zero access to hidden cards).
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
 * Pure, immutable opponent profile table derived from [RoundSummary] history and public plays.
 */
data class OpponentProfileStore(val profiles: List<OpponentProfile>) {
    /** Returns the profile for [playerIndex]. */
    operator fun get(playerIndex: Int): OpponentProfile = profiles[playerIndex]

    companion object {
        /** Builds opponent profiles purely from completed [roundHistory]. */
        fun fromHistory(playerCount: Int, roundHistory: List<RoundSummary>): OpponentProfileStore {
            val profiles = List(playerCount) { seat ->
                if (roundHistory.isEmpty()) {
                    defaultProfile(seat)
                } else {
                    historyProfile(seat, roundHistory)
                }
            }
            return OpponentProfileStore(profiles)
        }

        /**
         * Builds opponent profiles from completed [PublicGameView.roundHistory] and updates
         * each seat's [BotPolicy] posterior using strictly public in-round bids and plays.
         */
        fun fromPublicView(view: PublicGameView): OpponentProfileStore {
            val base = fromHistory(view.ruleSet.playerCount, view.roundHistory)
            val n = view.ruleSet.playerCount
            val greedySignal = DoubleArray(n)
            val noisySignal = DoubleArray(n)
            val cautiousSignal = DoubleArray(n)
            collectInRoundSignals(view, greedySignal, noisySignal, cautiousSignal)
            val updated = base.profiles.map { prof ->
                applySignals(
                    prof,
                    greedySignal[prof.playerIndex],
                    noisySignal[prof.playerIndex],
                    cautiousSignal[prof.playerIndex],
                )
            }
            return OpponentProfileStore(updated)
        }

        private fun collectInRoundSignals(
            view: PublicGameView,
            greedySignal: DoubleArray,
            noisySignal: DoubleArray,
            cautiousSignal: DoubleArray,
        ) {
            val n = view.ruleSet.playerCount
            val handSize = view.ruleSet.handSize.coerceAtLeast(1)
            for (p in 0 until n) {
                val bid = view.calls[p] ?: continue
                if (bid * n >= handSize + 6) greedySignal[p] += 0.14
            }
            val tricksWonSoFar = IntArray(n)
            for (trick in view.completedTricks + view.currentTrick) {
                observeTrickSignals(trick, view, tricksWonSoFar, greedySignal, noisySignal, cautiousSignal)
                trick.winnerIndex?.let { w -> if (w in 0 until n) tricksWonSoFar[w]++ }
            }
        }

        @Suppress("LongParameterList")
        private fun observeTrickSignals(
            trick: com.spadewise.engine.Trick,
            view: PublicGameView,
            tricksWonSoFar: IntArray,
            greedySignal: DoubleArray,
            noisySignal: DoubleArray,
            cautiousSignal: DoubleArray,
        ) {
            val plays = trick.plays
            if (plays.size <= 1) return
            val leadSuit = plays.first().card.suit
            var currentWin = plays.first().card
            for (idx in 1 until plays.size) {
                val play = plays[idx]
                val seat = play.playerIndex
                val beats = GameEngine.beatsCard(play.card, currentWin, leadSuit)
                val call = view.calls[seat] ?: view.ruleSet.minCall
                val nearCap = tricksWonSoFar[seat] >= call + view.ruleSet.overTolerance
                if (!beats && play.card.rank.strength >= Rank.TEN.strength) {
                    if (nearCap) {
                        cautiousSignal[seat] += 0.12
                    } else {
                        greedySignal[seat] += if (play.card.rank.strength >= Rank.QUEEN.strength) 0.28 else 0.14
                        noisySignal[seat] += 0.14
                    }
                }
                if (beats) currentWin = play.card
            }
        }

        private fun applySignals(prof: OpponentProfile, gSig: Double, nSig: Double, cSig: Double): OpponentProfile {
            if (gSig == 0.0 && nSig == 0.0 && cSig == 0.0) return prof
            val m = prof.policyMix
            val wOpt = ((m[BotPolicy.OPTIMAL] ?: 0.5) - 0.12 * (gSig + nSig)).coerceIn(0.10, 0.78)
            val wGrd = ((m[BotPolicy.GREEDY] ?: 0.25) + gSig).coerceIn(0.05, 0.78)
            val wCau = ((m[BotPolicy.CAUTIOUS] ?: 0.10) + cSig).coerceIn(0.04, 0.60)
            val wNoi = ((m[BotPolicy.NOISY] ?: 0.10) + nSig).coerceIn(0.05, 0.60)
            val sum = wOpt + wGrd + wCau + wNoi
            val nextMix = mapOf(
                BotPolicy.OPTIMAL to wOpt / sum,
                BotPolicy.GREEDY to wGrd / sum,
                BotPolicy.CAUTIOUS to wCau / sum,
                BotPolicy.NOISY to wNoi / sum,
            )
            return prof.copy(dominantPolicy = nextMix.maxBy { it.value }.key, policyMix = nextMix)
        }

        private fun defaultProfile(seat: Int): OpponentProfile = OpponentProfile(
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

        private fun historyProfile(seat: Int, roundHistory: List<RoundSummary>): OpponentProfile {
            val rounds = roundHistory.size
            val bidBias = roundHistory.sumOf { it.calls[seat] - it.tricksWon[seat] }.toDouble() / rounds
            val busts = roundHistory.count { it.outcomes[seat].isFailure }.toDouble() / rounds
            val overtricks = roundHistory.count { it.tricksWon[seat] > it.calls[seat] }.toDouble() / rounds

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
            return OpponentProfile(
                playerIndex = seat,
                roundsObserved = rounds,
                meanBidBias = bidBias,
                bustRate = busts,
                overtrickRate = overtricks,
                dominantPolicy = mix.maxBy { it.value }.key,
                policyMix = mix,
            )
        }
    }
}
