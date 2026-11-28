# Crade of Nightmare (CoN): Flowers to You Android Port

Unofficial Android launcher for **Cradle of Nightmare: Flowers to You**
(PC, RPG Maker VX Ace), running natively on the open-source
[mkxp-z](https://github.com/mkxp-z/mkxp-z) engine instead of Windows
emulation.

> **The game is not included.** You need your own copy of the PC game
> (English version). This project is not affiliated with the game's authors.

## Features

- Native ARM64 engine (mkxp-z + Ruby 3.1 + OpenGL ES), 60 FPS on handhelds
- Your **unmodified** game files: every fix is applied at runtime
  (`preload.rb` / `postload.rb`), nothing in the game is patched
  - Windows API calls (Steam, window management, F12 hook) are stubbed out
  - English is started directly (the EN/CN picker is skipped)
  - RGSS3 behaviour differences fixed (e.g. 0-height bitmaps)
- Sharper picture: 2× hi-res rendering + integer scaling
- Fix for overlapping text on Qualcomm Adreno GPUs
- Live MIDI music through FluidSynth with the GeneralUser GS soundfont
- Physical controllers (D-pad and/or left stick, configurable) and
  on-screen controls that can be turned off (AYN Thor, Retroid, …)
- Import of your PC saves, save import/export

## Install (players)

1. Download `CoN-Android-Port-<version>.apk` from the
   [Releases](../../releases) page and install it.
2. Copy the game's `CRADLE OF NIGHTMARE` folder (or just `en_us`) from your
   PC to the device, e.g. into `Download`.
3. Launch the app → **Select folder** → pick that folder → **Allow**.
   About 1.8 GB is copied into the app; PC saves in a `Save` folder next to
   `en_us` are imported too. You can delete the copy in `Download` afterwards.

Alternative: copy `en_us` over USB to
`Android/data/io.github.conport.launcher/files/mkxp-z/CradleOfNightmare`.

**Side menu** (swipe from the left screen edge): change game folder,
import/export saves, controller movement (D-pad + stick / D-pad / stick),
on-screen controls on/off, FPS counter, about & licenses.

## Build (developers)

Tested on Ubuntu 20.04 (WSL2) for the native part and Windows/Linux for
Gradle. Requirements: Android NDK **r27c**, Android SDK (platform 37),
JDK 17+, CMake ≥ 3.18, Meson, Ninja, autotools, pkg-config, bison, gperf,
patchelf, git, wget.

```sh
git clone --recurse-submodules https://github.com/<you>/CoN-Android-Port
cd CoN-Android-Port
ANDROID_NDK_HOME=/path/to/android-ndk-r27c ./scripts/build-all.sh
cd android && ./gradlew assemblePublicRelease
```

`scripts/build-all.sh` runs, in order:

| Script | Does |
|---|---|
| `build-host-ruby.sh` | builds the Ruby 3.1 used on the build machine |
| `build-native.sh` | applies `patches/mkxp-z-android-build.patch` to the engine submodule and cross-compiles it with all dependencies (SDL2, Ruby, OpenAL, …) |
| `build-fluidsynth.sh` | cross-compiles FluidSynth 2.5.6 (MIDI) |
| `fetch-soundfont.sh` | downloads GeneralUser GS from its official repository |

Release signing: create `android/keystore.properties` (`storeFile`,
`storePassword`, `keyAlias`, `keyPassword`); without it the APK is signed
with the local debug key.

### Layout

```
android/                 Gradle project (launcher, runtime fixes, licenses)
  app/src/main/          SDL activity, game import, controls, side menu
  app/src/public/        redistributable flavor: port scripts, FluidSynth, icon
engine/mkxp-z/           engine (git submodule, codeberg.org/warmwinter/mkxp-z)
patches/                 our changes to the engine's Android build
scripts/                 build scripts
```

The Gradle project also has a `personal` flavor that bundles a private game
copy in `android/app/src/personal/assets/game.zip`; that folder is ignored by
git and must never be published.

## Credits & licenses

- **mkxp-z** — GPL-2.0 (this project is therefore GPL-2.0 as well, see `LICENSE`)
- **MIDI soundfont: [GeneralUser GS](https://schristiancollins.com/generaluser.php)
  by S. Christian Collins** — GeneralUser GS License v2.0. Thank you!
- FluidSynth, OpenAL Soft, SDL2, Ruby and the other components listed in
  [`THIRD_PARTY.md`](THIRD_PARTY.md); full texts are shown in the app
  (side menu → About & licenses).
- *Cradle of Nightmare: Flowers to You* belongs to its authors. Buy the game.
- Claude AI (Opus 5.5): this entire project was vibe coded.