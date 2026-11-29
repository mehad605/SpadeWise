package com.spadewise.tutor

import com.spadewise.engine.DeterministicRng
import com.spadewise.engine.PlayDirection
import com.spadewise.engine.RuleSet
import kotlin.math.abs

/**
 * Exact bitmask best-response endgame solver for the final tricks of a Call Bridge round.
 *
 * Given a sampled complete deal and per-opponent policies, opponent plays advance deterministically
 * (branching factor 1) while [focusSeat] searches every strategically distinct legal card to
 * maximize exact [RuleSet.scoreRound] over all remaining tricks — discovering exact endplays,
 * tenace timing, and overtrick-trap avoidances that heuristic playouts miss.
 */
internal object EndgameSolver {
    private const val SUIT_MASK: Long = 0x1FFFL
    private const val RANKS_PER_SUIT: Int = 13
    private const val MAX_SOLVER_NODES: Int = 128

    private class SearchContext(
        val ruleSet: RuleSet,
        val targetCalls: IntArray,
        val seatPolicies: Array<BotPolicy>,
        val focusSeat: Int,
        val myCall: Int,
        val worldSeed: Long,
    ) {
        var nodesVisited: Int = 0
    }

    /**
     * Solves the remainder of the round after [focusSeat] plays [forcedFirstCardId] and returns
     * the total tricks won by [focusSeat] under optimal best-response play.
     */
    @Suppress("LongParameterList")
    fun solveBestResponseTricks(
        ruleSet: RuleSet,
        initialHands: LongArray,
        initialTricksWon: IntArray,
        targetCalls: IntArray,
        seatPolicies: Array<BotPolicy>,
        currentSeatStart: Int,
        trickLeadSuitStart: Int,
        trickWinCardStart: Int,
        trickWinSeatStart: Int,
        trickPlaysCountStart: Int,
        focusSeat: Int,
        forcedFirstCardId: Int,
        worldSeed: Long,
    ): Int {
        val n = ruleSet.playerCount
        val hands = initialHands.copyOf()
        val tricksWon = initialTricksWon.copyOf()
        var remainingAllMask = 0L
        for (p in 0 until n) remainingAllMask = remainingAllMask or hands[p]

        var seat = currentSeatStart
        var leadSuit = trickLeadSuitStart
        var winCard = trickWinCardStart
        var winSeat = trickWinSeatStart
        var playsInTrick = trickPlaysCountStart

        // Apply forcedFirstCardId immediately for focusSeat
        if (forcedFirstCardId >= 0 && seat == focusSeat) {
            val bit = 1L shl forcedFirstCardId
            hands[seat] = hands[seat] xor bit
            remainingAllMask = remainingAllMask xor bit
            if (playsInTrick == 0) {
                leadSuit = forcedFirstCardId / RANKS_PER_SUIT
                winCard = forcedFirstCardId
                winSeat = seat
            } else if (FastPlayout.beats(forcedFirstCardId, winCard, leadSuit)) {
                winCard = forcedFirstCardId
                winSeat = seat
            }
            playsInTrick++
            if (playsInTrick == n) {
                tricksWon[winSeat]++
                seat = winSeat
                leadSuit = -1
                winCard = -1
                winSeat = -1
                playsInTrick = 0
            } else {
                seat = advanceSeat(seat, n, ruleSet.direction)
            }
        }

        val ctx = SearchContext(
            ruleSet = ruleSet,
            targetCalls = targetCalls,
            seatPolicies = seatPolicies,
            focusSeat = focusSeat,
            myCall = targetCalls[focusSeat],
            worldSeed = worldSeed,
        )
        return search(
            ctx = ctx,
            hands = hands,
            tricksWon = tricksWon,
            remainingAllMask = remainingAllMask,
            seatStart = seat,
            leadSuitStart = leadSuit,
            winCardStart = winCard,
            winSeatStart = winSeat,
            playsInTrickStart = playsInTrick,
        )
    }

