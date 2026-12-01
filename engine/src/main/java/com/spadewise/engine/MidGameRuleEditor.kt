package com.spadewise.engine

import kotlin.math.ceil

/** When a mid-game rule edit takes effect. */
enum class RuleChangeTiming {
    IMMEDIATE,
    NEXT_TRICK,
    NEXT_ROUND,
}

/** Single changed field between current and proposed [RuleSet]. */
data class RuleDiffItem(
    val fieldName: String,
    val oldValue: String,
    val newValue: String,
    val timing: RuleChangeTiming,
)

/** Conflict categories when a rule change affects already-dealt hands, bids, or match target. */
enum class RuleConflictKind {
    PLAYER_COUNT_CHANGED,
    STARTING_PLAYER_CHANGED,
    CALL_RANGE_CONFLICT,
    MATCH_ALREADY_ENDED,
    REDEAL_ONLY_ON_NEW_DEAL,
}

/** Explicit user repair choice resolving a [RuleConflict]. */
enum class RuleRepairAction {
    APPLY_NEXT_ROUND,
    REDEAL_NOW_WITH_NEW_RULES,
    CLAMP_EXISTING_CALLS,
    RESTART_BIDDING,
    END_AFTER_THIS_ROUND,
    RAISE_TARGET_ABOVE_CURRENT,
}

/** Description of a state/rule conflict and safe recovery actions. */
data class RuleConflict(
    val kind: RuleConflictKind,
    val description: String,
    val options: List<RuleRepairAction>,
    val defaultOption: RuleRepairAction,
)

/** Analysis returned by [MidGameRuleEditor.analyzeChange] before mutating [GameState]. */
data class RuleChangePlan(val diffs: List<RuleDiffItem>, val conflicts: List<RuleConflict>)

/** Output of [MidGameRuleEditor.applyChange]. */
data class RuleChangeResult(
    val updatedState: GameState,
    val appliedDiffs: List<RuleDiffItem>,
    val redealtNow: Boolean,
    val resetReplayHistory: Boolean,
)

/**
 * Analyzes and safely applies mid-game edits to every field of [RuleSet] without ever
 * crashing or violating card conservation, legal-call bounds, or turn invariants.
 */
object MidGameRuleEditor {

    /** Computes per-field diffs, effective timings, and any repairable conflicts for [proposed]. */
    fun analyzeChange(state: GameState, proposed: RuleSet): RuleChangePlan {
        val trickBase = state.pendingNextTrickRules ?: state.ruleSet
        val roundBase = state.pendingNextRoundRules ?: state.ruleSet
        val trickInProgress = state.phase == GamePhase.PLAYING && state.currentTrick.plays.isNotEmpty()
        val trickTiming = if (trickInProgress) RuleChangeTiming.NEXT_TRICK else RuleChangeTiming.IMMEDIATE
        val diffs = collectDiffs(trickBase, roundBase, proposed, state, trickTiming)
        val conflicts = collectConflicts(state, roundBase, proposed)
        return RuleChangePlan(diffs = diffs, conflicts = conflicts)
    }

    /** Applies [proposed] to [state] honoring explicit [repairChoices] and validating invariants. */
    fun applyChange(
        state: GameState,
        proposed: RuleSet,
        repairChoices: Map<RuleConflictKind, RuleRepairAction> = emptyMap(),
        deckShuffler: (List<Card>) -> List<Card> = { UnbiasedShuffler.shuffle(it) },
    ): RuleChangeResult {
        val plan = analyzeChange(state, proposed)
        if (plan.diffs.isEmpty()) {
            return RuleChangeResult(state, emptyList(), redealtNow = false, resetReplayHistory = false)
        }
        val resolvedChoices = plan.conflicts.associate { c ->
            c.kind to (repairChoices[c.kind]?.takeIf { it in c.options } ?: c.defaultOption)
        }
        val resolvedProposed = resolveEndCondition(state, proposed, resolvedChoices)

        val wantsRedealNow = resolvedChoices.values.any { it == RuleRepairAction.REDEAL_NOW_WITH_NEW_RULES }
        if (wantsRedealNow) {
            val redealt = GameEngine.redealRound(
                state = state,
                deckShuffler = deckShuffler,
                effectiveRules = resolvedProposed,
            )
            validateState(redealt, callRangeDeferred = false)
            val immediateDiffs = plan.diffs.map { it.copy(timing = RuleChangeTiming.IMMEDIATE) }
            return RuleChangeResult(redealt, immediateDiffs, redealtNow = true, resetReplayHistory = true)
        }

        return applyWithoutRedeal(state, resolvedProposed, plan.diffs, resolvedChoices)
    }

