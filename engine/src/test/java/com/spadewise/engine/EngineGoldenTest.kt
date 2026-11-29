package com.spadewise.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.round

class EngineGoldenTest {

    @Test
    fun `card parsing, ordering, and labels round-trip for full 52-card deck`() {
        assertEquals(52, Card.FULL_DECK.size)
        assertEquals(52, Card.FULL_DECK.map { it.id }.toSet().size)
        Card.FULL_DECK.forEach { card ->
            assertEquals(card, Card.fromId(card.id))
            assertEquals(card, Card.parse(card.code))
            assertTrue(card.shortLabel.endsWith(card.suit.symbol))
            assertTrue(card.spokenName.contains(card.suit.displayName))
            assertEquals(card.suit == Suit.SPADES, card.suit.isTrump)
            assertEquals(card.rank in setOf(Rank.JACK, Rank.QUEEN, Rank.KING), card.rank.isCourt)
            assertEquals(card.rank.strength >= 11, card.rank.isHonor)
            assertEquals(card.shortLabel, card.toString())
        }
        assertTrue(Card.parse("2C") < Card.parse("AC"))
        assertTrue(Card.parse("AC") < Card.parse("2S"))
        assertThrowsIllegal { Card.fromId(-1) }
        assertThrowsIllegal { Card.fromId(52) }
        assertThrowsIllegal { Card.parse("X") }
        assertThrowsIllegal { Card.parse("11S") }
        assertThrowsIllegal { Card.parse("AZ") }
    }

    @Test
    fun `ruleset validation rejects invalid boundaries and formats canonical header`() {
        assertThrowsIllegal { RuleSet(playerCount = 1) }
        assertThrowsIllegal { RuleSet(playerCount = 7) }
        assertThrowsIllegal { RuleSet(playerCount = 4, startingPlayerIndex = 4) }
        assertThrowsIllegal { RuleSet(playerCount = 4, minCall = 0) }
        assertThrowsIllegal { RuleSet(playerCount = 4, minCall = 5, maxCall = 4) }
        assertThrowsIllegal { RuleSet(playerCount = 4, underTolerance = -1) }
        assertThrowsIllegal { RuleSet(playerCount = 4, underTolerance = 4) }
        assertThrowsIllegal { RuleSet(playerCount = 4, overTolerance = 4) }
        assertThrowsIllegal { GameEndCondition.FirstToPoints(0.0) }
        assertThrowsIllegal { GameEndCondition.FirstToPoints(Double.NaN) }
        assertThrowsIllegal { GameEndCondition.BestOfRounds(0) }
        assertThrowsIllegal { GameEndCondition.BestOfRounds(51) }
        assertThrowsIllegal { ScoringStrategy.ExactCallBonus(exactBonus = -0.1) }
        assertThrowsIllegal { ScoringStrategy.HighBidDouble(bonusThreshold = 0) }
        assertThrowsIllegal { DeterministicRng(1L).nextInt(0) }

        val rules = RuleSet(
            playerCount = 5,
            startingPlayerIndex = 2,
            direction = PlayDirection.ANTICLOCKWISE,
            minCall = 2,
            maxCall = 8,
            underTolerance = 1,
            overTolerance = 2,
            gameEndCondition = GameEndCondition.FirstToPoints(25.0),
            scoringStrategy = ScoringStrategy.ExactCallBonus(0.5, 0.1),
        )
        assertEquals(10, rules.handSize)
        assertEquals(2, rules.removedCardCount)
        assertTrue(rules.canonicalHeader().contains("n=5"))
        assertTrue(rules.canonicalHeader().contains("dir=CCW"))
        assertTrue(rules.canonicalHeader().contains("tol=-1/+2"))
    }

    @Test
    fun `scoring strategies match reference calculator across full tolerance matrix`() {
        val strategies = listOf(
            ScoringStrategy.StandardDecimal,
            ScoringStrategy.FlatPoint,
            ScoringStrategy.ExactCallBonus(exactBonus = 0.5, overtrickValue = 0.2),
            ScoringStrategy.HighBidDouble(bonusThreshold = 8, multiplier = 2.0),
        )
        for (strategy in strategies) {
            verifyToleranceMatrixForStrategy(strategy)
        }
    }

