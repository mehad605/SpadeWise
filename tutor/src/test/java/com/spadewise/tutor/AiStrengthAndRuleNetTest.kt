package com.spadewise.tutor

import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.RuleSet
import com.spadewise.engine.ScoringStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiStrengthAndRuleNetTest {
    @Test
    fun ruleConditionedNetExtractsFinite128FeaturesAcrossPlayerCountsAndRules() {
        val configs = listOf(
            RuleSet(playerCount = 2, overTolerance = 0, scoringStrategy = ScoringStrategy.ExactCallBonus()),
            RuleSet(playerCount = 3, mustFollowSuit = false, mustBeatCurrentWinner = false),
            RuleSet(playerCount = 4, overTolerance = 2, scoringStrategy = ScoringStrategy.FlatPoint),
            RuleSet(playerCount = 5, mustTrumpWhenVoid = false, scoringStrategy = ScoringStrategy.HighBidDouble()),
            RuleSet(
                playerCount = 6,
                underTolerance = 1,
                overTolerance = 3,
                scoringStrategy = ScoringStrategy.StandardDecimal,
            ),
        )
        for ((idx, rules) in configs.withIndex()) {
            val state = GameEngine.newMatch(rules, seed = 1001L + idx)
            val view = GameEngine.publicView(state, state.currentPlayerIndex)
            val features = RuleConditionedNet.extractFeatures(view, candidateCall = rules.minCall)
            assertEquals(RuleConditionedNet.FEATURE_COUNT, features.size)
            assertTrue("All features must be finite for $rules", features.all { it.isFinite() })
            val handOnes = (16 until 68).count { features[it] == 1f }
            assertEquals(view.viewerHand.size, handOnes)
            assertNull(RuleConditionedNet.predictValueDistributionOrNull(view))
            assertNull(RuleConditionedNet.predictPolicyLogitsOrNull(view))
        }
    }

    @Test
    fun interleavedPlayEvaluatorScoresAllLegalCandidatesFairly() {
        var state = GameEngine.newMatch(RuleSet(), seed = 4242L)
        val rng = DeterministicRng(4242L)
        while (state.phase == GamePhase.BIDDING) {
            val view = GameEngine.publicView(state, state.currentPlayerIndex)
            state = GameEngine.apply(state, HeuristicBaselineBot.chooseAction(view, rng))
        }
        val view = GameEngine.publicView(state, state.currentPlayerIndex)
        val tutor = TutorEngine(defaultCallRollouts = 48, defaultPlayWorlds = 40, defaultBudgetMs = 80L)
        val insight = tutor.advisePlay(view, seed = 999L)
        assertTrue(insight.topCandidates.isNotEmpty())
        assertTrue(insight.recommendedCard in insight.legalCards)
        assertTrue(insight.topCandidates.all { it.expectedScore.isFinite() })
    }

    @Test
    fun upgradedTutorOutscoresGreedyAndHeuristicBotsInDeterministicBenchmark() {
        val tutor = TutorEngine(defaultCallRollouts = 48, defaultPlayWorlds = 40, defaultBudgetMs = 60L)
        val rounds = 8
        var tutorTotal = 0.0
        var greedyTotal = 0.0
        var heuristicTotal = 0.0

        for (r in 0 until rounds) {
            val dealSeed = 7000L + r
            tutorTotal += playDuplicateSeat0(dealSeed) { view, step ->
                tutor.decide(view, seed = 8000L + r * 100L + step).first
            }
            greedyTotal += playDuplicateSeat0(dealSeed) { view, step ->
                GreedyBaselineBot.chooseAction(view, DeterministicRng(9000L + r * 100L + step))
            }
            heuristicTotal += playDuplicateSeat0(dealSeed) { view, step ->
                HeuristicBaselineBot.chooseAction(view, DeterministicRng(9000L + r * 100L + step))
            }
        }

        assertTrue(
            "Tutor ($tutorTotal) should outscore GreedyBaselineBot ($greedyTotal)",
            tutorTotal > greedyTotal,
        )
        assertTrue(
            "Tutor ($tutorTotal) should outscore HeuristicBaselineBot ($heuristicTotal)",
            tutorTotal > heuristicTotal,
        )
    }

    private fun playDuplicateSeat0(
        dealSeed: Long,
        seat0Policy: (com.spadewise.engine.PublicGameView, Int) -> GameAction,
    ): Double {
        var state = GameEngine.newMatch(RuleSet(), seed = dealSeed)
        val oppRng = DeterministicRng(dealSeed xor 0x5A5AL)
        while (state.phase == GamePhase.BIDDING || state.phase == GamePhase.PLAYING) {
            val seat = state.currentPlayerIndex
            val view = GameEngine.publicView(state, seat)
            val action = when (seat) {
                0 -> seat0Policy(view, state.events.size)
                1 -> HeuristicBaselineBot.chooseAction(view, oppRng)
                2 -> GreedyBaselineBot.chooseAction(view, oppRng)
                else -> RandomishBaselineBot.chooseAction(view, oppRng)
            }
            state = GameEngine.apply(state, action)
        }
        return state.cumulativeScores[0]
    }
}
