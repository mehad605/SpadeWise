package com.spadewise.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.round

/**
 * Gate G1 (100,000-game property verification) and Gate G2 (byte-identical determinism).
 */
class EnginePropertyTest {

    @Test
    fun `100k seeded games conserve cards, enforce legal moves, trick winners, and tolerance scoring`() {
        val totalGames = 100_000
        val strategies = listOf(
            ScoringStrategy.StandardDecimal,
            ScoringStrategy.FlatPoint,
            ScoringStrategy.ExactCallBonus(0.5, 0.1),
            ScoringStrategy.HighBidDouble(8, 2.0),
        )

        var totalTricksChecked = 0L
        for (i in 0 until totalGames) {
            val n = 2 + (i % 5) // 2..6
            val underTol = (i / 5) % 4 // 0..3
            val overTol = (i / 20) % 4 // 0..3
            val dir = if ((i and 1) == 0) PlayDirection.CLOCKWISE else PlayDirection.ANTICLOCKWISE
            val rules = RuleSet(
                playerCount = n,
                startingPlayerIndex = i % n,
                direction = dir,
                minCall = 1,
                maxCall = 52 / n,
                underTolerance = underTol,
                overTolerance = overTol,
                gameEndCondition = GameEndCondition.BestOfRounds(1),
                redealEnabled = (i % 7) == 0,
                scoringStrategy = strategies[i % strategies.size],
                mustFollowSuit = (i % 13) != 0,
                mustTrumpWhenVoid = (i % 17) != 0,
                mustBeatCurrentWinner = (i % 19) != 0,
                exposeRemovedCards = (i % 2) == 0,
            )

            val seed = 0x9E37_79B9L * (i + 1L)
            val actionRng = DeterministicRng(seed xor 0xCAFE_BABEL)
            var state = GameEngine.newMatch(rules, seed)

            // Verify card conservation at deal
            assertCardConservation(state)

            while (state.phase != GamePhase.MATCH_OVER) {
                when (state.phase) {
                    GamePhase.BIDDING -> {
                        val range = GameEngine.legalCalls(state)
                        val call = range.first + actionRng.nextInt(range.last - range.first + 1)
                        state = GameEngine.apply(state, GameAction.PlaceCall(state.currentPlayerIndex, call))
                    }
                    GamePhase.PLAYING -> {
                        val seat = state.currentPlayerIndex
                        val legal = GameEngine.legalMoves(state, seat)
                        assertTrue("Legal moves must be non-empty", legal.isNotEmpty())
                        assertTrue("Legal moves must be subset of hand", state.hands[seat].containsAll(legal))

                        val chosen = legal[actionRng.nextInt(legal.size)]
                        val prevCompleted = state.completedTricks.size
                        state = GameEngine.apply(state, GameAction.PlayCard(seat, chosen))

                        if (state.completedTricks.size > prevCompleted) {
                            val trick = state.completedTricks.last()
                            val expectedWinner = referenceTrickWinner(trick.plays)
                            assertEquals(expectedWinner.playerIndex, trick.winnerIndex)
                            totalTricksChecked++
                        }
                    }
                    GamePhase.ROUND_OVER -> state = GameEngine.apply(state, GameAction.StartNextRound)
                    GamePhase.MATCH_OVER -> break
                }
            }

            // Final conservation & trick sum checks
            assertCardConservation(state)
            assertTrue(state.hands.all { it.isEmpty() })
            assertEquals(rules.handSize, state.tricksWon.sum())
            val summary = state.roundHistory.single()
            for (p in 0 until n) {
                val expected = referenceToleranceScore(
                    strategy = rules.scoringStrategy,
                    call = summary.calls[p],
                    tricks = summary.tricksWon[p],
                    underTol = underTol,
                    overTol = overTol,
                )
                assertEquals(expected, summary.roundScores[p], 1e-9)
            }
        }
        assertTrue("Expected > 1,000,000 tricks verified, got $totalTricksChecked", totalTricksChecked > 1_000_000L)
    }

