# Building RetroLAN 0.5

Build the APK on Linux x86-64. Android Studio is not needed for the build. The resulting app supports Android 4.4 / API 19 with ARMv7 and x86 native libraries.

## Prerequisites

- JDK 17 (Java, keytool), GNU Make, Bash, zip, tar, gzip, xz, GNU patch, and the usual GNU core utilities.
- Android SDK Platform 19 (`android.jar`) and Android SDK Build-Tools **35.0.0** (`aapt`, `aapt2`, `d8`, `zipalign`, `apksigner`).
- Android NDK **r25c** (`25.2.9519653`), CMake 3.x for GBA, and Eclipse ECJ **3.40.0** (compiler JAR).
- Optional host tests also need a host C compiler, Python 3, and zlib development headers.

## Build the NES + GBA APK

Set the SDK, NDK and ECJ paths to the locations on your computer. From the repository root:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
export ANDROID_JAR="$ANDROID_SDK_ROOT/platforms/android-19/android.jar"
export ANDROID_BUILD_TOOLS="$ANDROID_SDK_ROOT/build-tools/35.0.0"
export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/25.2.9519653"
export ECJ_JAR="$HOME/tools/ecj-3.40.0.jar"

RETROLAN_GBA=1 ./scripts/build-apk.sh
```

The script builds FCEUmm and mGBA from the pinned source archives, compiles the Android app and web assets, and signs and verifies `build/RetroLAN-0.5.0-dev.apk`. Omitting `RETROLAN_GBA=1` builds the older-versioned NES-only variant, not the full 0.5 preview. Source archive versions and bundled licenses are documented in [the native core notes](../app/src/main/cpp/README.md).

By default, a local development key is generated at `build/retrolan-dev.jks`. Keep it if you want to install subsequent builds over your own installation. A new key cannot update an APK signed by someone else; back up ROMs and saves before uninstalling any existing app. Never commit a keystore or password.

## Run and check

Install the APK on a compatible Android device, or with ADB once the device is connected:

```bash
adb install -r build/RetroLAN-0.5.0-dev.apk
```

Put the box and phone on the same trusted LAN, open Remote Control, and scan the QR code. To generate a small original test ROM without downloading a game:

```bash
python3 tests/native_rom.py build/PadCheck.nes
```

To exercise core input, video, audio, saved state and rewind from the Linux host:

```bash
RETROLAN_GBA=1 ./scripts/build-native.sh --test
```

Host tests do not measure Android or iPhone latency. The repository contains the application, native **console** emulator source and host diagnostics, not a bundled SDK, commercial ROMs, or a signing key.
