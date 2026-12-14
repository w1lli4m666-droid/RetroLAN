#!/usr/bin/env bash
# Use the official Linux NDK r25c. No network requests are needed.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
CPP="$ROOT/app/src/main/cpp"
LIBS="$ROOT/app/src/main/jniLibs"
WORK="$ROOT/build/native"
mkdir -p "$WORK"
cd "$WORK"
HASH=090c7a31181398be0b89ed8ddf16a991705c6938f071dd2eb0f605bc9ea17e84
echo "$HASH  $CPP/libretro-fceumm.tar.gz" | sha256sum --check
tar xzf "$CPP/libretro-fceumm.tar.gz"
make_core() {
    make -j"${JOBS:-4}" -f "$CPP/Core.mk" FRONTEND="$CPP" TESTS="$ROOT/tests" "$@"
}
NDK=${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-${NDK:-}}}
export ANDROID_NDK_HOME="$NDK"
WITH_GBA=${RETROLAN_GBA:-0}
CMAKE=${CMAKE:-cmake}
MGBA_SRC="$WORK/mgba-0.10.5"
MGBA_OPTS=(
    -DBUILD_LIBRETRO=ON -DSKIP_LIBRARY=ON -DDISABLE_DEPS=ON
    -DM_CORE_GBA=ON -DM_CORE_GB=OFF -DBUILD_QT=OFF -DBUILD_SDL=OFF
    -DBUILD_GL=OFF -DBUILD_GLES2=OFF -DBUILD_GLES3=OFF -DBUILD_LTO=OFF
    -DUSE_DEBUGGERS=OFF -DUSE_FFMPEG=OFF -DUSE_MINIZIP=OFF -DUSE_LIBZIP=OFF
    -DUSE_LZMA=OFF -DUSE_ELF=OFF -DUSE_LUA=OFF -DENABLE_SCRIPTING=OFF
)
if [ "$WITH_GBA" = 1 ]; then
    command -v "$CMAKE" >/dev/null || { echo 'mGBA requires CMake 3.x; set CMAKE to its path.' >&2; exit 1; }
    archive="$CPP/mgba-0.10.5.tar.xz"
    echo "5214a35ee7bf4f3b79a428d966462424aa05f589dcf1e1626c1b72efaa6c049c  $archive" | sha256sum --check
    digest=$(cat "$archive" "$CPP/mgba-reload.patch" | sha256sum | cut -d' ' -f1)
    if [ ! -f "$MGBA_SRC/.retrolan-prepared" ] || [ "$(cat "$MGBA_SRC/.retrolan-prepared")" != "$digest" ]; then
        tar -xJf "$archive"
        patch --batch --forward -p1 -d "$MGBA_SRC" < "$CPP/mgba-reload.patch"
        printf '%s\n' "$digest" > "$MGBA_SRC/.retrolan-prepared"
    fi
fi
build_mgba() {
    local out="$1"
    shift
    "$CMAKE" -S "$MGBA_SRC" -B "$out" "${MGBA_OPTS[@]}" "$@"
    "$CMAKE" --build "$out" -j"${JOBS:-4}" --target mgba_libretro
}
if [ "${1:-}" = "--test" ]; then
    make_core OUT=host host/smoke
    python3 "$ROOT/tests/native_rom.py" "$WORK/PadCheck.nes"
    python3 "$ROOT/tests/native_rom.py" "$WORK/TimelineCheck.nes" --timeline
    ./host/smoke --timeline "$WORK/TimelineCheck.nes" "$WORK"
    if [ "$WITH_GBA" = 1 ]; then
        build_mgba "$WORK/mgba-host"
        python3 "$ROOT/tests/native_gba_rom.py" "$WORK/PadCheck.gba"
        ./host/smoke "$WORK/PadCheck.nes" "$WORK" "$WORK/PadCheck.gba" "$WORK/mgba-host/mgba_libretro.so"
        python3 "$ROOT/tests/native_gba_rom.py" "$WORK/TimelineCheck.gba" --timeline
        ./host/smoke --timeline "$WORK/TimelineCheck.gba" "$WORK" "$WORK/mgba-host/mgba_libretro.so"
    else
        ./host/smoke "$WORK/PadCheck.nes" "$WORK"
    fi
    exit 0
fi
if [ -z "$NDK" ] || [ ! -x "$NDK/ndk-build" ]; then
    echo 'Set ANDROID_NDK_HOME to the absolute path of Android NDK r25c.' >&2; exit 1
fi
BIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
for abi in ${ABIS:-armeabi-v7a x86}; do
    flags=""
    case "$abi" in
        armeabi-v7a) target=armv7a-linux-androideabi19; flags="-march=armv7-a -marm -mfpu=vfpv3-d16" ;;
        x86) target=i686-linux-android19 ;;
        arm64-v8a) target=aarch64-linux-android21 ;;
        x86_64) target=x86_64-linux-android21 ;;
        *) echo "Unknown ABI: $abi" >&2; exit 1 ;;
    esac
    echo "Building FCEUmm fb919fb for $abi ..."
    make_core CC="$BIN/$target-clang" "CPUFLAGS=$flags" OUT="$abi" "$abi/libretrolan.so"
    mkdir -p "$LIBS/$abi"
    cp "$abi/libretrolan.so" "$LIBS/$abi/"
    if [ "$WITH_GBA" = 1 ]; then
        api=19
        case "$abi" in arm64-v8a|x86_64) api=21 ;; esac
        mgba_flags=-fvisibility=hidden
        if [ "$abi" = armeabi-v7a ]; then mgba_flags="$mgba_flags -mfpu=vfpv3-d16"; fi
        build_mgba "$WORK/mgba-$abi" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
            -DANDROID_PLATFORM="android-$api" -DANDROID_ABI="$abi" -DANDROID_STL=none \
            "-DCMAKE_C_FLAGS=$mgba_flags" \
            "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,defs,-z,max-page-size=16384,--version-script=$CPP/mgba-exports.map"
        "$BIN/llvm-strip" --strip-unneeded "$WORK/mgba-$abi/mgba_libretro.so" -o "$LIBS/$abi/libretrolan_mgba.so"
    fi
done