    private fun applyWithoutRedeal(
        state: GameState,
        proposed: RuleSet,
        baseDiffs: List<RuleDiffItem>,
        choices: Map<RuleConflictKind, RuleRepairAction>,
    ): RuleChangeResult {
        val callChoice = choices[RuleConflictKind.CALL_RANGE_CONFLICT]
        val endChoice = choices[RuleConflictKind.MATCH_ALREADY_ENDED]
        val (stagedState, callDeferred) = buildStagedRuleState(state, proposed, callChoice)
        val (repairedState, resetHistory) = applyRepairActions(stagedState, callChoice, endChoice)
        val finalDiffs = adjustDiffTimings(baseDiffs, callChoice)
        validateState(repairedState, callRangeDeferred = callDeferred)
        return RuleChangeResult(
            updatedState = repairedState,
            appliedDiffs = finalDiffs,
            redealtNow = false,
            resetReplayHistory = resetHistory,
        )
    }

    private fun buildStagedRuleState(
        state: GameState,
        proposed: RuleSet,
        callChoice: RuleRepairAction?,
    ): Pair<GameState, Boolean> {
        val cur = state.ruleSet
        val trickInProgress = state.phase == GamePhase.PLAYING && state.currentTrick.plays.isNotEmpty()
        val structuralDeferred = proposed.playerCount != cur.playerCount ||
            proposed.startingPlayerIndex != cur.startingPlayerIndex ||
            proposed.redealEnabled != cur.redealEnabled
        val playerCountDeferred = proposed.playerCount != cur.playerCount
        val callDeferred = callChoice == RuleRepairAction.APPLY_NEXT_ROUND ||
            proposed.minCall > cur.handSize ||
            proposed.maxCall > cur.handSize ||
            (playerCountDeferred && (proposed.minCall != cur.minCall || proposed.maxCall != cur.maxCall))

        val effectiveMinCall = if (callDeferred) cur.minCall else proposed.minCall.coerceAtMost(cur.handSize)
        val effectiveMaxCall = if (callDeferred) {
            cur.maxCall
        } else {
            proposed.maxCall.coerceIn(effectiveMinCall, cur.handSize)
        }
        val immediateRules = cur.copy(
            underTolerance = proposed.underTolerance,
            overTolerance = proposed.overTolerance,
            scoringStrategy = proposed.scoringStrategy,
            exposeRemovedCards = proposed.exposeRemovedCards,
            gameEndCondition = proposed.gameEndCondition,
            minCall = effectiveMinCall,
            maxCall = effectiveMaxCall,
            direction = if (trickInProgress) cur.direction else proposed.direction,
            mustFollowSuit = if (trickInProgress) cur.mustFollowSuit else proposed.mustFollowSuit,
            mustTrumpWhenVoid = if (trickInProgress) cur.mustTrumpWhenVoid else proposed.mustTrumpWhenVoid,
            mustBeatCurrentWinner = if (trickInProgress) {
                cur.mustBeatCurrentWinner
            } else {
                proposed.mustBeatCurrentWinner
            },
        )
        val trickPending = if (trickInProgress && hasTrickDiff(cur, proposed)) {
            immediateRules.copy(
                direction = proposed.direction,
                mustFollowSuit = proposed.mustFollowSuit,
                mustTrumpWhenVoid = proposed.mustTrumpWhenVoid,
                mustBeatCurrentWinner = proposed.mustBeatCurrentWinner,
            )
        } else {
            null
        }
        val roundPending = if (structuralDeferred || callDeferred) proposed else null
        return state.copy(
            ruleSet = immediateRules,
            pendingNextTrickRules = trickPending,
            pendingNextRoundRules = roundPending,
        ) to callDeferred
    }

