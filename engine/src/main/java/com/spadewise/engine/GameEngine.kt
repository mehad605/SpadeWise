package com.spadewise.engine

/**
 * Stateless, deterministic rules engine for Call Bridge / Call Break.
 *
 * Every transition returns a brand-new immutable [GameState] with zero global mutable state.
 */
object GameEngine {
    private const val MAX_REDEAL_ATTEMPTS: Int = 16
    private const val ROUND_SALT: Long = 0x517CC1B727220A95L
    private const val REDEAL_SALT: Long = 0x2545F4914F6CDD1DL

    /**
     * Starts a new deterministic match for [ruleSet] and [seed], dealing Round 1.
     */
    fun newMatch(ruleSet: RuleSet, seed: Long): GameState {
        val zeroScores = List(ruleSet.playerCount) { 0.0 }
        return dealRound(
            ruleSet = ruleSet,
            seed = seed,
            roundNumber = 1,
            roundLeaderIndex = ruleSet.startingPlayerIndex,
            cumulativeScores = zeroScores,
            roundHistory = emptyList(),
            priorEvents = emptyList(),
        )
    }

    /**
     * Returns the inclusive range of valid calls under [state].
     */
    fun legalCalls(state: GameState): IntRange {
        if (state.phase != GamePhase.BIDDING) return IntRange.EMPTY
        return state.ruleSet.minCall..state.ruleSet.maxCall
    }

    /**
     * Returns all legal cards that [playerIndex] may play from their hand in [state].
     */
    fun legalMoves(state: GameState, playerIndex: Int = state.currentPlayerIndex): List<Card> {
        if (state.phase != GamePhase.PLAYING || playerIndex != state.currentPlayerIndex) {
            return emptyList()
        }
        return legalMovesForHand(
            hand = state.hands[playerIndex],
            currentTrick = state.currentTrick,
            ruleSet = state.ruleSet,
        )
    }

    /**
     * Computes legal moves from an arbitrary [hand] and [currentTrick] under [ruleSet].
     *
     * Exposed for fast pure-engine simulation in `:tutor` without duplicating game rules.
     */
    fun legalMovesForHand(hand: List<Card>, currentTrick: Trick, ruleSet: RuleSet): List<Card> {
        if (hand.isEmpty()) return emptyList()
        val plays = currentTrick.plays
        if (plays.isEmpty()) return hand

        val leadSuit = plays.first().card.suit
        val currentWinner = determineTrickWinner(plays).card

        val followSuitCards = hand.filter { it.suit == leadSuit }
        val basePool = when {
            ruleSet.mustFollowSuit && followSuitCards.isNotEmpty() -> followSuitCards
            followSuitCards.isEmpty() && ruleSet.mustTrumpWhenVoid -> {
                val spades = hand.filter { it.suit.isTrump }
                spades.ifEmpty { hand }
            }
            else -> hand
        }

        if (!ruleSet.mustBeatCurrentWinner) return basePool
        val beating = basePool.filter { beatsCard(it, currentWinner, leadSuit) }
        return beating.ifEmpty { basePool }
    }

    /**
     * Enumerates all legal [GameAction]s from [state].
     */
    fun legalActions(state: GameState): List<GameAction> = when (state.phase) {
        GamePhase.BIDDING ->
            legalCalls(state).map { GameAction.PlaceCall(state.currentPlayerIndex, it) }
        GamePhase.PLAYING ->
            legalMoves(state).map { GameAction.PlayCard(state.currentPlayerIndex, it) }
        GamePhase.ROUND_OVER -> listOf(GameAction.StartNextRound)
        GamePhase.MATCH_OVER -> emptyList()
    }

    /**
     * Returns true iff [candidate] beats [currentWinning] in a trick led by [leadSuit].
     *
     * Permanent trump rule: any Spade beats any non-Spade; within the same suit higher rank wins;
     * off-suit non-Spades never beat [currentWinning].
     */
    fun beatsCard(candidate: Card, currentWinning: Card, leadSuit: Suit): Boolean = when {
        candidate.suit == currentWinning.suit -> candidate.rank.strength > currentWinning.rank.strength
        candidate.suit.isTrump && !currentWinning.suit.isTrump -> true
        currentWinning.suit.isTrump -> false
        candidate.suit == leadSuit && currentWinning.suit != leadSuit -> true
        else -> false
    }