    private fun verifyToleranceMatrixForStrategy(strategy: ScoringStrategy) {
        for (underTol in 0..3) {
            for (overTol in 0..3) {
                val rules = RuleSet(
                    underTolerance = underTol,
                    overTolerance = overTol,
                    scoringStrategy = strategy,
                )
                verifyCallsAndTricksForRules(rules, strategy, underTol, overTol)
            }
        }
    }

    private fun verifyCallsAndTricksForRules(rules: RuleSet, strategy: ScoringStrategy, underTol: Int, overTol: Int) {
        for (call in 1..10) {
            for (tricks in 0..13) {
                val actual = rules.scoreRound(call, tricks)
                val expected = referenceScore(strategy, call, tricks, underTol, overTol)
                assertEquals(
                    "Mismatch strategy=${strategy.code} call=$call tricks=$tricks tol=-$underTol/+$overTol",
                    expected,
                    actual,
                    1e-9,
                )
                val outcome = rules.classifyOutcome(call, tricks)
                assertEquals(tricks in call..(call + overTol), outcome.isMade)
                assertEquals(tricks < call - underTol || tricks > call + overTol, outcome.isFailure)
            }
        }
    }

    @Test
    fun `legal moves honor every combination of play rule toggles`() {
        val handWithHeartsAndSpades = listOf("3H", "10H", "4S", "9S", "KC").map(Card::parse)
        val handVoidHeartsWithSpades = listOf("4S", "9S", "KC", "2D").map(Card::parse)
        val handVoidHeartsNoSpades = listOf("KC", "2D", "7C").map(Card::parse)

        val trickHighHeart = Trick(
            trickNumber = 1,
            leaderIndex = 0,
            plays = listOf(PlayedCard(0, Card.parse("8H"))),
        )
        val trickTrumped = Trick(
            trickNumber = 1,
            leaderIndex = 0,
            plays = listOf(
                PlayedCard(0, Card.parse("8H")),
                PlayedCard(1, Card.parse("6S")),
            ),
        )

        // Default rules: must follow suit AND beat 8H -> only 10H
        val strict = RuleSet()
        assertEquals(
            listOf(Card.parse("10H")),
            GameEngine.legalMovesForHand(handWithHeartsAndSpades, trickHighHeart, strict),
        )
        // Trick already trumped: must follow suit, cannot beat 6S with hearts -> both hearts legal
        assertEquals(
            listOf(Card.parse("3H"), Card.parse("10H")),
            GameEngine.legalMovesForHand(handWithHeartsAndSpades, trickTrumped, strict),
        )
        // Void in lead suit, trick trumped by 6S: must trump AND overtrump -> only 9S
        assertEquals(
            listOf(Card.parse("9S")),
            GameEngine.legalMovesForHand(handVoidHeartsWithSpades, trickTrumped, strict),
        )
        // Void in lead suit, trick trumped by AS: cannot beat AS -> must still trump with any spade
        val trickAceSpade = Trick(
            trickNumber = 1,
            leaderIndex = 0,
            plays = listOf(
                PlayedCard(0, Card.parse("8H")),
                PlayedCard(1, Card.parse("AS")),
            ),
        )
        assertEquals(
            listOf(Card.parse("4S"), Card.parse("9S")),
            GameEngine.legalMovesForHand(handVoidHeartsWithSpades, trickAceSpade, strict),
        )
        // Void in lead suit and void in spades -> free discard
        assertEquals(
            handVoidHeartsNoSpades,
            GameEngine.legalMovesForHand(handVoidHeartsNoSpades, trickHighHeart, strict),
        )

        // Disable mustBeatCurrentWinner -> both hearts legal even when 10H beats 8H
        val noBeat = RuleSet(mustBeatCurrentWinner = false)
        assertEquals(
            listOf(Card.parse("3H"), Card.parse("10H")),
            GameEngine.legalMovesForHand(handWithHeartsAndSpades, trickHighHeart, noBeat),
        )

        // Disable mustTrumpWhenVoid -> void player with spades may discard freely when mustBeat=false
        val noTrumpNoBeat = RuleSet(mustTrumpWhenVoid = false, mustBeatCurrentWinner = false)
        assertEquals(
            handVoidHeartsWithSpades,
            GameEngine.legalMovesForHand(handVoidHeartsWithSpades, trickHighHeart, noTrumpNoBeat),
        )

        // Disable mustFollowSuit and mustBeat -> full hand legal
        val relaxed = RuleSet(mustFollowSuit = false, mustTrumpWhenVoid = false, mustBeatCurrentWinner = false)
        assertEquals(
            handWithHeartsAndSpades,
            GameEngine.legalMovesForHand(handWithHeartsAndSpades, trickHighHeart, relaxed),
        )
        assertEquals(emptyList<Card>(), GameEngine.legalMovesForHand(emptyList(), trickHighHeart, strict))
    }

