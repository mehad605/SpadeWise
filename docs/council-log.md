# SpadeWise Council Audit Log

Branch: `t3/beginner-explanation-levels` (base `5e47266`)
Scope: Deliverables A1–A5 across `:engine`, `:tutor`, `:explain`, `:shared-ui`, `:app`, and `:web`.
Strict ownership preserved: zero edits in `skins/`, `ui-demos/`, or root `build.gradle.kts`.

---

## 1. Round 0 — Plan & Architecture Council Audit

- **`agy` CLI status**: `agy --mode plan --model gemini-4-hydrogen-low` blocked waiting on interactive Google OAuth (`auth` unavailable in headless runner). Per `council` skill rules, Seat 1 fell back to zero-cost `opencode/*-free` models listed by `opencode models`.
- **Plan audit scores**:
  - `opencode/iceman-free`: **7/10**
  - `opencode/nemotron-3.5-lightning-free`: **6/10**
  - `opencode/beam-free`: **6/10**
  - `opencode/hy4-flash-free`: **5/10**
- Key Round 0 plan adjustments carried into implementation:
  - Isolate KMP crypto randomness cleanly via expect/actual (`CryptoRandom.kt` + `.jvm.kt` + `.wasmJs.kt`), failing closed when Web `crypto.getRandomValues` is missing.
  - Keep `GameEngine.reshuffleRemaining` strictly conserving unplayed remaining cards while preserving tricks won, bids, scores, and current turn, distinct from `redealRound`.
  - Keep 3-level explanations (`QUICK`, `EXPLAIN_NEW`, `TABLE_MATH`), interactive `MathStep` highlights, `WorkedDeckExample` (`1/52` -> `1/42`), `TableCheatCard`, and Quiz Mode no-leak guards strictly decoupled in `:explain` / `:shared-ui`.

---

## 2. Explanation Council — 6-Persona Convergence Log (Rounds 1–10)

Personas evaluated against real rendered hand outputs from `SampleHandSuite`, `WorkedDeckExample`, `TableCheatCardCatalog`, and 3-level formatters (`QuickLevelFormatter`, `ExplainNewLevelFormatter`, `TableMathLevelFormatter`):
Beginner, Casual, Math Teacher, Veteran, Non-native English, Accessibility.
Free model pool used: `opencode/iceman-free`, `opencode/hy4-flash-free`, `opencode/deepseek-v4.1-flash-free`, `opencode/nemotron-3.5-super-vl-free`, `opencode/nemotron-3.5-lightning-free`, `opencode/beam-free`, `opencode/mimo-v2.6-flash-free`, `opencode/flint-40b-free`.

