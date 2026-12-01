package com.spadewise.app

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.PlayDirection
import com.spadewise.engine.RuleSet
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.SkinRegistry
import com.spadewise.tutor.TutorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gate G4: 10,000-game headless fuzz with random UI-level [AppIntent] actions, 0 exceptions.
 */
class AppFuzzTest {

    @Test
    fun `gate G4 10000 headless games with random UI-level intents complete with zero exceptions`() {
        val fastTutor = TutorEngine(defaultCallRollouts = 8, defaultPlayWorlds = 8, defaultBudgetMs = 20L)
        var completedGames = 0
        var totalIntentsDispatched = 0L

        for (gameIdx in 0 until 10_000) {
            val result = runFuzzedGame(gameIdx, fastTutor)
            if (result.reachedMatchOver) completedGames++
            totalIntentsDispatched += result.intentsDispatched
        }

        assertEquals("All 10,000 fuzzed games must reach MATCH_OVER cleanly", 10_000, completedGames)
        assertTrue("Expected > 500,000 UI intents processed", totalIntentsDispatched > 500_000L)
    }

    private data class FuzzResult(val reachedMatchOver: Boolean, val intentsDispatched: Long)

    private fun runFuzzedGame(gameIdx: Int, fastTutor: TutorEngine): FuzzResult {
        val rng = DeterministicRng(0xF022_0000L + gameIdx * 97L)
        val n = 2 + (gameIdx % 5)
        val rules = buildFuzzRules(gameIdx, n)
        val controller = GameSessionController(tutorEngine = fastTutor, animateDeals = false)
        configureMatch(controller, gameIdx, rules, rng)
        var dispatched = 8L
        var safety = 0
        var finished = false
        while (!finished && safety++ < 300) {
            val st = controller.state
            val gs = st.gameState
            assertNotNull(gs)
            if (gs!!.phase == GamePhase.MATCH_OVER) {
                dispatched += maybeExerciseReview(controller, gameIdx)
                finished = true
            } else {
                dispatched += stepFuzzController(controller, st, gs, n, rng)
            }
        }
        return FuzzResult(reachedMatchOver = finished, intentsDispatched = dispatched)
    }

    private fun buildFuzzRules(gameIdx: Int, n: Int): RuleSet = RuleSet(
        playerCount = n,
        startingPlayerIndex = gameIdx % n,
        direction = if ((gameIdx and 1) == 0) PlayDirection.CLOCKWISE else PlayDirection.ANTICLOCKWISE,
        underTolerance = gameIdx % 4,
        overTolerance = (gameIdx / 4) % 4,
        gameEndCondition = GameEndCondition.BestOfRounds(1),
        redealEnabled = (gameIdx % 5) == 0,
        mustFollowSuit = (gameIdx % 11) != 0,
        mustTrumpWhenVoid = (gameIdx % 13) != 0,
        mustBeatCurrentWinner = (gameIdx % 17) != 0,
    )

    private fun configureMatch(
        controller: GameSessionController,
        gameIdx: Int,
        rules: RuleSet,
        rng: DeterministicRng,
    ) {
        val skins = SkinRegistry.allSkins
        val modes = LearningMode.entries
        controller.dispatch(AppIntent.SelectSkin(skins[gameIdx % skins.size].id))
        controller.dispatch(AppIntent.UpdateRuleSet(rules))
        controller.dispatch(AppIntent.UpdateSeed(50_000L + gameIdx))
        controller.dispatch(AppIntent.SelectUserSeat(rng.nextInt(rules.playerCount)))
        controller.dispatch(AppIntent.SetLearningMode(modes[gameIdx % modes.size]))
        controller.dispatch(AppIntent.SetFourColorDeck((gameIdx and 1) == 1))
        controller.dispatch(AppIntent.SetReduceMotion((gameIdx and 2) == 2))
        controller.dispatch(AppIntent.StartMatch)
    }

    private fun maybeExerciseReview(controller: GameSessionController, gameIdx: Int): Long {
        if (gameIdx % 100 != 0) return 0L
        controller.dispatch(AppIntent.OpenReview)
        controller.dispatch(AppIntent.SetReviewFilter(ReviewFilter.BLUNDERS))
        controller.dispatch(AppIntent.NavigateBack)
        return 3L
    }

