#!/usr/bin/env bash
# OriPort.Glue.dll: OriPort's own code that uses the game's types (unity/Assets/OriPort/GameGlue), compiled against the
# patched game DLLs. usage: build-glue.sh <patched DLL dir> (writes OriPort.Glue.dll there). The video adapter is left out:
# the converter writes that one into the game DLL.
# Linux: Unity under ~/Unity/Hub/Editor/2022.3.62f3, csc.dll from the .NET SDK on PATH, no cygpath.
# Windows Git Bash: Unity under /c/Program Files, cygpath -m for the compiler.
set -e
D="$1"
[ -n "$D" ] || { echo "usage: build-glue.sh <patched DLL dir>" >&2; exit 2; }
R="$(cd "$(dirname "$0")/../.." && pwd)"
UNITY_VERSION="2022.3.62f3"

is_windows_shell() {
  case "$(uname -s 2>/dev/null || true)" in
    MINGW*|MSYS*|CYGWIN*|Windows_NT) return 0 ;;
    *) return 1 ;;
  esac
}

# Compiler arguments on Git Bash need mixed Windows paths; on Linux the native path is already correct.
winpath() {
  if command -v cygpath >/dev/null 2>&1; then
    cygpath -m "$1"
  else
    printf '%s\n' "$1"
  fi
}

find_unity_data() {
  if [ -n "${UNITY_EDITOR:-}" ]; then
    editor_dir=$(dirname "$UNITY_EDITOR")
    if [ -d "$editor_dir/Data" ]; then
      printf '%s\n' "$editor_dir/Data"
      return 0
    fi
  fi
  if is_windows_shell; then
    for c in \
      "/c/Program Files/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Data" \
      "$HOME/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Data"
    do
      [ -d "$c" ] && { printf '%s\n' "$c"; return 0; }
    done
  else
    for c in \
      "$HOME/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Data" \
      "/opt/unityhub/Editor/${UNITY_VERSION}/Editor/Data"
    do
      [ -d "$c" ] && { printf '%s\n' "$c"; return 0; }
    done
  fi
  return 1
}

find_csc() {
  if [ -n "${CSC:-}" ] && [ -f "$CSC" ]; then
    printf '%s\n' "$CSC"
    return 0
  fi
  if command -v dotnet >/dev/null 2>&1; then
    # Last installed 8.x SDK if present, otherwise the last SDK listed.
    sdk_line=$(dotnet --list-sdks 2>/dev/null | awk '/^8\./ { line=$0 } END { print line }')
    if [ -z "$sdk_line" ]; then
      sdk_line=$(dotnet --list-sdks 2>/dev/null | awk 'NF { line=$0 } END { print line }')
    fi
    if [ -n "$sdk_line" ]; then
      sdk_ver=$(printf '%s\n' "$sdk_line" | awk '{ print $1 }')
      sdk_base=$(printf '%s\n' "$sdk_line" | sed 's/.*\[\(.*\)\]/\1/')
      if [ -f "$sdk_base/$sdk_ver/Roslyn/bincore/csc.dll" ]; then
        printf '%s\n' "$sdk_base/$sdk_ver/Roslyn/bincore/csc.dll"
        return 0
      fi
    fi
  fi
  if is_windows_shell; then
    csc=""
    for c in "/c/Program Files/dotnet/sdk/"*/Roslyn/bincore/csc.dll; do
      [ -f "$c" ] && csc="$c"
    done
    if [ -n "$csc" ]; then
      printf '%s\n' "$csc"
      return 0
    fi
  fi
  return 1
}

E="$(find_unity_data)" || {
  echo "build-glue.sh: Unity ${UNITY_VERSION} editor data not found. Set UNITY_EDITOR." >&2
  exit 1
}
CSC="$(find_csc)" || {
  echo "build-glue.sh: csc.dll not found. Install the .NET 8 SDK and put dotnet on PATH." >&2
  exit 1
}
M="$E/MonoBleedingEdge/lib/mono/unityaot-linux"
U="$E/Managed/UnityEngine"
[ -d "$M" ] || { echo "build-glue.sh: missing $M" >&2; exit 1; }
[ -d "$U" ] || { echo "build-glue.sh: missing $U" >&2; exit 1; }

W="$(winpath "$R")"
CSC_W="$(winpath "$CSC")"
T="$D/glue-ref"
mkdir -p "$T"
refs=()
for m in CoreModule ParticleSystemModule InputLegacyModule AndroidJNIModule PhysicsModule ImageConversionModule; do
  refs+=("-r:$(winpath "$U/UnityEngine.$m.dll")")
done
# The app's own assembly, for reference only (the app compiles the real one).
dotnet "$CSC_W" -nologo -nostdlib -noconfig -t:library -out:"$(winpath "$T/OriPort.Runtime.dll")" \
  "-r:$(winpath "$M/mscorlib.dll")" "-r:$(winpath "$M/System.dll")" "-r:$(winpath "$M/System.Core.dll")" \
  "-r:$(winpath "$M/Facades/netstandard.dll")" "${refs[@]}" \
  "$W/unity/Assets/OriPort/Platform/OriPortVirtualPad.cs" "$W/unity/Assets/OriPort/Platform/OriPortPointer.cs" \
  "$W/unity/Assets/OriPort/Platform/OriPortPrompts.cs" "$W/unity/Assets/OriPort/Platform/OriPortPaths.cs" \
  "$W/unity/Assets/OriPort/Platform/OriPortSettings.cs" "$W/unity/Assets/OriPort/Platform/OriPortMark.cs" \
  "$W/unity/Assets/OriPort/Platform/OriPortOnScreen.cs"
dotnet "$CSC_W" -nologo -nostdlib -noconfig -t:library -out:"$(winpath "$D/OriPort.Glue.dll")" \
  "-r:$(winpath "$M/mscorlib.dll")" "-r:$(winpath "$M/System.dll")" "-r:$(winpath "$M/System.Core.dll")" \
  "-r:$(winpath "$M/Facades/netstandard.dll")" "${refs[@]}" \
  "-r:$(winpath "$T/OriPort.Runtime.dll")" "-r:$(winpath "$D/Assembly-CSharp.dll")" \
  "-r:$(winpath "$D/Assembly-CSharp-firstpass.dll")" \
  "$W/unity/Assets/OriPort/GameGlue/OriPortTouchState.cs" "$W/unity/Assets/OriPort/GameGlue/OriPortBlocks.cs" \
  "$W/unity/Assets/OriPort/GameGlue/OriPortBadPositions.cs" "$W/unity/Assets/OriPort/GameGlue/OriPortPortals.cs" \
  "$W/unity/Assets/OriPort/GameGlue/OriPortEffects.cs" "$W/unity/Assets/OriPort/GameGlue/OriPortBlockMove.cs" \
  "$W/unity/Assets/OriPort/GameGlue/OriPortThorCompanion.cs"
rm -r "$T"
