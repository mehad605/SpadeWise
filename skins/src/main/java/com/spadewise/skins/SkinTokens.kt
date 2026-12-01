package com.spadewise.skins

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Signature physical material rendered via AGSL RuntimeShader (API 33+) or gradient fallback. */
enum class MaterialKind {
    GOLD_GLITTER_FOIL,
    MATTE_NOIR_PAPER,
    SATIN_MINIMAL_FOIL,
    WROUGHT_IRON_MATTE,
    PINE_VELVET_EMBOSS,
    WEATHERED_SLATE_BONE,
    CATHEDRAL_VELLUM_SILVER,
    ANODIZED_NEON_CARBON,
}

/** Ornament & filigree drawing language governing card borders and Ace of Spades crests. */
enum class OrnamentLanguage {
    BAROQUE_FILIGREE_RIBBON,
    TECHNICAL_LINE_ART,
    SWISS_MINIMAL_NEGATIVE,
    BOTANICAL_BRIAR_LANTERN,
    HOLLY_STARBURST_GARLAND,
    IRONWORK_GATE_LICHEN,
    LANCET_ROSE_TRACERY,
    PCB_CHAMFERED_HEX,
}

/** High-level palette family ensuring zero duplicate visual worlds across skins. */
enum class PaletteFamily {
    OBSIDIAN_BURNISHED_GOLD,
    CARBON_COBALT_CYAN,
    ONYX_CHAMPAGNE_BRASS,
    CHARCOAL_EMBER_PLUM,
    SPRUCE_CRIMSON_GOLD,
    SLATE_BONE_VERDIGRIS,
    CATHEDRAL_SILVER_OXBLOOD,
    VOID_INDIGO_NEON_MAGENTA,
    EMERALD_BAIZE_BRASS,
    WALNUT_TUNGSTEN_PARCHMENT,
}

/** Side placement of the persistent Coach panel on wide screens. */
enum class CoachPanelPlacement {
    RIGHT_LEDGER,
    LEFT_SIDECAR,
}

/** Pip geometry dialect for suits (`♠ ♥ ♦ ♣`). */
enum class SuitGlyphStyle {
    CLASSIC_SERIF,
    GEOMETRIC_LINE,
    MINIMAL_OVERSIZED,
    BOTANICAL_SHARP,
    FESTIVE_ROUNDED,
    CHISELED_SLATE,
    LANCET_GOTHIC,
    CHAMFERED_TECH,
}

/** Procedural card-back tessellation generator family. */
enum class TessellationKind {
    BAROQUE_DIAMOND_LATTICE,
    ISOMETRIC_LINE_GRID,
    MINIMAL_CONCENTRIC_LOZENGE,
    BRIAR_INTERLACE,
    STARBURST_QUILT,
    IRON_GATE_OGEE,
    CATHEDRAL_ROSE_MATRIX,
    HEX_CIRCUIT_MESH,
}

/** Procedural table surface texture style. */
enum class TableTextureKind {
    BAIZE_GOLD_GRAIN,
    MATTE_CARBON_MICRO,
    SATIN_ONYX_SHEEN,
    WROUGHT_EMBER_GRAIN,
    SPRUCE_VELVET_WEAVE,
    SLATE_FROST_NOISE,
    VELLUM_CROSSHATCH,
    SCANLINE_HEX_GRID,
}

/** Material shader and shimmer parameters. */
@Immutable
data class SkinMaterial(
    val kind: MaterialKind,
    val shimmerIntensity: Float,
    val specularAngleDeg: Float,
    val glitterDensity: Float,
    val metallicSweepColor: Color,
    val roughness: Float,
)

/** Ornament and Ace of Spades hero crest parameters. */
@Immutable
data class SkinOrnament(
    val language: OrnamentLanguage,
    val crestScale: Float,
    val filigreeRings: Int,
    val hasRibbonBanner: Boolean,
    val cornerMotifComplexity: Int,
    val frameInsetDp: Dp,
)

/** Procedural card-back generator parameters. */
@Immutable
data class CardBackParams(
    val tessellation: TessellationKind,
    val seed: Long,
    val symmetryFold: Int,
    val gridDensity: Int,
    val strokeWidth: Dp,
    val hasCentralMedallion: Boolean,
)

/** Procedural table texture parameters. */
@Immutable
data class TableTextureParams(
    val kind: TableTextureKind,
    val grainIntensity: Float,
    val vignetteStrength: Float,
    val patternScale: Float,
)

/** Motion profile tuned per skin (durations in ms). */
@Immutable
data class SkinMotionProfile(
    val dealStaggerMs: Int,
    val playDurationMs: Int,
    val sweepDurationMs: Int,
    val callStampMs: Int,
    val shimmerCycleMs: Int,
    val pressScale: Float,
    val reducedMotionFadeMs: Int,
)

/** Allowlisted court-card emblem IDs (strictly non-figurative). */
@Immutable
data class SkinCourtEmblems(val jackEmblemId: String, val queenEmblemId: String, val kingEmblemId: String)

