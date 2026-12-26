#!/bin/sh
# Give the private test app the game's global settings the game code relies on: layer and tag names, layer collisions,
# gravity, time step, voices. usage: sync-game-settings.sh <unity project> <extracted Ori project>
set -e
P="$1"
E="$2"
if [ -z "$P" ] || [ -z "$E" ]; then
  echo "usage: sync-game-settings.sh <unity project> <extracted Ori project>" >&2
  exit 2
fi
[ -d "$P/ProjectSettings" ] || { echo "sync-game-settings.sh: Unity project settings not found: $P/ProjectSettings" >&2; exit 1; }
[ -d "$E/ProjectSettings" ] || { echo "sync-game-settings.sh: extracted project not found: $E/ProjectSettings" >&2; exit 1; }
for f in TagManager TimeManager DynamicsManager; do
  [ -f "$E/ProjectSettings/$f.asset" ] || { echo "sync-game-settings.sh: missing $E/ProjectSettings/$f.asset" >&2; exit 1; }
  cp "$E/ProjectSettings/$f.asset" "$P/ProjectSettings/$f.asset"
done
[ -f "$E/ProjectSettings/AudioManager.asset" ] || { echo "sync-game-settings.sh: missing $E/ProjectSettings/AudioManager.asset" >&2; exit 1; }
sed 's/Default Speaker Mode: .*/Default Speaker Mode: 2/' "$E/ProjectSettings/AudioManager.asset" > "$P/ProjectSettings/AudioManager.asset"   # stereo
# The physics material every collider without one uses.
guid=$(sed -n 's/.*m_DefaultMaterial:.*guid: \([0-9a-f]*\).*/\1/p' "$E/ProjectSettings/DynamicsManager.asset")
m=$(grep -l "$guid" "$E"/Assets/PhysicMaterial/*.meta 2>/dev/null || true)
if [ -n "$m" ]; then
  mkdir -p "$P/Assets/GameSettings"
  # grep -l can return more than one path; copy the first match.
  m=$(printf '%s\n' "$m" | head -n 1)
  cp "$m" "${m%.meta}" "$P/Assets/GameSettings/"
  echo "default physics material: $(basename "${m%.meta}")"
fi
