package com.spadewise.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spadewise.engine.GamePhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Unidirectional MVI ViewModel coordinating [GameSessionController] and offline [AppPreferencesStore].
 */
class SpadeWiseViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPreferencesStore(application.applicationContext)
    private val controller = GameSessionController()
    private val _uiState = MutableStateFlow(controller.state)

    /** Immutable state stream observed lifecycle-safely by Compose. */
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = prefs.settingsFlow.first()
            _uiState.value = controller.applyPersistedPreferences(
                skinId = saved.skinId,
                fourColorDeck = saved.fourColorDeck,
                reduceMotion = saved.reduceMotion,
                history = saved.matchHistory,
                locale = saved.locale,
            )
        }
    }

    /** Dispatches a single UI [intent] off the main thread when AI computation is involved. */
    fun onIntent(intent: AppIntent) {
        viewModelScope.launch {
            val prevHistorySize = controller.state.matchHistory.size
            val next = withContext(Dispatchers.Default) {
                controller.dispatch(intent)
            }
            _uiState.value = next
            persistIfChanged(intent, next, prevHistorySize)
            scheduleAutoStepIfNeeded(next)
        }
    }

    private suspend fun persistIfChanged(intent: AppIntent, next: AppUiState, prevHistorySize: Int) {
        when (intent) {
            is AppIntent.SelectSkin -> prefs.saveSkinId(next.skinId)
            is AppIntent.SetFourColorDeck -> prefs.saveFourColorDeck(next.fourColorDeck)
            is AppIntent.SetReduceMotion -> prefs.saveReduceMotion(next.reduceMotion)
            is AppIntent.SetLocale -> prefs.saveLocale(next.locale)
            else -> Unit
        }
        if (next.matchHistory.size != prevHistorySize) {
            prefs.saveHistory(next.matchHistory)
        }
    }

    private fun scheduleAutoStepIfNeeded(current: AppUiState) {
        if (current.screen != AppScreen.TABLE || current.quizComparison != null) return
        val gs = current.gameState ?: return
        if (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING) return
        val mode = current.seatModes.getOrElse(gs.currentPlayerIndex) { SeatControlMode.AI_OPPONENT }
        if (mode == SeatControlMode.AI_OPPONENT) {
            viewModelScope.launch {
                delay(if (current.reduceMotion) 60L else 260L)
                val latest = controller.state
                if (latest.screen == AppScreen.TABLE &&
                    latest.gameState === gs &&
                    latest.quizComparison == null
                ) {
                    onIntent(AppIntent.StepBotOrTutor)
                }
            }
        }
    }
}