/** Complete semantic colour token system for UI chrome, table, card face, suits, and card back. */
@Immutable
data class SkinColors(
    val tableBase: Color,
    val tableSecondary: Color,
    val tableTextureAccent: Color,
    val tableVignette: Color,
    val surfaceBase: Color,
    val surfaceRaised: Color,
    val surfaceOverlay: Color,
    val surfaceInset: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val accentPrimary: Color,
    val onAccentPrimary: Color,
    val accentMuted: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textMuted: Color,
    val statusSuccess: Color,
    val statusWarning: Color,
    val statusDanger: Color,
    val statusInfo: Color,
    val cardStock: Color,
    val cardStockEdge: Color,
    val cardInnerFrame: Color,
    val cardOrnament: Color,
    val cardCrestPrimary: Color,
    val cardCrestSecondary: Color,
    val cardShadow: Color,
    val spadeInk: Color,
    val heartInk: Color,
    val diamondInk: Color,
    val clubInk: Color,
    val fourColorSpade: Color,
    val fourColorHeart: Color,
    val fourColorDiamond: Color,
    val fourColorClub: Color,
    val cardBackBase: Color,
    val cardBackPatternPrimary: Color,
    val cardBackPatternSecondary: Color,
    val cardBackBorder: Color,
    val transparent: Color = Color(0x00000000),
    val scrim: Color = Color(0xB3000000),
)

/** Typography token scale driven by bundled subsetted OFL fonts. */
@Immutable
data class SkinTypography(
    val displayFamily: FontFamily,
    val indexFamily: FontFamily,
    val bodyFamily: FontFamily,
    val monoFamily: FontFamily,
    val displayTitle: TextStyle,
    val screenHeading: TextStyle,
    val sectionTitle: TextStyle,
    val bodyPrimary: TextStyle,
    val bodySecondary: TextStyle,
    val labelMedium: TextStyle,
    val labelSmall: TextStyle,
    val tabularValue: TextStyle,
    val cardIndexRank: TextStyle,
    val cardIndexSuit: TextStyle,
    val cardHeroRank: TextStyle,
)

/** 4/8 dp spacing rhythm tokens. */
@Immutable
data class SkinSpacing(
    val none: Dp = 0.dp,
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
)

/** Concentric corner radius tokens. */
@Immutable
data class SkinRadii(val cardOuter: Dp, val cardInner: Dp, val button: Dp, val chip: Dp, val sheet: Dp, val badge: Dp)

/** Component sizing and stroke tokens so `:cards` and `:app` contain zero dimension literals. */
@Immutable
data class SkinSizes(
    val cardWidth: Dp = 74.dp,
    val cardHeight: Dp = 108.dp,
    val showcaseCardWidth: Dp = 132.dp,
    val showcaseCardHeight: Dp = 192.dp,
    val trickCardWidth: Dp = 66.dp,
    val trickCardHeight: Dp = 96.dp,
    val miniCardWidth: Dp = 36.dp,
    val miniCardHeight: Dp = 52.dp,
    val touchTargetMin: Dp = 48.dp,
    val strokeHairline: Dp = 1.dp,
    val strokeMedium: Dp = 1.5.dp,
    val strokeThick: Dp = 2.5.dp,
    val elevationNone: Dp = 0.dp,
    val elevationCard: Dp = 4.dp,
    val elevationSheet: Dp = 10.dp,
    val handSelectedLift: Dp = 14.dp,
    val seatBadgeHeight: Dp = 38.dp,
    val swatchSize: Dp = 28.dp,
    val iconSm: Dp = 18.dp,
    val iconMd: Dp = 24.dp,
    val dividerThickness: Dp = 1.dp,
    val progressBarHeight: Dp = 6.dp,
    val wideLayoutBreakpoint: Dp = 840.dp,
    val coachSidePanelWidth: Dp = 360.dp,
    val trickRailSlotHeight: Dp = 10.dp,
)

/**
 * Complete, self-contained skin specification.
 *
 * Adding a new skin requires defining a [SkinDefinition] and registering it in [SkinRegistry]
 * inside `:skins` — zero edits outside `:skins`.
 */
@Immutable
data class SkinDefinition(
    val id: String,
    val displayName: String,
    val tagline: String,
    val paletteFamily: PaletteFamily,
    val material: SkinMaterial,
    val ornament: SkinOrnament,
    val suitGlyphStyle: SuitGlyphStyle,
    val cardBack: CardBackParams,
    val tableTexture: TableTextureParams,
    val motion: SkinMotionProfile,
    val courtEmblems: SkinCourtEmblems,
    val colors: SkinColors,
    val typography: SkinTypography,
    val spacing: SkinSpacing = SkinSpacing(),
    val radii: SkinRadii,
    val sizes: SkinSizes = SkinSizes(),
    val coachPanelPlacement: CoachPanelPlacement = CoachPanelPlacement.RIGHT_LEDGER,
)

/** CompositionLocal providing the active [SkinDefinition] to `:cards` and `:app`. */
val LocalSkinTokens = staticCompositionLocalOf<SkinDefinition> {
    SkinRegistry.defaultSkin
}
