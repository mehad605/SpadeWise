package com.spadewise.engine

/**
 * Lifecycle phase of a Call Bridge match.
 */
enum class GamePhase {
    /** Players are declaring their trick calls in turn order. */
    BIDDING,

    /** Players are playing tricks. */
    PLAYING,

    /** Current round has finished; match continues to another round. */
    ROUND_OVER,

    /** Match termination condition has been met. */
    MATCH_OVER,
}

/**
 * A single card played onto a trick by [playerIndex].
 */
data class PlayedCard(val playerIndex: Int, val card: Card)

/**
 * Immutable trick record (in-progress or completed).
 *
 * @property trickNumber 1-based trick index within the current round.
 * @property leaderIndex Seat index that led this trick.
 * @property plays Ordered list of cards played so far.
 * @property winnerIndex Seat index of the trick winner once completed, else `null`.
 */
data class Trick(
    val trickNumber: Int,
    val leaderIndex: Int,
    val plays: List<PlayedCard> = emptyList(),
    val winnerIndex: Int? = null,
) {
    /** Lead suit of the trick, or `null` if no card has been played yet. */
    val leadSuit: Suit?
        get() = plays.firstOrNull()?.card?.suit
}

/**
 * Completed round summary including calls, tricks won, outcomes, and cumulative scores.
 */
data class RoundSummary(
    val roundNumber: Int,
    val calls: List<Int>,
    val tricksWon: List<Int>,
    val outcomes: List<CallOutcome>,
    val roundScores: List<Double>,
    val cumulativeScores: List<Double>,
    val redealCount: Int,
)

/**
 * Sealed hierarchy of all legal state-transition actions accepted by [GameEngine].
 */
sealed interface GameAction {
    /** Seat [playerIndex] declares trick [call] during [GamePhase.BIDDING]. */
    data class PlaceCall(val playerIndex: Int, val call: Int) : GameAction

    /** Seat [playerIndex] plays [card] during [GamePhase.PLAYING]. */
    data class PlayCard(val playerIndex: Int, val card: Card) : GameAction

    /** Advances from [GamePhase.ROUND_OVER] to deal the next round. */
    data object StartNextRound : GameAction
}

/**
 * Sealed hierarchy of immutable domain events appended to [GameState.events].
 */
sealed interface GameEvent {
    /** Deterministic log line representing this event. */
    fun toLogLine(): String

    /** Emitted when a round is dealt (after any automatic redeals). */
    data class RoundDealt(
        val roundNumber: Int,
        val leaderIndex: Int,
        val removedCards: List<Card>,
        val redealCount: Int,
    ) : GameEvent {
        override fun toLogLine(): String {
            val removed = removedCards.joinToString(",") { it.code }
            return "DEAL r=$roundNumber leader=$leaderIndex redeals=$redealCount removed=[$removed]"
        }
    }

    /** Emitted when a seat locks in its trick call. */
    data class CallPlaced(val playerIndex: Int, val call: Int) : GameEvent {
        override fun toLogLine(): String = "CALL p=$playerIndex v=$call"
    }

    /** Emitted when a seat plays a card onto the active trick. */
    data class CardPlayed(val playerIndex: Int, val card: Card, val trickNumber: Int) : GameEvent {
        override fun toLogLine(): String = "PLAY t=$trickNumber p=$playerIndex c=${card.code}"
    }

    /** Emitted when all seats have played to a trick and a winner is determined. */
    data class TrickCompleted(val trickNumber: Int, val winnerIndex: Int, val winningCard: Card) : GameEvent {
        override fun toLogLine(): String = "TRICK t=$trickNumber win=$winnerIndex c=${winningCard.code}"
    }

    /** Emitted when the final trick of a round completes and scores are tallied. */
    data class RoundCompleted(val summary: RoundSummary) : GameEvent {
        override fun toLogLine(): String {
            val deltas = summary.roundScores.joinToString(",") { formatDecimal(it) }
            val totals = summary.cumulativeScores.joinToString(",") { formatDecimal(it) }
            return "ROUND_END r=${summary.roundNumber} calls=${summary.calls} " +
                "tricks=${summary.tricksWon} delta=[$deltas] total=[$totals]"
        }
    }

    /** Emitted when the match terminates under [RuleSet.gameEndCondition]. */
    data class MatchCompleted(val winnerIndices: List<Int>, val finalScores: List<Double>) : GameEvent {
        override fun toLogLine(): String {
            val totals = finalScores.joinToString(",") { formatDecimal(it) }
            return "MATCH_END winners=$winnerIndices scores=[$totals]"
        }
    }

    /** Emitted when unplayed cards are manually reshuffled mid-round. */
    data class CardsReshuffled(val roundNumber: Int, val remainingCount: Int) : GameEvent {
        override fun toLogLine(): String = "RESHUFFLE r=$roundNumber remaining=$remainingCount"
    }

    /** Emitted when the entire 52-card deck is manually redealt. */
    data class ManualRedeal(
        val roundNumber: Int,
        val leaderIndex: Int,
        val removedCards: List<Card>,
        val redealCount: Int,
    ) : GameEvent {
        override fun toLogLine(): String {
            val removed = removedCards.joinToString(",") { it.code }
            return "MANUAL_REDEAL r=$roundNumber leader=$leaderIndex redeals=$redealCount removed=[$removed]"
        }
    }
}

/**
 * Complete immutable state of an in-progress or completed Call Bridge match.
 */
data class GameState(
    val ruleSet: RuleSet,
    val seed: Long,
    val roundNumber: Int,
    val roundLeaderIndex: Int,
    val phase: GamePhase,
    val currentPlayerIndex: Int,
    val hands: List<List<Card>>,
    val removedCards: List<Card>,
    val redealCount: Int,
    val calls: List<Int?>,
    val tricksWon: List<Int>,
    val currentTrick: Trick,
    val completedTricks: List<Trick>,
    val cumulativeScores: List<Double>,
    val roundHistory: List<RoundSummary>,
    val events: List<GameEvent>,
    val pendingNextTrickRules: RuleSet? = null,
    val pendingNextRoundRules: RuleSet? = null,
) {
    /** Seat indices tied for the highest cumulative score once [phase] is [GamePhase.MATCH_OVER]. */
    val winnerIndices: List<Int>
        get() {
            val maxScore = cumulativeScores.maxOrNull() ?: return emptyList()
            return cumulativeScores.indices.filter { cumulativeScores[it] == maxScore }
        }
}

/**
 * Information-safe public game view visible to seat [viewerIndex].
 *
 * Opponents' unplayed hands are omitted so AI and Tutor modules cannot peek at hidden cards.
 */
data class PublicGameView(
    val ruleSet: RuleSet,
    val roundNumber: Int,
    val roundLeaderIndex: Int,
    val phase: GamePhase,
    val viewerIndex: Int,
    val currentPlayerIndex: Int,
    val viewerHand: List<Card>,
    val handSizes: List<Int>,
    val exposedRemovedCards: List<Card>,
    val removedCardCount: Int,
    val calls: List<Int?>,
    val tricksWon: List<Int>,
    val currentTrick: Trick,
    val completedTricks: List<Trick>,
    val cumulativeScores: List<Double>,
    val roundHistory: List<RoundSummary>,
) {
    /** All cards that have already been played in completed tricks or the current trick. */
    val playedCards: List<Card>
        get() = buildList {
            completedTricks.forEach { trick -> trick.plays.forEach { add(it.card) } }
            currentTrick.plays.forEach { add(it.card) }
        }
}