| Round | Verdict Summary | Key Outcomes, Substitutions & Fixes Applied |
| --- | --- | --- |
| Round 1 (v1) | **0/6 APPROVE** | All 6 personas flagged clarity, phrasing, or step-trace issues in initial v1 copy; triggered rewrite of 3-level templates. |
| Round 2 (v2) | **1/6 APPROVE** (Math Teacher) | Math Teacher (`opencode/hy4-flash-free` fallback) approved numerical consistency; remaining 5 personas requested clearer everyday phrasing and explicit visual anchoring. |
| Round 3 (v3) | **2/6 APPROVE** (Accessibility, Non-native; Math Teacher timeout 124) | Accessibility (`opencode/beam-free`) & Non-native (`opencode/nemotron-3.5-super-vl-free`) approved; Beginner/Casual/Veteran rejected; Math Teacher (`opencode/deepseek-v4.1-flash-free`) hit 120s timeout (`124`). |
| Round 4 (v4) | **4/6 APPROVE** (Casual, Math Teacher, Veteran, Non-native) | Beginner rejected Cheat Card phrase `"avoid busting"`; Accessibility rejected Step 2 `[cards]` omitting `4♠`/`8♠`. Both fixed. |
| Round 5 (v5) | **3/6 APPROVE** (Math Teacher, Non-native, Accessibility) | Beginner, Casual, and Veteran each requested one targeted clarity fix; applied across formatters and Cheat Card copy. |
| Round 6 (v6) | **3/6 APPROVE** (Casual, Veteran, Accessibility) | Beginner requested clearer reasoning on Hand #4 why 4 cards are legal; Math Teacher queried Hand #8 `Q♣` 7% (`J♣ 10♣ > Q♣` audit); Non-native flagged informal phrases (`"right now"`, `"fits"`, `"out there"`). Cleaned up in v7. |
| Round 7 (v7) | **5/6 APPROVE** | Beginner (`opencode/iceman-free`), Casual (`opencode/iceman-free` fallback), Math Teacher (`opencode/hy4-flash-free`), Non-native (`opencode/nemotron-3.5-super-vl-free`), and Accessibility (`opencode/nemotron-3.5-super-vl-free` fallback) approved. Veteran (`opencode/iceman-free`) rejected Hand #8 `Q♣ [SAFE]`. Changed `Q♣` label to `[RISKY]`. |
| Round 8 (v8, commit `334fa09`) | **4/6 APPROVE** | Beginner (`iceman-free`), Casual (`iceman-free`), Math Teacher (`hy4-flash-free`), and Accessibility (`nemotron-3.5-super-vl-free`) approved. Two remaining rejections documented honestly: (1) Veteran (`iceman-free`) rejected Hand #4 `3♠ [SAFE]` despite genuine 98% odds verified by Math Teacher; (2) Non-native fallback (`hy4-flash-free`) objected to `SampleHandSuite` internal debug separator `"Follow-up: you already see 10 cards: What if..."` (test-harness formatting rather than player-facing UI). |
| Round 9 (v9) | **1/6 APPROVE** (Math Teacher) | Applied Cycle 1 fixes (Worked Example Step 6 title `"Suppose 10 cards are already seen"` and Hand #4 `3♠`/`6♠` `[RISKY]` `"Lower trump backup..."` reason). Math Teacher approved; Non-native flagged `"at risk of trumping"` -> `"at risk of being trumped"`; Casual flagged Hand #8 near-zero trump danger clarity; Beginner queried Level 2 Step 4 fractions; Veteran/Accessibility flagged `[RISKY]` paired with `(more than 9 in 10)` on Hand #4. Applied copy clarifications across `:explain` for Round 10 while keeping Cycle 1 `RiskLabel.RISKY` spec intact. |
| Round 10 (v10, cycle cap) | **1/6 APPROVE** (Math Teacher) | Verified all Cycle 1 + Round 9 copy fixes. Math Teacher approved (`Hand #7, Level 3`); remaining 5 personas raised targeted new feedback (Beginner: `"trumps"` word in Hand #4 Level 1; Casual: tricks needed before current trick finishes; Veteran: preferring `K♠` over `9♠` in Hand #4 `:tutor`; Non-native: `"Unseen Diamonds cards"` doubled noun; Accessibility: splitting mixed-suit `[cards: ...]` per suit). Max Round 10 cap reached; documented honestly below without modifying `:tutor` or `:engine`. |

### Round 9 Detailed Persona Scorecard

| Persona | Model | Verdict | Cited Example | Fix |
| --- | --- | --- | --- | --- |
| Absolute Beginner | `opencode/iceman-free` | REJECT | Hand #1, Level 2, `"Chance someone has zero Clubs is 3/100, and chance to win enough tricks for call 5 is 96/100."` | Swap fraction/percent math in Level 2 for plain "X out of 10" words, and define "trick" and "call/bid" once in simple words. |
| Casual Player | `opencode/beam-free` | REJECT | Hand #8, Level 3, `"Rival trump danger on Clubs is near zero."` | Change that line to warn of high trump danger from 10 unseen Spades, matching Q♣'s under-1-in-10 win odds. |
| Veteran Player | `opencode/iceman-free` (fallback from `opencode/mimo-v2.6-flash-free` timeout `124`) | REJECT | Hand #4, Level 3, `"Candidate 3♠ [RISKY] (more than 9 in 10): Lower trump backup — a later player with zero Clubs could beat 3♠ with a higher Spade"` | 3♠ and 6♠ cannot share same "more than 9 in 10" win odds as 9♠ if later void player can overtrump them; lower their win odds or label math to match overtrump risk. |
| Math Teacher | `opencode/hy4-flash-free` | APPROVE | Hand #7, Level 3, `"Spades are the trump suit, so no other suit can trump this play."` | None |
| Non-native English Speaker | `opencode/hy4-flash-free` (fallback from `opencode/nemotron-3.5-super-vl-free` timeout `124`) | REJECT | Hand #3, Level 1, `"Action: Call 3 because zero Spades leaves your side cards at risk of trumping."` | Change "at risk of trumping" to "at risk of being trumped" — active form says your cards do the trumping, but meaning is opponents trump them. |
| Accessibility Reviewer | `opencode/flint-40b-free` | REJECT | Hand #4, Level 3, `"Candidate 3♠ [RISKY] (more than 9 in 10): Lower trump backup — a later player with zero Clubs could beat 3♠ with a higher Spade"` | Change 3♠ tag from [RISKY] to [SAFE] — odds say more than 9 in 10, tag says risky. Contradiction. |

### Round 10 Detailed Persona Scorecard

| Persona | Model | Verdict | Cited Example | Fix |
| --- | --- | --- | --- | --- |
| Absolute Beginner | `opencode/iceman-free` | REJECT | Hand #4, Level 1, `"You have zero Clubs, so 9♠ trumps A♣."` | Replace "trumps" with plain words like "beats, because Spades are the power cards" so beginner no need know card-game jargon. |
| Casual Player | `opencode/beam-free` | REJECT | Hand #4, Level 1, `"You still need 4 more tricks to reach your call of 4."` | Change "4 more tricks" to "3 more tricks" in Hands #4 and #6 (including their Level 2 lines), since winning the current trick counts toward the call. |
| Veteran Player | `opencode/deepseek-v4.1-flash-free` | REJECT | Hand #4, Level 3, `"Chance a later player holds zero Clubs to overtrump is less than 1 in 10, so 9♠ is safer than lower Spades even though all trumps win most deals."` | Hand #4 make K♠ the [SAFE] sure-trump play, not 9♠, and align all levels plus trick example. |
| Math Teacher | `opencode/hy4-flash-free` | APPROVE | Hand #7, Level 3, `"1 Spade remains unseen (A♠ already played; the last unseen Spade is J♠, which is lower than K♠)."` | None |
| Non-native English Speaker | `opencode/hy4-flash-free` (fallback from `opencode/nemotron-3.5-lightning-free` timeout `124`) | REJECT | Hand #2, Level 2, `"Unseen Diamonds cards are 5 out of 39 (5/39)."` | Cut doubled noun. Write "Unseen diamonds are 5 out of 39 (5/39)." |
| Accessibility Reviewer | `opencode/flint-40b-free` | REJECT | Hand #1, Level 2, `"Your sure cards (A♠ K♠ Q♠) cannot be beaten."` | Split mixed-suit [cards: ...] groups into one suit per line. |

---

## 3. Technical Council Audit (Rounds 1–3)

An initial Round 1 attempt invoking `opencode/iceman-free`, `opencode/nemotron-3.5-super-vl-free`, and `opencode/hy4-flash-free` with repository file paths timed out at 120s (`exit 124`) because the `--agent plan` models spent 15–25 tool turns reading full source files before writing critiques. Subsequent rounds attached compact line-numbered verbatim source extracts directly in the prompt with tools disabled (`READ-ONLY REVIEW`).

### Findings Applied Across Rounds

- **Round 1 -> Commit `d237782` (Verified via `:engine:jvmTest`, `:explain:jvmTest`, `NewFeaturesFlowTest` 6/6, `detekt`, `ktlintCheck`)**:
  - **Mid-game rule baseline normalization (Seat 1 Must-fix)**: Updated `MidGameRuleEditor.analyzeChange`, `collectDiffs`, and `collectConflicts` to separate live/trick baseline (`pendingNextTrickRules ?: ruleSet`) from next-round baseline (`pendingNextRoundRules ?: ruleSet`) and suppress spurious structural conflict re-prompts on untouched staged fields or clean reverts back to live `ruleSet`. Added regression test in `ShuffleAndMidGameRulesTest`.
  - **Animated-deal lock completeness (Seat 1 Must-fix)**: Added `AppIntent.ApplyMidGameRules` to `SessionRulesAndDeckOps.isLockedDuringDeal` and covered with assertion in `NewFeaturesFlowTest`.
  - **Animated redeal rule banner & reshuffle replay note (Seat 1 Should-fixes)**: Computed Coach `adviceChanged` summary cleanly for `ruleChangeBanner` even when `dealActive` defers full UI insight refresh; kept and documented `initialMatchState`/`recordedActions` reset on `RESHUFFLE_REMAINING` because post-reshuffle actions against hidden randomized hands cannot replay deterministically onto pre-reshuffle state during Post-Game Review.
  - **Symmetric 32-bit seed masking (Seat 2 Must-fix)**: Masked upper 32-bit draw with `(intBitsProvider().toLong() and MASK_32_BITS) shl 32` in `UnbiasedShuffler.nextLongSeed` for explicit symmetry.
  - **Keyboard focus, Escape, Tab trap, and tooltip memoization (Seat 2 Should-fix & Seat 3 Must/Should-fixes)**: Memoized matched glossary entries with `remember(text, locale)`, added `.focusable()` + Escape dismissal on `GlossaryTooltipPopup` and `DeckActionConfirmDialog`, requested initial focus on `btn_cancel_deck_action`, added Tab focus cycling between `Cancel` and `Confirm`, and trapped Tab in `ShuffleAndDealOverlay`.
- **Round 2 -> Commit `2c8e7a1` (Verified via `NewFeaturesFlowTest` 6/6, `detekt`, `ktlintCheck`, `:shared-ui:compileKotlinWasmJs`)**:
  - **Explicit Quiz Mode `activeInsight = null` under no-leak (Seat 2 Must-fix)**: Ensured both `GameSessionController.updateExplanationLevel` and `applyGameAction` explicitly clear `activeInsight = null` when `noLeak` (`LearningMode.QUIZ && quizComparison == null`), instead of relying solely on downstream `refreshInsightIfNeeded`.
  - **Modal inertness, non-overlapping secondary modals, and Skip reachability (Seat 3 Must/Should-fixes)**:
    - Wrapped background board in `TableScreen` with `Modifier.focusProperties { canFocus = false }.clearAndSetSemantics {}` whenever `hasBlockingOverlay` is true, and wrapped lower sheet layers in `TableOverlaysHost` similarly when `hasSecondaryModal` is true.
    - Converted `TableSecondaryModals` parallel `if` blocks into mutually exclusive priority `when`.
    - Moved initial overlay focus in `ShuffleAndDealOverlay` to `btn_skip_deal_animation`, removed swallowed `Key.Tab` so keyboard navigation reaches Skip cleanly within the isolated overlay, and added `LiveRegionMode.Polite` + `isTraversalGroup = true` semantics on deal status and popup announcements.

## Council review
Rounds: 3

| Delegate | Model | Round 1 | Round 2 | Round 3 |
| --- | --- | --- | --- | --- |
| Seat 1 (Arch/Scope) | `opencode/iceman-free` | 7/10 | timeout (fallback `opencode/nemotron-3.5-super-vl-free` timeout) | 9/10 |
| Seat 2 (Impl/Crypto/Perf) | `opencode/beam-free` (substituting `opencode/deepseek-v4.1-flash-free` timeout) | 7/10 | 8/10 | 9/10 |
| Seat 3 (UX/A11y/Simplicity) | `opencode/hy4-flash-free` (substituting `opencode/flint-40b-free` overloaded) | 7/10 | 7/10 | 9/10 |
| ChatGPT Free | web | non-blocking | non-blocking | non-blocking |

### Optional ChatGPT Free Manual Sanity Prompt

```text
Review this Kotlin + Compose Multiplatform Call Bridge update (base 5e47266 -> HEAD) focusing on:
1. MidGameRuleEditor staged vs live RuleSet diff/conflict baselines across immediate, next-trick, and next-round transitions.
2. Modulo-bias-free CSPRNG Fisher-Yates UnbiasedShuffler (JVM SecureRandom + WasmJs fail-closed crypto.getRandomValues) and Reshuffle vs Redeal invariants.
3. Quiz Mode no-leak invariants across GameSessionController paths and Compose modal focus/semantics isolation behind scrims.
Report any Must-fix bugs or score out of 10.
```
