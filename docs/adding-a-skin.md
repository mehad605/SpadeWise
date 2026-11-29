# Adding a New Skin to SpadeWise

Adding a brand-new physical deck skin requires **zero changes outside `:skins`**. Every card face, Ace of Spades filigree crest, court emblem, card back tessellation, table surface, and UI screen adapts automatically from your `SkinDefinition`.

## Prerequisites & Constraints

Before defining a new skin, confirm your design satisfies every hard gate:

1. **Unique Visual Tuple**: Your skin must choose a combination of `(MaterialKind, OrnamentLanguage, PaletteFamily)` not already used by any skin in `SkinRegistry.allSkins` (or add a new enum constant in `:skins` if introducing a new palette family).
2. **WCAG AA Contrast (Gate G10)**:
   - Every suit ink (`spadeInk`, `heartInk`, `diamondInk`, `clubInk`, and all four `fourColor*` tokens) MUST achieve **>= 4.5:1** contrast ratio against `cardStock`.
   - `textPrimary` and `textSecondary` MUST achieve **>= 4.5:1** against `surfaceBase`, `surfaceRaised`, `surfaceOverlay`, and `tableBase`.
   - `onAccentPrimary` vs `accentPrimary` MUST achieve **>= 4.5:1**.
   - `cardBackPatternPrimary` vs `cardBackBase` MUST achieve **>= 3.0:1**.
3. **4-Colour Deck Distinguishability**: Every pair of `(fourColorSpade, fourColorHeart, fourColorDiamond, fourColorClub)` MUST have CIE Lab perceptual distance **ΔE >= 28.0**.
4. **Strict Face Rule (Gate G5)**: `courtEmblems` (`jackEmblemId`, `queenEmblemId`, `kingEmblemId`) MUST use IDs from `skins/court-emblem-allowlist.txt` matching their rank slot (`J`, `Q`, `K`). Never use faces, skulls, eyes, masks, animals, or pumpkins.
5. **Zero Raster Assets**: Use only subsetted OFL fonts in `skins/src/main/res/font/` (or reuse existing `SkinFonts.*`) and procedural parameters.

## Step-by-Step Guide

### Step 1: Create a `SkinDefinition` inside `:skins`

Create a new file in `skins/src/main/java/com/spadewise/skins/`, e.g. `SampleCobaltIvorySkin.kt`:

