# Contributing to SpadeWise (Call Bridge Tutor)

Thank you for contributing. Every pull request must keep all ten hard gates (`G1–G10`) green and follow the architectural and design standards below.

## Prerequisites

- JDK 21 (bytecode targets Java 17)
- Android SDK (`compileSdk 36`, `build-tools 35+`)
- Python 3 (standard library only, used by `scripts/verify.sh`)

## Quick Verification

Run the complete local verification suite (same pipeline executed in GitHub Actions):

```bash
./scripts/verify.sh
```

This runs unit tests, 100k engine property tests, JaCoCo coverage (`>= 95%` on `:engine`), 5,000-situation G3 claims & calibration checks, 10,000-game G4 headless UI fuzzing, G5 face-rule vector+pixel checks, G6 skin purity & multi-skin screenshots, detekt, ktlint, Android lint, G8 release APK/AAB size checks, G9 sample-skin CI verification, and updates `metrics.json`.

## Non-Negotiable Rules

1. **Module Boundaries**: Respect the strict DAG (`app -> cards/explain -> tutor -> engine`; `cards -> skins/engine`). Never introduce Android dependencies into `:engine`, `:tutor`, or `:explain`.
2. **Skin Purity (Gate G6)**: Never write hardcoded `Color(...)`, `Color.White`, `.dp`, `.sp`, `FontFamily(...)`, or `Font(...)` literals inside `:app` or `:cards` main sources. Always read tokens from `LocalSkinTokens.current`.
3. **Strict Face Rule (Gate G5)**: No faces or figurative silhouettes of any kind (no humans, animals, skulls, masks, eyes, pumpkins, ghosts, or robots). Any new court emblem must first be added to `skins/court-emblem-allowlist.txt`, reviewed in PR, and pass `CardFaceRuleAndScreenshotTest`.
4. **Zero Raster Assets & Zero Network**: Never commit PNG/JPG/WebP assets under `src/main/res` or `src/main/assets`, and never add `INTERNET` or network permissions.
5. **Claims Soundness (Gate G3)**: Never emit `"guaranteed"` or `"definitely"` unless mathematically proven by `ClaimsEngine` across all consistent deals.
6. **Code Style & Documentation**:
   - Write KDoc on every public class, interface, property, and function.
   - Pass `./gradlew detekt ktlintCheck lintDebug` with **0 warnings**.
   - Auto-format Kotlin style with `./gradlew ktlintFormat`.
7. **Visual Review**: For any UI or skin change, inspect the rendered PNGs under `docs/screenshots/skins/` and `docs/screenshots/app/` against [`docs/design-principles.md`](docs/design-principles.md) before opening a PR.

## Adding a New Skin

Follow the step-by-step guide in [`docs/adding-a-skin.md`](docs/adding-a-skin.md). Adding a skin touches only `:skins` (plus registering it in `SkinRegistry`).
