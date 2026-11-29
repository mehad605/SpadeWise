package com.spadewise.cards

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.spadewise.engine.Card
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import com.spadewise.skins.CourtEmblemAllowlist
import com.spadewise.skins.CourtRankSlot
import com.spadewise.skins.LocalSkinTokens
import com.spadewise.skins.SkinDefinition
import com.spadewise.skins.SkinRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Gate G5 automated enforcement:
 * 1. Renders EVERY card (52) x EVERY skin (8+) and verifies court cards use only allowlisted emblem IDs.
 * 2. Vector-path AND pixel-component face-heuristic detector flags any closed shape pair
 *    resembling eyes + mouth (and self-tests against a synthetic face to prove non-vacuity).
 * 3. Captures high-resolution showcase screenshots of every skin for visual critique & README.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w420dp-h640dp-xxhdpi")
class CardFaceRuleAndScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `all court emblems across all skins use allowlisted IDs and pass vector path face heuristic`() {
        val syntheticFace = EmblemVectorGeometry(
            emblemId = "synthetic_face_test",
            filledPaths = emptyList(),
            strokedPaths = emptyList(),
            closedPolygons = listOf(
                circlePoly(-0.28f, -0.22f, 0.10f),
                circlePoly(0.28f, -0.22f, 0.10f),
                rectPoly(-0.32f, 0.24f, 0.32f, 0.36f),
            ),
        )
        assertTrue(
            "Vector face detector MUST catch synthetic eyes+mouth fixture",
            FaceHeuristicDetector.hasFaceLikeVectorStructure(syntheticFace),
        )

        for (emblem in CourtEmblemAllowlist.ENTRIES) {
            val geom = CourtEmblemRenderer.buildGeometry(emblem.id)
            assertFalse(
                "Emblem '${emblem.id}' triggered face-like vector heuristic!",
                FaceHeuristicDetector.hasFaceLikeVectorStructure(geom),
            )
        }

