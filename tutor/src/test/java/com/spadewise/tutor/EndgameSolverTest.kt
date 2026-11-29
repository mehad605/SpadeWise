package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.PlayDirection
import com.spadewise.engine.Rank
import com.spadewise.engine.RuleSet
import com.spadewise.engine.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EndgameSolverTest {

    private fun maskOf(vararg cards: Card): Long {
        var m = 0L
        cards.forEach { m = m or (1L shl it.id) }
        return m
    }

    @Test
    fun `exact endgame solver finds make-saving tenace exit over greedy lead`() {
        val rules = RuleSet(playerCount = 4, overTolerance = 0, underTolerance = 0)
        // Seat 0 has call = 2, won = 1 (needs 1 more trick).
        // Leading K♠ loses to A♠ and leaves 5♠ beaten by 7♠ (total 1 -> BUST -2.0).
        // Leading 5♠ draws A♠ and preserves K♠ to win trick 3 over 7♠ (total 2 -> MADE +2.0).
        val hands = longArrayOf(
            maskOf(Card(Suit.SPADES, Rank.KING), Card(Suit.SPADES, Rank.FIVE), Card(Suit.HEARTS, Rank.TWO)),
            maskOf(Card(Suit.SPADES, Rank.ACE), Card(Suit.HEARTS, Rank.THREE), Card(Suit.HEARTS, Rank.FOUR)),
            maskOf(Card(Suit.SPADES, Rank.SIX), Card(Suit.HEARTS, Rank.FIVE), Card(Suit.HEARTS, Rank.SIX)),
            maskOf(Card(Suit.SPADES, Rank.SEVEN), Card(Suit.SPADES, Rank.FOUR), Card(Suit.HEARTS, Rank.EIGHT)),
        )
        val won = intArrayOf(1, 0, 0, 0)
        val calls = intArrayOf(2, 2, 2, 2)
        val policies = Array(4) { BotPolicy.OPTIMAL }

        val tricksPlayKing = EndgameSolver.solveBestResponseTricks(
            ruleSet = rules,
            initialHands = hands,
            initialTricksWon = won,
            targetCalls = calls,
            seatPolicies = policies,
            currentSeatStart = 0,
            trickLeadSuitStart = -1,
            trickWinCardStart = -1,
            trickWinSeatStart = -1,
            trickPlaysCountStart = 0,
            focusSeat = 0,
            forcedFirstCardId = Card(Suit.SPADES, Rank.KING).id,
            worldSeed = 42L,
        )
        val tricksPlayFive = EndgameSolver.solveBestResponseTricks(
            ruleSet = rules,
            initialHands = hands,
            initialTricksWon = won,
            targetCalls = calls,
            seatPolicies = policies,
            currentSeatStart = 0,
            trickLeadSuitStart = -1,
            trickWinCardStart = -1,
            trickWinSeatStart = -1,
            trickPlaysCountStart = 0,
            focusSeat = 0,
            forcedFirstCardId = Card(Suit.SPADES, Rank.FIVE).id,
            worldSeed = 42L,
        )

        assertEquals(1, tricksPlayKing)
        assertEquals(2, tricksPlayFive)
        assertTrue(rules.scoreRound(2, tricksPlayFive) > rules.scoreRound(2, tricksPlayKing))
    }

    @Test
    fun `exact endgame solver never underperforms FastPlayout across 100 random 4-card deals`() {
        val rng = DeterministicRng(2026_1129L)
        for (i in 0 until 100) {
            val n = 2 + (i % 5)
            val rules = RuleSet(
                playerCount = n,
                direction = if (i % 2 == 0) PlayDirection.CLOCKWISE else PlayDirection.ANTICLOCKWISE,
                underTolerance = i % 2,
                overTolerance = i % 3,
            )
            val deck = rng.shuffled(Card.FULL_DECK)
            val hands = LongArray(n)
            var cur = 0
            for (p in 0 until n) {
                repeat(4) {
                    hands[p] = hands[p] or (1L shl deck[cur++].id)
                }
            }
            val won = IntArray(n) { 1 }
            val calls = IntArray(n) { 2 + (i % 3) }
            val policies = Array(n) { BotPolicy.OPTIMAL }
            val focus = 0

            val fastTricks = FastPlayout.simulateRound(
                ruleSet = rules,
                initialHands = hands,
                initialTricksWon = won,
                targetCalls = calls,
                seatPolicies = policies,
                currentSeatStart = 0,
                trickLeadSuitStart = -1,
                trickWinCardStart = -1,
                trickWinSeatStart = -1,
                trickPlaysCountStart = 0,
                focusSeat = focus,
                forcedFirstCardId = -1,
                rng = DeterministicRng(100L + i),
            )
            val exactTricks = EndgameSolver.solveBestResponseTricks(
                ruleSet = rules,
                initialHands = hands,
                initialTricksWon = won,
                targetCalls = calls,
                seatPolicies = policies,
                currentSeatStart = 0,
                trickLeadSuitStart = -1,
                trickWinCardStart = -1,
                trickWinSeatStart = -1,
                trickPlaysCountStart = 0,
                focusSeat = focus,
                forcedFirstCardId = -1,
                worldSeed = 100L + i,
            )
            val fastScore = rules.scoreRound(calls[focus], fastTricks)
            val exactScore = rules.scoreRound(calls[focus], exactTricks)
            assertTrue(
                "Exact solver ($exactScore) must be >= heuristic ($fastScore) at deal $i",
                exactScore >= fastScore - 1e-9,
            )
        }
    }

    @Test
    fun `equivalence pruning keeps distinct cards separated by opponent holdings`() {
        // Focus holds 5♣, 6♣, 9♣; opponents hold 8♣ (between 6♣ and 9♣) -> keep 5♣ and 9♣, prune 6♣!
        val legal = maskOf(Card(Suit.CLUBS, Rank.FIVE), Card(Suit.CLUBS, Rank.SIX), Card(Suit.CLUBS, Rank.NINE))
        val others = maskOf(Card(Suit.CLUBS, Rank.EIGHT))
        val pruned = EndgameSolver.pruneEquivalentCards(legal, others, leadSuit = -1, winCard = -1)
        val expected = maskOf(Card(Suit.CLUBS, Rank.FIVE), Card(Suit.CLUBS, Rank.NINE))
        assertEquals(expected, pruned)
    }
}
