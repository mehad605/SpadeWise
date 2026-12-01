package com.spadewise.app

import com.spadewise.engine.Card
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.explain.ExplanationLocale
import com.spadewise.tutor.TutorEngine
import kotlin.math.round

/**
 * Pure helper routines extracted from [GameSessionController] for Quiz mode comparisons,
 * locale switching, call stamps, and match-completion record creation.
 */
internal object SessionQuizAndReview {
    private const val MAX_HISTORY: Int = 20

    fun reformatForLocale(current: AppUiState, locale: ExplanationLocale): AppUiState {
        val updatedNames = when {
            locale == ExplanationLocale.BN && current.playerNames == AppUiState.DEFAULT_NAMES ->
                AppUiState.DEFAULT_NAMES_BN
            locale != ExplanationLocale.BN && current.playerNames == AppUiState.DEFAULT_NAMES_BN ->
                AppUiState.DEFAULT_NAMES
            else -> current.playerNames
        }
        val namesSlice = updatedNames.take(current.ruleSet.playerCount)
        val formatted = if (current.learningMode == LearningMode.QUIZ && current.quizComparison == null) {
            null
        } else {
            current.activeInsight?.let {
                ExplanationBuilder.format(it, namesSlice, locale, level = current.explanationLevel)
            }
        }
        val withNames = current.copy(locale = locale, playerNames = updatedNames)
        val trickOutcome = withNames.gameState?.let {
            SessionRulesAndDeckOps.computeLastTrickOutcome(it, namesSlice, withNames)
        }
        return withNames.copy(
            activeExplanation = formatted,
            lastTrickOutcome = trickOutcome,
        )
    }

    fun buildCallStamp(action: GameAction, names: List<String>, current: AppUiState): String? = when (action) {
        is GameAction.PlaceCall -> {
            val seatName = names.getOrElse(action.playerIndex) { "Seat" }
            val str = UiStringsCatalog.forLocale(current.locale)
            if (current.locale == ExplanationLocale.BN) {
                str.digits("$seatName ${action.call} কল করেছে")
            } else {
                "$seatName called ${action.call}"
            }
        }
        is GameAction.PlayCard -> null
        else -> current.lastCallStampText
    }

    fun buildCallQuizState(
        current: AppUiState,
        gs: GameState,
        seat: Int,
        call: Int,
        seed: Long,
        tutorEngine: TutorEngine,
    ): AppUiState {
        val view = GameEngine.publicView(gs, seat)
        val insight = tutorEngine.adviseCall(view, seed)
        val bestEv = insight.callEvTable.first { it.call == insight.recommendedCall }.expectedScore
        val userEv = insight.callEvTable.firstOrNull { it.call == call }?.expectedScore ?: bestEv
        val names = current.playerNames.take(current.ruleSet.playerCount)
        val formatted = ExplanationBuilder.format(insight, names, current.locale, level = current.explanationLevel)
        return current.copy(
            activeInsight = insight,
            activeExplanation = formatted,
            quizComparison = QuizComparison(
                userAction = GameAction.PlaceCall(seat, call),
                tutorAction = GameAction.PlaceCall(seat, insight.recommendedCall),
                matchedTutor = call == insight.recommendedCall,
                evLoss = round2((bestEv - userEv).coerceAtLeast(0.0)),
                explanation = formatted,
            ),
        )
    }

    fun buildPlayQuizState(
        current: AppUiState,
        gs: GameState,
        seat: Int,
        card: Card,
        seed: Long,
        tutorEngine: TutorEngine,
    ): AppUiState {
        val view = GameEngine.publicView(gs, seat)
        val insight = tutorEngine.advisePlay(view, seed)
        val bestEv = insight.topCandidates.first().expectedScore
        val userEv = insight.topCandidates.firstOrNull { it.card == card }?.expectedScore ?: (bestEv - 0.5)
        val names = current.playerNames.take(current.ruleSet.playerCount)
        val formatted = ExplanationBuilder.format(insight, names, current.locale, level = current.explanationLevel)
        return current.copy(
            selectedCard = card,
            activeInsight = insight,
            activeExplanation = formatted,
            quizComparison = QuizComparison(
                userAction = GameAction.PlayCard(seat, card),
                tutorAction = GameAction.PlayCard(seat, insight.recommendedCard),
                matchedTutor = card == insight.recommendedCard,
                evLoss = round2((bestEv - userEv).coerceAtLeast(0.0)),
                explanation = formatted,
            ),
        )
    }

    fun appendMatchRecordIfFinished(current: AppUiState, prevGs: GameState, nextGs: GameState): List<MatchRecord> {
        if (nextGs.phase != GamePhase.MATCH_OVER || prevGs.phase == GamePhase.MATCH_OVER) {
            return current.matchHistory
        }
        val uSeat = current.userSeatIndex.coerceIn(0, nextGs.ruleSet.playerCount - 1)
        val record = MatchRecord(
            seed = nextGs.seed,
            playerCount = nextGs.ruleSet.playerCount,
            userSeat = uSeat,
            userScore = nextGs.cumulativeScores[uSeat],
            wonMatch = uSeat in nextGs.winnerIndices,
            roundsPlayed = nextGs.roundHistory.size,
        )
        return (listOf(record) + current.matchHistory).take(MAX_HISTORY)
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
