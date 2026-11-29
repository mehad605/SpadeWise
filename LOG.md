# SpadeWise Autonomous Verification & Ratchet Log

Every entry records a full `./scripts/verify.sh` run across all 10 hard gates (`G1–G10`) and all 7 fixed-reference score components (`0–100`). Changes are kept **only** when zero hard gates regress and `SCORE` improves (or stays flat only during mandatory refactor passes).

---

## Baseline — Initial All-Gates-Green Release (`SCORE: 79.89 / 100.0`)

- **Hard Gates (`G1–G10`)**: **10 / 10 PASS**
  - `G1_engine_correctness`: PASS (`98.07%` line coverage, golden fixtures `n=2..6`, 100k property tests)
  - `G2_determinism`: PASS (byte-identical canonical log replay)
  - `G3_claim_validity`: PASS (`5,000` situations, `0` false guaranteed claims, `ECE = 0.00632 <= 0.03`)
  - `G4_no_crash`: PASS (`10,000` fuzzed UI-intent games, `0` exceptions)
  - `G5_zero_faces`: PASS (`52 × 8` cards audited by vector+pixel detector, 8 deck PNGs)
  - `G6_skin_purity`: PASS (`0` hardcoded tokens in `:app`/`:cards`, 40 app PNGs)
  - `G7_lint_and_offline`: PASS (`0` detekt/ktlint/Android lint warnings, `0` `INTERNET` permissions)
  - `G8_size_perf`: PASS (`arm64 = 1.171 MB`, `universal = 1.264 MB`, `AAB = 2.873 MB`, `cold_start = 354 ms`, `frame_p95 = 4.05 ms` active CPU+Render on `warden_api30`, `peak_heap = 25.47 MB`, `AI p95 = 1.122 ms`)
  - `G9_docs_and_sample_skin`: PASS (sample skin extracted & built purely from `docs/adding-a-skin.md`)
  - `G10_contrast_legibility`: PASS (WCAG AA `>= 4.5:1` & 4-colour CIE Lab `ΔE >= 28` on all 8 skins)
- **Score Breakdown**:
  - `AI_STRENGTH`: `23.59 / 35.0` (Tutor `2.4350` pts/rd vs `HeuristicBaselineBot` `0.9566` pts/rd over 10,000 4-player games; `92.49%` make rate, `2.7115` mean call)
  - `EXPLANATION_QUALITY`: `20.00 / 20.0` (`400 / 400 = 100%`)
  - `CALIBRATION`: `6.41 / 10.0` (`1 - Brier = 0.6415`, raw multi-class Brier `0.7170`)
  - `SIZE_PERF`: `7.45 / 10.0`
  - `CODE_HEALTH`: `8.83 / 10.0` (`98.07%` engine cov, `72.09%` concise files, `1.47%` dup)
  - `DESIGN`: `8.61 / 10.0` (`8.26 / 10` avg visual rubric across 8 skins)
  - `UX`: `5.00 / 5.0` (`100%` pass, 1 tap to `"Why?"`)
- **Key pre-baseline fix**: Real HWUI profiling on `warden_api30` caught 60 FPS card re-tessellation (`p95 = 26 ms`, `9 MB` GPU scratch texture churn). Switched `PlayingCardView` to `drawWithCache` static artwork + hardware-clipped `LocalSharedShimmerPhase` overlay, switched hand to `LazyRow`, and cached `TableSurfaceRenderer` geometry — reducing active frame p95 to `4.05 ms` and heap to `25.47 MB`.

---

## Iteration 1 — `AI_STRENGTH: 23.59 -> 24.59`, `CALIBRATION: 6.41 -> 6.51` (`SCORE: 79.89 -> 80.99`, **KEPT**)

- **Hypothesis**: Bidding rollouts truncated opponent/self estimated calls (`.toInt()`) and capped simulated Tutor tricks early, while raw 72-sample histograms suffered Monte Carlo variance and `FastPlayout` ignored forced boss-spade overtrick traps.
- **Changes**:
  - `TutorEngine.kt`: raised rollouts (`72/56 -> 180/104`), added call-conditioned top-3 bid refinement (`refineTopCallEvaluations`), disabled candidate pruning in 5-card endgames.
  - `TutorAnalytics.kt`: added 3-point kernel smoothing strictly respecting the proven `guaranteedMin` floor (+ unit test in `TutorClaimsAndCalibrationTest.kt`).
  - `FastPlayout.kt`: added proactive overtrick-trap avoidance (`tricksWon + forcedBossSpades > cap`), high-loser duck leads, and singleton-honor probe protection.
- **Result**: All 10 hard gates **PASS** (`G3 = 0` false claims, `ECE = 0.00632`, `AI p95 = 2.76 ms <= 300 ms`). Tutor mean pts `2.4350 -> 2.4978` (+0.0628 pts/rd, make rate `92.49% -> 93.17%`), raw Brier `0.7170 -> 0.6970`, **SCORE `79.89 -> 80.99` (+1.10)**.

