package com.spadewise.tutor

import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.RuleSet
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Offline Phase-2 v2 call-conditioned self-play training dataset exporter
 * (gated by `-Dspadewise.exportSelfPlay=true`).
 *
 * Uses strictly disjoint training seeds (`60_000_000..63_600_000`) with ZERO overlap with
 * `MetricsBenchmarkTest` (`10_000_000..11_310_000`). Includes mixed self-play, diverse bots,
 * and 20% off-policy call exploration (`chosenCall +/- 1`) so [SelfPlayBidModel] learns exact
 * counterfactual `P(actualTricks | hand, call)` distributions for the Iteration 7 Tutor.
 */
class SelfPlayTrainingExportTest {

    @Test
    fun `export disjoint self play training dataset when enabled`() {
        assumeTrue(
            System.getProperty("spadewise.exportSelfPlay").equals("true", ignoreCase = true),
        )
        val outPath = System.getProperty("spadewise.exportPath")
            ?.takeIf { it.isNotBlank() }
            ?: "build/selfplay_v2_train.csv"

        val rounds = 24_000
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 16)
        val pool = Executors.newFixedThreadPool(threads)
        val chunk = (rounds + threads - 1) / threads
        val tutor = TutorEngine()
        val fastSelfOpp = TutorEngine(defaultCallRollouts = 56, defaultPlayWorlds = 36, defaultBudgetMs = 30L)
        val rules = RuleSet(
            playerCount = 4,
            startingPlayerIndex = 0,
            minCall = 1,
            underTolerance = 0,
            overTolerance = 2,
            gameEndCondition = GameEndCondition.BestOfRounds(1),
            redealEnabled = false,
        )

        val tasks = (0 until threads).mapNotNull { t ->
            val start = t * chunk
            val end = minOf(rounds, start + chunk)
            if (start >= end) return@mapNotNull null
            Callable {
                val rows = ArrayList<String>(end - start)
                var sumPts = 0.0
                var underBusts = 0
                var overBusts = 0
                for (i in start until end) {
                    val rec = runOneTrainingRound(tutor, fastSelfOpp, rules, i)
                    rows += rec.csvRow
                    sumPts += rec.roundScore
                    if (rec.actualTricks < rec.playedCall) underBusts++
                    if (rec.actualTricks > rec.playedCall + rules.overTolerance) overBusts++
                }
                ExportChunk(rows, sumPts, underBusts, overBusts)
            }
        }

