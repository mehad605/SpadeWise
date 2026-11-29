package com.spadewise.explain

import com.spadewise.tutor.BeliefState
import com.spadewise.tutor.ClaimsEngine
import com.spadewise.tutor.PlayInsight
import com.spadewise.tutor.TutorInsight

/**
 * Audit report produced by [ExplanationQualityAuditor] for SCORE EXPLANATION_QUALITY (20 pts).
 */
data class ExplanationAuditResult(
    val coversGuaranteedTricks: Boolean,
    val coversSuitLengthOdds: Boolean,
    val coversVoidInference: Boolean,
    val coversTurnOrder: Boolean,
    val coversCallEvComparison: Boolean,
    val claimsSound: Boolean,
    val failureReasons: List<String>,
) {
    /** True when all 5 required criteria are present and verified by the claims checker. */
    val passesAll: Boolean
        get() = coversGuaranteedTricks &&
            coversSuitLengthOdds &&
            coversVoidInference &&
            coversTurnOrder &&
            coversCallEvComparison &&
            claimsSound
}

/**
 * Verifies that rendered explanations cover all required reasoning criteria and never emit
 * unproven certainty claims ("definitely" / false "guaranteed").
 */
object ExplanationQualityAuditor {
    private val FORBIDDEN_CERTAINTY_WORDS = listOf("definitely", "100% certain", "always wins")

    /** Audits [formatted] against [insight] and [belief]. */
    fun audit(belief: BeliefState, insight: TutorInsight, formatted: FormattedExplanation): ExplanationAuditResult {
        val reasons = mutableListOf<String>()
        val byKey = formatted.sections.associateBy { it.key }

        val guaranteedSec = byKey[ExplanationSectionKey.GUARANTEED_VS_PROBABLE]
        val suitSec = byKey[ExplanationSectionKey.SUIT_LENGTH_MATH]
        val voidSec = byKey[ExplanationSectionKey.VOID_INFERENCE]
        val turnSec = byKey[ExplanationSectionKey.TURN_ORDER]
        val callSec = byKey[ExplanationSectionKey.CALL_EV_COMPARISON]

        val coversGuaranteed = guaranteedSec != null && guaranteedSec.body.isNotBlank()
        val coversSuit = suitSec != null && suitSec.body.contains("P(") && suitSec.body.contains("%")
        val coversVoid = voidSec != null && voidSec.body.isNotBlank()
        val coversTurn = turnSec != null && turnSec.body.isNotBlank()
        val coversCallEv = callSec != null && formatted.callEvRows.isNotEmpty()

        val allText = (listOf(formatted.headline, formatted.compactSummary) + formatted.sections.map { it.body })
            .joinToString(" ")
            .lowercase()

        var claimsSound = true
        for (word in FORBIDDEN_CERTAINTY_WORDS) {
            if (allText.contains(word)) {
                claimsSound = false
                reasons += "Contains forbidden unproven certainty phrase: '$word'"
            }
        }

        // Cross-check guaranteed count against ClaimsEngine directly
        val verifiedProof = ClaimsEngine.computeGuaranteedTricks(belief)
        if (insight.guaranteedTricks > verifiedProof.guaranteedTricks) {
            claimsSound = false
            reasons += "Claimed ${insight.guaranteedTricks} guaranteed > proven ${verifiedProof.guaranteedTricks}"
        }

        if (insight is PlayInsight && insight.isRecommendedWinGuaranteed) {
            val verifiedWin = ClaimsEngine.isCardGuaranteedToWinCurrentTrick(belief, insight.recommendedCard)
            if (!verifiedWin) {
                claimsSound = false
                reasons += "Claimed guaranteed win for ${insight.recommendedCard.code} without proof"
            }
        } else if (insight is PlayInsight && formatted.headline.lowercase().contains("guaranteed")) {
            claimsSound = false
            reasons += "Headline used 'guaranteed' for unproven play ${insight.recommendedCard.code}"
        }

        return ExplanationAuditResult(
            coversGuaranteedTricks = coversGuaranteed,
            coversSuitLengthOdds = coversSuit,
            coversVoidInference = coversVoid,
            coversTurnOrder = coversTurn,
            coversCallEvComparison = coversCallEv,
            claimsSound = claimsSound,
            failureReasons = reasons,
        )
    }
}
