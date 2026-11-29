package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameEngine
import com.spadewise.engine.PublicGameView
import kotlin.math.roundToInt

/**
 * CRN (Common Random Numbers) rollout evaluators for candidate calls and plays.
 */
internal object PlayEvaluator {
    private const val CALL_REFINE_WORLDS: Int = 180
    private const val MIN_WORLDS_PER_MOVE: Int = 16
    private const val ENDGAME_SOLVER_MAX_HAND: Int = 6

    @Suppress("LongParameterList")
    fun refineTopCallEvaluations(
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
                    expectedScore = TutorAnalytics.round4(blendedEv),
                    makeProbability = (sumMake / sumW).coerceIn(0.0, 1.0),
                    bustUnderProbability = (sumUnder / sumW).coerceIn(0.0, 1.0),
                    bustOverProbability = (sumOver / sumW).coerceIn(0.0, 1.0),
                )
            }
        }
        return baseEvaluations.map { ev -> refinedByCall[ev.call] ?: ev }
    }

    @Suppress("LongParameterList")
    fun evaluateAllPlayCandidates(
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

        val useExactEndgame = view.viewerHand.size <= ENDGAME_SOLVER_MAX_HAND
        for (wIdx in worlds.indices) {
            if (wIdx >= MIN_WORLDS_PER_MOVE && System.nanoTime() >= deadlineNs) break
            val world = worlds[wIdx]
            val simTricks = if (useExactEndgame) {
                EndgameSolver.solveBestResponseTricks(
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
                    worldSeed = sharedSeeds[wIdx],
                )
            } else {
                FastPlayout.simulateRound(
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
            }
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
            expectedScore = TutorAnalytics.round4(sumScore / normWeight),
            expectedTotalTricks = TutorAnalytics.round2(sumTricks / normWeight),
            winCurrentTrickProbability = if (isGuaranteedWin) 1.0 else (sumWinTrick / normWeight).coerceIn(0.0, 1.0),
            isGuaranteedTrickWin = isGuaranteedWin,
            evDeltaFromBest = 0.0,
        )
        return eval to dist
    }
}
