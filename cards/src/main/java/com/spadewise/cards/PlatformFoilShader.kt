package com.spadewise.cards

import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.spadewise.skins.SkinDefinition

/** Platform-specific AGSL foil shader bridge (Android API 33+ native shader; Web uses gradient sweep). */
internal expect object PlatformFoilShader {
    fun createShaderOrNull(agslSource: String): Any?
    fun createShaderBrushOrNull(shaderHolder: Any?): ShaderBrush?
    fun DrawScope.tryDrawAgslFoil(
        shaderHolder: Any?,
        shaderBrush: ShaderBrush?,
        skin: SkinDefinition,
        phase: Float,
        angleRad: Float,
        cornerRadiusPx: Float,
    ): Boolean
}