    private fun applyRepairActions(
        state: GameState,
        callChoice: RuleRepairAction?,
        endChoice: RuleRepairAction?,
    ): Pair<GameState, Boolean> {
        var nextState = state
        var resetHistory = false
        val range = nextState.ruleSet.minCall..nextState.ruleSet.maxCall
        if (callChoice == RuleRepairAction.CLAMP_EXISTING_CALLS) {
            nextState = nextState.copy(calls = nextState.calls.map { it?.coerceIn(range.first, range.last) })
            resetHistory = true
        } else if (callChoice == RuleRepairAction.RESTART_BIDDING) {
            nextState = nextState.copy(
                phase = GamePhase.BIDDING,
                currentPlayerIndex = nextState.roundLeaderIndex,
                calls = List(nextState.ruleSet.playerCount) { null },
            )
            resetHistory = true
        }
        if (endChoice == RuleRepairAction.END_AFTER_THIS_ROUND && nextState.phase == GamePhase.ROUND_OVER) {
            val winners = nextState.winnerIndices
            nextState = nextState.copy(
                phase = GamePhase.MATCH_OVER,
                events = nextState.events + GameEvent.MatchCompleted(winners, nextState.cumulativeScores),
            )
        }
        return nextState to resetHistory
    }

    private fun resolveEndCondition(
        state: GameState,
        proposed: RuleSet,
        choices: Map<RuleConflictKind, RuleRepairAction>,
    ): RuleSet {
        if (choices[RuleConflictKind.MATCH_ALREADY_ENDED] != RuleRepairAction.RAISE_TARGET_ABOVE_CURRENT) {
            return proposed
        }
        val raised = when (proposed.gameEndCondition) {
            is GameEndCondition.BestOfRounds -> {
                val target = (state.roundNumber + 1).coerceAtMost(GameEndCondition.MAX_ROUNDS)
                GameEndCondition.BestOfRounds(target)
            }
            is GameEndCondition.FirstToPoints -> {
                val maxScore = state.cumulativeScores.maxOrNull() ?: 0.0
                GameEndCondition.FirstToPoints((ceil(maxScore) + 5.0).coerceAtLeast(1.0))
            }
        }
        return proposed.copy(gameEndCondition = raised)
    }

    private fun collectDiffs(
        cur: RuleSet,
        roundBase: RuleSet,
        proposed: RuleSet,
        state: GameState,
        trickTiming: RuleChangeTiming,
    ): List<RuleDiffItem> = buildList {
        fun addIfChanged(name: String, oldVal: String, newVal: String, timing: RuleChangeTiming) {
            if (oldVal != newVal) add(RuleDiffItem(name, oldVal, newVal, timing))
        }
        addIfChanged(
            "Players",
            roundBase.playerCount.toString(),
            proposed.playerCount.toString(),
            RuleChangeTiming.NEXT_ROUND,
        )
        addIfChanged(
            "First leader",
            "Seat ${roundBase.startingPlayerIndex + 1}",
            "Seat ${proposed.startingPlayerIndex + 1}",
            RuleChangeTiming.NEXT_ROUND,
        )
        addIfChanged("Direction", cur.direction.code, proposed.direction.code, trickTiming)
        val callConflict = hasCallRangeConflict(state, proposed)
        val callTiming = if (callConflict) RuleChangeTiming.NEXT_ROUND else RuleChangeTiming.IMMEDIATE
        val callBase = if (callConflict || roundBase != state.ruleSet) roundBase else cur
        addIfChanged("Min call", callBase.minCall.toString(), proposed.minCall.toString(), callTiming)
        addIfChanged("Max call", callBase.maxCall.toString(), proposed.maxCall.toString(), callTiming)
        addIfChanged(
            "Short grace",
            cur.underTolerance.toString(),
            proposed.underTolerance.toString(),
            RuleChangeTiming.IMMEDIATE,
        )
        addIfChanged(
            "Extra limit",
            "+${cur.overTolerance}",
            "+${proposed.overTolerance}",
            RuleChangeTiming.IMMEDIATE,
        )
        addIfChanged(
            "Match end",
            cur.gameEndCondition.code,
            proposed.gameEndCondition.code,
            RuleChangeTiming.IMMEDIATE,
        )
        addIfChanged(
            "Redeal weak",
            roundBase.redealEnabled.toString(),
            proposed.redealEnabled.toString(),
            RuleChangeTiming.NEXT_ROUND,
        )
        addIfChanged(
            "Scoring",
            cur.scoringStrategy.code,
            proposed.scoringStrategy.code,
            RuleChangeTiming.IMMEDIATE,
        )
        addIfChanged("Follow suit", cur.mustFollowSuit.toString(), proposed.mustFollowSuit.toString(), trickTiming)
        addIfChanged(
            "Trump void",
            cur.mustTrumpWhenVoid.toString(),
            proposed.mustTrumpWhenVoid.toString(),
            trickTiming,
        )
        addIfChanged(
            "Beat winner",
            cur.mustBeatCurrentWinner.toString(),
            proposed.mustBeatCurrentWinner.toString(),
            trickTiming,
        )
        addIfChanged(
            "Show set aside",
            cur.exposeRemovedCards.toString(),
            proposed.exposeRemovedCards.toString(),
            RuleChangeTiming.IMMEDIATE,
        )
    }

