package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameEngine
import com.spadewise.engine.PublicGameView
import kotlin.math.roundToInt
import kotlin.time.TimeMark

/** Result of CRN call-conditioned refinement, including calibrated per-call distributions. */
internal data class RefinedCallResult(val evaluations: List<CallEvaluation>, val distByCall: Map<Int, DoubleArray>)

/**
 * CRN (Common Random Numbers) rollout evaluators for candidate calls and plays.
 */
internal object PlayEvaluator {
    private const val CALL_REFINE_WORLDS: Int = 180
    private const val TOP_CALLS_TO_REFINE: Int = 4
    private const val MIN_WORLDS_PER_MOVE: Int = 16
    private const val ENDGAME_SOLVER_MAX_HAND: Int = 6

    @Suppress("LongParameterList")
    fun refineTopCallEvaluations(
        view: PublicGameView,
        belief: BeliefState,
        worlds: List<SampledWorld>,
        profiles: OpponentProfileStore,
        baseCalls: IntArray,
        rawProb: DoubleArray,
        baseEvaluations: List<CallEvaluation>,
        guaranteedMin: Int,
        deadline: TimeMark,
        rng: DeterministicRng,
    ): RefinedCallResult {
        val sortedBase = baseEvaluations.sortedByDescending { it.expectedScore }
        val bestBaseCall = sortedBase.first().call
        val rules = view.ruleSet
        val topCalls = buildList {
            sortedBase.take(TOP_CALLS_TO_REFINE - 1).forEach { add(it.call) }
            val stepUp = (bestBaseCall + 1).coerceIn(rules.minCall, rules.maxCall)
            if (stepUp !in this) add(stepUp)
            sortedBase.forEach { ev ->
                if (size < TOP_CALLS_TO_REFINE && ev.call !in this) add(ev.call)
            }
        }
        val n = rules.playerCount
        val handSize = rules.handSize
        val zeroTricks = IntArray(n)
        val refineCount = minOf(worlds.size, CALL_REFINE_WORLDS)
        val sharedPolicies = Array(refineCount) {
            FastPlayout.sampleSeatPolicies(n, view.viewerIndex, profiles, rng)
        }
        val sharedSeeds = LongArray(refineCount) { rng.nextLong() }
        val refinedByCall = HashMap<Int, CallEvaluation>(topCalls.size)
        val distByCall = HashMap<Int, DoubleArray>(topCalls.size)

        for (call in topCalls) {
            if (deadline.hasPassedNow()) break
            val hist = DoubleArray(handSize + 1)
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
                hist[tricks.coerceIn(0, handSize)] += world.weight
                sumW += world.weight
            }
            if (sumW > 0.0) {
                val condProb = DoubleArray(handSize + 1) { k -> hist[k] / sumW }
                val nnDist = RuleConditionedNet.predictValueDistributionOrNull(view, candidateCall = call)
                    ?: SelfPlayBidModel.predictCallConditionedOrNull(
                        view = view,
                        belief = belief,
                        rawRolloutProb = rawProb,
                        callCondProb = condProb,
                        candidateCall = call,
                        guaranteedMin = guaranteedMin,
                    )
                val evalDist = nnDist ?: condProb
                distByCall[call] = nnDist ?: TutorAnalytics.calibrateDistribution(hist, sumW, guaranteedMin)
                refinedByCall[call] = evaluateCallFromDistribution(rules, call, evalDist)
            }
        }
        val merged = baseEvaluations.map { ev -> refinedByCall[ev.call] ?: ev }
        return RefinedCallResult(merged, distByCall)
    }

    private fun evaluateCallFromDistribution(
        rules: com.spadewise.engine.RuleSet,
        call: Int,
        dist: DoubleArray,
    ): CallEvaluation {
        var ev = 0.0
        var pMake = 0.0
        var pUnder = 0.0
        var pOver = 0.0
        for (k in dist.indices) {
            val pk = dist[k]
            if (pk <= 0.0) continue
            ev += pk * rules.scoreRound(call, k)
            if (rules.classifyOutcome(call, k).isMade) pMake += pk
            if (k < call - rules.underTolerance) pUnder += pk
            if (k > call + rules.overTolerance) pOver += pk
        }
        return CallEvaluation(
            call = call,
            expectedScore = TutorAnalytics.round4(ev),
            makeProbability = pMake.coerceIn(0.0, 1.0),
            bustUnderProbability = pUnder.coerceIn(0.0, 1.0),
            bustOverProbability = pOver.coerceIn(0.0, 1.0),
        )
    }

    @Suppress("LongParameterList")
    fun evaluateAllPlayCandidates(
        view: PublicGameView,
        belief: BeliefState,
        profiles: OpponentProfileStore,
        guaranteed: GuaranteedTricksProof,
        candidates: List<Card>,
        worlds: List<SampledWorld>,
        deadline: TimeMark,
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

        val count = candidates.size
        val handSize = view.ruleSet.handSize
        val myCall = targetCalls[view.viewerIndex]
        val curWinCardId = curWinPlay?.card?.id ?: -1
        val curWinSeat = curWinPlay?.playerIndex ?: -1
        val useExactEndgame = view.viewerHand.size <= ENDGAME_SOLVER_MAX_HAND

        val guaranteedWins = BooleanArray(count) { idx ->
            ClaimsEngine.isCardGuaranteedToWinCurrentTrick(belief, candidates[idx])
        }
        val hists = Array(count) { DoubleArray(handSize + 1) }
        val sumScores = DoubleArray(count)
        val sumTricks = DoubleArray(count)
        val sumWinTricks = DoubleArray(count)
        val sumWeights = DoubleArray(count)

        for (wIdx in worlds.indices) {
            if (wIdx >= MIN_WORLDS_PER_MOVE && deadline.hasPassedNow()) break
            val world = worlds[wIdx]
            val w = world.weight
            val policies = sharedPolicies[wIdx]
            val worldSeed = sharedSeeds[wIdx]
            for (cIdx in 0 until count) {
                val candidate = candidates[cIdx]
                val simTricks = if (useExactEndgame) {
                    EndgameSolver.solveBestResponseTricks(
                        ruleSet = view.ruleSet,
                        initialHands = world.handMasks,
                        initialTricksWon = tricksWonArr,
                        targetCalls = targetCalls,
                        seatPolicies = policies,
                        currentSeatStart = view.viewerIndex,
                        trickLeadSuitStart = leadSuitOrd,
                        trickWinCardStart = curWinCardId,
                        trickWinSeatStart = curWinSeat,
                        trickPlaysCountStart = view.currentTrick.plays.size,
                        focusSeat = view.viewerIndex,
                        forcedFirstCardId = candidate.id,
                        worldSeed = worldSeed,
                    )
                } else {
                    FastPlayout.simulateRound(
                        ruleSet = view.ruleSet,
                        initialHands = world.handMasks,
                        initialTricksWon = tricksWonArr,
                        targetCalls = targetCalls,
                        seatPolicies = policies,
                        currentSeatStart = view.viewerIndex,
                        trickLeadSuitStart = leadSuitOrd,
                        trickWinCardStart = curWinCardId,
                        trickWinSeatStart = curWinSeat,
                        trickPlaysCountStart = view.currentTrick.plays.size,
                        focusSeat = view.viewerIndex,
                        forcedFirstCardId = candidate.id,
                        rng = DeterministicRng(worldSeed),
                    )
                }
                hists[cIdx][simTricks.coerceIn(0, handSize)] += w
                sumScores[cIdx] += view.ruleSet.scoreRound(myCall, simTricks) * w
                sumTricks[cIdx] += simTricks * w
                sumWeights[cIdx] += w
                if (guaranteedWins[cIdx] || TutorAnalytics.winsTrickInWorld(belief, world, candidate)) {
                    sumWinTricks[cIdx] += w
                }
            }
        }

        val guaranteedMin = view.tricksWon[view.viewerIndex] + guaranteed.guaranteedTricks
        for (cIdx in 0 until count) {
            val candidate = candidates[cIdx]
            val normWeight = if (sumWeights[cIdx] > 0.0) sumWeights[cIdx] else 1.0
            val dist = TutorAnalytics.calibrateDistribution(
                rawHistogram = hists[cIdx],
                totalWeight = normWeight,
                guaranteedMin = guaranteedMin,
            )
            val isGuaranteedWin = guaranteedWins[cIdx]
            evals += CardEvaluation(
                card = candidate,
                expectedScore = TutorAnalytics.round4(sumScores[cIdx] / normWeight),
                expectedTotalTricks = TutorAnalytics.round2(sumTricks[cIdx] / normWeight),
                winCurrentTrickProbability = if (isGuaranteedWin) {
                    1.0
                } else {
                    (sumWinTricks[cIdx] / normWeight).coerceIn(0.0, 1.0)
                },
                isGuaranteedTrickWin = isGuaranteedWin,
                evDeltaFromBest = 0.0,
            )
            distByCard[candidate] = dist
        }
        return evals to distByCard
    }
}
