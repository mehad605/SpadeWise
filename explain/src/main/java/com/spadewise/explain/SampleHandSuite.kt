package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.GameEngine
import com.spadewise.engine.GameEvent
import com.spadewise.engine.GamePhase
import com.spadewise.engine.GameState
import com.spadewise.engine.PlayedCard
import com.spadewise.engine.PublicGameView
import com.spadewise.engine.RuleDiffItem
import com.spadewise.engine.RuleSet
import com.spadewise.engine.Trick
import com.spadewise.tutor.TutorEngine
import com.spadewise.tutor.TutorInsight

/**
 * Reusable 8-hand canonical test & council evaluation scenario.
 */
data class SampleHandScenario(
    val index: Int,
    val id: String,
    val title: String,
    val state: GameState,
    val viewerSeat: Int = 0,
) {
    fun publicView(): PublicGameView = GameEngine.publicView(state, viewerSeat)
}

/**
 * Eight deterministic, card-conserving Call Bridge scenarios covering beginners' core questions,
 * tricky edge cases (long side suit, zero spades, void with spades, singleton king, late-game
 * proven void, single legal card), and full 3-level rendering for tests & council review.
 */
object SampleHandSuite {

    val DEFAULT_PLAYER_NAMES: List<String> = listOf("You", "North", "East", "West")

    fun allScenarios(): List<SampleHandScenario> = listOf(
        scenario1TopSpades(),
        scenario2LongDiamonds(),
        scenario3ZeroSpades(),
        scenario4ClubVoidWithSpades(),
        scenario5BalancedWeakHand(),
        scenario6SingletonKing(),
        scenario7LateGameProvenVoid(),
        scenario8SingleLegalCard(),
    )

    /** Renders real output of all 8 hands x all 3 levels plus Worked Example, Cheat Card, Trick & Rule changes. */
    fun renderFullCouncilPacket(
        tutor: TutorEngine = TutorEngine(defaultCallRollouts = 120, defaultPlayWorlds = 100, defaultBudgetMs = 120L),
        locale: ExplanationLocale = ExplanationLocale.EN,
    ): String = buildString {
        appendLine("=== SPADEWISE REAL EXPLANATION OUTPUT PACKET ===")
        appendLine()
        for (scenario in allScenarios()) {
            val view = scenario.publicView()
            val insight = computeInsight(tutor, view, 42_000L + scenario.index)
            appendLine("------------------------------------------------------------")
            appendLine("HAND #${scenario.index}: ${scenario.title} (${scenario.state.phase})")
            appendLine("Viewer hand: ${view.viewerHand.joinToString(" ") { it.shortLabel }}")
            if (view.currentTrick.plays.isNotEmpty()) {
                val trickStr = view.currentTrick.plays.joinToString(", ") {
                    "${DEFAULT_PLAYER_NAMES[it.playerIndex]} ${it.card.shortLabel}"
                }
                appendLine("Current trick: $trickStr")
            }
            for (level in ExplanationLevel.entries) {
                val formatted = ExplanationBuilder.format(insight, DEFAULT_PLAYER_NAMES, locale, level)
                val lv = formatted.viewFor(level)!!
                appendLine("  [Level ${level.ordinal + 1} - ${level.name}]")
                appendLine("    Headline: ${lv.headline}")
                lv.bodyParagraphs.forEach { appendLine("    $it") }
                if (lv.steps.isNotEmpty()) {
                    lv.steps.forEach { s ->
                        val cards = if (s.highlightedCards.isEmpty()) {
                            "none"
                        } else {
                            s.highlightedCards.joinToString(" ") { it.shortLabel }
                        }
                        appendLine("      Step ${s.stepNumber} (${s.title}): ${s.body} [cards: $cards]")
                    }
                }
                if (lv.playAssessments.isNotEmpty()) {
                    lv.playAssessments.forEach { a ->
                        val line = "      Candidate ${a.card.shortLabel} [${a.label.name}] " +
                            "(${a.estimatedWinFraction}): ${a.reason}"
                        appendLine(line)
                    }
                }
                if (lv.rulesOfThumbApplied.isNotEmpty()) {
                    appendLine("      Rules applied: ${lv.rulesOfThumbApplied.joinToString(" | ")}")
                }
                appendLine("    Action: ${lv.actionLine}")
            }
            appendLine()
        }

        val worked = ExplanationBuilder.workedDeckExample(locale)
        appendLine("------------------------------------------------------------")
        appendLine("WORKED EXAMPLE: ${worked.title}")
        worked.steps.forEach { appendLine("  ${it.stepNumber}. ${it.title}: ${it.body}") }

        val cheat = ExplanationBuilder.cheatCard(locale)
        appendLine("------------------------------------------------------------")
        appendLine("CHEAT CARD: ${cheat.title}")
        appendLine("  Formula: ${cheat.suitCountFormula}")
        cheat.rulesOfThumb.forEach { appendLine("  - ${it.title}: ${it.ruleText}") }

        val sampleTrick = allScenarios()[3].state.let { st ->
            Trick(
                trickNumber = 1,
                leaderIndex = 1,
                plays = listOf(
                    PlayedCard(1, Card.parse("AC")),
                    PlayedCard(2, Card.parse("5C")),
                    PlayedCard(3, Card.parse("9C")),
                    PlayedCard(0, Card.parse("KS")),
                ),
                winnerIndex = 0,
            )
        }
        appendLine("------------------------------------------------------------")
        appendLine("TRICK OUTCOME EXAMPLES:")
        for (level in ExplanationLevel.entries) {
            val out = ExplanationBuilder.formatTrickOutcome(
                sampleTrick,
                "You",
                DEFAULT_PLAYER_NAMES,
                level,
                locale,
            )
            appendLine("  [${level.name}] ${out.bodyParagraphs.joinToString(" ")} | Next: ${out.actionLine}")
        }

        appendLine("------------------------------------------------------------")
        appendLine("RULE CHANGE IMPACT EXAMPLES:")
        val sampleDiff = listOf(
            RuleDiffItem(
                fieldName = "Extra limit",
                oldValue = "+3",
                newValue = "+0",
                timing = com.spadewise.engine.RuleChangeTiming.IMMEDIATE,
            ),
        )
        for (level in ExplanationLevel.entries) {
            val out = ExplanationBuilder.formatRuleChangeImpact(
                sampleDiff,
                adviceChanged = true,
                newAdviceSummary = "Play 3S",
                level = level,
                locale = locale,
            )
            appendLine("  [${level.name}] ${out.bodyParagraphs.joinToString(" ")} | Action: ${out.actionLine}")
        }
    }

