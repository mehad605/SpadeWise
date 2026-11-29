package com.spadewise.engine

import kotlin.math.round

/**
 * Turn rotation direction around the card table.
 */
enum class PlayDirection(val code: String) {
    CLOCKWISE("CW"),
    ANTICLOCKWISE("CCW"),
    ;

    /** Advances [current] seat index by [steps] in this play direction for [playerCount] seats. */
    fun advance(current: Int, playerCount: Int, steps: Int = 1): Int {
        val delta = if (this == CLOCKWISE) steps else -steps
        return Math.floorMod(current + delta, playerCount)
    }
}

/**
 * Classification of a player's round result against their call and configured tolerance window.
 */
enum class CallOutcome {
    /** Tricks won equals the call exactly. */
    MADE_EXACT,

    /** Tricks won is strictly above call and within `[call + 1, call + overTolerance]`. */
    MADE_OVER,

    /**
     * Tricks won is strictly below call yet within the under-tolerance grace band
     * `[call - underTolerance, call - 1]` (only reachable when `underTolerance > 0`).
     */
    WITHIN_UNDER_TOLERANCE,

    /** Tricks won is strictly below `call - underTolerance`. */
    FAILED_UNDER,

    /** Tricks won is strictly above `call + overTolerance`. */
    FAILED_OVER,
    ;

    /** True when the player successfully made their call (`tricks in [call, call + overTolerance]`). */
    val isMade: Boolean
        get() = this == MADE_EXACT || this == MADE_OVER

    /** True when the player failed outside the configured tolerance bounds. */
    val isFailure: Boolean
        get() = this == FAILED_UNDER || this == FAILED_OVER
}

/**
 * Match termination condition.
 */
sealed interface GameEndCondition {
    /** Canonical serialized identifier for deterministic logs. */
    val code: String

    /** Match ends when the leading player reaches or exceeds [targetPoints] after a completed round. */
    data class FirstToPoints(val targetPoints: Double) : GameEndCondition {
        init {
            require(targetPoints > 0.0 && targetPoints.isFinite()) {
                "targetPoints must be finite and > 0: $targetPoints"
            }
        }

        override val code: String
            get() = "FIRST_TO_${formatDecimal(targetPoints)}"
    }

    /** Match ends after exactly [totalRounds] completed rounds. */
    data class BestOfRounds(val totalRounds: Int) : GameEndCondition {
        init {
            require(totalRounds in 1..MAX_ROUNDS) {
                "totalRounds must be in 1..$MAX_ROUNDS: $totalRounds"
            }
        }

        override val code: String
            get() = "BEST_OF_$totalRounds"
    }

    companion object {
        /** Upper bound on configured rounds per match. */
        const val MAX_ROUNDS: Int = 50
    }
}

/**
 * Strategy computing a player's round score from their call, tricks won, and tolerance bounds.
 *
 * Tolerance semantics:
 * - Made call: `tricks in call..(call + overTolerance)`
 * - Failure: `tricks < call - underTolerance || tricks > call + overTolerance`
 * - Grace band (only when `underTolerance > 0`): `tricks in (call - underTolerance) until call`
 */
sealed interface ScoringStrategy {
    /** Canonical identifier used in deterministic logs and UI selectors. */
    val code: String

    /** Classifies the outcome of [tricks] against [call] under [underTolerance] and [overTolerance]. */
    fun classify(call: Int, tricks: Int, underTolerance: Int, overTolerance: Int): CallOutcome = when {
        tricks < call - underTolerance -> CallOutcome.FAILED_UNDER
        tricks > call + overTolerance -> CallOutcome.FAILED_OVER
        tricks < call -> CallOutcome.WITHIN_UNDER_TOLERANCE
        tricks == call -> CallOutcome.MADE_EXACT
        else -> CallOutcome.MADE_OVER
    }

    /** Computes the round score, rounded to two decimal places for deterministic stability. */
    fun score(call: Int, tricks: Int, underTolerance: Int, overTolerance: Int): Double

    /**
     * Classic Call Break / Call Bridge decimal scoring:
     * - Made: `call + 0.1 * (tricks - call)`
     * - Under-tolerance grace: `0.0`
     * - Failure: `-call`
     */
    data object StandardDecimal : ScoringStrategy {
        override val code: String = "STANDARD_DECIMAL"

