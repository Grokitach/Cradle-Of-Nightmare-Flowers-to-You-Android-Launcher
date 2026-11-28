#!/usr/bin/env bash
# Fetches the GeneralUser GS soundfont by S. Christian Collins
# (https://schristiancollins.com/generaluser.php, GeneralUser GS License v2.0)
# from its official repository and places it in the app assets.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC="$ROOT/.build/GeneralUser-GS"
PORT="$ROOT/android/app/src/public/assets/port"

[[ -d "$SRC" ]] || git clone -q --depth 1 https://github.com/mrbumpy409/GeneralUser-GS "$SRC"
cp -f "$SRC/GeneralUser-GS.sf2" "$PORT/GeneralUser-GS.sf2"
cp -f "$SRC/documentation/LICENSE.txt" "$PORT/licenses/GeneralUser-GS.txt"
echo "Soundfont: $PORT/GeneralUser-GS.sf2"
