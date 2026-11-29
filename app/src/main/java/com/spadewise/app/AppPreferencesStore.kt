package com.spadewise.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.SkinRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.spadeWiseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "spadewise_prefs",
)

/**
 * Snapshot of locally persisted offline user settings and match history.
 */
data class PersistedSettings(
    val skinId: String = SkinRegistry.defaultSkin.id,
    val fourColorDeck: Boolean = false,
    val reduceMotion: Boolean = false,
    val locale: ExplanationLocale = ExplanationLocale.EN,
    val matchHistory: List<MatchRecord> = emptyList(),
)

/**
 * Offline DataStore Preferences repository for skin selection, language, accessibility toggles, and history.
 */
class AppPreferencesStore(private val context: Context) {

    /** Cold stream of persisted settings and match history. */
    val settingsFlow: Flow<PersistedSettings> = context.spadeWiseDataStore.data.map { prefs ->
        val loc = prefs[KEY_LOCALE]?.let { code ->
            ExplanationLocale.entries.firstOrNull { it.name == code }
        } ?: ExplanationLocale.EN
        PersistedSettings(
            skinId = prefs[KEY_SKIN_ID] ?: SkinRegistry.defaultSkin.id,
            fourColorDeck = prefs[KEY_FOUR_COLOR] ?: false,
            reduceMotion = prefs[KEY_REDUCE_MOTION] ?: false,
            locale = loc,
            matchHistory = decodeHistory(prefs[KEY_HISTORY].orEmpty()),
        )
    }

    /** Saves the chosen skin ID. */
    suspend fun saveSkinId(skinId: String) {
        context.spadeWiseDataStore.edit { it[KEY_SKIN_ID] = skinId }
    }

    /** Saves the 4-colour deck preference. */
    suspend fun saveFourColorDeck(enabled: Boolean) {
        context.spadeWiseDataStore.edit { it[KEY_FOUR_COLOR] = enabled }
    }

    /** Saves the Reduce Motion preference. */
    suspend fun saveReduceMotion(enabled: Boolean) {
        context.spadeWiseDataStore.edit { it[KEY_REDUCE_MOTION] = enabled }
    }

    /** Saves the chosen app & explanation language. */
    suspend fun saveLocale(locale: ExplanationLocale) {
        context.spadeWiseDataStore.edit { it[KEY_LOCALE] = locale.name }
    }

    /** Saves compact match history records offline. */
    suspend fun saveHistory(records: List<MatchRecord>) {
        context.spadeWiseDataStore.edit { it[KEY_HISTORY] = encodeHistory(records) }
    }

    companion object {
        private val KEY_SKIN_ID = stringPreferencesKey("skin_id")
        private val KEY_FOUR_COLOR = booleanPreferencesKey("four_color_deck")
        private val KEY_REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        private val KEY_LOCALE = stringPreferencesKey("locale")
        private val KEY_HISTORY = stringPreferencesKey("match_history")

        internal fun encodeHistory(records: List<MatchRecord>): String = records.joinToString(";") { r ->
            "${r.seed},${r.playerCount},${r.userSeat},${r.userScore},${if (r.wonMatch) 1 else 0},${r.roundsPlayed}"
        }

        internal fun decodeHistory(raw: String): List<MatchRecord> {
            if (raw.isBlank()) return emptyList()
            return raw.split(";").mapNotNull { entry ->
                val p = entry.split(",")
                if (p.size != 6) return@mapNotNull null
                val seed = p[0].toLongOrNull() ?: return@mapNotNull null
                val players = p[1].toIntOrNull() ?: return@mapNotNull null
                val seat = p[2].toIntOrNull() ?: return@mapNotNull null
                val score = p[3].toDoubleOrNull() ?: return@mapNotNull null
                val won = p[4] == "1"
                val rounds = p[5].toIntOrNull() ?: return@mapNotNull null
                MatchRecord(seed, players, seat, score, won, rounds)
            }
        }
    }
}