    private fun collectConflicts(state: GameState, roundBase: RuleSet, proposed: RuleSet): List<RuleConflict> =
        buildList {
            val live = state.ruleSet
            if (proposed.playerCount != live.playerCount && proposed.playerCount != roundBase.playerCount) {
                add(
                    RuleConflict(
                        kind = RuleConflictKind.PLAYER_COUNT_CHANGED,
                        description = "Player count changed (${live.playerCount} to ${proposed.playerCount}).",
                        options = listOf(
                            RuleRepairAction.APPLY_NEXT_ROUND,
                            RuleRepairAction.REDEAL_NOW_WITH_NEW_RULES,
                        ),
                        defaultOption = RuleRepairAction.APPLY_NEXT_ROUND,
                    ),
                )
            }
            if (proposed.startingPlayerIndex != live.startingPlayerIndex &&
                proposed.startingPlayerIndex != roundBase.startingPlayerIndex
            ) {
                add(
                    RuleConflict(
                        kind = RuleConflictKind.STARTING_PLAYER_CHANGED,
                        description = "First-to-lead seat changed.",
                        options = listOf(
                            RuleRepairAction.APPLY_NEXT_ROUND,
                            RuleRepairAction.REDEAL_NOW_WITH_NEW_RULES,
                        ),
                        defaultOption = RuleRepairAction.APPLY_NEXT_ROUND,
                    ),
                )
            }
            if (proposed.redealEnabled != live.redealEnabled && proposed.redealEnabled != roundBase.redealEnabled) {
                add(
                    RuleConflict(
                        kind = RuleConflictKind.REDEAL_ONLY_ON_NEW_DEAL,
                        description = "Weak-hand redeal only runs when dealing a fresh hand.",
                        options = listOf(
                            RuleRepairAction.APPLY_NEXT_ROUND,
                            RuleRepairAction.REDEAL_NOW_WITH_NEW_RULES,
                        ),
                        defaultOption = RuleRepairAction.APPLY_NEXT_ROUND,
                    ),
                )
            }
            if (hasCallRangeConflict(state, proposed)) {
                val noTricksYet = state.phase == GamePhase.PLAYING &&
                    state.completedTricks.isEmpty() &&
                    state.currentTrick.plays.isEmpty()
                val canRestartBidding = state.phase == GamePhase.BIDDING || noTricksYet
                val fitsCurrentHand = proposed.maxCall <= state.ruleSet.handSize
                val opts = buildList {
                    add(RuleRepairAction.APPLY_NEXT_ROUND)
                    if (fitsCurrentHand) add(RuleRepairAction.CLAMP_EXISTING_CALLS)
                    if (canRestartBidding && fitsCurrentHand) {
                        add(RuleRepairAction.RESTART_BIDDING)
                    }
                }
                add(
                    RuleConflict(
                        kind = RuleConflictKind.CALL_RANGE_CONFLICT,
                        description = "Current bids fall outside ${proposed.minCall}..${proposed.maxCall}.",
                        options = opts,
                        defaultOption = RuleRepairAction.APPLY_NEXT_ROUND,
                    ),
                )
            }
            if (isMatchTargetAlreadyReached(state, proposed.gameEndCondition)) {
                add(
                    RuleConflict(
                        kind = RuleConflictKind.MATCH_ALREADY_ENDED,
                        description = "The new match target is already reached.",
                        options = listOf(
                            RuleRepairAction.END_AFTER_THIS_ROUND,
                            RuleRepairAction.RAISE_TARGET_ABOVE_CURRENT,
                        ),
                        defaultOption = RuleRepairAction.END_AFTER_THIS_ROUND,
                    ),
                )
            }
        }

