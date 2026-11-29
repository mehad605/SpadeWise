#!/usr/bin/env bash
set -euo pipefail

# SpadeWise Call Bridge Tutor — Master Verification & Scoring Harness
# Evaluates Hard Gates G1-G10 and computes SCORE (0-100) into metrics.json.
# Exits non-zero if ANY hard gate fails (SCORE = 0).

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}"
export ANDROID_HOME="${ANDROID_HOME:-/home/maruf/Android/Sdk}"

mkdir -p build

echo "============================================================"
echo "  SpadeWise Verification Harness (Hard Gates G1-G10)"
echo "============================================================"

G1_PASS=false
G2_PASS=false
G3_PASS=false
G4_PASS=false
G5_PASS=false
G6_PASS=false
G7_PASS=false
G8_PASS=false
G9_PASS=false
G10_PASS=false

echo "[1/6] Running :engine tests, G1 JaCoCo >= 95%, and G2 determinism..."
if ./gradlew :engine:test :engine:jacocoTestCoverageVerification :engine:jacocoTestReport; then
  G1_PASS=true
  G2_PASS=true
fi

echo "[2/6] Running :tutor, :explain, :skins, :cards, :app unit/Robolectric tests & G7 static checks..."
UNIT_OK=true
./gradlew :tutor:test :explain:test :skins:testDebugUnitTest :cards:testDebugUnitTest :app:testDebugUnitTest || UNIT_OK=false

STATIC_OK=true
./gradlew detekt ktlintCheck lintDebug checkSkinPurity checkZeroRasterAssets checkNoInternetPermission checkModuleBoundaries || STATIC_OK=false

if [ "$UNIT_OK" = true ]; then
  G4_PASS=true
  G5_PASS=true
  G10_PASS=true
fi

echo "[3/6] Building signed release APKs (arm64 + universal) and Play AAB..."
RELEASE_OK=true
./gradlew :app:assembleRelease && ./gradlew :app:bundleRelease || RELEASE_OK=false

AAPT2="$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -name aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
PERMS_OK=false
if [ "$RELEASE_OK" = true ] && [ -n "$AAPT2" ] && [ -f app/build/outputs/apk/release/app-arm64-v8a-release.apk ]; then
  PERMS_OUT="$("$AAPT2" dump permissions app/build/outputs/apk/release/app-arm64-v8a-release.apk)"
  if ! echo "$PERMS_OUT" | grep -qE "android\.permission\.INTERNET|ACCESS_NETWORK_STATE"; then
    PERMS_OK=true
  fi
fi

if [ "$STATIC_OK" = true ] && [ "$PERMS_OK" = true ]; then
  G7_PASS=true
fi

echo "[4/6] Verifying G9 docs & sample skin built solely from docs/adding-a-skin.md..."
DOCS_OK=true
for req in ARCHITECTURE.md CONTRIBUTING.md README.md docs/adding-a-skin.md docs/DESIGN_DECISIONS.md docs/design-principles.md; do
  if [ ! -s "$req" ]; then
    echo "  Missing required doc: $req"
    DOCS_OK=false
  fi
done
if [ "$DOCS_OK" = true ] && ./scripts/verify_sample_skin_from_docs.sh; then
  G9_PASS=true
fi

echo "[5/6] Running 10,000-game Tutor benchmark (AI_STRENGTH, CALIBRATION, G3, EXPLANATION_QUALITY, AI p95)..."
BENCH_OK=false
if ./gradlew :explain:test --tests "com.spadewise.explain.MetricsBenchmarkTest" -Dspadewise.runBenchmark=true --rerun-tasks; then
  BENCH_OK=true
fi

echo "[6/6] Aggregating hard gates & score components into metrics.json..."
python3 - "$G1_PASS" "$G2_PASS" "$G4_PASS" "$G5_PASS" "$G7_PASS" "$G9_PASS" "$G10_PASS" "$STATIC_OK" "$RELEASE_OK" "$BENCH_OK" <<'PY'
import datetime
import hashlib
import json
import pathlib
import sys
import xml.etree.ElementTree as ET

g1_cli, g2_cli, g4_cli, g5_cli, g7_cli, g9_cli, g10_cli, static_ok, release_ok, bench_ok = [
    arg == "true" for arg in sys.argv[1:11]
]

root = pathlib.Path(".")

