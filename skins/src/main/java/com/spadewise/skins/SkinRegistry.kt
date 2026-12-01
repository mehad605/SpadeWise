package com.spadewise.skins

/**
 * Central registry of all available skins in `:skins`.
 *
 * Adding a new skin requires defining a [SkinDefinition] in `:skins` and adding it to [allSkins].
 * No code changes in `:cards` or `:app` are required.
 */
object SkinRegistry {
    /** Ordered list of all registered skins (minimum 8 required). */
    val allSkins: List<SkinDefinition> = listOf(
        SkinCatalog.ClassicGoldFoil,
        SkinCatalog.GrandSalonFelt,
        SkinCatalog.LamplightNightTable,
        SkinCatalog.MatteNoirBlue,
        SkinCatalog.BlackGoldMinimal,
        SkinCatalog.Halloween,
        SkinCatalog.Christmas,
        SkinCatalog.Graveyard,
        SkinCatalog.Gothic,
        SkinCatalog.Cyberpunk,
    )

    /** Default initial skin on first launch. */
    val defaultSkin: SkinDefinition = SkinCatalog.ClassicGoldFoil

    private val byId: Map<String, SkinDefinition> = allSkins.associateBy { it.id }

    /** Looks up a skin by [id], falling back to [defaultSkin] when unknown. */
    fun findById(id: String): SkinDefinition = byId[id] ?: defaultSkin
}
