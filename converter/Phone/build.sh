#!/bin/sh
# build.sh: the converter for Android (arm64), in bin/Release/net8.0/linux-bionic-arm64/publish/oriport-converter
# Linux: Unity Hub NDK under ~/Unity/Hub/Editor/2022.3.62f3, linux-x86_64 clang.
# Windows Git Bash: the same editor under /c/Program Files, windows-x86_64 clang.
set -e
cd "$(dirname "$0")"

UNITY_VERSION="2022.3.62f3"

is_windows_shell() {
  case "$(uname -s 2>/dev/null || true)" in
    MINGW*|MSYS*|CYGWIN*|Windows_NT) return 0 ;;
    *) return 1 ;;
  esac
}

find_ndk() {
  if [ -n "${ANDROID_NDK_ROOT:-}" ] && [ -d "$ANDROID_NDK_ROOT" ]; then
    printf '%s\n' "$ANDROID_NDK_ROOT"
    return 0
  fi
  if [ -n "${ANDROID_NDK_HOME:-}" ] && [ -d "$ANDROID_NDK_HOME" ]; then
    printf '%s\n' "$ANDROID_NDK_HOME"
    return 0
  fi
  if [ -n "${UNITY_EDITOR:-}" ]; then
    editor_dir=$(dirname "$UNITY_EDITOR")
    if [ -d "$editor_dir/Data/PlaybackEngines/AndroidPlayer/NDK" ]; then
      printf '%s\n' "$editor_dir/Data/PlaybackEngines/AndroidPlayer/NDK"
      return 0
    fi
  fi
  if is_windows_shell; then
    for c in \
      "/c/Program Files/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Data/PlaybackEngines/AndroidPlayer/NDK" \
      "$HOME/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Data/PlaybackEngines/AndroidPlayer/NDK"
    do
      [ -d "$c" ] && { printf '%s\n' "$c"; return 0; }
    done
  else
    for c in \
      "$HOME/Unity/Hub/Editor/${UNITY_VERSION}/Editor/Data/PlaybackEngines/AndroidPlayer/NDK" \
      "/opt/unityhub/Editor/${UNITY_VERSION}/Editor/Data/PlaybackEngines/AndroidPlayer/NDK"
    do
      [ -d "$c" ] && { printf '%s\n' "$c"; return 0; }
    done
  fi
  return 1
}

ndk_host_tag() {
  ndk="$1"
  if is_windows_shell && [ -d "$ndk/toolchains/llvm/prebuilt/windows-x86_64/bin" ]; then
    printf '%s\n' "windows-x86_64"
    return 0
  fi
  case "$(uname -m 2>/dev/null || true)" in
    aarch64|arm64)
      if [ -d "$ndk/toolchains/llvm/prebuilt/linux-aarch64/bin" ]; then
        printf '%s\n' "linux-aarch64"
        return 0
      fi
      ;;
  esac
  if [ -d "$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin" ]; then
    printf '%s\n' "linux-x86_64"
    return 0
  fi
  if [ -d "$ndk/toolchains/llvm/prebuilt/windows-x86_64/bin" ]; then
    printf '%s\n' "windows-x86_64"
    return 0
  fi
  return 1
}

NDK="$(find_ndk)" || {
  echo "build.sh: Android NDK not found. Set ANDROID_NDK_ROOT or UNITY_EDITOR, or install Unity ${UNITY_VERSION} with Android Build Support." >&2
  exit 1
}
HOST="$(ndk_host_tag "$NDK")" || {
  echo "build.sh: NDK LLVM toolchain not found under $NDK/toolchains/llvm/prebuilt" >&2
  exit 1
}
export PATH="$NDK/toolchains/llvm/prebuilt/$HOST/bin:$PATH"
command -v dotnet >/dev/null 2>&1 || {
  echo "build.sh: dotnet is not on PATH (need the .NET 8 SDK)" >&2
  exit 1
}
dotnet publish -c Release -r linux-bionic-arm64 "$@"