    private fun stepFuzzController(
        controller: GameSessionController,
        st: AppUiState,
        gs: com.spadewise.engine.GameState,
        n: Int,
        rng: DeterministicRng,
    ): Long {
        if (rng.nextInt(12) == 0) {
            return dispatchNoiseIntent(controller, st, n, rng)
        }
        if (st.quizComparison != null) {
            controller.dispatch(AppIntent.ConfirmQuizPlay)
            return 1L
        }
        dispatchPhaseAction(controller, st, gs, rng)
        return 1L
    }

    private fun dispatchNoiseIntent(
        controller: GameSessionController,
        st: AppUiState,
        n: Int,
        rng: DeterministicRng,
    ): Long {
        val skins = SkinRegistry.allSkins
        val seatModes = SeatControlMode.entries
        val locales = ExplanationLocale.entries
        val nextLocale = locales[(st.locale.ordinal + 1) % locales.size]
        val noise = when (rng.nextInt(11)) {
            0 -> AppIntent.SelectSkin(skins[rng.nextInt(skins.size)].id)
            1 -> AppIntent.ToggleScoreboard
            2 -> AppIntent.SetFourColorDeck(!st.fourColorDeck)
            3 -> AppIntent.SetLocale(nextLocale)
            4 -> AppIntent.OpenGlossary
            5 -> AppIntent.NavigateBack
            6 -> AppIntent.UpdateSeatMode(rng.nextInt(n), seatModes[rng.nextInt(seatModes.size)])
            7 -> AppIntent.ToggleTableMenu
            8 -> AppIntent.ToggleDetailedMath
            9 -> AppIntent.ToggleCustomizeRules
            else -> AppIntent.TapHandCard(Card.fromId(rng.nextInt(Card.DECK_SIZE)))
        }
        controller.dispatch(noise)
        var count = 1L
        if (controller.state.screen != AppScreen.TABLE) {
            controller.dispatch(AppIntent.NavigateBack)
            count++
        }
        return count
    }

    private fun dispatchPhaseAction(
        controller: GameSessionController,
        st: AppUiState,
        gs: com.spadewise.engine.GameState,
        rng: DeterministicRng,
    ) {
        when (gs.phase) {
            GamePhase.BIDDING -> {
                val seat = gs.currentPlayerIndex
                if (st.seatModes[seat] == SeatControlMode.HUMAN) {
                    val range = GameEngine.legalCalls(gs)
                    val call = range.first + rng.nextInt(range.last - range.first + 1)
                    controller.dispatch(AppIntent.SubmitCall(call))
                } else {
                    controller.dispatch(AppIntent.StepBotOrTutor)
                }
            }
            GamePhase.PLAYING -> {
                val seat = gs.currentPlayerIndex
                if (st.seatModes[seat] == SeatControlMode.HUMAN) {
                    val legal = GameEngine.legalMoves(gs, seat)
                    controller.dispatch(AppIntent.TapHandCard(legal[rng.nextInt(legal.size)]))
                } else {
                    controller.dispatch(AppIntent.StepBotOrTutor)
                }
            }
            GamePhase.ROUND_OVER -> controller.dispatch(AppIntent.StartNextRound)
            GamePhase.MATCH_OVER -> Unit
        }
    }

    @Test
    fun `preferences history encoder round-trips cleanly`() {
        val sample = listOf(
            MatchRecord(
                seed = 123L,
                playerCount = 4,
                userSeat = 0,
                userScore = 14.3,
                wonMatch = true,
                roundsPlayed = 5,
            ),
            MatchRecord(
                seed = 456L,
                playerCount = 5,
                userSeat = 2,
                userScore = -3.0,
                wonMatch = false,
                roundsPlayed = 3,
            ),
        )
        val encoded = PreferencesRepository.encodeHistory(sample)
        assertEquals(sample, PreferencesRepository.decodeHistory(encoded))
        assertEquals(emptyList<MatchRecord>(), PreferencesRepository.decodeHistory(""))
    }
}
