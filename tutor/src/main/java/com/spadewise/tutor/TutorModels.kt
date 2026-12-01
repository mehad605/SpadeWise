package com.spadewise.tutor

import com.spadewise.engine.Card
import com.spadewise.engine.GameAction
import com.spadewise.engine.GamePhase
import com.spadewise.engine.PlayedCard
import com.spadewise.engine.RuleSet
import com.spadewise.engine.Suit

/**
 * Expected score and outcome probabilities for a single candidate call.
 */
data class CallEvaluation(
    val call: Int,
    val expectedScore: Double,
    val makeProbability: Double,
    val bustUnderProbability: Double,
    val bustOverProbability: Double,
)

/**
 * Expected value breakdown for a single candidate legal card play.
 */
data class CardEvaluation(
    val card: Card,
    val expectedScore: Double,
    val expectedTotalTricks: Double,
    val winCurrentTrickProbability: Double,
    val isGuaranteedTrickWin: Boolean,
    val evDeltaFromBest: Double,
)

/**
 * Seat and turn-order strategic context for a bidding or play decision.
 */
data class TurnOrderAnalysis(
    val seatPositionInOrder: Int,
    val totalSeats: Int,
    val isLeading: Boolean,
    val isLastToAct: Boolean,
    val announcedCallsSoFar: Int,
    val sumAnnouncedCalls: Int,
    val handSize: Int,
    val summaryKey: String,
)

/**
 * Compact opponent tendency summary surfaced in tutor explanations.
 */
data class OpponentNote(
    val playerIndex: Int,
    val roundsObserved: Int,
    val meanBidBias: Double,
    val bustRate: Double,
    val dominantPolicy: BotPolicy,
)

/**
 * Active call progress and neighbouring call EV context carried during trick play.
 */
data class CallProgressContext(
    val myCall: Int,
    val tricksWonSoFar: Int,
    val tricksRemainingInRound: Int,
    val underTolerance: Int,
    val overTolerance: Int,
    val tricksNeededToMake: Int,
    val overtrickHeadroom: Int,
    val neighboringCallEvs: List<CallEvaluation>,
)

/**
 * Sealed hierarchy of structured tutor reasoning outputs consumed by `:explain` and `:app`.
 */
sealed interface TutorInsight {
    /** Seat index for which this insight was produced. */
    val viewerIndex: Int

    /** Mathematically guaranteed additional tricks from the current hand. */
    val guaranteedTricks: Int

    /** Specific cards proving [guaranteedTricks]. */
    val guaranteedCards: List<Card>

    /** Calibrated probability distribution over final round tricks (`0..handSize`). */
    val trickDistribution: DoubleArray

    /** Expected total tricks in the round under the recommended decision. */
    val expectedTricks: Double

    /** Suit-length and void-risk analyses for relevant suits. */
    val suitOdds: List<SuitOdds>

    /** Proven and probabilistic opponent void inferences. */
    val voidInferences: List<VoidInference>

    /** Turn-order and seat-position strategic context. */
    val turnOrder: TurnOrderAnalysis

    /** Opponent behavioral notes from earlier rounds. */
    val opponentNotes: List<OpponentNote>

    /** Cards already played, remaining unseen, and removed out-of-play. */
    val cardsPlayedCount: Int
    val cardsUnseenCount: Int
    val removedCardsCount: Int

    /** Wall-clock compute time in milliseconds for G8 telemetry. */
    val decisionTimeMs: Long

    /** Visible viewer hand, active trick plays, played cards, legal moves, and active rules. */
    val viewerHand: List<Card>
    val currentTrickPlays: List<PlayedCard>
    val playedCards: List<Card>
    val legalCards: List<Card>
    val activeRuleSet: RuleSet
}

/**
 * Full tutor reasoning for a bidding ([GamePhase.BIDDING]) decision.
 */
