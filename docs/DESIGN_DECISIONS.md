# Design Tooling Discovery & Decisions (Phase 0)

## Scope & Methodology

Before writing any UI code for **Call Bridge Tutor (SpadeWise)**, five publicly available AI-agent design skills were fetched, inspected at source level (including full `SKILL.md`, reference playbooks, and `LICENSE` files), and evaluated against the project's five-criterion rubric (each criterion scored `0–5`, max `25`).

## Candidate Evaluation Rubric

| Candidate | Source & License | Anti-Slop Aesthetics (0–5) | Type / Color / Motion / Space (0–5) | Native Compose Translation (0–5) | Constraints (APK / No Raster / Offline / A11y) (0–5) | License & Zero App Network (0–5) | Total (/25) |
|---|---|---:|---:|---:|---:|---:|---:|
| **Impeccable** (`v4.11.1`) | `github.com/pbakaus/impeccable` (`2fc5e14`) — Apache-2.0 | **5** | **5** | **5** | **4** | **5** | **24** |
| **Interface Design** | `github.com/Dammyjay93/interface-design` (`2f9be32`) — MIT | **5** | **5** | **4** | **4** | **5** | **23** |
| **UI UX Pro Max** (`v2.0`) | `github.com/nextlevelbuilder/ui-ux-pro-max-skill` (`11ca2b3`) — MIT | **3** | **4** | **5** | **4** | **5** | **21** |
| **Anthropic `frontend-design`** | `github.com/anthropics/skills` (`e4bb5d9`, `skills/frontend-design`) — Apache-2.0 | **4** | **4** | **2** | **3** | **5** | **18** |
| **Anthropic `canvas-design`** | `github.com/anthropics/skills` (`e4bb5d9`, `skills/canvas-design`) — Apache-2.0 | **5** | **3** | **2** | **3** | **5** | **18** |

### Candidate Notes (Verified from Source)

