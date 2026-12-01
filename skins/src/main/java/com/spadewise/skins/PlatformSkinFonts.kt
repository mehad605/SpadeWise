package com.spadewise.skins

import androidx.compose.ui.text.font.FontFamily

/**
 * Platform-backed font families for [SkinFonts].
 * Android loads bundled SIL OFL TTFs from `res/font/`; Web uses clean system font families.
 */
expect object PlatformSkinFonts {
    val CinzelBold: FontFamily
    val CormorantSemiBold: FontFamily
    val PlayfairBold: FontFamily
    val SpaceGroteskBold: FontFamily
    val SpaceGroteskMedium: FontFamily
    val JetBrainsMonoBold: FontFamily
    val CrimsonProSemiBold: FontFamily
    val ChakraPetchBold: FontFamily
    val NotoBengali: FontFamily
}
