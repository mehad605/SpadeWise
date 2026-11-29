package com.spadewise.skins

/**
 * Court card rank slot bound to an allowlisted non-figurative heraldic emblem.
 */
enum class CourtRankSlot(val code: String) {
    JACK("J"),
    QUEEN("Q"),
    KING("K"),
}

/**
 * Metadata entry for one PR-reviewed, strictly non-figurative court emblem.
 */
data class CourtEmblemSpec(val id: String, val rankSlot: CourtRankSlot, val description: String)

/**
 * Authoritative allowlist of non-figurative court-card emblem IDs (Gate G5).
 *
 * Mirrors `skins/court-emblem-allowlist.txt` verbatim. Zero faces, humans, animals, creatures,
 * skulls, masks, eyes, pumpkins, ghosts, robots, or silhouettes are permitted.
 */
object CourtEmblemAllowlist {
    /** All approved court emblem specifications. */
    val ENTRIES: List<CourtEmblemSpec> = listOf(
        // Jack emblems
        CourtEmblemSpec("blade_dagger", CourtRankSlot.JACK, "Symmetric forged heraldic dagger blade"),
        CourtEmblemSpec("ornate_key", CourtRankSlot.JACK, "Architectural bow-and-bit vault key"),
        CourtEmblemSpec("halberd_spear", CourtRankSlot.JACK, "Minimal diamond-tip halberd spearhead"),
        CourtEmblemSpec("lantern_frame", CourtRankSlot.JACK, "Empty wrought-iron hexagonal lantern frame (no face)"),
        CourtEmblemSpec("evergreen_bell", CourtRankSlot.JACK, "Geometric ribbed holiday bell with ribbon bow"),
        CourtEmblemSpec("iron_gate_key", CourtRankSlot.JACK, "Weathered skeleton gate key with trefoil bow"),
        CourtEmblemSpec("lancet_pike", CourtRankSlot.JACK, "Cathedral gothic pointed lance tip"),
        CourtEmblemSpec("circuit_blade", CourtRankSlot.JACK, "Chamfered angular circuit data-blade"),
        // Queen emblems
        CourtEmblemSpec("royal_chalice", CourtRankSlot.QUEEN, "Symmetric heraldic goblet chalice"),
        CourtEmblemSpec("compass_rose", CourtRankSlot.QUEEN, "Eight-point geometric precision compass rose"),
        CourtEmblemSpec("crescent_diadem", CourtRankSlot.QUEEN, "Minimal geometric crescent and star crest"),
        CourtEmblemSpec("briar_leaf_crest", CourtRankSlot.QUEEN, "Botanical autumn maple leaf and briar stem"),
        CourtEmblemSpec("holly_wreath", CourtRankSlot.QUEEN, "Twin symmetrical holly leaves and circular berries"),
        CourtEmblemSpec("weathered_hourglass", CourtRankSlot.QUEEN, "Geometric twin-cone stone hourglass"),
        CourtEmblemSpec(
            "rose_window_rosette",
            CourtRankSlot.QUEEN,
            "Twelve-petal gothic cathedral rose-window tracery",
        ),
        CourtEmblemSpec("prism_core", CourtRankSlot.QUEEN, "Nested hexagonal optical crystal prism"),
        // King emblems
        CourtEmblemSpec("imperial_crown", CourtRankSlot.KING, "Five-spire heraldic baroque crown"),
        CourtEmblemSpec("geometric_obelisk", CourtRankSlot.KING, "Technical faceted precision obelisk"),
        CourtEmblemSpec("scepter_orb", CourtRankSlot.KING, "Minimalist banded orb and vertical finial scepter"),
        CourtEmblemSpec("wrought_scepter", CourtRankSlot.KING, "Twisted wrought-iron lantern finial scepter"),
        CourtEmblemSpec("starburst_crown", CourtRankSlot.KING, "Eight-point winter star and twin-band crown"),
        CourtEmblemSpec("stone_monolith", CourtRankSlot.KING, "Carved architectural archway monolith pillar"),
        CourtEmblemSpec("cathedral_spire", CourtRankSlot.KING, "Pointed gothic spire with quatrefoil frame"),
        CourtEmblemSpec("hex_citadel", CourtRankSlot.KING, "Tiered chamfered neon hexagon citadel crest"),
    )

    /** Fast lookup map by emblem ID. */
    val BY_ID: Map<String, CourtEmblemSpec> = ENTRIES.associateBy { it.id }

    /** Set of all allowlisted emblem IDs. */
    val ALLOWED_IDS: Set<String> = BY_ID.keys

    /** Returns true iff [emblemId] is allowlisted for [slot]. */
    fun isAllowed(emblemId: String, slot: CourtRankSlot): Boolean = BY_ID[emblemId]?.rankSlot == slot
}
