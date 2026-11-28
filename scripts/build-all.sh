#!/usr/bin/env bash
# One-shot build of the redistributable APK (no game files).
#   ANDROID_NDK_HOME=/path/to/android-ndk-r27c ./scripts/build-all.sh
# Then: cd android && ./gradlew assemblePublicRelease
set -euo pipefail
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

"$DIR/build-host-ruby.sh"
"$DIR/build-native.sh"
"$DIR/build-fluidsynth.sh"
"$DIR/fetch-soundfont.sh"
echo
echo "Native parts ready. Build the APK with:"
echo "  cd android && ./gradlew assemblePublicRelease"
