package com.spadewise.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuffleAndMidGameRulesTest {

    @Test
    fun `unbiased shuffler passes chi-square uniformity over 20000 shuffles and rejects modulo bias`() {
        // 1. Verify rejection sampling discards values >= limit = 2^32 - (2^32 % bound)
        val bound = 6 // 2^32 = 4294967296; 4294967296 % 6 = 4 -> limit = 4294967292 (unsigned = -4 signed)
        var step = 0
        val draws = intArrayOf(-1, -2, -3, -4, 7) // unsigned: 2^32-1, 2^32-2, 2^32-3, 2^32-4 (all >= limit), then 7
        val sampled = UnbiasedShuffler.nextInt(bound) { draws[step++] }
        assertEquals(5, step)
        assertEquals(1, sampled) // 7 % 6 == 1

        // 2. Chi-square test across 20,000 shuffles of 10 cards (10x10 position matrix)
        val items = (0 until 10).toList()
        val trials = 20_000
        val counts = Array(10) { IntArray(10) }
        repeat(trials) {
            val shuffled = UnbiasedShuffler.shuffle(items)
            for (pos in shuffled.indices) {
                counts[shuffled[pos]][pos]++
            }
        }
        val expected = trials.toDouble() / 10.0 // 2000.0
        var chiSquare = 0.0
        for (card in 0 until 10) {
            for (pos in 0 until 10) {
                val diff = counts[card][pos] - expected
                chiSquare += (diff * diff) / expected
            }
        }
        // df = 81; p=0.001 critical value is ~126.2; generous safety ceiling 140.0 avoids false flakes
        assertTrue("Chi-square $chiSquare exceeded uniformity bound 140.0", chiSquare < 140.0)
    }

    @Test
    fun `1000 reshuffles and redeals preserve exact 52-card conservation without missing or duplicate cards`() {
        val rng = DeterministicRng(0xA3_2026L)
        for (trial in 0 until 1_000) {
            val n = 2 + (trial % 5)
            val rules = RuleSet(playerCount = n, redealEnabled = trial % 3 == 0)
            var state = GameEngine.newMatch(rules, 1_000L + trial)
            assertAll52CardsConserved(state)

            if (trial % 2 == 0) {
                // Place all calls and play a partial trick before reshuffling remaining cards
                repeat(n) {
                    state = GameEngine.apply(state, GameAction.PlaceCall(state.currentPlayerIndex, 2))
                }
                val playsCount = 1 + rng.nextInt(n)
                repeat(playsCount) {
                    val legal = GameEngine.legalMoves(state)
                    state = GameEngine.apply(state, GameAction.PlayCard(state.currentPlayerIndex, legal.first()))
                }
                val beforeCalls = state.calls
                val beforeTricksWon = state.tricksWon
                val beforeScores = state.cumulativeScores
                val beforeTurn = state.currentPlayerIndex
                val beforeCurrentPlays = state.currentTrick.plays

                val reshuffled = GameEngine.reshuffleRemaining(state)
                assertAll52CardsConserved(reshuffled)
                assertEquals(beforeCalls, reshuffled.calls)
                assertEquals(beforeTricksWon, reshuffled.tricksWon)
                assertEquals(beforeScores, reshuffled.cumulativeScores)
                assertEquals(beforeTurn, reshuffled.currentPlayerIndex)
                assertEquals(beforeCurrentPlays, reshuffled.currentTrick.plays)
                for (seat in 0 until n) {
                    assertEquals(state.hands[seat].size, reshuffled.hands[seat].size)
                }
            } else {
                val redealt = GameEngine.redealRound(state)
                assertAll52CardsConserved(redealt)
                assertEquals(GamePhase.BIDDING, redealt.phase)
                assertEquals(List(n) { null }, redealt.calls)
                assertEquals(List(n) { 0 }, redealt.tricksWon)
                assertEquals(state.cumulativeScores, redealt.cumulativeScores)
                assertTrue(redealt.completedTricks.isEmpty())
            }
        }
    }

    @Test
    fun `scripted mid-game rule editor edits all 14 rules across all phases without crashes`() {
        val baseRules = RuleSet(
            playerCount = 4,
            startingPlayerIndex = 0,
            direction = PlayDirection.CLOCKWISE,
            minCall = 1,
            maxCall = 13,
            underTolerance = 0,
            overTolerance = 3,
            gameEndCondition = GameEndCondition.BestOfRounds(5),
            redealEnabled = true,
            scoringStrategy = ScoringStrategy.StandardDecimal,
            mustFollowSuit = true,
            mustTrumpWhenVoid = true,
            mustBeatCurrentWinner = true,
            exposeRemovedCards = true,
        )

        // Phase 1: BIDDING — change call range + tolerance + scoring + exposeRemovedCards
        var state = GameEngine.newMatch(baseRules, 4242L)
        state = GameEngine.apply(state, GameAction.PlaceCall(0, 1))
        state = GameEngine.apply(state, GameAction.PlaceCall(1, 5))

        val bidProposal = state.ruleSet.copy(
            minCall = 2,
            maxCall = 4,
            underTolerance = 1,
            overTolerance = 2,
            scoringStrategy = ScoringStrategy.ExactCallBonus(0.5, 0.2),
            exposeRemovedCards = false,
        )
        val bidPlan = MidGameRuleEditor.analyzeChange(state, bidProposal)
        assertTrue(bidPlan.conflicts.any { it.kind == RuleConflictKind.CALL_RANGE_CONFLICT })

        val clampedResult = MidGameRuleEditor.applyChange(
            state,
            bidProposal,
            mapOf(RuleConflictKind.CALL_RANGE_CONFLICT to RuleRepairAction.CLAMP_EXISTING_CALLS),
        )
        assertEquals(2, clampedResult.updatedState.calls[0])
        assertEquals(4, clampedResult.updatedState.calls[1])
        assertEquals(1, clampedResult.updatedState.ruleSet.underTolerance)
        assertFalse(clampedResult.updatedState.ruleSet.exposeRemovedCards)
        assertAll52CardsConserved(clampedResult.updatedState)

        val restarted = MidGameRuleEditor.applyChange(
            state,
            bidProposal,
            mapOf(RuleConflictKind.CALL_RANGE_CONFLICT to RuleRepairAction.RESTART_BIDDING),
        )
        assertEquals(GamePhase.BIDDING, restarted.updatedState.phase)
        assertEquals(listOf(null, null, null, null), restarted.updatedState.calls)

        // Finish bidding with safe calls
        state = restarted.updatedState
        while (state.phase == GamePhase.BIDDING) {
            state = GameEngine.apply(state, GameAction.PlaceCall(state.currentPlayerIndex, 2))
        }

        // Phase 2: Mid-trick (PLAYING with 2 plays) — change direction + follow/trump/beat rules
        repeat(2) {
            val legal = GameEngine.legalMoves(state)
            state = GameEngine.apply(state, GameAction.PlayCard(state.currentPlayerIndex, legal.first()))
        }
        val trickProposal = state.ruleSet.copy(
            direction = PlayDirection.ANTICLOCKWISE,
            mustFollowSuit = false,
            mustTrumpWhenVoid = false,
            mustBeatCurrentWinner = false,
        )
        val trickPlan = MidGameRuleEditor.analyzeChange(state, trickProposal)
        assertEquals(4, trickPlan.diffs.size)
        assertTrue(trickPlan.diffs.all { it.timing == RuleChangeTiming.NEXT_TRICK })
        val midTrickApplied = MidGameRuleEditor.applyChange(state, trickProposal)
        state = midTrickApplied.updatedState
        assertTrue(state.ruleSet.mustFollowSuit) // unchanged during active trick
        assertNotNull(state.pendingNextTrickRules)

        // Finish current trick -> pendingNextTrickRules promotes automatically
        while (state.completedTricks.isEmpty()) {
            val legal = GameEngine.legalMoves(state)
            state = GameEngine.apply(state, GameAction.PlayCard(state.currentPlayerIndex, legal.first()))
        }
        assertNull(state.pendingNextTrickRules)
        assertFalse(state.ruleSet.mustFollowSuit)
        assertEquals(PlayDirection.ANTICLOCKWISE, state.ruleSet.direction)

        // Phase 3: Between tricks (0 plays) — change playerCount/starter/redeal for NEXT ROUND
        assertTrue(state.currentTrick.plays.isEmpty())
        val nextRoundProposal = state.ruleSet.copy(
            playerCount = 5,
            startingPlayerIndex = 2,
            minCall = 1,
            maxCall = 10,
            redealEnabled = false,
            gameEndCondition = GameEndCondition.FirstToPoints(25.0),
        )
        val roundPlan = MidGameRuleEditor.analyzeChange(state, nextRoundProposal)
        assertTrue(roundPlan.conflicts.any { it.kind == RuleConflictKind.PLAYER_COUNT_CHANGED })
        val deferredResult = MidGameRuleEditor.applyChange(
            state,
            nextRoundProposal,
            mapOf(RuleConflictKind.PLAYER_COUNT_CHANGED to RuleRepairAction.APPLY_NEXT_ROUND),
        )
        state = deferredResult.updatedState
        assertEquals(4, state.ruleSet.playerCount)
        assertNotNull(state.pendingNextRoundRules)

        // Finish round 1, verify ROUND_OVER -> Next Round promotion, then REDEAL_NOW and match end
        state = verifyRoundOverAndNextRoundPromotion(state)
        state = verifyImmediateRedealWithNewRules(state)

        // Finish match cleanly to MATCH_OVER
        val targetEnd = state.ruleSet.copy(gameEndCondition = GameEndCondition.BestOfRounds(state.roundNumber))
        state = MidGameRuleEditor.applyChange(
            state,
            targetEnd,
            mapOf(RuleConflictKind.MATCH_ALREADY_ENDED to RuleRepairAction.END_AFTER_THIS_ROUND),
        ).updatedState
        while (state.phase != GamePhase.MATCH_OVER) {
            val action = when (state.phase) {
                GamePhase.BIDDING -> GameAction.PlaceCall(state.currentPlayerIndex, 2)
                GamePhase.PLAYING -> GameAction.PlayCard(state.currentPlayerIndex, GameEngine.legalMoves(state).first())
                GamePhase.ROUND_OVER -> GameAction.StartNextRound
                GamePhase.MATCH_OVER -> break
            }
            state = GameEngine.apply(state, action)
        }
        assertEquals(GamePhase.MATCH_OVER, state.phase)
    }

    private fun verifyRoundOverAndNextRoundPromotion(initial: GameState): GameState {
        var state = initial
        while (state.phase == GamePhase.PLAYING) {
            val legal = GameEngine.legalMoves(state)
            state = GameEngine.apply(state, GameAction.PlayCard(state.currentPlayerIndex, legal.first()))
        }
        assertEquals(GamePhase.ROUND_OVER, state.phase)

        val endConflictProposal = state.pendingNextRoundRules!!.copy(
            gameEndCondition = GameEndCondition.BestOfRounds(1),
        )
        val endPlan = MidGameRuleEditor.analyzeChange(state, endConflictProposal)
        assertTrue(endPlan.conflicts.any { it.kind == RuleConflictKind.MATCH_ALREADY_ENDED })

        val raisedEnd = MidGameRuleEditor.applyChange(
            state,
            endConflictProposal,
            mapOf(RuleConflictKind.MATCH_ALREADY_ENDED to RuleRepairAction.RAISE_TARGET_ABOVE_CURRENT),
        )
        state = raisedEnd.updatedState
        assertEquals(GamePhase.ROUND_OVER, state.phase)

        state = GameEngine.apply(state, GameAction.StartNextRound)
        assertEquals(5, state.ruleSet.playerCount)
        assertEquals(2, state.roundLeaderIndex)
        assertNull(state.pendingNextRoundRules)
        assertAll52CardsConserved(state)
        return state
    }

    private fun verifyImmediateRedealWithNewRules(state: GameState): GameState {
        val redealProposal = state.ruleSet.copy(
            playerCount = 3,
            startingPlayerIndex = 1,
            minCall = 1,
            maxCall = 17,
            scoringStrategy = ScoringStrategy.HighBidDouble(bonusThreshold = 7, multiplier = 2.0),
        )
        val redealNowResult = MidGameRuleEditor.applyChange(
            state,
            redealProposal,
            mapOf(
                RuleConflictKind.PLAYER_COUNT_CHANGED to RuleRepairAction.REDEAL_NOW_WITH_NEW_RULES,
                RuleConflictKind.STARTING_PLAYER_CHANGED to RuleRepairAction.REDEAL_NOW_WITH_NEW_RULES,
            ),
        )
        assertTrue(redealNowResult.redealtNow)
        assertTrue(redealNowResult.resetReplayHistory)
        val next = redealNowResult.updatedState
        assertEquals(3, next.ruleSet.playerCount)
        assertEquals(1, next.roundLeaderIndex)
        assertEquals(17, next.ruleSet.handSize)
        assertAll52CardsConserved(next)
        return next
    }

    @Test
    fun `staged next-round edit normalizes baseline for subsequent immediate edits and clean reverts`() {
        val initial = GameEngine.newMatch(RuleSet(playerCount = 4, startingPlayerIndex = 0), seed = 42L)
        val stage5 = initial.ruleSet.copy(playerCount = 5, maxCall = 10)
        val afterStage5 = MidGameRuleEditor.applyChange(
            initial,
            stage5,
            mapOf(RuleConflictKind.PLAYER_COUNT_CHANGED to RuleRepairAction.APPLY_NEXT_ROUND),
        ).updatedState
        assertEquals(5, afterStage5.pendingNextRoundRules?.playerCount)

        // Subsequent immediate edit while keeping playerCount=5 does not re-trigger PLAYER_COUNT_CHANGED conflict
        val immediateWhileStaged = stage5.copy(overTolerance = 1)
        val immediatePlan = MidGameRuleEditor.analyzeChange(afterStage5, immediateWhileStaged)
        assertTrue(immediatePlan.diffs.any { it.fieldName == "Extra limit" })
        assertFalse(immediatePlan.conflicts.any { it.kind == RuleConflictKind.PLAYER_COUNT_CHANGED })

        // Reverting playerCount back to live 4 does not spuriously conflict with redeal prompt
        val revertPlan = MidGameRuleEditor.analyzeChange(afterStage5, initial.ruleSet)
        assertFalse(revertPlan.conflicts.any { it.kind == RuleConflictKind.PLAYER_COUNT_CHANGED })
        val reverted = MidGameRuleEditor.applyChange(afterStage5, initial.ruleSet).updatedState
        assertNull(reverted.pendingNextRoundRules)
    }

    private fun assertAll52CardsConserved(state: GameState) {
        val seen = BooleanArray(Card.DECK_SIZE)
        var count = 0
        fun mark(card: Card) {
            assertFalse("Duplicate card ${card.code}", seen[card.id])
            seen[card.id] = true
            count++
        }
        state.hands.forEach { it.forEach(::mark) }
        state.removedCards.forEach(::mark)
        state.completedTricks.forEach { it.plays.forEach { p -> mark(p.card) } }
        if (state.phase == GamePhase.PLAYING) {
            state.currentTrick.plays.forEach { mark(it.card) }
        }
        assertEquals(Card.DECK_SIZE, count)
    }
}
