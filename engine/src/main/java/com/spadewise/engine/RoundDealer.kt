package com.spadewise.engine

/**
 * Deterministic deck dealing and weak-hand redeal handling for [GameEngine].
 */
internal object RoundDealer {
    private const val MAX_REDEAL_ATTEMPTS: Int = 16
    private const val ROUND_SALT: Long = 0x517CC1B727220A95L
    private const val REDEAL_SALT: Long = 0x2545F4914F6CDD1DL

    /**
     * Returns true when any dealt hand triggers the standard Call Break redeal criterion
     * (zero Spades or zero honor cards J/Q/K/A).
     */
    fun needsRedeal(hands: List<List<Card>>): Boolean = hands.any { hand ->
        hand.none { it.suit.isTrump } || hand.none { it.rank.isHonor }
    }

    fun dealRound(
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
