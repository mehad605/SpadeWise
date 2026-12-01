package com.spadewise.skins

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

actual object PlatformSkinFonts {
    actual val CinzelBold: FontFamily = FontFamily(Font(R.font.cinzel_bold, FontWeight.Bold))
    actual val CormorantSemiBold: FontFamily = FontFamily(Font(R.font.cormorant_semibold, FontWeight.SemiBold))
    actual val PlayfairBold: FontFamily = FontFamily(Font(R.font.playfair_bold, FontWeight.Bold))
    actual val SpaceGroteskBold: FontFamily = FontFamily(Font(R.font.space_grotesk_bold, FontWeight.Bold))
    actual val SpaceGroteskMedium: FontFamily = FontFamily(Font(R.font.space_grotesk_medium, FontWeight.Medium))
    actual val JetBrainsMonoBold: FontFamily = FontFamily(Font(R.font.jetbrains_mono_bold, FontWeight.Bold))
    actual val CrimsonProSemiBold: FontFamily = FontFamily(Font(R.font.crimson_pro_semibold, FontWeight.SemiBold))
    actual val ChakraPetchBold: FontFamily = FontFamily(Font(R.font.chakra_petch_bold, FontWeight.Bold))
    actual val NotoBengali: FontFamily = FontFamily(
        Font(R.font.noto_sans_bengali_medium, FontWeight.Normal),
        Font(R.font.noto_sans_bengali_medium, FontWeight.Medium),
        Font(R.font.noto_sans_bengali_bold, FontWeight.SemiBold),
        Font(R.font.noto_sans_bengali_bold, FontWeight.Bold),
    )
}
