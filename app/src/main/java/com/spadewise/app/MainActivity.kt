package com.spadewise.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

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