        override fun score(call: Int, tricks: Int, underTolerance: Int, overTolerance: Int): Double {
            val raw = when (classify(call, tricks, underTolerance, overTolerance)) {
                CallOutcome.MADE_EXACT -> call.toDouble()
                CallOutcome.MADE_OVER -> call + OVERTRICK_TENTH * (tricks - call)
                CallOutcome.WITHIN_UNDER_TOLERANCE -> 0.0
                CallOutcome.FAILED_UNDER, CallOutcome.FAILED_OVER -> -call.toDouble()
            }
            return roundScore(raw)
        }
    }

    /**
     * Flat integer scoring:
     * - Made: `call` (overtricks within tolerance add `0`)
     * - Under-tolerance grace: `0.0`
     * - Failure: `-call`
     */
    data object FlatPoint : ScoringStrategy {
        override val code: String = "FLAT_POINT"

        override fun score(call: Int, tricks: Int, underTolerance: Int, overTolerance: Int): Double {
            val raw = when (classify(call, tricks, underTolerance, overTolerance)) {
                CallOutcome.MADE_EXACT, CallOutcome.MADE_OVER -> call.toDouble()
                CallOutcome.WITHIN_UNDER_TOLERANCE -> 0.0
                CallOutcome.FAILED_UNDER, CallOutcome.FAILED_OVER -> -call.toDouble()
            }
            return roundScore(raw)
        }
    }

    /**
     * Rewards hitting the call exactly with [exactBonus], while paying [overtrickValue] per
     * overtrick inside tolerance.
     */
    data class ExactCallBonus(val exactBonus: Double = 0.5, val overtrickValue: Double = 0.1) : ScoringStrategy {
        init {
            require(exactBonus >= 0.0 && overtrickValue >= 0.0) {
                "Bonus and overtrick values must be non-negative"
            }
        }

        override val code: String
            get() = "EXACT_BONUS_${formatDecimal(exactBonus)}_${formatDecimal(overtrickValue)}"

        override fun score(call: Int, tricks: Int, underTolerance: Int, overTolerance: Int): Double {
            val raw = when (classify(call, tricks, underTolerance, overTolerance)) {
                CallOutcome.MADE_EXACT -> call + exactBonus
                CallOutcome.MADE_OVER -> call + overtrickValue * (tricks - call)
                CallOutcome.WITHIN_UNDER_TOLERANCE -> 0.0
                CallOutcome.FAILED_UNDER, CallOutcome.FAILED_OVER -> -call.toDouble()
            }
            return roundScore(raw)
        }
    }

    /**
     * Doubles call value (both reward and bust penalty) when `call >= bonusThreshold`.
     */
    data class HighBidDouble(val bonusThreshold: Int = 8, val multiplier: Double = 2.0) : ScoringStrategy {
        init {
            require(bonusThreshold >= 1 && multiplier >= 1.0) {
                "bonusThreshold must be >= 1 and multiplier >= 1.0"
            }
        }

        override val code: String
            get() = "HIGH_BID_${bonusThreshold}_${formatDecimal(multiplier)}"

        override fun score(call: Int, tricks: Int, underTolerance: Int, overTolerance: Int): Double {
            val base = if (call >= bonusThreshold) call * multiplier else call.toDouble()
            val raw = when (classify(call, tricks, underTolerance, overTolerance)) {
                CallOutcome.MADE_EXACT -> base
                CallOutcome.MADE_OVER -> base + OVERTRICK_TENTH * (tricks - call)
                CallOutcome.WITHIN_UNDER_TOLERANCE -> 0.0
                CallOutcome.FAILED_UNDER, CallOutcome.FAILED_OVER -> -base
            }
            return roundScore(raw)
        }
    }

    companion object {
        private const val OVERTRICK_TENTH: Double = 0.1
    }
}

/**
 * Immutable configuration specifying all Call Bridge / Call Break game rules.
 *
 * @property playerCount Number of seated players (`2..6`).
 * @property startingPlayerIndex Seat index that bids and leads first in Round 1 (`0 until playerCount`).
 * @property direction Turn order direction around the table.
 * @property minCall Minimum allowed bid (`1..handSize`).
 * @property maxCall Maximum allowed bid (`minCall..handSize`).
 * @property underTolerance Allowed shortfall below call before bust failure (`0..3`).
 * @property overTolerance Allowed overtricks above call that still count as made (`0..3`).
 * @property gameEndCondition Rule determining when the match terminates.
 * @property redealEnabled Whether hands with zero spades or zero honor cards trigger a deterministic redeal.
 * @property scoringStrategy Scoring formula applied at round completion.
 * @property mustFollowSuit Require players to follow the lead suit when able.
 * @property mustTrumpWhenVoid Require players void in the lead suit to play a Spade when able.
 * @property mustBeatCurrentWinner Require players to beat the current trick winner when able.
 * @property exposeRemovedCards Whether leftover `52 % playerCount` cards are visible as out-of-play.
 */
