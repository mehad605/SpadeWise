package com.spadewise.cards

import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.spadewise.skins.SkinDefinition

internal actual object PlatformFoilShader {
    actual fun createShaderOrNull(agslSource: String): Any? = null
    actual fun createShaderBrushOrNull(shaderHolder: Any?): ShaderBrush? = null
    actual fun DrawScope.tryDrawAgslFoil(
        shaderHolder: Any?,
        shaderBrush: ShaderBrush?,
        skin: SkinDefinition,
        phase: Float,
        angleRad: Float,
        cornerRadiusPx: Float,
    ): Boolean = false
}
