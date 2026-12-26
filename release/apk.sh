#!/usr/bin/env bash
# Builds the Ori BF Port APK from this repository on Linux (and Git Bash).
# Replaces the private helper that used to live outside the tree.
#
# usage: release/apk.sh [--skip-converter] [tag]
#
# Environment (defaults are relative to this clone or the user's home; override as needed):
#   UNITY_EDITOR      Unity 2022.3.62f3 editor binary
#   UNITY_PROJECT     local Unity project (outside git)
#   PATCHED_DLLS      folder of IL-patched game DLLs (HybridCLR reads these at build time)
#   ORI_EXTRACTED     AssetRipper export of the Steam game (ProjectSettings/*.asset)
#   KIT               converter kit folder copied into StreamingAssets
#   ORIPORT_APP_ID    Android applicationId (default com.oriport.ori.thor)
#   ORIPORT_VERSION / ORIPORT_CODE / ORIPORT_KEYS  passed through to Unity
#   STEAM_ASSEMBLY_CSHARP  optional path to the Steam Assembly-CSharp.dll (SHA-256 is checked)
#   ORIPORT_OFFICIAL_APK   optional official v1.0.2 APK; bootstrap extracts assets/kit/ from it
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
UNITY_VERSION="2022.3.62f3"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
STEAM_SHA256="18e70a4c96f093b6dc0ece83ad2842fd45a130196f17a13008d202e7b69c1d88"
GAME_DLLS=(
  LibTessDotNet
  LostPolygon.SpriteSharp.Clipper
  J2i.Net.XInputWrapper
  SteamworksManaged
  Assembly-CSharp-firstpass
  Assembly-CSharp
)

die() { echo "apk.sh: $*" >&2; exit 1; }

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

SKIP_CONVERTER=0
TAG="development"
while [ $# -gt 0 ]; do
  case "$1" in
    --skip-converter) SKIP_CONVERTER=1 ;;
    -h|--help)
      sed -n '2,16p' "$0"
      exit 0
      ;;
    -*) die "unknown option $1" ;;
    *) TAG="$1" ;;
  esac
  shift
done

UNITY_EDITOR="$(find_unity_editor || true)"
[ -n "$UNITY_EDITOR" ] || die "Unity $UNITY_VERSION editor not found; set UNITY_EDITOR"
[ -e "$UNITY_EDITOR" ] || die "UNITY_EDITOR not found: $UNITY_EDITOR"

UNITY_PROJECT="${UNITY_PROJECT:-$DATA_HOME/oriport-thor/unity}"
PATCHED_DLLS="${PATCHED_DLLS:-$DATA_HOME/oriport-thor/patched-dlls}"
ORI_EXTRACTED="${ORI_EXTRACTED:-$DATA_HOME/oriport-thor/extracted}"
KIT="${KIT:-$ROOT/assets/kit}"
ORIPORT_APP_ID="${ORIPORT_APP_ID:-com.oriport.ori.thor}"
export UNITY_EDITOR UNITY_PROJECT PATCHED_DLLS ORI_EXTRACTED KIT ORIPORT_APP_ID

if [ -n "${STEAM_ASSEMBLY_CSHARP:-}" ]; then
  [ -f "$STEAM_ASSEMBLY_CSHARP" ] || die "STEAM_ASSEMBLY_CSHARP not found: $STEAM_ASSEMBLY_CSHARP"
  got="$(sha256sum "$STEAM_ASSEMBLY_CSHARP" | awk '{print $1}')"
  [ "$got" = "$STEAM_SHA256" ] || die "Steam Assembly-CSharp.dll SHA-256 is $got, expected $STEAM_SHA256"
  echo "Steam Assembly-CSharp.dll SHA-256 matches the pinned build"
fi

need_dlls() {
  local d="$1" n
  [ -d "$d" ] || die "PATCHED_DLLS is not a directory: $d"
  for n in "${GAME_DLLS[@]}"; do
    [ -f "$d/$n.dll" ] || die "PATCHED_DLLS is missing $n.dll (IL-patch the Steam Managed DLLs first)"
  done
}