    /**
     * Determines the winning [PlayedCard] among non-empty [plays] in a trick.
     */
    fun determineTrickWinner(plays: List<PlayedCard>): PlayedCard {
        require(plays.isNotEmpty()) { "Cannot determine winner of an empty trick" }
        val leadSuit = plays.first().card.suit
        var best = plays.first()
        for (i in 1 until plays.size) {
            val contender = plays[i]
            if (beatsCard(contender.card, best.card, leadSuit)) {
                best = contender
            }
        }
        return best
    }

    /**
     * Applies [action] to [state], throwing [IllegalArgumentException] if the action is illegal.
     */
    fun apply(state: GameState, action: GameAction): GameState = when (action) {
        is GameAction.PlaceCall -> applyCall(state, action)
        is GameAction.PlayCard -> applyPlayCard(state, action)
        GameAction.StartNextRound -> applyStartNextRound(state)
    }

    /**
     * Projects [state] into an information-safe [PublicGameView] for [viewerIndex].
     */
    fun publicView(state: GameState, viewerIndex: Int): PublicGameView {
        require(viewerIndex in 0 until state.ruleSet.playerCount) {
            "viewerIndex out of range: $viewerIndex"
        }
        return PublicGameView(
            ruleSet = state.ruleSet,
            roundNumber = state.roundNumber,
            roundLeaderIndex = state.roundLeaderIndex,
            phase = state.phase,
            viewerIndex = viewerIndex,
            currentPlayerIndex = state.currentPlayerIndex,
            viewerHand = state.hands[viewerIndex],
            handSizes = state.hands.map { it.size },
            exposedRemovedCards = if (state.ruleSet.exposeRemovedCards) state.removedCards else emptyList(),
            removedCardCount = state.removedCards.size,
            calls = state.calls,
            tricksWon = state.tricksWon,
            currentTrick = state.currentTrick,
            completedTricks = state.completedTricks,
            cumulativeScores = state.cumulativeScores,
            roundHistory = state.roundHistory,
        )
    }

    /**
     * Returns true when any dealt hand triggers the standard Call Break redeal criterion
     * (zero Spades or zero honor cards J/Q/K/A).
     */
    fun needsRedeal(hands: List<List<Card>>): Boolean = hands.any { hand ->
        hand.none { it.suit.isTrump } || hand.none { it.rank.isHonor }
    }

    /**
     * Serializes [state] into a canonical, byte-identical ASCII game log suitable for Gate G2 checks.
     */
    fun toCanonicalLog(state: GameState): String = buildString {
        appendLine(state.ruleSet.canonicalHeader())
        appendLine("SEED ${state.seed}")
        state.events.forEach { appendLine(it.toLogLine()) }
    }

    private fun applyCall(state: GameState, action: GameAction.PlaceCall): GameState {
        require(state.phase == GamePhase.BIDDING) {
            "Cannot place call in phase ${state.phase}"
        }
        require(action.playerIndex == state.currentPlayerIndex) {
            "Not seat ${action.playerIndex}'s turn to bid (expected ${state.currentPlayerIndex})"
        }
        require(action.call in legalCalls(state)) {
            "Call ${action.call} outside legal range ${legalCalls(state)}"
        }

        val updatedCalls = state.calls.toMutableList().apply {
            this[action.playerIndex] = action.call
        }
        val updatedEvents = state.events + GameEvent.CallPlaced(action.playerIndex, action.call)
        val allCalled = updatedCalls.all { it != null }

        return if (allCalled) {
            state.copy(
                phase = GamePhase.PLAYING,
                currentPlayerIndex = state.roundLeaderIndex,
                calls = updatedCalls,
                events = updatedEvents,
            )
        } else {
            val nextSeat = state.ruleSet.direction.advance(state.currentPlayerIndex, state.ruleSet.playerCount)
            state.copy(
                currentPlayerIndex = nextSeat,
                calls = updatedCalls,
                events = updatedEvents,
            )
        }
    }

