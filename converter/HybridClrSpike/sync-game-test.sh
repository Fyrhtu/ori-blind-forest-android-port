#!/bin/sh
# Copy this spike's sources and OriPort's runtime/Compat code into the private Unity project, plus the converter.
# The patched game DLLs are only read by HybridCLR and the glue code. usage: KIT=<kit folder> sync-game-test.sh <unity project> <patched DLL dir>
set -e
P="$1"
D="$2"
if [ -z "$P" ] || [ -z "$D" ]; then
  echo "usage: KIT=<kit folder> sync-game-test.sh <unity project> <patched DLL dir>" >&2
  exit 2
fi
[ -d "$P" ] || { echo "sync-game-test.sh: Unity project not found: $P" >&2; exit 1; }
[ -d "$D" ] || { echo "sync-game-test.sh: patched DLL dir not found: $D" >&2; exit 1; }
[ -f "$D/OriPort.Glue.dll" ] || { echo "sync-game-test.sh: $D/OriPort.Glue.dll missing (run build-glue.sh first)" >&2; exit 1; }
R="$(cd "$(dirname "$0")/../.." && pwd)"
CONV="$R/converter/Phone/bin/Release/net8.0/linux-bionic-arm64/publish/oriport-converter"
[ -f "$CONV" ] || { echo "sync-game-test.sh: phone converter missing: $CONV (run converter/Phone/build.sh)" >&2; exit 1; }

cp -r "$R/converter/HybridClrSpike/Assets/." "$P/Assets/"
# OriPort's own code as the app's assemblies, under the names the patched game DLL references.
rm -rf "$P/Assets/OriPortRuntime" "$P/Assets/OriPortCompat"
mkdir -p "$P/Assets/OriPortRuntime" "$P/Assets/OriPortCompat"
cp "$R"/unity/Assets/OriPort/Platform/*.cs "$P/Assets/OriPortRuntime/"
(cd "$R/unity/Assets/OriPort/Compat" && find . -name '*.cs' | while read -r f; do mkdir -p "$P/Assets/OriPortCompat/$(dirname "$f")"; cp "$f" "$P/Assets/OriPortCompat/$f"; done)
echo '{ "name": "OriPort.Runtime", "references": ["OriPort.Compat"], "autoReferenced": true }' > "$P/Assets/OriPortRuntime/OriPort.Runtime.asmdef"
echo '{ "name": "OriPort.Compat", "references": [], "autoReferenced": true }' > "$P/Assets/OriPortCompat/OriPort.Compat.asmdef"
# The launcher, the touch controls and the manifest.
mkdir -p "$P/Assets/Plugins/Android"
cp -r "$R/unity/Assets/OriPort/Android/java/com" "$P/Assets/Plugins/Android/"
cp "$R/unity/Assets/OriPort/Android/AndroidManifest.xml" "$P/Assets/Plugins/Android/"
mkdir -p "$P/Assets/AppIcon"
cp "$R"/unity/Assets/OriPort/Android/icon/*.png "$P/Assets/AppIcon/"
# The converter (converter/Phone/build.sh): a program, named like a library because an app may only run what is in its library folder.
mkdir -p "$P/Assets/Plugins/Android/libs/arm64-v8a"
cp "$CONV" "$P/Assets/Plugins/Android/libs/arm64-v8a/liboriportconverter.so"
# What it needs: see "install" in converter/README.md.
rm -rf "$P/Assets/StreamingAssets"
mkdir -p "$P/Assets/StreamingAssets/game"
if [ -n "${KIT:-}" ]; then
  [ -d "$KIT" ] || { echo "sync-game-test.sh: KIT not found: $KIT" >&2; exit 1; }
  cp -r "$KIT" "$P/Assets/StreamingAssets/kit"
  if [ -d "$P/Assets/StreamingAssets/kit/compat-layouts" ]; then
    (
      cd "$P/Assets/StreamingAssets/kit/compat-layouts"
      for f in *.dll; do
        [ -e "$f" ] || continue
        mv "$f" "$f.bytes"
      done
    )
  fi
fi
# HybridCLR's generated C# must not become an Assembly-CSharp (that name is the game's hot-update DLL).
mkdir -p "$P/Assets/HybridCLR/Generate"
echo '{ "name": "HybridCLRGenerated", "references": [], "autoReferenced": false }' > "$P/Assets/HybridCLR/Generate/HybridCLRGenerated.asmdef"
# OriPort's own glue code. The game's own DLLs stay out of the app: each player's phone patches them.
cp "$D/OriPort.Glue.dll" "$P/Assets/StreamingAssets/game/OriPort.Glue.dll.bytes"
ls "$P/Assets/StreamingAssets"
