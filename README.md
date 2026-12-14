<p align="center"><img src="assets/retrolan-logo.svg" width="88" height="88" alt="RetroLAN"></p>

# RetroLAN

**[English](README.md)** · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

Play retro games on an Android TV box with your phone as a wireless controller. The game runs on the box. Your phone only needs a browser.

**Language:** RetroLAN follows the device language where available and falls back to English. Use the flag in the top-right corner to choose English, Simplified Chinese, Traditional Chinese, Japanese, or Korean.

## Getting started

Build the APK from this repository using the [build guide](docs/BUILDING.md).

1. Install the APK on a box running **Android 4.4 (API 19) or later** with an **ARMv7 or x86** processor. Connect the box and phone to the same trusted home network.
2. On the TV, select **Remote Control** in the top right and press OK. Scan the QR code with your phone and open the page in your browser. On iPhone, use Safari.
3. Upload an uncompressed **NES/FC** (`.nes`) or **Game Boy Advance** (`.gba`) ROM. Return to the 3×3 library on the TV and start the game.
4. Open the controller on your phone and turn it sideways. The layout follows the game, including L and R buttons for GBA.

## While you play

- **Covers:** RetroLAN identifies ROMs locally. With automatic matching enabled, your phone downloads matching artwork from Libretro. The ROM is never sent to Libretro. You can also upload a PNG or JPEG cover.
- **Quick saves:** Each ROM has one quick-save slot, separate from in-game saves. A new quick save replaces the previous one.
- **Rewind:** Hold the rewind button to watch recent gameplay run backward. Release it to resume at that point. The current session keeps up to about 10 seconds of history, depending on the game.

## Code layout

- [`app/src/main/java/`](app/src/main/java/): Android TV UI, library, audio, save states and local server
- [`app/src/main/assets/index.html`](app/src/main/assets/index.html): Phone controller and ROM upload page
- [`app/src/main/cpp/`](app/src/main/cpp/): JNI bridge and the FCEUmm (NES) and mGBA (GBA) cores
- [`scripts/`](scripts/): Android APK and native build scripts
- [`tests/`](tests/): Host tests and original diagnostic ROM generators

Build on Linux x86-64 with JDK 17, Android API 19, Build-Tools 35.0.0, NDK r25c, ECJ 3.40.0 and CMake 3.x. The guide lists the required paths.

```bash
RETROLAN_GBA=1 ./scripts/build-apk.sh
```

## Testing and limits

Use only ROMs you have the right to play. No commercial ROMs or BIOS files are included. Pairing uses local HTTP. Do not expose the service to the internet.
