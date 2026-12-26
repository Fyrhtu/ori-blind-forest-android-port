#!/usr/bin/env bash
# Creates or verifies the local Unity 2022.3.62f3 project used to build the APK.
# The project lives outside git. Optionally extracts assets/kit/ from an official v1.0.2 APK.
#
# usage: release/bootstrap-project.sh [official-v1.0.2.apk]
#
# Environment (all optional):
#   UNITY_EDITOR     Unity 2022.3.62f3 editor binary
#   UNITY_PROJECT    local Unity project directory (must be outside this repository)
#   KIT              folder that receives the extracted converter kit
#   ORIPORT_OFFICIAL_APK  official v1.0.2 APK, if not passed as the first argument
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
UNITY_VERSION="2022.3.62f3"
HYBRIDCLR_PKG="com.code-philosophy.hybridclr"
HYBRIDCLR_URL="https://github.com/focus-creative-games/hybridclr_unity.git#v9.1.0"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"

die() { echo "bootstrap-project.sh: $*" >&2; exit 1; }

is_windows_shell() {
  case "$(uname -s 2>/dev/null || true)" in
    MINGW*|MSYS*|CYGWIN*|Windows_NT) return 0 ;;
    *) return 1 ;;
  esac
}

find_unity_editor() {
  if [ -n "${UNITY_EDITOR:-}" ]; then
    printf '%s\n' "$UNITY_EDITOR"
    return 0
  fi
  local candidates=()
  if is_windows_shell; then
    candidates+=(
      "/c/Program Files/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Unity.exe"
      "$HOME/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Unity.exe"
    )
  else
    candidates+=(
      "$HOME/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Unity"
      "/opt/unityhub/Editor/${UNITY_VERSION}/Editor/Unity"
    )
  fi
  local c
  for c in "${candidates[@]}"; do
    if [ -x "$c" ] || [ -f "$c" ]; then
      printf '%s\n' "$c"
      return 0
    fi
  done
  return 1
}

abspath() {
  local p="$1"
  if command -v realpath >/dev/null 2>&1; then
    realpath -m "$p" 2>/dev/null || realpath "$p"
  else
    python3 -c 'import os,sys; print(os.path.abspath(sys.argv[1]))' "$p"
  fi
}

UNITY_PROJECT="${UNITY_PROJECT:-$DATA_HOME/oriport-thor/unity}"
KIT="${KIT:-$ROOT/assets/kit}"
APK="${1:-${ORIPORT_OFFICIAL_APK:-}}"

