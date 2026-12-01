package com.spadewise.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.GamePhase
import com.spadewise.engine.RuleConflictKind
import com.spadewise.engine.RuleRepairAction
import com.spadewise.engine.RuleSet
import com.spadewise.explain.ExplanationLevel
import com.spadewise.explain.ExplanationLocale
import com.spadewise.tutor.TutorEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end tests covering 3-level explanations + tooltips + Quiz guard (A1),
 * mid-game rule editing (A2), reshuffle/redeal (A3), and deal animation lockout/skip (A4).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class NewFeaturesFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `explanation level persists across sessions and step tap updates highlights`() = runTest {
        val fakePrefs = FakePrefsRepo()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val holder = SpadeWiseSessionHolder(
            prefs = fakePrefs,
            scope = TestScope(dispatcher),
            computeDispatcher = dispatcher,
        )
        advanceUntilIdle()

        holder.onIntent(AppIntent.SetExplanationLevel(ExplanationLevel.EXPLAIN_NEW))
        advanceUntilIdle()
        assertEquals(ExplanationLevel.EXPLAIN_NEW, fakePrefs.savedLevel)

        val reloadedHolder = SpadeWiseSessionHolder(
            prefs = fakePrefs,
            scope = TestScope(dispatcher),
            computeDispatcher = dispatcher,
        )
        advanceUntilIdle()
        assertEquals(ExplanationLevel.EXPLAIN_NEW, reloadedHolder.uiState.value.explanationLevel)

        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 12, defaultPlayWorlds = 12, defaultBudgetMs = 40L),
            initialState = AppUiState(explanationLevel = ExplanationLevel.EXPLAIN_NEW),
            animateDeals = false,
        )
        controller.dispatch(AppIntent.StartMatch)
        val afterStep = controller.dispatch(AppIntent.SelectMathStep(2))
        assertEquals(2, afterStep.selectedMathStepIndex)
        assertTrue(afterStep.highlightedStepCards.isNotEmpty())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `ui switches 3 explanation levels opens worked example cheat card and keyboard tooltips`() {
        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 16, defaultPlayWorlds = 16, defaultBudgetMs = 40L),
            initialState = AppUiState(
                ruleSet = RuleSet(playerCount = 4, startingPlayerIndex = 0),
                reduceMotion = true,
                learningMode = LearningMode.COACH,
            ),
        )
        var uiState by mutableStateOf(controller.state)
        composeRule.setContent {
            SpadeWiseAppRoot(state = uiState, onIntent = { uiState = controller.dispatch(it) })
        }

        composeRule.onNodeWithTag("btn_start_match_top").performClick()
        composeRule.waitForIdle()
        assertFalse(uiState.isDealingAnimationActive)

        composeRule.onNodeWithTag("btn_why_tutor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("level_chip_explain_new").performClick()
        composeRule.waitForIdle()
        assertEquals(ExplanationLevel.EXPLAIN_NEW, uiState.explanationLevel)

        composeRule.onNodeWithTag("math_step_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(uiState.highlightedStepCards.isNotEmpty())

        composeRule.onNodeWithTag("btn_toggle_worked_example").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("worked_deck_example_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("worked_deck_suit_rows").performScrollTo().assertIsDisplayed()

        // Keyboard focus + Enter opens glossary tooltip; Escape dismisses
        val hasTrumpChip = composeRule.onAllNodesWithTag(
            "glossary_tooltip_chip_trump",
        ).fetchSemanticsNodes().isNotEmpty()
        if (hasTrumpChip) {
            composeRule.onNodeWithTag("glossary_tooltip_chip_trump").performScrollTo().requestFocus().performKeyInput {
                pressKey(Key.Enter)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("glossary_tooltip_popup").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("glossary_tooltip_chip_trump").performKeyInput {
                pressKey(Key.Escape)
            }
            composeRule.waitForIdle()
            assertNull(uiState.activeTooltipTermId)
        }

        composeRule.onNodeWithTag("level_chip_table_math").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ExplanationLevel.TABLE_MATH, uiState.explanationLevel)
        composeRule.onNodeWithTag("btn_open_cheat_card").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cheat_card_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_close_cheat_card").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `quiz mode never leaks insight or explanation before user submits decision`() {
        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 12, defaultPlayWorlds = 12, defaultBudgetMs = 40L),
            initialState = AppUiState(learningMode = LearningMode.QUIZ),
            animateDeals = false,
        )
        controller.dispatch(AppIntent.StartMatch)
        assertNull(controller.state.activeInsight)
        assertNull(controller.state.activeExplanation)

        controller.dispatch(AppIntent.ToggleTutorDrawer)
        assertNull(controller.state.activeInsight)
        assertNull(controller.state.activeExplanation)

        val afterBid = controller.dispatch(AppIntent.SubmitCall(2))
        assertNotNull(afterBid.quizComparison)
        assertNotNull(afterBid.activeExplanation)

        controller.dispatch(AppIntent.ConfirmQuizPlay)
        // Switching back to Coach then Quiz immediately clears any previous insight
        controller.dispatch(AppIntent.SetLearningMode(LearningMode.COACH))
        val backToQuiz = controller.dispatch(AppIntent.SetLearningMode(LearningMode.QUIZ))
        assertNull(backToQuiz.activeInsight)
        assertNull(backToQuiz.activeExplanation)
    }

    @Test
    fun `mid game rule editor updates rules detects conflicts and supports repair actions`() {
        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 12, defaultPlayWorlds = 12, defaultBudgetMs = 40L),
            initialState = AppUiState(
                ruleSet = RuleSet(playerCount = 4, startingPlayerIndex = 0, overTolerance = 3),
                reduceMotion = true,
            ),
        )
        var uiState by mutableStateOf(controller.state)
        composeRule.setContent {
            SpadeWiseAppRoot(state = uiState, onIntent = { uiState = controller.dispatch(it) })
        }

        composeRule.onNodeWithTag("btn_start_match_top").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_table_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_mid_game_rules").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mid_game_rules_overlay").assertIsDisplayed()

        composeRule.onNodeWithTag("over_tol_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("btn_apply_mid_game_rules").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, uiState.ruleSet.overTolerance)
        assertEquals(0, uiState.gameState!!.ruleSet.overTolerance)
        composeRule.onNodeWithTag("rule_change_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_dismiss_rule_banner").performClick()
        composeRule.waitForIdle()
        assertNull(uiState.ruleChangeBanner)

        // Conflict path: changing playerCount offers APPLY_NEXT_ROUND or REDEAL_NOW_WITH_NEW_RULES
        controller.dispatch(AppIntent.OpenMidGameRulesEditor)
        val draft5 = uiState.ruleSet.copy(playerCount = 5, maxCall = 10)
        val planState = controller.dispatch(AppIntent.UpdateMidGameRuleDraft(draft5))
        assertTrue(planState.midGameRulePlan!!.conflicts.any { it.kind == RuleConflictKind.PLAYER_COUNT_CHANGED })

        val nextRoundState = controller.dispatch(
            AppIntent.ApplyMidGameRules(
                mapOf(RuleConflictKind.PLAYER_COUNT_CHANGED to RuleRepairAction.APPLY_NEXT_ROUND),
            ),
        )
        assertEquals(4, nextRoundState.gameState!!.ruleSet.playerCount)
        assertEquals(5, nextRoundState.gameState!!.pendingNextRoundRules?.playerCount)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `reshuffle remaining and redeal round dialogs preserve invariants`() {
        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 12, defaultPlayWorlds = 12, defaultBudgetMs = 40L),
            initialState = AppUiState(
                ruleSet = RuleSet(
                    playerCount = 4,
                    startingPlayerIndex = 0,
                    gameEndCondition = GameEndCondition.BestOfRounds(3),
                ),
                reduceMotion = true,
            ),
            animateDeals = false,
        )
        var uiState by mutableStateOf(controller.state)
        composeRule.setContent {
            SpadeWiseAppRoot(state = uiState, onIntent = { uiState = controller.dispatch(it) })
        }

        uiState = controller.dispatch(AppIntent.StartMatch)
        uiState = controller.dispatch(AppIntent.SubmitCall(2))
        repeat(3) { uiState = controller.dispatch(AppIntent.StepBotOrTutor) }
        assertEquals(GamePhase.PLAYING, uiState.gameState!!.phase)
        val beforeCalls = uiState.gameState!!.calls
        val handSizeBefore = uiState.gameState!!.hands[0].size

        composeRule.onNodeWithTag("btn_table_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_deck_reshuffle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deck_confirm_dialog").assertIsDisplayed()
        // Escape key cancels deck confirmation dialog cleanly without dismissing via scrim
        composeRule.onNodeWithTag("btn_cancel_deck_action").requestFocus().performKeyInput {
            pressKey(Key.Escape)
        }
        composeRule.waitForIdle()
        assertNull(uiState.pendingDeckAction)

        composeRule.onNodeWithTag("btn_table_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_deck_reshuffle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deck_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_confirm_deck_action").performClick()
        composeRule.waitForIdle()

        assertEquals(beforeCalls, uiState.gameState!!.calls)
        assertEquals(handSizeBefore, uiState.gameState!!.hands[0].size)
        assertEquals(52, uiState.gameState!!.hands.sumOf { it.size })

        uiState = controller.dispatch(AppIntent.RequestDeckAction(DeckActionKind.REDEAL_ROUND))
        uiState = controller.dispatch(AppIntent.ConfirmDeckAction)
        assertEquals(GamePhase.BIDDING, uiState.gameState!!.phase)
        assertTrue(uiState.gameState!!.calls.all { it == null })
        assertTrue(uiState.gameState!!.tricksWon.all { it == 0 })
        assertEquals(52, uiState.gameState!!.hands.sumOf { it.size })
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `deal animation locks gameplay intents and skips cleanly via Skip or Escape from frame 0`() {
        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 12, defaultPlayWorlds = 12, defaultBudgetMs = 40L),
            initialState = AppUiState(
                ruleSet = RuleSet(playerCount = 4, startingPlayerIndex = 0),
                reduceMotion = false,
            ),
            animateDeals = true,
        )
        var uiState by mutableStateOf(controller.state)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SpadeWiseAppRoot(state = uiState, onIntent = { uiState = controller.dispatch(it) })
        }

        uiState = controller.dispatch(AppIntent.StartMatch)
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue(uiState.isDealingAnimationActive)

        // Blocked while animation is active (including ApplyMidGameRules)
        uiState = controller.dispatch(AppIntent.SubmitCall(2))
        assertTrue(uiState.gameState!!.calls.all { it == null })
        uiState = controller.dispatch(AppIntent.StepBotOrTutor)
        assertTrue(uiState.gameState!!.calls.all { it == null })
        uiState = controller.dispatch(AppIntent.ApplyMidGameRules())
        assertTrue(uiState.isDealingAnimationActive)

        // Frame-0 Escape skip unlocks immediately
        composeRule.onNodeWithTag("shuffle_deal_overlay").requestFocus().performKeyInput {
            pressKey(Key.Escape)
        }
        composeRule.mainClock.advanceTimeByFrame()
        assertFalse(uiState.isDealingAnimationActive)

        // Idempotent skip + unlocked gameplay works
        uiState = controller.dispatch(AppIntent.SkipDealAnimation)
        uiState = controller.dispatch(AppIntent.SubmitCall(2))
        assertEquals(2, uiState.gameState!!.calls[0])

        // Reduce motion finishes <= 350ms
        uiState = controller.dispatch(AppIntent.SetReduceMotion(true))
        uiState = controller.dispatch(AppIntent.RequestDeckAction(DeckActionKind.REDEAL_ROUND))
        uiState = controller.dispatch(AppIntent.ConfirmDeckAction)
        assertTrue(uiState.isDealingAnimationActive)
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.mainClock.advanceTimeByFrame()
        assertFalse(uiState.isDealingAnimationActive)
    }

    private class FakePrefsRepo : PreferencesRepository {
        var savedLevel: ExplanationLevel = ExplanationLevel.QUICK
        override suspend fun load(): PersistedSettings = PersistedSettings(explanationLevel = savedLevel)
        override suspend fun saveSkinId(skinId: String) = Unit
        override suspend fun saveFourColorDeck(enabled: Boolean) = Unit
        override suspend fun saveReduceMotion(enabled: Boolean) = Unit
        override suspend fun saveLocale(locale: ExplanationLocale) = Unit
        override suspend fun saveExplanationLevel(level: ExplanationLevel) {
            savedLevel = level
        }
        override suspend fun saveHistory(records: List<MatchRecord>) = Unit
    }
}
