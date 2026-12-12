#!/bin/sh
# Build libwheeltag.so (Chromaprint + TagLib + JNI) for each ABI and copy it
# into app/src/main/jniLibs/<abi>/.
#
#   android-native/build_wheeltag.sh [ABI...]     default: arm64-v8a x86_64
#
# SPDX-License-Identifier: GPL-2.0-or-later
set -eu

ROOT=$(cd "$(dirname "$0")/.." && pwd)
NDK=${ANDROID_NDK_HOME:-$HOME/Android/Sdk/ndk/29.0.14206865}
API=${SB_ANDROID_API:-28}
CMAKE=${CMAKE:-cmake}
JNILIBS=$ROOT/app/src/main/jniLibs
[ -f "$NDK/build/cmake/android.toolchain.cmake" ] || { echo "NDK not found at $NDK" >&2; exit 1; }
[ $# -gt 0 ] || set -- arm64-v8a x86_64
ABIS="$*"

for ABI in $ABIS; do
    OUT=$ROOT/build-android/$ABI/wheeltag
    DEPS=$ROOT/build-android/$ABI/wheeltag-deps
    set -- -G Ninja -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$ABI" -DANDROID_PLATFORM="android-$API" -DANDROID_STL=c++_static \
        -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DCMAKE_POSITION_INDEPENDENT_CODE=ON
    # Chromaprint with its bundled KissFFT (no FFTW / FFmpeg). The NDK toolchain
    # re-roots find_path() into the sysroot, so allow host paths for includes.
    "$CMAKE" -S "$ROOT/third_party/chromaprint" -B "$DEPS/chromaprint" "$@" \
        -DFFT_LIB=kissfft -DBUILD_TOOLS=OFF -DBUILD_TESTS=OFF \
        -DKISSFFT_ROOT="$ROOT/third_party/chromaprint/src/3rdparty/kissfft" \
        -DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=BOTH
    "$CMAKE" --build "$DEPS/chromaprint" --target chromaprint
    # TagLib without zlib (compressed ID3v2 frames are rare) and without bindings.
    "$CMAKE" -S "$ROOT/third_party/taglib" -B "$DEPS/taglib" "$@" \
        -DWITH_ZLIB=OFF -DBUILD_BINDINGS=OFF -DBUILD_TESTING=OFF -DBUILD_EXAMPLES=OFF
    "$CMAKE" --build "$DEPS/taglib" --target tag
    "$CMAKE" -S "$ROOT/android-native/wheeltag" -B "$OUT" "$@"
    "$CMAKE" --build "$OUT" --target wheeltag
    mkdir -p "$JNILIBS/$ABI"
    cp "$OUT/libwheeltag.so" "$JNILIBS/$ABI/"
    echo "built $JNILIBS/$ABI/libwheeltag.so"
done
