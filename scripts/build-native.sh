#!/usr/bin/env bash
# Cross-compiles libvncclient.so for every ABI and checks 16 KB alignment.
# Needs: Android NDK, cmake >= 3.22, ninja, perl, make, patch, nasm (x86_64).
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
NDK_VERSION=29.0.14206865
NDK=${ANDROID_NDK_HOME:-${ANDROID_HOME:?set ANDROID_HOME or ANDROID_NDK_HOME}/ndk/$NDK_VERSION}
[ -f "$NDK/build/cmake/android.toolchain.cmake" ] || { echo "No NDK at $NDK" >&2; exit 1; }
grep -q "Pkg.Revision *= *\(2[89]\|[3-9][0-9]\)\." "$NDK/source.properties" ||
  { echo "NDK r28 or later is required" >&2; exit 1; }

for abi in ${ABIS:-arm64-v8a armeabi-v7a x86_64}; do
  build="$ROOT/build/native/$abi"
  cmake -S "$ROOT/native" -B "$build" -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release
  cmake --build "$build"
  mkdir -p "$ROOT/build/jniLibs/$abi"
  cp "$build/libvncclient.so" "$ROOT/build/jniLibs/$abi/"
done

READELF=$(echo "$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-readelf) \
  "$ROOT/scripts/check-16kb.sh" "$ROOT/build/jniLibs"