        val courtRanks = listOf(
            Rank.JACK to CourtRankSlot.JACK,
            Rank.QUEEN to CourtRankSlot.QUEEN,
            Rank.KING to CourtRankSlot.KING,
        )
        for (skin in SkinRegistry.allSkins) {
            for ((rank, slot) in courtRanks) {
                val resolved = CourtEmblemRenderer.resolveEmblemId(skin, rank)
                assertTrue(
                    "Skin ${skin.id} rank $rank emblem '$resolved' not allowlisted for $slot",
                    CourtEmblemAllowlist.isAllowed(resolved, slot),
                )
            }
        }
    }

    @Test
    fun `pixel face heuristic catches synthetic face and passes rendered J Q K bitmaps across all skins`() {
        val fakeFaceBmp = Bitmap.createBitmap(160, 220, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(fakeFaceBmp)
        canvas.drawColor(android.graphics.Color.rgb(20, 20, 24))
        val paint = Paint().apply {
            color = android.graphics.Color.rgb(235, 200, 100)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(56f, 82f, 9f, paint)
        canvas.drawCircle(104f, 82f, 9f, paint)
        canvas.drawRect(52f, 130f, 108f, 144f, paint)
        assertTrue(
            "Pixel face detector MUST catch synthetic eyes+mouth bitmap",
            FaceHeuristicDetector.hasFaceLikePixelPattern(fakeFaceBmp),
        )

        val courtSamples = listOf(
            Card(Suit.SPADES, Rank.JACK),
            Card(Suit.HEARTS, Rank.QUEEN),
            Card(Suit.DIAMONDS, Rank.KING),
        )
        var currentSkin by mutableStateOf(SkinRegistry.allSkins.first())
        var currentCard by mutableStateOf(courtSamples.first())

        composeRule.setContent {
            CompositionLocalProvider(LocalSkinTokens provides currentSkin) {
                Box(modifier = Modifier.padding(8.dp)) {
                    PlayingCardView(
                        card = currentCard,
                        skin = currentSkin,
                        reduceMotion = true,
                        cardWidth = currentSkin.sizes.showcaseCardWidth,
                        cardHeight = currentSkin.sizes.showcaseCardHeight,
                    )
                }
            }
        }

        for (skin in SkinRegistry.allSkins) {
            for (card in courtSamples) {
                composeRule.runOnIdle {
                    currentSkin = skin
                    currentCard = card
                }
                composeRule.waitForIdle()
                val contentRoot = composeRule.activity.findViewById<View>(android.R.id.content)
                val bmp = captureActivityBitmap(contentRoot)
                assertFalse(
                    "Pixel face heuristic flagged ${card.code} in skin ${skin.id}",
                    FaceHeuristicDetector.hasFaceLikePixelPattern(bmp),
                )
            }
        }
    }

    @Test
    fun `every card x skin renders without error and exports showcase screenshots for every skin`() {
        val outDir = resolveScreenshotDir()
        outDir.mkdirs()

        var activeSkin by mutableStateOf(SkinRegistry.allSkins.first())
        var renderShowcase by mutableStateOf(false)
        var activeSuit by mutableStateOf(Suit.SPADES)

        composeRule.setContent {
            if (renderShowcase) {
                SkinDeckShowcaseCard(skin = activeSkin)
            } else {
                CompositionLocalProvider(LocalSkinTokens provides activeSkin) {
                    val suitCards = Rank.entries.map { Card(activeSuit, it) }
                    Row {
                        suitCards.forEach { card ->
                            PlayingCardView(
                                card = card,
                                skin = activeSkin,
                                reduceMotion = true,
                                fourColorDeck = activeSuit.ordinal % 2 == 1,
                                cardWidth = activeSkin.sizes.miniCardWidth,
                                cardHeight = activeSkin.sizes.miniCardHeight,
                            )
                        }
                    }
                }
            }
        }

        for (skin in SkinRegistry.allSkins) {
            // Render all 52 cards across 4 suits for this skin
            for (suit in Suit.entries) {
                composeRule.runOnIdle {
                    activeSkin = skin
                    activeSuit = suit
                    renderShowcase = false
                }
                composeRule.waitForIdle()
            }

            // Export crisp showcase PNG for every skin (Ace of Spades + J/Q/K + Card Back + Table + 4-col)
            composeRule.runOnIdle {
                activeSkin = skin
                renderShowcase = true
            }
            composeRule.waitForIdle()
            val contentRoot = composeRule.activity.findViewById<View>(android.R.id.content)
            val bmp = captureActivityBitmap(contentRoot)
            val pngFile = File(outDir, "${skin.id}_deck.png")
            FileOutputStream(pngFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            assertTrue("Screenshot missing or empty for ${skin.id}", pngFile.length() > 5_000L)
        }

        val generated = outDir.listFiles { f -> f.name.endsWith("_deck.png") }?.size ?: 0
        assertEquals(SkinRegistry.allSkins.size, generated)
    }

    private fun captureActivityBitmap(view: View): Bitmap {
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        composeRule.runOnUiThread {
            view.draw(canvas)
        }
        return bmp
    }

    private fun resolveScreenshotDir(): File {
        val direct = File("docs/screenshots/skins")
        val parent = File("../docs/screenshots/skins")
        return if (File("../settings.gradle.kts").exists()) parent else direct
    }

    private fun circlePoly(cx: Float, cy: Float, r: Float): List<Offset> = List(12) { i ->
        val a = (2.0 * Math.PI * i) / 12.0
        Offset(cx + (kotlin.math.cos(a) * r).toFloat(), cy + (kotlin.math.sin(a) * r).toFloat())
    }

    private fun rectPoly(l: Float, t: Float, r: Float, b: Float): List<Offset> =
        listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))
}

