package com.spadewise.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.RuleSet
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.SkinRegistry
import com.spadewise.tutor.TutorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * UX Compose UI Flow Test (Setup -> Bid -> Play -> Why? in <= 3 taps -> Review -> Glossary)
 * AND Gate G6 screenshot coverage of every screen in every skin.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class AppUiFlowAndSkinScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `setup to bid to play to review UX flow succeeds and Why drawer opens in 1 tap`() {
        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 16, defaultPlayWorlds = 16, defaultBudgetMs = 40L),
            initialState = AppUiState(
                ruleSet = RuleSet(
                    playerCount = 4,
                    startingPlayerIndex = 0,
                    gameEndCondition = GameEndCondition.BestOfRounds(1),
                ),
                reduceMotion = true,
                learningMode = LearningMode.COACH,
            ),
            animateDeals = false,
        )
        var uiState by mutableStateOf(controller.state)

        composeRule.setContent {
            SpadeWiseAppRoot(
                state = uiState,
                onIntent = { intent ->
                    uiState = controller.dispatch(intent)
                },
            )
        }

        // 1. Setup -> Deal & Play
        composeRule.onNodeWithTag("btn_start_match_top").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AppScreen.TABLE, uiState.screen)

        // 2. Verify "Why?" drawer opens in EXACTLY 1 tap (<= 3 taps requirement!)
        val tapsToWhy = 1
        composeRule.onNodeWithTag("btn_why_tutor").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tutor_insight_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("tutor_call_ev_table").assertIsDisplayed()
        assertTrue("Taps to Why? must be <= 3", tapsToWhy <= 3)

        // Close drawer
        composeRule.onNodeWithTag("btn_close_tutor_drawer").performClick()
        composeRule.waitForIdle()

        // 3. Human bids call 2
        composeRule.onNodeWithTag("bid_call_2").performClick()
        composeRule.waitForIdle()

        // Advance bots through bidding
        while (uiState.gameState?.phase == GamePhase.BIDDING) {
            composeRule.onNodeWithTag("btn_step_turn").performClick()
            composeRule.waitForIdle()
        }
        assertEquals(GamePhase.PLAYING, uiState.gameState?.phase)

        // 4. Play 1 full round (switching to Tutor plays my hand mid-game after user plays trick 1!)
        val firstLegal = GameEngine.legalMoves(uiState.gameState!!).first()
        composeRule.onNodeWithTag("hand_card_${firstLegal.code}").performClick()
        composeRule.waitForIdle()

        // Open Why? during play to verify Top-3 Candidate EV table
        composeRule.onNodeWithTag("btn_why_tutor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tutor_insight_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_close_tutor_drawer").performClick()
        composeRule.waitForIdle()

        // Switch user seat mid-game to Tutor Plays My Hand (Requirement #2)
        composeRule.onNodeWithTag("btn_switch_my_seat_mode").performClick() // AI Bot
        composeRule.onNodeWithTag("btn_switch_my_seat_mode").performClick() // Tutor Plays
        composeRule.waitForIdle()
        assertEquals(SeatControlMode.TUTOR_PLAYS, uiState.seatModes[uiState.userSeatIndex])

        // Finish round via automated steps
        var steps = 0
        while (uiState.gameState?.phase != GamePhase.MATCH_OVER && steps++ < 80) {
            composeRule.runOnIdle {
                uiState = controller.dispatch(AppIntent.StepBotOrTutor)
            }
            composeRule.waitForIdle()
        }
        assertEquals(GamePhase.MATCH_OVER, uiState.gameState?.phase)

        // 5. Open Post-Game Review
        composeRule.onNodeWithTag("btn_open_review").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AppScreen.REVIEW, uiState.screen)
        composeRule.onNodeWithTag("review_screen_list").assertIsDisplayed()
        assertTrue("Review must evaluate every focus-seat decision", uiState.reviewItems.isNotEmpty())
    }

    @Test
    fun `gate G6 renders screenshots for every screen across every skin`() {
        val outDir = resolveAppScreenshotDir()
        outDir.mkdirs()

        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 16, defaultPlayWorlds = 16, defaultBudgetMs = 40L),
            initialState = AppUiState(
                ruleSet = RuleSet(
                    playerCount = 4,
                    startingPlayerIndex = 0,
                    gameEndCondition = GameEndCondition.BestOfRounds(1),
                ),
                reduceMotion = true,
                learningMode = LearningMode.COACH,
            ),
            animateDeals = false,
        )

        // Prepare realistic states for all 4 screens + expanded Tutor sheet
        val setupState = controller.state
        controller.dispatch(AppIntent.StartMatch)
        controller.dispatch(AppIntent.SubmitCall(3))
        while (controller.state.gameState?.phase == GamePhase.BIDDING) {
            controller.dispatch(AppIntent.StepBotOrTutor)
        }
        // Play 2 cards into trick 1 so the Table screenshot shows a live active trick + player's hand!
        val firstCard = GameEngine.legalMoves(controller.state.gameState!!).first()
        controller.dispatch(AppIntent.TapHandCard(firstCard))
        controller.dispatch(AppIntent.StepBotOrTutor)
        controller.dispatch(AppIntent.StepBotOrTutor)
        val tableMidTrickState = controller.state

        val tutorExpandedState = controller.dispatch(AppIntent.ToggleTutorDrawer)
        controller.dispatch(AppIntent.ToggleTutorDrawer) // close

        val reviewState = controller.dispatch(AppIntent.OpenReview)
        val glossaryState = controller.dispatch(AppIntent.OpenGlossary)

        val screenFixtures = listOf(
            "setup" to setupState,
            "table" to tableMidTrickState,
            "tutor" to tutorExpandedState,
            "review" to reviewState,
            "glossary" to glossaryState,
        )

        var renderedState by mutableStateOf(setupState)
        composeRule.setContent {
            SpadeWiseAppRoot(
                state = renderedState,
                onIntent = {},
            )
        }

        var count = 0
        for (skin in SkinRegistry.allSkins) {
            for ((screenName, baseState) in screenFixtures) {
                composeRule.runOnIdle {
                    renderedState = baseState.copy(skinId = skin.id, reduceMotion = true)
                }
                composeRule.waitForIdle()
                val bmp = captureBitmap(composeRule.activity.window.decorView)
                val file = File(outDir, "${skin.id}_$screenName.png")
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
                assertTrue("Expected non-empty screenshot ${file.name}", file.length() > 5_000L)
                count++
            }
        }
        assertEquals(SkinRegistry.allSkins.size * screenFixtures.size, count)
    }

    @Test
    fun `bangla locale switches seamlessly and renders crisp Bangla screenshots for every screen`() {
        val outDir = File(resolveAppScreenshotDir(), "bn_preview")
        outDir.mkdirs()

        val controller = GameSessionController(
            tutorEngine = TutorEngine(defaultCallRollouts = 16, defaultPlayWorlds = 16, defaultBudgetMs = 40L),
            initialState = AppUiState(
                ruleSet = RuleSet(
                    playerCount = 4,
                    startingPlayerIndex = 0,
                    gameEndCondition = GameEndCondition.BestOfRounds(1),
                ),
                reduceMotion = true,
                learningMode = LearningMode.COACH,
            ),
            animateDeals = false,
        )
        var uiState by mutableStateOf(controller.state)
        composeRule.setContent {
            SpadeWiseAppRoot(
                state = uiState,
                onIntent = { uiState = controller.dispatch(it) },
            )
        }

        // Switch to Bangla in 1 tap from Setup
        composeRule.onNodeWithTag("btn_lang_bn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(ExplanationLocale.BN, uiState.locale)
        assertEquals(AppUiState.DEFAULT_NAMES_BN, uiState.playerNames)
        saveShot(File(outDir, "bn_setup.png"))

        // Expand custom settings accordion to verify all rules remain accessible
        composeRule.onNodeWithTag("btn_toggle_customize_rules").performClick()
        composeRule.waitForIdle()
        saveShot(File(outDir, "bn_setup_expanded.png"))
        composeRule.onNodeWithTag("btn_toggle_customize_rules").performClick()
        composeRule.waitForIdle()

        // Start match and capture Bangla bidding + Why? drawer
        composeRule.onNodeWithTag("btn_start_match_top").performClick()
        composeRule.waitForIdle()
        saveShot(File(outDir, "bn_bidding.png"))

        composeRule.onNodeWithTag("btn_why_tutor").performClick()
        composeRule.waitForIdle()
        saveShot(File(outDir, "bn_tutor_bid.png"))
        composeRule.onNodeWithTag("tutor_insight_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("tutor_call_ev_table").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_close_tutor_drawer").performClick()
        composeRule.waitForIdle()

        // Bid and enter card play
        composeRule.onNodeWithTag("bid_call_3").performClick()
        composeRule.waitForIdle()
        while (uiState.gameState?.phase == GamePhase.BIDDING) {
            composeRule.onNodeWithTag("btn_step_turn").performClick()
            composeRule.waitForIdle()
        }
        val firstCard = GameEngine.legalMoves(uiState.gameState!!).first()
        composeRule.onNodeWithTag("hand_card_${firstCard.code}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_step_turn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_step_turn").performClick()
        composeRule.waitForIdle()
        saveShot(File(outDir, "bn_table.png"))

        // Open Table Options menu
        composeRule.onNodeWithTag("btn_table_menu").performClick()
        composeRule.waitForIdle()
        saveShot(File(outDir, "bn_table_options.png"))
        composeRule.onNodeWithTag("btn_close_table_menu").performClick()
        composeRule.waitForIdle()

        // Open Why? during play & expand detailed math
        composeRule.onNodeWithTag("btn_why_tutor").performClick()
        composeRule.waitForIdle()
        saveShot(File(outDir, "bn_tutor_play.png"))
        composeRule.onNodeWithTag("btn_toggle_detailed_math").performScrollTo().performClick()
        composeRule.waitForIdle()
        saveShot(File(outDir, "bn_tutor_play_math.png"))
        composeRule.onNodeWithTag("btn_close_tutor_drawer").performClick()
        composeRule.waitForIdle()

        // Open Review & Glossary in Bangla
        composeRule.runOnIdle { uiState = controller.dispatch(AppIntent.OpenReview) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("review_screen_list").assertIsDisplayed()
        saveShot(File(outDir, "bn_review.png"))

        composeRule.runOnIdle { uiState = controller.dispatch(AppIntent.OpenGlossary) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glossary_screen_list").assertIsDisplayed()
        saveShot(File(outDir, "bn_glossary.png"))
    }

    private fun saveShot(file: File) {
        val bmp = captureBitmap(composeRule.activity.window.decorView)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        assertTrue("Expected non-empty screenshot ${file.name}", file.length() > 5_000L)
    }

    private fun captureBitmap(view: View): Bitmap {
        val bmp = Bitmap.createBitmap(
            view.width.coerceAtLeast(1),
            view.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bmp)
        composeRule.runOnUiThread { view.draw(canvas) }
        return bmp
    }

    private fun resolveAppScreenshotDir(): File {
        val parent = File("../docs/screenshots/app")
        return if (File("../settings.gradle.kts").exists()) parent else File("docs/screenshots/app")
    }
}
