package com.spadewise.cards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.spadewise.cards.CourtEmblemShapes.polyPath
import com.spadewise.cards.CourtEmblemShapes.regularPolygon
import com.spadewise.engine.Rank
import com.spadewise.skins.CourtEmblemAllowlist
import com.spadewise.skins.CourtRankSlot
import com.spadewise.skins.SkinDefinition

/**
 * Pure vector geometry descriptor returned for both rendering AND automated Gate G5 path auditing.
 *
 * Each primitive sub-shape is tagged so the G5 face-heuristic detector can verify zero
 * closed-shape pairs resembling eyes+mouth exist in any rendered emblem.
 */
data class EmblemVectorGeometry(
    val emblemId: String,
    val filledPaths: List<Path>,
    val strokedPaths: List<Path>,
    val closedPolygons: List<List<Offset>>,
)

/**
 * Renders strictly non-figurative heraldic emblems for court cards (J / Q / K).
 *
 * Enforces [CourtEmblemAllowlist] at render time: unknown or mismatched IDs throw immediately.
 */
object CourtEmblemRenderer {

    /** Resolves and validates the allowlisted emblem ID for [rank] on [skin]. */
    fun resolveEmblemId(skin: SkinDefinition, rank: Rank): String {
        val (id, slot) = when (rank) {
            Rank.JACK -> skin.courtEmblems.jackEmblemId to CourtRankSlot.JACK
            Rank.QUEEN -> skin.courtEmblems.queenEmblemId to CourtRankSlot.QUEEN
            Rank.KING -> skin.courtEmblems.kingEmblemId to CourtRankSlot.KING
            else -> throw IllegalArgumentException("Rank $rank is not a court card")
        }
        require(CourtEmblemAllowlist.isAllowed(id, slot)) {
            "Gate G5 violation: emblem '$id' is not allowlisted for $slot"
        }
        return id
    }

    private val BUILDERS: Map<String, (String) -> EmblemVectorGeometry> = mapOf(
        "blade_dagger" to ::buildDagger,
        "ornate_key" to { id -> buildKey(id, ornate = true) },
        "halberd_spear" to ::buildSpear,
        "lantern_frame" to ::buildLanternFrame,
        "evergreen_bell" to ::buildBell,
        "iron_gate_key" to { id -> buildKey(id, ornate = false) },
        "lancet_pike" to ::buildLancetPike,
        "circuit_blade" to ::buildCircuitBlade,
        "royal_chalice" to CourtEmblemShapes::buildChalice,
        "compass_rose" to { id -> CourtEmblemShapes.buildStarburst(id, points = 8, innerRatio = 0.28f) },
        "crescent_diadem" to CourtEmblemShapes::buildCrescentDiadem,
        "briar_leaf_crest" to CourtEmblemShapes::buildBotanicalLeaf,
        "holly_wreath" to CourtEmblemShapes::buildHollyLeaves,
        "weathered_hourglass" to CourtEmblemShapes::buildHourglass,
        "rose_window_rosette" to CourtEmblemShapes::buildRoseWindow,
        "prism_core" to CourtEmblemShapes::buildPrismCore,
        "imperial_crown" to { id -> CourtEmblemShapes.buildCrown(id, spires = 5) },
        "geometric_obelisk" to CourtEmblemShapes::buildObelisk,
        "scepter_orb" to CourtEmblemShapes::buildScepterOrb,
        "wrought_scepter" to CourtEmblemShapes::buildWroughtScepter,
        "starburst_crown" to { id -> CourtEmblemShapes.buildCrown(id, spires = 3) },
        "stone_monolith" to CourtEmblemShapes::buildMonolith,
        "cathedral_spire" to CourtEmblemShapes::buildCathedralSpire,
        "hex_citadel" to CourtEmblemShapes::buildHexCitadel,
    )

