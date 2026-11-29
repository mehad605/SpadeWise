package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.PlayedCard
import com.spadewise.engine.RuleSet
import com.spadewise.engine.Suit
import com.spadewise.engine.Trick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Gate G3 verification:
 * 1. Across 5,000 sampled situations: 0 false "guaranteed" claims (both current-trick & total tricks).
 * 2. Probability claims calibrated: Expected Calibration Error (ECE) <= 0.03.
 * 3. Exact FastPlayout vs GameEngine legal-move parity.
 * 4. Ace of Hearts is NOT guaranteed while unseen Spades remain.
 */
class TutorClaimsAndCalibrationTest {

    @Test
    fun `ace of hearts is never claimed guaranteed when an opponent can hold a spade and be void`() {
        val rules = RuleSet(playerCount = 4)
        var state = GameEngine.newMatch(rules, 1234L)
        // Advance through bidding
        repeat(4) {
            state = GameEngine.apply(state, GameAction.PlaceCall(state.currentPlayerIndex, 3))
        }
        val leader = state.currentPlayerIndex
        val view = GameEngine.publicView(state, leader)
        // Construct a synthetic public view where leader holds A♥ and 0 Spades
        val syntheticHand = listOf(
            "AH", "KH", "QH", "JH", "10H", "9H", "8H",
            "AD", "KD", "QD", "AC", "KC", "QC",
        ).map(Card::parse)
        val syntheticView = view.copy(viewerHand = syntheticHand)
        val belief = BeliefState.fromPublicView(syntheticView)

        assertFalse(
            "A♥ must NEVER be claimed guaranteed while opponents hold unseen Spades",
            ClaimsEngine.isCardGuaranteedToWinCurrentTrick(belief, Card.parse("AH")),
        )
        val proof = ClaimsEngine.computeGuaranteedTricks(belief)
        assertEquals(0, proof.guaranteedTricks)
    }

    @Test
    fun `top contiguous spades are guaranteed while broken spade sequence is conservatively bounded`() {
        val rules = RuleSet(playerCount = 4)
        var state = GameEngine.newMatch(rules, 77L)
        repeat(4) {
            state = GameEngine.apply(state, GameAction.PlaceCall(state.currentPlayerIndex, 3))
        }
        val leader = state.currentPlayerIndex
        val view = GameEngine.publicView(state, leader)

        // Holding AS + KS + QS -> 3 guaranteed tricks
        val top3 = listOf("AS", "KS", "QS", "2H", "3H", "4H", "5H", "2D", "3D", "4D", "2C", "3C", "4C")
            .map(Card::parse)
        val proof3 = ClaimsEngine.computeGuaranteedTricks(BeliefState.fromPublicView(view.copy(viewerHand = top3)))
        assertEquals(3, proof3.guaranteedTricks)

        // Holding KS + 2S without AS -> 0 guaranteed tricks (mustBeat could force KS into AS!)
        val broken = listOf("KS", "2S", "AH", "3H", "4H", "5H", "6H", "2D", "3D", "4D", "2C", "3C", "4C")
            .map(Card::parse)
        val proof0 = ClaimsEngine.computeGuaranteedTricks(BeliefState.fromPublicView(view.copy(viewerHand = broken)))
        assertEquals(0, proof0.guaranteedTricks)
    }