    fun computeInsight(tutor: TutorEngine, view: PublicGameView, seed: Long): TutorInsight = when (view.phase) {
        GamePhase.BIDDING -> tutor.adviseCall(view, seed)
        GamePhase.PLAYING -> tutor.advisePlay(view, seed)
        else -> error("Unsupported phase ${view.phase}")
    }

    private fun scenario1TopSpades(): SampleHandScenario {
        val myHand = cards("AS", "KS", "QS", "4S", "AH", "JH", "6H", "KD", "8D", "4D", "QC", "7C", "3C")
        val state = buildBiddingState(RuleSet(), myHand)
        return SampleHandScenario(1, "top_spades", "Guaranteed A♠ K♠ Q♠ top Spades", state)
    }

    private fun scenario2LongDiamonds(): SampleHandScenario {
        val myHand = cards("AD", "KD", "QD", "JD", "10D", "9D", "8D", "7D", "5S", "2S", "6H", "5C", "2C")
        val state = buildBiddingState(RuleSet(), myHand)
        return SampleHandScenario(2, "long_diamonds", "A♦ plus 7 other diamonds (trump danger)", state)
    }

    private fun scenario3ZeroSpades(): SampleHandScenario {
        val myHand = cards("AH", "KH", "QH", "7H", "3H", "AD", "JD", "9D", "4D", "KC", "JC", "8C", "5C")
        val rules = RuleSet(redealEnabled = false)
        val state = buildBiddingState(rules, myHand)
        return SampleHandScenario(3, "zero_spades", "Zero Spades (no trump cards)", state)
    }

    private fun scenario4ClubVoidWithSpades(): SampleHandScenario {
        val myHand = cards("KS", "9S", "6S", "3S", "KH", "10H", "7H", "4H", "2H", "QD", "8D", "5D", "2D")
        val trickPlays = listOf(PlayedCard(3, Card.parse("AC")))
        val state = buildPlayingState(
            rules = RuleSet(),
            seat0Hand = myHand,
            calls = listOf(4, 3, 3, 3),
            tricksWon = listOf(0, 0, 0, 0),
            completedTricks = emptyList(),
            currentTrick = Trick(trickNumber = 1, leaderIndex = 3, plays = trickPlays),
        )
        return SampleHandScenario(4, "club_void_with_spades", "Void in Clubs while holding 4 Spades", state)
    }