    @Test
    fun `same seed and ruleset produce byte-identical canonical game logs`() {
        for (n in 2..6) {
            val rules = RuleSet(
                playerCount = n,
                startingPlayerIndex = n / 2,
                direction = if (n % 2 == 0) PlayDirection.CLOCKWISE else PlayDirection.ANTICLOCKWISE,
                underTolerance = n % 3,
                overTolerance = (n + 1) % 4,
                gameEndCondition = GameEndCondition.BestOfRounds(3),
                redealEnabled = true,
            )
            val seed = 88_888L + n * 1337L
            val logA = runFullMatchLog(rules, seed).toByteArray(Charsets.UTF_8)
            val logB = runFullMatchLog(rules, seed).toByteArray(Charsets.UTF_8)
            assertArrayEquals("Determinism violated for n=$n", logA, logB)
        }
    }

    private fun runFullMatchLog(rules: RuleSet, seed: Long): String {
        var state = GameEngine.newMatch(rules, seed)
        val rng = DeterministicRng(seed xor 0x55AA_55AAL)
        while (state.phase != GamePhase.MATCH_OVER) {
            val action = when (state.phase) {
                GamePhase.BIDDING -> {
                    val range = GameEngine.legalCalls(state)
                    GameAction.PlaceCall(
                        state.currentPlayerIndex,
                        range.first + rng.nextInt(range.last - range.first + 1),
                    )
                }
                GamePhase.PLAYING -> {
                    val legal = GameEngine.legalMoves(state)
                    GameAction.PlayCard(state.currentPlayerIndex, legal[rng.nextInt(legal.size)])
                }
                GamePhase.ROUND_OVER -> GameAction.StartNextRound
                GamePhase.MATCH_OVER -> break
            }
            state = GameEngine.apply(state, action)
        }
        return GameEngine.toCanonicalLog(state)
    }

    private fun assertCardConservation(state: GameState) {
        val seen = BooleanArray(Card.DECK_SIZE)
        var count = 0
        fun mark(card: Card) {
            val idx = card.id
            if (seen[idx]) throw AssertionError("Duplicate card ${card.code}")
            seen[idx] = true
            count++
        }
        state.hands.forEach { hand -> hand.forEach(::mark) }
        state.removedCards.forEach(::mark)
        state.completedTricks.forEach { trick -> trick.plays.forEach { mark(it.card) } }
        if (state.phase == GamePhase.PLAYING) {
            state.currentTrick.plays.forEach { mark(it.card) }
        }
        assertEquals("Card conservation failed", Card.DECK_SIZE, count)
    }

    private fun referenceTrickWinner(plays: List<PlayedCard>): PlayedCard {
        val leadSuit = plays.first().card.suit
        var winner = plays.first()
        for (i in 1 until plays.size) {
            val c = plays[i]
            val cTrump = c.card.suit == Suit.SPADES
            val wTrump = winner.card.suit == Suit.SPADES
            val wins = when {
                cTrump && !wTrump -> true
                !cTrump && wTrump -> false
                c.card.suit == winner.card.suit -> c.card.rank.strength > winner.card.rank.strength
                c.card.suit == leadSuit && winner.card.suit != leadSuit -> true
                else -> false
            }
            if (wins) winner = c
        }
        return winner
    }

    private fun referenceToleranceScore(
        strategy: ScoringStrategy,
        call: Int,
        tricks: Int,
        underTol: Int,
        overTol: Int,
    ): Double {
        val raw = when {
            tricks < call - underTol || tricks > call + overTol -> when (strategy) {
                is ScoringStrategy.HighBidDouble ->
                    if (call >= strategy.bonusThreshold) -call * strategy.multiplier else -call.toDouble()
                else -> -call.toDouble()
            }
            tricks < call -> 0.0
            else -> when (strategy) {
                ScoringStrategy.StandardDecimal -> call + 0.1 * (tricks - call)
                ScoringStrategy.FlatPoint -> call.toDouble()
                is ScoringStrategy.ExactCallBonus ->
                    if (tricks == call) call + strategy.exactBonus else call + strategy.overtrickValue * (tricks - call)
                is ScoringStrategy.HighBidDouble -> {
                    val base = if (call >= strategy.bonusThreshold) call * strategy.multiplier else call.toDouble()
                    base + 0.1 * (tricks - call)
                }
            }
        }
        val rounded = round(raw * 100.0) / 100.0
        return if (rounded == -0.0) 0.0 else rounded
    }
}
