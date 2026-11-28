#!/usr/bin/env bash
# Builds the Ruby 3.1 interpreter used *on the build machine* while
# cross-compiling Ruby for Android (Ubuntu 20.04's system Ruby 2.7 makes
# Ruby's install step fail). Installs into .build/hostruby/.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PREFIX="$ROOT/.build/hostruby"
SRC="$ROOT/.build/hostruby-src"

[[ -x "$PREFIX/bin/ruby" ]] && { "$PREFIX/bin/ruby" -v; exit 0; }
rm -rf "$SRC"
git clone -q --depth 1 -b mkxp-z-3.1.3 https://github.com/mkxp-z/ruby "$SRC"
cd "$SRC"
autoreconf -i
./configure --prefix="$PREFIX" --disable-install-doc --disable-rubygems
make -j"$(nproc)"
make install
"$PREFIX/bin/ruby" -v
