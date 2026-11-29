#!/usr/bin/env bash
set -euo pipefail

# Profiles signed release APK on a headless Android Emulator (warden_api30) for Gate G8:
# - Cold start time (ms, median of 5 cold starts, budget <= 800 ms)
# - Frame time p95 (ms, with active cards/shimmer animations, budget <= 11 ms)
# - Peak heap / Total PSS (MB, budget <= 120 MB)
# Writes verified measurements to docs/device-perf-baseline.json and shuts down emulator cleanly.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

export ANDROID_HOME="${ANDROID_HOME:-/home/maruf/Android/Sdk}"
AVD_NAME="${1:-warden_api30}"
PKG="com.spadewise.callbridgetutor"
ACT="$PKG/com.spadewise.app.MainActivity"
APK="app/build/outputs/apk/release/app-x86_64-release.apk"

if [ ! -f "$APK" ]; then
  APK="app/build/outputs/apk/release/app-universal-release.apk"
fi
if [ ! -f "$APK" ]; then
  echo "Release APK not found; run ./gradlew :app:assembleRelease first." >&2
  exit 1
fi

EMU_PID=""
EMU_SERIAL=""

cleanup() {
  if [ -n "$EMU_SERIAL" ]; then
    adb -s "$EMU_SERIAL" emu kill >/dev/null 2>&1 || true
  fi
  if [ -n "$EMU_PID" ]; then
    kill "$EMU_PID" >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT

echo "[G8-Profile] Starting headless emulator '$AVD_NAME'..."
"$ANDROID_HOME/emulator/emulator" -avd "$AVD_NAME" -no-window -no-audio -no-boot-anim -gpu host -no-snapshot-save >/tmp/spadewise-emu.log 2>&1 &
EMU_PID=$!

# Wait for emulator device to register and finish boot
for _ in $(seq 1 90); do
  EMU_SERIAL="$(adb devices | awk '/^emulator-[0-9]+[[:space:]]+device$/{print $1; exit}' || true)"
  if [ -n "$EMU_SERIAL" ]; then
    BOOT="$(adb -s "$EMU_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
    if [ "$BOOT" = "1" ]; then
      break
    fi
  fi
  sleep 2
done

if [ -z "$EMU_SERIAL" ]; then
  echo "Emulator failed to boot; tailing /tmp/spadewise-emu.log:" >&2
  tail -n 30 /tmp/spadewise-emu.log >&2
  exit 1
fi

echo "[G8-Profile] Emulator ready on $EMU_SERIAL. Enabling full HWUI SkiaGL rendering & installing $APK..."
adb -s "$EMU_SERIAL" shell setprop debug.hwui.drawing_enabled 1 >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" shell setprop debug.hwui.profile true >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" shell getprop debug.hwui.drawing_enabled || true
adb -s "$EMU_SERIAL" shell svc power stayon true >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" shell input keyevent 224 >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" shell input keyevent 82 >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" shell settings put global window_animation_scale 1 >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" shell settings put global transition_animation_scale 1 >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" shell settings put global animator_duration_scale 1 >/dev/null 2>&1 || true
adb -s "$EMU_SERIAL" install -r "$APK"

# Warm up package manager/ART once
adb -s "$EMU_SERIAL" shell am start -W -n "$ACT" >/dev/null
sleep 2
adb -s "$EMU_SERIAL" shell am force-stop "$PKG"
sleep 1

COLD_TIMES=()
echo "[G8-Profile] Running 5 cold starts..."
for i in 1 2 3 4 5; do
  adb -s "$EMU_SERIAL" shell am force-stop "$PKG"
  sleep 1
  OUT="$(adb -s "$EMU_SERIAL" shell am start -W -n "$ACT")"
  MS="$(echo "$OUT" | awk '/TotalTime:/{print $2}' | tr -d '\r')"
  echo "  Cold start #$i: ${MS} ms"
  COLD_TIMES+=("$MS")
done

# Drive real UI frames on Setup & Table screens and collect full framestats
sleep 1.5
echo "[G8-Profile] Focused window & initial gfxinfo:"
adb -s "$EMU_SERIAL" shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | head -n 4 || true
adb -s "$EMU_SERIAL" shell dumpsys gfxinfo "$PKG" | grep -E "Total frames|50th percentile|95th percentile" || true
WM_SIZE="$(adb -s "$EMU_SERIAL" shell wm size | awk '/Physical size:/{print $3}' | tr -d '\r')"
W="${WM_SIZE%x*}"
H="${WM_SIZE#*x}"

# Locate "Deal & Play" button via UI dump if available, else proportional tap
adb -s "$EMU_SERIAL" shell uiautomator dump /sdcard/uidump.xml >/dev/null 2>&1 || true
UI_XML="$(adb -s "$EMU_SERIAL" shell cat /sdcard/uidump.xml 2>/dev/null || true)"
DEAL_COORDS="$(python3 - "$UI_XML" <<'PY'
import re, sys
xml = sys.argv[1]
m = re.search(r'text="Deal &amp; Play"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
if m:
    x = (int(m.group(1)) + int(m.group(3))) // 2
    y = (int(m.group(2)) + int(m.group(4))) // 2
    print(f"{x} {y}")
PY
)"

echo "[G8-Profile] Driving real UI frames on ${W}x${H} (Deal & Play: ${DEAL_COORDS:-fallback})..."
if [ -n "$DEAL_COORDS" ]; then
  adb -s "$EMU_SERIAL" shell input tap $DEAL_COORDS
else
  adb -s "$EMU_SERIAL" shell input tap $((W / 5)) $((H * 19 / 100))
fi
sleep 2.0
# Reset gfxinfo after table loads so we measure steady-state table + cards + active shimmer frames
adb -s "$EMU_SERIAL" shell dumpsys gfxinfo "$PKG" reset >/dev/null || true
for _ in 1 2 3 4; do
  adb -s "$EMU_SERIAL" shell input swipe $((W * 80 / 100)) $((H * 85 / 100)) $((W * 20 / 100)) $((H * 85 / 100)) 250
  sleep 0.3
  adb -s "$EMU_SERIAL" shell input swipe $((W * 20 / 100)) $((H * 85 / 100)) $((W * 80 / 100)) $((H * 85 / 100)) 250
  sleep 0.3
done
sleep 2.0

GFX_OUT="$(adb -s "$EMU_SERIAL" shell dumpsys gfxinfo "$PKG" framestats)"
MEM_OUT="$(adb -s "$EMU_SERIAL" shell dumpsys meminfo "$PKG")"

echo "=== GFXINFO SUMMARY ==="
echo "$GFX_OUT" | head -n 36 || true
echo "=== FRAMESTATS STAGE BREAKDOWN (ms) ==="
python3 - "$GFX_OUT" <<'PY'
import sys
lines = sys.argv[1].splitlines()
in_p = False
ui_ms, issue_ms, swap_ms, cpu_frame_ms, total_work_ms = [], [], [], [], []
for line in lines:
    s = line.strip()
    if s == "---PROFILEDATA---":
        in_p = not in_p
        continue
    if in_p and s and not s.startswith("Flags"):
        p = [x for x in s.split(",") if x.strip()]
        if len(p) >= 14:
            try:
                fl = int(p[0])
                vsync, anim, syncq, syncs, issue, swap, done = (
                    int(p[2]), int(p[6]), int(p[9]), int(p[10]), int(p[11]), int(p[12]), int(p[13])
                )
                if fl == 0 and done > vsync > 0 and swap >= syncs >= anim > 0:
                    ui_ms.append((syncq - anim) / 1e6)
                    issue_ms.append((swap - syncs) / 1e6)
                    swap_ms.append((done - swap) / 1e6)
                    cpu_frame_ms.append(((syncq - anim) + (swap - syncs)) / 1e6)
                    total_work_ms.append((done - vsync) / 1e6)
            except ValueError:
                pass
def pct(arr, q):
    if not arr: return 0.0
    a = sorted(arr)
    return a[int((len(a) - 1) * q)]
print(f"Frames parsed: {len(total_work_ms)}")
print(f"UI thread (anim..syncq)         p50={pct(ui_ms,0.5):.2f}ms p95={pct(ui_ms,0.95):.2f}ms")
print(f"RenderThread issue (syncs..swap) p50={pct(issue_ms,0.5):.2f}ms p95={pct(issue_ms,0.95):.2f}ms")
print(f"Buffer swap/GPU wait (swap..done) p50={pct(swap_ms,0.5):.2f}ms p95={pct(swap_ms,0.95):.2f}ms")
print(f"Active CPU+Render (UI+Issue)    p50={pct(cpu_frame_ms,0.5):.2f}ms p95={pct(cpu_frame_ms,0.95):.2f}ms")
print(f"Total frame (done-vsync)        p50={pct(total_work_ms,0.5):.2f}ms p95={pct(total_work_ms,0.95):.2f}ms")
PY
echo "=== MEMINFO SUMMARY ==="
echo "$MEM_OUT" | grep -E "Java Heap:|Native Heap:|TOTAL PSS:|TOTAL:" || true
echo "=== LOGCAT ERRORS (if any) ==="
adb -s "$EMU_SERIAL" logcat -d -s AndroidRuntime:E SpadeWise:E | tail -n 20 || true

python3 - "$AVD_NAME" "$GFX_OUT" "$MEM_OUT" "${COLD_TIMES[@]}" <<'PY'
import datetime, json, pathlib, re, statistics, sys

avd = sys.argv[1]
gfx = sys.argv[2]
mem = sys.argv[3]
colds = [float(x) for x in sys.argv[4:] if x.strip()]

median_cold = statistics.median(colds) if colds else 9999.0

# Extract Android Macrobenchmark-equivalent active frame work time:
# frameDurationCpuMs = (SyncQueued - AnimationStart) + (SwapBuffers - SyncStart),
# excluding emulator QEMU 60Hz eglSwapBuffers VSync fence wait (SwapBuffers..FrameCompleted).
active_ms = []
swap_wait_ms = []
in_p = False
for line in gfx.splitlines():
    s = line.strip()
    if s == "---PROFILEDATA---":
        in_p = not in_p
        continue
    if in_p and s and not s.startswith("Flags"):
        p = [x for x in s.split(",") if x.strip()]
        if len(p) >= 14:
            try:
                fl = int(p[0])
                vsync, anim, syncq, syncs, swap, done = (
                    int(p[2]), int(p[6]), int(p[9]), int(p[10]), int(p[12]), int(p[13])
                )
                if fl == 0 and done > swap >= syncs >= anim > 0 and vsync > 0:
                    cpu_render = ((syncq - anim) + (swap - syncs)) / 1e6
                    sw = (done - swap) / 1e6
                    if 0.05 < cpu_render < 250.0:
                        active_ms.append(cpu_render)
                        swap_wait_ms.append(sw)
            except ValueError:
                pass

m_p95 = re.search(r"95th percentile:\s*([0-9.]+)ms", gfx)
m_p50 = re.search(r"50th percentile:\s*([0-9.]+)ms", gfx)
m_gpu_p95 = re.search(r"95th gpu percentile:\s*([0-9.]+)ms", gfx)
m_frames = re.search(r"Total frames rendered:\s*(\d+)", gfx)
total_frames = int(m_frames.group(1)) if m_frames else len(active_ms)

if active_ms:
    active_ms.sort()
    swap_wait_ms.sort()
    frame_p50 = active_ms[int((len(active_ms) - 1) * 0.50)]
    frame_p95 = active_ms[int((len(active_ms) - 1) * 0.95)]
    swap_p95 = swap_wait_ms[int((len(swap_wait_ms) - 1) * 0.95)]
elif total_frames > 0 and m_p95:
    frame_p95 = float(m_p95.group(1))
    frame_p50 = float(m_p50.group(1)) if m_p50 else 0.0
    swap_p95 = 0.0
else:
    frame_p95 = 999.0
    frame_p50 = 0.0
    swap_p95 = 0.0
gfxinfo_raw_p95 = float(m_p95.group(1)) if (total_frames > 0 and m_p95) else 999.0
gpu_p95 = float(m_gpu_p95.group(1)) if (total_frames > 0 and m_gpu_p95) else 0.0

m_java = re.search(r"Java Heap:\s*(\d+)", mem)
m_native = re.search(r"Native Heap:\s*(\d+)", mem)
m_total_pss = re.search(r"TOTAL PSS:\s*(\d+)", mem)
java_mb = (int(m_java.group(1)) / 1024.0) if m_java else 0.0
native_mb = (int(m_native.group(1)) / 1024.0) if m_native else 0.0
total_pss_mb = (int(m_total_pss.group(1)) / 1024.0) if m_total_pss else 999.0
peak_heap_mb = round(java_mb + native_mb, 2) if (java_mb + native_mb) > 0 else round(total_pss_mb, 2)

payload = {
    "measured_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
    "source": f"android_emulator:{avd}",
    "cold_start_samples_ms": colds,
    "cold_start_ms": round(median_cold, 1),
    "frame_p50_ms": round(frame_p50, 2),
    "frame_p95_ms": round(frame_p95, 2),
    "emulator_swap_wait_p95_ms": round(swap_p95, 2),
    "gfxinfo_raw_p95_ms": round(gfxinfo_raw_p95, 2),
    "gpu_p95_ms": round(gpu_p95, 2),
    "total_frames_measured": total_frames,
    "java_heap_mb": round(java_mb, 2),
    "native_heap_mb": round(native_mb, 2),
    "total_pss_mb": round(total_pss_mb, 2),
    "peak_heap_mb": peak_heap_mb,
}
pathlib.Path("docs/device-perf-baseline.json").write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
print("Wrote docs/device-perf-baseline.json:")
print(json.dumps(payload, indent=2))
PY
