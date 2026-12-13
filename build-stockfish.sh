#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
STOCKFISH_DIR="$ROOT/../stockfish-src"
NDK_VERSION="28.2.13676358"

if [[ -z "${ANDROID_HOME:-}" ]]; then
  echo "Set ANDROID_HOME to your Android SDK directory first." >&2
  exit 1
fi
export ANDROID_NDK_ROOT="$ANDROID_HOME/ndk/$NDK_VERSION"
if [[ ! -d "$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin" ]]; then
  echo "Install Android NDK $NDK_VERSION from Android Studio SDK Manager." >&2
  exit 1
fi
if [[ ! -d "$STOCKFISH_DIR/src" ]]; then
  git clone --depth 1 --branch sf_19 https://github.com/official-stockfish/Stockfish.git "$STOCKFISH_DIR"
fi
export PATH="$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
cd "$STOCKFISH_DIR/src"
make net
make -j2 build ARCH=armv8 COMP=ndk
make strip ARCH=armv8 COMP=ndk
mkdir -p "$ROOT/app/src/main/jniLibs/arm64-v8a" "$ROOT/app/src/main/assets/engine"
cp stockfish "$ROOT/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
cp ../Copying.txt "$ROOT/app/src/main/assets/engine/Copying.txt"
chmod 755 "$ROOT/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
echo "Stockfish built and copied into the Android app assets."