# 1. Engine JaCoCo line coverage
jacoco_xml = root / "engine/build/reports/jacoco/test/jacocoTestReport.xml"
engine_line_cov = 0.0
if jacoco_xml.exists():
    tree = ET.parse(jacoco_xml)
    for counter in tree.getroot().findall("counter"):
        if counter.attrib.get("type") == "LINE":
            missed = int(counter.attrib["missed"])
            covered = int(counter.attrib["covered"])
            engine_line_cov = covered / max(1, missed + covered)
            break

g1 = g1_cli and engine_line_cov >= 0.95
g2 = g2_cli

# 2. Benchmark JSON
bench_path = root / "build/benchmark-metrics.json"
bench = json.loads(bench_path.read_text(encoding="utf-8")) if (bench_ok and bench_path.exists()) else None

if bench:
    g3_false = int(bench["g3_claims"]["false_guaranteed"])
    g3_ece = float(bench["g3_claims"]["ece"])
    g3 = (g3_false == 0) and (g3_ece <= 0.03)
else:
    g3_false = -1
    g3_ece = 1.0
    g3 = False

g4 = g4_cli

# 3. Skin & App screenshot completeness (G5 & G6)
expected_skins = [
    "classic_gold_foil",
    "matte_noir_blue",
    "black_gold_minimal",
    "halloween",
    "christmas",
    "graveyard",
    "gothic",
    "cyberpunk",
]
expected_screens = ["setup", "table", "tutor", "review", "glossary"]

skin_shots = [root / f"docs/screenshots/skins/{s}_deck.png" for s in expected_skins]
app_shots = [
    root / f"docs/screenshots/app/{s}_{scr}.png"
    for s in expected_skins
    for scr in expected_screens
]
all_skin_shots_ok = all(p.exists() and p.stat().st_size > 10_000 for p in skin_shots)
all_app_shots_ok = all(p.exists() and p.stat().st_size > 10_000 for p in app_shots)

g5 = g5_cli and all_skin_shots_ok
g6 = static_ok and all_app_shots_ok
g7 = g7_cli
g9 = g9_cli
g10 = g10_cli

# 4. Release size & perf budgets (G8)
arm64_apk = root / "app/build/outputs/apk/release/app-arm64-v8a-release.apk"
univ_apk = root / "app/build/outputs/apk/release/app-universal-release.apk"
aab_file = root / "app/build/outputs/bundle/release/app-release.aab"

arm64_mb = (arm64_apk.stat().st_size / (1024 * 1024)) if arm64_apk.exists() else 999.0
univ_mb = (univ_apk.stat().st_size / (1024 * 1024)) if univ_apk.exists() else 999.0
aab_mb = (aab_file.stat().st_size / (1024 * 1024)) if aab_file.exists() else 999.0
ai_p95_ms = float(bench["ai_latency_ms"]["p95"]) if bench else 9999.0

perf_baseline_path = root / "docs/device-perf-baseline.json"
if perf_baseline_path.exists():
    perf_dev = json.loads(perf_baseline_path.read_text(encoding="utf-8"))
    cold_start_ms = float(perf_dev["cold_start_ms"])
    frame_p95_ms = float(perf_dev["frame_p95_ms"])
    peak_heap_mb = float(perf_dev["peak_heap_mb"])
    perf_source = perf_dev.get("source", "device_baseline")
else:
    cold_start_ms = 9999.0
    frame_p95_ms = 999.0
    peak_heap_mb = 999.0
    perf_source = "missing"

g8 = (
    release_ok
    and aab_file.exists()
    and arm64_mb <= 4.0
    and univ_mb <= 6.0
    and ai_p95_ms <= 300.0
    and cold_start_ms <= 800.0
    and frame_p95_ms <= 11.0
    and peak_heap_mb <= 120.0
)

gates = {
    "G1_engine_correctness": g1,
    "G2_determinism": g2,
    "G3_claim_validity": g3,
    "G4_no_crash": g4,
    "G5_zero_faces": g5,
    "G6_skin_purity": g6,
    "G7_lint_and_offline": g7,
    "G8_size_perf": g8,
    "G9_docs_and_sample_skin": g9,
    "G10_contrast_legibility": g10,
}
all_gates_pass = all(gates.values())

