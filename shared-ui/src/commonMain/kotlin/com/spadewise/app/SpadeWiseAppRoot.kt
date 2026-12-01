package com.spadewise.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.spadewise.explain.ExplanationLocale
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinFonts
import com.spadewise.skins.SkinRegistry

/** Platform-specific back-button handler (Android predictive Back; Web no-op). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/**
 * Stateless top-level Compose root binding localized [LocalSkinTokens], smooth screen transitions,
 * and platform Back handling. Shared 100% between Android and Web.
 */
@Composable
fun SpadeWiseAppRoot(state: AppUiState, onIntent: (AppIntent) -> Unit) {
    val baseSkin = SkinRegistry.findById(state.skinId)
    val effectiveSkin = remember(baseSkin.id, state.locale) {
        if (state.locale == ExplanationLocale.BN) {
            baseSkin.copy(typography = SkinFonts.bengaliTypography(baseSkin.typography))
        } else {
            baseSkin
        }
    }
    val hasOverlay = state.tutorDrawerExpanded || state.showScoreboard || state.showTableMenu

    CompositionLocalProvider(LocalSkinTokens provides effectiveSkin) {
        PlatformBackHandler(enabled = state.screen != AppScreen.SETUP || hasOverlay) {
            onIntent(AppIntent.NavigateBack)
        }
        val duration = if (state.reduceMotion) 0 else effectiveSkin.motion.playDurationMs
        AnimatedContent(
            targetState = state.screen,
            transitionSpec = {
                if (duration == 0) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val dir = if (forward) 1 else -1
                    (
                        fadeIn(tween(duration, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(duration, easing = FastOutSlowInEasing)) { it / 6 * dir }
                        ) togetherWith (
                        fadeOut(tween(duration / 2)) +
                            slideOutHorizontally(tween(duration, easing = FastOutSlowInEasing)) { -it / 8 * dir }
                        )
                }
            },
            label = "app_screen_transition",
        ) { targetScreen ->
            when (targetScreen) {
                AppScreen.SETUP -> SetupScreen(state = state, onIntent = onIntent)
                AppScreen.TABLE -> TableScreen(state = state, onIntent = onIntent)
                AppScreen.REVIEW -> ReviewScreen(state = state, onIntent = onIntent)
                AppScreen.GLOSSARY -> GlossaryScreen(state = state, onIntent = onIntent)
            }
        }
    }
}