    private fun applyPlayCard(state: GameState, action: GameAction.PlayCard): GameState {
        require(state.phase == GamePhase.PLAYING) {
            "Cannot play card in phase ${state.phase}"
        }
        require(action.playerIndex == state.currentPlayerIndex) {
            "Not seat ${action.playerIndex}'s turn to play (expected ${state.currentPlayerIndex})"
        }
        val legal = legalMoves(state, action.playerIndex)
        require(action.card in legal) {
            "Illegal move ${action.card.code} for seat ${action.playerIndex}; legal=${legal.map { it.code }}"
        }

        val updatedHands = state.hands.mapIndexed { idx, hand ->
            if (idx == action.playerIndex) hand.filterNot { it == action.card } else hand
        }
        val play = PlayedCard(action.playerIndex, action.card)
        val trickPlays = state.currentTrick.plays + play
        val playedEvent = GameEvent.CardPlayed(
            playerIndex = action.playerIndex,
            card = action.card,
            trickNumber = state.currentTrick.trickNumber,
        )

        if (trickPlays.size < state.ruleSet.playerCount) {
            val nextSeat = state.ruleSet.direction.advance(state.currentPlayerIndex, state.ruleSet.playerCount)
            return state.copy(
                currentPlayerIndex = nextSeat,
                hands = updatedHands,
                currentTrick = state.currentTrick.copy(plays = trickPlays),
                events = state.events + playedEvent,
            )
        }

        val winningPlay = determineTrickWinner(trickPlays)
        val finishedTrick = state.currentTrick.copy(
            plays = trickPlays,
            winnerIndex = winningPlay.playerIndex,
        )
        val updatedTricksWon = state.tricksWon.toMutableList().apply {
            this[winningPlay.playerIndex] = this[winningPlay.playerIndex] + 1
        }
        val completedTricks = state.completedTricks + finishedTrick
        val trickEvent = GameEvent.TrickCompleted(
            trickNumber = finishedTrick.trickNumber,
            winnerIndex = winningPlay.playerIndex,
            winningCard = winningPlay.card,
        )

        val roundFinished = completedTricks.size == state.ruleSet.handSize
        if (!roundFinished) {
            val nextTrick = Trick(
                trickNumber = finishedTrick.trickNumber + 1,
                leaderIndex = winningPlay.playerIndex,
            )
            return state.copy(
                currentPlayerIndex = winningPlay.playerIndex,
                hands = updatedHands,
                tricksWon = updatedTricksWon,
                currentTrick = nextTrick,
                completedTricks = completedTricks,
                events = state.events + playedEvent + trickEvent,
            )
        }

        return finalizeRound(
            state = state,
            updatedHands = updatedHands,
            updatedTricksWon = updatedTricksWon,
            completedTricks = completedTricks,
            finishedTrick = finishedTrick,
            eventsWithTrick = state.events + playedEvent + trickEvent,
        )
    }

