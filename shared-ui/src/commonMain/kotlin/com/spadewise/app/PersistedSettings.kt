package com.spadewise.app

import com.spadewise.explain.ExplanationLevel
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.SkinRegistry

/**
 * Snapshot of locally persisted offline user settings and match history.
 */
data class PersistedSettings(
    val skinId: String = SkinRegistry.defaultSkin.id,
    val fourColorDeck: Boolean = false,
    val reduceMotion: Boolean = false,
    val locale: ExplanationLocale = ExplanationLocale.EN,
    val explanationLevel: ExplanationLevel = ExplanationLevel.QUICK,
    val aiDifficulty: AiDifficulty = AiDifficulty.CLUB,
    val matchHistory: List<MatchRecord> = emptyList(),
)

/**
 * Platform-agnostic offline preferences repository (DataStore on Android, localStorage on Web).
 */
interface PreferencesRepository {
    suspend fun load(): PersistedSettings
    suspend fun saveSkinId(skinId: String)
    suspend fun saveFourColorDeck(enabled: Boolean)
    suspend fun saveReduceMotion(enabled: Boolean)
    suspend fun saveLocale(locale: ExplanationLocale)
    suspend fun saveExplanationLevel(level: ExplanationLevel) {}
    suspend fun saveAiDifficulty(difficulty: AiDifficulty) {}
    suspend fun saveHistory(records: List<MatchRecord>)

    companion object {
        fun encodeHistory(records: List<MatchRecord>): String = records.joinToString(";") { r ->
            "${r.seed},${r.playerCount},${r.userSeat},${r.userScore},${if (r.wonMatch) 1 else 0},${r.roundsPlayed}"
        }

        fun decodeHistory(raw: String): List<MatchRecord> {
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
