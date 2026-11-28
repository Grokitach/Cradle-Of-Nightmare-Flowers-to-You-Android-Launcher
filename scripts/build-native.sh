#!/usr/bin/env bash
# Builds the mkxp-z engine and all its dependencies for Android, then stages
# the shared libraries into android/app/src/main/jniLibs/<abi>/.
#
# Requirements (tested on Ubuntu 20.04 / WSL2): Android NDK r27c,
# CMake >= 3.18, Meson >= 0.56, Ninja, autoconf/automake/libtool, pkg-config,
# bison, gperf, git, wget, and a Ruby 3.1 build interpreter (see
# build-host-ruby.sh). Usage:
#
#   ANDROID_NDK_HOME=/path/to/android-ndk-r27c ./scripts/build-native.sh
#   ABIS="arm64-v8a" ...   # build a single ABI (default: arm64-v8a x86_64)
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENGINE="$ROOT/engine/mkxp-z"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to your Android NDK (r27c)}"
export ABIS="${ABIS:-arm64-v8a x86_64}"
export HOST_RUBY="${HOST_RUBY:-$ROOT/.build/hostruby/bin/ruby}"

[[ -x "$HOST_RUBY" ]] || { echo "Host Ruby 3.1 not found at $HOST_RUBY: run scripts/build-host-ruby.sh first"; exit 1; }
[[ -f "$ENGINE/meson.build" ]] || git -C "$ROOT" submodule update --init engine/mkxp-z

# Apply our Android build fixes to the engine checkout (idempotent).
if git -C "$ENGINE" apply --check "$ROOT/patches/mkxp-z-android-build.patch" 2>/dev/null; then
    git -C "$ENGINE" apply "$ROOT/patches/mkxp-z-android-build.patch"
fi

(cd "$ENGINE/android" && ./build.sh)

for ABI in $ABIS; do
    mkdir -p "$ROOT/android/app/src/main/jniLibs/$ABI"
    cp -f "$ENGINE/android/app/src/main/jniLibs/$ABI/"*.so "$ROOT/android/app/src/main/jniLibs/$ABI/"
done
echo "Engine libraries staged in android/app/src/main/jniLibs/"
