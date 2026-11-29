package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit

/**
 * Certainty classification for tutor claims.
 *
 * [GUARANTEED] is emitted ONLY when proven mathematically across every consistent deal and
 * adversarial opponent policy (Gate G3: 0 false guaranteed claims).
 */
enum class ClaimCertainty {
    GUARANTEED,
    PROBABLE,
}

/**
 * Sound guaranteed-trick proof result for the viewer's current hand and trick context.
 */
data class GuaranteedTricksProof(val guaranteedTricks: Int, val guaranteedCards: List<Card>, val reasoning: String)

/**
 * Sound claims verifier ensuring zero false "guaranteed" claims across all rules and deals.
 */
object ClaimsEngine {

    /**
     * Returns `true` ONLY if playing [card] in the current trick is 100% guaranteed to win the
     * current trick across ALL deals consistent with [belief] and ALL legal opponent actions.
     *
     * Note: a non-Spade Ace (e.g., A♥) returns `false` whenever any seat still to act in the
     * trick could be void in Hearts and hold a Spade.
     */
    fun isCardGuaranteedToWinCurrentTrick(belief: BeliefState, card: Card): Boolean {
        val view = belief.view
        if (view.phase != GamePhase.PLAYING || view.currentPlayerIndex != view.viewerIndex) {
            return false
        }
        val plays = view.currentTrick.plays
        val leadSuit = plays.firstOrNull()?.card?.suit ?: card.suit
        if (plays.isNotEmpty()) {
            val tableWinner = GameEngine.determineTrickWinner(plays).card
            if (!GameEngine.beatsCard(card, tableWinner, leadSuit)) {
                return false
            }
        }

        val remainingSeats = seatsStillToActAfterViewer(belief)
        if (remainingSeats.isEmpty()) {
            return true
        }

        val unseenHigherSameSuit = countUnseenHigherInSuit(belief, card.suit, card.rank)
        val unseenSpades = belief.unseenCountInSuit(Suit.SPADES)

        for (seat in remainingSeats) {
            if (belief.handSizes[seat] <= 0) continue

            // Check if seat can beat via a higher card of card.suit
            if (unseenHigherSameSuit > 0 &&
                !belief.isProvenVoid(seat, card.suit) &&
                belief.maxRankInSuit[seat][card.suit.ordinal] > card.rank.strength
            ) {
                return false
            }

            // If our card is NOT a Spade, check if seat could trump with any Spade
            if (!card.suit.isTrump && unseenSpades > 0 && !belief.isProvenVoid(seat, Suit.SPADES)) {
                val mustFollow = view.ruleSet.mustFollowSuit
                val forcedToHoldLead = mustFollow && isSeatPigeonholeForcedToHoldSuit(belief, seat, leadSuit)
                if (!forcedToHoldLead) {
                    return false
                }
            }
        }
        return true
    }

