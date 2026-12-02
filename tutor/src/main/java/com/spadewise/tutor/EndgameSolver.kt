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
    private const val MAX_SOLVER_NODES: Int = 1536

    private class SearchContext(
        val ruleSet: RuleSet,
        val targetCalls: IntArray,
        val seatPolicies: Array<BotPolicy>,
        val focusSeat: Int,
        val myCall: Int,
        val worldSeed: Long,
    ) {
        var nodesVisited: Int = 0
        val transTable: HashMap<Long, Int> = HashMap(256)
    }

    private class Cursor(
        val hands: LongArray,
        val tricksWon: IntArray,
        var remMask: Long,
        var seat: Int,
        var leadSuit: Int,
        var winCard: Int,
        var winSeat: Int,
        var playsInTrick: Int,
    ) {
        fun copy(): Cursor = Cursor(
            hands = hands.copyOf(),
            tricksWon = tricksWon.copyOf(),
            remMask = remMask,
            seat = seat,
            leadSuit = leadSuit,
            winCard = winCard,
            winSeat = winSeat,
            playsInTrick = playsInTrick,
        )

        fun applyCard(cardId: Int, ruleSet: RuleSet) {
            val bit = 1L shl cardId
            hands[seat] = hands[seat] xor bit
            remMask = remMask xor bit
            if (playsInTrick == 0) {
                leadSuit = cardId / RANKS_PER_SUIT
                winCard = cardId
                winSeat = seat
            } else if (FastPlayout.beats(cardId, winCard, leadSuit)) {
                winCard = cardId
                winSeat = seat
            }
            playsInTrick++
            val n = ruleSet.playerCount
            if (playsInTrick == n) {
                tricksWon[winSeat]++
                seat = winSeat
                leadSuit = -1
                winCard = -1
                winSeat = -1
                playsInTrick = 0
            } else {
                seat = if (ruleSet.direction == PlayDirection.CLOCKWISE) (seat + 1) % n else (seat - 1 + n) % n
            }
        }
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
        var remainingAllMask = 0L
        for (p in 0 until ruleSet.playerCount) remainingAllMask = remainingAllMask or initialHands[p]
        val cursor = Cursor(
            hands = initialHands.copyOf(),
            tricksWon = initialTricksWon.copyOf(),
            remMask = remainingAllMask,
            seat = currentSeatStart,
            leadSuit = trickLeadSuitStart,
            winCard = trickWinCardStart,
            winSeat = trickWinSeatStart,
            playsInTrick = trickPlaysCountStart,
        )
        if (forcedFirstCardId >= 0 && cursor.seat == focusSeat) {
            cursor.applyCard(forcedFirstCardId, ruleSet)
        }
        val ctx = SearchContext(
            ruleSet = ruleSet,
            targetCalls = targetCalls,
            seatPolicies = seatPolicies,
            focusSeat = focusSeat,
            myCall = targetCalls[focusSeat],
            worldSeed = worldSeed,
        )
        return search(ctx, cursor)
    }

    private fun search(ctx: SearchContext, cur: Cursor): Int {
        val n = ctx.ruleSet.playerCount
        while (cur.remMask != 0L) {
            val myHand = cur.hands[cur.seat]
            val legal = FastPlayout.legalMoveMask(myHand, cur.leadSuit, cur.winCard, ctx.ruleSet)
            val isSingleMove = (legal and (legal - 1L)) == 0L

            if (cur.seat == ctx.focusSeat && !isSingleMove) {
                if (ctx.nodesVisited >= MAX_SOLVER_NODES) {
                    return FastPlayout.simulateRound(
                        ruleSet = ctx.ruleSet,
                        initialHands = cur.hands,
                        initialTricksWon = cur.tricksWon,
                        targetCalls = ctx.targetCalls,
                        seatPolicies = ctx.seatPolicies,
                        currentSeatStart = cur.seat,
                        trickLeadSuitStart = cur.leadSuit,
                        trickWinCardStart = cur.winCard,
                        trickWinSeatStart = cur.winSeat,
                        trickPlaysCountStart = cur.playsInTrick,
                        focusSeat = ctx.focusSeat,
                        forcedFirstCardId = -1,
                        rng = DeterministicRng(ctx.worldSeed xor cur.remMask),
                    )
                }
                val stateKey = stateHash(cur, ctx.focusSeat)
                ctx.transTable[stateKey]?.let { return it }
                val othersMask = cur.remMask and myHand.inv()
                val reduced = pruneEquivalentCards(legal, othersMask, cur.leadSuit, cur.winCard)
                val result = branchFocusSeat(ctx, cur, reduced)
                ctx.transTable[stateKey] = result
                return result
            }

            val chosenCard = if (isSingleMove) {
                legal.countTrailingZeroBits()
            } else {
                val oppSeed = ctx.worldSeed xor (cur.seat.toLong() * 0x517CC1B727220A95L) xor cur.remMask
                PlayoutPolicies.choosePolicyCard(
                    policy = ctx.seatPolicies[cur.seat],
                    legalMask = legal,
                    handMask = myHand,
                    remainingAllMask = cur.remMask,
                    leadSuit = cur.leadSuit,
                    winCard = cur.winCard,
                    playsInTrick = cur.playsInTrick,
                    playerCount = n,
                    tricksWon = cur.tricksWon[cur.seat],
                    targetCall = ctx.targetCalls[cur.seat],
                    overTolerance = ctx.ruleSet.overTolerance,
                    rng = DeterministicRng(oppSeed),
                )
            }
            cur.applyCard(chosenCard, ctx.ruleSet)
        }
        return cur.tricksWon[ctx.focusSeat]
    }

    private fun branchFocusSeat(ctx: SearchContext, cur: Cursor, reducedLegal: Long): Int {
        var bestTricks = -1
        var bestScore = Double.NEGATIVE_INFINITY
        var m = reducedLegal
        while (m != 0L) {
            ctx.nodesVisited++
            val cardId = m.countTrailingZeroBits()
            val next = cur.copy()
            next.applyCard(cardId, ctx.ruleSet)
            val tr = search(ctx, next)
            val sc = ctx.ruleSet.scoreRound(ctx.myCall, tr)
            if (isBetterOutcome(sc, tr, bestScore, bestTricks, ctx.myCall)) {
                bestScore = sc
                bestTricks = tr
            }
            m = m and (m - 1L)
        }
        return bestTricks
    }

    private fun stateHash(cur: Cursor, focusSeat: Int): Long {
        var h = cur.remMask * -7046029254386353131L
        h = (h xor cur.seat.toLong()) * 0x517CC1B727220A95L
        h = (h xor (cur.leadSuit + 2).toLong()) * 0x2545F4914F6CDD1DL
        h = (h xor (cur.winCard + 2).toLong()) * 0x517CC1B727220A95L
        h = h xor cur.tricksWon[focusSeat].toLong()
        return h xor (h ushr 31)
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
                val r = suitLegal.countTrailingZeroBits()
                val distinct = if (prevRank < 0) {
                    true
                } else {
                    val between = ((1L shl r) - 1L) and ((1L shl (prevRank + 1)) - 1L).inv()
                    (sepMask and between) != 0L
                }
                if (distinct) kept = kept or (1L shl (shift + r))
                prevRank = r
                suitLegal = suitLegal and (suitLegal - 1L)
            }
        }
        return if (kept != 0L) kept else legalMask
    }
}
