package com.spadewise.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinRegistry

/**
 * Single-activity offline entry point for Call Bridge Tutor (SpadeWise).
 */
class MainActivity : ComponentActivity() {
    private val viewModel: SpadeWiseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            SpadeWiseAppRoot(
                state = state,
                onIntent = viewModel::onIntent,
            )
        }
    }
}

/**
 * Stateless top-level Compose root binding [LocalSkinTokens] and predictive Back handling.
 */
@Composable
fun SpadeWiseAppRoot(state: AppUiState, onIntent: (AppIntent) -> Unit) {
    val activeSkin = SkinRegistry.findById(state.skinId)
    CompositionLocalProvider(LocalSkinTokens provides activeSkin) {
        BackHandler(enabled = state.screen != AppScreen.SETUP || state.tutorDrawerExpanded || state.showScoreboard) {
            onIntent(AppIntent.NavigateBack)
        }
        when (state.screen) {
            AppScreen.SETUP -> SetupScreen(state = state, onIntent = onIntent)
            AppScreen.TABLE -> TableScreen(state = state, onIntent = onIntent)
            AppScreen.REVIEW -> ReviewScreen(state = state, onIntent = onIntent)
            AppScreen.GLOSSARY -> GlossaryScreen(state = state, onIntent = onIntent)
        }
    }
}
