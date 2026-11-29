# SpadeWise Design Principles (Jetpack Compose)

Distilled from `.claude/skills/impeccable` (Apache-2.0) and `.claude/skills/interface-design` (MIT) into concrete rules for `:skins`, `:cards`, and `:app`.

---

## 1. Visual Authority & Skin Purity

- **One token source of truth**: Every colour, typography style, corner radius, stroke width, spacing tier, motion duration, shader parameter, and card ornament in `:cards` and `:app` MUST come from `LocalSkinTokens.current` (defined in `:skins`). Zero `Color(0x...)`, `dp`, `sp`, or `FontFamily` magic literals outside `:skins` (enforced by Gate G6).
- **One material, one accent, one ornament language per skin**: Restraint beats decoration. Follow a 60 / 30 / 10 distribution (60% table/card field, 30% structural surface/frame, 10% foil/accent).
- **No two skins share `(material, ornament, paletteFamily)`**: Every skin must pass the **Swap Test**—swapping the skin changes typography voice, table texture, card stock, back tessellation, court emblem set, and Ace of Spades filigree crest.
- **Zero raster assets**: Every table texture, card frame, pip, Ace of Spades crest, court emblem, and card back is drawn via Compose `Canvas` (`Path`, `Brush`) or AGSL `RuntimeShader` (API 33+ with `Brush` fallback on API < 33).

## 2. Typography & Information Hierarchy

- **Bundled, subsetted fonts only**: Ship distinct display + legible index/UI typefaces subsetted to required Latin + suit/math glyphs (`A–Z`, `a–z`, `0–9`, `♠♥♦♣`, `%±→≤≥−·•—`). Never fall back to unstyled system defaults for card indices or display headers.
- **Four text tiers**: `primary` (card indices, scores, focal headings), `secondary` (explanations, labels), `tertiary` (metadata, round numbers), `muted` (disabled/played hints). Hierarchy combines **size + weight + opacity/colour**, never size alone.
- **Tabular numerals (`fontFeatureSettings = "tnum"`)**: Mandatory on all trick counts, EV deltas, probability percentages, bids, and scoreboard columns so digits never jitter during updates.
- **Scalable units (`sp`) & resilient wrapping**: All UI text uses `sp` and reflows cleanly at `1.3x` system font scale without clipping.
- **Banned AI-slop tells**: No tracked ALL-CAPS eyebrow kickers above headings, no `01 / 02 / 03` decorative section numbers, no `→` suffixes on buttons, no gradient-clipped text, no emoji as UI icons, no nested cards-inside-cards, and no single-side accent bars on rounded containers.

## 3. Spatial Composition, Layering & Craft Floor

- **One focal point per view**:
  - *Table screen*: the live trick arena and playable hand dominate; opponent seats, bid/trick badges, and the expandable Tutor drawer stay compact and quiet around the perimeter.
  - *Setup screen*: live skin preview swatch + immediate "Deal & Play" action anchor the screen; `RuleSet` parameters group into scannable tiers without nested card boxes.
- **Concentric radii**: Nested rounded containers compute `innerRadius = max(0.dp, outerRadius - padding)`. Card outer frame and inner hairline filigree frame obey this strictly.
- **Whisper-quiet elevation**: On dark skins, convey depth via slight surface lightness steps and low-alpha hairline borders (`0.08–0.18` alpha); on light card stock, pair hairline frames with subtle directional offset shadows. Never draw zero-offset neon halos except on the Cyberpunk neon material.
- **4/8 dp spacing grid & safe areas**: All padding/gaps derive from the skin's spacing tokens (multiples of 4 dp). Every screen respects `WindowInsets.safeDrawing` (status bar, gesture bar, display cutout, IME).

## 4. Motion & Progressive Shader Enhancement

- **Purposeful authored moments**:
  1. *Deal cascade*: staggered 35 ms card slide-in with exponential ease-out (`CubicBezierEasing(0.16f, 1f, 0.3f, 1f)`).
  2. *Play & trick sweep*: card lifts smoothly into trick slot (180 ms), pauses briefly on trick completion, then sweeps toward the winner's seat (280 ms).
  3. *Call-lock stamp*: crisp scale settle (`1.06f -> 1.0f`, 160 ms) locking the player's bid.
  4. *Foil shimmer*: AGSL `RuntimeShader` specular sweep driven by subtle tilt/time drift on API 33+, linear-gradient sheen fallback below API 33.
- **GPU-only & snappy**: Animate `graphicsLayer` (`translationX/Y`, `scaleX/Y`, `rotationZ`, `alpha`)—never animate layout bounds. Tactile press feedback uses `scale = 0.97f` in `110 ms`.
- **Reduce Motion respected**: When system animation scale is `0` or the in-app Reduce Motion toggle is enabled, freeze shimmer drift and replace spatial flights with instant cuts or subtle 120 ms opacity crossfades.

## 5. Strict Face Rule & Accessibility (WCAG AA)

- **Zero faces or figures**: No humans, animals, creatures, skulls, masks, eyes, jack-o'-lantern faces, ghosts, robots, or silhouettes anywhere in `:cards` or `:skins`. Court cards (J / Q / K) render large suit emblem + corner indices + skin filigree frame + one **allowlisted non-figurative heraldic emblem ID**.
- **WCAG AA contrast (Gate G10)**: Every card index against card stock and every UI text role against its surface MUST achieve **≥ 4.5:1** contrast ratio (large display text ≥ 3.0:1). Tested programmatically across all 8 skins.
- **Colour-independent suit encoding**: Every suit uses a distinct geometric pip silhouette (`♠ ♥ ♦ ♣`) AND supports an optional **4-colour deck** mode verified for pairwise colour distinguishability (`ΔE` / luminance-hue separation).
- **Touch targets & TalkBack**: Every interactive control and playable card tap region meets **≥ 48×48 dp**; every card carries a full semantic description (e.g., `"Ace of Spades, trump, playable"`), and decorative filigree uses `clearAndSetSemantics` / `contentDescription = null`.

## 6. Pre-Commit Visual Critique Gate

After any UI or skin edit, render screenshots across **all 8 skins** (Ace of Spades, J/Q/K court cards, card back, full table hand, and Tutor drawer) and inspect them visually against four tests:
1. **Swap test** — does each skin feel unmistakably its own physical deck?
2. **Squint test** — is the focal hierarchy (trick + hand + indices) legible at a glance?
3. **Signature test** — are the crest, tessellated back, material finish, and tabular Tutor EV visible and cohesive?
4. **Face & Contrast test** — zero accidental face-like closed shapes; crisp indices on every skin.
