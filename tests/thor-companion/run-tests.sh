#!/usr/bin/env bash
# Pure-Java Thor companion tests. No Android SDK, no Unity. GPL-3.0-or-later.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SRC="$ROOT/unity/Assets/OriPort/Android/java/com/oriport/android"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac -d "$OUT" \
  "$SRC/ThorAbilityBits.java" \
  "$SRC/ThorMapTransform.java" \
  "$SRC/ThorCompanionBridge.java" \
  "$ROOT/tests/thor-companion/ThorCompanionLogicTest.java"
java -cp "$OUT" ThorCompanionLogicTest
