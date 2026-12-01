package com.spadewise.explain

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Mental-math round fraction snapped strictly within <= 0.05 (5 percentage points) of exact odds.
 */
data class RoundFractionEstimate(
    val labelEn: String,
    val labelBn: String,
    val labelEs: String,
    val numericValue: Double,
    val outOfTenInt: Int,
) {
    fun label(locale: ExplanationLocale): String = when (locale) {
        ExplanationLocale.BN -> labelBn
        ExplanationLocale.ES -> labelEs
        ExplanationLocale.EN -> labelEn
    }
}

/**
 * Live card-table mental math helpers (zero decimals, zero exponents, round fractions only).
 */
object TableFractionMath {

    private data class FractionAnchor(
        val value: Double,
        val en: String,
        val bn: String,
        val es: String,
        val outOfTen: Int,
    )

    private val ANCHORS = listOf(
        FractionAnchor(0.00, "0 in 10", "১০-এ ০", "0 de 10", 0),
        FractionAnchor(0.05, "less than 1 in 10", "১০-এ ১-এর কম", "menos de 1 de 10", 1),
        FractionAnchor(0.10, "about 1 in 10", "প্রায় ১০-এ ১", "aprox 1 de 10", 1),
        FractionAnchor(0.20, "about 1 in 5", "প্রায় ৫-এ ১", "aprox 1 de 5", 2),
        FractionAnchor(0.25, "about 1 in 4", "প্রায় ৪-এ ১", "aprox 1 de 4", 3),
        FractionAnchor(1.0 / 3.0, "about 1 in 3", "প্রায় ৩-এ ১", "aprox 1 de 3", 3),
        FractionAnchor(0.40, "about 2 in 5", "প্রায় ৫-এ ২", "aprox 2 de 5", 4),
        FractionAnchor(0.50, "about 1 in 2", "প্রায় ২-এ ১", "aprox 1 de 2", 5),
        FractionAnchor(0.60, "about 3 in 5", "প্রায় ৫-এ ৩", "aprox 3 de 5", 6),
        FractionAnchor(2.0 / 3.0, "about 2 in 3", "প্রায় ৩-এ ২", "aprox 2 de 3", 7),
        FractionAnchor(0.75, "about 3 in 4", "প্রায় ৪-এ ৩", "aprox 3 de 4", 8),
        FractionAnchor(0.80, "about 4 in 5", "প্রায় ৫-এ ৪", "aprox 4 de 5", 8),
        FractionAnchor(0.90, "about 9 in 10", "প্রায় ১০-এ ৯", "aprox 9 de 10", 9),
        FractionAnchor(0.95, "more than 9 in 10", "১০-এ ৯-এর বেশি", "más de 9 de 10", 9),
        FractionAnchor(1.00, "sure", "নিশ্চিত", "seguro", 10),
    )

    /**
     * Converts [exactProb] in `0.0..1.0` to the nearest table-friendly round fraction.
     * Guaranteed maximum absolute error <= 0.05 (5 percentage points) across the full `[0, 1]` range,
     * and never returns `"sure"` unless [isProvenCertain] is true or `exactProb >= 0.999`.
     */
    fun toRoundFraction(exactProb: Double, isProvenCertain: Boolean = false): RoundFractionEstimate {
        val p = exactProb.coerceIn(0.0, 1.0)
        val candidates = if (!isProvenCertain && p < 0.999) {
            ANCHORS.dropLast(1)
        } else {
            ANCHORS
        }
        val filtered = if (p > 0.001) {
            candidates.drop(1)
        } else {
            candidates
        }
        val best = filtered.minByOrNull { abs(it.value - p) } ?: ANCHORS.first()
        return RoundFractionEstimate(
            labelEn = best.en,
            labelBn = best.bn,
            labelEs = best.es,
            numericValue = best.value,
            outOfTenInt = best.outOfTen,
        )
    }

    /** Formats [exactProb] as `"about X out of 10"` (integer `0..10`) for beginner Level 2 Step 5. */
    fun toOutOfTenPhrase(exactProb: Double, locale: ExplanationLocale): String {
        val x = (exactProb.coerceIn(0.0, 1.0) * 10.0).roundToInt().coerceIn(0, 10)
        return when (locale) {
            ExplanationLocale.BN -> "প্রায় ১০ বারের মধ্যে $x বার"
            ExplanationLocale.ES -> "aprox $x de cada 10 veces"
            ExplanationLocale.EN -> "about $x out of 10 times"
        }
    }

    /** Returns an integer percentage `0..100` for Level 2 display. */
    fun toWholePercent(exactProb: Double): Int = (exactProb.coerceIn(0.0, 1.0) * 100.0).roundToInt().coerceIn(0, 100)
}
