package com.spadewise.tutor

import com.spadewise.engine.DeterministicRng

/**
 * Bitmask card-play policy heuristics used inside [FastPlayout.simulateRound].
 */
internal object PlayoutPolicies {
    private const val SUIT_MASK: Long = 0x1FFFL
    private const val SPADES_SUIT: Int = 3
    private const val SPADES_SHIFT: Int = 39
    private const val SPADES_FULL_MASK: Long = SUIT_MASK shl SPADES_SHIFT
    private const val RANKS_PER_SUIT: Int = 13

    @Suppress("LongParameterList", "CyclomaticComplexMethod")
    fun choosePolicyCard(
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
        if ((legalMask and (legalMask - 1L)) == 0L) {
            return legalMask.countTrailingZeroBits()
        }
        if (policy == BotPolicy.NOISY && rng.nextInt(4) == 0) {
            return pickRandomBit(legalMask, rng)
        }

        val othersMask = remainingAllMask and handMask.inv()
        val forcedWinners = countForcedTopWinners(handMask, othersMask)
        val atOverCap = targetCall > 0 && tricksWon >= targetCall + overTolerance
        val trappedNearCap = targetCall > 0 && (tricksWon + forcedWinners) > targetCall + overTolerance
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

    private fun countForcedTopWinners(handMask: Long, othersMask: Long): Int {
        val mySpades = (handMask ushr SPADES_SHIFT) and SUIT_MASK
        val otherSpades = (othersMask ushr SPADES_SHIFT) and SUIT_MASK
        var count = 0
        if (mySpades != 0L) {
            val highestOther = if (otherSpades == 0L) -1 else highestRankIndex(otherSpades)
            val aboveMask = if (highestOther >= RANKS_PER_SUIT - 1) {
                0L
            } else {
                mySpades and ((SUIT_MASK shl (highestOther + 1)) and SUIT_MASK)
            }
            count += aboveMask.countOneBits()
        }
        if (otherSpades == 0L) {
            for (s in 0 until SPADES_SUIT) {
                val shift = s * RANKS_PER_SUIT
                val mySuit = (handMask ushr shift) and SUIT_MASK
                if (mySuit == 0L) continue
                val otherSuit = (othersMask ushr shift) and SUIT_MASK
                val highestOther = if (otherSuit == 0L) -1 else highestRankIndex(otherSuit)
                if (highestOther < RANKS_PER_SUIT - 1) {
                    val above = mySuit and ((SUIT_MASK shl (highestOther + 1)) and SUIT_MASK)
                    count += above.countOneBits()
                }
            }
        }
        return count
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
        var bestLoser = -1
        var bestRank = -1
        val pool = if ((legalMask and SPADES_FULL_MASK.inv()) != 0L) {
            legalMask and SPADES_FULL_MASK.inv()
        } else {
            legalMask
        }
        var m = pool
        while (m != 0L) {
            val id = m.countTrailingZeroBits()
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
            val otherCount = otherSuit.countOneBits()
            if (otherSpades != 0L && otherCount < 4 && policy != BotPolicy.GREEDY) continue
            val score = if (otherSpades == 0L) {
                100 + otherCount
            } else {
                otherCount * 10 - mySuit.countOneBits()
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
        val shouldDraw = topMySpade > topOtherSpade && (otherSpades != 0L || mySpades.countOneBits() >= 2)
        return if (shouldDraw) SPADES_SHIFT + topMySpade else -1
    }

    private fun findShortSuitProbe(policy: BotPolicy, legalMask: Long): Int {
        if ((legalMask and SPADES_FULL_MASK) == 0L || policy == BotPolicy.GREEDY) return -1
        var bestSuit = -1
        var bestPriority = Int.MAX_VALUE
        for (s in 0 until SPADES_SUIT) {
            val suitBits = (legalMask ushr (s * RANKS_PER_SUIT)) and SUIT_MASK
            val cnt = suitBits.countOneBits()
            if (cnt == 0) continue
            val lowRank = suitBits.countTrailingZeroBits()
            if (cnt == 1 && lowRank >= 9) continue
            val hasGuardedKing = cnt == 2 && (suitBits and (1L shl 11)) != 0L
            val hasGuardedQueen = cnt == 2 && (suitBits and (1L shl 10)) != 0L
            val priority = cnt * 10 + (
                if (hasGuardedKing) {
                    25
                } else if (hasGuardedQueen) {
                    12
                } else {
                    0
                }
                ) + lowRank
            if (priority < bestPriority) {
                bestPriority = priority
                bestSuit = s
            }
        }
        if (bestSuit < 0) return -1
        val suitBits = (legalMask ushr (bestSuit * RANKS_PER_SUIT)) and SUIT_MASK
        return bestSuit * RANKS_PER_SUIT + suitBits.countTrailingZeroBits()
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
        val beating = FastPlayout.beatingMask(legalMask, winCard)
        val losing = legalMask and beating.inv()

        if (wantToDuck) {
            return if (losing != 0L) {
                highestRankCard(losing, preferNonTrump = true)
            } else {
                lowestRankCard(beating, preferNonTrump = true)
            }
        }
        if (beating == 0L) return discardWeakest(legalMask, handMask)
        if (isLastToAct) return lowestRankCard(beating, preferNonTrump = leadSuit != SPADES_SUIT)

        val othersMask = remainingAllMask and handMask.inv()
        val beatingLead = beating and (SUIT_MASK shl (leadSuit * RANKS_PER_SUIT))
        if (beatingLead != 0L) {
            return chooseLeadSuitBeat(policy, beatingLead, losing, othersMask, leadSuit)
        }

        val beatingSpades = beating and SPADES_FULL_MASK
        return if (beatingSpades != 0L) {
            if (policy == BotPolicy.GREEDY) {
                SPADES_SHIFT + highestRankIndex(beatingSpades ushr SPADES_SHIFT)
            } else {
                SPADES_SHIFT + (beatingSpades ushr SPADES_SHIFT).countTrailingZeroBits()
            }
        } else {
            lowestRankCard(beating, preferNonTrump = true)
        }
    }

    private fun chooseLeadSuitBeat(
        policy: BotPolicy,
        beatingLead: Long,
        losing: Long,
        othersMask: Long,
        leadSuit: Int,
    ): Int {
        val topMyRank = highestRankIndex(beatingLead ushr (leadSuit * RANKS_PER_SUIT))
        val otherSuit = (othersMask ushr (leadSuit * RANKS_PER_SUIT)) and SUIT_MASK
        val topOtherRank = if (otherSuit == 0L) -1 else highestRankIndex(otherSuit)
        if (topMyRank > topOtherRank || policy == BotPolicy.GREEDY) {
            return leadSuit * RANKS_PER_SUIT + topMyRank
        }
        val lowBeat = lowestRankCard(beatingLead, preferNonTrump = false)
        val lowBeatRank = lowBeat % RANKS_PER_SUIT
        val otherSpades = othersMask and SPADES_FULL_MASK
        val vulnerableHonor = lowBeatRank >= 10 && (topOtherRank > lowBeatRank || otherSpades != 0L)
        return if (losing != 0L && vulnerableHonor) {
            lowestRankCard(losing, preferNonTrump = true)
        } else {
            lowBeat
        }
    }

    private fun discardWeakest(legalMask: Long, handMask: Long): Int {
        val nonTrump = legalMask and SPADES_FULL_MASK.inv()
        val pool = if (nonTrump != 0L) nonTrump else legalMask
        val hasSpades = (handMask and SPADES_FULL_MASK) != 0L
        var bestCard = -1
        var bestScore = Int.MAX_VALUE
        var m = pool
        while (m != 0L) {
            val id = m.countTrailingZeroBits()
            val suit = id / RANKS_PER_SUIT
            val rank = id % RANKS_PER_SUIT
            val suitBits = (handMask ushr (suit * RANKS_PER_SUIT)) and SUIT_MASK
            val suitLen = suitBits.countOneBits()
            val isSide = suit != SPADES_SUIT
            val guardPenalty = when {
                isSide && suitLen == 2 && rank < 11 && (suitBits and (1L shl 11)) != 0L -> 32
                isSide && suitLen == 3 && rank < 10 && (suitBits and (1L shl 10)) != 0L -> 14
                else -> 0
            }
            val createsRuffVoid = isSide && suitLen == 1 && rank < 9
            val voidBonus = if (createsRuffVoid && hasSpades) -16 else suitLen
            val score = rank * 10 + (if (rank >= 10) 40 else 0) + guardPenalty + voidBonus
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
            val id = m.countTrailingZeroBits()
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
            val id = m.countTrailingZeroBits()
            val rank = id % RANKS_PER_SUIT
            if (rank > bestRank) {
                bestRank = rank
                bestId = id
            }
            m = m and (m - 1L)
        }
        return bestId
    }

    private fun highestRankIndex(suitBits: Long): Int = 63 - suitBits.countLeadingZeroBits()

    private fun pickRandomBit(mask: Long, rng: DeterministicRng): Int {
        val count = mask.countOneBits()
        var skip = rng.nextInt(count)
        var m = mask
        while (skip > 0) {
            m = m and (m - 1L)
            skip--
        }
        return m.countTrailingZeroBits()
    }
}
