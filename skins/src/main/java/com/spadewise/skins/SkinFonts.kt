package com.spadewise.skins

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Subsetted SIL OFL font families bundled inside `:skins/src/main/res/font/`.
 */
object SkinFonts {
    val CinzelBold: FontFamily = FontFamily(Font(R.font.cinzel_bold, FontWeight.Bold))
    val CormorantSemiBold: FontFamily = FontFamily(Font(R.font.cormorant_semibold, FontWeight.SemiBold))
    val PlayfairBold: FontFamily = FontFamily(Font(R.font.playfair_bold, FontWeight.Bold))
    val SpaceGroteskBold: FontFamily = FontFamily(Font(R.font.space_grotesk_bold, FontWeight.Bold))
    val SpaceGroteskMedium: FontFamily = FontFamily(Font(R.font.space_grotesk_medium, FontWeight.Medium))
    val JetBrainsMonoBold: FontFamily = FontFamily(Font(R.font.jetbrains_mono_bold, FontWeight.Bold))
    val CrimsonProSemiBold: FontFamily = FontFamily(Font(R.font.crimson_pro_semibold, FontWeight.SemiBold))
    val ChakraPetchBold: FontFamily = FontFamily(Font(R.font.chakra_petch_bold, FontWeight.Bold))

    /** Builds a cohesive ratio-stepped [SkinTypography] from chosen display, index, and body families. */
    fun buildTypography(
        display: FontFamily,
        index: FontFamily,
        body: FontFamily,
        mono: FontFamily = JetBrainsMonoBold,
        indexSizeBoostSp: Float = 0f,
    ): SkinTypography = SkinTypography(
        displayFamily = display,
        indexFamily = index,
        bodyFamily = body,
        monoFamily = mono,
        displayTitle = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.4).sp,
        ),
        screenHeading = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.2).sp,
        ),
        sectionTitle = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.2.sp,
        ),
        bodyPrimary = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        bodySecondary = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = index,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
        ),
        labelSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
        ),
        tabularValue = TextStyle(
            fontFamily = mono,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontFeatureSettings = "tnum",
        ),
        cardIndexRank = TextStyle(
            fontFamily = index,
            fontWeight = FontWeight.Bold,
            fontSize = (15f + indexSizeBoostSp).sp,
            lineHeight = (16f + indexSizeBoostSp).sp,
            letterSpacing = (-0.5).sp,
            fontFeatureSettings = "tnum",
        ),
        cardIndexSuit = TextStyle(
            fontFamily = index,
            fontWeight = FontWeight.Bold,
            fontSize = (12f + indexSizeBoostSp * 0.5f).sp,
            lineHeight = (13f + indexSizeBoostSp * 0.5f).sp,
        ),
        cardHeroRank = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (22f + indexSizeBoostSp).sp,
            lineHeight = (24f + indexSizeBoostSp).sp,
        ),
    )
}
