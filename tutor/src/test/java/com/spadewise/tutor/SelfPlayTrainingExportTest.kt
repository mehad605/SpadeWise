package com.spadewise.tutor

import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.RuleSet
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Offline self-play training dataset exporter (gated by `-Dspadewise.exportSelfPlay=true`).
 *
 * Uses strictly disjoint training seeds (`50_000_000..50_020_000`) with ZERO overlap with
 * `MetricsBenchmarkTest` (`10_000_000..10_010_000`), simulating mixed self-play and diverse
 * opponent rounds to train [SelfPlayBidModel].
 */
class SelfPlayTrainingExportTest {

    @Test
    fun `export disjoint self play training dataset when enabled`() {
        assumeTrue(
            System.getProperty("spadewise.exportSelfPlay").equals("true", ignoreCase = true),
        )
        val outPath = System.getProperty("spadewise.exportPath")
            ?.takeIf { it.isNotBlank() }
            ?: "build/selfplay_train.csv"

        val rounds = 12_000
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 16)
        val pool = Executors.newFixedThreadPool(threads)
        val chunk = (rounds + threads - 1) / threads
        val tutor = TutorEngine()
        val fastSelfOpp = TutorEngine(defaultCallRollouts = 48, defaultPlayWorlds = 32, defaultBudgetMs = 30L)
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
                var sumBias = 0.0
                for (i in start until end) {
                    val rec = runOneTrainingRound(tutor, fastSelfOpp, rules, i)
                    rows += rec.csvRow
                    sumPts += rec.roundScore
                    if (rec.actualTricks < rec.chosenCall) underBusts++
                    if (rec.actualTricks > rec.chosenCall + rules.overTolerance) overBusts++
                    sumBias += (rec.actualTricks - rec.rolloutExp)
                }
                ExportChunk(rows, sumPts, underBusts, overBusts, sumBias)
            }
        }

        val outFile = File(outPath)
        outFile.parentFile?.mkdirs()
        var totalPts = 0.0
        var totalUnder = 0
        var totalOver = 0
        var totalBias = 0.0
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
                    totalBias += part.sumBias
                }
            }
        } finally {
            pool.shutdownNow()
        }
        val msg = "Exported %d self-play rows to %s | meanPts=%.4f " +
            "underBust=%.2f%% overBust=%.2f%% meanBias(act-exp)=%+.4f"
        println(
            String.format(
                Locale.US,
                msg,
                rounds,
                outFile.absolutePath,
                totalPts / rounds,
                totalUnder * 100.0 / rounds,
                totalOver * 100.0 / rounds,
                totalBias / rounds,
            ),
        )
    }

    private data class ExportChunk(
        val rows: List<String>,
        val sumPts: Double,
        val underBusts: Int,
        val overBusts: Int,
        val sumBias: Double,
    )

    private data class RoundRow(
        val csvRow: String,
        val roundScore: Double,
        val chosenCall: Int,
        val actualTricks: Int,
        val rolloutExp: Double,
    )

    private fun runOneTrainingRound(tutor: TutorEngine, fastSelf: TutorEngine, rules: RuleSet, idx: Int): RoundRow {
        val tutorSeat = idx % 4
        val seed = TRAIN_SEED_BASE + idx.toLong() * 137L
        val oppRng = DeterministicRng(seed xor 0x7711_2233L)
        val pureSelfPlay = (idx % 3) == 0
        val bots: List<CallBridgeBot> = listOf(HeuristicBaselineBot, GreedyBaselineBot, RandomishBaselineBot)

        var state = GameEngine.newMatch(rules, seed)
        var bidFeatures = FloatArray(SelfPlayBidModel.FEATURE_COUNT)
        var guaranteedMin = 0
        var chosenCall = 1
        var rolloutExp = 3.0

        var step = 0
        while (state.phase != GamePhase.MATCH_OVER && state.phase != GamePhase.ROUND_OVER) {
            val seat = state.currentPlayerIndex
            val view = GameEngine.publicView(state, seat)
            val stepSeed = seed xor (step.toLong() * 0x9E37L)
            val action = when {
                seat == tutorSeat && state.phase == GamePhase.BIDDING -> {
                    val belief = BeliefState.fromPublicView(view)
                    val insight = tutor.adviseCall(view, stepSeed)
                    val rawHist = extractRawBidRolloutHist(view, belief, stepSeed)
                    bidFeatures = SelfPlayBidModel.extractFeatures(view, belief, rawHist, insight.guaranteedTricks)
                    guaranteedMin = insight.guaranteedTricks
                    chosenCall = insight.recommendedCall
                    rolloutExp = insight.expectedTricks
                    GameAction.PlaceCall(seat, chosenCall)
                }
                seat == tutorSeat -> {
                    val insight = tutor.advisePlay(view, stepSeed)
                    GameAction.PlayCard(seat, insight.recommendedCard)
                }
                pureSelfPlay -> fastSelf.decide(view, stepSeed).first
                else -> bots[((seat - tutorSeat + 4) % 4) - 1].chooseAction(view, oppRng)
            }
            state = GameEngine.apply(state, action)
            step++
        }

        val summary = state.roundHistory.last()
        val actualTricks = summary.tricksWon[tutorSeat]
        val score = summary.roundScores[tutorSeat]
        val sb = StringBuilder(320)
        for (k in bidFeatures.indices) {
            if (k > 0) sb.append(',')
            sb.append(String.format(Locale.US, "%.5f", bidFeatures[k]))
        }
        sb.append(',').append(guaranteedMin)
        sb.append(',').append(actualTricks)
        sb.append(',').append(chosenCall)
        sb.append(',').append(String.format(Locale.US, "%.2f", score))
        return RoundRow(sb.toString(), score, chosenCall, actualTricks, rolloutExp)
    }

    private fun extractRawBidRolloutHist(
        view: com.spadewise.engine.PublicGameView,
        belief: BeliefState,
        seed: Long,
    ): DoubleArray {
        val rng = DeterministicRng(seed xor 0x1A2B3C4D5E6F7788L)
        val profiles = OpponentProfileStore.fromHistory(view.ruleSet.playerCount, view.roundHistory)
        val worlds = BeliefSampler.sampleWorlds(belief, profiles, 180, rng)
        val n = view.ruleSet.playerCount
        val handSize = view.ruleSet.handSize
        val hist = DoubleArray(handSize + 1)
        var sumW = 0.0
        val zeros = IntArray(n)
        val baseCalls = IntArray(n) { seat -> view.calls[seat] ?: 0 }
        for (world in worlds) {
            val estCalls = IntArray(n) { seat ->
                when {
                    baseCalls[seat] > 0 -> baseCalls[seat]
                    seat == view.viewerIndex -> handSize
                    else -> BeliefSampler.estimateHandStrengthTricks(world.handMasks[seat], n)
                        .roundToInt()
                        .coerceIn(view.ruleSet.minCall, view.ruleSet.maxCall)
                }
            }
            val pol = FastPlayout.sampleSeatPolicies(n, view.viewerIndex, profiles, rng)
            val tr = FastPlayout.simulateRound(
                ruleSet = view.ruleSet,
                initialHands = world.handMasks,
                initialTricksWon = zeros,
                targetCalls = estCalls,
                seatPolicies = pol,
                currentSeatStart = view.roundLeaderIndex,
                trickLeadSuitStart = -1,
                trickWinCardStart = -1,
                trickWinSeatStart = -1,
                trickPlaysCountStart = 0,
                focusSeat = view.viewerIndex,
                forcedFirstCardId = -1,
                rng = rng,
            )
            hist[tr.coerceIn(0, handSize)] += world.weight
            sumW += world.weight
        }
        val norm = if (sumW > 0.0) sumW else 1.0
        for (k in hist.indices) hist[k] /= norm
        return hist
    }

    companion object {
        private const val TRAIN_SEED_BASE: Long = 50_000_000L
    }
}