    private fun scenario5BalancedWeakHand(): SampleHandScenario {
        val myHand = cards("8S", "5S", "2S", "9H", "6H", "3H", "10D", "7D", "4D", "JC", "8C", "5C", "2C")
        val state = buildBiddingState(RuleSet(), myHand)
        return SampleHandScenario(5, "balanced_weak", "Balanced hand with no Aces or Kings", state)
    }

    private fun scenario6SingletonKing(): SampleHandScenario {
        val myHand = cards("KH", "9S", "6S", "3S", "AD", "10D", "7D", "4D", "2D", "QC", "9C", "6C", "3C")
        val state = buildPlayingState(
            rules = RuleSet(),
            seat0Hand = myHand,
            calls = listOf(3, 3, 3, 3),
            tricksWon = listOf(0, 0, 0, 0),
            completedTricks = emptyList(),
            currentTrick = Trick(trickNumber = 1, leaderIndex = 0, plays = emptyList()),
        )
        return SampleHandScenario(6, "singleton_king", "Singleton K♥ lead decision", state)
    }

    private fun scenario7LateGameProvenVoid(): SampleHandScenario {
        val seat0Hand = cards("AH", "KS", "8S", "QD", "9C")
        val completed = listOf(
            // Trick 1: Seat 0 led 2H, Seat 1 played 2C -> Seat 1 proven void in Hearts!
            Trick(
                trickNumber = 1,
                leaderIndex = 0,
                plays = listOf(
                    PlayedCard(0, Card.parse("2H")),
                    PlayedCard(1, Card.parse("2C")),
                    PlayedCard(2, Card.parse("5H")),
                    PlayedCard(3, Card.parse("7H")),
                ),
                winnerIndex = 3,
            ),
            Trick(
                trickNumber = 2,
                leaderIndex = 3,
                plays = listOf(
                    PlayedCard(3, Card.parse("AD")),
                    PlayedCard(0, Card.parse("3D")),
                    PlayedCard(1, Card.parse("4D")),
                    PlayedCard(2, Card.parse("6D")),
                ),
                winnerIndex = 3,
            ),
            Trick(
                trickNumber = 3,
                leaderIndex = 3,
                plays = listOf(
                    PlayedCard(3, Card.parse("AC")),
                    PlayedCard(0, Card.parse("3C")),
                    PlayedCard(1, Card.parse("4C")),
                    PlayedCard(2, Card.parse("6C")),
                ),
                winnerIndex = 3,
            ),
            Trick(
                trickNumber = 4,
                leaderIndex = 3,
                plays = listOf(
                    PlayedCard(3, Card.parse("AS")),
                    PlayedCard(0, Card.parse("2S")),
                    PlayedCard(1, Card.parse("3S")),
                    PlayedCard(2, Card.parse("4S")),
                ),
                winnerIndex = 3,
            ),
            Trick(
                trickNumber = 5,
                leaderIndex = 3,
                plays = listOf(
                    PlayedCard(3, Card.parse("KD")),
                    PlayedCard(0, Card.parse("2D")),
                    PlayedCard(1, Card.parse("5D")),
                    PlayedCard(2, Card.parse("7D")),
                ),
                winnerIndex = 3,
            ),
            Trick(
                trickNumber = 6,
                leaderIndex = 3,
                plays = listOf(
                    PlayedCard(3, Card.parse("KC")),
                    PlayedCard(0, Card.parse("5C")),
                    PlayedCard(1, Card.parse("7C")),
                    PlayedCard(2, Card.parse("8C")),
                ),
                winnerIndex = 3,
            ),
            Trick(
                trickNumber = 7,
                leaderIndex = 3,
                plays = listOf(
                    PlayedCard(3, Card.parse("KH")),
                    PlayedCard(0, Card.parse("3H")),
                    PlayedCard(1, Card.parse("4S")),
                    PlayedCard(2, Card.parse("4H")),
                ),
                winnerIndex = 1,
            ),
            Trick(
                trickNumber = 8,
                leaderIndex = 1,
                plays = listOf(
                    PlayedCard(1, Card.parse("QS")),
                    PlayedCard(2, Card.parse("5S")),
                    PlayedCard(3, Card.parse("6S")),
                    PlayedCard(0, Card.parse("7S")),
                ),
                winnerIndex = 1,
            ),
        )
        // Fix duplicate 4S between Trick 4 & Trick 7 -> replace Trick 4 seat 2 with 9S
        val cleanCompleted = completed.toMutableList()
        cleanCompleted[3] = Trick(
            trickNumber = 4,
            leaderIndex = 3,
            plays = listOf(
                PlayedCard(3, Card.parse("AS")),
                PlayedCard(0, Card.parse("2S")),
                PlayedCard(1, Card.parse("3S")),
                PlayedCard(2, Card.parse("9S")),
            ),
            winnerIndex = 3,
        )
        val state = buildPlayingState(
            rules = RuleSet(),
            seat0Hand = seat0Hand,
            calls = listOf(3, 2, 2, 5),
            tricksWon = listOf(0, 2, 0, 6),
            completedTricks = cleanCompleted,
            currentTrick = Trick(trickNumber = 9, leaderIndex = 0, plays = emptyList()),
        )
        return SampleHandScenario(
            7,
            "late_game_proven_void",
            "Late game (32 cards played, Seat 1 proven void in Hearts)",
            state,
        )
    }

