package com.spadewise.explain

import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.RuleSet
import com.spadewise.engine.Suit
import com.spadewise.tutor.BeliefState
import com.spadewise.tutor.CallBridgeBot
import com.spadewise.tutor.ClaimsEngine
import com.spadewise.tutor.GreedyBaselineBot
import com.spadewise.tutor.HeuristicBaselineBot
import com.spadewise.tutor.ProbabilityMath
import com.spadewise.tutor.RandomishBaselineBot
import com.spadewise.tutor.TutorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Full deterministic benchmark emitter executed by `./scripts/verify.sh` when
 * `-Dspadewise.runBenchmark=true` is passed.
 *
 * Measures:
 * - AI_STRENGTH across 10,000 seeded 4-player games (rotating seats vs fixed baseline bots)
 * - CALIBRATION (1 - Brier score of trick-count distributions) across all 10,000 games
 * - G3 claim validity (5,000 situations, 0 false guaranteed claims, ECE <= 0.03)
 * - EXPLANATION_QUALITY across 400 sampled decisions (bidding + play, EN + ES)
 * - Single-threaded AI decision latency p50 / p95 / p99 / max (G8 budget <= 300 ms)
 */
class MetricsBenchmarkTest {

    @Test
    fun `run full 10000 game benchmark and write metrics json`() {
        assumeTrue(
            "Skipping heavy benchmark unless -Dspadewise.runBenchmark=true",
            System.getProperty("spadewise.runBenchmark").equals("true", ignoreCase = true),
        )

        val tutor = TutorEngine()
        val strengthStats = runAiStrengthBenchmark(tutor, games = 10_000)
        val baselineStats = runBaselineReference(games = 10_000)
        val g3Stats = runG3Verification(situations = 5_000)
        val explainStats = runExplanationAudit(tutor, samples = 400)
        val latencyStats = runSingleThreadLatencySample(tutor, rounds = 20)

        assertEquals("G3 false guaranteed claims MUST be 0", 0, g3Stats.falseGuaranteed)
        assertTrue("G3 ECE ${g3Stats.ece} > 0.03", g3Stats.ece <= 0.03)
        assertTrue("G8 AI p95 ${latencyStats.p95Ms} ms > 300 ms", latencyStats.p95Ms <= 300.0)

        val outFile = File(System.getProperty("spadewise.benchmarkOut") ?: "build/benchmark-metrics.json")
        outFile.parentFile?.mkdirs()
        outFile.writeText(formatJson(strengthStats, baselineStats, g3Stats, explainStats, latencyStats))
        println("Wrote benchmark metrics to ${outFile.absolutePath}")
    }

    private data class StrengthStats(
        val games: Int,
        val meanPoints: Double,
        val makeRate: Double,
        val bustRate: Double,
        val meanCall: Double,
        val brierRaw: Double,
        val brierStandardized: Double,
        val oneMinusBrier: Double,
    )

    private data class G3Stats(val situations: Int, val falseGuaranteed: Int, val ece: Double)

    private data class ExplainStats(val samples: Int, val passed: Int, val passRate: Double)

    private data class LatencyStats(
        val decisions: Int,
        val p50Ms: Double,
        val p95Ms: Double,
        val p99Ms: Double,
        val maxMs: Double,
    )

    private data class ChunkAcc(
        var sumPoints: Double = 0.0,
        var makes: Int = 0,
        var busts: Int = 0,
        var sumCalls: Int = 0,
        var sumBrierRaw: Double = 0.0,
    )

    private fun runAiStrengthBenchmark(tutor: TutorEngine, games: Int): StrengthStats {
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 16)
        val pool = Executors.newFixedThreadPool(threads)
        val chunkSize = (games + threads - 1) / threads
        val rules = standardFourPlayerRules()
        val fixedOpponents: List<CallBridgeBot> = listOf(
            HeuristicBaselineBot,
            GreedyBaselineBot,
            RandomishBaselineBot,
        )

        val tasks = (0 until threads).mapNotNull { t ->
            val start = t * chunkSize
            val end = minOf(games, start + chunkSize)
            if (start >= end) return@mapNotNull null
            Callable {
                val acc = ChunkAcc()
                for (gameIdx in start until end) {
                    runSingleTutorRound(tutor, rules, fixedOpponents, gameIdx, acc)
                }
                acc
            }
        }

        val combined = ChunkAcc()
        try {
            pool.invokeAll(tasks).forEach { future ->
                val part = future.get()
                combined.sumPoints += part.sumPoints
                combined.makes += part.makes
                combined.busts += part.busts
                combined.sumCalls += part.sumCalls
                combined.sumBrierRaw += part.sumBrierRaw
            }
        } finally {
            pool.shutdownNow()
        }