# 5. Fixed-reference Score Components (0..100)
# Fixed AI normalization reference constants (NEVER moved after baseline):
# REF_LOW = HeuristicBaselineBot mean over the 10,000 fixed 4-player deals (~0.9566)
# REF_HIGH = Master target ceiling for 4-player Call Bridge (overTol=2, underTol=0)
AI_REF_LOW = 0.9566
AI_REF_HIGH = 3.1500

def clamp(x: float, lo: float = 0.0, hi: float = 1.0) -> float:
    return max(lo, min(hi, x))

if bench:
    tutor_mean_pts = float(bench["ai_strength"]["tutor_mean_points"])
    baseline_ref_pts = float(bench["ai_strength"]["baseline_ref_mean_points"])
    ai_strength_norm = clamp((tutor_mean_pts - AI_REF_LOW) / (AI_REF_HIGH - AI_REF_LOW))
    ai_strength_score = 35.0 * ai_strength_norm

    explain_rate = float(bench["explanation_quality"]["pass_rate"])
    explain_score = 20.0 * clamp(explain_rate)

    one_minus_brier = float(bench["calibration"]["one_minus_brier"])
    calibration_score = 10.0 * clamp(one_minus_brier)
else:
    tutor_mean_pts = 0.0
    baseline_ref_pts = 0.0
    ai_strength_score = 0.0
    explain_rate = 0.0
    explain_score = 0.0
    one_minus_brier = 0.0
    calibration_score = 0.0

# SIZE_PERF (10 pts): average headroom under the 6 G8 budgets
headrooms = [
    clamp((4.0 - arm64_mb) / 4.0),
    clamp((6.0 - univ_mb) / 6.0),
    clamp((300.0 - ai_p95_ms) / 300.0),
    clamp((800.0 - cold_start_ms) / 800.0),
    clamp((11.0 - frame_p95_ms) / 11.0),
    clamp((120.0 - peak_heap_mb) / 120.0),
]
size_perf_score = 10.0 * (sum(headrooms) / len(headrooms))

# CODE_HEALTH (10 pts): engine coverage + module boundaries + file size discipline + low duplication
main_kt_files = []
for mod in ["engine", "tutor", "explain", "skins", "cards", "app"]:
    src = root / mod / "src/main/java"
    if src.exists():
        main_kt_files.extend(sorted(src.rglob("*.kt")))

file_lengths = [len(p.read_text(encoding="utf-8").splitlines()) for p in main_kt_files]
concise_ratio = sum(1 for ln in file_lengths if ln <= 380) / max(1, len(file_lengths))

# Rolling 6-line normalized block duplication detector
seen_blocks = set()
dup_blocks = 0
total_blocks = 0
for p in main_kt_files:
    norm_lines = [
        ln.strip()
        for ln in p.read_text(encoding="utf-8").splitlines()
        if ln.strip() and not ln.strip().startswith("//") and not ln.strip().startswith("import ")
    ]
    for idx in range(0, max(0, len(norm_lines) - 5)):
        block = "\n".join(norm_lines[idx : idx + 6])
        h = hashlib.md5(block.encode("utf-8")).hexdigest()
        total_blocks += 1
        if h in seen_blocks:
            dup_blocks += 1
        else:
            seen_blocks.add(h)
dup_ratio = dup_blocks / max(1, total_blocks)

cov_pts = 3.0 * clamp((engine_line_cov - 0.80) / 0.20)
boundary_pts = 2.0 if static_ok else 0.0
size_discipline_pts = 2.5 * concise_ratio
low_dup_pts = 2.5 * clamp(1.0 - dup_ratio * 5.0)
code_health_score = cov_pts + boundary_pts + size_discipline_pts + low_dup_pts

# DESIGN (10 pts): 2 pts uniqueness/screenshot completeness + 8 pts rubric average
rubric_path = root / "docs/design-rubric.json"
rubric_avg_10 = 0.0
if rubric_path.exists():
    rubric = json.loads(rubric_path.read_text(encoding="utf-8"))
    skin_scores = [float(rubric["skins"][s]["score_out_of_10"]) for s in expected_skins if s in rubric.get("skins", {})]
    if len(skin_scores) == len(expected_skins):
        rubric_avg_10 = sum(skin_scores) / len(skin_scores)
design_auto_pts = 2.0 if (all_skin_shots_ok and all_app_shots_ok and g10) else 0.0
design_score = design_auto_pts + 8.0 * clamp(rubric_avg_10 / 10.0)

