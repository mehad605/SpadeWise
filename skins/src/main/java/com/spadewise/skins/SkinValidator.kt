package com.spadewise.skins

import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Result of validating a [SkinDefinition] or the full [SkinRegistry] against Gates G5, G6, and G10.
 */
data class SkinValidationReport(
    val skinId: String,
    val minContrastRatio: Double,
    val minFourColorDeltaE: Double,
    val errors: List<String>,
) {
    /** True when zero contrast, colour, allowlist, or uniqueness errors were found. */
    val isValid: Boolean
        get() = errors.isEmpty()
}

/**
 * Pure Kotlin contrast, 4-colour perceptual separation, face-rule allowlist, and skin-uniqueness validator.
 */
object SkinValidator {
    /** Minimum WCAG AA contrast ratio for normal body and card index text. */
    const val WCAG_AA_TEXT_MIN: Double = 4.5

    /** Minimum WCAG AA non-text contrast for decorative card-back pattern visibility. */
    const val WCAG_NON_TEXT_MIN: Double = 3.0

    /** Minimum CIE76 Lab ΔE separation between every pair of suits in 4-colour deck mode. */
    const val MIN_FOUR_COLOR_DELTA_E: Double = 28.0

    /** Computes WCAG 2.1 relative luminance (`0.0..1.0`) for an opaque sRGB [color]. */
    fun relativeLuminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }

    /** Computes WCAG 2.1 contrast ratio (`1.0..21.0`) between [foreground] and [background]. */
    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /** Computes perceptual CIE Lab ΔE76 distance between two colours for 4-colour distinguishability. */
    fun colorDeltaE(a: Color, b: Color): Double {
        val labA = toLab(a)
        val labB = toLab(b)
        val dL = labA[0] - labB[0]
        val da = labA[1] - labB[1]
        val db = labA[2] - labB[2]
        return sqrt(dL * dL + da * da + db * db)
    }

    /** Validates a single [skin] against WCAG AA contrast, 4-colour separation, and emblem allowlist. */
    fun validateSkin(skin: SkinDefinition): SkinValidationReport {
        val errors = mutableListOf<String>()
        val c = skin.colors
        var minContrast = Double.MAX_VALUE

        fun checkContrast(label: String, fg: Color, bg: Color, required: Double = WCAG_AA_TEXT_MIN) {
            val ratio = contrastRatio(fg, bg)
            if (required >= WCAG_AA_TEXT_MIN && ratio < minContrast) minContrast = ratio
            if (ratio < required) {
                errors += "[${skin.id}] $label contrast ${kotlin.math.round(ratio * 100.0) / 100.0} < $required"
            }
        }

        // Card face suit inks vs card stock (both 2-colour and 4-colour modes)
        checkContrast("spadeInk/cardStock", c.spadeInk, c.cardStock)
        checkContrast("heartInk/cardStock", c.heartInk, c.cardStock)
        checkContrast("diamondInk/cardStock", c.diamondInk, c.cardStock)
        checkContrast("clubInk/cardStock", c.clubInk, c.cardStock)
        checkContrast("4cSpade/cardStock", c.fourColorSpade, c.cardStock)
        checkContrast("4cHeart/cardStock", c.fourColorHeart, c.cardStock)
        checkContrast("4cDiamond/cardStock", c.fourColorDiamond, c.cardStock)
        checkContrast("4cClub/cardStock", c.fourColorClub, c.cardStock)

        // UI text hierarchy vs surfaces & table
        checkContrast("textPrimary/surfaceBase", c.textPrimary, c.surfaceBase)
        checkContrast("textPrimary/surfaceRaised", c.textPrimary, c.surfaceRaised)
        checkContrast("textPrimary/surfaceOverlay", c.textPrimary, c.surfaceOverlay)
        checkContrast("textPrimary/surfaceInset", c.textPrimary, c.surfaceInset)
        checkContrast("textPrimary/tableBase", c.textPrimary, c.tableBase)
        checkContrast("textSecondary/surfaceBase", c.textSecondary, c.surfaceBase)
        checkContrast("textSecondary/surfaceRaised", c.textSecondary, c.surfaceRaised)
        checkContrast("textSecondary/surfaceOverlay", c.textSecondary, c.surfaceOverlay)
        checkContrast("textSecondary/tableBase", c.textSecondary, c.tableBase)
        checkContrast("onAccentPrimary/accentPrimary", c.onAccentPrimary, c.accentPrimary)
        checkContrast("cardBackPattern/cardBackBase", c.cardBackPatternPrimary, c.cardBackBase, WCAG_NON_TEXT_MIN)

        // 4-colour deck pairwise distinguishability
        val fourColors = listOf(
            "spade" to c.fourColorSpade,
            "heart" to c.fourColorHeart,
            "diamond" to c.fourColorDiamond,
            "club" to c.fourColorClub,
        )
        var minDeltaE = Double.MAX_VALUE
        for (i in fourColors.indices) {
            for (j in (i + 1) until fourColors.size) {
                val de = colorDeltaE(fourColors[i].second, fourColors[j].second)
                if (de < minDeltaE) minDeltaE = de
                if (de < MIN_FOUR_COLOR_DELTA_E) {
                    errors += "[${skin.id}] 4-colour ${fourColors[i].first}/${fourColors[j].first} " +
                        "ΔE=${kotlin.math.round(de * 10.0) / 10.0} < $MIN_FOUR_COLOR_DELTA_E"
                }
            }
        }

        // Strict Face Rule: court emblems must be in allowlist and match rank slot
        if (!CourtEmblemAllowlist.isAllowed(skin.courtEmblems.jackEmblemId, CourtRankSlot.JACK)) {
            errors += "[${skin.id}] Jack emblem '${skin.courtEmblems.jackEmblemId}' not allowlisted for J"
        }
        if (!CourtEmblemAllowlist.isAllowed(skin.courtEmblems.queenEmblemId, CourtRankSlot.QUEEN)) {
            errors += "[${skin.id}] Queen emblem '${skin.courtEmblems.queenEmblemId}' not allowlisted for Q"
        }
        if (!CourtEmblemAllowlist.isAllowed(skin.courtEmblems.kingEmblemId, CourtRankSlot.KING)) {
            errors += "[${skin.id}] King emblem '${skin.courtEmblems.kingEmblemId}' not allowlisted for K"
        }

        // Touch target minimum >= 48 dp
        if (skin.sizes.touchTargetMin.value < 48f) {
            errors += "[${skin.id}] touchTargetMin ${skin.sizes.touchTargetMin} < 48.dp"
        }

        return SkinValidationReport(
            skinId = skin.id,
            minContrastRatio = if (minContrast == Double.MAX_VALUE) 0.0 else minContrast,
            minFourColorDeltaE = if (minDeltaE == Double.MAX_VALUE) 0.0 else minDeltaE,
            errors = errors,
        )
    }

    /** Validates uniqueness across all registered [skins] (no duplicate IDs or material+ornament+palette). */
    fun validateCatalog(skins: List<SkinDefinition>): List<String> {
        val errors = mutableListOf<String>()
        if (skins.size < 8) {
            errors += "Catalog must provide at least 8 skins, found ${skins.size}"
        }
        val ids = mutableSetOf<String>()
        val tuples = mutableSetOf<Triple<MaterialKind, OrnamentLanguage, PaletteFamily>>()
        for (skin in skins) {
            if (!ids.add(skin.id)) {
                errors += "Duplicate skin id '${skin.id}'"
            }
            val tuple = Triple(skin.material.kind, skin.ornament.language, skin.paletteFamily)
            if (!tuples.add(tuple)) {
                errors += "Skin '${skin.id}' shares (material, ornament, palette) tuple $tuple"
            }
            errors += validateSkin(skin).errors
        }
        return errors
    }

    private fun toLab(color: Color): DoubleArray {
        fun lin(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.04045) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        val r = lin(color.red)
        val g = lin(color.green)
        val b = lin(color.blue)
        // sRGB to XYZ (D65)
        val x = (r * 0.4124564 + g * 0.3575761 + b * 0.1804375) / 0.95047
        val y = (r * 0.2126729 + g * 0.7151522 + b * 0.0721750) / 1.00000
        val z = (r * 0.0193339 + g * 0.1191920 + b * 0.9503041) / 1.08883
        fun f(t: Double): Double = if (t > 0.008856) cbrt(t) else (7.787 * t) + (16.0 / 116.0)
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return doubleArrayOf(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
    }
}
