package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.GameEngine
import com.spadewise.engine.PlayedCard
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.Rank
import com.spadewise.engine.RuleSet
import com.spadewise.engine.Suit
import com.spadewise.engine.Trick

/**
 * Per-opponent suit void inference derived from public play history and combinatorial odds.
 */
data class VoidInference(
    val playerIndex: Int,
    val suit: Suit,
    val isProven: Boolean,
    val probability: Double,
    val reason: String,
)

/**
 * Exact combinatorial and belief-adjusted suit-length odds for a single [suit].
 */
data class SuitOdds(
    val suit: Suit,
    val heldCount: Int,
    val playedCount: Int,
    val removedKnownCount: Int,
    val unseenRemainingCount: Int,
    val activeOpponentCount: Int,
    val knownVoidOpponentIndices: List<Int>,
    val probSomeoneVoid: Double,
    val probOpponentCanTrumpLead: Double,
)

/**
 * Inferred belief state constructed strictly from [PublicGameView] (zero access to private hands).
 */
class BeliefState private constructor(
    val view: PublicGameView,
    val viewerHandMask: Long,
    val playedMask: Long,
    val exposedRemovedMask: Long,
    val unseenMask: Long,
    val unseenCards: List<Card>,
    val handSizes: IntArray,
    val hiddenRemovedCount: Int,
    val knownVoid: Array<BooleanArray>,
    val maxRankInSuit: Array<IntArray>,
) {
    /** Number of unseen cards remaining in [suit]. */
    fun unseenCountInSuit(suit: Suit): Int = java.lang.Long.bitCount(unseenMask and suitMask(suit))

    /** Returns true if [playerIndex] is proven void in [suit] (or holds zero cards). */
    fun isProvenVoid(playerIndex: Int, suit: Suit): Boolean =
        knownVoid[playerIndex][suit.ordinal] || handSizes[playerIndex] == 0

    /** Returns true if [playerIndex] could legally hold [card] given all observed constraints. */
    fun canPlayerHold(playerIndex: Int, card: Card): Boolean {
        if (playerIndex == view.viewerIndex) return (viewerHandMask and (1L shl card.id)) != 0L
        if (handSizes[playerIndex] <= 0) return false
        if ((unseenMask and (1L shl card.id)) == 0L) return false
        if (knownVoid[playerIndex][card.suit.ordinal]) return false
        return card.rank.strength <= maxRankInSuit[playerIndex][card.suit.ordinal]
    }

    /** Highest unseen rank strength in [suit], or `0` if none remain unseen. */
    fun highestUnseenRankInSuit(suit: Suit): Int {
        val masked = unseenMask and suitMask(suit)
        if (masked == 0L) return 0
        val topBit = 63 - java.lang.Long.numberOfLeadingZeros(masked)
        val rankOrdinal = topBit - suit.ordinal * Card.RANKS_PER_SUIT
        return Rank.entries[rankOrdinal].strength
    }

    /** Lists all proven voids for opponents (excluding empty hands at round end). */
    fun provenOpponentVoids(): List<VoidInference> = buildList {
        for (p in 0 until view.ruleSet.playerCount) {
            if (p == view.viewerIndex || handSizes[p] <= 0) continue
            for (suit in Suit.entries) {
                if (knownVoid[p][suit.ordinal]) {
                    add(
                        VoidInference(
                            playerIndex = p,
                            suit = suit,
                            isProven = true,
                            probability = 1.0,
                            reason = "Failed to follow ${suit.displayName}",
                        ),
                    )
                }
            }
        }
    }

    companion object {
        /** Bitmask covering all 13 cards of [suit]. */
        fun suitMask(suit: Suit): Long = 0x1FFFL shl (suit.ordinal * Card.RANKS_PER_SUIT)

        /** Bitmask covering all 52 cards of a standard deck. */
        const val FULL_DECK_MASK: Long = (1L shl Card.DECK_SIZE) - 1L

        /** Builds a [BeliefState] strictly from public observations in [view]. */
        fun fromPublicView(view: PublicGameView): BeliefState {
            val n = view.ruleSet.playerCount
            val handMask = cardsToMask(view.viewerHand)
            val playedMask = collectPlayedMask(view)
            val exposedRemovedMask = cardsToMask(view.exposedRemovedCards)
            val unseenMask = FULL_DECK_MASK and (handMask or playedMask or exposedRemovedMask).inv()
            val unseenCards = maskToCards(unseenMask)

            val knownVoid = Array(n) { BooleanArray(Suit.entries.size) }
            val maxRank = Array(n) { IntArray(Suit.entries.size) { Rank.ACE.strength } }

            markViewerVoids(view.viewerIndex, handMask, knownVoid, maxRank)
            applyTrickObservations(view.completedTricks + view.currentTrick, view.ruleSet, knownVoid, maxRank)
            markExhaustedSuits(n, view.viewerIndex, unseenMask, knownVoid, maxRank)

            val hiddenRemoved = if (view.ruleSet.exposeRemovedCards) 0 else view.removedCardCount
            return BeliefState(
                view = view,
                viewerHandMask = handMask,
                playedMask = playedMask,
                exposedRemovedMask = exposedRemovedMask,
                unseenMask = unseenMask,
                unseenCards = unseenCards,
                handSizes = view.handSizes.toIntArray(),
                hiddenRemovedCount = hiddenRemoved,
                knownVoid = knownVoid,
                maxRankInSuit = maxRank,
            )
        }

        private fun cardsToMask(cards: List<Card>): Long {
            var mask = 0L
            cards.forEach { mask = mask or (1L shl it.id) }
            return mask
        }

        private fun collectPlayedMask(view: PublicGameView): Long {
            var mask = 0L
            view.completedTricks.forEach { t -> t.plays.forEach { mask = mask or (1L shl it.card.id) } }
            view.currentTrick.plays.forEach { mask = mask or (1L shl it.card.id) }
            return mask
        }

        private fun maskToCards(mask: Long): List<Card> = buildList {
            var m = mask
            while (m != 0L) {
                val bit = java.lang.Long.numberOfTrailingZeros(m)
                add(Card.fromId(bit))
                m = m and (m - 1L)
            }
        }

        private fun markViewerVoids(
            viewer: Int,
            handMask: Long,
            knownVoid: Array<BooleanArray>,
            maxRank: Array<IntArray>,
        ) {
            for (suit in Suit.entries) {
                if ((handMask and suitMask(suit)) == 0L) {
                    knownVoid[viewer][suit.ordinal] = true
                    maxRank[viewer][suit.ordinal] = 0
                }
            }
        }

        private fun applyTrickObservations(
            tricks: List<Trick>,
            ruleSet: RuleSet,
            knownVoid: Array<BooleanArray>,
            maxRank: Array<IntArray>,
        ) {
            for (trick in tricks) {
                val plays = trick.plays
                if (plays.isEmpty()) continue
                val leadSuit = plays.first().card.suit
                var currentWinning = plays.first().card
                for (idx in 1 until plays.size) {
                    val play = plays[idx]
                    observeSinglePlay(play, leadSuit, currentWinning, ruleSet, knownVoid, maxRank)
                    if (GameEngine.beatsCard(play.card, currentWinning, leadSuit)) {
                        currentWinning = play.card
                    }
                }
            }
        }

        @Suppress("LongParameterList")
        private fun observeSinglePlay(
            play: PlayedCard,
            leadSuit: Suit,
            currentWinning: Card,
            ruleSet: RuleSet,
            knownVoid: Array<BooleanArray>,
            maxRank: Array<IntArray>,
        ) {
            val seat = play.playerIndex
            val card = play.card
            if (card.suit != leadSuit) {
                observeOffSuitPlay(seat, card, leadSuit, currentWinning, ruleSet, knownVoid, maxRank)
            } else if (failedToBeatInLeadSuit(card, leadSuit, currentWinning, ruleSet)) {
                capRank(maxRank, seat, leadSuit, currentWinning.rank.strength - 1)
            }
        }

        @Suppress("LongParameterList")
        private fun observeOffSuitPlay(
            seat: Int,
            card: Card,
            leadSuit: Suit,
            currentWinning: Card,
            ruleSet: RuleSet,
            knownVoid: Array<BooleanArray>,
            maxRank: Array<IntArray>,
        ) {
            if (ruleSet.mustFollowSuit) {
                knownVoid[seat][leadSuit.ordinal] = true
                maxRank[seat][leadSuit.ordinal] = 0
            }
            val failedRequiredTrump = !card.suit.isTrump && ruleSet.mustTrumpWhenVoid && ruleSet.mustFollowSuit
            if (failedRequiredTrump) {
                knownVoid[seat][Suit.SPADES.ordinal] = true
                maxRank[seat][Suit.SPADES.ordinal] = 0
            }
            val failedOvertrump = card.suit.isTrump &&
                currentWinning.suit.isTrump &&
                ruleSet.mustBeatCurrentWinner &&
                card.rank.strength < currentWinning.rank.strength
            if (failedOvertrump) {
                capRank(maxRank, seat, Suit.SPADES, currentWinning.rank.strength - 1)
            }
        }

        private fun failedToBeatInLeadSuit(
            card: Card,
            leadSuit: Suit,
            currentWinning: Card,
            ruleSet: RuleSet,
        ): Boolean = ruleSet.mustBeatCurrentWinner &&
            currentWinning.suit == leadSuit &&
            card.rank.strength < currentWinning.rank.strength

        private fun capRank(maxRank: Array<IntArray>, seat: Int, suit: Suit, cap: Int) {
            if (cap < maxRank[seat][suit.ordinal]) {
                maxRank[seat][suit.ordinal] = cap
            }
        }

        private fun markExhaustedSuits(
            n: Int,
            viewer: Int,
            unseenMask: Long,
            knownVoid: Array<BooleanArray>,
            maxRank: Array<IntArray>,
        ) {
            for (suit in Suit.entries) {
                if ((unseenMask and suitMask(suit)) == 0L) {
                    for (p in 0 until n) {
                        if (p != viewer) {
                            knownVoid[p][suit.ordinal] = true
                            maxRank[p][suit.ordinal] = 0
                        }
                    }
                }
            }
        }
    }
}
