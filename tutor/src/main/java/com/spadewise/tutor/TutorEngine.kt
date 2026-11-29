package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.PublicGameView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin/JVM Call Bridge Tutor AI:
 * - Belief state tracking (unseen cards, proven voids, rank caps, removed cards, opponent profiles)
 * - Consistent deal sampling + bitmask PIMC playouts under mixed opponent policies
 * - Calibrated trick-count distribution & expected-score call optimizer
 * - Mathematically sound ClaimsEngine (zero false guaranteed claims)
 * - Post-game EV-loss and blunder reviewer
 *
 * Strictly adheres to the <= 300 ms time budget (default internal cap 160 ms).
 */
class TutorEngine(
    private val defaultCallRollouts: Int = 220,
    private val defaultPlayWorlds: Int = 160,
    private val defaultBudgetMs: Long = 160L,
) {
    /**
     * Computes optimal bid and full [CallInsight] from [view] without peeking at hidden cards.
     */
    fun adviseCall(view: PublicGameView, seed: Long, budgetMs: Long = defaultBudgetMs): CallInsight {
        require(view.phase == GamePhase.BIDDING) { "adviseCall requires BIDDING phase, got ${view.phase}" }
        val startNs = System.nanoTime()
        val deadlineNs = startNs + budgetMs * NANOS_PER_MS
        val rng = DeterministicRng(seed xor CALL_SALT)

        val belief = BeliefState.fromPublicView(view)
        val profiles = OpponentProfileStore.fromHistory(view.ruleSet.playerCount, view.roundHistory)
        val guaranteed = ClaimsEngine.computeGuaranteedTricks(belief)

        val worlds = BeliefSampler.sampleWorlds(belief, profiles, defaultCallRollouts, rng)
        val handSize = view.ruleSet.handSize
        val rawHistogram = DoubleArray(handSize + 1)
        var totalWeight = 0.0

        val n = view.ruleSet.playerCount
        val zeroTricks = IntArray(n)
        val baseCalls = IntArray(n) { seat -> view.calls[seat] ?: 0 }

        for (wIdx in worlds.indices) {
            if (wIdx >= MIN_ROLLOUTS && System.nanoTime() >= deadlineNs) break
            val world = worlds[wIdx]
            val estimatedCalls = IntArray(n) { seat ->
                val announced = baseCalls[seat]
                when {
                    announced > 0 -> announced
                    seat == view.viewerIndex -> handSize
                    else -> BeliefSampler.estimateHandStrengthTricks(world.handMasks[seat], n)
                        .roundToInt()
                        .coerceIn(view.ruleSet.minCall, view.ruleSet.maxCall)
                }
            }
            val policies = FastPlayout.sampleSeatPolicies(n, view.viewerIndex, profiles, rng)
            val tricks = FastPlayout.simulateRound(
                ruleSet = view.ruleSet,
                initialHands = world.handMasks,
                initialTricksWon = zeroTricks,
                targetCalls = estimatedCalls,
                seatPolicies = policies,
                currentSeatStart = view.roundLeaderIndex,
                trickLeadSuitStart = -1,
                trickWinCardStart = -1,
                trickWinSeatStart = -1,
                trickPlaysCountStart = 0,
                focusSeat = view.viewerIndex,
                forcedFirstCardId = -1,
                rng = rng,
            )
            rawHistogram[tricks.coerceIn(0, handSize)] += world.weight
            totalWeight += world.weight
        }

        val normWeight = if (totalWeight > 0.0) totalWeight else 1.0
        val rawProb = DoubleArray(handSize + 1) { k -> rawHistogram[k] / normWeight }
        val distribution = SelfPlayBidModel.predictDistributionOrNull(
            view = view,
            belief = belief,
            rawRolloutProb = rawProb,
            guaranteedMin = guaranteed.guaranteedTricks,
        ) ?: TutorAnalytics.calibrateDistribution(
            rawHistogram = rawHistogram,
            totalWeight = totalWeight,
            guaranteedMin = guaranteed.guaranteedTricks,
        )
        val expectedTricks = TutorAnalytics.expectedTricksOf(distribution)

        // Refine EV for the top 3 candidate calls via CRN call-conditioned rollouts (raw unsmoothed EV)
        // blended lightly with the calibrated self-play NN EV to capture both skill-gap and ducking.
        val baseEvaluations = TutorAnalytics.buildCallEvaluations(view, distribution)
        val evaluations = refineTopCallEvaluations(
            view = view,
            worlds = worlds,
            profiles = profiles,
            baseCalls = baseCalls,
            baseEvaluations = baseEvaluations,
            deadlineNs = deadlineNs,
            rng = rng.derive(0x5151L),
        )
        val bestEval = evaluations.maxWith(
            compareBy<CallEvaluation> { it.expectedScore }
                .thenBy { it.makeProbability }
                .thenBy { -abs(it.call - expectedTricks) },
        )

        val suitOdds = TutorAnalytics.computeKeySuitOdds(belief, worlds)
        val elapsedMs = ((System.nanoTime() - startNs) / NANOS_PER_MS).coerceAtLeast(0L)

        return CallInsight(
            viewerIndex = view.viewerIndex,
            recommendedCall = bestEval.call,
            guaranteedTricks = guaranteed.guaranteedTricks,
            guaranteedCards = guaranteed.guaranteedCards,
            trickDistribution = distribution,
            expectedTricks = expectedTricks,
            callEvTable = evaluations,
            suitOdds = suitOdds,
            voidInferences = TutorAnalytics.buildVoidInferences(belief, suitOdds),
            turnOrder = TutorAnalytics.buildBiddingTurnOrder(view),
            opponentNotes = TutorAnalytics.buildOpponentNotes(view, profiles),
            cardsPlayedCount = view.playedCards.size,
            cardsUnseenCount = belief.unseenCards.size,
            removedCardsCount = view.removedCardCount,
            decisionTimeMs = elapsedMs,
        )
    }

    /**
     * Computes optimal card play and full [PlayInsight] (including top-3 EV table) from [view].
     */
    fun advisePlay(view: PublicGameView, seed: Long, budgetMs: Long = defaultBudgetMs): PlayInsight {
        require(view.phase == GamePhase.PLAYING) { "advisePlay requires PLAYING phase, got ${view.phase}" }
        val startNs = System.nanoTime()
        val deadlineNs = startNs + budgetMs * NANOS_PER_MS
        val rng = DeterministicRng(seed xor PLAY_SALT)

        val belief = BeliefState.fromPublicView(view)
        val profiles = OpponentProfileStore.fromHistory(view.ruleSet.playerCount, view.roundHistory)
        val guaranteed = ClaimsEngine.computeGuaranteedTricks(belief)
        val legal = GameEngine.legalMovesForHand(view.viewerHand, view.currentTrick, view.ruleSet)
        require(legal.isNotEmpty()) { "No legal moves available for seat ${view.viewerIndex}" }

        val candidates = if (view.viewerHand.size <= ENDGAME_EXACT_CARDS) {
            legal
        } else {
            TutorAnalytics.selectStrategicCandidates(legal, belief)
        }
        val worlds = BeliefSampler.sampleWorlds(
            belief = belief,
            profiles = profiles,
            count = pickWorldCount(candidates.size, view.viewerHand.size),
            rng = rng,
        )
        val (evals, distByCard) = evaluateAllPlayCandidates(
            view = view,
            belief = belief,
            profiles = profiles,
            guaranteed = guaranteed,
            candidates = candidates,
            worlds = worlds,
            deadlineNs = deadlineNs,
            rng = rng,
        )

        val sorted = evals.sortedWith(
            compareByDescending<CardEvaluation> { it.expectedScore }
                .thenByDescending { it.winCurrentTrickProbability }
                .thenBy { it.card.suit.isTrump }
                .thenBy { it.card.rank.strength },
        )
        val bestScore = sorted.first().expectedScore
        val rankedTop = sorted.take(TOP_CANDIDATES_COUNT).map { ev ->
            ev.copy(evDeltaFromBest = TutorAnalytics.round2(ev.expectedScore - bestScore))
        }
        val best = rankedTop.first()
        val bestDist = distByCard[best.card] ?: DoubleArray(view.ruleSet.handSize + 1)

        val suitOdds = TutorAnalytics.computeKeySuitOdds(belief, worlds)
        val elapsedMs = ((System.nanoTime() - startNs) / NANOS_PER_MS).coerceAtLeast(0L)

        return PlayInsight(
            viewerIndex = view.viewerIndex,
            recommendedCard = best.card,
            isRecommendedWinGuaranteed = best.isGuaranteedTrickWin,
            recommendedWinProbability = best.winCurrentTrickProbability,
            leadSuit = view.currentTrick.leadSuit,
            guaranteedTricks = guaranteed.guaranteedTricks,
            guaranteedCards = guaranteed.guaranteedCards,
            trickDistribution = bestDist,
            expectedTricks = TutorAnalytics.expectedTricksOf(bestDist),
            topCandidates = rankedTop,
            callContext = TutorAnalytics.buildCallProgressContext(view, bestDist),
            suitOdds = suitOdds,
            voidInferences = TutorAnalytics.buildVoidInferences(belief, suitOdds),
            turnOrder = TutorAnalytics.buildPlayTurnOrder(view),
            opponentNotes = TutorAnalytics.buildOpponentNotes(view, profiles),
            cardsPlayedCount = view.playedCards.size,
            cardsUnseenCount = belief.unseenCards.size,
            removedCardsCount = view.removedCardCount,
            decisionTimeMs = elapsedMs,
        )
    }

    /**
     * Convenience wrapper choosing the tutor's recommended [GameAction] and its [TutorInsight].
     */
    fun decide(view: PublicGameView, seed: Long, budgetMs: Long = defaultBudgetMs): Pair<GameAction, TutorInsight> =
        when (view.phase) {
            GamePhase.BIDDING -> {
                val insight = adviseCall(view, seed, budgetMs)
                GameAction.PlaceCall(view.viewerIndex, insight.recommendedCall) to insight
            }
            GamePhase.PLAYING -> {
                val insight = advisePlay(view, seed, budgetMs)
                GameAction.PlayCard(view.viewerIndex, insight.recommendedCard) to insight
            }
            else -> throw IllegalArgumentException("Tutor cannot decide in phase ${view.phase}")
        }

    /**
     * Replays a recorded sequence of [actions] from [initialState], evaluating every decision
     * made by [focusSeat] to compute per-move EV loss and flag inaccuracies and blunders.
     */
    fun reviewActions(
        initialState: GameState,
        actions: List<GameAction>,
        focusSeat: Int,
        seed: Long,
        budgetPerDecisionMs: Long = 60L,
    ): List<MoveReview> {
        var state = initialState
        val reviews = mutableListOf<MoveReview>()
        actions.forEachIndexed { idx, action ->
            val review = evaluateReviewStep(state, idx, action, focusSeat, seed, budgetPerDecisionMs)
            if (review != null) reviews += review
            state = GameEngine.apply(state, action)
        }
        return reviews
    }

    private fun evaluateReviewStep(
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
                state.phase == GamePhase.BIDDING -> reviewCallAction(state, idx, action, view, stepSeed, budgetMs)
            action is GameAction.PlayCard &&
                action.playerIndex == focusSeat &&
                state.phase == GamePhase.PLAYING -> reviewPlayAction(state, idx, action, view, stepSeed, budgetMs)
            else -> null
        }
    }

    private fun reviewCallAction(
        state: GameState,
        idx: Int,
        action: GameAction.PlaceCall,
        view: PublicGameView,
        stepSeed: Long,
        budgetMs: Long,
    ): MoveReview {
        val insight = adviseCall(view, stepSeed, budgetMs)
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

    private fun reviewPlayAction(
        state: GameState,
        idx: Int,
        action: GameAction.PlayCard,
        view: PublicGameView,
        stepSeed: Long,
        budgetMs: Long,
    ): MoveReview {
        val insight = advisePlay(view, stepSeed, budgetMs)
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

    private fun pickWorldCount(candidateCount: Int, handSize: Int): Int {
        val base = when {
            candidateCount <= 1 -> 32
            handSize <= ENDGAME_EXACT_CARDS -> (defaultPlayWorlds * 5) / 4
            candidateCount <= 3 -> defaultPlayWorlds
            candidateCount <= 6 -> (defaultPlayWorlds * 3) / 4
            else -> defaultPlayWorlds / 2
        }
        return base.coerceAtLeast(24)
    }

    @Suppress("LongParameterList")
    private fun refineTopCallEvaluations(
        view: PublicGameView,
        worlds: List<SampledWorld>,
        profiles: OpponentProfileStore,
        baseCalls: IntArray,
        baseEvaluations: List<CallEvaluation>,
        deadlineNs: Long,
        rng: DeterministicRng,
    ): List<CallEvaluation> {
        val baseByCall = baseEvaluations.associateBy { it.call }
        val topCalls = baseEvaluations.sortedByDescending { it.expectedScore }.take(3).map { it.call }
        val n = view.ruleSet.playerCount
        val rules = view.ruleSet
        val zeroTricks = IntArray(n)
        val refineCount = minOf(worlds.size, CALL_REFINE_WORLDS)
        val sharedPolicies = Array(refineCount) {
            FastPlayout.sampleSeatPolicies(n, view.viewerIndex, profiles, rng)
        }
        val sharedSeeds = LongArray(refineCount) { rng.nextLong() }
        val refinedByCall = HashMap<Int, CallEvaluation>(topCalls.size)

        for (call in topCalls) {
            if (System.nanoTime() >= deadlineNs) break
            var sumEv = 0.0
            var sumMake = 0.0
            var sumUnder = 0.0
            var sumOver = 0.0
            var sumW = 0.0
            for (wIdx in 0 until refineCount) {
                val world = worlds[wIdx]
                val targetCalls = IntArray(n) { seat ->
                    when {
                        seat == view.viewerIndex -> call
                        baseCalls[seat] > 0 -> baseCalls[seat]
                        else -> BeliefSampler.estimateHandStrengthTricks(world.handMasks[seat], n)
                            .roundToInt()
                            .coerceIn(rules.minCall, rules.maxCall)
                    }
                }
                val tricks = FastPlayout.simulateRound(
                    ruleSet = rules,
                    initialHands = world.handMasks,
                    initialTricksWon = zeroTricks,
                    targetCalls = targetCalls,
                    seatPolicies = sharedPolicies[wIdx],
                    currentSeatStart = view.roundLeaderIndex,
                    trickLeadSuitStart = -1,
                    trickWinCardStart = -1,
                    trickWinSeatStart = -1,
                    trickPlaysCountStart = 0,
                    focusSeat = view.viewerIndex,
                    forcedFirstCardId = -1,
                    rng = DeterministicRng(sharedSeeds[wIdx]),
                )
                val w = world.weight
                sumEv += rules.scoreRound(call, tricks) * w
                if (rules.classifyOutcome(call, tricks).isMade) sumMake += w
                if (tricks < call - rules.underTolerance) sumUnder += w
                if (tricks > call + rules.overTolerance) sumOver += w
                sumW += w
            }
            if (sumW > 0.0) {
                val rawEv = sumEv / sumW
                val nnBase = baseByCall[call]
                val blendedEv = if (nnBase != null && rules.playerCount == 4) {
                    0.80 * rawEv + 0.20 * nnBase.expectedScore
                } else {
                    rawEv
                }
                refinedByCall[call] = CallEvaluation(
                    call = call,
                    expectedScore = TutorAnalytics.round2(blendedEv),
                    makeProbability = (sumMake / sumW).coerceIn(0.0, 1.0),
                    bustUnderProbability = (sumUnder / sumW).coerceIn(0.0, 1.0),
                    bustOverProbability = (sumOver / sumW).coerceIn(0.0, 1.0),
                )
            }
        }
        return baseEvaluations.map { ev -> refinedByCall[ev.call] ?: ev }
    }

    @Suppress("LongParameterList")
    private fun evaluateAllPlayCandidates(
        view: PublicGameView,
        belief: BeliefState,
        profiles: OpponentProfileStore,
        guaranteed: GuaranteedTricksProof,
        candidates: List<Card>,
        worlds: List<SampledWorld>,
        deadlineNs: Long,
        rng: DeterministicRng,
    ): Pair<List<CardEvaluation>, Map<Card, DoubleArray>> {
        val evals = ArrayList<CardEvaluation>(candidates.size)
        val distByCard = HashMap<Card, DoubleArray>(candidates.size)
        val n = view.ruleSet.playerCount
        val targetCalls = IntArray(n) { seat -> view.calls[seat] ?: view.ruleSet.minCall }
        val tricksWonArr = IntArray(n) { seat -> view.tricksWon[seat] }
        val plays = view.currentTrick.plays
        val leadSuitOrd = plays.firstOrNull()?.card?.suit?.ordinal ?: -1
        val curWinPlay = if (plays.isNotEmpty()) GameEngine.determineTrickWinner(plays) else null
        val sharedPolicies = Array(worlds.size) {
            FastPlayout.sampleSeatPolicies(n, view.viewerIndex, profiles, rng)
        }
        val sharedSeeds = LongArray(worlds.size) { rng.nextLong() }

        for (candidate in candidates) {
            val (eval, dist) = evaluatePlayCandidate(
                view = view,
                belief = belief,
                guaranteed = guaranteed,
                candidate = candidate,
                worlds = worlds,
                sharedPolicies = sharedPolicies,
                sharedSeeds = sharedSeeds,
                targetCalls = targetCalls,
                tricksWonArr = tricksWonArr,
                leadSuitOrd = leadSuitOrd,
                curWinCardId = curWinPlay?.card?.id ?: -1,
                curWinSeat = curWinPlay?.playerIndex ?: -1,
                deadlineNs = deadlineNs,
            )
            evals += eval
            distByCard[candidate] = dist
        }
        return evals to distByCard
    }

    @Suppress("LongParameterList")
    private fun evaluatePlayCandidate(
        view: PublicGameView,
        belief: BeliefState,
        guaranteed: GuaranteedTricksProof,
        candidate: Card,
        worlds: List<SampledWorld>,
        sharedPolicies: Array<Array<BotPolicy>>,
        sharedSeeds: LongArray,
        targetCalls: IntArray,
        tricksWonArr: IntArray,
        leadSuitOrd: Int,
        curWinCardId: Int,
        curWinSeat: Int,
        deadlineNs: Long,
    ): Pair<CardEvaluation, DoubleArray> {
        val handSize = view.ruleSet.handSize
        val myCall = targetCalls[view.viewerIndex]
        val isGuaranteedWin = ClaimsEngine.isCardGuaranteedToWinCurrentTrick(belief, candidate)
        val hist = DoubleArray(handSize + 1)
        var sumScore = 0.0
        var sumTricks = 0.0
        var sumWinTrick = 0.0
        var sumWeight = 0.0

        for (wIdx in worlds.indices) {
            if (wIdx >= MIN_WORLDS_PER_MOVE && System.nanoTime() >= deadlineNs) break
            val world = worlds[wIdx]
            val simTricks = FastPlayout.simulateRound(
                ruleSet = view.ruleSet,
                initialHands = world.handMasks,
                initialTricksWon = tricksWonArr,
                targetCalls = targetCalls,
                seatPolicies = sharedPolicies[wIdx],
                currentSeatStart = view.viewerIndex,
                trickLeadSuitStart = leadSuitOrd,
                trickWinCardStart = curWinCardId,
                trickWinSeatStart = curWinSeat,
                trickPlaysCountStart = view.currentTrick.plays.size,
                focusSeat = view.viewerIndex,
                forcedFirstCardId = candidate.id,
                rng = DeterministicRng(sharedSeeds[wIdx]),
            )
            val w = world.weight
            hist[simTricks.coerceIn(0, handSize)] += w
            sumScore += view.ruleSet.scoreRound(myCall, simTricks) * w
            sumTricks += simTricks * w
            sumWeight += w
            if (isGuaranteedWin || TutorAnalytics.winsTrickInWorld(belief, world, candidate)) {
                sumWinTrick += w
            }
        }

        val normWeight = if (sumWeight > 0.0) sumWeight else 1.0
        val dist = TutorAnalytics.calibrateDistribution(
            rawHistogram = hist,
            totalWeight = normWeight,
            guaranteedMin = view.tricksWon[view.viewerIndex] + guaranteed.guaranteedTricks,
        )
        val eval = CardEvaluation(
            card = candidate,
            expectedScore = TutorAnalytics.round2(sumScore / normWeight),
            expectedTotalTricks = TutorAnalytics.round2(sumTricks / normWeight),
            winCurrentTrickProbability = if (isGuaranteedWin) 1.0 else (sumWinTrick / normWeight).coerceIn(0.0, 1.0),
            isGuaranteedTrickWin = isGuaranteedWin,
            evDeltaFromBest = 0.0,
        )
        return eval to dist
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

    companion object {
        private const val NANOS_PER_MS: Long = 1_000_000L
        private const val MIN_ROLLOUTS: Int = 36
        private const val CALL_REFINE_WORLDS: Int = 140
        private const val ENDGAME_EXACT_CARDS: Int = 5
        private const val MIN_WORLDS_PER_MOVE: Int = 16
        private const val TOP_CANDIDATES_COUNT: Int = 3
        private const val CALL_SALT: Long = 0x1A2B3C4D5E6F7788L
        private const val PLAY_SALT: Long = 0x778899AABBCCDDEEL
        private const val REVIEW_SALT: Long = 0x0F1E2D3C4B5A6978L
        private const val BLUNDER_EV_THRESHOLD: Double = 0.45
        private const val INACCURACY_EV_THRESHOLD: Double = 0.15
    }
}
