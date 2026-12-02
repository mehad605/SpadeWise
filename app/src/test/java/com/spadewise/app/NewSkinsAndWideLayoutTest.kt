package com.spadewise.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.RuleSet
import com.spadewise.tutor.TutorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies the Grand Salon Felt & Lamplight Night Table skins, the segmented TrickCounterRail,
 * responsive wide-screen Coach sidecar placement & collapse, and Quiz no-leak guard.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class NewSkinsAndWideLayoutTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `phone flow selects salon and lamplight skins and displays trick counter rail without sidecar`() {
        val controller = newController(learningMode = LearningMode.COACH)
        var uiState by mutableStateOf(controller.state)
        composeRule.setContent {
            SpadeWiseAppRoot(state = uiState, onIntent = { uiState = controller.dispatch(it) })
        }

        composeRule.onNodeWithTag("skin_option_grand_salon_felt").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("grand_salon_felt", uiState.skinId)

        composeRule.onNodeWithTag("skin_option_lamplight_night_table").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("lamplight_night_table", uiState.skinId)

        composeRule.onNodeWithTag("btn_start_match_top").performClick()
        composeRule.waitForIdle()
        assertEquals(AppScreen.TABLE, uiState.screen)

        composeRule.onNodeWithTag("trick_counter_rail").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("wide_coach_side_panel").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("btn_why_tutor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tutor_insight_drawer").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-mdpi")
    fun `wide layout renders coach sidecar left or right per skin and toggles cleanly`() {
        val controller = newController(skinId = "grand_salon_felt", learningMode = LearningMode.COACH)
        var uiState by mutableStateOf(controller.state)
        composeRule.setContent {
            SpadeWiseAppRoot(state = uiState, onIntent = { uiState = controller.dispatch(it) })
        }

        composeRule.onNodeWithTag("btn_start_match_top").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wide_coach_side_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("coach_panel_right").assertIsDisplayed()
        composeRule.onNodeWithTag("trick_counter_rail").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("tutor_insight_drawer").fetchSemanticsNodes().isEmpty())

        val rightPanelLeft = composeRule.onNodeWithTag("wide_coach_side_panel").getBoundsInRoot().left
        val tableHeaderLeft = composeRule.onNodeWithTag("table_round_status").getBoundsInRoot().left
        assertTrue(
            "Expected right-hand sidecar left ($rightPanelLeft) > header left ($tableHeaderLeft)",
            rightPanelLeft > tableHeaderLeft,
        )

        composeRule.onNodeWithTag("btn_collapse_wide_coach").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("wide_coach_side_panel").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("btn_why_tutor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wide_coach_side_panel").assertIsDisplayed()

        assertTrue(composeRule.onAllNodesWithTag("btn_why_tutor").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("btn_collapse_wide_coach").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("wide_coach_side_panel").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("btn_why_tutor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wide_coach_side_panel").assertIsDisplayed()

        composeRule.runOnIdle {
            uiState = controller.dispatch(AppIntent.SelectSkin("lamplight_night_table"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wide_coach_side_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("coach_panel_left").assertIsDisplayed()
        val leftPanelLeft = composeRule.onNodeWithTag("wide_coach_side_panel").getBoundsInRoot().left
        val tableHeaderAfterLeft = composeRule.onNodeWithTag("table_round_status").getBoundsInRoot().left
        assertTrue(
            "Expected left-hand sidecar left ($leftPanelLeft) < header left ($tableHeaderAfterLeft)",
            leftPanelLeft < tableHeaderAfterLeft,
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-mdpi")
    fun `wide layout quiz guard hides coach insight and ev tables until user submits move`() {
        val controller = newController(skinId = "grand_salon_felt", learningMode = LearningMode.QUIZ)
        var uiState by mutableStateOf(controller.state)
        composeRule.setContent {
            SpadeWiseAppRoot(state = uiState, onIntent = { uiState = controller.dispatch(it) })
        }

        composeRule.onNodeWithTag("btn_start_match_top").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wide_coach_side_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("wide_coach_quiz_guard").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("tutor_call_ev_table").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("tutor_card_ev_table").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("tutor_headline").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("active_level_explanation_card").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("bid_call_2").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tutor_call_ev_table").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("wide_coach_quiz_guard").fetchSemanticsNodes().isEmpty())
    }

    private fun newController(
        skinId: String = "classic_gold_foil",
        learningMode: LearningMode = LearningMode.COACH,
    ): GameSessionController = GameSessionController(
        tutorEngine = TutorEngine(defaultCallRollouts = 16, defaultPlayWorlds = 16, defaultBudgetMs = 40L),
        initialState = AppUiState(
            skinId = skinId,
            ruleSet = RuleSet(
                playerCount = 4,
                startingPlayerIndex = 0,
                gameEndCondition = GameEndCondition.BestOfRounds(1),
            ),
            reduceMotion = true,
            learningMode = learningMode,
        ),
        animateDeals = false,
    )
}
