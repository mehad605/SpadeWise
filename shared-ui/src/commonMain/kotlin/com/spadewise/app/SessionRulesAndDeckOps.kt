package com.spadewise.app

import com.spadewise.engine.GameEngine
import com.spadewise.engine.GameState
import com.spadewise.engine.MidGameRuleEditor
import com.spadewise.engine.RuleConflictKind
import com.spadewise.engine.RuleRepairAction
import com.spadewise.engine.RuleSet
import com.spadewise.explain.ExplanationBuilder
import com.spadewise.explain.LevelExplanation
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.TutorInsight

/**
 * Extracted mid-game rule editing, trick-outcome formatting, and deck reshuffle/redeal transitions
 * to keep [GameSessionController] small and well within complexity limits.
 */
internal object SessionRulesAndDeckOps {

    fun openMidGameRulesEditor(current: AppUiState): AppUiState {
        val gs = current.gameState ?: return current
        val base = gs.pendingNextRoundRules ?: gs.pendingNextTrickRules ?: gs.ruleSet
        val plan = MidGameRuleEditor.analyzeChange(gs, base)
        return current.copy(
            showMidGameRulesEditor = true,
            showTableMenu = false,
            showScoreboard = false,
            midGameRuleDraft = base,
            midGameRulePlan = plan,
        )
    }

    fun updateDraft(current: AppUiState, draft: RuleSet): AppUiState {
        val gs = current.gameState ?: return current
        val plan = MidGameRuleEditor.analyzeChange(gs, draft)
        return current.copy(midGameRuleDraft = draft, midGameRulePlan = plan)
    }

    fun applyRules(
        current: AppUiState,
        repairChoices: Map<RuleConflictKind, RuleRepairAction>,
        animateDeals: Boolean,
        refreshInsight: (AppUiState) -> AppUiState,
    ): AppUiState {
        val gs = current.gameState ?: return current.copy(showMidGameRulesEditor = false)
        val draft = current.midGameRuleDraft ?: gs.ruleSet
        val oldAdvice = recommendationSummaryOrNull(current.activeInsight)
        val result = MidGameRuleEditor.applyChange(gs, draft, repairChoices)
        if (result.appliedDiffs.isEmpty()) {
            return current.copy(showMidGameRulesEditor = false, midGameRuleDraft = null, midGameRulePlan = null)
        }
        val newGs = result.updatedState
        val dealActive = result.redealtNow && animateDeals
        val baseUpdated = current.copy(
            ruleSet = newGs.ruleSet,
            userSeatIndex = current.userSeatIndex.coerceIn(0, newGs.ruleSet.playerCount - 1),
            gameState = newGs,
            initialMatchState = if (result.resetReplayHistory) newGs else current.initialMatchState,
            recordedActions = if (result.resetReplayHistory) emptyList() else current.recordedActions,
            selectedCard = null,
            highlightedStepCards = emptySet(),
            selectedMathStepIndex = null,
            quizComparison = null,
            activeInsight = null,
            activeExplanation = null,
            showMidGameRulesEditor = false,
            midGameRuleDraft = null,
            midGameRulePlan = null,
            lastTrickOutcome = if (result.redealtNow) null else current.lastTrickOutcome,
            lastCallStampText = if (result.resetReplayHistory) null else current.lastCallStampText,
            isDealingAnimationActive = dealActive,
            dealAnimationNonce = if (dealActive) current.dealAnimationNonce + 1 else current.dealAnimationNonce,
            dealAnimationMode = if (dealActive) DealAnimationMode.FULL_DEAL else current.dealAnimationMode,
        )
        val refreshed = if (dealActive) baseUpdated else refreshInsight(baseUpdated)
        val evalForBanner = if (dealActive && refreshed.learningMode == LearningMode.COACH) {
            refreshInsight(baseUpdated)
        } else {
            refreshed
        }
        val newAdvice = recommendationSummaryOrNull(evalForBanner.activeInsight)
        val adviceChanged = oldAdvice != null && newAdvice != null && oldAdvice != newAdvice
        val bannerExp = ExplanationBuilder.formatRuleChangeImpact(
            diffs = result.appliedDiffs,
            adviceChanged = adviceChanged,
            newAdviceSummary = newAdvice,
            level = refreshed.explanationLevel,
            locale = refreshed.locale,
        )
        return refreshed.copy(
            ruleChangeBanner = RuleChangeBannerState(
                diffs = result.appliedDiffs,
                adviceChanged = adviceChanged,
                explanation = bannerExp,
            ),
        )
    }