need_extracted() {
  local e="$1" f
  [ -d "$e/ProjectSettings" ] || die "ORI_EXTRACTED is not an AssetRipper project: $e"
  for f in TagManager TimeManager DynamicsManager AudioManager; do
    [ -f "$e/ProjectSettings/$f.asset" ] || die "ORI_EXTRACTED is missing ProjectSettings/$f.asset"
  done
}

need_kit() {
  local k="$1" f
  [ -d "$k" ] || die "KIT not found: $k (run release/bootstrap-project.sh with the official v1.0.2 APK)"
  for f in classdata.tpk template templatescene levels.txt shared.txt; do
    [ -e "$k/$f" ] || die "KIT is missing $f"
  done
  [ -d "$k/compat-layouts" ] || die "KIT is missing compat-layouts/"
}

echo "Building $TAG with applicationId $ORIPORT_APP_ID"
echo "  UNITY_EDITOR=$UNITY_EDITOR"
echo "  UNITY_PROJECT=$UNITY_PROJECT"
echo "  PATCHED_DLLS=$PATCHED_DLLS"
echo "  ORI_EXTRACTED=$ORI_EXTRACTED"
echo "  KIT=$KIT"

if [ -n "${ORIPORT_OFFICIAL_APK:-}" ]; then
  bash "$ROOT/release/bootstrap-project.sh" "$ORIPORT_OFFICIAL_APK"
else
  bash "$ROOT/release/bootstrap-project.sh"
fi

need_dlls "$PATCHED_DLLS"
need_extracted "$ORI_EXTRACTED"
need_kit "$KIT"

if [ "$SKIP_CONVERTER" -eq 0 ]; then
  echo "Building phone converter"
  bash "$ROOT/converter/Phone/build.sh"
else
  CONV="$ROOT/converter/Phone/bin/Release/net8.0/linux-bionic-arm64/publish/oriport-converter"
  [ -f "$CONV" ] || die "--skip-converter given but $CONV is missing"
  echo "Skipping phone converter (--skip-converter)"
fi

echo "Compiling OriPort.Glue.dll"
bash "$ROOT/converter/HybridClrSpike/build-glue.sh" "$PATCHED_DLLS"

echo "Syncing app sources into the Unity project"
bash "$ROOT/converter/HybridClrSpike/sync-game-test.sh" "$UNITY_PROJECT" "$PATCHED_DLLS"
bash "$ROOT/converter/HybridClrSpike/sync-game-settings.sh" "$UNITY_PROJECT" "$ORI_EXTRACTED"

LOG_DIR="${ORIPORT_LOG_DIR:-$UNITY_PROJECT/logs}"
mkdir -p "$LOG_DIR" "$UNITY_PROJECT/Builds"

if [ ! -d "$UNITY_PROJECT/HybridCLRData" ]; then
  echo "HybridCLRData is absent; running HclrBuild.Install"
  "$UNITY_EDITOR" -batchmode -nographics -quit \
    -projectPath "$UNITY_PROJECT" \
    -executeMethod HclrBuild.Install \
    -logFile "$LOG_DIR/hclr-install.log"
  [ -d "$UNITY_PROJECT/HybridCLRData" ] || die "HclrBuild.Install did not create HybridCLRData (see $LOG_DIR/hclr-install.log)"
fi

echo "Unity batchmode: HclrBuild.BuildGameTest"
rm -f "$UNITY_PROJECT/Builds/OriPort.apk"
"$UNITY_EDITOR" -batchmode -nographics -quit \
  -projectPath "$UNITY_PROJECT" \
  -buildTarget Android \
  -executeMethod HclrBuild.BuildGameTest \
  -oriGameDlls "$PATCHED_DLLS" \
  -logFile "$LOG_DIR/hclr-build.log"

[ -f "$UNITY_PROJECT/Builds/OriPort.apk" ] || die "Unity did not write $UNITY_PROJECT/Builds/OriPort.apk (see $LOG_DIR/hclr-build.log)"
echo "APK: $UNITY_PROJECT/Builds/OriPort.apk"
