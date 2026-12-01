package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.GamePhase
import com.spadewise.engine.PlayedCard
import com.spadewise.engine.RuleChangeTiming
import com.spadewise.engine.RuleDiffItem
import com.spadewise.engine.Trick
import com.spadewise.tutor.BeliefState
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.ProbabilityMath
import com.spadewise.tutor.TutorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class ExplanationLevelsAndMathTest {

    private val latinAbbrevRegex = Regex("""\b(e\.g\.|i\.e\.|etc\.|vs\.|approx\.)""", RegexOption.IGNORE_CASE)
    private val decimalNumberRegex = Regex("""\b\d+\.\d+\b""")
    private val bannedIdioms = listOf(
        "duck",
        "ruff",
        "slough",
        "ballpark",
        "spot on",
        "hands down",
        "long shot",
        "cash in",
        "bleed",
        "out of the woods",
    )

    @Test
    fun `worked deck example matches exact 1 in 52 and 1 in 42 combinatorics`() {
        assertEquals(1.0 / 52.0, WorkedDeckExample.exactDrawChance(), 1e-12)
        assertEquals(1.0 / ProbabilityMath.comb(52, 1), WorkedDeckExample.exactDrawChance(), 1e-12)
        assertEquals(1.0 / 42.0, WorkedDeckExample.exactAfterSeeingTenChance(), 1e-12)
        assertEquals(1.0 / ProbabilityMath.comb(42, 1), WorkedDeckExample.exactAfterSeeingTenChance(), 1e-12)

        for (locale in listOf(ExplanationLocale.EN, ExplanationLocale.BN)) {
            val example = ExplanationBuilder.workedDeckExample(locale)
            assertEquals(4, example.suitRows.size)
            assertTrue(example.suitRows.all { it.second.size == 13 })
            assertEquals(1, example.baseNumerator)
            assertEquals(52, example.baseDenominator)
            assertEquals(42, example.followUpDenominator)
            assertEquals(7, example.steps.size)
            assertTrue(example.steps.any { it.body.contains("52") || it.body.contains("৫২") })
            assertTrue(example.steps.any { it.body.contains("42") || it.body.contains("৪২") })
            if (locale == ExplanationLocale.EN) {
                assertEquals("Suppose 10 cards are already seen", example.steps[5].title)
            }
        }
    }

    @Test
    fun `table math round fractions stay within 5 percentage points across full 0 to 100 percent sweep`() {
        for (permille in 0..1000) {
            val p = permille / 1000.0
            val est = TableFractionMath.toRoundFraction(p, isProvenCertain = false)
            assertTrue(
                "Error ${abs(est.numericValue - p)} exceeded 0.05 at p=$p (${est.labelEn})",
                abs(est.numericValue - p) <= 0.05 + 1e-9,
            )
            if (p < 0.999) {
                assertNotEquals("Must not claim sure for unproven p=$p", "sure", est.labelEn)
            }
        }
    }

    @Test
    fun `all 8 sample hands pass math accuracy, 3-level uniqueness, Quick word limits, and Table Math constraints`() {
        val scenarios = SampleHandSuite.allScenarios()
        assertEquals(8, scenarios.size)
        val tutor = TutorEngine(defaultCallRollouts = 120, defaultPlayWorlds = 100, defaultBudgetMs = 120L)

        scenarios.forEach { scenario ->
            verify52CardConservation(scenario)
            val view = scenario.publicView()
            val belief = BeliefState.fromPublicView(view)
            val insight = SampleHandSuite.computeInsight(tutor, view, 42_000L + scenario.index)

            // Verify exact combinatorics alignment for any suit without cross-suit constraints
            val noOtherVoids = belief.provenOpponentVoids().isEmpty()
            if (noOtherVoids) {
                val activeSizes = (0 until view.ruleSet.playerCount)
                    .filter { it != view.viewerIndex && belief.handSizes[it] > 0 }
                    .map { belief.handSizes[it] }
                    .toIntArray()
                insight.suitOdds.forEach { odds ->
                    val exactVoid = ProbabilityMath.exactProbAtLeastOneVoid(
                        odds.unseenRemainingCount,
                        belief.unseenCards.size,
                        activeSizes,
                    )
                    assertEquals(
                        "Suit ${odds.suit} void prob mismatch on Hand #${scenario.index}",
                        exactVoid,
                        odds.probSomeoneVoid,
                        1e-9,
                    )
                }
            }

            val formattedQuick = ExplanationBuilder.format(
                insight,
                SampleHandSuite.DEFAULT_PLAYER_NAMES,
                ExplanationLocale.EN,
                ExplanationLevel.QUICK,
            )
            val quick = formattedQuick.quickView!!
            val explainNew = formattedQuick.explainNewView!!
            val tableMath = formattedQuick.tableMathView!!

            // All 3 levels must produce distinct text
            val qText = (quick.bodyParagraphs + quick.actionLine).joinToString(" ")
            val eText = explainNew.steps.joinToString(" ") { "${it.title}: ${it.body}" }
            val tText = (tableMath.bodyParagraphs + tableMath.actionLine).joinToString(" ")
            assertNotEquals(qText, eText)
            assertNotEquals(qText, tText)
            assertNotEquals(eText, tText)

            // Level 1 checks: <= 3 sentences, EVERY sentence < 20 words, no Latin abbrevs, no idioms
            verifyQuickLevelConstraints("Hand #${scenario.index}", quick, isBidOrPlay = true)

            // Level 2 checks: exactly 7 numbered steps 1..7, visible card highlights present
            assertEquals("Hand #${scenario.index} must have 7 steps", 7, explainNew.steps.size)
            assertEquals((1..7).toList(), explainNew.steps.map { it.stepNumber })
            assertTrue(
                "Hand #${scenario.index} Level 2 must highlight real visible cards",
                explainNew.steps.count { it.highlightedCards.isNotEmpty() } >= 4,
            )

            // Level 3 checks: zero decimals, round fractions <= 5pp error, Safe/Risky/Avoid, best move intact
            verifyTableMathConstraints("Hand #${scenario.index}", insight, tableMath)

            val allLevelText = listOf(
                quick.headline,
                qText,
                explainNew.headline,
                eText,
                explainNew.steps.joinToString(" ") { it.formula },
                explainNew.actionLine,
                tableMath.headline,
                tText,
                tableMath.rulesOfThumbApplied.joinToString(" "),
                tableMath.playAssessments.joinToString(" ") { it.reason },
            ).joinToString(" ")
            val redundantSuitCards = listOf("Spades cards", "Hearts cards", "Diamonds cards", "Clubs cards")
            for (badPhrase in redundantSuitCards) {
                assertFalse(
                    "Hand #${scenario.index} must not contain '$badPhrase'",
                    allLevelText.contains(badPhrase, ignoreCase = true),
                )
            }

            if (scenario.index == 4) {
                assertTrue(
                    "Hand #4 Level 1 must explain trump Spade inline: '$qText'",
                    qText.contains("trump Spade"),
                )
                val threeSpades = tableMath.playAssessments.first { it.card == Card.parse("3S") }
                assertEquals(RiskLabel.RISKY, threeSpades.label)
                assertTrue(threeSpades.reason.contains("Lower trump backup"))
            }
        }

        // Write rendered packet for Phase 3 council verification
        val reportFile = File("build/reports/sample-hands-rendered.txt")
        reportFile.parentFile.mkdirs()
        reportFile.writeText(SampleHandSuite.renderFullCouncilPacket(tutor, ExplanationLocale.EN))
        assertTrue(reportFile.exists() && reportFile.length() > 2_000L)
    }

    @Test
    fun `trick outcome, rule change impact, and 12-term glossary work across all 3 levels`() {
        val trick = Trick(
            trickNumber = 3,
            leaderIndex = 1,
            plays = listOf(
                PlayedCard(1, Card.parse("AC")),
                PlayedCard(2, Card.parse("5C")),
                PlayedCard(3, Card.parse("9C")),
                PlayedCard(0, Card.parse("KS")),
            ),
            winnerIndex = 0,
        )
        val names = SampleHandSuite.DEFAULT_PLAYER_NAMES
        val trickLevels = ExplanationLevel.entries.map { lvl ->
            ExplanationBuilder.formatTrickOutcome(trick, "You", names, lvl, ExplanationLocale.EN)
        }
        assertEquals(3, trickLevels.map { it.bodyParagraphs + it.actionLine }.toSet().size)
        verifyQuickLevelConstraints("Trick outcome", trickLevels[0], isBidOrPlay = false)
        assertEquals(7, trickLevels[1].steps.size)
        val trickT3Text = (trickLevels[2].bodyParagraphs + trickLevels[2].actionLine).joinToString(" ")
        assertFalse(decimalNumberRegex.containsMatchIn(trickT3Text))

        val diffs = listOf(RuleDiffItem("Extra limit", "+3", "+1", RuleChangeTiming.IMMEDIATE))
        val ruleLevels = ExplanationLevel.entries.map { lvl ->
            ExplanationBuilder.formatRuleChangeImpact(
                diffs,
                adviceChanged = true,
                newAdviceSummary = "3S",
                level = lvl,
                locale = ExplanationLocale.EN,
            )
        }
        assertEquals(3, ruleLevels.map { it.bodyParagraphs + it.actionLine }.toSet().size)
        verifyQuickLevelConstraints("Rule change", ruleLevels[0], isBidOrPlay = false)
        assertEquals(7, ruleLevels[1].steps.size)
        val ruleT3Text = (ruleLevels[2].bodyParagraphs + ruleLevels[2].actionLine).joinToString(" ")
        assertFalse(decimalNumberRegex.containsMatchIn(ruleT3Text))

        // 12 glossary terms check
        val requiredIds = setOf(
            "trump", "trick", "bid", "lead", "follow_suit", "void",
            "overtrump", "discard", "singleton", "honors", "tolerance", "bust",
        )
        val enIds = ExplanationBuilder.glossary(ExplanationLocale.EN).map { it.id }.toSet()
        val bnIds = ExplanationBuilder.glossary(ExplanationLocale.BN).map { it.id }.toSet()
        assertTrue("Missing EN glossary ids: ${requiredIds - enIds}", enIds.containsAll(requiredIds))
        assertTrue("Missing BN glossary ids: ${requiredIds - bnIds}", bnIds.containsAll(requiredIds))
        assertTrue(ExplanationBuilder.cheatCard(ExplanationLocale.EN).rulesOfThumb.size >= 8)
    }

    private fun verifyQuickLevelConstraints(label: String, quick: LevelExplanation, isBidOrPlay: Boolean) {
        val allSentences = (quick.bodyParagraphs + quick.actionLine)
            .flatMap { it.split(Regex("[.!?]+")) }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        assertTrue("$label Quick should be 1-3 short sentences, got ${allSentences.size}", allSentences.size in 1..3)
        for (sentence in allSentences) {
            val words = sentence.split(Regex("""\s+""")).filter { it.isNotBlank() }
            assertTrue(
                "$label sentence has ${words.size} words (>= 20): '$sentence'",
                words.size < 20,
            )
        }
        val joined = allSentences.joinToString(" ")
        assertFalse("$label contains Latin abbreviation: '$joined'", latinAbbrevRegex.containsMatchIn(joined))
        for (idiom in bannedIdioms) {
            assertFalse("$label contains banned idiom '$idiom': '$joined'", joined.lowercase().contains(idiom))
        }
        if (isBidOrPlay) {
            assertTrue(
                "$label action line must start with Call or Play: '${quick.actionLine}'",
                quick.actionLine.startsWith("Call ") || quick.actionLine.startsWith("Play "),
            )
            assertTrue(
                "$label action line must contain 'because': '${quick.actionLine}'",
                quick.actionLine.contains("because"),
            )
        }
    }

    private fun verifyTableMathConstraints(
        label: String,
        insight: com.spadewise.tutor.TutorInsight,
        tableMath: LevelExplanation,
    ) {
        val allText = buildList {
            add(tableMath.headline)
            addAll(tableMath.bodyParagraphs)
            add(tableMath.actionLine)
            addAll(tableMath.rulesOfThumbApplied)
            tableMath.playAssessments.forEach { add("${it.estimatedWinFraction} ${it.reason}") }
        }.joinToString(" ")

        assertFalse("$label Level 3 must have zero decimals: '$allText'", decimalNumberRegex.containsMatchIn(allText))
        assertFalse("$label Level 3 must not contain C(n,k)", allText.contains("C("))
        assertFalse("$label Level 3 must not contain exponents", allText.contains("^"))

        // Verify <= 5pp error on key round fractions
        when (insight) {
            is CallInsight -> {
                val chosen = insight.callEvTable.first { it.call == insight.recommendedCall }
                val makeEst = TableFractionMath.toRoundFraction(chosen.makeProbability, chosen.makeProbability >= 0.999)
                assertTrue(abs(makeEst.numericValue - chosen.makeProbability) <= 0.05 + 1e-9)
            }
            is PlayInsight -> {
                assertEquals(insight.topCandidates.size, tableMath.playAssessments.size)
                val bestAssessment = tableMath.playAssessments.first()
                assertEquals(insight.recommendedCard, bestAssessment.card)
                assertNotEquals(RiskLabel.AVOID, bestAssessment.label)
                insight.topCandidates.forEach { cand ->
                    val est = TableFractionMath.toRoundFraction(
                        cand.winCurrentTrickProbability,
                        cand.isGuaranteedTrickWin,
                    )
                    assertTrue(abs(est.numericValue - cand.winCurrentTrickProbability) <= 0.05 + 1e-9)
                }
            }
        }
    }

    private fun verify52CardConservation(scenario: SampleHandScenario) {
        val seen = BooleanArray(Card.DECK_SIZE)
        var count = 0
        fun mark(c: Card) {
            assertFalse("Duplicate card ${c.code} in scenario ${scenario.id}", seen[c.id])
            seen[c.id] = true
            count++
        }
        scenario.state.hands.forEach { it.forEach(::mark) }
        scenario.state.removedCards.forEach(::mark)
        scenario.state.completedTricks.forEach { it.plays.forEach { p -> mark(p.card) } }
        if (scenario.state.phase == GamePhase.PLAYING) {
            scenario.state.currentTrick.plays.forEach { mark(it.card) }
        }
        assertEquals("Card conservation failed in scenario ${scenario.id}", Card.DECK_SIZE, count)
    }
}
