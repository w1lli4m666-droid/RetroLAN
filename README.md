<p align="center"><img src="assets/retrolan-logo.svg" width="88" height="88" alt="RetroLAN"></p>

# RetroLAN

**[English](README.md)** · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

Play retro games on an Android TV box with your phone as a wireless controller. The game runs on the box. Your phone only needs a browser.

**Language:** RetroLAN follows the device language where available and falls back to English. Use the flag in the top-right corner to choose English, Simplified Chinese, Traditional Chinese, Japanese, or Korean.

## Getting started

This repository currently contains documentation and artwork. To try RetroLAN, ask the maintainer for a test build.

1. Install the APK on a box running **Android 4.4 (API 19) or later** with an **ARMv7 or x86** processor. Connect the box and phone to the same trusted home network.
2. On the TV, select **Remote Control** in the top right and press OK. Scan the QR code with your phone and open the page in your browser. On iPhone, use Safari.
3. Upload an uncompressed **NES/FC** (`.nes`) or **Game Boy Advance** (`.gba`) ROM. Return to the 3×3 library on the TV and start the game.
4. Open the controller on your phone and turn it sideways. The layout follows the game, including L and R buttons for GBA.

## While you play

- **Covers:** RetroLAN identifies ROMs locally. With automatic matching enabled, your phone downloads matching artwork from Libretro. The ROM is never sent to Libretro. You can also upload a PNG or JPEG cover.
- **Quick saves:** Each ROM has one quick-save slot, separate from in-game saves. A new quick save replaces the previous one.
- **Rewind:** Hold the rewind button to watch recent gameplay run backward. Release it to resume at that point. The current session keeps up to about 10 seconds of history, depending on the game.

## Testing and limits

The Windows test package runs an Android 4.4.2 x86 emulator. First-time setup needs Android SDK Command-line Tools and hardware virtualization. Extract the package, run `Start-RetroLAN.cmd` and keep its window open while playing. Emulator results do not predict performance on a physical ARMv7 box.

Use only ROMs you have the right to play. No commercial ROMs or BIOS files are included. Pairing uses local HTTP. Do not expose the service to the internet.
