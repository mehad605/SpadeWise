package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.PublicGameView

/**
 * Post-game decision reviewer computing per-move EV loss, inaccuracies, and blunders.
 */
internal object TutorReviewer {
    private const val REVIEW_SALT: Long = 0x0F1E2D3C4B5A6978L
    private const val BLUNDER_EV_THRESHOLD: Double = 0.45
    private const val INACCURACY_EV_THRESHOLD: Double = 0.15

    fun reviewActions(
        tutor: TutorEngine,
        initialState: GameState,
        actions: List<GameAction>,
        focusSeat: Int,
        seed: Long,
        budgetPerDecisionMs: Long,
    ): List<MoveReview> {
        var state = initialState
        val reviews = mutableListOf<MoveReview>()
        actions.forEachIndexed { idx, action ->
            val review = evaluateReviewStep(tutor, state, idx, action, focusSeat, seed, budgetPerDecisionMs)
            if (review != null) reviews += review
            state = GameEngine.apply(state, action)
        }
        return reviews
    }

    private fun evaluateReviewStep(
        tutor: TutorEngine,
        state: GameState,
        idx: Int,
        action: GameAction,
        focusSeat: Int,
        seed: Long,
        budgetMs: Long,
    ): MoveReview? {
        val view = GameEngine.publicView(state, focusSeat)
        val stepSeed = seed xor (idx.toLong() * REVIEW_SALT)
        return when {
            action is GameAction.PlaceCall &&
                action.playerIndex == focusSeat &&
                state.phase == GamePhase.BIDDING -> reviewCallAction(
                tutor,
                state,
                idx,
                action,
                view,
                stepSeed,
                budgetMs,
            )
            action is GameAction.PlayCard &&
                action.playerIndex == focusSeat &&
                state.phase == GamePhase.PLAYING -> reviewPlayAction(
                tutor,
                state,
                idx,
                action,
                view,
                stepSeed,
                budgetMs,
            )
            else -> null
        }
    }

    @Suppress("LongParameterList")
    private fun reviewCallAction(
        tutor: TutorEngine,
        state: GameState,
        idx: Int,
        action: GameAction.PlaceCall,
        view: PublicGameView,
        stepSeed: Long,
        budgetMs: Long,
    ): MoveReview {
        val insight = tutor.adviseCall(view, stepSeed, budgetMs)
        val bestEv = insight.callEvTable.first { it.call == insight.recommendedCall }.expectedScore
        val chosenEv = insight.callEvTable.firstOrNull { it.call == action.call }?.expectedScore ?: bestEv
        val loss = (bestEv - chosenEv).coerceAtLeast(0.0)
        return MoveReview(
            stepIndex = idx,
            roundNumber = state.roundNumber,
            trickNumber = 0,
            playerIndex = action.playerIndex,
            phase = GamePhase.BIDDING,
            chosenAction = action,
            bestAction = GameAction.PlaceCall(action.playerIndex, insight.recommendedCall),
            chosenEv = TutorAnalytics.round2(chosenEv),
            bestEv = TutorAnalytics.round2(bestEv),
            evLoss = TutorAnalytics.round2(loss),
            isBlunder = loss >= BLUNDER_EV_THRESHOLD,
            isInaccuracy = loss in INACCURACY_EV_THRESHOLD..<BLUNDER_EV_THRESHOLD,
            insight = insight,
        )
    }

    @Suppress("LongParameterList")
    private fun reviewPlayAction(
        tutor: TutorEngine,
        state: GameState,
        idx: Int,
        action: GameAction.PlayCard,
        view: PublicGameView,
        stepSeed: Long,
        budgetMs: Long,
    ): MoveReview {
        val insight = tutor.advisePlay(view, stepSeed, budgetMs)
        val bestEv = insight.topCandidates.first().expectedScore
        val chosenEval = insight.topCandidates.firstOrNull { it.card == action.card }
        val chosenEv = chosenEval?.expectedScore ?: evaluateSingleCardEv(view, action.card, stepSeed)
        val loss = (bestEv - chosenEv).coerceAtLeast(0.0)
        return MoveReview(
            stepIndex = idx,
            roundNumber = state.roundNumber,
            trickNumber = state.currentTrick.trickNumber,
            playerIndex = action.playerIndex,
            phase = GamePhase.PLAYING,
            chosenAction = action,
            bestAction = GameAction.PlayCard(action.playerIndex, insight.recommendedCard),
            chosenEv = TutorAnalytics.round2(chosenEv),
            bestEv = TutorAnalytics.round2(bestEv),
            evLoss = TutorAnalytics.round2(loss),
            isBlunder = loss >= BLUNDER_EV_THRESHOLD,
            isInaccuracy = loss in INACCURACY_EV_THRESHOLD..<BLUNDER_EV_THRESHOLD,
            insight = insight,
        )
    }

    private fun evaluateSingleCardEv(view: PublicGameView, card: Card, seed: Long): Double {
        val rng = DeterministicRng(seed xor 0x3333L)
        val belief = BeliefState.fromPublicView(view)
        val profiles = OpponentProfileStore.fromHistory(view.ruleSet.playerCount, view.roundHistory)
        val worlds = BeliefSampler.sampleWorlds(belief, profiles, 24, rng)
        val n = view.ruleSet.playerCount
        val targetCalls = IntArray(n) { seat -> view.calls[seat] ?: view.ruleSet.minCall }
        val tricksWonArr = IntArray(n) { seat -> view.tricksWon[seat] }
        val plays = view.currentTrick.plays
        val leadSuitOrd = plays.firstOrNull()?.card?.suit?.ordinal ?: -1
        val curWin = if (plays.isNotEmpty()) GameEngine.determineTrickWinner(plays) else null
        var sumScore = 0.0
        var sumWeight = 0.0
        for (world in worlds) {
            val policies = FastPlayout.sampleSeatPolicies(n, view.viewerIndex, profiles, rng)
            val simTricks = FastPlayout.simulateRound(
                ruleSet = view.ruleSet,
                initialHands = world.handMasks,
                initialTricksWon = tricksWonArr,
                targetCalls = targetCalls,
                seatPolicies = policies,
                currentSeatStart = view.viewerIndex,
                trickLeadSuitStart = leadSuitOrd,
                trickWinCardStart = curWin?.card?.id ?: -1,
                trickWinSeatStart = curWin?.playerIndex ?: -1,
                trickPlaysCountStart = plays.size,
                focusSeat = view.viewerIndex,
                forcedFirstCardId = card.id,
                rng = rng,
            )
            sumScore += view.ruleSet.scoreRound(targetCalls[view.viewerIndex], simTricks) * world.weight
            sumWeight += world.weight
        }
        return if (sumWeight > 0.0) sumScore / sumWeight else 0.0
    }
}