    @Test
    fun `golden transcript regression for player counts 2 through 6`() {
        for (n in 2..6) {
            val rules = RuleSet(
                playerCount = n,
                startingPlayerIndex = n - 1,
                direction = if (n % 2 == 0) PlayDirection.CLOCKWISE else PlayDirection.ANTICLOCKWISE,
                minCall = 1,
                maxCall = (52 / n).coerceAtMost(8),
                underTolerance = n % 2,
                overTolerance = (n + 1) % 4,
                gameEndCondition = GameEndCondition.BestOfRounds(2),
                redealEnabled = true,
                scoringStrategy = when (n) {
                    2 -> ScoringStrategy.StandardDecimal
                    3 -> ScoringStrategy.FlatPoint
                    4 -> ScoringStrategy.ExactCallBonus()
                    5 -> ScoringStrategy.HighBidDouble(bonusThreshold = 5)
                    else -> ScoringStrategy.StandardDecimal
                },
            )
            val seed = 10_000L + n
            val finalState = playDeterministicMatch(rules, seed)
            val actualLog = GameEngine.toCanonicalLog(finalState)
            val goldenFile = java.io.File("src/test/resources/golden/match_n$n.golden")
            if (!goldenFile.exists()) {
                goldenFile.parentFile.mkdirs()
                goldenFile.writeText(actualLog)
            }
            val expectedLog = goldenFile.readText()
            assertEquals("Golden mismatch for n=$n", expectedLog, actualLog)

            // Verify match completion metadata & invariants
            assertEquals(GamePhase.MATCH_OVER, finalState.phase)
            assertEquals(2, finalState.roundHistory.size)
            assertTrue(finalState.winnerIndices.isNotEmpty())
            assertEquals(emptyList<GameAction>(), GameEngine.legalActions(finalState))
        }
    }

    @Test
    fun `first-to-points match terminates when threshold reached and enforces phase guards`() {
        val rules = RuleSet(
            playerCount = 4,
            gameEndCondition = GameEndCondition.FirstToPoints(5.0),
            exposeRemovedCards = false,
            redealEnabled = false,
        )
        var state = GameEngine.newMatch(rules, 42L)
        assertEquals(emptyList<Card>(), GameEngine.publicView(state, 0).exposedRemovedCards)
        assertEquals(emptyList<Card>(), GameEngine.legalMoves(state))
        assertThrowsIllegal { GameEngine.apply(state, GameAction.StartNextRound) }
        assertThrowsIllegal { GameEngine.apply(state, GameAction.PlayCard(0, state.hands[0].first())) }
        assertThrowsIllegal { GameEngine.apply(state, GameAction.PlaceCall(1, 2)) }
        assertThrowsIllegal { GameEngine.apply(state, GameAction.PlaceCall(0, 0)) }
        assertThrowsIllegal { GameEngine.publicView(state, 4) }

        var rounds = 0
        while (state.phase != GamePhase.MATCH_OVER && rounds < 20) {
            if (state.phase == GamePhase.ROUND_OVER) {
                state = GameEngine.apply(state, GameAction.StartNextRound)
                rounds++
                continue
            }
            val actions = GameEngine.legalActions(state)
            if (state.phase == GamePhase.PLAYING) {
                assertEquals(IntRange.EMPTY, GameEngine.legalCalls(state))
                assertThrowsIllegal { GameEngine.apply(state, GameAction.PlaceCall(state.currentPlayerIndex, 1)) }
                val wrongSeat = (state.currentPlayerIndex + 1) % 4
                if (state.hands[wrongSeat].isNotEmpty()) {
                    assertThrowsIllegal {
                        GameEngine.apply(state, GameAction.PlayCard(wrongSeat, state.hands[wrongSeat].first()))
                    }
                }
            }
            val pick = when (state.phase) {
                GamePhase.BIDDING -> GameAction.PlaceCall(state.currentPlayerIndex, 2)
                else -> actions.first()
            }
            state = GameEngine.apply(state, pick)
        }
        assertEquals(GamePhase.MATCH_OVER, state.phase)
        assertTrue(state.cumulativeScores.any { it >= 5.0 })
    }

