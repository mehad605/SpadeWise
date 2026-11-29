package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import kotlin.math.exp

/**
 * A single complete deal consistent with [BeliefState], encoded as 52-bit hand bitmasks.
 */
data class SampledWorld(val handMasks: LongArray, val removedMask: Long, val weight: Double) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SampledWorld) return false
        return handMasks.contentEquals(other.handMasks) &&
            removedMask == other.removedMask &&
            weight == other.weight
    }

    override fun hashCode(): Int {
        var result = handMasks.contentHashCode()
        result = 31 * result + removedMask.hashCode()
        result = 31 * result + weight.hashCode()
        return result
    }
}

/**
 * Constraint-aware consistent deal sampler supporting voids, rank caps, hidden removed cards,
 * and bid-implied hand strength importance weighting.
 */
object BeliefSampler {
    private const val MAX_RETRIES_PER_WORLD: Int = 24
    private const val HIDDEN_SLOT_SEAT: Int = -1

    /**
     * Draws up to [count] consistent worlds matching every hard constraint in [belief],
     * weighted by announced bids and [profiles].
     */
    fun sampleWorlds(
        belief: BeliefState,
        profiles: OpponentProfileStore,
        count: Int,
        rng: DeterministicRng,
    ): List<SampledWorld> {
        val n = belief.view.ruleSet.playerCount
        if (belief.unseenCards.isEmpty()) {
            val masks = LongArray(n)
            masks[belief.view.viewerIndex] = belief.viewerHandMask
            return listOf(SampledWorld(masks, belief.exposedRemovedMask, 1.0))
        }

        val worlds = ArrayList<SampledWorld>(count)
        repeat(count) {
            sampleSingleWorld(belief, profiles, rng)?.let { worlds += it }
        }
        if (worlds.isEmpty()) {
            worlds += sampleFallbackWorld(belief, rng)
        }
        return worlds
    }

    private fun sampleSingleWorld(
        belief: BeliefState,
        profiles: OpponentProfileStore,
        rng: DeterministicRng,
    ): SampledWorld? {
        val eligibleByCard = buildEligibleSeats(belief)
        val order = IntArray(belief.unseenCards.size) { it }
        repeat(MAX_RETRIES_PER_WORLD) {
            shuffleBucketsByConstraint(order, eligibleByCard, rng)
            val assigned = tryAssignAllCards(belief, order, eligibleByCard, rng)
            if (assigned != null) {
                val (masks, removedMask) = assigned
                return SampledWorld(masks, removedMask, computeWorldWeight(belief, profiles, masks))
            }
        }
        return null
    }

    private fun buildEligibleSeats(belief: BeliefState): Array<IntArray> {
        val n = belief.view.ruleSet.playerCount
        val viewer = belief.view.viewerIndex
        val unseen = belief.unseenCards
        return Array(unseen.size) { idx ->
            val card = unseen[idx]
            val seats = IntArray(n + 1)
            var size = 0
            for (p in 0 until n) {
                if (p != viewer && belief.canPlayerHold(p, card)) {
                    seats[size++] = p
                }
            }
            if (belief.hiddenRemovedCount > 0) {
                seats[size++] = HIDDEN_SLOT_SEAT
            }
            seats.copyOf(size)
        }
    }

    private fun tryAssignAllCards(
        belief: BeliefState,
        order: IntArray,
        eligibleByCard: Array<IntArray>,
        rng: DeterministicRng,
    ): Pair<LongArray, Long>? {
        val n = belief.view.ruleSet.playerCount
        val viewer = belief.view.viewerIndex
        val unseen = belief.unseenCards
        val remainingSlots = IntArray(n) { p -> if (p == viewer) 0 else belief.handSizes[p] }
        var hiddenSlotsLeft = belief.hiddenRemovedCount
        val masks = LongArray(n)
        masks[viewer] = belief.viewerHandMask
        var removedMask = belief.exposedRemovedMask

        for (cardIdx in order) {
            val eligible = eligibleByCard[cardIdx]
            val chosen = pickWeightedSeat(eligible, remainingSlots, hiddenSlotsLeft, rng) ?: return null
            val bit = 1L shl unseen[cardIdx].id
            if (chosen == HIDDEN_SLOT_SEAT) {
                removedMask = removedMask or bit
                hiddenSlotsLeft--
            } else {
                masks[chosen] = masks[chosen] or bit
                remainingSlots[chosen]--
            }
        }
        return masks to removedMask
    }

    private fun pickWeightedSeat(
        eligible: IntArray,
        remainingSlots: IntArray,
        hiddenSlotsLeft: Int,
        rng: DeterministicRng,
    ): Int? {
        var totalWeight = 0
        for (seat in eligible) {
            totalWeight += if (seat == HIDDEN_SLOT_SEAT) hiddenSlotsLeft else remainingSlots[seat]
        }
        if (totalWeight <= 0) return null
        var pick = rng.nextInt(totalWeight)
        for (seat in eligible) {
            val cap = if (seat == HIDDEN_SLOT_SEAT) hiddenSlotsLeft else remainingSlots[seat]
            if (cap <= 0) continue
            if (pick < cap) return seat
            pick -= cap
        }
        return eligible.first()
    }

