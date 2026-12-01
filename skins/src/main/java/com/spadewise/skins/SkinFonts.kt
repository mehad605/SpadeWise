package com.spadewise.skins

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Subsetted SIL OFL font families bundled inside `:skins/src/main/res/font/`.
 */
object SkinFonts {
    val CinzelBold: FontFamily = PlatformSkinFonts.CinzelBold
    val CormorantSemiBold: FontFamily = PlatformSkinFonts.CormorantSemiBold
    val PlayfairBold: FontFamily = PlatformSkinFonts.PlayfairBold
    val SpaceGroteskBold: FontFamily = PlatformSkinFonts.SpaceGroteskBold
    val SpaceGroteskMedium: FontFamily = PlatformSkinFonts.SpaceGroteskMedium
    val JetBrainsMonoBold: FontFamily = PlatformSkinFonts.JetBrainsMonoBold
    val CrimsonProSemiBold: FontFamily = PlatformSkinFonts.CrimsonProSemiBold
    val ChakraPetchBold: FontFamily = PlatformSkinFonts.ChakraPetchBold
    val NotoBengali: FontFamily = PlatformSkinFonts.NotoBengali

    /**
     * Adapts [base] typography for Bangla script with native Noto Sans Bengali UI glyphs
     * and generous line-heights for Bangla vowel matras & conjuncts, while preserving bespoke
     * deck fonts on playing-card corner indices.
     */
    fun bengaliTypography(
        base: SkinTypography,
        bengaliFamily: FontFamily = NotoBengali,
    ): SkinTypography = base.copy(
        displayFamily = bengaliFamily,
        bodyFamily = bengaliFamily,
        displayTitle = base.displayTitle.copy(
            fontFamily = bengaliFamily,
            lineHeight = 36.sp,
            letterSpacing = 0.sp,
        ),
        screenHeading = base.screenHeading.copy(
            fontFamily = bengaliFamily,
            lineHeight = 30.sp,
            letterSpacing = 0.sp,
        ),
        sectionTitle = base.sectionTitle.copy(
            fontFamily = bengaliFamily,
            lineHeight = 24.sp,
            letterSpacing = 0.sp,
        ),
        bodyPrimary = base.bodyPrimary.copy(
            fontFamily = bengaliFamily,
            lineHeight = 24.sp,
        ),
        bodySecondary = base.bodySecondary.copy(
            fontFamily = bengaliFamily,
            lineHeight = 22.sp,
        ),
        labelMedium = base.labelMedium.copy(
            fontFamily = bengaliFamily,
            lineHeight = 20.sp,
        ),
        labelSmall = base.labelSmall.copy(
            fontFamily = bengaliFamily,
            lineHeight = 19.sp,
        ),
        tabularValue = base.tabularValue.copy(
            fontFamily = bengaliFamily,
            lineHeight = 21.sp,
        ),
    )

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