    private fun scenario8SingleLegalCard(): SampleHandScenario {
        val myHand = cards("QC", "KS", "7S", "4S", "AH", "10H", "5H", "2H", "AD", "10D", "6D", "3D", "9H")
        val trickPlays = listOf(PlayedCard(3, Card.parse("9C")))
        val state = buildPlayingState(
            rules = RuleSet(),
            seat0Hand = myHand,
            calls = listOf(3, 3, 3, 3),
            tricksWon = listOf(0, 0, 0, 0),
            completedTricks = emptyList(),
            currentTrick = Trick(trickNumber = 1, leaderIndex = 3, plays = trickPlays),
        )
        return SampleHandScenario(8, "single_legal_card", "Only one legal card (Q♣)", state)
    }

    private fun buildBiddingState(rules: RuleSet, seat0Hand: List<Card>): GameState {
        val remaining = Card.FULL_DECK.filterNot { it in seat0Hand }
        val handSize = rules.handSize
        val hands = List(4) { seat ->
            if (seat == 0) {
                seat0Hand.sorted()
            } else {
                val start = (seat - 1) * handSize
                remaining.subList(start, start + handSize).sorted()
            }
        }
        return GameState(
            ruleSet = rules.copy(gameEndCondition = GameEndCondition.BestOfRounds(3)),
            seed = 777L,
            roundNumber = 1,
            roundLeaderIndex = 0,
            phase = GamePhase.BIDDING,
            currentPlayerIndex = 0,
            hands = hands,
            removedCards = emptyList(),
            redealCount = 0,
            calls = listOf(null, null, null, null),
            tricksWon = listOf(0, 0, 0, 0),
            currentTrick = Trick(trickNumber = 1, leaderIndex = 0),
            completedTricks = emptyList(),
            cumulativeScores = listOf(0.0, 0.0, 0.0, 0.0),
            roundHistory = emptyList(),
            events = listOf(GameEvent.RoundDealt(1, 0, emptyList(), 0)),
        )
    }

    private fun buildPlayingState(
        rules: RuleSet,
        seat0Hand: List<Card>,
        calls: List<Int>,
        tricksWon: List<Int>,
        completedTricks: List<Trick>,
        currentTrick: Trick,
    ): GameState {
        val used = buildSet {
            addAll(seat0Hand)
            completedTricks.forEach { t -> t.plays.forEach { add(it.card) } }
            currentTrick.plays.forEach { add(it.card) }
        }
        val remaining = Card.FULL_DECK.filterNot { it in used }
        val targetTotalPlayedBeforeCurrent = completedTricks.size
        val alreadyPlayedInCurrent = currentTrick.plays.map { it.playerIndex }.toSet()
        val handSizes = (0 until 4).map { seat ->
            if (seat == 0) {
                seat0Hand.size
            } else {
                rules.handSize - targetTotalPlayedBeforeCurrent - (if (seat in alreadyPlayedInCurrent) 1 else 0)
            }
        }
        var offset = 0
        val hands = (0 until 4).map { seat ->
            if (seat == 0) {
                seat0Hand.sorted()
            } else {
                val sz = handSizes[seat]
                val slice = remaining.subList(offset, offset + sz).sorted()
                offset += sz
                slice
            }
        }
        return GameState(
            ruleSet = rules,
            seed = 888L,
            roundNumber = 1,
            roundLeaderIndex = 0,
            phase = GamePhase.PLAYING,
            currentPlayerIndex = 0,
            hands = hands,
            removedCards = emptyList(),
            redealCount = 0,
            calls = calls,
            tricksWon = tricksWon,
            currentTrick = currentTrick,
            completedTricks = completedTricks,
            cumulativeScores = listOf(0.0, 0.0, 0.0, 0.0),
            roundHistory = emptyList(),
            events = emptyList(),
        )
    }

    private fun cards(vararg codes: String): List<Card> = codes.map(Card::parse)
}