    private fun shuffleBucketsByConstraint(order: IntArray, eligibleByCard: Array<IntArray>, rng: DeterministicRng) {
        for (i in order.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = order[i]
            order[i] = order[j]
            order[j] = tmp
        }
        for (i in 1 until order.size) {
            val key = order[i]
            val keyLen = eligibleByCard[key].size
            var j = i - 1
            while (j >= 0 && eligibleByCard[order[j]].size > keyLen) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = key
        }
    }

    private fun sampleFallbackWorld(belief: BeliefState, rng: DeterministicRng): SampledWorld {
        val n = belief.view.ruleSet.playerCount
        val viewer = belief.view.viewerIndex
        val shuffled = rng.shuffled(belief.unseenCards)
        val masks = LongArray(n)
        masks[viewer] = belief.viewerHandMask
        var cursor = 0
        for (p in 0 until n) {
            if (p == viewer) continue
            repeat(belief.handSizes[p]) {
                if (cursor < shuffled.size) {
                    masks[p] = masks[p] or (1L shl shuffled[cursor++].id)
                }
            }
        }
        var removedMask = belief.exposedRemovedMask
        while (cursor < shuffled.size) {
            removedMask = removedMask or (1L shl shuffled[cursor++].id)
        }
        return SampledWorld(masks, removedMask, 1.0)
    }

    private fun computeWorldWeight(belief: BeliefState, profiles: OpponentProfileStore, masks: LongArray): Double {
        val view = belief.view
        var logWeight = 0.0
        for (p in 0 until view.ruleSet.playerCount) {
            if (p == view.viewerIndex) continue
            val announcedCall = view.calls[p] ?: continue
            val handSize = belief.handSizes[p]
            if (handSize <= 0) continue
            val estRemainingTricks = estimateHandStrengthTricks(masks[p], view.ruleSet.playerCount)
            val targetRemaining = (announcedCall - view.tricksWon[p] - profiles[p].meanBidBias * 0.4)
                .coerceIn(0.0, handSize.toDouble())
            val diff = estRemainingTricks - targetRemaining
            logWeight -= 0.14 * diff * diff
        }
        return exp(logWeight.coerceIn(-4.0, 0.0))
    }

    /** Fast analytical trick-strength estimate for a 52-bit hand mask. */
    fun estimateHandStrengthTricks(handMask: Long, playerCount: Int): Double {
        val scale = 4.0 / playerCount.toDouble()
        val spades = (handMask ushr (Suit.SPADES.ordinal * Card.RANKS_PER_SUIT)) and 0x1FFFL
        val spadeCount = java.lang.Long.bitCount(spades)
        val trumpScore = estimateTrumpTricks(spades, spadeCount)
        val sideScore = estimateSideSuitTricks(handMask, spadeCount)
        return ((trumpScore + sideScore) * scale).coerceAtLeast(0.0)
    }

    private fun estimateTrumpTricks(spades: Long, spadeCount: Int): Double {
        var score = 0.0
        if (hasRank(spades, Rank.ACE)) score += 0.96
        if (hasRank(spades, Rank.KING)) score += if (spadeCount >= 2) 0.85 else 0.55
        if (hasRank(spades, Rank.QUEEN)) score += if (spadeCount >= 3) 0.65 else 0.30
        if (hasRank(spades, Rank.JACK)) score += if (spadeCount >= 4) 0.42 else 0.15
        if (spadeCount >= 4) score += (spadeCount - 3) * 0.45
        return score
    }

    private fun estimateSideSuitTricks(handMask: Long, spadeCount: Int): Double {
        var score = 0.0
        var voids = 0
        var singletons = 0
        for (suit in Suit.entries) {
            if (suit.isTrump) continue
            val bits = (handMask ushr (suit.ordinal * Card.RANKS_PER_SUIT)) and 0x1FFFL
            val cnt = java.lang.Long.bitCount(bits)
            if (cnt == 0) voids++
            if (cnt == 1) singletons++
            if (hasRank(bits, Rank.ACE)) score += if (cnt <= 4) 0.82 else 0.68
            if (hasRank(bits, Rank.KING)) {
                score += if (cnt in 2..4) {
                    0.52
                } else if (cnt == 1) {
                    0.20
                } else {
                    0.35
                }
            }
            if (hasRank(bits, Rank.QUEEN) && cnt in 3..5) score += 0.22
        }
        val ruffTrumps = (spadeCount - 1).coerceAtLeast(0)
        score += (voids * 0.55 + singletons * 0.22).coerceAtMost(ruffTrumps * 0.70)
        return score
    }

    private fun hasRank(suitBits: Long, rank: Rank): Boolean = (suitBits and (1L shl rank.ordinal)) != 0L
}
