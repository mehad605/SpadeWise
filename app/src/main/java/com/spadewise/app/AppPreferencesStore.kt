package com.spadewise.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.spadewise.explain.ExplanationLevel
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.SkinRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.spadeWiseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "spadewise_prefs",
)

/**
 * Offline DataStore Preferences repository for Android.
 */
class AppPreferencesStore(private val context: Context) : PreferencesRepository {

    /** Cold stream of persisted settings and match history. */
    val settingsFlow: Flow<PersistedSettings> = context.spadeWiseDataStore.data.map { prefs ->
        val loc = prefs[KEY_LOCALE]?.let { code ->
            ExplanationLocale.entries.firstOrNull { it.name == code }
        } ?: ExplanationLocale.EN
        val level = prefs[KEY_EXPLANATION_LEVEL]?.let { code ->
            ExplanationLevel.entries.firstOrNull { it.name == code }
        } ?: ExplanationLevel.QUICK
        PersistedSettings(
            skinId = prefs[KEY_SKIN_ID] ?: SkinRegistry.defaultSkin.id,
            fourColorDeck = prefs[KEY_FOUR_COLOR] ?: false,
            reduceMotion = prefs[KEY_REDUCE_MOTION] ?: false,
            locale = loc,
            explanationLevel = level,
            matchHistory = PreferencesRepository.decodeHistory(prefs[KEY_HISTORY].orEmpty()),
        )
    }

    override suspend fun load(): PersistedSettings = settingsFlow.first()

    override suspend fun saveSkinId(skinId: String) {
        context.spadeWiseDataStore.edit { it[KEY_SKIN_ID] = skinId }
    }

    override suspend fun saveFourColorDeck(enabled: Boolean) {
        context.spadeWiseDataStore.edit { it[KEY_FOUR_COLOR] = enabled }
    }

    override suspend fun saveReduceMotion(enabled: Boolean) {
        context.spadeWiseDataStore.edit { it[KEY_REDUCE_MOTION] = enabled }
    }

    override suspend fun saveLocale(locale: ExplanationLocale) {
        context.spadeWiseDataStore.edit { it[KEY_LOCALE] = locale.name }
    }

    override suspend fun saveExplanationLevel(level: ExplanationLevel) {
        context.spadeWiseDataStore.edit { it[KEY_EXPLANATION_LEVEL] = level.name }
    }

    override suspend fun saveHistory(records: List<MatchRecord>) {
        context.spadeWiseDataStore.edit { it[KEY_HISTORY] = PreferencesRepository.encodeHistory(records) }
    }

    companion object {
        private val KEY_SKIN_ID = stringPreferencesKey("skin_id")
        private val KEY_FOUR_COLOR = booleanPreferencesKey("four_color_deck")
        private val KEY_REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        private val KEY_LOCALE = stringPreferencesKey("locale")
        private val KEY_EXPLANATION_LEVEL = stringPreferencesKey("explanation_level")
        private val KEY_HISTORY = stringPreferencesKey("match_history")
    }
}
