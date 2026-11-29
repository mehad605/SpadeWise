package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GamePhase
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import kotlin.math.roundToInt

/**
 * Deterministic bot opponents used both in gameplay (AI-Opponent seats) and as fixed
 * reference benchmarks for AI_STRENGTH evaluation.
 */
interface CallBridgeBot {
    /** Stable bot identifier. */
    val id: String

    /** Chooses a legal [GameAction] from information-safe [view] using [rng]. */
    fun chooseAction(view: PublicGameView, rng: DeterministicRng): GameAction
}

/**
 * Fixed baseline heuristic bot representing a competent human/casual Call Bridge opponent.
 */
object HeuristicBaselineBot : CallBridgeBot {
    override val id: String = "heuristic_baseline"

    override fun chooseAction(view: PublicGameView, rng: DeterministicRng): GameAction = when (view.phase) {
        GamePhase.BIDDING -> {
            var mask = 0L
            view.viewerHand.forEach { mask = mask or (1L shl it.id) }
            val est = BeliefSampler.estimateHandStrengthTricks(mask, view.ruleSet.playerCount)
            val bid = est.roundToInt().coerceIn(view.ruleSet.minCall, view.ruleSet.maxCall)
            GameAction.PlaceCall(view.viewerIndex, bid)
        }
        GamePhase.PLAYING -> {
            val legal = GameEngine.legalMovesForHand(view.viewerHand, view.currentTrick, view.ruleSet)
            val chosen = pickHeuristicPlay(view, legal)
            GameAction.PlayCard(view.viewerIndex, chosen)
        }
        GamePhase.ROUND_OVER -> GameAction.StartNextRound
        GamePhase.MATCH_OVER -> error("No legal action in MATCH_OVER")
    }

    private fun pickHeuristicPlay(view: PublicGameView, legal: List<Card>): Card {
        if (legal.size == 1) return legal.first()
        val myCall = view.calls[view.viewerIndex] ?: view.ruleSet.minCall
        val atCap = view.tricksWon[view.viewerIndex] >= myCall + view.ruleSet.overTolerance
        val plays = view.currentTrick.plays

        if (plays.isEmpty()) {
            return if (atCap) {
                legal.minWith(compareBy<Card> { it.suit.isTrump }.thenBy { it.rank.strength })
            } else {
                legal.firstOrNull { it.rank == Rank.ACE && !it.suit.isTrump }
                    ?: legal.firstOrNull { it.suit == Suit.SPADES && it.rank == Rank.ACE }
                    ?: legal.minWith(compareBy<Card> { it.suit.isTrump }.thenBy { it.rank.strength })
            }
        }

        val leadSuit = plays.first().card.suit
        val currentWinner = GameEngine.determineTrickWinner(plays).card
        val beating = legal.filter { GameEngine.beatsCard(it, currentWinner, leadSuit) }
        val losing = legal.filterNot { it in beating }

        if (atCap) {
            return losing.maxByOrNull { it.rank.strength }
                ?: beating.minByOrNull { it.rank.strength }!!
        }
        if (beating.isEmpty()) {
            return legal.minWith(compareBy<Card> { it.suit.isTrump }.thenBy { it.rank.strength })
        }
        val isLast = plays.size == view.ruleSet.playerCount - 1
        return if (isLast) {
            beating.minBy { it.rank.strength }
        } else {
            beating.maxBy { it.rank.strength }
        }
    }
}

/**
 * Greedy baseline bot that bids aggressively and tries to win every trick.
 */
object GreedyBaselineBot : CallBridgeBot {
    override val id: String = "greedy_baseline"

    override fun chooseAction(view: PublicGameView, rng: DeterministicRng): GameAction = when (view.phase) {
        GamePhase.BIDDING -> {
            val spades = view.viewerHand.count { it.suit.isTrump }
            val aces = view.viewerHand.count { it.rank == Rank.ACE && !it.suit.isTrump }
            val kings = view.viewerHand.count { it.rank == Rank.KING && !it.suit.isTrump }
            val raw = spades + aces + (kings / 2)
            val bid = raw.coerceIn(view.ruleSet.minCall, view.ruleSet.maxCall)
            GameAction.PlaceCall(view.viewerIndex, bid)
        }
        GamePhase.PLAYING -> {
            val legal = GameEngine.legalMovesForHand(view.viewerHand, view.currentTrick, view.ruleSet)
            val chosen = legal.maxWith(compareBy<Card> { it.suit.isTrump }.thenBy { it.rank.strength })
            GameAction.PlayCard(view.viewerIndex, chosen)
        }
        GamePhase.ROUND_OVER -> GameAction.StartNextRound
        GamePhase.MATCH_OVER -> error("No legal action in MATCH_OVER")
    }
}

/**
 * Noisy/random-ish baseline bot simulating beginners who occasionally misplay.
 */
object RandomishBaselineBot : CallBridgeBot {
    override val id: String = "randomish_baseline"

    override fun chooseAction(view: PublicGameView, rng: DeterministicRng): GameAction = when (view.phase) {
        GamePhase.BIDDING -> {
            val base = HeuristicBaselineBot.chooseAction(view, rng) as GameAction.PlaceCall
            val jitter = rng.nextInt(3) - 1
            val bid = (base.call + jitter).coerceIn(view.ruleSet.minCall, view.ruleSet.maxCall)
            GameAction.PlaceCall(view.viewerIndex, bid)
        }
        GamePhase.PLAYING -> {
            val legal = GameEngine.legalMovesForHand(view.viewerHand, view.currentTrick, view.ruleSet)
            val card = if (rng.nextInt(2) == 0) {
                (HeuristicBaselineBot.chooseAction(view, rng) as GameAction.PlayCard).card
            } else {
                legal[rng.nextInt(legal.size)]
            }
            GameAction.PlayCard(view.viewerIndex, card)
        }
        GamePhase.ROUND_OVER -> GameAction.StartNextRound
        GamePhase.MATCH_OVER -> error("No legal action in MATCH_OVER")
    }
}
