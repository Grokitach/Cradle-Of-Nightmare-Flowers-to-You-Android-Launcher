<p align="center">
<img src="https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/3469850/header.jpg" alt="CONFTYLogo" width="650" />
</p>

## Cradle of Nightmare: Flowers to You – Unofficial Android Native Port
 ![GitHub Release](https://img.shields.io/github/v/release/Grokitach/Cradle-Of-Nightmare-Flowers-to-You-Android-Launcher)
 ![GitHub Downloads (all assets, all releases)](https://img.shields.io/github/downloads/Grokitach/Cradle-Of-Nightmare-Flowers-to-You-Android-Launcher/total)
 ![Game Version](https://img.shields.io/badge/game_version-3.2.0_English-black)

Unofficial English Android launcher for **Cradle of Nightmare: Flowers to You**
(PC, RPG Maker VX Ace), running natively on the open-source
[mkxp-z](https://github.com/mkxp-z/mkxp-z) engine. Entirely vibe-coded by Opus 5.5 under strict supervision.

> [!IMPORTANT]
> **The game is not included.** You need your own copy of the PC game
> (English version). This project is not affiliated with the game's authors.

> [!NOTE]
> *Cradle of Nightmare: Flowers to You* belongs to its authors. [Buy the game on Steam](https://store.steampowered.com/app/3469850/%E5%99%A9%E6%A2%A6%E6%91%87%E7%AF%AE%E7%8C%AE%E8%8A%B1%E4%BA%8E%E4%BD%A0/)


## Features

- **Android Native** ARM64 engine (mkxp-z + Ruby 3.1 + OpenGL ES), 60 FPS on handhelds and phones, unlike the 10-20 FPS when using the Steam version through FEX.
- **Port configuration menu** when swipping the right edge of the screen.
- **Configurable text size to better fit small screens** (100 / 110 / 120 %) (`textscale.rb`): dialogue is re-flowed and
  word-wrapped to the message box so larger text is never cut off.
- **Sharper picture**: 2× hi-res rendering + integer scaling; with an optional
  performance mode (off by default, suggested on Mali GPUs) renders at 1× and less 
  rich MIDI soundbank.
- **Physical controllers support** with the choice between D-pad and/or left stick to move the character, and fully configurable bindings (side menu, `gamepad/ControllerBindings.java`).
- **Configurable on-screen pad**, which can be turned off, showing only the buttons the game uses alongside a virtual D-pad or joystick, your choice.
- **Quick Skills** (`quickskills.rb`): assign a skill to L2 / R2 in the Skill
  menu, then cast it on the map with the trigger — controller triggers and
  on-screen L2 / R2 buttons.
- **Quick save** (`quicksave.rb`): the on-screen SAVE button, or L2 + R2 held
  together for a second on a controller, saves to the first slot (Memory 1)
  from the map, the same way the Save menu does; it is refused (with a
  notice) during events, messages or where the game disables saving, and the
  previous Memory 1 file is restored if saving fails.
- **Soft reset**: hold for 1 second the on-screen RESET button, or L1 + R1 on a controller,
   to return to the title screen.
- **Optional CRT filters** (side menu slider): None, NES Mini, Potato warm,
  Hyllian, Royale xm29plus — single-pass shaders written for this port,
  inspired by the libretro presets of the same names.
- **Optional sliders for darker ambient light and thicker fog**.
- Live MIDI music through FluidSynth with the rich GeneralUser GS soundfont.
- **Saves Import/Export** between PC and Android.
- **Performance fixes** (`perf.rb`): on maps, the game's variable HUD no
  longer redraws a full-screen bitmap every frame while hidden, and the
  lighting script skips needless copies and off-screen lights (about a third
  less per-frame script time on a 100-event map). In battle, the sliding
  HP/MP/TP gauges draw their slanted ends by rows instead of pixel by pixel
  and skip unchanged frames, the battle log only redraws new lines (plain
  text in one call instead of one per character), and repeated status window
  refreshes within one frame are merged (worst battle frames ~270 → ~90 ms on an Android emulator running on PC). The battle target window no longer slides its
  gauges from stale values when opened. The save/load screen builds slot preview pictures from a
  small BMP file instead of ~36,000 `set_pixel` calls (2.2 s → ~70 ms per slot).
- **Map edges fix compared to JoiPlay** (`mapedge.rb`): the 667×487 screen is not a whole number of
  tiles, so at a map's right/bottom edge (and on maps smaller than the
  screen) the tilemap showed tiles repeated from the other side of the map;
  that area is now black on non-looping maps.

## Install (players)

1. Download `CoN-Android-Port-<version>.apk` from the
   [Releases](../../releases) page and install it
   (it appears as **Cradle of Nightmare: FTY**).
2. Copy the game's `CRADLE OF NIGHTMARE` folder (or just `en_us`) from your
   PC to the device, e.g. into `Download`.
3. Launch the app → **Select folder** → pick that folder → **Allow**.
   About 1.8 GB is copied into the app; PC saves in a `Save` folder next to
   `en_us` are imported too. You can delete the copy in `Download` afterwards.

Alternative: copy `en_us` over USB to
`Android/data/io.github.conport.launcher/files/mkxp-z/CradleOfNightmare`.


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

`patches/mkxp-z-android-build.patch` contains our engine changes: build
fixes (OpenSSL NDK root, host Ruby, optional libraries) and a fix for a crash
after ~9 minutes of play (per-frame JNI activity lookup in
`src/eventthread.cpp`) and the CRT filter pass (`shader/crt.frag`, final blit
in `src/display/graphics.cpp`).

Release signing: create `android/keystore.properties` (`storeFile`,
`storePassword`, `keyAlias`, `keyPassword`); without it the APK is signed
with the local debug key.

### Layout

```
android/                 Gradle project (launcher, runtime fixes, licenses)
  app/src/main/          SDL activity, game import, controls, side menu
  app/src/public/        redistributable flavor: port scripts, FluidSynth, icon
engine/mkxp-z/           engine (git submodule, codeberg.org/warmwinter/mkxp-z)
patches/                 our changes to the engine
scripts/                 build scripts
```

The Gradle project also has a `personal` flavor that bundles a private game
copy in `android/app/src/personal/assets/game.zip`; that folder is ignored by
git and must never be published.

## Credits & licenses

- **mkxp-z** — GPL-2.0 (this project is therefore GPL-2.0 as well, see `LICENSE`)
- **MIDI soundfont: [GeneralUser GS](https://schristiancollins.com/generaluser.php)
  by S. Christian Collins** — GeneralUser GS License v2.0. Thank you!
- **Performance-mode soundfont: TimGM6mb by Tim Brechbill** — GPL-2.0
  (from the Debian timgm6mb-soundfont package)
- FluidSynth, OpenAL Soft, SDL2, Ruby and the other components listed in
  [`THIRD_PARTY.md`](THIRD_PARTY.md); full texts are shown in the app
  (side menu → About & licenses).
- *Cradle of Nightmare: Flowers to You* belongs to its authors. Buy the game.