```kotlin
package com.spadewise.skins

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Sample deck skin: Matte Ivory stock with Cobalt Foil filigree. */
val SampleCobaltIvorySkin: SkinDefinition = SkinDefinition(
    id = "sample_cobalt_ivory",
    displayName = "Cobalt Ivory",
    tagline = "Satin alabaster stock with burnished cobalt compass filigree",
    paletteFamily = PaletteFamily.OBSIDIAN_BURNISHED_GOLD,
    material = SkinMaterial(
        kind = MaterialKind.MATTE_NOIR_PAPER,
        shimmerIntensity = 0.40f,
        specularAngleDeg = 30f,
        glitterDensity = 0.05f,
        metallicSweepColor = Color(0xFFB5DCFF),
        roughness = 0.55f,
    ),
    ornament = SkinOrnament(
        language = OrnamentLanguage.LANCET_ROSE_TRACERY,
        crestScale = 1.0f,
        filigreeRings = 2,
        hasRibbonBanner = false,
        cornerMotifComplexity = 2,
        frameInsetDp = 5.dp,
    ),
    suitGlyphStyle = SuitGlyphStyle.CLASSIC_SERIF,
    cardBack = CardBackParams(
        tessellation = TessellationKind.ISOMETRIC_LINE_GRID,
        seed = 0xC0BA_1701L,
        symmetryFold = 4,
        gridDensity = 6,
        strokeWidth = 1.1.dp,
        hasCentralMedallion = true,
    ),
    tableTexture = TableTextureParams(
        kind = TableTextureKind.SLATE_FROST_NOISE,
        grainIntensity = 0.12f,
        vignetteStrength = 0.42f,
        patternScale = 1.0f,
    ),
    motion = SkinMotionProfile(
        dealStaggerMs = 36,
        playDurationMs = 185,
        sweepDurationMs = 270,
        callStampMs = 160,
        shimmerCycleMs = 5600,
        pressScale = 0.97f,
        reducedMotionFadeMs = 115,
    ),
    courtEmblems = SkinCourtEmblems(
        jackEmblemId = "ornate_key",
        queenEmblemId = "compass_rose",
        kingEmblemId = "geometric_obelisk",
    ),
    colors = SkinColors(
        tableBase = Color(0xFF0E1624),
        tableSecondary = Color(0xFF162338),
        tableTextureAccent = Color(0xFF8CC4FF),
        tableVignette = Color(0xFF070C14),
        surfaceBase = Color(0xFF111B2B),
        surfaceRaised = Color(0xFF19273D),
        surfaceOverlay = Color(0xFF21334F),
        surfaceInset = Color(0xFF0B121D),
        borderSubtle = Color(0x368CC4FF),
        borderStrong = Color(0x998CC4FF),
        accentPrimary = Color(0xFF8CC4FF),
        onAccentPrimary = Color(0xFF071324),
        accentMuted = Color(0x2E8CC4FF),
        textPrimary = Color(0xFFF4F8FC),
        textSecondary = Color(0xFFC2D5E8),
        textTertiary = Color(0xFF93AEC9),
        textMuted = Color(0xFF708BA8),
        statusSuccess = Color(0xFF63E0A4),
        statusWarning = Color(0xFFF4C862),
        statusDanger = Color(0xFFFF7A88),
        statusInfo = Color(0xFF8CC4FF),
        cardStock = Color(0xFFF6F5F0),
        cardStockEdge = Color(0xFF8CA4BE),
        cardInnerFrame = Color(0xFF1B4B8A),
        cardOrnament = Color(0xFF2962A8),
        cardCrestPrimary = Color(0xFF143A6E),
        cardCrestSecondary = Color(0xFF3E78BA),
        cardShadow = Color(0x78000000),
        spadeInk = Color(0xFF102442),
        heartInk = Color(0xFFA3182B),
        diamondInk = Color(0xFFA3182B),
        clubInk = Color(0xFF102442),
        fourColorSpade = Color(0xFF102442),
        fourColorHeart = Color(0xFFA8182C),
        fourColorDiamond = Color(0xFF1252A8),
        fourColorClub = Color(0xFF146B43),
        cardBackBase = Color(0xFF12284A),
        cardBackPatternPrimary = Color(0xFFA6D2FF),
        cardBackPatternSecondary = Color(0xFF4F84BD),
        cardBackBorder = Color(0xFFA6D2FF),
    ),
    typography = SkinFonts.buildTypography(
        display = SkinFonts.CinzelBold,
        index = SkinFonts.SpaceGroteskBold,
        body = SkinFonts.SpaceGroteskMedium,
    ),
    radii = SkinRadii(
        cardOuter = 10.dp,
        cardInner = 5.dp,
        button = 8.dp,
        chip = 6.dp,
        sheet = 16.dp,
        badge = 6.dp,
    ),
)
```

### Step 2: Register the Skin in `SkinRegistry.kt`

Add your new skin to `SkinRegistry.allSkins` in `skins/src/main/java/com/spadewise/skins/SkinRegistry.kt`:

```kotlin
val allSkins: List<SkinDefinition> = listOf(
    // ... existing skins ...
    SampleCobaltIvorySkin,
)
```

### Step 3: Validate & Generate Screenshots

Run the automated checks — they automatically pick up every entry in `SkinRegistry.allSkins`:

```bash
./gradlew :skins:testDebugUnitTest :cards:testDebugUnitTest :app:testDebugUnitTest checkSkinPurity detekt ktlintCheck
```

Inspect `docs/screenshots/skins/<your_skin_id>_deck.png` and `docs/screenshots/app/<your_skin_id>_*.png` against `docs/design-principles.md`.

> **CI Verification (Gate G9)**: `scripts/verify_sample_skin_from_docs.sh` extracts the Kotlin snippet directly from this document, registers it temporarily in `:skins`, runs `:skins:testDebugUnitTest` and `:cards:compileDebugKotlin`, and restores the working tree—proving a newcomer can add a valid skin from this guide alone.