    fun requestDeckAction(current: AppUiState, kind: DeckActionKind): AppUiState {
        if (current.gameState == null) return current
        return current.copy(
            pendingDeckAction = kind,
            showTableMenu = false,
            showScoreboard = false,
        )
    }

    fun confirmDeckAction(
        current: AppUiState,
        animateDeals: Boolean,
        refreshInsight: (AppUiState) -> AppUiState,
    ): AppUiState {
        val kind = current.pendingDeckAction ?: return current
        val gs = current.gameState ?: return current.copy(pendingDeckAction = null)
        val newGs = when (kind) {
            DeckActionKind.RESHUFFLE_REMAINING -> GameEngine.reshuffleRemaining(gs)
            DeckActionKind.REDEAL_ROUND -> GameEngine.redealRound(gs)
        }
        val animMode = when (kind) {
            DeckActionKind.RESHUFFLE_REMAINING -> DealAnimationMode.RESHUFFLE
            DeckActionKind.REDEAL_ROUND -> DealAnimationMode.FULL_DEAL
        }
        val dealActive = animateDeals
        // Reshuffle changes hidden hands mid-round, so prior replay actions cannot replay deterministically onto newGs.
        val updated = current.copy(
            ruleSet = newGs.ruleSet,
            gameState = newGs,
            initialMatchState = newGs,
            recordedActions = emptyList(),
            selectedCard = null,
            activeInsight = null,
            activeExplanation = null,
            highlightedStepCards = emptySet(),
            selectedMathStepIndex = null,
            quizComparison = null,
            pendingDeckAction = null,
            lastCallStampText = null,
            lastTrickOutcome = if (kind == DeckActionKind.REDEAL_ROUND) null else current.lastTrickOutcome,
            isDealingAnimationActive = dealActive,
            dealAnimationNonce = if (dealActive) current.dealAnimationNonce + 1 else current.dealAnimationNonce,
            dealAnimationMode = animMode,
        )
        return if (dealActive) updated else refreshInsight(updated)
    }

    fun computeLastTrickOutcome(gs: GameState, names: List<String>, current: AppUiState): LevelExplanation? {
        val lastTrick = gs.completedTricks.lastOrNull() ?: return null
        val winnerIdx = lastTrick.winnerIndex ?: return null
        val winnerName = names.getOrElse(winnerIdx) { "Seat ${winnerIdx + 1}" }
        return ExplanationBuilder.formatTrickOutcome(
            trick = lastTrick,
            winnerName = winnerName,
            playerNames = names,
            level = current.explanationLevel,
            locale = current.locale,
        )
    }

    fun recommendationSummaryOrNull(insight: TutorInsight?): String? = when (insight) {
        is CallInsight -> "Call ${insight.recommendedCall}"
        is PlayInsight -> "Play ${insight.recommendedCard.shortLabel}"
        null -> null
    }

    fun isLockedDuringDeal(intent: AppIntent): Boolean = when (intent) {
        is AppIntent.SubmitCall,
        is AppIntent.TapHandCard,
        AppIntent.ConfirmQuizPlay,
        AppIntent.StepBotOrTutor,
        AppIntent.StartNextRound,
        AppIntent.OpenMidGameRulesEditor,
        is AppIntent.ApplyMidGameRules,
        is AppIntent.RequestDeckAction,
        AppIntent.ConfirmDeckAction,
        -> true
        else -> false
    }

    fun selectMathStep(current: AppUiState, stepIndex: Int?): AppUiState {
        if (stepIndex == null || current.selectedMathStepIndex == stepIndex) {
            return current.copy(selectedMathStepIndex = null, highlightedStepCards = emptySet())
        }
        val levelExp = current.activeExplanation?.viewFor(current.explanationLevel)
        val cards = levelExp?.steps?.firstOrNull { it.stepNumber == stepIndex }?.highlightedCards
            ?: levelExp?.steps?.getOrNull(stepIndex - 1)?.highlightedCards
            ?: emptyList()
        return current.copy(selectedMathStepIndex = stepIndex, highlightedStepCards = cards.toSet())
    }
}
