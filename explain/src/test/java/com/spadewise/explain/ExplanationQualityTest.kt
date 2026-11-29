package com.spadewise.explain

import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.RuleSet
import com.spadewise.tutor.BeliefState
import com.spadewise.tutor.TutorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplanationQualityTest {

    @Test
    fun `explanations cover all 5 required criteria and pass claims audit across 200 sampled decisions`() {
        val tutor = TutorEngine(defaultCallRollouts = 40, defaultPlayWorlds = 32, defaultBudgetMs = 120L)
        val names = listOf("You", "North", "East", "South", "West", "Seat 6")
        var checked = 0
        var passed = 0

        for (i in 0 until 40) {
            val n = 2 + (i % 5)
            val rules = RuleSet(
                playerCount = n,
                underTolerance = i % 2,
                overTolerance = 2,
                gameEndCondition = com.spadewise.engine.GameEndCondition.BestOfRounds(2),
            )
            val seed = 9_000L + i * 73L
            val rng = DeterministicRng(seed xor 0xAAAA_5555L)
            var state = GameEngine.newMatch(rules, seed)

            // Audit bidding decision for seat 0
            while (state.phase == GamePhase.BIDDING) {
                val seat = state.currentPlayerIndex
                val view = GameEngine.publicView(state, seat)
                if (seat == 0) {
                    val insight = tutor.adviseCall(view, seed + seat)
                    val formatted = ExplanationBuilder.format(insight, names.take(n), ExplanationLocale.EN)
                    val audit = ExplanationQualityAuditor.audit(BeliefState.fromPublicView(view), insight, formatted)
                    checked++
                    if (audit.passesAll) passed++
                    assertTrue("Bid audit failed: ${audit.failureReasons}", audit.passesAll)
                    // Also check BN and ES localizations render cleanly and pass audit
                    val bn = ExplanationBuilder.format(insight, names.take(n), ExplanationLocale.BN)
                    val bnAudit = ExplanationQualityAuditor.audit(BeliefState.fromPublicView(view), insight, bn)
                    assertTrue("Bangla bid audit failed: ${bnAudit.failureReasons}", bnAudit.passesAll)
                    assertTrue(bn.simpleReason.isNotBlank())
                    val es = ExplanationBuilder.format(insight, names.take(n), ExplanationLocale.ES)
                    assertTrue(es.headline.isNotBlank())
                    state = GameEngine.apply(state, GameAction.PlaceCall(seat, insight.recommendedCall))
                } else {
                    val range = GameEngine.legalCalls(state)
                    val bid = (range.first + rng.nextInt(range.last - range.first + 1)).coerceAtMost(4)
                    state = GameEngine.apply(state, GameAction.PlaceCall(seat, bid))
                }
            }

            // Audit 4 play decisions per game across early/mid/late tricks
            var playAuditsThisGame = 0
            while (state.phase == GamePhase.PLAYING) {
                val seat = state.currentPlayerIndex
                val legal = GameEngine.legalMoves(state)
                if (seat == 0 && playAuditsThisGame < 4) {
                    val view = GameEngine.publicView(state, seat)
                    val insight = tutor.advisePlay(view, seed + state.events.size)
                    val formatted = ExplanationBuilder.format(insight, names.take(n), ExplanationLocale.EN)
                    val audit = ExplanationQualityAuditor.audit(BeliefState.fromPublicView(view), insight, formatted)
                    checked++
                    if (audit.passesAll) passed++
                    assertTrue("Play audit failed: ${audit.failureReasons}", audit.passesAll)
                    playAuditsThisGame++
                    state = GameEngine.apply(state, GameAction.PlayCard(seat, insight.recommendedCard))
                } else {
                    state = GameEngine.apply(state, GameAction.PlayCard(seat, legal[rng.nextInt(legal.size)]))
                }
            }
        }

        assertTrue("Expected >= 200 audited decisions, got $checked", checked >= 200)
        assertEquals("All audited decisions must pass EXPLANATION_QUALITY", checked, passed)
    }

    @Test
    fun `glossary and post-game move review format cleanly in both locales`() {
        assertTrue(ExplanationBuilder.glossary(ExplanationLocale.EN).size >= 8)
        assertTrue(ExplanationBuilder.glossary(ExplanationLocale.BN).size >= 8)
        assertTrue(ExplanationBuilder.glossary(ExplanationLocale.ES).isNotEmpty())

        val rules = RuleSet(playerCount = 4, gameEndCondition = com.spadewise.engine.GameEndCondition.BestOfRounds(1))
        val initial = GameEngine.newMatch(rules, 555L)
        val rng = DeterministicRng(555L)
        var state = initial
        val actions = mutableListOf<GameAction>()
        while (state.phase != GamePhase.MATCH_OVER) {
            val action = when (state.phase) {
                GamePhase.BIDDING -> GameAction.PlaceCall(state.currentPlayerIndex, 2)
                GamePhase.PLAYING -> {
                    val legal = GameEngine.legalMoves(state)
                    GameAction.PlayCard(state.currentPlayerIndex, legal[rng.nextInt(legal.size)])
                }
                GamePhase.ROUND_OVER -> GameAction.StartNextRound
                GamePhase.MATCH_OVER -> break
            }
            actions += action
            state = GameEngine.apply(state, action)
        }
        val tutor = TutorEngine(defaultCallRollouts = 24, defaultPlayWorlds = 20, defaultBudgetMs = 60L)
        val reviews = tutor.reviewActions(initial, actions, focusSeat = 0, seed = 555L, budgetPerDecisionMs = 40L)
        assertEquals(1 + rules.handSize, reviews.size)
        val names = listOf("You", "N", "E", "S")
        reviews.forEach { review ->
            val en = ExplanationBuilder.formatReview(review, names, ExplanationLocale.EN)
            val bn = ExplanationBuilder.formatReview(review, names, ExplanationLocale.BN)
            val es = ExplanationBuilder.formatReview(review, names, ExplanationLocale.ES)
            assertTrue(en.isNotBlank())
            assertTrue(bn.isNotBlank())
            assertTrue(es.isNotBlank())
            assertTrue(review.evLoss >= 0.0)
        }
    }
}