    @Test
    fun `calibrated trick distribution assigns strictly zero probability below proven guaranteed floor`() {
        val raw = doubleArrayOf(5.0, 10.0, 20.0, 40.0, 20.0, 5.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        val dist = TutorAnalytics.calibrateDistribution(rawHistogram = raw, totalWeight = 100.0, guaranteedMin = 3)
        assertEquals(0.0, dist[0], 1e-12)
        assertEquals(0.0, dist[1], 1e-12)
        assertEquals(0.0, dist[2], 1e-12)
        assertEquals(1.0, dist.sum(), 1e-9)
        assertTrue("Expected smoothed tail mass at k=6", dist[6] > 0.0)
    }

    @Test
    fun `phase 2 self play bid model preserves zero mass below guaranteed floor`() {
        val rules = RuleSet(playerCount = 4)
        val state = GameEngine.newMatch(rules, 4242L)
        val view = GameEngine.publicView(state, state.currentPlayerIndex)
        val belief = BeliefState.fromPublicView(view)
        val raw = doubleArrayOf(0.0, 0.05, 0.15, 0.35, 0.30, 0.10, 0.05, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        val dist = SelfPlayBidModel.predictCallConditionedOrNull(
            view = view,
            belief = belief,
            rawRolloutProb = raw,
            callCondProb = raw,
            candidateCall = 3,
            guaranteedMin = 2,
        )
        assertTrue("Expected trained 4-player v2 model output", dist != null)
        assertEquals(0.0, dist!![0], 1e-12)
        assertEquals(0.0, dist[1], 1e-12)
        assertEquals(1.0, dist.sum(), 1e-6)
    }

    @Test
    fun `fast playout legal moves match GameEngine identically across 5000 random trick states`() {
        val rng = DeterministicRng(42_4242L)
        val rulesVariants = listOf(
            RuleSet(playerCount = 4, mustFollowSuit = true, mustTrumpWhenVoid = true, mustBeatCurrentWinner = true),
            RuleSet(playerCount = 4, mustFollowSuit = true, mustTrumpWhenVoid = false, mustBeatCurrentWinner = true),
            RuleSet(playerCount = 4, mustFollowSuit = true, mustTrumpWhenVoid = true, mustBeatCurrentWinner = false),
            RuleSet(playerCount = 5, mustFollowSuit = false, mustTrumpWhenVoid = true, mustBeatCurrentWinner = true),
            RuleSet(playerCount = 3, mustFollowSuit = false, mustTrumpWhenVoid = false, mustBeatCurrentWinner = false),
        )
        for (i in 0 until 5_000) {
            val rules = rulesVariants[i % rulesVariants.size]
            val deck = rng.shuffled(Card.FULL_DECK)
            val trickLen = rng.nextInt(rules.playerCount)
            val plays = (0 until trickLen).map { p -> PlayedCard(p, deck[p]) }
            val handSize = 1 + rng.nextInt(rules.handSize)
            val hand = deck.subList(trickLen, trickLen + handSize)
            val trick = Trick(trickNumber = 1, leaderIndex = 0, plays = plays)

            val expected = GameEngine.legalMovesForHand(hand, trick, rules).map { it.id }.toSet()

            var handMask = 0L
            hand.forEach { handMask = handMask or (1L shl it.id) }
            val leadSuit = plays.firstOrNull()?.card?.suit?.ordinal ?: -1
            val winId = if (plays.isNotEmpty()) GameEngine.determineTrickWinner(plays).card.id else -1
            val actualMask = FastPlayout.legalMoveMask(handMask, leadSuit, winId, rules)
            val actual = buildSet {
                var m = actualMask
                while (m != 0L) {
                    val b = java.lang.Long.numberOfTrailingZeros(m)
                    add(b)
                    m = m and (m - 1L)
                }
            }
            assertEquals("Parity mismatch on trial $i", expected, actual)
        }
    }

    @Test
    fun `gate G3 across 5000 sampled situations has zero false guaranteed claims and ECE at most 0_03`() {
        val stats = G3Stats(numBins = 10)
        for (i in 0 until 5_000) {
            evaluateG3Situation(i, stats)
        }

        assertEquals("False guaranteed current-trick claims MUST be 0", 0, stats.falseGuaranteedCurrentTrick)
        assertEquals("False guaranteed total-tricks claims MUST be 0", 0, stats.falseGuaranteedTotal)
        assertTrue("Expected > 200 current-trick claims tested", stats.guaranteedCurrentClaimsChecked > 200)
        assertTrue("Expected > 500 total-trick claims tested", stats.guaranteedTotalClaimsChecked > 500)

        val totalCalSamples = stats.binCount.sum()
        assertTrue("Expected >= 2000 calibration samples", totalCalSamples >= 2000)
        var ece = 0.0
        for (b in 0 until stats.numBins) {
            if (stats.binCount[b] == 0) continue
            val avgPred = stats.binPredSum[b] / stats.binCount[b]
            val avgActual = stats.binActualSum[b] / stats.binCount[b]
            ece += (stats.binCount[b].toDouble() / totalCalSamples) * abs(avgPred - avgActual)
        }
        assertTrue("ECE $ece exceeded Gate G3 threshold 0.03", ece <= 0.03)
    }

    private class G3Stats(val numBins: Int) {
        val binCount = IntArray(numBins)
        val binPredSum = DoubleArray(numBins)
        val binActualSum = DoubleArray(numBins)
        var falseGuaranteedCurrentTrick = 0
        var falseGuaranteedTotal = 0
        var guaranteedCurrentClaimsChecked = 0
        var guaranteedTotalClaimsChecked = 0
    }

    private fun evaluateG3Situation(i: Int, stats: G3Stats) {
        val n = 2 + (i % 5)
        val rules = RuleSet(
            playerCount = n,
            underTolerance = i % 2,
            overTolerance = (i + 1) % 3,
            gameEndCondition = com.spadewise.engine.GameEndCondition.BestOfRounds(1),
            redealEnabled = false,
            exposeRemovedCards = (i % 2) == 0,
        )
        val seed = 700_000L + i * 31L
        val rng = DeterministicRng(seed xor 0x1122_3344L)
        val stopAt = if (i < 2500) 0 else rng.nextInt(rules.handSize * n)
        val state = advanceRandomState(rules, seed, rng, stopAt)
        val seat = state.currentPlayerIndex
        val belief = BeliefState.fromPublicView(GameEngine.publicView(state, seat))

        recordCalibrationSample(state, belief, seat, Suit.entries[i % Suit.entries.size], stopAt, stats)
        verifyCurrentTrickClaims(state, belief, seat, stats)
        verifyTotalGuaranteedClaims(state, belief, seat, stats)
    }

    private fun advanceRandomState(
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
            val card = legal[rng.nextInt(legal.size)]
            state = GameEngine.apply(state, GameAction.PlayCard(state.currentPlayerIndex, card))
        }
        return state
    }

    private fun recordCalibrationSample(
        state: com.spadewise.engine.GameState,
        belief: BeliefState,
        seat: Int,
        targetSuit: Suit,
        stopAt: Int,
        stats: G3Stats,
    ) {
        val odds = ProbabilityMath.computeSuitOdds(belief, targetSuit)
        if (odds.activeOpponentCount <= 0 || odds.knownVoidOpponentIndices.isNotEmpty() || stopAt != 0) return
        val actuallySomeoneVoid = (0 until state.ruleSet.playerCount)
            .filter { it != seat && state.hands[it].isNotEmpty() }
            .any { opp -> state.hands[opp].none { it.suit == targetSuit } }
        val p = odds.probSomeoneVoid.coerceIn(0.0, 1.0)
        val bin = (p * stats.numBins).toInt().coerceIn(0, stats.numBins - 1)
        stats.binCount[bin]++
        stats.binPredSum[bin] += p
        stats.binActualSum[bin] += if (actuallySomeoneVoid) 1.0 else 0.0
    }

    private fun verifyCurrentTrickClaims(
        state: com.spadewise.engine.GameState,
        belief: BeliefState,
        seat: Int,
        stats: G3Stats,
    ) {
        val legal = GameEngine.legalMoves(state, seat)
        for (card in legal) {
            if (!ClaimsEngine.isCardGuaranteedToWinCurrentTrick(belief, card)) continue
            stats.guaranteedCurrentClaimsChecked++
            val afterPlay = GameEngine.apply(state, GameAction.PlayCard(seat, card))
            if (!finishesTrickAsWinnerAgainstAdversaries(afterPlay, seat)) {
                stats.falseGuaranteedCurrentTrick++
            }
        }
    }

    private fun verifyTotalGuaranteedClaims(
        state: com.spadewise.engine.GameState,
        belief: BeliefState,
        seat: Int,
        stats: G3Stats,
    ) {
        val proof = ClaimsEngine.computeGuaranteedTricks(belief)
        if (proof.guaranteedTricks <= 0) return
        stats.guaranteedTotalClaimsChecked++
        val unseenTrueSpades = state.hands.withIndex()
            .filter { it.index != seat }
            .flatMap { it.value }
            .filter { it.suit == Suit.SPADES }
        val highestOppSpade = unseenTrueSpades.maxOfOrNull { it.rank.strength } ?: 0
        val topUnbeatableInTruth = state.hands[seat].count {
            it.suit == Suit.SPADES && it.rank.strength > highestOppSpade
        }
        val legal = GameEngine.legalMoves(state, seat)
        val currentTrickBonus = if (legal.any { ClaimsEngine.isCardGuaranteedToWinCurrentTrick(belief, it) }) 1 else 0
        val noSpadeLeadBonus = if (unseenTrueSpades.isEmpty() && state.currentTrick.plays.isEmpty()) {
            state.hands[seat].size
        } else {
            0
        }
        val maxPossibleFloor = topUnbeatableInTruth + currentTrickBonus + noSpadeLeadBonus
        if (proof.guaranteedTricks > maxPossibleFloor) {
            stats.falseGuaranteedTotal++
        }
    }

    private fun finishesTrickAsWinnerAgainstAdversaries(
        stateAfterViewerPlay: com.spadewise.engine.GameState,
        viewerSeat: Int,
    ): Boolean {
        val completedBefore = stateAfterViewerPlay.completedTricks.size
        // If viewer was last to act, trick already completed!
        if (stateAfterViewerPlay.currentTrick.plays.isEmpty() || stateAfterViewerPlay.phase != GamePhase.PLAYING) {
            return stateAfterViewerPlay.completedTricks.last().winnerIndex == viewerSeat
        }
        var cur = stateAfterViewerPlay
        while (cur.completedTricks.size == completedBefore && cur.phase == GamePhase.PLAYING) {
            val seat = cur.currentPlayerIndex
            val legal = GameEngine.legalMoves(cur, seat)
            val leadSuit = cur.currentTrick.plays.first().card.suit
            val curWin = GameEngine.determineTrickWinner(cur.currentTrick.plays).card
            // Adversary tries to beat viewer if any legal card can beat curWin
            val pick = legal.firstOrNull { GameEngine.beatsCard(it, curWin, leadSuit) } ?: legal.first()
            cur = GameEngine.apply(cur, GameAction.PlayCard(seat, pick))
        }
        return cur.completedTricks.last().winnerIndex == viewerSeat
    }
}
