package com.spadewise.cards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure geometric shape builders for Queen & King allowlisted heraldic court emblems,
 * plus shared polygon helpers used by [CourtEmblemRenderer].
 */
internal object CourtEmblemShapes {

    fun polyPath(points: List<Offset>, close: Boolean = true): Path = Path().apply {
        if (points.isEmpty()) return@apply
        moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
        if (close) close()
    }

    fun regularPolygon(sides: Int, radius: Float, cx: Float = 0f, cy: Float = 0f): List<Offset> = List(sides) { i ->
        val angle = -PI / 2.0 + (2.0 * PI * i) / sides
        Offset(cx + (cos(angle) * radius).toFloat(), cy + (sin(angle) * radius).toFloat())
    }

    fun starPolygon(points: Int, outerR: Float, innerR: Float, cx: Float = 0f, cy: Float = 0f): List<Offset> =
        List(points * 2) { i ->
            val r = if (i % 2 == 0) outerR else innerR
            val angle = -PI / 2.0 + (PI * i) / points
            Offset(cx + (cos(angle) * r).toFloat(), cy + (sin(angle) * r).toFloat())
        }

    fun buildChalice(id: String): EmblemVectorGeometry {
        val cup = listOf(
            Offset(-0.58f, -0.82f),
            Offset(0.58f, -0.82f),
            Offset(0.42f, -0.14f),
            Offset(0.12f, 0.12f),
            Offset(-0.12f, 0.12f),
            Offset(-0.42f, -0.14f),
        )
        val stem = listOf(Offset(-0.10f, 0.12f), Offset(0.10f, 0.12f), Offset(0.14f, 0.68f), Offset(-0.14f, 0.68f))
        val foot = listOf(Offset(-0.48f, 0.68f), Offset(0.48f, 0.68f), Offset(0.56f, 0.86f), Offset(-0.56f, 0.86f))
        val band = polyPath(listOf(Offset(-0.46f, -0.56f), Offset(0.46f, -0.56f)), close = false)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(cup), polyPath(stem), polyPath(foot)),
            listOf(band),
            listOf(cup, stem, foot),
        )
    }

    fun buildStarburst(id: String, points: Int, innerRatio: Float): EmblemVectorGeometry {
        val star = starPolygon(points, outerR = 0.88f, innerR = 0.88f * innerRatio)
        val innerDiamond = regularPolygon(sides = 4, radius = 0.26f)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(star), polyPath(innerDiamond)),
            emptyList(),
            listOf(star, innerDiamond),
        )
    }

    fun buildCrescentDiadem(id: String): EmblemVectorGeometry {
        val crescent = Path().apply {
            addArc(Rect(-0.68f, -0.68f, 0.68f, 0.68f), 25f, 310f)
            arcTo(Rect(-0.36f, -0.56f, 0.72f, 0.56f), 320f, -280f, false)
            close()
        }
        val star = starPolygon(4, outerR = 0.28f, innerR = 0.10f, cx = 0.34f, cy = 0f)
        val band = listOf(Offset(-0.58f, 0.70f), Offset(0.58f, 0.70f), Offset(0.46f, 0.84f), Offset(-0.46f, 0.84f))
        return EmblemVectorGeometry(
            id,
            listOf(crescent, polyPath(star), polyPath(band)),
            emptyList(),
            listOf(star, band),
        )
    }

    fun buildBotanicalLeaf(id: String): EmblemVectorGeometry {
        val leaf = listOf(
            Offset(0f, -0.92f),
            Offset(0.24f, -0.44f),
            Offset(0.68f, -0.52f),
            Offset(0.44f, -0.10f),
            Offset(0.76f, 0.18f),
            Offset(0.26f, 0.34f),
            Offset(0.08f, 0.56f),
            Offset(0.08f, 0.90f),
            Offset(-0.08f, 0.90f),
            Offset(-0.08f, 0.56f),
            Offset(-0.26f, 0.34f),
            Offset(-0.76f, 0.18f),
            Offset(-0.44f, -0.10f),
            Offset(-0.68f, -0.52f),
            Offset(-0.24f, -0.44f),
        )
        val vein = polyPath(listOf(Offset(0f, -0.78f), Offset(0f, 0.82f)), close = false)
        return EmblemVectorGeometry(id, listOf(polyPath(leaf)), listOf(vein), listOf(leaf))
    }

    fun buildHollyLeaves(id: String): EmblemVectorGeometry {
        val leftLeaf = listOf(
            Offset(0f, 0.36f),
            Offset(-0.34f, 0.18f),
            Offset(-0.76f, -0.02f),
            Offset(-0.54f, -0.34f),
            Offset(-0.72f, -0.68f),
            Offset(-0.28f, -0.56f),
            Offset(-0.04f, -0.22f),
        )
        val rightLeaf = leftLeaf.map { Offset(-it.x, it.y) }
        val centerGem = listOf(Offset(0f, 0.18f), Offset(0.18f, 0.44f), Offset(0f, 0.72f), Offset(-0.18f, 0.44f))
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(leftLeaf), polyPath(rightLeaf), polyPath(centerGem)),
            emptyList(),
            listOf(leftLeaf, rightLeaf, centerGem),
        )
    }

    fun buildHourglass(id: String): EmblemVectorGeometry {
        val topCap =
            listOf(Offset(-0.58f, -0.88f), Offset(0.58f, -0.88f), Offset(0.58f, -0.74f), Offset(-0.58f, -0.74f))
        val topCone = listOf(Offset(-0.48f, -0.74f), Offset(0.48f, -0.74f), Offset(0.06f, 0f), Offset(-0.06f, 0f))
        val botCone = listOf(Offset(-0.06f, 0f), Offset(0.06f, 0f), Offset(0.48f, 0.74f), Offset(-0.48f, 0.74f))
        val botCap = listOf(Offset(-0.58f, 0.74f), Offset(0.58f, 0.74f), Offset(0.58f, 0.88f), Offset(-0.58f, 0.88f))
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(topCap), polyPath(topCone), polyPath(botCone), polyPath(botCap)),
            emptyList(),
            listOf(topCap, topCone, botCone, botCap),
        )
    }

    fun buildRoseWindow(id: String): EmblemVectorGeometry {
        val outer = regularPolygon(sides = 12, radius = 0.82f)
        val innerStar = starPolygon(points = 12, outerR = 0.72f, innerR = 0.36f)
        val hub = regularPolygon(sides = 6, radius = 0.22f)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(innerStar), polyPath(hub)),
            listOf(polyPath(outer)),
            listOf(outer, innerStar, hub),
        )
    }

    fun buildPrismCore(id: String): EmblemVectorGeometry {
        val outerHex = regularPolygon(sides = 6, radius = 0.84f)
        val innerHex = regularPolygon(sides = 6, radius = 0.44f)
        val spokes = Path().apply {
            for (i in 0 until 6) {
                moveTo(innerHex[i].x, innerHex[i].y)
                lineTo(outerHex[i].x, outerHex[i].y)
            }
        }
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(innerHex)),
            listOf(polyPath(outerHex), spokes),
            listOf(outerHex, innerHex),
        )
    }

    fun buildCrown(id: String, spires: Int): EmblemVectorGeometry {
        val pts = mutableListOf<Offset>()
        pts += Offset(-0.74f, 0.54f)
        pts += Offset(-0.82f, -0.34f)
        val span = 1.64f
        val step = span / (spires * 2 - 1)
        for (i in 0 until spires * 2) {
            val x = -0.82f + i * step
            val y = if (i % 2 == 0) {
                if (i == spires - 1 || i == spires) -0.86f else -0.58f
            } else {
                0.04f
            }
            pts += Offset(x, y)
        }
        pts += Offset(0.82f, -0.34f)
        pts += Offset(0.74f, 0.54f)
        val band = listOf(Offset(-0.76f, 0.56f), Offset(0.76f, 0.56f), Offset(0.70f, 0.78f), Offset(-0.70f, 0.78f))
        return EmblemVectorGeometry(id, listOf(polyPath(pts), polyPath(band)), emptyList(), listOf(pts, band))
    }

    fun buildObelisk(id: String): EmblemVectorGeometry {
        val shaft = listOf(
            Offset(0f, -0.94f),
            Offset(0.24f, -0.60f),
            Offset(0.32f, 0.68f),
            Offset(-0.32f, 0.68f),
            Offset(-0.24f, -0.60f),
        )
        val plinth = listOf(Offset(-0.56f, 0.68f), Offset(0.56f, 0.68f), Offset(0.66f, 0.88f), Offset(-0.66f, 0.88f))
        val ridge = polyPath(listOf(Offset(0f, -0.94f), Offset(0f, 0.68f)), close = false)
        return EmblemVectorGeometry(id, listOf(polyPath(shaft), polyPath(plinth)), listOf(ridge), listOf(shaft, plinth))
    }

    fun buildScepterOrb(id: String): EmblemVectorGeometry {
        val finial = starPolygon(4, outerR = 0.28f, innerR = 0.09f, cy = -0.72f)
        val orb = regularPolygon(sides = 12, radius = 0.32f, cy = -0.18f)
        val rod = listOf(Offset(-0.08f, 0.14f), Offset(0.08f, 0.14f), Offset(0.10f, 0.90f), Offset(-0.10f, 0.90f))
        val equator = polyPath(listOf(Offset(-0.32f, -0.18f), Offset(0.32f, -0.18f)), close = false)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(finial), polyPath(orb), polyPath(rod)),
            listOf(equator),
            listOf(finial, orb, rod),
        )
    }

    fun buildWroughtScepter(id: String): EmblemVectorGeometry {
        val head = starPolygon(6, outerR = 0.44f, innerR = 0.20f, cy = -0.44f)
        val collar = listOf(Offset(-0.38f, -0.02f), Offset(0.38f, -0.02f), Offset(0.22f, 0.14f), Offset(-0.22f, 0.14f))
        val shaft = listOf(Offset(-0.08f, 0.14f), Offset(0.08f, 0.14f), Offset(0.08f, 0.92f), Offset(-0.08f, 0.92f))
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(head), polyPath(collar), polyPath(shaft)),
            emptyList(),
            listOf(head, collar, shaft),
        )
    }

    fun buildMonolith(id: String): EmblemVectorGeometry {
        val arch = listOf(
            Offset(-0.48f, 0.72f),
            Offset(-0.48f, -0.34f),
            Offset(-0.26f, -0.74f),
            Offset(0f, -0.90f),
            Offset(0.26f, -0.74f),
            Offset(0.48f, -0.34f),
            Offset(0.48f, 0.72f),
        )
        val plinth = listOf(Offset(-0.66f, 0.72f), Offset(0.66f, 0.72f), Offset(0.66f, 0.88f), Offset(-0.66f, 0.88f))
        val innerArch = listOf(
            Offset(-0.24f, 0.56f),
            Offset(-0.24f, -0.26f),
            Offset(0f, -0.58f),
            Offset(0.24f, -0.26f),
            Offset(0.24f, 0.56f),
        )
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(arch), polyPath(plinth)),
            listOf(polyPath(innerArch)),
            listOf(arch, plinth, innerArch),
        )
    }

    fun buildCathedralSpire(id: String): EmblemVectorGeometry {
        val spire = listOf(
            Offset(0f, -0.96f),
            Offset(0.28f, 0.14f),
            Offset(0.46f, 0.74f),
            Offset(-0.46f, 0.74f),
            Offset(-0.28f, 0.14f),
        )
        val crossBar =
            listOf(Offset(-0.44f, -0.30f), Offset(0.44f, -0.30f), Offset(0.44f, -0.18f), Offset(-0.44f, -0.18f))
        val base = listOf(Offset(-0.62f, 0.74f), Offset(0.62f, 0.74f), Offset(0.62f, 0.90f), Offset(-0.62f, 0.90f))
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(spire), polyPath(crossBar), polyPath(base)),
            emptyList(),
            listOf(spire, crossBar, base),
        )
    }

    fun buildHexCitadel(id: String): EmblemVectorGeometry {
        val upperHex = regularPolygon(sides = 6, radius = 0.42f, cy = -0.36f)
        val lowerTier = listOf(
            Offset(-0.66f, 0.10f),
            Offset(0.66f, 0.10f),
            Offset(0.54f, 0.46f),
            Offset(-0.54f, 0.46f),
        )
        val baseTier = listOf(
            Offset(-0.78f, 0.54f),
            Offset(0.78f, 0.54f),
            Offset(0.66f, 0.82f),
            Offset(-0.66f, 0.82f),
        )
        val innerGem = regularPolygon(sides = 4, radius = 0.18f, cy = -0.36f)
        return EmblemVectorGeometry(
            id,
            listOf(polyPath(lowerTier), polyPath(baseTier), polyPath(innerGem)),
            listOf(polyPath(upperHex)),
            listOf(upperHex, lowerTier, baseTier, innerGem),
        )
    }
}
