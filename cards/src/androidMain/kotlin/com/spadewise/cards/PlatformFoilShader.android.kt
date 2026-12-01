package com.spadewise.cards

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import com.spadewise.skins.SkinDefinition

internal actual object PlatformFoilShader {
    actual fun createShaderOrNull(agslSource: String): Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            createShaderApi33(agslSource)
        } else {
            null
        }

    actual fun createShaderBrushOrNull(shaderHolder: Any?): ShaderBrush? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shaderHolder is RuntimeShader) {
            ShaderBrush(shaderHolder)
        } else {
            null
        }

    actual fun DrawScope.tryDrawAgslFoil(
        shaderHolder: Any?,
        shaderBrush: ShaderBrush?,
        skin: SkinDefinition,
        phase: Float,
        angleRad: Float,
        cornerRadiusPx: Float,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (shaderHolder !is RuntimeShader || shaderBrush == null) return false
        if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return false
        drawAgslFoilApi33(shaderHolder, shaderBrush, skin, phase, angleRad, cornerRadiusPx)
        return true
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun createShaderApi33(agslSource: String): RuntimeShader? = runCatching {
        RuntimeShader(agslSource)
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun DrawScope.drawAgslFoilApi33(
        shader: RuntimeShader,
        shaderBrush: ShaderBrush,
        skin: SkinDefinition,
        phase: Float,
        angleRad: Float,
        cornerRadiusPx: Float,
    ) {
        val mat = skin.material
        val sheen = mat.metallicSweepColor
        shader.setFloatUniform("uResolution", size.width, size.height)
        shader.setFloatUniform("uPhase", phase)
        shader.setFloatUniform("uAngleRad", angleRad)
        shader.setFloatUniform("uIntensity", mat.shimmerIntensity)
        shader.setFloatUniform("uGlitter", mat.glitterDensity)
        shader.setFloatUniform("uSheenColor", sheen.red, sheen.green, sheen.blue, 1f)
        drawRoundRect(
            brush = shaderBrush,
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
        )
    }
}