    private fun hasCallRangeConflict(state: GameState, proposed: RuleSet): Boolean {
        if (state.phase == GamePhase.ROUND_OVER || state.phase == GamePhase.MATCH_OVER) return false
        val range = proposed.minCall..proposed.maxCall
        val outsideExisting = state.calls.any { c -> c != null && c !in range }
        val exceedsHandSize = proposed.playerCount == state.ruleSet.playerCount &&
            proposed.maxCall > state.ruleSet.handSize
        return outsideExisting || exceedsHandSize
    }

    private fun isMatchTargetAlreadyReached(state: GameState, endCond: GameEndCondition): Boolean = when (endCond) {
        is GameEndCondition.BestOfRounds -> if (state.phase == GamePhase.ROUND_OVER) {
            state.roundNumber >= endCond.totalRounds
        } else {
            state.roundNumber > endCond.totalRounds
        }
        is GameEndCondition.FirstToPoints -> state.cumulativeScores.any { it >= endCond.targetPoints }
    }

    private fun hasTrickDiff(cur: RuleSet, proposed: RuleSet): Boolean = cur.direction != proposed.direction ||
        cur.mustFollowSuit != proposed.mustFollowSuit ||
        cur.mustTrumpWhenVoid != proposed.mustTrumpWhenVoid ||
        cur.mustBeatCurrentWinner != proposed.mustBeatCurrentWinner

    private fun adjustDiffTimings(diffs: List<RuleDiffItem>, callChoice: RuleRepairAction?): List<RuleDiffItem> {
        if (callChoice != RuleRepairAction.CLAMP_EXISTING_CALLS &&
            callChoice != RuleRepairAction.RESTART_BIDDING
        ) {
            return diffs
        }
        return diffs.map { item ->
            if (item.fieldName == "Min call" || item.fieldName == "Max call") {
                item.copy(timing = RuleChangeTiming.IMMEDIATE)
            } else {
                item
            }
        }
    }

    private fun validateState(state: GameState, callRangeDeferred: Boolean) {
        val n = state.ruleSet.playerCount
        require(state.hands.size == n) { "hands.size ${state.hands.size} != $n" }
        require(state.calls.size == n) { "calls.size ${state.calls.size} != $n" }
        require(state.tricksWon.size == n) { "tricksWon.size ${state.tricksWon.size} != $n" }
        require(state.cumulativeScores.size == n) { "cumulativeScores.size ${state.cumulativeScores.size} != $n" }
        require(state.currentPlayerIndex in 0 until n) { "currentPlayerIndex out of bounds" }
        if (!callRangeDeferred) {
            val range = state.ruleSet.minCall..state.ruleSet.maxCall
            state.calls.forEach { call ->
                if (call != null) require(call in range) { "Call $call outside $range" }
            }
        }
        val seen = BooleanArray(Card.DECK_SIZE)
        var count = 0
        fun mark(card: Card) {
            require(!seen[card.id]) { "Duplicate card ${card.code}" }
            seen[card.id] = true
            count++
        }
        state.hands.forEach { it.forEach(::mark) }
        state.removedCards.forEach(::mark)
        state.completedTricks.forEach { it.plays.forEach { p -> mark(p.card) } }
        if (state.phase == GamePhase.PLAYING) {
            state.currentTrick.plays.forEach { mark(it.card) }
        }
        require(count == Card.DECK_SIZE) { "Expected 52 cards conserved, got $count" }
    }
}
