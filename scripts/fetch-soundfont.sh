#!/usr/bin/env bash
# Fetches the MIDI soundfonts into the app assets:
#  - GeneralUser GS by S. Christian Collins
#    (https://schristiancollins.com/generaluser.php, GeneralUser GS License v2.0)
#    from its official repository (normal mode);
#  - TimGM6mb by Tim Brechbill (GPL-2.0) from the Debian timgm6mb-soundfont
#    source package, checksum-verified (performance mode).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC="$ROOT/.build/GeneralUser-GS"
PORT="$ROOT/android/app/src/public/assets/port"

[[ -d "$SRC" ]] || git clone -q --depth 1 https://github.com/mrbumpy409/GeneralUser-GS "$SRC"
cp -f "$SRC/GeneralUser-GS.sf2" "$PORT/GeneralUser-GS.sf2"
cp -f "$SRC/documentation/LICENSE.txt" "$PORT/licenses/GeneralUser-GS.txt"
echo "Soundfont: $PORT/GeneralUser-GS.sf2"

TIM_URL="https://deb.debian.org/debian/pool/main/t/timgm6mb-soundfont/timgm6mb-soundfont_1.3.orig.tar.gz"
TIM_SHA256="af8f3a00e416dfb262bcaa904a1c84df04a51b72bbc1313aed012bc754bdf99b"
TIM_TGZ="$ROOT/.build/timgm6mb-soundfont_1.3.orig.tar.gz"
mkdir -p "$ROOT/.build"
[[ -f "$TIM_TGZ" ]] || curl -fsSLo "$TIM_TGZ" "$TIM_URL"
echo "$TIM_SHA256  $TIM_TGZ" | sha256sum -c --quiet -
tar -xzf "$TIM_TGZ" -C "$ROOT/.build" timgm6mb-soundfont_1.3/TimGM6mb.sf2
cp -f "$ROOT/.build/timgm6mb-soundfont_1.3/TimGM6mb.sf2" "$PORT/TimGM6mb.sf2"
echo "Soundfont: $PORT/TimGM6mb.sf2"
