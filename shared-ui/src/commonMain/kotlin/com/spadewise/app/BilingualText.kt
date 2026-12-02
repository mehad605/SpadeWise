package com.spadewise.app

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens

/** Active UI locale provided at the app root so text helpers can style mixed BN + Latin safely. */
val LocalAppLocale = staticCompositionLocalOf { ExplanationLocale.EN }

private val LATIN_RUN_REGEX = Regex("[A-Za-z0-9#+\\-<>|().,:%/]+")

/**
 * Sanitizes Unicode suit symbols that subsetted web fonts lack and, in Bangla mode,
 * applies [latinFamily] to ASCII Latin/digit/symbol runs so NotoSansBengali never renders tofu boxes.
 */
fun toBilingualAnnotatedString(text: String, latinFamily: FontFamily, locale: ExplanationLocale): AnnotatedString {
    val sanitized = replaceSuitSymbols(text, locale)
    if (locale != ExplanationLocale.BN) {
        return AnnotatedString(sanitized)
    }
    return buildAnnotatedString {
        append(sanitized)
        for (match in LATIN_RUN_REGEX.findAll(sanitized)) {
            addStyle(
                style = SpanStyle(fontFamily = latinFamily),
                start = match.range.first,
                end = match.range.last + 1,
            )
        }
    }
}

private fun replaceSuitSymbols(text: String, locale: ExplanationLocale): String {
    if (text.none { it == '♠' || it == '♥' || it == '♦' || it == '♣' }) return text
    return if (locale == ExplanationLocale.BN) {
        text
            .replace("♠", " স্পেড")
            .replace("♥", " হার্ট")
            .replace("♦", " ডায়মন্ড")
            .replace("♣", " ক্লাব")
    } else {
        text
            .replace("♠", " Spades")
            .replace("♥", " Hearts")
            .replace("♦", " Diamonds")
            .replace("♣", " Clubs")
    }
}

/**
 * Drop-in replacement for [BasicText] that prevents tofu glyphs on WasmJs when mixing
 * Bangla copy with Latin letters, digits, or suit symbols.
 */
@Composable
fun BilingualText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val skin = LocalSkinTokens.current
    val locale = LocalAppLocale.current
    BasicText(
        text = toBilingualAnnotatedString(text, skin.typography.monoFamily, locale),
        style = style,
        modifier = modifier,
        maxLines = maxLines,
        overflow = overflow,
    )
}
