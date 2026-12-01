package com.spadewise.skins

/**
 * Public facade exposing all 10 built-in physical-deck skins.
 */
object SkinCatalog {
    /** 1. Classic Gold Foil: burnished gold glitter foil & baroque filigree. */
    val ClassicGoldFoil: SkinDefinition get() = CoreDeckSkins.ClassicGoldFoil

    /** 2. Grand Salon Felt: emerald baize table, saddle leather & burnished brass with ivory linen cards. */
    val GrandSalonFelt: SkinDefinition get() = SalonAndNightSkins.GrandSalonFelt

    /** 3. Lamplight Night Table: oiled walnut table, warm tungsten brass & low-glare cream study deck. */
    val LamplightNightTable: SkinDefinition get() = SalonAndNightSkins.LamplightNightTable

    /** 2. Matte Noir Blue: matte black paper & cool cobalt technical line-art. */
    val MatteNoirBlue: SkinDefinition get() = CoreDeckSkins.MatteNoirBlue

    /** 3. Black & Gold Minimal: oversized Swiss pips, negative space & satin champagne foil. */
    val BlackGoldMinimal: SkinDefinition get() = MinimalAndAutumnSkins.BlackGoldMinimal

    /** 4. Halloween (Autumn Lantern): wrought-iron charcoal, ember amber & briar leaf filigree. */
    val Halloween: SkinDefinition get() = MinimalAndAutumnSkins.Halloween

    /** 5. Christmas (Winter Holly): spruce velvet, cream embossed linen & crimson starburst. */
    val Christmas: SkinDefinition get() = ThemeDeckSkins.Christmas

    /** 6. Graveyard (Weathered Slate): moonlit bone-ash stock, iron gate lattice & verdigris. */
    val Graveyard: SkinDefinition get() = ThemeDeckSkins.Graveyard

    /** 7. Gothic (Cathedral Gothic): onyx vellum, sterling lancet arches & oxblood tracery. */
    val Gothic: SkinDefinition get() = GothicAndCyberSkins.Gothic

    /** 8. Cyberpunk (Neon Circuit): brushed carbon, electric cyan & chamfered PCB hex traces. */
    val Cyberpunk: SkinDefinition get() = GothicAndCyberSkins.Cyberpunk
}