    /**
     * Computes a mathematically sound lower bound on guaranteed additional tricks from [belief].
     *
     * Every counted trick holds across EVERY consistent deal and EVERY adversarial opponent play.
     */
    fun computeGuaranteedTricks(belief: BeliefState): GuaranteedTricksProof {
        val view = belief.view
        val viewerHand = view.viewerHand
        if (viewerHand.isEmpty()) {
            return GuaranteedTricksProof(0, emptyList(), "No cards remaining in hand.")
        }

        // 1. Top contiguous unbeatable Spades (no unseen Spade strictly higher than any of them).
        val topSpades = topContiguousUnbeatableCardsInSuit(belief, Suit.SPADES)
        val guaranteedSet = linkedSetOf<Card>()
        guaranteedSet.addAll(topSpades)

        // 2. If zero unseen Spades remain and it is our turn to lead a fresh trick,
        //    we can cash all top contiguous unbeatable cards in every side suit while holding lead.
        val unseenSpades = belief.unseenCountInSuit(Suit.SPADES)
        val isViewerLeadingFreshTrick =
            view.phase == GamePhase.PLAYING &&
                view.currentPlayerIndex == view.viewerIndex &&
                view.currentTrick.plays.isEmpty()

        if (unseenSpades == 0 && isViewerLeadingFreshTrick) {
            for (suit in Suit.entries) {
                if (suit.isTrump) continue
                guaranteedSet.addAll(topContiguousUnbeatableCardsInSuit(belief, suit))
            }
        } else if (view.phase == GamePhase.PLAYING && view.currentPlayerIndex == view.viewerIndex) {
            // 3. Check if a non-top-spade legal move guarantees winning the CURRENT trick right now.
            val legal = GameEngine.legalMovesForHand(viewerHand, view.currentTrick, view.ruleSet)
            val extraCurrentTrickWinner = legal.firstOrNull { candidate ->
                candidate !in guaranteedSet && isCardGuaranteedToWinCurrentTrick(belief, candidate)
            }
            if (extraCurrentTrickWinner != null) {
                guaranteedSet.add(extraCurrentTrickWinner)
            }
        }

        val guaranteedList = guaranteedSet.toList()
        val reason = when {
            guaranteedList.isEmpty() ->
                "0 tricks are mathematically guaranteed (unseen higher trumps or ruff threats exist)."
            topSpades.size == guaranteedList.size ->
                "${guaranteedList.size} trick(s) proven via unbeatable top trump(s): " +
                    guaranteedList.joinToString(", ") { it.shortLabel }
            else ->
                "${guaranteedList.size} trick(s) proven across all consistent deals: " +
                    guaranteedList.joinToString(", ") { it.shortLabel }
        }
        return GuaranteedTricksProof(
            guaranteedTricks = guaranteedList.size,
            guaranteedCards = guaranteedList,
            reasoning = reason,
        )
    }

    /**
     * Lists viewer's top contiguous cards in [suit] that sit above ALL unseen cards of [suit].
     */
    fun topContiguousUnbeatableCardsInSuit(belief: BeliefState, suit: Suit): List<Card> {
        val myMask = belief.viewerHandMask
        val unseenMask = belief.unseenMask
        val shift = suit.ordinal * Card.RANKS_PER_SUIT
        val result = mutableListOf<Card>()
        for (r in (Rank.entries.size - 1) downTo 0) {
            val bit = 1L shl (shift + r)
            if ((unseenMask and bit) != 0L) {
                // First unseen card encountered stops the unbeatable contiguous chain
                break
            }
            if ((myMask and bit) != 0L) {
                result += Card.fromId(shift + r)
            }
        }
        return result
    }

    /**
     * Returns true iff [seat] MUST hold at least one card of [suit] by the Pigeonhole Principle
     * (all unseen cards outside [suit] that [seat] is allowed to hold are fewer than `handSizes[seat]`).
     */
    fun isSeatPigeonholeForcedToHoldSuit(belief: BeliefState, seat: Int, suit: Suit): Boolean {
        if (belief.isProvenVoid(seat, suit)) return false
        val need = belief.handSizes[seat]
        if (need <= 0) return false
        var maxNonSuit = 0
        for (card in belief.unseenCards) {
            if (card.suit != suit && belief.canPlayerHold(seat, card)) {
                maxNonSuit++
            }
        }
        return maxNonSuit < need
    }

    private fun countUnseenHigherInSuit(belief: BeliefState, suit: Suit, rank: Rank): Int {
        val shift = suit.ordinal * Card.RANKS_PER_SUIT
        val unseenSuit = (belief.unseenMask ushr shift) and 0x1FFFL
        if (rank.ordinal >= Card.RANKS_PER_SUIT - 1) return 0
        val aboveMask = (0x1FFFL shl (rank.ordinal + 1)) and 0x1FFFL
        return java.lang.Long.bitCount(unseenSuit and aboveMask)
    }

    private fun seatsStillToActAfterViewer(belief: BeliefState): List<Int> {
        val view = belief.view
        val n = view.ruleSet.playerCount
        val playedCount = view.currentTrick.plays.size
        val remainingCount = (n - 1 - playedCount).coerceAtLeast(0)
        if (remainingCount == 0) return emptyList()
        val seats = ArrayList<Int>(remainingCount)
        var seat = view.viewerIndex
        repeat(remainingCount) {
            seat = view.ruleSet.direction.advance(seat, n)
            seats += seat
        }
        return seats
    }
}
