package com.spadewise.app

import com.spadewise.engine.GamePhase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shared multiplatform MVI state holder coordinating [GameSessionController] and [PreferencesRepository].
 * Used identically by Android (`SpadeWiseViewModel`) and Web (`Main.kt`).
 */
class SpadeWiseSessionHolder(
    private val prefs: PreferencesRepository,
    private val scope: CoroutineScope,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val controller = GameSessionController()
    private val _uiState = MutableStateFlow(controller.state)

    /** Immutable state stream observed by Compose on Android and Web. */
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            val saved = prefs.load()
            _uiState.value = controller.applyPersistedPreferences(
                skinId = saved.skinId,
                fourColorDeck = saved.fourColorDeck,
                reduceMotion = saved.reduceMotion,
                history = saved.matchHistory,
                locale = saved.locale,
                explanationLevel = saved.explanationLevel,
                aiDifficulty = saved.aiDifficulty,
            )
        }
    }

    /** Dispatches a single UI [intent], running AI/engine work on [computeDispatcher]. */
    fun onIntent(intent: AppIntent) {
        scope.launch {
            val prevHistorySize = controller.state.matchHistory.size
            val prevCompletedTricks = controller.state.gameState?.completedTricks?.size ?: 0
            val next = withContext(computeDispatcher) {
                controller.dispatch(intent)
            }
            _uiState.value = next
            persistIfChanged(intent, next, prevHistorySize)
            val trickJustCompleted = (next.gameState?.completedTricks?.size ?: 0) > prevCompletedTricks
            scheduleAutoStepIfNeeded(next, trickJustCompleted = trickJustCompleted)
        }
    }

    private suspend fun persistIfChanged(intent: AppIntent, next: AppUiState, prevHistorySize: Int) {
        when (intent) {
            is AppIntent.SelectSkin -> prefs.saveSkinId(next.skinId)
            is AppIntent.SetFourColorDeck -> prefs.saveFourColorDeck(next.fourColorDeck)
            is AppIntent.SetReduceMotion -> prefs.saveReduceMotion(next.reduceMotion)
            is AppIntent.SetLocale -> prefs.saveLocale(next.locale)
            is AppIntent.SetExplanationLevel -> prefs.saveExplanationLevel(next.explanationLevel)
            is AppIntent.SetAiDifficulty -> prefs.saveAiDifficulty(next.aiDifficulty)
            else -> Unit
        }
        if (next.matchHistory.size != prevHistorySize) {
            prefs.saveHistory(next.matchHistory)
        }
    }

    private fun scheduleAutoStepIfNeeded(current: AppUiState, trickJustCompleted: Boolean = false) {
        if (current.screen != AppScreen.TABLE ||
            current.quizComparison != null ||
            current.isDealingAnimationActive ||
            current.pendingDeckAction != null ||
            current.showMidGameRulesEditor
        ) {
            return
        }
        val gs = current.gameState ?: return
        if (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING) return
        val mode = current.seatModes.getOrElse(gs.currentPlayerIndex) { SeatControlMode.AI_OPPONENT }
        if (mode == SeatControlMode.AI_OPPONENT) {
            scope.launch {
                val pauseMs = when {
                    current.reduceMotion -> 80L
                    trickJustCompleted -> 1650L
                    else -> 420L
                }
                delay(pauseMs)
                val latest = controller.state
                if (latest.screen == AppScreen.TABLE &&
                    latest.gameState === gs &&
                    latest.quizComparison == null &&
                    !latest.isDealingAnimationActive &&
                    latest.pendingDeckAction == null &&
                    !latest.showMidGameRulesEditor
                ) {
                    onIntent(AppIntent.StepBotOrTutor)
                }
            }
        }
    }
}
