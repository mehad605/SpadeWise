package com.spadewise.explain

import com.spadewise.engine.Card

/**
 * User-selectable depth of tutor explanations across bidding, card play, trick outcomes,
 * and mid-game rule change notices.
 */
enum class ExplanationLevel {
    /** 1-3 short plain sentences naming actual hand cards and ending with a clear action. */
    QUICK,

    /** 7 numbered beginner steps tracing every number from visible cards + card highlights. */
    EXPLAIN_NEW,

    /** Live card-table mental math: zero decimals, suit counting, round fractions, rules of thumb. */
    TABLE_MATH,
}

/** Where highlighted cards in a [MathStep] live on the table UI. */
enum class CardHighlightSource {
    HAND,
    CURRENT_TRICK,
    PLAYED_CARDS,
}

/** Single step in a Level 2 (Explain Like I'm New) walkthrough or [WorkedDeckExample]. */
data class MathStep(
    val stepNumber: Int,
    val title: String,
    val body: String,
    val formula: String = "",
    val highlightedCards: List<Card> = emptyList(),
    val cardSource: CardHighlightSource = CardHighlightSource.HAND,
)

/** Quick risk badge shown for each candidate play in Level 3 Table Math. */
enum class RiskLabel {
    SAFE,
    RISKY,
    AVOID,
}

/** Candidate play rating using live table math (zero decimals, round fractions only). */
data class TableMathPlayAssessment(
    val card: Card,
    val label: RiskLabel,
    val reason: String,
    val estimatedWinFraction: String,
)

/** Rendered explanation payload for a specific [ExplanationLevel]. */
data class LevelExplanation(
    val level: ExplanationLevel,
    val headline: String,
    val bodyParagraphs: List<String>,
    val actionLine: String,
    val steps: List<MathStep> = emptyList(),
    val playAssessments: List<TableMathPlayAssessment> = emptyList(),
    val rulesOfThumbApplied: List<String> = emptyList(),
)

/** Interactive tooltip reference for a game term appearing in an explanation. */
data class GlossaryTooltipRef(val id: String, val term: String, val oneSentenceDef: String)
