package com.spadewise.tutor

import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.PublicGameView
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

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
    private val defaultCallRollouts: Int = 260,
    private val defaultPlayWorlds: Int = 220,
    private val defaultBudgetMs: Long = 160L,
) {
    /**
     * Computes optimal bid and full [CallInsight] from [view] without peeking at hidden cards.
     */
    fun adviseCall(view: PublicGameView, seed: Long, budgetMs: Long = defaultBudgetMs): CallInsight {
        require(view.phase == GamePhase.BIDDING) { "adviseCall requires BIDDING phase, got ${view.phase}" }
        val startMark = TimeSource.Monotonic.markNow()
        val deadline = startMark + budgetMs.milliseconds
        val rng = DeterministicRng(seed xor CALL_SALT)

        val belief = BeliefState.fromPublicView(view)
        val profiles = OpponentProfileStore.fromPublicView(view)
        val guaranteed = ClaimsEngine.computeGuaranteedTricks(belief)

        val worlds = BeliefSampler.sampleWorlds(belief, profiles, defaultCallRollouts, rng)
        val handSize = view.ruleSet.handSize
        val rawHistogram = DoubleArray(handSize + 1)
        var totalWeight = 0.0

        val n = view.ruleSet.playerCount
        val zeroTricks = IntArray(n)
        val baseCalls = IntArray(n) { seat -> view.calls[seat] ?: 0 }

        for (wIdx in worlds.indices) {
            if (wIdx >= MIN_ROLLOUTS && deadline.hasPassedNow()) break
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
        val baseDistribution = TutorAnalytics.calibrateDistribution(
            rawHistogram = rawHistogram,
            totalWeight = totalWeight,
            guaranteedMin = guaranteed.guaranteedTricks,
        )
        val baseEvaluations = TutorAnalytics.buildCallEvaluations(view, baseDistribution)
        val refined = PlayEvaluator.refineTopCallEvaluations(
            view = view,
            belief = belief,
            worlds = worlds,
            profiles = profiles,
            baseCalls = baseCalls,
            rawProb = rawProb,
            baseEvaluations = baseEvaluations,
            guaranteedMin = guaranteed.guaranteedTricks,
            deadline = deadline,
            rng = rng.derive(0x5151L),
        )
        val evaluations = refined.evaluations
        val baseExpectedTricks = TutorAnalytics.expectedTricksOf(baseDistribution)
        val bestEval = evaluations.maxWith(
            compareBy<CallEvaluation> { it.expectedScore }
                .thenBy { it.makeProbability }
                .thenBy { -abs(it.call - baseExpectedTricks) },
        )
        val distribution = refined.distByCall[bestEval.call] ?: baseDistribution
        val expectedTricks = TutorAnalytics.expectedTricksOf(distribution)

        val suitOdds = TutorAnalytics.computeKeySuitOdds(belief, worlds)
        val elapsedMs = startMark.elapsedNow().inWholeMilliseconds.coerceAtLeast(0L)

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
            viewerHand = view.viewerHand,
            currentTrickPlays = view.currentTrick.plays,
            playedCards = view.playedCards,
            legalCards = emptyList(),
            activeRuleSet = view.ruleSet,
        )
    }

    /**
     * Computes optimal card play and full [PlayInsight] (including top-3 EV table) from [view].
     */
    fun advisePlay(view: PublicGameView, seed: Long, budgetMs: Long = defaultBudgetMs): PlayInsight {
        require(view.phase == GamePhase.PLAYING) { "advisePlay requires PLAYING phase, got ${view.phase}" }
        val startMark = TimeSource.Monotonic.markNow()
        val deadline = startMark + budgetMs.milliseconds
        val rng = DeterministicRng(seed xor PLAY_SALT)

        val belief = BeliefState.fromPublicView(view)
        val profiles = OpponentProfileStore.fromPublicView(view)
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
        val (evals, distByCard) = PlayEvaluator.evaluateAllPlayCandidates(
            view = view,
            belief = belief,
            profiles = profiles,
            guaranteed = guaranteed,
            candidates = candidates,
            worlds = worlds,
            deadline = deadline,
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
        val elapsedMs = startMark.elapsedNow().inWholeMilliseconds.coerceAtLeast(0L)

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
            viewerHand = view.viewerHand,
            currentTrickPlays = view.currentTrick.plays,
            playedCards = view.playedCards,
            legalCards = legal,
            activeRuleSet = view.ruleSet,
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
    ): List<MoveReview> = TutorReviewer.reviewActions(
        tutor = this,
        initialState = initialState,
        actions = actions,
        focusSeat = focusSeat,
        seed = seed,
        budgetPerDecisionMs = budgetPerDecisionMs,
    )

    private fun pickWorldCount(candidateCount: Int, handSize: Int): Int {
        val base = when {
            candidateCount <= 1 -> 32
            handSize <= ENDGAME_EXACT_CARDS -> (defaultPlayWorlds * 11) / 10
            candidateCount <= 3 -> defaultPlayWorlds
            candidateCount <= 6 -> (defaultPlayWorlds * 3) / 4
            else -> (defaultPlayWorlds * 3) / 5
        }
        return base.coerceAtLeast(24)
    }

    companion object {
        private const val MIN_ROLLOUTS: Int = 36
        private const val ENDGAME_EXACT_CARDS: Int = 6
        private const val TOP_CANDIDATES_COUNT: Int = 3
        private const val CALL_SALT: Long = 0x1A2B3C4D5E6F7788L
        private const val PLAY_SALT: Long = 0x778899AABBCCDDEEL
    }
}
