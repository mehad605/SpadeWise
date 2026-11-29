package com.spadewise.app

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.skins.SkinRegistry
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.GreedyBaselineBot
import com.spadewise.tutor.HeuristicBaselineBot
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.RandomishBaselineBot
import com.spadewise.tutor.TutorEngine
import com.spadewise.tutor.TutorInsight
import kotlin.math.round

/**
 * Pure-Kotlin MVI session controller driving every screen and gameplay transition.
 *
 * Completely decoupled from Android UI frameworks so Gate G4 can fuzz 10,000 full games
 * via random UI-level [AppIntent] sequences with zero mocking and zero crashes.
 */
class GameSessionController(
    private val tutorEngine: TutorEngine = TutorEngine(),
    initialState: AppUiState = AppUiState(),
) {
    private var _state: AppUiState = initialState

    /** Current immutable UI state snapshot. */
    val state: AppUiState
        get() = _state

    /** Processes [intent] and returns the updated immutable [AppUiState]. */
    fun dispatch(intent: AppIntent): AppUiState {
        _state = reduce(_state, intent)
        return _state
    }

    /** Restores persisted user preferences on cold start. */
    fun applyPersistedPreferences(
        skinId: String,
        fourColorDeck: Boolean,
        reduceMotion: Boolean,
        history: List<MatchRecord>,
    ): AppUiState {
        _state = _state.copy(
            skinId = SkinRegistry.findById(skinId).id,
            fourColorDeck = fourColorDeck,
            reduceMotion = reduceMotion,
            matchHistory = history,
        )
        return _state
    }

    private fun reduce(current: AppUiState, intent: AppIntent): AppUiState = reduceSettingsIntent(current, intent)
        ?: reduceGameplayIntent(current, intent)
        ?: reduceNavigationIntent(current, intent)

    private fun reduceSettingsIntent(current: AppUiState, intent: AppIntent): AppUiState? = when (intent) {
        is AppIntent.SelectSkin -> current.copy(skinId = SkinRegistry.findById(intent.skinId).id)
        is AppIntent.SetFourColorDeck -> current.copy(fourColorDeck = intent.enabled)
        is AppIntent.SetReduceMotion -> current.copy(reduceMotion = intent.enabled)
        is AppIntent.SetLocale -> reformatForLocale(current, intent.locale)
        is AppIntent.UpdateRuleSet -> updateRuleSet(current, intent.ruleSet)
        is AppIntent.UpdateSeed -> current.copy(seed = intent.seed)
        is AppIntent.UpdatePlayerName -> updateName(current, intent.seatIndex, intent.name)
        is AppIntent.UpdateSeatMode -> updateSeatMode(current, intent.seatIndex, intent.mode)
        is AppIntent.SelectUserSeat -> selectUserSeat(current, intent.seatIndex)
        is AppIntent.SetLearningMode -> updateLearningMode(current, intent.mode)
        else -> null
    }

    private fun reduceGameplayIntent(current: AppUiState, intent: AppIntent): AppUiState? = when (intent) {
        AppIntent.StartMatch -> startMatch(current)
        is AppIntent.SubmitCall -> handleUserCall(current, intent.call)
        is AppIntent.TapHandCard -> handleTapCard(current, intent.card)
        AppIntent.ConfirmQuizPlay -> confirmQuizPlay(current)
        AppIntent.DismissQuizComparison -> current.copy(quizComparison = null)
        AppIntent.StepBotOrTutor -> stepActiveAutomatedSeat(current)
        AppIntent.StartNextRound -> startNextRound(current)
        else -> null
    }

    private fun reduceNavigationIntent(current: AppUiState, intent: AppIntent): AppUiState = when (intent) {
        AppIntent.ToggleTutorDrawer -> toggleTutorDrawer(current)
        AppIntent.ToggleScoreboard -> current.copy(showScoreboard = !current.showScoreboard)
        AppIntent.OpenReview -> openReview(current)
        is AppIntent.SetReviewFilter -> current.copy(reviewFilter = intent.filter)
        is AppIntent.ToggleReviewDetail -> current.copy(
            expandedReviewStep = if (current.expandedReviewStep == intent.stepIndex) null else intent.stepIndex,
        )
        AppIntent.OpenGlossary -> current.copy(screen = AppScreen.GLOSSARY)
        AppIntent.NavigateBack -> handleBack(current)
        AppIntent.ReturnToSetup -> current.copy(
            screen = AppScreen.SETUP,
            tutorDrawerExpanded = false,
            showScoreboard = false,
            quizComparison = null,
        )
        else -> current
    }

    private fun reformatForLocale(current: AppUiState, locale: com.spadewise.explain.ExplanationLocale): AppUiState {
        val insight = current.activeInsight
        val formatted = insight?.let {
            ExplanationBuilder.format(it, activeNames(current), locale)
        }
        return current.copy(locale = locale, activeExplanation = formatted)
    }

    private fun updateRuleSet(current: AppUiState, newRuleSet: com.spadewise.engine.RuleSet): AppUiState {
        val clampedSeat = current.userSeatIndex.coerceIn(0, newRuleSet.playerCount - 1)
        return current.copy(ruleSet = newRuleSet, userSeatIndex = clampedSeat)
    }

    private fun updateName(current: AppUiState, seat: Int, rawName: String): AppUiState {
        if (seat !in current.playerNames.indices) return current
        val clean = rawName.take(16)
        val updated = current.playerNames.toMutableList().apply { this[seat] = clean }
        return current.copy(playerNames = updated)
    }

    private fun updateSeatMode(current: AppUiState, seat: Int, mode: SeatControlMode): AppUiState {
        if (seat !in current.seatModes.indices) return current
        val updated = current.seatModes.toMutableList().apply { this[seat] = mode }
        val next = current.copy(seatModes = updated, quizComparison = null)
        return if (next.screen == AppScreen.TABLE && next.gameState != null) {
            refreshInsightIfNeeded(next)
        } else {
            next
        }
    }

    private fun selectUserSeat(current: AppUiState, seat: Int): AppUiState {
        val clamped = seat.coerceIn(0, current.ruleSet.playerCount - 1)
        val updatedModes = current.seatModes.toMutableList()
        if (updatedModes[clamped] == SeatControlMode.AI_OPPONENT) {
            updatedModes[clamped] = SeatControlMode.HUMAN
        }
        return current.copy(userSeatIndex = clamped, seatModes = updatedModes)
    }

    private fun updateLearningMode(current: AppUiState, mode: LearningMode): AppUiState {
        val next = current.copy(learningMode = mode, quizComparison = null)
        return if (next.screen == AppScreen.TABLE && next.gameState != null) {
            refreshInsightIfNeeded(next)
        } else {
            next
        }
    }

    private fun startMatch(current: AppUiState): AppUiState {
        val initial = GameEngine.newMatch(current.ruleSet, current.seed)
        val started = current.copy(
            screen = AppScreen.TABLE,
            gameState = initial,
            initialMatchState = initial,
            recordedActions = emptyList(),
            selectedCard = null,
            activeInsight = null,
            activeExplanation = null,
            tutorDrawerExpanded = false,
            showScoreboard = false,
            quizComparison = null,
            reviewItems = emptyList(),
            expandedReviewStep = null,
            lastCallStampText = null,
        )
        return refreshInsightIfNeeded(started)
    }

    private fun handleUserCall(current: AppUiState, call: Int): AppUiState {
        val gs = current.gameState ?: return current
        if (gs.phase != GamePhase.BIDDING) return current
        val seat = gs.currentPlayerIndex
        if (seatModeFor(current, seat) != SeatControlMode.HUMAN) return current
        if (call !in GameEngine.legalCalls(gs)) return current

        val action = GameAction.PlaceCall(seat, call)
        if (current.learningMode == LearningMode.QUIZ && current.quizComparison == null) {
            val view = GameEngine.publicView(gs, seat)
            val insight = tutorEngine.adviseCall(view, decisionSeed(current, gs))
            val bestEv = insight.callEvTable.first { it.call == insight.recommendedCall }.expectedScore
            val userEv = insight.callEvTable.firstOrNull { it.call == call }?.expectedScore ?: bestEv
            val formatted = ExplanationBuilder.format(insight, activeNames(current), current.locale)
            return current.copy(
                activeInsight = insight,
                activeExplanation = formatted,
                quizComparison = QuizComparison(
                    userAction = action,
                    tutorAction = GameAction.PlaceCall(seat, insight.recommendedCall),
                    matchedTutor = call == insight.recommendedCall,
                    evLoss = round2((bestEv - userEv).coerceAtLeast(0.0)),
                    explanation = formatted,
                ),
            )
        }
        return applyGameAction(current, action, insight = current.activeInsight)
    }

    private fun handleTapCard(current: AppUiState, card: Card): AppUiState {
        val gs = current.gameState ?: return current
        if (gs.phase != GamePhase.PLAYING) return current
        val seat = gs.currentPlayerIndex
        if (seatModeFor(current, seat) != SeatControlMode.HUMAN) return current
        val legal = GameEngine.legalMoves(gs, seat)
        if (card !in legal) return current

        val action = GameAction.PlayCard(seat, card)
        if (current.learningMode == LearningMode.QUIZ && current.quizComparison == null) {
            val view = GameEngine.publicView(gs, seat)
            val insight = tutorEngine.advisePlay(view, decisionSeed(current, gs))
            val bestEv = insight.topCandidates.first().expectedScore
            val userEv = insight.topCandidates.firstOrNull { it.card == card }?.expectedScore ?: (bestEv - 0.5)
            val formatted = ExplanationBuilder.format(insight, activeNames(current), current.locale)
            return current.copy(
                selectedCard = card,
                activeInsight = insight,
                activeExplanation = formatted,
                quizComparison = QuizComparison(
                    userAction = action,
                    tutorAction = GameAction.PlayCard(seat, insight.recommendedCard),
                    matchedTutor = card == insight.recommendedCard,
                    evLoss = round2((bestEv - userEv).coerceAtLeast(0.0)),
                    explanation = formatted,
                ),
            )
        }
        return applyGameAction(current, action, insight = current.activeInsight)
    }

    private fun confirmQuizPlay(current: AppUiState): AppUiState {
        val quiz = current.quizComparison ?: return current
        val cleared = current.copy(quizComparison = null)
        val gs = cleared.gameState ?: return cleared
        if (quiz.userAction !in GameEngine.legalActions(gs)) {
            return cleared
        }
        return applyGameAction(cleared, quiz.userAction, insight = cleared.activeInsight)
    }

    private fun stepActiveAutomatedSeat(current: AppUiState): AppUiState {
        val gs = current.gameState ?: return current
        if (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING) return current
        if (current.quizComparison != null) return current
        val seat = gs.currentPlayerIndex
        val mode = seatModeFor(current, seat)
        if (mode == SeatControlMode.HUMAN) return current

        val view = GameEngine.publicView(gs, seat)
        val stepSeed = decisionSeed(current, gs)
        return when (mode) {
            SeatControlMode.TUTOR_PLAYS -> {
                val (action, insight) = tutorEngine.decide(view, stepSeed)
                applyGameAction(current, action, insight = insight)
            }
            SeatControlMode.AI_OPPONENT -> {
                val bot = when (seat % 3) {
                    0 -> HeuristicBaselineBot
                    1 -> GreedyBaselineBot
                    else -> RandomishBaselineBot
                }
                val action = bot.chooseAction(view, DeterministicRng(stepSeed))
                applyGameAction(current, action, insight = null)
            }
            SeatControlMode.HUMAN -> current
        }
    }

    private fun toggleTutorDrawer(current: AppUiState): AppUiState {
        val willExpand = !current.tutorDrawerExpanded
        if (!willExpand) {
            return current.copy(tutorDrawerExpanded = false)
        }
        val gs = current.gameState
        if (gs != null && (gs.phase == GamePhase.BIDDING || gs.phase == GamePhase.PLAYING)) {
            if (current.activeExplanation != null) {
                return current.copy(tutorDrawerExpanded = true)
            }
            val seat = if (seatModeFor(current, gs.currentPlayerIndex) != SeatControlMode.AI_OPPONENT) {
                gs.currentPlayerIndex
            } else {
                current.userSeatIndex.coerceIn(0, gs.ruleSet.playerCount - 1)
            }
            val view = GameEngine.publicView(gs, seat)
            val insight = computeInsightForView(view, decisionSeed(current, gs))
            val formatted = insight?.let { ExplanationBuilder.format(it, activeNames(current), current.locale) }
            return current.copy(
                activeInsight = insight ?: current.activeInsight,
                activeExplanation = formatted ?: current.activeExplanation,
                tutorDrawerExpanded = true,
            )
        }
        return current.copy(tutorDrawerExpanded = true)
    }

    private fun startNextRound(current: AppUiState): AppUiState {
        val gs = current.gameState ?: return current
        if (gs.phase != GamePhase.ROUND_OVER) return current
        val next = applyGameAction(current, GameAction.StartNextRound, insight = null)
        return refreshInsightIfNeeded(next)
    }

    private fun openReview(current: AppUiState): AppUiState {
        val initial = current.initialMatchState ?: return current
        val reviews = if (current.recordedActions.isEmpty()) {
            emptyList()
        } else {
            tutorEngine.reviewActions(
                initialState = initial,
                actions = current.recordedActions,
                focusSeat = current.userSeatIndex.coerceIn(0, initial.ruleSet.playerCount - 1),
                seed = current.seed,
                budgetPerDecisionMs = 35L,
            )
        }
        return current.copy(
            screen = AppScreen.REVIEW,
            reviewItems = reviews,
            reviewFilter = ReviewFilter.ALL,
            expandedReviewStep = reviews.firstOrNull { it.isBlunder }?.stepIndex ?: reviews.firstOrNull()?.stepIndex,
            tutorDrawerExpanded = false,
        )
    }

    private fun handleBack(current: AppUiState): AppUiState = when (current.screen) {
        AppScreen.SETUP -> current
        AppScreen.GLOSSARY -> current.copy(
            screen = if (current.gameState != null) AppScreen.TABLE else AppScreen.SETUP,
        )
        AppScreen.REVIEW -> current.copy(
            screen = if (current.gameState != null) AppScreen.TABLE else AppScreen.SETUP,
        )
        AppScreen.TABLE -> if (current.tutorDrawerExpanded) {
            current.copy(tutorDrawerExpanded = false)
        } else if (current.showScoreboard) {
            current.copy(showScoreboard = false)
        } else {
            current.copy(screen = AppScreen.SETUP)
        }
    }

    private fun applyGameAction(current: AppUiState, action: GameAction, insight: TutorInsight?): AppUiState {
        val gs = current.gameState ?: return current
        val nextGs = GameEngine.apply(gs, action)
        val nextActions = current.recordedActions + action
        val names = activeNames(current)
        val stamp = when (action) {
            is GameAction.PlaceCall -> "${names.getOrElse(action.playerIndex) { "Seat" }} called ${action.call}"
            else -> current.lastCallStampText
        }
        val formatted = insight?.let { ExplanationBuilder.format(it, names, current.locale) }
            ?: current.activeExplanation

        val updatedHistory = if (nextGs.phase == GamePhase.MATCH_OVER && gs.phase != GamePhase.MATCH_OVER) {
            val uSeat = current.userSeatIndex.coerceIn(0, nextGs.ruleSet.playerCount - 1)
            val record = MatchRecord(
                seed = nextGs.seed,
                playerCount = nextGs.ruleSet.playerCount,
                userSeat = uSeat,
                userScore = nextGs.cumulativeScores[uSeat],
                wonMatch = uSeat in nextGs.winnerIndices,
                roundsPlayed = nextGs.roundHistory.size,
            )
            (listOf(record) + current.matchHistory).take(MAX_HISTORY)
        } else {
            current.matchHistory
        }

        val updated = current.copy(
            gameState = nextGs,
            recordedActions = nextActions,
            selectedCard = null,
            activeInsight = insight ?: current.activeInsight,
            activeExplanation = formatted,
            lastCallStampText = stamp,
            matchHistory = updatedHistory,
        )
        return refreshInsightIfNeeded(updated)
    }

    private fun refreshInsightIfNeeded(current: AppUiState): AppUiState {
        val gs = current.gameState ?: return current
        if (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING) return current
        val seat = gs.currentPlayerIndex
        val mode = seatModeFor(current, seat)
        if (mode == SeatControlMode.HUMAN && current.learningMode == LearningMode.COACH) {
            val view = GameEngine.publicView(gs, seat)
            val insight = computeInsightForView(view, decisionSeed(current, gs)) ?: return current
            val formatted = ExplanationBuilder.format(insight, activeNames(current), current.locale)
            return current.copy(activeInsight = insight, activeExplanation = formatted)
        }
        return current
    }

    private fun computeInsightForView(view: com.spadewise.engine.PublicGameView, seed: Long): TutorInsight? =
        when (view.phase) {
            GamePhase.BIDDING -> tutorEngine.adviseCall(view, seed)
            GamePhase.PLAYING -> tutorEngine.advisePlay(view, seed)
            else -> null
        }

    private fun seatModeFor(state: AppUiState, seatIndex: Int): SeatControlMode =
        state.seatModes.getOrElse(seatIndex) { SeatControlMode.AI_OPPONENT }

    private fun activeNames(state: AppUiState): List<String> = state.playerNames.take(state.ruleSet.playerCount)

    private fun decisionSeed(state: AppUiState, gs: GameState): Long =
        state.seed xor (gs.roundNumber.toLong() * 0x9E37L) xor (gs.events.size.toLong() * 0xBF58L)

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0

    companion object {
        private const val MAX_HISTORY: Int = 20

        /** Helper exposing recommended call when Coach/Tutor insight is a [CallInsight]. */
        fun recommendedCallOrNull(state: AppUiState): Int? =
            if (state.learningMode == LearningMode.QUIZ && state.quizComparison == null) {
                null
            } else {
                (state.activeInsight as? CallInsight)?.recommendedCall
            }

        /** Helper exposing recommended card when Coach/Tutor insight is a [PlayInsight]. */
        fun recommendedCardOrNull(state: AppUiState): Card? =
            if (state.learningMode == LearningMode.QUIZ && state.quizComparison == null) {
                null
            } else {
                (state.activeInsight as? PlayInsight)?.recommendedCard
            }
    }
}