    @Suppress("LongParameterList")
    private fun search(
        ctx: SearchContext,
        hands: LongArray,
        tricksWon: IntArray,
        remainingAllMask: Long,
        seatStart: Int,
        leadSuitStart: Int,
        winCardStart: Int,
        winSeatStart: Int,
        playsInTrickStart: Int,
    ): Int {
        val n = ctx.ruleSet.playerCount
        var remMask = remainingAllMask
        var seat = seatStart
        var leadSuit = leadSuitStart
        var winCard = winCardStart
        var winSeat = winSeatStart
        var playsInTrick = playsInTrickStart

        // Advance all forced/opponent moves in place until focusSeat faces a genuine choice or round ends.
        while (remMask != 0L) {
            val myHand = hands[seat]
            val legal = FastPlayout.legalMoveMask(myHand, leadSuit, winCard, ctx.ruleSet)
            val isSingleMove = (legal and (legal - 1L)) == 0L

            if (seat == ctx.focusSeat && !isSingleMove) {
                if (ctx.nodesVisited >= MAX_SOLVER_NODES) {
                    return FastPlayout.simulateRound(
                        ruleSet = ctx.ruleSet,
                        initialHands = hands,
                        initialTricksWon = tricksWon,
                        targetCalls = ctx.targetCalls,
                        seatPolicies = ctx.seatPolicies,
                        currentSeatStart = seat,
                        trickLeadSuitStart = leadSuit,
                        trickWinCardStart = winCard,
                        trickWinSeatStart = winSeat,
                        trickPlaysCountStart = playsInTrick,
                        focusSeat = ctx.focusSeat,
                        forcedFirstCardId = -1,
                        rng = DeterministicRng(ctx.worldSeed xor remMask),
                    )
                }
                val othersMask = remMask and myHand.inv()
                val reduced = pruneEquivalentCards(legal, othersMask, leadSuit, winCard)
                return branchFocusSeat(
                    ctx = ctx,
                    hands = hands,
                    tricksWon = tricksWon,
                    remMask = remMask,
                    reducedLegal = reduced,
                    seat = seat,
                    leadSuit = leadSuit,
                    winCard = winCard,
                    winSeat = winSeat,
                    playsInTrick = playsInTrick,
                )
            }

            val chosenCard = if (isSingleMove) {
                java.lang.Long.numberOfTrailingZeros(legal)
            } else {
                val oppSeed = ctx.worldSeed xor (seat.toLong() * 0x517CC1B727220A95L) xor remMask
                PlayoutPolicies.choosePolicyCard(
                    policy = ctx.seatPolicies[seat],
                    legalMask = legal,
                    handMask = myHand,
                    remainingAllMask = remMask,
                    leadSuit = leadSuit,
                    winCard = winCard,
                    playsInTrick = playsInTrick,
                    playerCount = n,
                    tricksWon = tricksWon[seat],
                    targetCall = ctx.targetCalls[seat],
                    overTolerance = ctx.ruleSet.overTolerance,
                    rng = DeterministicRng(oppSeed),
                )
            }

            val bit = 1L shl chosenCard
            hands[seat] = myHand xor bit
            remMask = remMask xor bit
            if (playsInTrick == 0) {
                leadSuit = chosenCard / RANKS_PER_SUIT
                winCard = chosenCard
                winSeat = seat
            } else if (FastPlayout.beats(chosenCard, winCard, leadSuit)) {
                winCard = chosenCard
                winSeat = seat
            }
            playsInTrick++
            if (playsInTrick == n) {
                tricksWon[winSeat]++
                seat = winSeat
                leadSuit = -1
                winCard = -1
                winSeat = -1
                playsInTrick = 0
            } else {
                seat = advanceSeat(seat, n, ctx.ruleSet.direction)
            }
        }
        return tricksWon[ctx.focusSeat]
    }