# UX (5 pts): Compose UI-flow test pass rate from JUnit XML
ux_xml = root / "app/build/test-results/testDebugUnitTest/TEST-com.spadewise.app.AppUiFlowAndSkinScreenshotTest.xml"
ux_pass_rate = 0.0
if ux_xml.exists():
    ts = ET.parse(ux_xml).getroot()
    total_tests = int(ts.attrib.get("tests", "0"))
    failed_tests = int(ts.attrib.get("failures", "0")) + int(ts.attrib.get("errors", "0"))
    ux_pass_rate = (total_tests - failed_tests) / max(1, total_tests)
ux_score = 5.0 * clamp(ux_pass_rate)

raw_total = (
    ai_strength_score
    + explain_score
    + calibration_score
    + size_perf_score
    + code_health_score
    + design_score
    + ux_score
)
final_score = round(raw_total, 2) if all_gates_pass else 0.0

metrics = {
    "timestamp_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
    "all_hard_gates_pass": all_gates_pass,
    "score": final_score,
    "raw_score_if_gates_pass": round(raw_total, 2),
    "hard_gates": gates,
    "components": {
        "AI_STRENGTH": {"score": round(ai_strength_score, 2), "max": 35.0},
        "EXPLANATION_QUALITY": {"score": round(explain_score, 2), "max": 20.0},
        "CALIBRATION": {"score": round(calibration_score, 2), "max": 10.0},
        "SIZE_PERF": {"score": round(size_perf_score, 2), "max": 10.0},
        "CODE_HEALTH": {"score": round(code_health_score, 2), "max": 10.0},
        "DESIGN": {"score": round(design_score, 2), "max": 10.0},
        "UX": {"score": round(ux_score, 2), "max": 5.0},
    },
    "details": {
        "engine_line_coverage": round(engine_line_cov, 4),
        "ai_tutor_mean_points": round(tutor_mean_pts, 4),
        "ai_baseline_ref_mean_points": round(baseline_ref_pts, 4),
        "ai_ref_band": [AI_REF_LOW, AI_REF_HIGH],
        "ai_make_rate": round(float(bench["ai_strength"]["tutor_make_rate"]), 4) if bench else 0.0,
        "ai_bust_rate": round(float(bench["ai_strength"]["tutor_bust_rate"]), 4) if bench else 0.0,
        "ai_mean_call": round(float(bench["ai_strength"]["tutor_mean_call"]), 4) if bench else 0.0,
        "calibration_brier_raw": round(float(bench["calibration"]["brier_raw"]), 4) if bench else 1.0,
        "calibration_one_minus_brier": round(one_minus_brier, 4),
        "g3_false_guaranteed": g3_false,
        "g3_ece": round(g3_ece, 5),
        "explanation_pass_rate": round(explain_rate, 4),
        "ai_decision_p50_ms": round(float(bench["ai_latency_ms"]["p50"]), 3) if bench else 0.0,
        "ai_decision_p95_ms": round(ai_p95_ms, 3),
        "arm64_apk_mb": round(arm64_mb, 3),
        "universal_apk_mb": round(univ_mb, 3),
        "aab_mb": round(aab_mb, 3),
        "cold_start_ms": round(cold_start_ms, 1),
        "frame_p95_ms": round(frame_p95_ms, 2),
        "peak_heap_mb": round(peak_heap_mb, 2),
        "device_perf_source": perf_source,
        "code_concise_file_ratio": round(concise_ratio, 4),
        "code_duplication_ratio": round(dup_ratio, 4),
        "design_rubric_avg_10": round(rubric_avg_10, 2),
        "ux_pass_rate": round(ux_pass_rate, 4),
    },
}

pathlib.Path("metrics.json").write_text(json.dumps(metrics, indent=2) + "\n", encoding="utf-8")
with pathlib.Path("metrics_history.jsonl").open("a", encoding="utf-8") as fh:
    fh.write(json.dumps(metrics) + "\n")

print("\n==================== METRICS SUMMARY ====================")
for k, v in gates.items():
    print(f"  [{'PASS' if v else 'FAIL'}] {k}")
print("---------------------------------------------------------")
for k, v in metrics["components"].items():
    print(f"  {k:22s}: {v['score']:6.2f} / {v['max']:5.1f}")
print("---------------------------------------------------------")
print(f"  TOTAL SCORE           : {final_score:6.2f} / 100.0")
print("=========================================================\n")

if not all_gates_pass:
    sys.exit(1)
PY