data class RuleSet(
    val playerCount: Int = 4,
    val startingPlayerIndex: Int = 0,
    val direction: PlayDirection = PlayDirection.CLOCKWISE,
    val minCall: Int = 1,
    val maxCall: Int = Card.DECK_SIZE / playerCount,
    val underTolerance: Int = 0,
    val overTolerance: Int = 3,
    val gameEndCondition: GameEndCondition = GameEndCondition.BestOfRounds(5),
    val redealEnabled: Boolean = true,
    val scoringStrategy: ScoringStrategy = ScoringStrategy.StandardDecimal,
    val mustFollowSuit: Boolean = true,
    val mustTrumpWhenVoid: Boolean = true,
    val mustBeatCurrentWinner: Boolean = true,
    val exposeRemovedCards: Boolean = true,
) {
    /** Cards dealt to each player (`floor(52 / playerCount)`). */
    val handSize: Int
        get() = Card.DECK_SIZE / playerCount

    /** Leftover cards removed from play (`52 % playerCount`). */
    val removedCardCount: Int
        get() = Card.DECK_SIZE % playerCount

    init {
        require(playerCount in MIN_PLAYERS..MAX_PLAYERS) {
            "playerCount must be in $MIN_PLAYERS..$MAX_PLAYERS: $playerCount"
        }
        require(startingPlayerIndex in 0 until playerCount) {
            "startingPlayerIndex must be in 0 until $playerCount: $startingPlayerIndex"
        }
        val dealt = Card.DECK_SIZE / playerCount
        require(minCall in 1..dealt) {
            "minCall must be in 1..$dealt: $minCall"
        }
        require(maxCall in minCall..dealt) {
            "maxCall must be in $minCall..$dealt: $maxCall"
        }
        require(underTolerance in 0..MAX_TOLERANCE) {
            "underTolerance must be in 0..$MAX_TOLERANCE: $underTolerance"
        }
        require(overTolerance in 0..MAX_TOLERANCE) {
            "overTolerance must be in 0..$MAX_TOLERANCE: $overTolerance"
        }
    }

    /** Scores [tricks] won against [call] under this [RuleSet]. */
    fun scoreRound(call: Int, tricks: Int): Double = scoringStrategy.score(call, tricks, underTolerance, overTolerance)

    /** Classifies [tricks] won against [call] under this [RuleSet]. */
    fun classifyOutcome(call: Int, tricks: Int): CallOutcome =
        scoringStrategy.classify(call, tricks, underTolerance, overTolerance)

    /** Canonical single-line serialization for deterministic logs and replays. */
    fun canonicalHeader(): String = "RULES n=$playerCount start=$startingPlayerIndex dir=${direction.code} " +
        "call=$minCall..$maxCall tol=-$underTolerance/+$overTolerance " +
        "end=${gameEndCondition.code} redeal=$redealEnabled " +
        "score=${scoringStrategy.code} follow=$mustFollowSuit " +
        "trump=$mustTrumpWhenVoid beat=$mustBeatCurrentWinner " +
        "exposeRemoved=$exposeRemovedCards"

    companion object {
        /** Minimum supported players. */
        const val MIN_PLAYERS: Int = 2

        /** Maximum supported players. */
        const val MAX_PLAYERS: Int = 6

        /** Maximum independent under/over tolerance setting. */
        const val MAX_TOLERANCE: Int = 3
    }
}

/** Rounds [value] to two decimal places to prevent floating-point representation drift. */
internal fun roundScore(value: Double): Double {
    val rounded = round(value * 100.0) / 100.0
    return if (rounded == -0.0) 0.0 else rounded
}

/** Deterministic decimal formatting with 2 fixed fractional digits (locale-independent). */
internal fun formatDecimal(value: Double): String {
    val scaled = round(value * 100.0).toLong()
    val sign = if (scaled < 0L) "-" else ""
    val abs = if (scaled < 0L) -scaled else scaled
    val whole = abs / 100L
    val frac = abs % 100L
    val fracStr = if (frac < 10L) "0$frac" else "$frac"
    return "$sign$whole.$fracStr"
}
