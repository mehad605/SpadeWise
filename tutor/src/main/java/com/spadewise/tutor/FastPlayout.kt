package com.spadewise.tutor

import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.PlayDirection
import com.spadewise.engine.RuleSet

/**
 * Allocation-free bitmask simulator for Call Bridge playouts.
 *
 * Uses 52-bit masks (`bits 0..12 Clubs, 13..25 Diamonds, 26..38 Hearts, 39..51 Spades`)
 * so full 13-trick rollouts execute in tens of microseconds while matching [com.spadewise.engine.GameEngine]
 * rules exactly.
 */
object FastPlayout {
    private const val SUIT_MASK: Long = 0x1FFFL
    private const val SPADES_SUIT: Int = 3
    private const val SPADES_SHIFT: Int = 39
    private const val SPADES_FULL_MASK: Long = SUIT_MASK shl SPADES_SHIFT
    private const val RANKS_PER_SUIT: Int = 13

    /**
     * Bitmask of legal cards in [handMask] given the current trick state and [ruleSet].
     *
     * Pass `leadSuit = -1` when leading a fresh trick.
     */
    fun legalMoveMask(handMask: Long, leadSuit: Int, winningCardId: Int, ruleSet: RuleSet): Long {
        if (handMask == 0L || leadSuit < 0) return handMask
        val leadShift = leadSuit * RANKS_PER_SUIT
        val leadPool = handMask and (SUIT_MASK shl leadShift)
        val basePool = when {
            ruleSet.mustFollowSuit && leadPool != 0L -> leadPool
            leadPool == 0L && ruleSet.mustTrumpWhenVoid -> {
                val spades = handMask and SPADES_FULL_MASK
                if (spades != 0L) spades else handMask
            }
            else -> handMask
        }
        if (!ruleSet.mustBeatCurrentWinner) return basePool
        val beating = beatingMask(basePool, winningCardId)
        return if (beating != 0L) beating else basePool
    }

    /** Returns subset of [poolMask] that strictly beats [winningCardId]. */
    fun beatingMask(poolMask: Long, winningCardId: Int): Long {
        val winSuit = winningCardId / RANKS_PER_SUIT
        val winRank = winningCardId % RANKS_PER_SUIT
        val higherInWinSuit = if (winRank >= RANKS_PER_SUIT - 1) {
            0L
        } else {
            val rankBitsAbove = (SUIT_MASK shl (winRank + 1)) and SUIT_MASK
            poolMask and (rankBitsAbove shl (winSuit * RANKS_PER_SUIT))
        }
        return if (winSuit == SPADES_SUIT) {
            higherInWinSuit
        } else {
            higherInWinSuit or (poolMask and SPADES_FULL_MASK)
        }
    }

    /** Returns true iff [candidateId] beats [winningCardId] on a trick led by [leadSuit]. */
    fun beats(candidateId: Int, winningCardId: Int, leadSuit: Int): Boolean {
        val cSuit = candidateId / RANKS_PER_SUIT
        val wSuit = winningCardId / RANKS_PER_SUIT
        return when {
            cSuit == wSuit -> (candidateId % RANKS_PER_SUIT) > (winningCardId % RANKS_PER_SUIT)
            cSuit == SPADES_SUIT -> true
            wSuit == SPADES_SUIT -> false
            cSuit == leadSuit && wSuit != leadSuit -> true
            else -> false
        }
    }

    /**
     * Plays out the remainder of the current round from the supplied state arrays and returns
     * total tricks won by [focusSeat] (including tricks already won before simulation).
     *
     * Optional [forcedFirstCardId] forces [focusSeat]'s immediate play on the active turn.
     */
    @Suppress("LongParameterList")
    fun simulateRound(
        ruleSet: RuleSet,
        initialHands: LongArray,
        initialTricksWon: IntArray,
        targetCalls: IntArray,
        seatPolicies: Array<BotPolicy>,
        currentSeatStart: Int,
        trickLeadSuitStart: Int,
        trickWinCardStart: Int,
        trickWinSeatStart: Int,
        trickPlaysCountStart: Int,
        focusSeat: Int,
        forcedFirstCardId: Int,
        rng: DeterministicRng,
    ): Int {
        val n = ruleSet.playerCount
        val hands = initialHands.copyOf()
        val tricksWon = initialTricksWon.copyOf()
        var remainingAllMask = 0L
        for (p in 0 until n) remainingAllMask = remainingAllMask or hands[p]

        var seat = currentSeatStart
        var leadSuit = trickLeadSuitStart
        var winCard = trickWinCardStart
        var winSeat = trickWinSeatStart
        var playsInTrick = trickPlaysCountStart
        var forcedCard = forcedFirstCardId

        while (remainingAllMask != 0L) {
            val myHand = hands[seat]
            val legal = legalMoveMask(myHand, leadSuit, winCard, ruleSet)
            val chosenCard = if (forcedCard >= 0 && seat == focusSeat) {
                val c = forcedCard
                forcedCard = -1
                c
            } else {
                PlayoutPolicies.choosePolicyCard(
                    policy = seatPolicies[seat],
                    legalMask = legal,
                    handMask = myHand,
                    remainingAllMask = remainingAllMask,
                    leadSuit = leadSuit,
                    winCard = winCard,
                    playsInTrick = playsInTrick,
                    playerCount = n,
                    tricksWon = tricksWon[seat],
                    targetCall = targetCalls[seat],
                    overTolerance = ruleSet.overTolerance,
                    rng = rng,
                )
            }

            val bit = 1L shl chosenCard
            hands[seat] = myHand xor bit
            remainingAllMask = remainingAllMask xor bit

            if (playsInTrick == 0) {
                leadSuit = chosenCard / RANKS_PER_SUIT
                winCard = chosenCard
                winSeat = seat
            } else if (beats(chosenCard, winCard, leadSuit)) {
                winCard = chosenCard
                winSeat = seat
            }
            playsInTrick++

            if (playsInTrick == n) {
                tricksWon[winSeat]++
                seat = winSeat
                leadSuit = -1
                winCard = -1
                winSeat = -1
                playsInTrick = 0
            } else {
                seat = if (ruleSet.direction == PlayDirection.CLOCKWISE) {
                    (seat + 1) % n
                } else {
                    (seat - 1 + n) % n
                }
            }
        }
        return tricksWon[focusSeat]
    }

    /** Samples one [BotPolicy] per opponent from [profiles] using [rng]. */
    fun sampleSeatPolicies(
        playerCount: Int,
        focusSeat: Int,
        profiles: OpponentProfileStore,
        rng: DeterministicRng,
    ): Array<BotPolicy> = Array(playerCount) { seat ->
        if (seat == focusSeat) {
            BotPolicy.OPTIMAL
        } else {
            sampleSinglePolicy(profiles[seat].policyMix, rng)
        }
    }

    private fun sampleSinglePolicy(mix: Map<BotPolicy, Double>, rng: DeterministicRng): BotPolicy {
        var r = rng.nextDouble()
        for ((policy, prob) in mix) {
            r -= prob
            if (r <= 0.0) return policy
        }
        return BotPolicy.OPTIMAL
    }
}
