package com.spadewise.cards

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import com.spadewise.cards.CardBackPatterns.drawBriarInterlace
import com.spadewise.cards.CardBackPatterns.drawCathedralRoseMatrix
import com.spadewise.cards.CardBackPatterns.drawDiamondLattice
import com.spadewise.cards.CardBackPatterns.drawHexCircuitMesh
import com.spadewise.cards.CardBackPatterns.drawIronGateOgee
import com.spadewise.cards.CardBackPatterns.drawIsometricGrid
import com.spadewise.cards.CardBackPatterns.drawMinimalLozenge
import com.spadewise.cards.CardBackPatterns.drawStarburstQuilt
import com.spadewise.skins.SkinDefinition
import com.spadewise.skins.TessellationKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Deterministic procedural card-back tessellation generator driven purely by `(skin.cardBack, seed)`.
 */
object CardBackRenderer {

    /** Draws the complete procedural card back inside the current [DrawScope] bounds. */
    fun DrawScope.drawCardBack(skin: SkinDefinition) {
        val c = skin.colors
        val params = skin.cardBack
        val outerR = skin.radii.cardOuter.toPx()
        val inset = skin.ornament.frameInsetDp.toPx()
        val innerR = skin.radii.cardInner.toPx()
        val stroke = params.strokeWidth.toPx()

        drawRoundRect(color = c.cardBackBase, cornerRadius = CornerRadius(outerR, outerR))
        drawRoundRect(
            color = c.cardBackBorder,
            cornerRadius = CornerRadius(outerR, outerR),
            style = Stroke(width = skin.sizes.strokeMedium.toPx()),
        )

        val fieldLeft = inset * 1.4f
        val fieldTop = inset * 1.4f
        val fieldW = (size.width - fieldLeft * 2f).coerceAtLeast(1f)
        val fieldH = (size.height - fieldTop * 2f).coerceAtLeast(1f)
        val box = TessellationBox(
            x0 = fieldLeft,
            y0 = fieldTop,
            w = fieldW,
            h = fieldH,
            density = params.gridDensity,
            primary = c.cardBackPatternPrimary,
            secondary = c.cardBackPatternSecondary,
            stroke = stroke,
        )

        clipRect(fieldLeft, fieldTop, fieldLeft + fieldW, fieldTop + fieldH) {
            when (params.tessellation) {
                TessellationKind.BAROQUE_DIAMOND_LATTICE -> drawDiamondLattice(box)
                TessellationKind.ISOMETRIC_LINE_GRID -> drawIsometricGrid(box)
                TessellationKind.MINIMAL_CONCENTRIC_LOZENGE -> drawMinimalLozenge(box)
                TessellationKind.BRIAR_INTERLACE -> drawBriarInterlace(box)
                TessellationKind.STARBURST_QUILT -> drawStarburstQuilt(box)
                TessellationKind.IRON_GATE_OGEE -> drawIronGateOgee(box)
                TessellationKind.CATHEDRAL_ROSE_MATRIX -> drawCathedralRoseMatrix(box)
                TessellationKind.HEX_CIRCUIT_MESH -> drawHexCircuitMesh(box, params.seed)
            }
        }

        drawRoundRect(
            color = c.cardBackPatternPrimary,
            topLeft = Offset(fieldLeft, fieldTop),
            size = Size(fieldW, fieldH),
            cornerRadius = CornerRadius(innerR, innerR),
            style = Stroke(width = stroke),
        )

        if (params.hasCentralMedallion) {
            drawCentralMedallion(
                cx = size.width * 0.5f,
                cy = size.height * 0.5f,
                r = min(fieldW, fieldH) * 0.28f,
                folds = params.symmetryFold,
                base = c.cardBackBase,
                primary = c.cardBackPatternPrimary,
                secondary = c.cardBackPatternSecondary,
                stroke = stroke,
            )
        }
    }

    @Suppress("LongParameterList")
    private fun DrawScope.drawCentralMedallion(
        cx: Float,
        cy: Float,
        r: Float,
        folds: Int,
        base: Color,
        primary: Color,
        secondary: Color,
        stroke: Float,
    ) {
        val star = Path()
        val pts = (folds * 2).coerceIn(8, 16)
        for (i in 0 until pts) {
            val rad = if (i % 2 == 0) r else r * 0.64f
            val a = -PI / 2.0 + (2.0 * PI * i) / pts
            val x = cx + (cos(a) * rad).toFloat()
            val y = cy + (sin(a) * rad).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        drawPath(star, color = base, style = Fill)
        drawPath(star, color = primary, style = Stroke(width = stroke * 1.3f))
        drawCircle(secondary, radius = r * 0.32f, center = Offset(cx, cy), style = Stroke(stroke))
    }
}
