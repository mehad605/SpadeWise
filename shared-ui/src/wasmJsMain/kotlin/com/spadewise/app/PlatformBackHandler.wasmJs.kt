package com.spadewise.app

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Web uses in-app navigation buttons; browser history back is handled natively.
}