        val outFile = File(outPath)
        outFile.parentFile?.mkdirs()
        var totalPts = 0.0
        var totalUnder = 0
        var totalOver = 0
        try {
            outFile.bufferedWriter().use { bw ->
                pool.invokeAll(tasks).forEach { fut ->
                    val part = fut.get()
                    part.rows.forEach { line ->
                        bw.write(line)
                        bw.newLine()
                    }
                    totalPts += part.sumPts
                    totalUnder += part.underBusts
                    totalOver += part.overBusts
                }
            }
        } finally {
            pool.shutdownNow()
        }
        val msg = "Exported %d v2 self-play rows to %s | meanPts=%.4f underBust=%.2f%% overBust=%.2f%%"
        println(
            String.format(
                Locale.US,
                msg,
                rounds,
                outFile.absolutePath,
                totalPts / rounds,
                totalUnder * 100.0 / rounds,
                totalOver * 100.0 / rounds,
            ),
        )
    }

    private data class ExportChunk(val rows: List<String>, val sumPts: Double, val underBusts: Int, val overBusts: Int)

    private data class RoundRow(val csvRow: String, val roundScore: Double, val playedCall: Int, val actualTricks: Int)

    private fun runOneTrainingRound(tutor: TutorEngine, fastSelf: TutorEngine, rules: RuleSet, idx: Int): RoundRow {
        val tutorSeat = idx % 4
        val seed = TRAIN_SEED_BASE + idx.toLong() * 151L
        val oppRng = DeterministicRng(seed xor 0x7711_2233L)
        // Unconfounded from tutorSeat (idx % 4): every seat sees every opponent archetype & exploration equally.
        val mode = (idx / 4) % 4
        val botPerms: List<List<CallBridgeBot>> = listOf(
            listOf(HeuristicBaselineBot, GreedyBaselineBot, RandomishBaselineBot),
            listOf(HeuristicBaselineBot, RandomishBaselineBot, GreedyBaselineBot),
            listOf(GreedyBaselineBot, HeuristicBaselineBot, RandomishBaselineBot),
            listOf(GreedyBaselineBot, RandomishBaselineBot, HeuristicBaselineBot),
            listOf(RandomishBaselineBot, HeuristicBaselineBot, GreedyBaselineBot),
            listOf(RandomishBaselineBot, GreedyBaselineBot, HeuristicBaselineBot),
        )
        val bots = botPerms[(idx / 16) % botPerms.size]
        val casualBots: List<CallBridgeBot> = if ((idx / 16) % 2 == 0) {
            listOf(HeuristicBaselineBot, HeuristicBaselineBot, GreedyBaselineBot)
        } else {
            listOf(HeuristicBaselineBot, HeuristicBaselineBot, RandomishBaselineBot)
        }

        var state = GameEngine.newMatch(rules, seed)
        var bidFeatures = FloatArray(SelfPlayBidModel.FEATURE_COUNT)
        var guaranteedMin = 0
        var playedCall = 1
        var explored = 0

        var step = 0
        while (state.phase != GamePhase.MATCH_OVER && state.phase != GamePhase.ROUND_OVER) {
            val seat = state.currentPlayerIndex
            val view = GameEngine.publicView(state, seat)
            val stepSeed = seed xor (step.toLong() * 0x9E37L)
            val action = when {
                seat == tutorSeat && state.phase == GamePhase.BIDDING -> {
                    val belief = BeliefState.fromPublicView(view)
                    val insight = tutor.adviseCall(view, stepSeed)
                    val baseCall = insight.recommendedCall
                    // Unconfounded 20% off-policy exploration (+/- 1 call) across all 4 seat positions
                    val exploreRoll = (idx / 4) % 10
                    playedCall = when (exploreRoll) {
                        0 -> (baseCall + 1).coerceIn(rules.minCall, rules.maxCall)
                        5 -> (baseCall - 1).coerceIn(rules.minCall, rules.maxCall)
                        else -> baseCall
                    }
                    explored = if (playedCall != baseCall) 1 else 0
                    val (rawHist, condHist) = extractBidRolloutHistograms(view, belief, playedCall, stepSeed)
                    bidFeatures = SelfPlayBidModel.extractCallConditionedFeatures(
                        view = view,
                        belief = belief,
                        rawRolloutProb = rawHist,
                        callCondProb = condHist,
                        candidateCall = playedCall,
                        guaranteedMin = insight.guaranteedTricks,
                    )
                    guaranteedMin = insight.guaranteedTricks
                    GameAction.PlaceCall(seat, playedCall)
                }
                seat == tutorSeat -> GameAction.PlayCard(seat, tutor.advisePlay(view, stepSeed).recommendedCard)
                mode == 0 -> fastSelf.decide(view, stepSeed).first
                mode == 3 -> casualBots[((seat - tutorSeat + 4) % 4) - 1].chooseAction(view, oppRng)
                else -> bots[((seat - tutorSeat + 4) % 4) - 1].chooseAction(view, oppRng)
            }
            state = GameEngine.apply(state, action)
            step++
        }

        val summary = state.roundHistory.last()
        val actualTricks = summary.tricksWon[tutorSeat]
        val score = summary.roundScores[tutorSeat]
        val sb = StringBuilder(420)
        for (k in bidFeatures.indices) {
            if (k > 0) sb.append(',')
            sb.append(String.format(Locale.US, "%.5f", bidFeatures[k]))
        }
        sb.append(',').append(guaranteedMin)
        sb.append(',').append(actualTricks)
        sb.append(',').append(playedCall)
        sb.append(',').append(String.format(Locale.US, "%.2f", score))
        sb.append(',').append(mode)
        sb.append(',').append(explored)
        return RoundRow(sb.toString(), score, playedCall, actualTricks)
    }

    private fun extractBidRolloutHistograms(
        view: PublicGameView,
        belief: BeliefState,
        candidateCall: Int,
        seed: Long,
    ): Pair<DoubleArray, DoubleArray> {
        val rng = DeterministicRng(seed xor 0x1A2B3C4D5E6F7788L)
        val profiles = OpponentProfileStore.fromPublicView(view)
        val worlds = BeliefSampler.sampleWorlds(belief, profiles, 220, rng)
        val n = view.ruleSet.playerCount
        val handSize = view.ruleSet.handSize
        val rawHist = DoubleArray(handSize + 1)
        val condHist = DoubleArray(handSize + 1)
        var sumW = 0.0
        val zeros = IntArray(n)
        val baseCalls = IntArray(n) { seat -> view.calls[seat] ?: 0 }
        for (world in worlds) {
            val pol = FastPlayout.sampleSeatPolicies(n, view.viewerIndex, profiles, rng)
            val worldSeed = rng.nextLong()
            val rawCalls = IntArray(n) { seat ->
                when {
                    baseCalls[seat] > 0 -> baseCalls[seat]
                    seat == view.viewerIndex -> handSize
                    else -> BeliefSampler.estimateHandStrengthTricks(world.handMasks[seat], n)
                        .roundToInt()
                        .coerceIn(view.ruleSet.minCall, view.ruleSet.maxCall)
                }
            }
            val condCalls = rawCalls.copyOf().apply { this[view.viewerIndex] = candidateCall }
            val trRaw = FastPlayout.simulateRound(
                ruleSet = view.ruleSet,
                initialHands = world.handMasks,
                initialTricksWon = zeros,
                targetCalls = rawCalls,
                seatPolicies = pol,
                currentSeatStart = view.roundLeaderIndex,
                trickLeadSuitStart = -1,
                trickWinCardStart = -1,
                trickWinSeatStart = -1,
                trickPlaysCountStart = 0,
                focusSeat = view.viewerIndex,
                forcedFirstCardId = -1,
                rng = DeterministicRng(worldSeed),
            )
            val trCond = FastPlayout.simulateRound(
                ruleSet = view.ruleSet,
                initialHands = world.handMasks,
                initialTricksWon = zeros,
                targetCalls = condCalls,
                seatPolicies = pol,
                currentSeatStart = view.roundLeaderIndex,
                trickLeadSuitStart = -1,
                trickWinCardStart = -1,
                trickWinSeatStart = -1,
                trickPlaysCountStart = 0,
                focusSeat = view.viewerIndex,
                forcedFirstCardId = -1,
                rng = DeterministicRng(worldSeed),
            )
            rawHist[trRaw.coerceIn(0, handSize)] += world.weight
            condHist[trCond.coerceIn(0, handSize)] += world.weight
            sumW += world.weight
        }
        val norm = if (sumW > 0.0) sumW else 1.0
        for (k in rawHist.indices) {
            rawHist[k] /= norm
            condHist[k] /= norm
        }
        return rawHist to condHist
    }

    companion object {
        private const val TRAIN_SEED_BASE: Long = 70_000_000L
    }
}