    @Test
    fun `beatsCard and determineTrickWinner handle off-suit and trump hierarchy`() {
        assertThrowsIllegal { GameEngine.determineTrickWinner(emptyList()) }
        assertTrue(GameEngine.beatsCard(Card.parse("2S"), Card.parse("AH"), Suit.HEARTS))
        assertFalse(GameEngine.beatsCard(Card.parse("AH"), Card.parse("2S"), Suit.HEARTS))
        assertTrue(GameEngine.beatsCard(Card.parse("5H"), Card.parse("9C"), Suit.HEARTS))
        assertFalse(GameEngine.beatsCard(Card.parse("9C"), Card.parse("5H"), Suit.HEARTS))
        assertFalse(GameEngine.beatsCard(Card.parse("AD"), Card.parse("2H"), Suit.HEARTS))

        val rng = DeterministicRng(7L)
        val d1 = rng.nextDouble()
        val d2 = rng.derive(99L).nextDouble()
        assertTrue(d1 in 0.0..<1.0)
        assertTrue(d2 in 0.0..<1.0)
        assertNotEquals(d1, d2, 0.0)
    }

    @Test
    fun `public view playedCards, trick leadSuit, needsRedeal, and illegal card rejection`() {
        assertEquals(null, Trick(trickNumber = 1, leaderIndex = 0).leadSuit)
        assertEquals(
            Suit.HEARTS,
            Trick(1, 0, listOf(PlayedCard(0, Card.parse("AH")))).leadSuit,
        )
        assertTrue(CallOutcome.FAILED_UNDER.isFailure)
        assertTrue(CallOutcome.FAILED_OVER.isFailure)
        assertFalse(CallOutcome.MADE_EXACT.isFailure)
        assertTrue(GameEngine.needsRedeal(listOf(listOf(Card.parse("2H"), Card.parse("3C")))))
        assertFalse(GameEngine.needsRedeal(listOf(listOf(Card.parse("AS"), Card.parse("3C")))))

        val rules = RuleSet(playerCount = 4, gameEndCondition = GameEndCondition.BestOfRounds(2), redealEnabled = false)
        var state = GameEngine.newMatch(rules, 99L)
        repeat(4) { state = GameEngine.apply(state, GameAction.PlaceCall(state.currentPlayerIndex, 2)) }
        // Play first 5 cards (1 completed trick + 1 play in trick 2)
        repeat(5) {
            val legal = GameEngine.legalMoves(state)
            state = GameEngine.apply(state, GameAction.PlayCard(state.currentPlayerIndex, legal.first()))
        }
        val view = GameEngine.publicView(state, 0)
        assertEquals(5, view.playedCards.size)
        // Reject a card not in legal moves (e.g. a card already played!)
        val illegalCard = view.playedCards.first()
        assertThrowsIllegal { GameEngine.apply(state, GameAction.PlayCard(state.currentPlayerIndex, illegalCard)) }

        // Finish round 1 and verify ROUND_OVER legalActions
        while (state.phase == GamePhase.PLAYING) {
            val act = GameEngine.legalActions(state).first()
            state = GameEngine.apply(state, act)
        }
        assertEquals(GamePhase.ROUND_OVER, state.phase)
        assertEquals(listOf(GameAction.StartNextRound), GameEngine.legalActions(state))
    }

    private fun playDeterministicMatch(ruleSet: RuleSet, seed: Long): GameState {
        var state = GameEngine.newMatch(ruleSet, seed)
        val rng = DeterministicRng(seed xor 0x12345678L)
        while (state.phase != GamePhase.MATCH_OVER) {
            val action = when (state.phase) {
                GamePhase.BIDDING -> {
                    val hand = state.hands[state.currentPlayerIndex]
                    val spadeCount = hand.count { it.suit.isTrump }
                    val range = GameEngine.legalCalls(state)
                    val bid = (spadeCount.coerceAtLeast(1)).coerceIn(range.first, range.last)
                    GameAction.PlaceCall(state.currentPlayerIndex, bid)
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
        return state
    }

    private fun referenceScore(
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

    private fun assertThrowsIllegal(block: () -> Unit) {
        try {
            block()
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }
}
