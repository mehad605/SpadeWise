# SpadeWise — Call Bridge Tutor Architecture

SpadeWise ("Call Bridge Tutor") is a 100% offline Android application built with Kotlin, Jetpack Compose, and a strict multi-module unidirectional architecture.

## Module Dependency Graph

```
        :app  (Compose UI, MVI, DataStore, Single Activity)
       /    \
      v      v
   :cards   :explain   (pure Kotlin/JVM localizable templates & claims audit)
   /    \      |
  v      v     v
:skins   |   :tutor    (pure Kotlin/JVM belief state, PIMC planner, claims engine)
         \   /
          v v
        :engine        (pure Kotlin/JVM rules, deterministic RNG, immutable state)
```

- **Strict acyclic DAG**: verified automatically on every build by `./gradlew checkModuleBoundaries`.
- **Zero Android dependencies** in `:engine`, `:tutor`, and `:explain`.
- **Zero network permissions**: `INTERNET` and `ACCESS_NETWORK_STATE` are absent from all manifests and verified by `checkNoInternetPermission` and `aapt2 dump permissions` on the release APK.
- **Zero reflection & zero global mutable state**: every engine transition is pure; opponent profiles are computed functionally from `PublicGameView.roundHistory`.

## Module Responsibilities

### `:engine` (`com.spadewise.engine`)
- `Card`, `Suit`, `Rank`: 52-card model (`id in 0..51`), Spades permanent trump.
- `DeterministicRng`: pure-Kotlin SplitMix64 PRNG guaranteeing byte-identical deals and logs across JVM versions and Android API levels (Gate G2).
- `RuleSet`: immutable configuration supporting `2..6` players (`floor(52/n)` cards dealt, `52 % n` removed out-of-play), `startingPlayerIndex`, `PlayDirection` (`CLOCKWISE`/`ANTICLOCKWISE`), `minCall..maxCall`, independent `underTolerance` (`0..3`) and `overTolerance` (`0..3`), `GameEndCondition` (`FirstToPoints` or `BestOfRounds`), `redealEnabled`, `ScoringStrategy` (`StandardDecimal`, `FlatPoint`, `ExactCallBonus`, `HighBidDouble`), and toggleable play rules (`mustFollowSuit`, `mustTrumpWhenVoid`, `mustBeatCurrentWinner`, `exposeRemovedCards`).
- `GameEngine`: pure stateless transition engine (`newMatch`, `legalCalls`, `legalMoves`, `apply`, `publicView`, `toCanonicalLog`). Enforced at `>= 95%` line coverage by JaCoCo (Gate G1).
- `PublicGameView`: information-safe seat projection hiding opponents' unplayed hands so `:tutor` can never peek at hidden cards.

### `:tutor` (`com.spadewise.tutor`)
- `BeliefState`: reconstructs unseen cards, proven suit voids, proven trump voids, and upper-bound rank caps inferred from `mustBeatCurrentWinner` strictly from `PublicGameView`.
- `ProbabilityMath`: precomputed 53×53 Pascal's triangle supporting exact Inclusion-Exclusion multivariate hypergeometric void & ruff-threat probabilities.
- `OpponentModel` (`OpponentProfileStore`): estimates opponent policy mix (`OPTIMAL`, `GREEDY`, `CAUTIOUS`, `NOISY`), bid bias, and bust rate from completed rounds.
- `BeliefSampler`: constraint-satisfaction deal sampler generating 52-bit hand bitmasks matching voids, rank caps, hidden removed cards, and bid-implied importance weighting.
- `FastPlayout`: allocation-free bitmask simulator matching `GameEngine` legal moves identically, enabling dozens of full round playouts well inside the `300 ms` p95 budget (Gate G8).
- `ClaimsEngine`: mathematically sound verifier ensuring `GUARANTEED` claims hold across all consistent deals and adversarial defenses (Gate G3: `0` false guaranteed claims, `ECE <= 0.03`).
- `TutorEngine`: `adviseCall`, `advisePlay`, `decide`, and `reviewActions` (post-game EV-loss and blunder detection).

### `:explain` (`com.spadewise.explain`)
- `TemplateCatalog` & `ExplanationBuilder`: turns `CallInsight`, `PlayInsight`, and `MoveReview` into localized (`EN`, `ES`) structured sections covering guaranteed vs probable tricks, suit-length math, inferred voids, turn order, call EV comparison, top-3 card EV table, and opponent notes.
- `ExplanationQualityAuditor`: programmatically verifies coverage and claims safety across all five rubric dimensions.

### `:skins` (`com.spadewise.skins`)
- Pure data tokens (`SkinDefinition`, `SkinColors`, `SkinTypography`, `SkinSpacing`, `SkinRadii`, `SkinSizes`, `SkinMaterial`, `SkinOrnament`, `CardBackParams`, `TableTextureParams`, `SkinMotionProfile`, `SkinCourtEmblems`) + bundled glyph-subsetted SIL OFL fonts (`res/font/`).
- `CourtEmblemAllowlist`: PR-reviewed non-figurative heraldic emblem registry mirrored in `skins/court-emblem-allowlist.txt` (Gate G5).
- `SkinValidator`: enforces WCAG AA contrast (`>= 4.5:1`), 4-colour CIE Lab `ΔE >= 28`, allowlisted court emblems, `>= 48 dp` touch targets, and unique `(MaterialKind, OrnamentLanguage, PaletteFamily)` across all 8+ skins (Gate G10).

### `:cards` (`com.spadewise.cards`)
- Zero-raster procedural Compose `Canvas` renderers (`PlayingCardView`, `SuitPipRenderer`, `AceOfSpadesCrestRenderer`, `CourtEmblemRenderer`, `CardBackRenderer`, `ProceduralTableSurface`).
- `MaterialShimmer`: AGSL `RuntimeShader` specular + micro-glitter sweep on API 33+ with gradient-sweep fallback on API < 33 and `reduceMotion` freeze.
- Reads 100% of colours, fonts, and dimensions from `LocalSkinTokens.current` (enforced by Gate G6 `checkSkinPurity`).

### `:app` (`com.spadewise.app`)
- Unidirectional MVI: immutable `AppUiState`, sealed `AppIntent`, pure-Kotlin `GameSessionController` (fuzz-tested across 10,000 games in Gate G4), `SpadeWiseViewModel`, and offline `AppPreferencesStore` (DataStore Preferences).
- Screens: `SetupScreen`, `TableScreen` (with 1-tap expandable `TutorInsightDrawer` and mid-game seat-mode switcher), `ReviewScreen`, and `GlossaryScreen`.