@androidx.compose.runtime.Composable
private fun SkinDeckShowcaseCard(skin: SkinDefinition) {
    CompositionLocalProvider(LocalSkinTokens provides skin) {
        Box(modifier = Modifier.size(width = 420.dp, height = 600.dp)) {
            ProceduralTableSurface(modifier = Modifier.fillMaxSize(), skin = skin)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(skin.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(skin.spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = skin.displayName,
                    style = skin.typography.displayTitle.copy(color = skin.colors.textPrimary),
                )
                BasicText(
                    text = skin.tagline,
                    style = skin.typography.bodySecondary.copy(color = skin.colors.textSecondary),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(skin.spacing.md, Alignment.CenterHorizontally),
                ) {
                    PlayingCardView(
                        card = Card(Suit.SPADES, Rank.ACE),
                        skin = skin,
                        reduceMotion = true,
                        cardWidth = skin.sizes.showcaseCardWidth,
                        cardHeight = skin.sizes.showcaseCardHeight,
                    )
                    PlayingCardView(
                        card = null,
                        faceDown = true,
                        skin = skin,
                        reduceMotion = true,
                        cardWidth = skin.sizes.showcaseCardWidth,
                        cardHeight = skin.sizes.showcaseCardHeight,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm, Alignment.CenterHorizontally),
                ) {
                    listOf(
                        Card(Suit.SPADES, Rank.JACK),
                        Card(Suit.HEARTS, Rank.QUEEN),
                        Card(Suit.DIAMONDS, Rank.KING),
                        Card(Suit.CLUBS, Rank.TEN),
                    ).forEach { card ->
                        PlayingCardView(
                            card = card,
                            skin = skin,
                            reduceMotion = true,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(skin.spacing.sm, Alignment.CenterHorizontally),
                ) {
                    listOf(
                        Card(Suit.SPADES, Rank.NINE),
                        Card(Suit.HEARTS, Rank.NINE),
                        Card(Suit.DIAMONDS, Rank.NINE),
                        Card(Suit.CLUBS, Rank.NINE),
                    ).forEach { card ->
                        PlayingCardView(
                            card = card,
                            skin = skin,
                            fourColorDeck = true,
                            reduceMotion = true,
                            cardWidth = skin.sizes.trickCardWidth,
                            cardHeight = skin.sizes.trickCardHeight,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Vector-path and pixel-cluster face heuristic detector for Gate G5.
 */
object FaceHeuristicDetector {
    private data class BoxStats(val cx: Float, val cy: Float, val width: Float, val height: Float, val area: Float)

    fun hasFaceLikeVectorStructure(geom: EmblemVectorGeometry): Boolean {
        val boxes = geom.closedPolygons.mapNotNull { poly ->
            if (poly.size < 3) return@mapNotNull null
            val minX = poly.minOf { it.x }
            val maxX = poly.maxOf { it.x }
            val minY = poly.minOf { it.y }
            val maxY = poly.maxOf { it.y }
            val w = maxX - minX
            val h = maxY - minY
            if (w <= 0.001f || h <= 0.001f) return@mapNotNull null
            BoxStats((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, w, h, w * h)
        }
        return detectEyesAndMouth(boxes, spanW = 2f, spanH = 2f, originX = 0f)
    }

    fun hasFaceLikePixelPattern(bitmap: Bitmap): Boolean {
        val left = (bitmap.width * 0.24f).toInt()
        val right = (bitmap.width * 0.76f).toInt()
        val top = (bitmap.height * 0.24f).toInt()
        val bottom = (bitmap.height * 0.76f).toInt()
        val w = (right - left).coerceAtLeast(1)
        val h = (bottom - top).coerceAtLeast(1)

        val bg = bitmap.getPixel(left, top)
        val bgR = android.graphics.Color.red(bg)
        val bgG = android.graphics.Color.green(bg)
        val bgB = android.graphics.Color.blue(bg)

        val fg = BooleanArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = bitmap.getPixel(left + x, top + y)
                val dr = abs(android.graphics.Color.red(px) - bgR)
                val dg = abs(android.graphics.Color.green(px) - bgG)
                val db = abs(android.graphics.Color.blue(px) - bgB)
                fg[y * w + x] = (dr + dg + db) > 95
            }
        }

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val boxes = mutableListOf<BoxStats>()
        val totalArea = (w * h).toFloat()

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                if (!fg[idx] || visited[idx]) continue
                val box = extractComponent(fg, visited, queue, idx, w, h, totalArea)
                if (box != null) boxes += box
            }
        }
        return detectEyesAndMouth(boxes, spanW = w.toFloat(), spanH = h.toFloat(), originX = 0f)
    }

    private fun extractComponent(
        fg: BooleanArray,
        visited: BooleanArray,
        queue: IntArray,
        startIdx: Int,
        w: Int,
        h: Int,
        totalArea: Float,
    ): BoxStats? {
        var head = 0
        var tail = 0
        queue[tail++] = startIdx
        visited[startIdx] = true
        var minX = startIdx % w
        var maxX = minX
        var minY = startIdx / w
        var maxY = minY
        var count = 0

        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % w
            val cy = cur / w
            count++
            if (cx < minX) minX = cx
            if (cx > maxX) maxX = cx
            if (cy < minY) minY = cy
            if (cy > maxY) maxY = cy
            val neighbors = intArrayOf(cur - 1, cur + 1, cur - w, cur + w)
            for (nb in neighbors) {
                if (nb !in fg.indices || visited[nb] || !fg[nb]) continue
                if (abs((nb % w) - cx) > 1) continue
                visited[nb] = true
                queue[tail++] = nb
            }
        }
        if (count < 16) return null
        val bw = (maxX - minX + 1).toFloat()
        val bh = (maxY - minY + 1).toFloat()
        if (bw / w >= 0.85f || bh / h >= 0.85f) return null
        return BoxStats(
            cx = (minX + maxX) * 0.5f - w * 0.5f,
            cy = (minY + maxY) * 0.5f - h * 0.5f,
            width = bw,
            height = bh,
            area = count / totalArea,
        )
    }

    private fun detectEyesAndMouth(boxes: List<BoxStats>, spanW: Float, spanH: Float, originX: Float): Boolean {
        if (boxes.size < 3) return false
        for (i in boxes.indices) {
            val a = boxes[i]
            if (!isEyeCandidate(a, spanW, spanH)) continue
            for (j in (i + 1) until boxes.size) {
                val b = boxes[j]
                if (!isEyeCandidate(b, spanW, spanH)) continue
                if (!areSymmetricEyes(a, b, spanW, spanH, originX)) continue
                val eyeY = (a.cy + b.cy) * 0.5f
                val eyeSep = abs(a.cx - b.cx)
                val hasMouth = boxes.indices.any { k ->
                    k != i && k != j && isMouthBelow(boxes[k], eyeY, eyeSep, spanW, spanH, originX)
                }
                if (hasMouth) return true
            }
        }
        return false
    }

    private fun isEyeCandidate(b: BoxStats, spanW: Float, spanH: Float): Boolean {
        val aspect = b.width / b.height
        return b.width / spanW <= 0.28f && b.height / spanH <= 0.28f && aspect in 0.45f..2.2f
    }

    private fun areSymmetricEyes(a: BoxStats, b: BoxStats, spanW: Float, spanH: Float, originX: Float): Boolean {
        val symmetricX = abs((a.cx + b.cx) * 0.5f - originX) < spanW * 0.08f
        val separatedX = abs(a.cx - b.cx) in (spanW * 0.14f)..(spanW * 0.65f)
        val levelY = abs(a.cy - b.cy) < spanH * 0.06f
        val similarSize = min(a.width, b.width) / max(a.width, b.width) > 0.65f
        return symmetricX && separatedX && levelY && similarSize
    }

    private fun isMouthBelow(
        m: BoxStats,
        eyeY: Float,
        eyeSep: Float,
        spanW: Float,
        spanH: Float,
        originX: Float,
    ): Boolean {
        val centeredMouth = abs(m.cx - originX) < spanW * 0.10f
        val belowEyes = m.cy - eyeY in (spanH * 0.12f)..(spanH * 0.55f)
        val wideMouth = m.width / m.height >= 1.8f && m.width >= eyeSep * 0.55f
        return centeredMouth && belowEyes && wideMouth
    }
}