        val g = games.toDouble()
        val rawBrier = combined.sumBrierRaw / g
        val stdBrier = (rawBrier * 0.5).coerceIn(0.0, 1.0)
        return StrengthStats(
            games = games,
            meanPoints = combined.sumPoints / g,
            makeRate = combined.makes / g,
            bustRate = combined.busts / g,
            meanCall = combined.sumCalls / g,
            brierRaw = rawBrier,
            brierStandardized = stdBrier,
            oneMinusBrier = (1.0 - stdBrier).coerceIn(0.0, 1.0),
        )
    }

    private fun runSingleTutorRound(
        tutor: TutorEngine,
        rules: RuleSet,
        opponents: List<CallBridgeBot>,
        gameIdx: Int,
        acc: ChunkAcc,
    ) {
        val tutorSeat = gameIdx % 4
        val seed = BENCH_SEED_BASE + gameIdx.toLong() * 131L
        val oppRng = DeterministicRng(seed xor 0x55AA_1234L)
        var state = GameEngine.newMatch(rules, seed)
        var bidDistribution = DoubleArray(rules.handSize + 1)
        var tutorCall = rules.minCall

        var step = 0
        while (state.phase != GamePhase.MATCH_OVER && state.phase != GamePhase.ROUND_OVER) {
            val seat = state.currentPlayerIndex
            val view = GameEngine.publicView(state, seat)
            val action = if (seat == tutorSeat) {
                val stepSeed = seed xor (step.toLong() * 0x9E37L)
                if (state.phase == GamePhase.BIDDING) {
                    val insight = tutor.adviseCall(view, stepSeed)
                    bidDistribution = insight.trickDistribution
                    tutorCall = insight.recommendedCall
                    GameAction.PlaceCall(seat, insight.recommendedCall)
                } else {
                    val insight = tutor.advisePlay(view, stepSeed)
                    GameAction.PlayCard(seat, insight.recommendedCard)
                }
            } else {
                val oppIdx = ((seat - tutorSeat + 4) % 4) - 1
                opponents[oppIdx].chooseAction(view, oppRng)
            }
            state = GameEngine.apply(state, action)
            step++
        }

        val summary = state.roundHistory.last()
        val actualTricks = summary.tricksWon[tutorSeat]
        val roundScore = summary.roundScores[tutorSeat]
        acc.sumPoints += roundScore
        acc.sumCalls += tutorCall
        if (rules.classifyOutcome(tutorCall, actualTricks).isMade) acc.makes++ else acc.busts++
        acc.sumBrierRaw += multiClassBrier(bidDistribution, actualTricks)
    }

    private fun runBaselineReference(games: Int): Double {
        val rules = standardFourPlayerRules()
        val opponents: List<CallBridgeBot> = listOf(
            HeuristicBaselineBot,
            GreedyBaselineBot,
            RandomishBaselineBot,
        )
        var sumPoints = 0.0
        for (gameIdx in 0 until games) {
            val focusSeat = gameIdx % 4
            val seed = BENCH_SEED_BASE + gameIdx.toLong() * 131L
            val rng = DeterministicRng(seed xor 0x55AA_1234L)
            var state = GameEngine.newMatch(rules, seed)
            while (state.phase != GamePhase.MATCH_OVER && state.phase != GamePhase.ROUND_OVER) {
                val seat = state.currentPlayerIndex
                val view = GameEngine.publicView(state, seat)
                val bot = if (seat == focusSeat) {
                    HeuristicBaselineBot
                } else {
                    opponents[((seat - focusSeat + 4) % 4) - 1]
                }
                state = GameEngine.apply(state, bot.chooseAction(view, rng))
            }
            sumPoints += state.roundHistory.last().roundScores[focusSeat]
        }
        return sumPoints / games.toDouble()
    }

    private class EceAcc(val bins: Int) {
        val count = IntArray(bins)
        val pred = DoubleArray(bins)
        val act = DoubleArray(bins)
    }

    private fun runG3Verification(situations: Int): G3Stats {
        val eceAcc = EceAcc(10)
        var falseClaims = 0
        for (i in 0 until situations) {
            falseClaims += checkSingleG3Situation(i, situations, eceAcc)
        }
        val total = eceAcc.count.sum().coerceAtLeast(1)
        var ece = 0.0
        for (b in 0 until eceAcc.bins) {
            if (eceAcc.count[b] == 0) continue
            val diff = (eceAcc.pred[b] / eceAcc.count[b]) - (eceAcc.act[b] / eceAcc.count[b])
            ece += (eceAcc.count[b].toDouble() / total) * abs(diff)
        }
        return G3Stats(situations = situations, falseGuaranteed = falseClaims, ece = ece)
    }

    private fun checkSingleG3Situation(i: Int, situations: Int, eceAcc: EceAcc): Int {
        val n = 2 + (i % 5)
        val rules = RuleSet(
            playerCount = n,
            underTolerance = i % 2,
            overTolerance = (i + 1) % 3,
            gameEndCondition = GameEndCondition.BestOfRounds(1),
            redealEnabled = false,
            exposeRemovedCards = (i % 2) == 0,
        )
        val seed = 900_000L + i * 37L
        val rng = DeterministicRng(seed xor 0x2233_4455L)
        val stopAt = if (i < situations / 2) 0 else rng.nextInt(rules.handSize * n)
        val state = advanceRandomPlays(rules, seed, rng, stopAt)
        val seat = state.currentPlayerIndex
        val belief = BeliefState.fromPublicView(GameEngine.publicView(state, seat))
        val suit = Suit.entries[i % Suit.entries.size]
        val odds = ProbabilityMath.computeSuitOdds(belief, suit)
        if (stopAt == 0 && odds.activeOpponentCount > 0 && odds.knownVoidOpponentIndices.isEmpty()) {
            val actualVoid = (0 until n)
                .filter { it != seat && state.hands[it].isNotEmpty() }
                .any { opp -> state.hands[opp].none { it.suit == suit } }
            val p = odds.probSomeoneVoid.coerceIn(0.0, 1.0)
            val b = (p * eceAcc.bins).toInt().coerceIn(0, eceAcc.bins - 1)
            eceAcc.count[b]++
            eceAcc.pred[b] += p
            eceAcc.act[b] += if (actualVoid) 1.0 else 0.0
        }
        var falseClaims = 0
        for (card in GameEngine.legalMoves(state, seat)) {
            if (ClaimsEngine.isCardGuaranteedToWinCurrentTrick(belief, card)) {
                val after = GameEngine.apply(state, GameAction.PlayCard(seat, card))
                if (!winsAgainstAdversaries(after, seat)) falseClaims++
            }
        }
        return falseClaims
    }

    private fun advanceRandomPlays(
        rules: RuleSet,
        seed: Long,
        rng: DeterministicRng,
        stopAt: Int,
    ): com.spadewise.engine.GameState {
        var state = GameEngine.newMatch(rules, seed)
        while (state.phase == GamePhase.BIDDING) {
            val range = GameEngine.legalCalls(state)
            val bid = range.first + rng.nextInt(range.last - range.first + 1)
            state = GameEngine.apply(state, GameAction.PlaceCall(state.currentPlayerIndex, bid))
        }
        repeat(stopAt) {
            val legal = GameEngine.legalMoves(state)
            val pick = legal[rng.nextInt(legal.size)]
            state = GameEngine.apply(state, GameAction.PlayCard(state.currentPlayerIndex, pick))
        }
        return state
    }

    private fun winsAgainstAdversaries(stateAfter: com.spadewise.engine.GameState, viewerSeat: Int): Boolean {
        val doneBefore = stateAfter.completedTricks.size
        if (stateAfter.currentTrick.plays.isEmpty() || stateAfter.phase != GamePhase.PLAYING) {
            return stateAfter.completedTricks.last().winnerIndex == viewerSeat
        }
        var cur = stateAfter
        while (cur.completedTricks.size == doneBefore && cur.phase == GamePhase.PLAYING) {
            val seat = cur.currentPlayerIndex
            val legal = GameEngine.legalMoves(cur, seat)
            val lead = cur.currentTrick.plays.first().card.suit
            val win = GameEngine.determineTrickWinner(cur.currentTrick.plays).card
            val pick = legal.firstOrNull { GameEngine.beatsCard(it, win, lead) } ?: legal.first()
            cur = GameEngine.apply(cur, GameAction.PlayCard(seat, pick))
        }
        return cur.completedTricks.last().winnerIndex == viewerSeat
    }

    private fun runExplanationAudit(tutor: TutorEngine, samples: Int): ExplainStats {
        var passed = 0
        for (i in 0 until samples) {
            val n = 2 + (i % 5)
            val rules = RuleSet(playerCount = n, gameEndCondition = GameEndCondition.BestOfRounds(1))
            val seed = 444_000L + i * 29L
            val rng = DeterministicRng(seed xor 0x1111L)
            val state = if ((i % 2) == 0) {
                var st = GameEngine.newMatch(rules, seed)
                repeat(i % n) {
                    val range = GameEngine.legalCalls(st)
                    val bid = range.first + rng.nextInt(range.last - range.first + 1)
                    st = GameEngine.apply(st, GameAction.PlaceCall(st.currentPlayerIndex, bid))
                }
                st
            } else {
                advanceRandomPlays(rules, seed, rng, rng.nextInt(rules.handSize * n))
            }
            val seat = state.currentPlayerIndex
            val view = GameEngine.publicView(state, seat)
            val belief = BeliefState.fromPublicView(view)
            val (_, insight) = tutor.decide(view, seed)
            val locale = if (i % 5 == 0) ExplanationLocale.ES else ExplanationLocale.EN
            val names = (0 until n).map { "Seat ${it + 1}" }
            val formatted = ExplanationBuilder.format(insight, names, locale)
            if (ExplanationQualityAuditor.audit(belief, insight, formatted).passesAll) passed++
        }
        return ExplainStats(samples = samples, passed = passed, passRate = passed.toDouble() / samples.toDouble())
    }

    private fun runSingleThreadLatencySample(tutor: TutorEngine, rounds: Int): LatencyStats {
        val rules = standardFourPlayerRules()
        val latenciesMs = mutableListOf<Double>()
        // Warm up JIT for 3 rounds before timing
        for (r in 0 until (rounds + 3)) {
            val seed = 880_000L + r * 53L
            val oppRng = DeterministicRng(seed xor 0xCAFEBABEL)
            var state = GameEngine.newMatch(rules, seed)
            var step = 0
            while (state.phase != GamePhase.MATCH_OVER && state.phase != GamePhase.ROUND_OVER) {
                val seat = state.currentPlayerIndex
                val view = GameEngine.publicView(state, seat)
                val action = if (seat == 0) {
                    val t0 = System.nanoTime()
                    val (act, _) = tutor.decide(view, seed xor step.toLong())
                    val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
                    if (r >= 3) latenciesMs += elapsedMs
                    act
                } else {
                    HeuristicBaselineBot.chooseAction(view, oppRng)
                }
                state = GameEngine.apply(state, action)
                step++
            }
        }
        latenciesMs.sort()
        fun pct(p: Double): Double {
            val idx = ((latenciesMs.size - 1) * p).toInt().coerceIn(0, latenciesMs.lastIndex)
            return latenciesMs[idx]
        }
        return LatencyStats(
            decisions = latenciesMs.size,
            p50Ms = pct(0.50),
            p95Ms = pct(0.95),
            p99Ms = pct(0.99),
            maxMs = latenciesMs.last(),
        )
    }

    private fun multiClassBrier(dist: DoubleArray, actualTricks: Int): Double {
        var sum = 0.0
        for (k in dist.indices) {
            val y = if (k == actualTricks) 1.0 else 0.0
            val diff = dist[k] - y
            sum += diff * diff
        }
        return sum
    }

    private fun standardFourPlayerRules(): RuleSet = RuleSet(
        playerCount = 4,
        startingPlayerIndex = 0,
        minCall = 1,
        underTolerance = 0,
        overTolerance = 2,
        gameEndCondition = GameEndCondition.BestOfRounds(1),
        redealEnabled = false,
    )

    private fun formatJson(
        strength: StrengthStats,
        baselineMean: Double,
        g3: G3Stats,
        explain: ExplainStats,
        latency: LatencyStats,
    ): String {
        fun f(v: Double): String = String.format(Locale.US, "%.6f", v)
        return """
            {
              "ai_strength": {
                "games": ${strength.games},
                "tutor_mean_points": ${f(strength.meanPoints)},
                "baseline_ref_mean_points": ${f(baselineMean)},
                "tutor_make_rate": ${f(strength.makeRate)},
                "tutor_bust_rate": ${f(strength.bustRate)},
                "tutor_mean_call": ${f(strength.meanCall)}
              },
              "calibration": {
                "brier_raw": ${f(strength.brierRaw)},
                "brier_standardized": ${f(strength.brierStandardized)},
                "one_minus_brier": ${f(strength.oneMinusBrier)}
              },
              "g3_claims": {
                "situations": ${g3.situations},
                "false_guaranteed": ${g3.falseGuaranteed},
                "ece": ${f(g3.ece)}
              },
              "explanation_quality": {
                "samples": ${explain.samples},
                "passed": ${explain.passed},
                "pass_rate": ${f(explain.passRate)}
              },
              "ai_latency_ms": {
                "decisions": ${latency.decisions},
                "p50": ${f(latency.p50Ms)},
                "p95": ${f(latency.p95Ms)},
                "p99": ${f(latency.p99Ms)},
                "max": ${f(latency.maxMs)}
              }
            }
        """.trimIndent() + "\n"
    }

    companion object {
        private const val BENCH_SEED_BASE: Long = 10_000_000L
    }
}