data class CallInsight(
    override val viewerIndex: Int,
    val recommendedCall: Int,
    override val guaranteedTricks: Int,
    override val guaranteedCards: List<Card>,
    override val trickDistribution: DoubleArray,
    override val expectedTricks: Double,
    val callEvTable: List<CallEvaluation>,
    override val suitOdds: List<SuitOdds>,
    override val voidInferences: List<VoidInference>,
    override val turnOrder: TurnOrderAnalysis,
    override val opponentNotes: List<OpponentNote>,
    override val cardsPlayedCount: Int,
    override val cardsUnseenCount: Int,
    override val removedCardsCount: Int,
    override val decisionTimeMs: Long,
    override val viewerHand: List<Card> = emptyList(),
    override val currentTrickPlays: List<PlayedCard> = emptyList(),
    override val playedCards: List<Card> = emptyList(),
    override val legalCards: List<Card> = emptyList(),
    override val activeRuleSet: RuleSet = RuleSet(),
) : TutorInsight {
    /** Chosen call alongside its immediate neighbours (`c-1`, `c`, `c+1`) for concise display. */
    val neighboringCalls: List<CallEvaluation>
        get() = callEvTable.filter { it.call in (recommendedCall - 1)..(recommendedCall + 1) }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CallInsight) return false
        return viewerIndex == other.viewerIndex &&
            recommendedCall == other.recommendedCall &&
            guaranteedTricks == other.guaranteedTricks &&
            guaranteedCards == other.guaranteedCards &&
            trickDistribution.contentEquals(other.trickDistribution) &&
            callEvTable == other.callEvTable
    }

    override fun hashCode(): Int {
        var result = viewerIndex
        result = 31 * result + recommendedCall
        result = 31 * result + guaranteedTricks
        result = 31 * result + trickDistribution.contentHashCode()
        return result
    }
}

/**
 * Full tutor reasoning for a card-play ([GamePhase.PLAYING]) decision.
 */
data class PlayInsight(
    override val viewerIndex: Int,
    val recommendedCard: Card,
    val isRecommendedWinGuaranteed: Boolean,
    val recommendedWinProbability: Double,
    val leadSuit: Suit?,
    override val guaranteedTricks: Int,
    override val guaranteedCards: List<Card>,
    override val trickDistribution: DoubleArray,
    override val expectedTricks: Double,
    val topCandidates: List<CardEvaluation>,
    val callContext: CallProgressContext,
    override val suitOdds: List<SuitOdds>,
    override val voidInferences: List<VoidInference>,
    override val turnOrder: TurnOrderAnalysis,
    override val opponentNotes: List<OpponentNote>,
    override val cardsPlayedCount: Int,
    override val cardsUnseenCount: Int,
    override val removedCardsCount: Int,
    override val decisionTimeMs: Long,
    override val viewerHand: List<Card> = emptyList(),
    override val currentTrickPlays: List<PlayedCard> = emptyList(),
    override val playedCards: List<Card> = emptyList(),
    override val legalCards: List<Card> = emptyList(),
    override val activeRuleSet: RuleSet = RuleSet(),
) : TutorInsight {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayInsight) return false
        return viewerIndex == other.viewerIndex &&
            recommendedCard == other.recommendedCard &&
            isRecommendedWinGuaranteed == other.isRecommendedWinGuaranteed &&
            guaranteedTricks == other.guaranteedTricks &&
            trickDistribution.contentEquals(other.trickDistribution) &&
            topCandidates == other.topCandidates
    }

    override fun hashCode(): Int {
        var result = viewerIndex
        result = 31 * result + recommendedCard.hashCode()
        result = 31 * result + guaranteedTricks
        result = 31 * result + trickDistribution.contentHashCode()
        return result
    }
}

/**
 * Post-game or quiz evaluation comparing a player's chosen decision against the tutor's best move.
 */
data class MoveReview(
    val stepIndex: Int,
    val roundNumber: Int,
    val trickNumber: Int,
    val playerIndex: Int,
    val phase: GamePhase,
    val chosenAction: GameAction,
    val bestAction: GameAction,
    val chosenEv: Double,
    val bestEv: Double,
    val evLoss: Double,
    val isBlunder: Boolean,
    val isInaccuracy: Boolean,
    val insight: TutorInsight,
)