    private fun finalizeRound(
        state: GameState,
        updatedHands: List<List<Card>>,
        updatedTricksWon: List<Int>,
        completedTricks: List<Trick>,
        finishedTrick: Trick,
        eventsWithTrick: List<GameEvent>,
    ): GameState {
        val callsInt = state.calls.map { requireNotNull(it) { "Missing call at round end" } }
        val outcomes = callsInt.indices.map { i ->
            state.ruleSet.classifyOutcome(callsInt[i], updatedTricksWon[i])
        }
        val roundScores = callsInt.indices.map { i ->
            state.ruleSet.scoreRound(callsInt[i], updatedTricksWon[i])
        }
        val newTotals = state.cumulativeScores.indices.map { i ->
            roundScore(state.cumulativeScores[i] + roundScores[i])
        }
        val summary = RoundSummary(
            roundNumber = state.roundNumber,
            calls = callsInt,
            tricksWon = updatedTricksWon,
            outcomes = outcomes,
            roundScores = roundScores,
            cumulativeScores = newTotals,
            redealCount = state.redealCount,
        )
        val roundEvent = GameEvent.RoundCompleted(summary)
        val isMatchOver = when (val end = state.ruleSet.gameEndCondition) {
            is GameEndCondition.BestOfRounds -> state.roundNumber >= end.totalRounds
            is GameEndCondition.FirstToPoints -> newTotals.any { it >= end.targetPoints }
        }
        val finalEvents = if (isMatchOver) {
            val maxScore = newTotals.max()
            val winners = newTotals.indices.filter { newTotals[it] == maxScore }
            eventsWithTrick + roundEvent + GameEvent.MatchCompleted(winners, newTotals)
        } else {
            eventsWithTrick + roundEvent
        }

        return state.copy(
            phase = if (isMatchOver) GamePhase.MATCH_OVER else GamePhase.ROUND_OVER,
            hands = updatedHands,
            tricksWon = updatedTricksWon,
            currentTrick = finishedTrick,
            completedTricks = completedTricks,
            cumulativeScores = newTotals,
            roundHistory = state.roundHistory + summary,
            events = finalEvents,
        )
    }

    private fun applyStartNextRound(state: GameState): GameState {
        require(state.phase == GamePhase.ROUND_OVER) {
            "Cannot start next round in phase ${state.phase}"
        }
        val nextLeader = state.ruleSet.direction.advance(state.roundLeaderIndex, state.ruleSet.playerCount)
        return dealRound(
            ruleSet = state.ruleSet,
            seed = state.seed,
            roundNumber = state.roundNumber + 1,
            roundLeaderIndex = nextLeader,
            cumulativeScores = state.cumulativeScores,
            roundHistory = state.roundHistory,
            priorEvents = state.events,
        )
    }

    private fun dealRound(
        ruleSet: RuleSet,
        seed: Long,
        roundNumber: Int,
        roundLeaderIndex: Int,
        cumulativeScores: List<Double>,
        roundHistory: List<RoundSummary>,
        priorEvents: List<GameEvent>,
    ): GameState {
        var attempt = 0
        var hands: List<List<Card>>
        var removed: List<Card>
        while (true) {
            val dealSeed = seed xor (roundNumber.toLong() * ROUND_SALT) xor (attempt.toLong() * REDEAL_SALT)
            val shuffled = DeterministicRng(dealSeed).shuffled(Card.FULL_DECK)
            val dealtCount = ruleSet.handSize * ruleSet.playerCount
            val rawHands = List(ruleSet.playerCount) { p ->
                val start = p * ruleSet.handSize
                shuffled.subList(start, start + ruleSet.handSize).sorted()
            }
            val leftover = shuffled.subList(dealtCount, Card.DECK_SIZE).sorted()
            hands = rawHands
            removed = leftover
            if (!ruleSet.redealEnabled || !needsRedeal(hands) || attempt >= MAX_REDEAL_ATTEMPTS) {
                break
            }
            attempt++
        }

        val dealEvent = GameEvent.RoundDealt(
            roundNumber = roundNumber,
            leaderIndex = roundLeaderIndex,
            removedCards = removed,
            redealCount = attempt,
        )
        return GameState(
            ruleSet = ruleSet,
            seed = seed,
            roundNumber = roundNumber,
            roundLeaderIndex = roundLeaderIndex,
            phase = GamePhase.BIDDING,
            currentPlayerIndex = roundLeaderIndex,
            hands = hands,
            removedCards = removed,
            redealCount = attempt,
            calls = List(ruleSet.playerCount) { null },
            tricksWon = List(ruleSet.playerCount) { 0 },
            currentTrick = Trick(trickNumber = 1, leaderIndex = roundLeaderIndex),
            completedTricks = emptyList(),
            cumulativeScores = cumulativeScores,
            roundHistory = roundHistory,
            events = priorEvents + dealEvent,
        )
    }
}