1. **Impeccable (`pbakaus/impeccable`, Apache-2.0)** — **Selected (#1)**
   - Built directly upon Anthropic's `frontend-design` skill and expands it into 24 actionable playbooks (`craft-floor.md`, `typeset.md`, `colorize.md`, `layout.md`, `animate.md`, `overdrive.md`, `polish.md`, `critique.md`, `audit.native.md`).
   - Uniquely ships explicit **native Android** rules (`reference/android.md`, `reference/audit.native.md`, `reference/adapt.native.md`): 48×48 dp touch targets, `sp` font scaling, edge-to-edge window insets, predictive Back, tonal elevation, dark-mode contrast parity, reduced-motion alternatives, and progressive enhancement for shader/GPU effects (`overdrive.md`).
   - *Constraint note*: Impeccable's optional compiled CLI launcher can fetch visual directions / send telemetry to `impeccable.style`. We install **only the pure-markdown `SKILL.md` and `reference/*.md` files** (no CLI binary, no browser hooks) into `.claude/skills/impeccable/`, keeping the workflow 100% offline with zero network calls anywhere in the repo or shipped APK.

2. **Interface Design (`Dammyjay93/interface-design`, MIT)** — **Selected (#2, complementary)**
   - Focuses on craft-first interactive product surfaces (dashboards, tools, dense operational UIs — an exact fit for a card table + expandable tutor analytics sheet).
   - Supplies concrete structural disciplines absent from web-marketing skills: **Domain / Color-World / Signature / Rejected-Defaults** exploration, four-tier text hierarchy, ratio-driven typography scales, 60/30/10 restraint, concentric corner radii (`outerRadius = innerRadius + padding`), tabular numerals (`tnum`), whisper-quiet elevation layering, GPU-only transforms (`scale(0.97)` press response), and four verification checks (**Swap**, **Squint**, **Signature**, **Token** tests).
   - *Constraint note*: Mentions an optional image-generation visual reference pass; we explicitly omit raster asset generation to enforce the zero-raster APK constraint.

3. **UI UX Pro Max (`nextlevelbuilder/ui-ux-pro-max-skill`, MIT)** — *Not installed (runner-up)*
   - Includes a clean 52-rule `data/stacks/jetpack-compose.csv` (state hoisting, `@Immutable`, `derivedStateOf`, `collectAsStateWithLifecycle`, `Modifier.semantics`, `testTag`) and `references/pro-rules.md` (no emoji icons, vector-only, 48 dp Android targets, WCAG 4.5:1 dark/light parity).
   - Ranked behind Impeccable + Interface Design because its BM25 industry-style catalog pushes toward category templates rather than bespoke physical-playing-card craft, and bundling its multi-megabyte CSV catalog is unnecessary weight. Its Compose hygiene patterns are already standard in our architecture and noted in `docs/design-principles.md`.

4. **Anthropic `frontend-design` (`anthropics/skills`, Apache-2.0)** — *Superseded by Impeccable*
   - Sharp anti-AI-slop calibration (calling out cream-and-terracotta defaults, SaaS card grids, tracked ALL-CAPS eyebrows, `→` suffixes, and unfocused motion) and strong minimalist copywriting rules.
   - Impeccable builds directly on this foundation while adding native Android/Compose and structured audit/craft-floor guidance, so installing both would duplicate guidance.

5. **Anthropic `canvas-design` (`anthropics/skills`, Apache-2.0)** — *Reference only*
   - Inspiring philosophy for museum-grade geometric compositions and patient repeating ornament (relevant to our procedural Ace of Spades crests and tessellated card backs), but targets static PDF/PNG posters with no interactive UI, accessibility, or Android Compose guidance.

## Installation Decision

Installed the two highest-scoring complementary skills as pure offline markdown references:
- `.claude/skills/impeccable/` (`SKILL.md`, `LICENSE`, and 11 Android/craft/motion/audit playbooks under `reference/`)
- `.claude/skills/interface-design/` (`SKILL.md`, `LICENSE`)

Their combined rules are distilled into Jetpack Compose terms in [`docs/design-principles.md`](design-principles.md).

## Aesthetic World & 8-Skin Differentiation Plan

Applying Interface Design's **Domain → Color World → Signature → Rejected Defaults** exploration to **Call Bridge Tutor**:

- **Domain concepts**: baize card table, embossed tuck box, foil hot-stamping, guilloché border filigree, crisp corner pips, trick-taking sweep, bid stamp, score ledger, trump hierarchy (Spades supreme).
- **Signature elements**:
  1. **Procedural Ace of Spades hero crest** — unique geometric/botanical/heraldic filigree per skin.
  2. **Specially seeded procedural card backs** — zero-raster geometric tessellations driven by `(skinId, seed)`.
  3. **Material shimmer** — AGSL `RuntimeShader` specular sweep on API 33+ (tilt/drift driven), graceful linear-gradient sheen fallback on API < 33, disabled cleanly under Reduce Motion.
  4. **Expandable Tutor Drawer ("Why?")** — tabular-num EV table (`tnum`), suit-length math, void pills, and call-EV bar strip accessible in ≤ 2 taps from the table without obscuring the played trick.
  5. **Strict Non-Figurative Court Emblems** — allowlisted heraldic silhouettes (blade/key/lantern/halberd for J, chalice/rose/crescent/compass for Q, crown/obelisk/scepter/sigil for K) with zero faces or figures.
- **Rejected generic defaults**:
  - Flat green felt rectangle with system Roboto bold cards → replaced by procedural textured surfaces + bundled subsetted display/index fonts per skin.
  - Identical rounded white cards with raw `#FF0000` / `#000000` text → replaced by skin-tokenized card stock, surface tints, hairline inner frames, and WCAG-verified suit palettes (plus optional 4-colour deck).
  - Generic modal popups interrupting every trick → replaced by an inline call-lock stamp and non-blocking expandable Tutor sheet.

### 8 Distinct Skins (Zero Shared Material + Ornament + Palette Tuple)

| # | Skin ID | Signature Material | Ornament Language | Palette Family | Typography Pairing (Subsetted OFL) |
|---|---|---|---|---|---|
| 1 | `classic_gold_foil` | Burnished Gold Glitter Foil | Baroque Filigree + Ribbon Banner | Deep Obsidian / Antique Gold / Ivory Ink | Cinzel (Display) + Crimson Pro (Index/Body) |
| 2 | `matte_noir_blue` | Velvet Matte Black Paper | Precision Technical Line-Art | Carbon Matte / Cool Cobalt Cyan / Chalk | Space Grotesk (Display) + JetBrains Mono (Index) |
| 3 | `black_gold_minimal` | Satin Lacquer + Hairline Foil | Swiss Negative-Space Oversized Pips | Pure Onyx / Champagne Brass / Bone | Cormorant Garamond (Display) + Inter-free DM Sans (Index) |
| 4 | `halloween` | Wrought-Iron Embossed Matte | Botanical Briar, Autumn Leaf & Lantern Frame | Smoked Charcoal / Ember Amber / Lichen Plum | Uncial / Cinzel Decorative-style Display + Space Grotesk |
| 5 | `christmas` | Pine Velvet & Foil Emboss | Evergreen Holly Garland & Starburst Lattice | Deep Spruce / Crimson Wax / Warm Gold | Playfair Display + Crimson Pro |
| 6 | `graveyard` | Weathered Slate & Bone-Ash | Ironwork Gate Lattice & Lichen Filigree | Ash Slate / Moonlit Bone / Moss Verdigris | Cormorant Garamond + Space Grotesk |
| 7 | `gothic` | Cathedral Vellum & Wrought Silver | Pointed Lancet Arch & Rose-Window Tracery | Cathedral Onyx / Tarnished Silver / Oxblood | Cinzel + Crimson Pro |
| 8 | `cyberpunk` | Brushed Carbon + Anodized Neon | PCB Circuit Trace & Chamfered Hex Grid | Void Indigo / Electric Cyan / Hot Magenta | Orbitron/Chakra-style Geometric + JetBrains Mono |
