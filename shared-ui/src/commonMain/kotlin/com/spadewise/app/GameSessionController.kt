package com.spadewise.app

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.RuleSet
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.explain.ExplanationLevel
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.SkinRegistry
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.HeuristicBaselineBot
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.RandomishBaselineBot
import com.spadewise.tutor.TutorEngine
import com.spadewise.tutor.TutorInsight

/**
 * Pure-Kotlin MVI session controller driving every screen and gameplay transition.
 *
 * Completely decoupled from Android UI frameworks so Gate G4 can fuzz 10,000 full games
 * via random UI-level [AppIntent] sequences with zero mocking and zero crashes.
 */
class GameSessionController(
    private val tutorEngine: TutorEngine = TutorEngine(),
    initialState: AppUiState = AppUiState(),
    private val animateDeals: Boolean = true,
) {
    private val clubAiEngine = TutorEngine(defaultCallRollouts = 48, defaultPlayWorlds = 40, defaultBudgetMs = 45L)
    private val strongAiEngine = TutorEngine(defaultCallRollouts = 120, defaultPlayWorlds = 96, defaultBudgetMs = 90L)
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
        locale: ExplanationLocale = ExplanationLocale.EN,
        explanationLevel: ExplanationLevel = ExplanationLevel.QUICK,
        aiDifficulty: AiDifficulty = AiDifficulty.CLUB,
    ): AppUiState {
        val withPrefs = _state.copy(
            skinId = SkinRegistry.findById(skinId).id,
            fourColorDeck = fourColorDeck,
            reduceMotion = reduceMotion,
            matchHistory = history,
            explanationLevel = explanationLevel,
            aiDifficulty = aiDifficulty,
        )
        _state = SessionQuizAndReview.reformatForLocale(withPrefs, locale)
        return _state
    }

    private fun reduce(current: AppUiState, intent: AppIntent): AppUiState {
        if (current.isDealingAnimationActive && SessionRulesAndDeckOps.isLockedDuringDeal(intent)) {
            return current
        }
        return reduceDealAndLevelIntent(current, intent)
            ?: reduceSettingsIntent(current, intent)
            ?: reduceRulesAndDeckIntent(current, intent)
            ?: reduceGameplayIntent(current, intent)
            ?: reduceNavigationIntent(current, intent)
    }

    private fun reduceDealAndLevelIntent(current: AppUiState, intent: AppIntent): AppUiState? = when (intent) {
        AppIntent.CompleteDealAnimation, AppIntent.SkipDealAnimation -> {
            if (!current.isDealingAnimationActive) {
                current
            } else {
                refreshInsightIfNeeded(current.copy(isDealingAnimationActive = false))
            }
        }
        is AppIntent.SetExplanationLevel -> updateExplanationLevel(current, intent.level)
        is AppIntent.SelectMathStep -> SessionRulesAndDeckOps.selectMathStep(current, intent.stepIndex)
        AppIntent.ToggleCheatCard -> current.copy(showCheatCard = !current.showCheatCard, showTableMenu = false)
        AppIntent.ToggleWorkedExample -> current.copy(showWorkedExample = !current.showWorkedExample)
        is AppIntent.OpenGlossaryTooltip -> current.copy(activeTooltipTermId = intent.termId)
        else -> null
    }

    private fun reduceRulesAndDeckIntent(current: AppUiState, intent: AppIntent): AppUiState? = when (intent) {
        AppIntent.OpenMidGameRulesEditor -> SessionRulesAndDeckOps.openMidGameRulesEditor(current)
        AppIntent.CloseMidGameRulesEditor ->
            current.copy(showMidGameRulesEditor = false, midGameRuleDraft = null, midGameRulePlan = null)
        is AppIntent.UpdateMidGameRuleDraft -> SessionRulesAndDeckOps.updateDraft(current, intent.draft)
        is AppIntent.ApplyMidGameRules -> SessionRulesAndDeckOps.applyRules(
            current = current,
            repairChoices = intent.repairChoices,
            animateDeals = animateDeals,
            refreshInsight = ::refreshInsightIfNeeded,
        )
        AppIntent.DismissRuleChangeBanner -> current.copy(ruleChangeBanner = null)
        is AppIntent.RequestDeckAction -> SessionRulesAndDeckOps.requestDeckAction(current, intent.kind)
        AppIntent.CancelDeckAction -> current.copy(pendingDeckAction = null)
        AppIntent.ConfirmDeckAction -> SessionRulesAndDeckOps.confirmDeckAction(
            current = current,
            animateDeals = animateDeals,
            refreshInsight = ::refreshInsightIfNeeded,
        )
        else -> null
    }

    private fun reduceSettingsIntent(current: AppUiState, intent: AppIntent): AppUiState? = when (intent) {
        is AppIntent.SelectSkin -> current.copy(skinId = SkinRegistry.findById(intent.skinId).id)
        is AppIntent.SetFourColorDeck -> current.copy(fourColorDeck = intent.enabled)
        is AppIntent.SetReduceMotion -> current.copy(reduceMotion = intent.enabled)
        is AppIntent.SetLocale -> SessionQuizAndReview.reformatForLocale(current, intent.locale)
        is AppIntent.ApplyPreset -> updateRuleSet(current, intent.preset.toRuleSet())
        AppIntent.ToggleCustomizeRules -> current.copy(showCustomizeRules = !current.showCustomizeRules)
        is AppIntent.UpdateRuleSet -> updateRuleSet(current, intent.ruleSet)
        is AppIntent.UpdateSeed -> current.copy(seed = intent.seed)
        is AppIntent.UpdatePlayerName -> updateName(current, intent.seatIndex, intent.name)
        is AppIntent.UpdateSeatMode -> updateSeatMode(current, intent.seatIndex, intent.mode)
        is AppIntent.SelectUserSeat -> selectUserSeat(current, intent.seatIndex)
        is AppIntent.SetLearningMode -> updateLearningMode(current, intent.mode)
        is AppIntent.SetAiDifficulty -> current.copy(aiDifficulty = intent.difficulty)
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
        AppIntent.ToggleDetailedMath -> current.copy(showDetailedMath = !current.showDetailedMath)
        AppIntent.ToggleScoreboard -> current.copy(showScoreboard = !current.showScoreboard, showTableMenu = false)
        AppIntent.ToggleTableMenu -> current.copy(showTableMenu = !current.showTableMenu, showScoreboard = false)
        AppIntent.OpenReview -> openReview(current)
        is AppIntent.SetReviewFilter -> current.copy(reviewFilter = intent.filter)
        is AppIntent.ToggleReviewDetail -> current.copy(
            expandedReviewStep = if (current.expandedReviewStep == intent.stepIndex) null else intent.stepIndex,
        )
        AppIntent.OpenGlossary -> current.copy(screen = AppScreen.GLOSSARY, showTableMenu = false)
        AppIntent.NavigateBack -> handleBack(current)
        AppIntent.ReturnToSetup -> current.copy(
            screen = AppScreen.SETUP,
            tutorDrawerExpanded = false,
            showDetailedMath = false,
            showScoreboard = false,
            showTableMenu = false,
            showMidGameRulesEditor = false,
            pendingDeckAction = null,
            showCheatCard = false,
            isDealingAnimationActive = false,
            quizComparison = null,
        )
        else -> current
    }

    private fun updateExplanationLevel(current: AppUiState, level: ExplanationLevel): AppUiState {
        val names = activeNames(current)
        val noLeak = current.learningMode == LearningMode.QUIZ && current.quizComparison == null
        val reformattedExp = if (noLeak) {
            null
        } else {
            current.activeInsight?.let {
                ExplanationBuilder.format(
                    it,
                    names,
                    current.locale,
                    level = level,
                    buildAllLevels = current.tutorDrawerExpanded,
                )
            }
        }
        val next = current.copy(
            explanationLevel = level,
            selectedMathStepIndex = null,
            highlightedStepCards = emptySet(),
            activeTooltipTermId = null,
            activeInsight = if (noLeak) null else current.activeInsight,
            activeExplanation = reformattedExp,
        )
        val trickOutcome = next.gameState?.let {
            SessionRulesAndDeckOps.computeLastTrickOutcome(it, names, next)
        }
        return next.copy(lastTrickOutcome = trickOutcome)
    }

    private fun updateRuleSet(current: AppUiState, newRuleSet: RuleSet): AppUiState = current.copy(
        ruleSet = newRuleSet,
        userSeatIndex = current.userSeatIndex.coerceIn(0, newRuleSet.playerCount - 1),
    )

    private fun updateName(current: AppUiState, seat: Int, rawName: String): AppUiState {
        if (seat !in current.playerNames.indices) return current
        val updated = current.playerNames.toMutableList().apply { this[seat] = rawName.take(16) }
        return current.copy(playerNames = updated)
    }

    private fun updateSeatMode(current: AppUiState, seat: Int, mode: SeatControlMode): AppUiState {
        if (seat !in current.seatModes.indices) return current
        val updated = current.seatModes.toMutableList().apply { this[seat] = mode }
        val next = current.copy(seatModes = updated, quizComparison = null)
        return if (next.screen == AppScreen.TABLE && next.gameState != null && !next.isDealingAnimationActive) {
            refreshInsightIfNeeded(next)
        } else {
            next
        }
    }

    private fun selectUserSeat(current: AppUiState, seat: Int): AppUiState {
        val clamped = seat.coerceIn(0, current.ruleSet.playerCount - 1)
        val updatedModes = current.seatModes.toMutableList()
        if (updatedModes[clamped] == SeatControlMode.AI_OPPONENT) updatedModes[clamped] = SeatControlMode.HUMAN
        return current.copy(userSeatIndex = clamped, seatModes = updatedModes)
    }

    private fun updateLearningMode(current: AppUiState, mode: LearningMode): AppUiState {
        val next = current.copy(
            learningMode = mode,
            quizComparison = null,
            activeInsight = null,
            activeExplanation = null,
            highlightedStepCards = emptySet(),
            selectedMathStepIndex = null,
        )
        return if (next.screen == AppScreen.TABLE && next.gameState != null && !next.isDealingAnimationActive) {
            refreshInsightIfNeeded(next)
        } else {
            next
        }
    }

    private fun startMatch(current: AppUiState): AppUiState {
        val initial = GameEngine.newMatch(current.ruleSet, current.seed)
        val started = current.copy(
            screen = AppScreen.TABLE,
            ruleSet = initial.ruleSet,
            gameState = initial,
            initialMatchState = initial,
            recordedActions = emptyList(),
            selectedCard = null,
            activeInsight = null,
            activeExplanation = null,
            highlightedStepCards = emptySet(),
            selectedMathStepIndex = null,
            tutorDrawerExpanded = false,
            showDetailedMath = false,
            showScoreboard = false,
            showTableMenu = false,
            showMidGameRulesEditor = false,
            pendingDeckAction = null,
            showCheatCard = false,
            ruleChangeBanner = null,
            lastTrickOutcome = null,
            quizComparison = null,
            reviewItems = emptyList(),
            expandedReviewStep = null,
            lastCallStampText = null,
            isDealingAnimationActive = animateDeals,
            dealAnimationNonce = if (animateDeals) current.dealAnimationNonce + 1 else current.dealAnimationNonce,
            dealAnimationMode = DealAnimationMode.FULL_DEAL,
        )
        return if (animateDeals) started else refreshInsightIfNeeded(started)
    }

    private fun handleUserCall(current: AppUiState, call: Int): AppUiState {
        val gs = current.gameState ?: return current
        val seat = gs.currentPlayerIndex
        val canCall = gs.phase == GamePhase.BIDDING &&
            seatModeFor(current, seat) == SeatControlMode.HUMAN &&
            call in GameEngine.legalCalls(gs)
        if (!canCall) return current
        if (current.learningMode == LearningMode.QUIZ && current.quizComparison == null) {
            return SessionQuizAndReview.buildCallQuizState(
                current,
                gs,
                seat,
                call,
                decisionSeed(current, gs),
                tutorEngine,
            )
        }
        return applyGameAction(current, GameAction.PlaceCall(seat, call), insight = current.activeInsight)
    }

    private fun handleTapCard(current: AppUiState, card: Card): AppUiState {
        val gs = current.gameState ?: return current
        val seat = gs.currentPlayerIndex
        val canPlay = gs.phase == GamePhase.PLAYING &&
            seatModeFor(current, seat) == SeatControlMode.HUMAN &&
            card in GameEngine.legalMoves(gs, seat)
        if (!canPlay) return current
        if (current.learningMode == LearningMode.QUIZ && current.quizComparison == null) {
            return SessionQuizAndReview.buildPlayQuizState(
                current,
                gs,
                seat,
                card,
                decisionSeed(current, gs),
                tutorEngine,
            )
        }
        return applyGameAction(current, GameAction.PlayCard(seat, card), insight = current.activeInsight)
    }

    private fun confirmQuizPlay(current: AppUiState): AppUiState {
        val quiz = current.quizComparison ?: return current
        val cleared = current.copy(quizComparison = null)
        val gs = cleared.gameState ?: return cleared
        if (quiz.userAction !in GameEngine.legalActions(gs)) return cleared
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
                val action = when (current.aiDifficulty) {
                    AiDifficulty.CASUAL -> {
                        val bot = if (seat % 2 == 0) HeuristicBaselineBot else RandomishBaselineBot
                        bot.chooseAction(view, DeterministicRng(stepSeed))
                    }
                    AiDifficulty.CLUB -> clubAiEngine.decide(view, stepSeed).first
                    AiDifficulty.STRONG -> strongAiEngine.decide(view, stepSeed).first
                }
                applyGameAction(current, action, insight = null)
            }
            SeatControlMode.HUMAN -> current
        }
    }

    private fun toggleTutorDrawer(current: AppUiState): AppUiState {
        if (current.tutorDrawerExpanded) {
            return current.copy(
                tutorDrawerExpanded = false,
                showDetailedMath = false,
                activeTooltipTermId = null,
            )
        }
        val clean = current.copy(showTableMenu = false, showScoreboard = false)
        if (clean.learningMode == LearningMode.QUIZ && clean.quizComparison == null) {
            return clean.copy(activeInsight = null, activeExplanation = null, tutorDrawerExpanded = true)
        }
        val gs = clean.gameState
        if (gs == null || (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING)) {
            return clean.copy(tutorDrawerExpanded = true)
        }
        val staleOrMissing = clean.activeExplanation == null ||
            clean.activeExplanation.viewFor(clean.explanationLevel)?.level != clean.explanationLevel
        if (!staleOrMissing) return clean.copy(tutorDrawerExpanded = true)
        val seat = if (seatModeFor(clean, gs.currentPlayerIndex) != SeatControlMode.AI_OPPONENT) {
            gs.currentPlayerIndex
        } else {
            clean.userSeatIndex.coerceIn(0, gs.ruleSet.playerCount - 1)
        }
        val insight = clean.activeInsight ?: computeInsightForView(
            GameEngine.publicView(gs, seat),
            decisionSeed(clean, gs),
        )
        val formatted = insight?.let {
            ExplanationBuilder.format(
                it,
                activeNames(clean),
                clean.locale,
                level = clean.explanationLevel,
                buildAllLevels = true,
            )
        }
        return clean.copy(
            activeInsight = insight ?: clean.activeInsight,
            activeExplanation = formatted ?: clean.activeExplanation,
            tutorDrawerExpanded = true,
        )
    }

    private fun startNextRound(current: AppUiState): AppUiState {
        val gs = current.gameState ?: return current
        if (gs.phase != GamePhase.ROUND_OVER) return current
        val next = applyGameAction(current, GameAction.StartNextRound, insight = null)
        val dealActive = animateDeals && next.gameState?.phase != GamePhase.MATCH_OVER
        val updated = next.copy(
            highlightedStepCards = emptySet(),
            selectedMathStepIndex = null,
            isDealingAnimationActive = dealActive,
            dealAnimationNonce = if (dealActive) next.dealAnimationNonce + 1 else next.dealAnimationNonce,
            dealAnimationMode = DealAnimationMode.FULL_DEAL,
        )
        return if (dealActive) updated else refreshInsightIfNeeded(updated)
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
            showTableMenu = false,
        )
    }

    private fun handleBack(current: AppUiState): AppUiState = when (current.screen) {
        AppScreen.SETUP -> current
        AppScreen.GLOSSARY, AppScreen.REVIEW -> current.copy(
            screen = if (current.gameState != null) AppScreen.TABLE else AppScreen.SETUP,
        )
        AppScreen.TABLE -> when {
            current.isDealingAnimationActive -> current
            current.pendingDeckAction != null -> current.copy(pendingDeckAction = null)
            current.showMidGameRulesEditor ->
                current.copy(showMidGameRulesEditor = false, midGameRuleDraft = null, midGameRulePlan = null)
            current.showCheatCard -> current.copy(showCheatCard = false)
            current.activeTooltipTermId != null -> current.copy(activeTooltipTermId = null)
            current.tutorDrawerExpanded -> current.copy(tutorDrawerExpanded = false, showDetailedMath = false)
            current.showTableMenu -> current.copy(showTableMenu = false)
            current.showScoreboard -> current.copy(showScoreboard = false)
            else -> current.copy(screen = AppScreen.SETUP)
        }
    }

    private fun applyGameAction(current: AppUiState, action: GameAction, insight: TutorInsight?): AppUiState {
        val gs = current.gameState ?: return current
        val nextGs = GameEngine.apply(gs, action)
        val names = current.playerNames.take(nextGs.ruleSet.playerCount)
        val stamp = SessionQuizAndReview.buildCallStamp(action, names, current)
        val noLeak = current.learningMode == LearningMode.QUIZ && current.quizComparison == null
        val safeInsight = if (noLeak) null else insight
        val formatted = when {
            noLeak -> null
            safeInsight == null -> current.activeExplanation
            safeInsight === current.activeInsight && current.activeExplanation != null -> current.activeExplanation
            else -> ExplanationBuilder.format(
                safeInsight,
                names,
                current.locale,
                level = current.explanationLevel,
                buildAllLevels = current.tutorDrawerExpanded,
            )
        }
        val updatedHistory = SessionQuizAndReview.appendMatchRecordIfFinished(current, gs, nextGs)
        val trickOutcome = if (nextGs.completedTricks.size > gs.completedTricks.size) {
            SessionRulesAndDeckOps.computeLastTrickOutcome(nextGs, names, current)
        } else if (action == GameAction.StartNextRound) {
            null
        } else {
            current.lastTrickOutcome
        }
        val updated = current.copy(
            ruleSet = nextGs.ruleSet,
            gameState = nextGs,
            recordedActions = current.recordedActions + action,
            selectedCard = null,
            highlightedStepCards = emptySet(),
            selectedMathStepIndex = null,
            activeInsight = if (noLeak) null else (safeInsight ?: current.activeInsight),
            activeExplanation = formatted,
            lastCallStampText = stamp,
            lastTrickOutcome = trickOutcome,
            matchHistory = updatedHistory,
        )
        return refreshInsightIfNeeded(updated)
    }

    private fun refreshInsightIfNeeded(current: AppUiState): AppUiState {
        if (current.learningMode == LearningMode.QUIZ && current.quizComparison == null) {
            return current.copy(
                activeInsight = null,
                activeExplanation = null,
                highlightedStepCards = emptySet(),
                selectedMathStepIndex = null,
            )
        }
        val gs = current.gameState ?: return current
        if (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING) return current
        val seat = gs.currentPlayerIndex
        if (seatModeFor(current, seat) == SeatControlMode.HUMAN && current.learningMode == LearningMode.COACH) {
            val view = GameEngine.publicView(gs, seat)
            val insight = computeInsightForView(view, decisionSeed(current, gs)) ?: return current
            val formatted = ExplanationBuilder.format(
                insight,
                activeNames(current),
                current.locale,
                level = current.explanationLevel,
                buildAllLevels = current.tutorDrawerExpanded,
            )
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

    companion object {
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
