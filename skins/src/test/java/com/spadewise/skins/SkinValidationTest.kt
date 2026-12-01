package com.spadewise.skins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Gate G10 (WCAG AA contrast >= 4.5:1 & 4-colour distinguishability),
 * Gate G5 (allowlist sync with PR-reviewed file), and Design uniqueness checks.
 */
class SkinValidationTest {

    @Test
    fun `all registered skins pass WCAG AA contrast, 4-colour separation, allowlist, and uniqueness`() {
        assertTrue("Expected at least 10 skins", SkinRegistry.allSkins.size >= 10)
        val errors = SkinValidator.validateCatalog(SkinRegistry.allSkins)
        assertEquals("Skin catalog validation errors:\n${errors.joinToString("\n")}", emptyList<String>(), errors)

        SkinRegistry.allSkins.forEach { skin ->
            val report = SkinValidator.validateSkin(skin)
            assertTrue(
                "Skin ${skin.id} failed validation: ${report.errors}",
                report.isValid,
            )
            assertTrue(
                "Skin ${skin.id} min contrast ${report.minContrastRatio} < 4.5",
                report.minContrastRatio >= SkinValidator.WCAG_AA_TEXT_MIN,
            )
            assertTrue(
                "Skin ${skin.id} min 4-colour ΔE ${report.minFourColorDeltaE} < 28",
                report.minFourColorDeltaE >= SkinValidator.MIN_FOUR_COLOR_DELTA_E,
            )
        }
    }

    @Test
    fun `PR-reviewed allowlist file matches CourtEmblemAllowlist exactly and forbids faces`() {
        val allowlistFile = File("court-emblem-allowlist.txt").let {
            if (it.exists()) it else File("skins/court-emblem-allowlist.txt")
        }
        assertTrue("Allowlist file must exist at ${allowlistFile.path}", allowlistFile.exists())

        val parsedIds = mutableMapOf<String, String>()
        val forbiddenWords = listOf("face", "skull", "ghost", "human", "animal", "eyes", "mouth", "mask", "robot")
        allowlistFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                val parts = line.split(":")
                assertEquals("Malformed allowlist line: $line", 3, parts.size)
                val (id, rankCode, desc) = parts
                parsedIds[id] = rankCode
                val lowerId = id.lowercase()
                forbiddenWords.forEach { bad ->
                    assertTrue("Forbidden term '$bad' in emblem id '$id'", !lowerId.contains(bad))
                }
                assertTrue("Emblem description must be non-empty", desc.isNotBlank())
            }

        assertEquals(CourtEmblemAllowlist.ALLOWED_IDS, parsedIds.keys)
        CourtEmblemAllowlist.ENTRIES.forEach { spec ->
            assertEquals("Rank mismatch for ${spec.id}", spec.rankSlot.code, parsedIds[spec.id])
        }
    }

    @Test
    fun `registry lookup resolves every skin and falls back safely`() {
        SkinRegistry.allSkins.forEach { skin ->
            assertEquals(skin, SkinRegistry.findById(skin.id))
        }
        assertEquals(SkinRegistry.defaultSkin, SkinRegistry.findById("nonexistent_skin"))
    }

    @Test
    fun `salon and lamplight skins are registered with expected placement and pass validation`() {
        val salon = SkinRegistry.allSkins.firstOrNull { it.id == "grand_salon_felt" }
        val lamplight = SkinRegistry.allSkins.firstOrNull { it.id == "lamplight_night_table" }
        assertTrue("grand_salon_felt must be registered", salon != null)
        assertTrue("lamplight_night_table must be registered", lamplight != null)
        assertEquals(CoachPanelPlacement.RIGHT_LEDGER, salon!!.coachPanelPlacement)
        assertEquals(CoachPanelPlacement.LEFT_SIDECAR, lamplight!!.coachPanelPlacement)
        assertEquals(emptyList<String>(), SkinValidator.validateCatalog(SkinRegistry.allSkins))
    }
}
