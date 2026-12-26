#!/bin/sh
# Builds the next numbered version. usage: release/release.sh <version>, e.g. 0.1.1 (after adding it to CHANGES.md)
# Every APK that is given out gets a new number, even for a small fix. VERSION: "<version> <Android version code>".
set -e
cd "$(dirname "$0")"
HERE="$(pwd)"
V="$1"; read -r OLD CODE < VERSION
case "$V" in [0-9]*.[0-9]*.[0-9]*) ;; *) echo "usage: release.sh <version>, the last one was $OLD"; exit 2;; esac
if [ "$(printf '%s\n%s\n' "$OLD" "$V" | sort -V | tail -1)" != "$V" ] || [ "$V" = "$OLD" ]; then
  echo "$V is not newer than $OLD"
  exit 2
fi
grep -q "^## $V " CHANGES.md || { echo "write what is new in $V in CHANGES.md first"; exit 2; }
export ORIPORT_VERSION="$V" ORIPORT_CODE=$((CODE + 1))
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
UNITY_PROJECT="${UNITY_PROJECT:-$DATA_HOME/oriport-thor/unity}"
APK_SH="${ORIPORT_APK_SH:-$HERE/apk.sh}"
[ -f "$APK_SH" ] || { echo "release.sh: APK build script not found: $APK_SH"; exit 1; }
rm -f "$UNITY_PROJECT/Builds/OriPort.apk"
bash "$APK_SH" "v$V"
cp "$UNITY_PROJECT/Builds/OriPort.apk" "Ori-BF-Port-$V.apk"      # fails here if the build did
echo "$V $ORIPORT_CODE" > VERSION
echo "Ori-BF-Port-$V.apk built. Now: commit, and git tag v$V"
