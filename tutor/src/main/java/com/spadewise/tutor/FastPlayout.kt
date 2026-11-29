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
                choosePolicyCard(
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

    @Suppress("LongParameterList", "CyclomaticComplexMethod")
    private fun choosePolicyCard(
        policy: BotPolicy,
        legalMask: Long,
        handMask: Long,
        remainingAllMask: Long,
        leadSuit: Int,
        winCard: Int,
        playsInTrick: Int,
        playerCount: Int,
        tricksWon: Int,
        targetCall: Int,
        overTolerance: Int,
        rng: DeterministicRng,
    ): Int {
        // Fast path: forced single legal move
        if ((legalMask and (legalMask - 1L)) == 0L) {
            return java.lang.Long.numberOfTrailingZeros(legalMask)
        }
        if (policy == BotPolicy.NOISY && rng.nextInt(4) == 0) {
            return pickRandomBit(legalMask, rng)
        }

        val othersMask = remainingAllMask and handMask.inv()
        val forcedBossSpades = countTopUnbeatableSpades(handMask, othersMask)
        val atOverCap = targetCall > 0 && tricksWon >= targetCall + overTolerance
        val trappedNearCap = targetCall > 0 && (tricksWon + forcedBossSpades) > targetCall + overTolerance
        val alreadyMade = targetCall > 0 && tricksWon >= targetCall
        val wantToDuck = atOverCap || trappedNearCap || (policy == BotPolicy.CAUTIOUS && alreadyMade)

        return if (leadSuit < 0) {
            chooseLeadCard(
                policy = policy,
                legalMask = legalMask,
                remainingAllMask = remainingAllMask,
                wantToDuck = wantToDuck,
            )
        } else {
            chooseFollowCard(
                policy = policy,
                legalMask = legalMask,
                handMask = handMask,
                remainingAllMask = remainingAllMask,
                leadSuit = leadSuit,
                winCard = winCard,
                isLastToAct = playsInTrick == playerCount - 1,
                wantToDuck = wantToDuck,
            )
        }
    }

    private fun countTopUnbeatableSpades(handMask: Long, othersMask: Long): Int {
        val mySpades = (handMask ushr SPADES_SHIFT) and SUIT_MASK
        if (mySpades == 0L) return 0
        val otherSpades = (othersMask ushr SPADES_SHIFT) and SUIT_MASK
        val highestOther = if (otherSpades == 0L) -1 else highestRankIndex(otherSpades)
        val aboveMask = if (highestOther >= RANKS_PER_SUIT - 1) {
            0L
        } else {
            mySpades and ((SUIT_MASK shl (highestOther + 1)) and SUIT_MASK)
        }
        return java.lang.Long.bitCount(aboveMask)
    }

    private fun chooseLeadCard(policy: BotPolicy, legalMask: Long, remainingAllMask: Long, wantToDuck: Boolean): Int {
        val othersMask = remainingAllMask and legalMask.inv()
        if (wantToDuck) return chooseDuckLeadCard(legalMask, othersMask)
        val sideBoss = findSafeSideBoss(policy, legalMask, othersMask)
        if (sideBoss >= 0) return sideBoss
        val spadeBoss = findBossSpadeLead(legalMask, othersMask)
        if (spadeBoss >= 0) return spadeBoss
        val probe = findShortSuitProbe(policy, legalMask)
        if (probe >= 0) return probe
        return if (policy == BotPolicy.GREEDY) {
            highestRankCard(legalMask, preferNonTrump = true)
        } else {
            lowestRankCard(legalMask, preferNonTrump = true)
        }
    }

    private fun chooseDuckLeadCard(legalMask: Long, othersMask: Long): Int {
        // When ducking on lead, shed the highest non-boss card that an opponent can beat
        // so it won't accidentally win a later trick; otherwise lead our lowest card.
        var bestLoser = -1
        var bestRank = -1
        val pool = if ((legalMask and SPADES_FULL_MASK.inv()) != 0L) {
            legalMask and SPADES_FULL_MASK.inv()
        } else {
            legalMask
        }
        var m = pool
        while (m != 0L) {
            val id = java.lang.Long.numberOfTrailingZeros(m)
            val suit = id / RANKS_PER_SUIT
            val rank = id % RANKS_PER_SUIT
            val oppSuit = (othersMask ushr (suit * RANKS_PER_SUIT)) and SUIT_MASK
            val oppTop = if (oppSuit == 0L) -1 else highestRankIndex(oppSuit)
            if (oppTop > rank && rank > bestRank) {
                bestRank = rank
                bestLoser = id
            }
            m = m and (m - 1L)
        }
        return if (bestLoser >= 0) bestLoser else lowestRankCard(legalMask, preferNonTrump = true)
    }

    private fun findSafeSideBoss(policy: BotPolicy, legalMask: Long, othersMask: Long): Int {
        val otherSpades = othersMask and SPADES_FULL_MASK
        var bestSideBoss = -1
        var bestSafety = -1
        for (s in 0 until SPADES_SUIT) {
            val shift = s * RANKS_PER_SUIT
            val mySuit = (legalMask ushr shift) and SUIT_MASK
            if (mySuit == 0L) continue
            val topMyRank = highestRankIndex(mySuit)
            val otherSuit = (othersMask ushr shift) and SUIT_MASK
            val topOtherRank = if (otherSuit == 0L) -1 else highestRankIndex(otherSuit)
            if (topMyRank <= topOtherRank) continue
            val otherCount = java.lang.Long.bitCount(otherSuit)
            if (otherSpades != 0L && otherCount < 4 && policy != BotPolicy.GREEDY) continue
            val score = if (otherSpades == 0L) {
                100 + otherCount
            } else {
                otherCount * 10 - java.lang.Long.bitCount(mySuit)
            }
            if (score > bestSafety) {
                bestSafety = score
                bestSideBoss = shift + topMyRank
            }
        }
        return bestSideBoss
    }

    private fun findBossSpadeLead(legalMask: Long, othersMask: Long): Int {
        val mySpades = legalMask and SPADES_FULL_MASK
        if (mySpades == 0L) return -1
        val otherSpades = othersMask and SPADES_FULL_MASK
        val topMySpade = highestRankIndex(mySpades ushr SPADES_SHIFT)
        val topOtherSpade = if (otherSpades == 0L) -1 else highestRankIndex(otherSpades ushr SPADES_SHIFT)
        val shouldDraw = topMySpade > topOtherSpade && (otherSpades != 0L || java.lang.Long.bitCount(mySpades) >= 2)
        return if (shouldDraw) SPADES_SHIFT + topMySpade else -1
    }

    private fun findShortSuitProbe(policy: BotPolicy, legalMask: Long): Int {
        if ((legalMask and SPADES_FULL_MASK) == 0L || policy == BotPolicy.GREEDY) return -1
        var shortestSuit = -1
        var shortestLen = 99
        for (s in 0 until SPADES_SUIT) {
            val suitBits = (legalMask ushr (s * RANKS_PER_SUIT)) and SUIT_MASK
            val cnt = java.lang.Long.bitCount(suitBits)
            if (cnt in 1 until shortestLen) {
                val lowRank = java.lang.Long.numberOfTrailingZeros(suitBits)
                // Avoid exposing an unbacked singleton King/Queen/Jack into an opponent Ace
                if (cnt == 1 && lowRank >= 9) continue
                shortestLen = cnt
                shortestSuit = s
            }
        }
        if (shortestSuit < 0) return -1
        val suitBits = (legalMask ushr (shortestSuit * RANKS_PER_SUIT)) and SUIT_MASK
        return shortestSuit * RANKS_PER_SUIT + java.lang.Long.numberOfTrailingZeros(suitBits)
    }

    @Suppress("LongParameterList")
    private fun chooseFollowCard(
        policy: BotPolicy,
        legalMask: Long,
        handMask: Long,
        remainingAllMask: Long,
        leadSuit: Int,
        winCard: Int,
        isLastToAct: Boolean,
        wantToDuck: Boolean,
    ): Int {
        val beating = beatingMask(legalMask, winCard)
        val losing = legalMask and beating.inv()

        if (wantToDuck) {
            return if (losing != 0L) {
                // Shed highest losing card so it won't accidentally win later
                highestRankCard(losing, preferNonTrump = true)
            } else {
                // Forced to win: spend lowest forced winner
                lowestRankCard(beating, preferNonTrump = true)
            }
        }

        if (beating == 0L) {
            // Cannot win: discard lowest loser (preferring non-trump weak suit)
            return discardWeakest(legalMask, handMask)
        }

        if (isLastToAct) {
            // Cheapest guaranteed win
            return lowestRankCard(beating, preferNonTrump = leadSuit != SPADES_SUIT)
        }

        // Not last to act: if we have an unbeatable boss card among beating options, play it
        val othersMask = remainingAllMask and handMask.inv()
        val beatingLead = beating and (SUIT_MASK shl (leadSuit * RANKS_PER_SUIT))
        if (beatingLead != 0L) {
            val topMyRank = highestRankIndex(beatingLead ushr (leadSuit * RANKS_PER_SUIT))
            val otherSuit = (othersMask ushr (leadSuit * RANKS_PER_SUIT)) and SUIT_MASK
            val topOtherRank = if (otherSuit == 0L) -1 else highestRankIndex(otherSuit)
            return if (topMyRank > topOtherRank || policy == BotPolicy.GREEDY) {
                leadSuit * RANKS_PER_SUIT + topMyRank
            } else {
                // Avoid wasting a mid-high honor into an unplayed Ace behind us if a cheap winner exists
                lowestRankCard(beatingLead, preferNonTrump = false)
            }
        }

        // Ruffing with spades while players remain behind
        val beatingSpades = beating and SPADES_FULL_MASK
        return if (beatingSpades != 0L) {
            if (policy == BotPolicy.GREEDY) {
                SPADES_SHIFT + highestRankIndex(beatingSpades ushr SPADES_SHIFT)
            } else {
                SPADES_SHIFT + java.lang.Long.numberOfTrailingZeros(beatingSpades ushr SPADES_SHIFT)
            }
        } else {
            lowestRankCard(beating, preferNonTrump = true)
        }
    }

    private fun discardWeakest(legalMask: Long, handMask: Long): Int {
        val nonTrump = legalMask and SPADES_FULL_MASK.inv()
        val pool = if (nonTrump != 0L) nonTrump else legalMask
        var bestCard = -1
        var bestScore = Int.MAX_VALUE
        var m = pool
        while (m != 0L) {
            val id = java.lang.Long.numberOfTrailingZeros(m)
            val suit = id / RANKS_PER_SUIT
            val rank = id % RANKS_PER_SUIT
            val suitLen = java.lang.Long.bitCount((handMask ushr (suit * RANKS_PER_SUIT)) and SUIT_MASK)
            // Prefer discarding low cards, slight preference to clear short weak suits
            val score = rank * 10 + (if (rank >= 10) 40 else 0) + (if (suitLen == 1 && rank < 9) -4 else suitLen)
            if (score < bestScore) {
                bestScore = score
                bestCard = id
            }
            m = m and (m - 1L)
        }
        return bestCard
    }

    private fun lowestRankCard(mask: Long, preferNonTrump: Boolean): Int {
        val pool = if (preferNonTrump && (mask and SPADES_FULL_MASK.inv()) != 0L) {
            mask and SPADES_FULL_MASK.inv()
        } else {
            mask
        }
        var bestId = -1
        var bestRank = 99
        var m = pool
        while (m != 0L) {
            val id = java.lang.Long.numberOfTrailingZeros(m)
            val rank = id % RANKS_PER_SUIT
            if (rank < bestRank) {
                bestRank = rank
                bestId = id
            }
            m = m and (m - 1L)
        }
        return bestId
    }

    private fun highestRankCard(mask: Long, preferNonTrump: Boolean): Int {
        val pool = if (preferNonTrump && (mask and SPADES_FULL_MASK.inv()) != 0L) {
            mask and SPADES_FULL_MASK.inv()
        } else {
            mask
        }
        var bestId = -1
        var bestRank = -1
        var m = pool
        while (m != 0L) {
            val id = java.lang.Long.numberOfTrailingZeros(m)
            val rank = id % RANKS_PER_SUIT
            if (rank > bestRank) {
                bestRank = rank
                bestId = id
            }
            m = m and (m - 1L)
        }
        return bestId
    }

    private fun highestRankIndex(suitBits: Long): Int = 63 - java.lang.Long.numberOfLeadingZeros(suitBits)

    private fun pickRandomBit(mask: Long, rng: DeterministicRng): Int {
        val count = java.lang.Long.bitCount(mask)
        var skip = rng.nextInt(count)
        var m = mask
        while (skip > 0) {
            m = m and (m - 1L)
            skip--
        }
        return java.lang.Long.numberOfTrailingZeros(m)
    }
}