    @Suppress("LongParameterList")
    private fun branchFocusSeat(
        ctx: SearchContext,
        hands: LongArray,
        tricksWon: IntArray,
        remMask: Long,
        reducedLegal: Long,
        seat: Int,
        leadSuit: Int,
        winCard: Int,
        winSeat: Int,
        playsInTrick: Int,
    ): Int {
        val n = ctx.ruleSet.playerCount
        var bestTricks = -1
        var bestScore = Double.NEGATIVE_INFINITY
        var m = reducedLegal
        while (m != 0L) {
            ctx.nodesVisited++
            val cardId = java.lang.Long.numberOfTrailingZeros(m)
            val bit = 1L shl cardId
            val nextHands = hands.copyOf()
            val nextTricks = tricksWon.copyOf()
            nextHands[seat] = nextHands[seat] xor bit
            val nextRem = remMask xor bit

            var nLead = leadSuit
            var nWinCard = winCard
            var nWinSeat = winSeat
            var nPlays = playsInTrick
            if (nPlays == 0) {
                nLead = cardId / RANKS_PER_SUIT
                nWinCard = cardId
                nWinSeat = seat
            } else if (FastPlayout.beats(cardId, nWinCard, nLead)) {
                nWinCard = cardId
                nWinSeat = seat
            }
            nPlays++
            val nextSeat = if (nPlays == n) {
                nextTricks[nWinSeat]++
                val leader = nWinSeat
                nLead = -1
                nWinCard = -1
                nWinSeat = -1
                nPlays = 0
                leader
            } else {
                advanceSeat(seat, n, ctx.ruleSet.direction)
            }

            val tr = search(
                ctx = ctx,
                hands = nextHands,
                tricksWon = nextTricks,
                remainingAllMask = nextRem,
                seatStart = nextSeat,
                leadSuitStart = nLead,
                winCardStart = nWinCard,
                winSeatStart = nWinSeat,
                playsInTrickStart = nPlays,
            )
            val sc = ctx.ruleSet.scoreRound(ctx.myCall, tr)
            if (isBetterOutcome(sc, tr, bestScore, bestTricks, ctx.myCall)) {
                bestScore = sc
                bestTricks = tr
            }
            m = m and (m - 1L)
        }
        return bestTricks
    }

    private fun isBetterOutcome(score: Double, tricks: Int, bestScore: Double, bestTricks: Int, myCall: Int): Boolean {
        if (bestTricks < 0) return true
        if (score != bestScore) return score > bestScore
        return abs(tricks - myCall) < abs(bestTricks - myCall)
    }

    /**
     * Exact symmetry reduction: within each suit, drops higher cards that are strictly adjacent
     * to a lower legal card with no opponent card (and no current winning card) lying between them.
     */
    internal fun pruneEquivalentCards(legalMask: Long, othersMask: Long, leadSuit: Int, winCard: Int): Long {
        if ((legalMask and (legalMask - 1L)) == 0L) return legalMask
        val winSuit = if (winCard >= 0) winCard / RANKS_PER_SUIT else -1
        val winRank = if (winCard >= 0) winCard % RANKS_PER_SUIT else -1
        var kept = 0L
        for (suit in 0 until 4) {
            val shift = suit * RANKS_PER_SUIT
            var suitLegal = (legalMask ushr shift) and SUIT_MASK
            if (suitLegal == 0L) continue
            var sepMask = (othersMask ushr shift) and SUIT_MASK
            if (suit == winSuit && (suit == leadSuit || suit == 3)) {
                sepMask = sepMask or (1L shl winRank)
            }
            var prevRank = -1
            while (suitLegal != 0L) {
                val r = java.lang.Long.numberOfTrailingZeros(suitLegal)
                val distinct = if (prevRank < 0) {
                    true
                } else {
                    val between = ((1L shl r) - 1L) and ((1L shl (prevRank + 1)) - 1L).inv()
                    (sepMask and between) != 0L
                }
                if (distinct) {
                    kept = kept or (1L shl (shift + r))
                }
                prevRank = r
                suitLegal = suitLegal and (suitLegal - 1L)
            }
        }
        return if (kept != 0L) kept else legalMask
    }

    private fun advanceSeat(seat: Int, n: Int, direction: PlayDirection): Int =
        if (direction == PlayDirection.CLOCKWISE) (seat + 1) % n else (seat - 1 + n) % n
}
