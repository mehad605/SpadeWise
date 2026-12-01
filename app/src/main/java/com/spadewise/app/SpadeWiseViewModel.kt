package com.spadewise.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Thin Android ViewModel delegating 100% of MVI state & tutor logic to [SpadeWiseSessionHolder].
 */
class SpadeWiseViewModel(application: Application) : AndroidViewModel(application) {
    private val holder = SpadeWiseSessionHolder(
        prefs = AppPreferencesStore(application.applicationContext),
        scope = viewModelScope,
    )

    val uiState: StateFlow<AppUiState> = holder.uiState

    fun onIntent(intent: AppIntent) = holder.onIntent(intent)
}
