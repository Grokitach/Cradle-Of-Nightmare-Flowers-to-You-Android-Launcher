#!/usr/bin/env bash
# Cross-compiles FluidSynth (LGPL-2.1) for live MIDI playback and stages it in
# android/app/src/public/jniLibs/<abi>/libfluidsynth.so.
#
# The engine dlopen()s "libfluidsynth.so.3", but Android only packages files
# named lib*.so: we keep the file name libfluidsynth.so, set its soname to
# libfluidsynth.so.3 and the app loads it first (MainActivity.getLibraries),
# so the engine's dlopen finds the already-loaded library by soname.
#
# Requirements: Android NDK r27c, CMake, Ninja, patchelf.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to your Android NDK (r27c)}"
ABIS="${ABIS:-arm64-v8a x86_64}"
VERSION="v2.5.6"
SRC="$ROOT/.build/fluidsynth"

[[ -d "$SRC" ]] || git clone -q --depth 1 -b "$VERSION" https://github.com/FluidSynth/fluidsynth "$SRC"

for ABI in $ABIS; do
    B="$ROOT/.build/fluidsynth-$ABI"
    rm -rf "$B" && mkdir -p "$B"
    cmake -S "$SRC" -B "$B" -G Ninja \
        -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=21 -DANDROID_STL=c++_shared \
        -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON \
        -Dosal=cpp11 -Denable-native-dls=ON -Denable-threads=ON \
        -Denable-alsa=OFF -Denable-aufile=OFF -Denable-dbus=OFF -Denable-jack=OFF \
        -Denable-ladspa=OFF -Denable-libinstpatch=OFF -Denable-libsndfile=OFF \
        -Denable-midishare=OFF -Denable-opensles=OFF -Denable-oboe=OFF \
        -Denable-network=OFF -Denable-oss=OFF -Denable-sdl3=OFF -Denable-pulseaudio=OFF \
        -Denable-pipewire=OFF -Denable-readline=OFF -Denable-openmp=OFF \
        -Denable-systemd=OFF -Denable-ipv6=OFF
    ninja -C "$B" libfluidsynth
    DEST="$ROOT/android/app/src/public/jniLibs/$ABI"
    mkdir -p "$DEST"
    cp -f "$B/src/libfluidsynth.so" "$DEST/libfluidsynth.so"
    patchelf --set-soname libfluidsynth.so.3 "$DEST/libfluidsynth.so"
    echo "$ABI: $DEST/libfluidsynth.so"
done
