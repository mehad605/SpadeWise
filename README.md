# SpadeWise — Call Bridge Tutor

An offline-first Android app (Kotlin + Jetpack Compose) that teaches **Call Bridge / Call Break** by playing or advising on every bid and card with **mathematically valid reasoning**, built around **8 bespoke physical-deck skins rendered 100% in code** (zero raster assets, zero `INTERNET` permission).

---

## Key Features

- **Configurable Call Bridge Engine (`:engine`)**: Immutable `RuleSet` supporting **2–6 players**, random out-of-play card removal (`52 % n`), permanent Spades trump, directional play (clockwise / anticlockwise), independent under/over tolerance windows (`[call, call + overTol]`), optional redeals, toggleable play constraints (follow suit, must trump when void, must beat current winner), and first-to-X or best-of-N scoring. Fully seedable and byte-for-byte deterministic.
- **Mathematically Sound Tutor AI (`:tutor`)**: Belief-state tracking (proven voids, must-beat rank caps, removed cards, multi-round & online in-round opponent profiling), bitmask PIMC search under mixed opponent policies (`FastPlayout`), exact 6-card bitmask best-response `EndgameSolver`, an offline-trained `~10 KB` call-conditioned residual calibration & bid-EV MLP (`SelfPlayBidModel`), and a formal **`ClaimsEngine`** that guarantees **0 false `"guaranteed"` claims** (e.g. `A♥` is never claimed guaranteed while unseen Spades remain).
- **Plain-Language Explanations, Teaching Modes & Full Bangla (`বাংলা`) + English Support (`:explain`, `:app`)**:
  - **1-tap `EN | বাংলা` switching**: Instant bilingual UI, Coach tips, `"Why?"` explanations, Post-Game Review, and strategy Guide with offline bundled `NotoSansBengaliUI` typography and persisted locale preference.
  - **Calm, progressive-disclosure HCI UI**: Streamlined Setup with one-tap presets (`Classic 4P` / `Quick 3 Rd` / `Strict Exact`) and a collapsible `"Customize seats & rules"` drawer keeping 100% of engine rules accessible; decluttered Table top bar with a consolidated Table Options sheet; human-readable opponent trick progress bars; smooth GPU-accelerated Compose animations honoring Reduce Motion.
  - **Per-seat control**: Human, AI-Opponent, or *Tutor plays my hand* (switchable mid-game).
  - **Coach Hints & Quiz Me**: Live card-lift highlights with tappable Coach tips, or pick your move first and compare EV against the Tutor before committing.
  - **1-tap `"Why?"` Drawer**: Conversational zero-jargon **Simple takeaway** + clean visual comparison table upfront, with an expandable **"Show detailed math & odds"** drawer for exact hypergeometric suit-length math, inferred voids, and opponent profiles (EN, BN, & ES bundles).
  - **Post-Game Review & Guide**: 3-stat match summary, blunder/slip filters, expandable plain-language coaching, and offline strategy guide.
- **Accessibility & Offline Purity**:
  - Zero `INTERNET` permission, zero analytics, zero ads, zero accounts.
  - WCAG AA contrast (`>= 4.5:1`) verified programmatically on every skin.
  - Distinct suit silhouettes + optional **4-colour deck** (CIE Lab `ΔE >= 28` verified per skin), TalkBack semantic card labels, scalable typography (`sp`), and Reduce Motion support.

---

## Physical Deck Skins (100% Procedural Code, Zero Faces)

Every skin defines its own material finish, AGSL `RuntimeShader` specular shimmer (API 33+ with gradient sweep fallback below), procedural table surface, card stock, Ace of Spades filigree crest, tessellated card back, typography pairing, and allowlisted non-figurative court emblems (`skins/court-emblem-allowlist.txt`).

| Classic Gold Foil | Matte Noir Blue | Black & Gold Minimal | Autumn Lantern |
| :---: | :---: | :---: | :---: |
| ![Classic Gold Foil](docs/screenshots/skins/classic_gold_foil_deck.png) | ![Matte Noir Blue](docs/screenshots/skins/matte_noir_blue_deck.png) | ![Black & Gold Minimal](docs/screenshots/skins/black_gold_minimal_deck.png) | ![Autumn Lantern](docs/screenshots/skins/halloween_deck.png) |

| Winter Holly | Weathered Slate | Cathedral Gothic | Neon Circuit |
| :---: | :---: | :---: | :---: |
| ![Winter Holly](docs/screenshots/skins/christmas_deck.png) | ![Weathered Slate](docs/screenshots/skins/graveyard_deck.png) | ![Cathedral Gothic](docs/screenshots/skins/gothic_deck.png) | ![Neon Circuit](docs/screenshots/skins/cyberpunk_deck.png) |

### In-App Screens (English & Bangla — Table, 1-Tap `"Why?"`, Review, Setup)

| Live Table (`classic_gold_foil`) | 1-Tap `"Why?"` Tutor Sheet | Post-Game Review | Setup (`graveyard`) |
| :---: | :---: | :---: | :---: |
| ![Table](docs/screenshots/app/classic_gold_foil_table.png) | ![Tutor](docs/screenshots/app/classic_gold_foil_tutor.png) | ![Review](docs/screenshots/app/classic_gold_foil_review.png) | ![Setup](docs/screenshots/app/graveyard_setup.png) |

| বাংলা সেটআপ | বাংলা টেবিল | বাংলা "কেন?" ব্যাখ্যা | বাংলা খেলা বিশ্লেষণ |
| :---: | :---: | :---: | :---: |
| ![BN Setup](docs/screenshots/app/bn_preview/bn_setup.png) | ![BN Table](docs/screenshots/app/bn_preview/bn_table.png) | ![BN Tutor](docs/screenshots/app/bn_preview/bn_tutor_bid.png) | ![BN Review](docs/screenshots/app/bn_preview/bn_review.png) |

---

## Architecture & Documentation

Strict acyclic module DAG (`:engine`, `:tutor`, `:explain` are 100% pure Kotlin/JVM; zero hardcoded visual tokens in `:app` or `:cards`):

- [ARCHITECTURE.md](ARCHITECTURE.md) — module boundaries, engine invariants, PIMC belief solver, shader & rendering architecture.
- [docs/DESIGN_DECISIONS.md](docs/DESIGN_DECISIONS.md) — Phase 0 design-skill evaluation rubric and selection rationale.
- [docs/design-principles.md](docs/design-principles.md) — Jetpack Compose design rules, typography, motion, and accessibility constraints.
- [docs/adding-a-skin.md](docs/adding-a-skin.md) — step-by-step guide to adding a new skin purely inside `:skins` (CI-verified).
- [CONTRIBUTING.md](CONTRIBUTING.md) — coding standards, verification gates, and testing discipline.
- [LOG.md](LOG.md) — autonomous verification & ratchet hill-climbing iteration log.

---

## Building & Running Verification

```bash
# Run all 10 hard gates (G1-G10), 10,000-game AI benchmark, release APK/AAB, and write metrics.json
./scripts/verify.sh

# Build signed release APKs (arm64-v8a + universal) and Play Store AAB
./gradlew :app:assembleRelease
./gradlew :app:bundleRelease

# Run fast unit + Robolectric screenshot + purity checks
./gradlew test testDebugUnitTest detekt ktlintCheck lintDebug \
  checkSkinPurity checkZeroRasterAssets checkNoInternetPermission checkModuleBoundaries
```

Release artifacts are written to:
- `app/build/outputs/apk/release/app-arm64-v8a-release.apk`
- `app/build/outputs/apk/release/app-universal-release.apk`
- `app/build/outputs/bundle/release/app-release.aab`