ROOT_ABS="$(abspath "$ROOT")"
PROJECT_ABS="$(abspath "$UNITY_PROJECT")"
case "$PROJECT_ABS" in
  "$ROOT_ABS"|"$ROOT_ABS"/*)
    die "UNITY_PROJECT must live outside the git repository (got $UNITY_PROJECT)"
    ;;
esac

UNITY_EDITOR="$(find_unity_editor || true)"
if [ -n "${UNITY_EDITOR}" ] && [ ! -e "$UNITY_EDITOR" ]; then
  die "UNITY_EDITOR is set but not found: $UNITY_EDITOR"
fi

mkdir -p "$UNITY_PROJECT/Assets" "$UNITY_PROJECT/Packages" "$UNITY_PROJECT/ProjectSettings"

if [ ! -f "$UNITY_PROJECT/ProjectSettings/ProjectVersion.txt" ]; then
  if [ -n "$UNITY_EDITOR" ]; then
    echo "Creating Unity $UNITY_VERSION project at $UNITY_PROJECT"
    LOG_DIR="${TMPDIR:-/tmp}/oriport-thor"
    mkdir -p "$LOG_DIR"
    "$UNITY_EDITOR" -batchmode -nographics -quit -createProject "$UNITY_PROJECT" \
      -logFile "$LOG_DIR/create-project.log"
  else
    echo "Unity editor not found; writing a project skeleton. Install Unity $UNITY_VERSION and re-run."
    printf 'm_EditorVersion: %s\n' "$UNITY_VERSION" > "$UNITY_PROJECT/ProjectSettings/ProjectVersion.txt"
  fi
fi

if [ -f "$UNITY_PROJECT/ProjectSettings/ProjectVersion.txt" ]; then
  if ! grep -q "$UNITY_VERSION" "$UNITY_PROJECT/ProjectSettings/ProjectVersion.txt"; then
    die "project at $UNITY_PROJECT is not Unity $UNITY_VERSION"
  fi
fi

command -v python3 >/dev/null 2>&1 || die "python3 is required to write Packages/manifest.json"

MANIFEST="$UNITY_PROJECT/Packages/manifest.json"
python3 - "$MANIFEST" "$HYBRIDCLR_PKG" "$HYBRIDCLR_URL" <<'PY'
import json, os, sys
path, pkg, url = sys.argv[1], sys.argv[2], sys.argv[3]
os.makedirs(os.path.dirname(path), exist_ok=True)
if os.path.exists(path):
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
else:
    data = {
        "dependencies": {
            "com.unity.modules.androidjni": "1.0.0",
            "com.unity.modules.animation": "1.0.0",
            "com.unity.modules.audio": "1.0.0",
            "com.unity.modules.imageconversion": "1.0.0",
            "com.unity.modules.imgui": "1.0.0",
            "com.unity.modules.jsonserialize": "1.0.0",
            "com.unity.modules.particlesystem": "1.0.0",
            "com.unity.modules.physics": "1.0.0",
            "com.unity.modules.ui": "1.0.0",
            "com.unity.modules.uielements": "1.0.0",
            "com.unity.modules.unitywebrequest": "1.0.0",
            "com.unity.ugui": "1.0.0",
        }
    }
deps = data.setdefault("dependencies", {})
changed = deps.get(pkg) != url
deps[pkg] = url
if changed or not os.path.exists(path):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
        f.write("\n")
    print(f"Packages/manifest.json: {pkg} -> {url}")
else:
    print(f"Packages/manifest.json already references {pkg} {url}")
PY

restore_kit_dll_names() {
  local kit="$1"
  [ -d "$kit" ] || return 0
  # Official APKs store StreamingAssets DLLs as *.dll.bytes; the source kit uses *.dll.
  find "$kit" -type f -name '*.dll.bytes' | while IFS= read -r f; do
    mv "$f" "${f%.bytes}"
  done
}

if [ -n "$APK" ]; then
  [ -f "$APK" ] || die "official APK not found: $APK"
  command -v unzip >/dev/null 2>&1 || die "unzip is required to extract assets/kit/ from the APK"
  echo "Extracting assets/kit/ from $APK into $KIT"
  TMP="$(mktemp -d "${TMPDIR:-/tmp}/oriport-kit.XXXXXX")"
  trap 'rm -rf "$TMP"' EXIT
  unzip -q -o "$APK" 'assets/kit/*' -d "$TMP" || die "APK has no assets/kit/ (need the official v1.0.2 APK)"
  [ -d "$TMP/assets/kit" ] || die "APK has no assets/kit/"
  mkdir -p "$KIT"
  cp -a "$TMP/assets/kit/." "$KIT/"
  restore_kit_dll_names "$KIT"
  trap - EXIT
  rm -rf "$TMP"
fi

if [ -d "$KIT" ]; then
  missing=0
  for f in classdata.tpk template templatescene levels.txt shared.txt; do
    if [ ! -e "$KIT/$f" ]; then
      echo "kit is missing $f" >&2
      missing=1
    fi
  done
  if [ ! -d "$KIT/compat-layouts" ]; then
    echo "kit is missing compat-layouts/" >&2
    missing=1
  fi
  [ "$missing" -eq 0 ] || die "KIT at $KIT is incomplete"
  echo "KIT ready: $KIT"
else
  echo "KIT not present at $KIT (pass the official v1.0.2 APK to extract it)"
fi

echo "Unity project: $UNITY_PROJECT"
echo "HybridCLR: $HYBRIDCLR_URL"