    /** Builds normalized vector geometry in `[-1..1] x [-1..1]` for allowlisted [emblemId]. */
    fun buildGeometry(emblemId: String): EmblemVectorGeometry {
        require(emblemId in CourtEmblemAllowlist.ALLOWED_IDS) {
            "Gate G5 violation: unknown emblemId '$emblemId'"
        }
        val builder = BUILDERS[emblemId]
            ?: throw IllegalArgumentException("Unhandled allowlisted emblemId '$emblemId'")
        return builder(emblemId)
    }

    /** Draws the allowlisted court emblem centered at [center] scaled by [radius]. */
    fun DrawScope.drawCourtEmblem(
        skin: SkinDefinition,
        rank: Rank,
        center: Offset,
        radius: Float,
        primaryColor: Color,
        secondaryColor: Color,
    ) {
        val emblemId = resolveEmblemId(skin, rank)
        val geom = buildGeometry(emblemId)
        val strokeWidth = skin.sizes.strokeMedium.toPx() / radius.coerceAtLeast(1f)
        withTransform({
            translate(center.x, center.y)
            scale(radius, radius, Offset.Zero)
        }) {
            geom.filledPaths.forEachIndexed { idx, path ->
                val fill = if (idx % 2 == 0) primaryColor else secondaryColor
                drawPath(path = path, color = fill, style = Fill)
            }
            geom.strokedPaths.forEach { path ->
                drawPath(
                    path = path,
                    color = primaryColor,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }

    private fun buildDagger(id: String): EmblemVectorGeometry {
        val blade = listOf(Offset(0f, -0.92f), Offset(0.16f, 0.16f), Offset(0f, 0.28f), Offset(-0.16f, 0.16f))
        val guard = listOf(
            Offset(-0.56f, 0.18f),
            Offset(0.56f, 0.18f),
            Offset(0.44f, 0.34f),
            Offset(-0.44f, 0.34f),
        )
        val pommel = listOf(
            Offset(-0.12f, 0.34f),
            Offset(0.12f, 0.34f),
            Offset(0.16f, 0.88f),
            Offset(0f, 0.96f),
            Offset(-0.16f, 0.88f),
        )
        val spine = polyPath(listOf(Offset(0f, -0.82f), Offset(0f, 0.18f)), close = false)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(blade), polyPath(guard), polyPath(pommel)),
            listOf(spine),
            listOf(blade, guard, pommel),
        )
    }

    private fun buildKey(id: String, ornate: Boolean): EmblemVectorGeometry {
        val bow = regularPolygon(sides = if (ornate) 8 else 6, radius = 0.36f, cy = -0.50f)
        val shaft = listOf(
            Offset(-0.08f, -0.14f),
            Offset(0.08f, -0.14f),
            Offset(0.08f, 0.90f),
            Offset(-0.08f, 0.90f),
        )
        val teeth = listOf(
            Offset(0.08f, 0.42f),
            Offset(0.46f, 0.42f),
            Offset(0.46f, 0.56f),
            Offset(0.24f, 0.56f),
            Offset(0.24f, 0.68f),
            Offset(0.42f, 0.68f),
            Offset(0.42f, 0.82f),
            Offset(0.08f, 0.82f),
        )
        val innerRing = polyPath(regularPolygon(sides = 4, radius = 0.16f, cy = -0.50f))
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(shaft), polyPath(teeth)),
            listOf(polyPath(bow), innerRing),
            listOf(bow, shaft, teeth),
        )
    }

    private fun buildSpear(id: String): EmblemVectorGeometry {
        val head = listOf(Offset(0f, -0.95f), Offset(0.32f, -0.18f), Offset(0f, 0.12f), Offset(-0.32f, -0.18f))
        val shaft = listOf(Offset(-0.07f, 0.10f), Offset(0.07f, 0.10f), Offset(0.07f, 0.92f), Offset(-0.07f, 0.92f))
        val bar = listOf(Offset(-0.38f, 0.04f), Offset(0.38f, 0.04f), Offset(0.26f, 0.16f), Offset(-0.26f, 0.16f))
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(head), polyPath(bar), polyPath(shaft)),
            emptyList(),
            listOf(head, bar, shaft),
        )
    }

    private fun buildLanternFrame(id: String): EmblemVectorGeometry {
        val cap = listOf(Offset(0f, -0.92f), Offset(0.46f, -0.52f), Offset(-0.46f, -0.52f))
        val cage = listOf(
            Offset(-0.42f, -0.52f),
            Offset(0.42f, -0.52f),
            Offset(0.32f, 0.56f),
            Offset(-0.32f, 0.56f),
        )
        val base = listOf(Offset(-0.48f, 0.56f), Offset(0.48f, 0.56f), Offset(0.32f, 0.84f), Offset(-0.32f, 0.84f))
        val centerFlameDiamond =
            listOf(Offset(0f, -0.22f), Offset(0.14f, 0.06f), Offset(0f, 0.30f), Offset(-0.14f, 0.06f))
        val mullionCenter = polyPath(listOf(Offset(0f, -0.52f), Offset(0f, 0.56f)), close = false)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(cap), polyPath(centerFlameDiamond), polyPath(base)),
            listOf(polyPath(cage), mullionCenter),
            listOf(cap, cage, base, centerFlameDiamond),
        )
    }

    private fun buildBell(id: String): EmblemVectorGeometry {
        val dome = listOf(
            Offset(0f, -0.82f),
            Offset(0.32f, -0.58f),
            Offset(0.48f, 0.10f),
            Offset(0.68f, 0.54f),
            Offset(-0.68f, 0.54f),
            Offset(-0.48f, 0.10f),
            Offset(-0.32f, -0.58f),
        )
        val rim = listOf(Offset(-0.74f, 0.54f), Offset(0.74f, 0.54f), Offset(0.66f, 0.68f), Offset(-0.66f, 0.68f))
        val clapper = listOf(Offset(0f, 0.68f), Offset(0.16f, 0.82f), Offset(0f, 0.94f), Offset(-0.16f, 0.82f))
        val rib = polyPath(listOf(Offset(0f, -0.78f), Offset(0f, 0.52f)), close = false)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(dome), polyPath(rim), polyPath(clapper)),
            listOf(rib),
            listOf(dome, rim, clapper),
        )
    }

    private fun buildLancetPike(id: String): EmblemVectorGeometry {
        val tip = listOf(Offset(0f, -0.96f), Offset(0.24f, -0.24f), Offset(0f, 0.24f), Offset(-0.24f, -0.24f))
        val wings = listOf(Offset(-0.56f, -0.06f), Offset(0f, 0.26f), Offset(0.56f, -0.06f), Offset(0f, 0.42f))
        val stem = listOf(Offset(-0.07f, 0.24f), Offset(0.07f, 0.24f), Offset(0.07f, 0.94f), Offset(-0.07f, 0.94f))
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(tip), polyPath(wings), polyPath(stem)),
            emptyList(),
            listOf(tip, wings, stem),
        )
    }

    private fun buildCircuitBlade(id: String): EmblemVectorGeometry {
        val blade = listOf(
            Offset(0f, -0.94f),
            Offset(0.26f, -0.44f),
            Offset(0.26f, 0.16f),
            Offset(0f, 0.36f),
            Offset(-0.26f, 0.16f),
            Offset(-0.26f, -0.44f),
        )
        val hilt = listOf(Offset(-0.58f, 0.24f), Offset(0.58f, 0.24f), Offset(0.42f, 0.42f), Offset(-0.42f, 0.42f))
        val grip = listOf(Offset(-0.12f, 0.42f), Offset(0.12f, 0.42f), Offset(0.12f, 0.92f), Offset(-0.12f, 0.92f))
        val trace = polyPath(listOf(Offset(0f, -0.74f), Offset(0f, 0.20f)), close = false)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(blade), polyPath(hilt), polyPath(grip)),
            listOf(trace),
            listOf(blade, hilt, grip),
        )
    }
}
