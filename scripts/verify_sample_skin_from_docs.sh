#!/usr/bin/env bash
set -euo pipefail

# Gate G9: Proves a newcomer can build & validate a brand-new skin purely from docs/adding-a-skin.md
# with ZERO edits outside :skins.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

SAMPLE_FILE="skins/src/main/java/com/spadewise/skins/SampleCobaltIvorySkin.kt"
REGISTRY_FILE="skins/src/main/java/com/spadewise/skins/SkinRegistry.kt"
BACKUP_REGISTRY="$(mktemp)"

cleanup() {
  rm -f "$SAMPLE_FILE"
  if [ -f "$BACKUP_REGISTRY" ]; then
    cp "$BACKUP_REGISTRY" "$REGISTRY_FILE"
    rm -f "$BACKUP_REGISTRY"
  fi
}
trap cleanup EXIT

cp "$REGISTRY_FILE" "$BACKUP_REGISTRY"

python3 - <<'PY'
import re, pathlib

doc = pathlib.Path("docs/adding-a-skin.md").read_text(encoding="utf-8")
blocks = re.findall(r"```kotlin\n(.*?)\n```", doc, flags=re.S)
sample_code = next((b for b in blocks if "val SampleCobaltIvorySkin" in b), None)
if not sample_code:
    raise SystemExit("Could not find SampleCobaltIvorySkin Kotlin snippet in docs/adding-a-skin.md")

pathlib.Path("skins/src/main/java/com/spadewise/skins/SampleCobaltIvorySkin.kt").write_text(
    sample_code.strip() + "\n", encoding="utf-8"
)

reg_path = pathlib.Path("skins/src/main/java/com/spadewise/skins/SkinRegistry.kt")
reg_text = reg_path.read_text(encoding="utf-8")
target = "        SkinCatalog.Cyberpunk,\n    )"
replacement = "        SkinCatalog.Cyberpunk,\n        SampleCobaltIvorySkin,\n    )"
if target not in reg_text:
    raise SystemExit("Could not locate registration anchor in SkinRegistry.kt")
reg_path.write_text(reg_text.replace(target, replacement, 1), encoding="utf-8")
PY

echo "[G9] Building & validating sample skin extracted from docs/adding-a-skin.md..."
./gradlew :skins:testDebugUnitTest :cards:compileDebugKotlin --no-configuration-cache
echo "[G9] Sample skin from docs PASSED (zero changes outside :skins)."
