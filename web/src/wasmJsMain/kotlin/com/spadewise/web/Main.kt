package com.spadewise.web

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.spadewise.app.MatchRecord
import com.spadewise.app.PersistedSettings
import com.spadewise.app.PreferencesRepository
import com.spadewise.app.SpadeWiseAppRoot
import com.spadewise.app.SpadeWiseSessionHolder
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.SkinRegistry
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Browser `localStorage`-backed [PreferencesRepository] for 100% offline Web persistence.
 */
private class WebPreferencesStore : PreferencesRepository {
    override suspend fun load(): PersistedSettings {
        val storage = window.localStorage
        val skinId = storage.getItem(KEY_SKIN_ID) ?: SkinRegistry.defaultSkin.id
        val fourColor = storage.getItem(KEY_FOUR_COLOR) == "true"
        val reduceMotion = storage.getItem(KEY_REDUCE_MOTION) == "true"
        val locale = storage.getItem(KEY_LOCALE)?.let { code ->
            ExplanationLocale.entries.firstOrNull { it.name == code }
        } ?: ExplanationLocale.EN
        val history = PreferencesRepository.decodeHistory(storage.getItem(KEY_HISTORY).orEmpty())
        return PersistedSettings(
            skinId = skinId,
            fourColorDeck = fourColor,
            reduceMotion = reduceMotion,
            locale = locale,
            matchHistory = history,
        )
    }

    override suspend fun saveSkinId(skinId: String) {
        window.localStorage.setItem(KEY_SKIN_ID, skinId)
    }

    override suspend fun saveFourColorDeck(enabled: Boolean) {
        window.localStorage.setItem(KEY_FOUR_COLOR, enabled.toString())
    }

    override suspend fun saveReduceMotion(enabled: Boolean) {
        window.localStorage.setItem(KEY_REDUCE_MOTION, enabled.toString())
    }

    override suspend fun saveLocale(locale: ExplanationLocale) {
        window.localStorage.setItem(KEY_LOCALE, locale.name)
    }

    override suspend fun saveHistory(records: List<MatchRecord>) {
        window.localStorage.setItem(KEY_HISTORY, PreferencesRepository.encodeHistory(records))
    }

    companion object {
        private const val KEY_SKIN_ID = "spadewise_skin_id"
        private const val KEY_FOUR_COLOR = "spadewise_four_color_deck"
        private const val KEY_REDUCE_MOTION = "spadewise_reduce_motion"
        private const val KEY_LOCALE = "spadewise_locale"
        private const val KEY_HISTORY = "spadewise_match_history"
    }
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val holder = SpadeWiseSessionHolder(
        prefs = WebPreferencesStore(),
        scope = appScope,
        computeDispatcher = Dispatchers.Default,
    )

    document.getElementById("loading-splash")?.remove()
    ComposeViewport(document.body!!) {
        val state by holder.uiState.collectAsState()
        SpadeWiseAppRoot(
            state = state,
            onIntent = holder::onIntent,
        )
    }
}
