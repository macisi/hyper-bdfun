#!/usr/bin/env bash
set -euo pipefail

repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Set ANDROID_HOME to the Android SDK directory}"
ndk="$sdk/ndk/27.1.12297006"
cmake="$sdk/cmake/3.22.1/bin"
output="${1:-$repo/infra/playback/src/main/jniLibs/arm64-v8a/libflacJNI.so}"
media_revision=c2ad13e8f34b72c4b4bf63bfa0af811e0f129e14
media_jni="https://raw.githubusercontent.com/androidx/media/$media_revision/libraries/decoder_flac/src/main/jni"
flac_version=1.5.0
flac_sha256=f2c1c76592a82ffff8413ba3c4a1299b6c7ab06c734dee03fd88630485c2b920
scratch="$(mktemp -d)"
trap 'rm -rf "$scratch"' EXIT

download_flac_jni_file() {
    curl --fail --location --silent --show-error --retry 3 --output "$2" "$1"
}

mkdir -p "$scratch/include"
for source in flac_jni.cc flac_parser.cc include/data_source.h include/flac_parser.h; do
    download_flac_jni_file "$media_jni/$source" "$scratch/$source"
done
archive="$scratch/flac.tar.xz"
download_flac_jni_file "https://github.com/xiph/flac/releases/download/$flac_version/flac-$flac_version.tar.xz" "$archive"
printf '%s  %s\n' "$flac_sha256" "$archive" | shasum -a 256 --check
tar -xf "$archive" -C "$scratch"
mv "$scratch/flac-$flac_version" "$scratch/libflac"

cat > "$scratch/CMakeLists.txt" <<'CMAKE'
cmake_minimum_required(VERSION 3.22.1)
project(Media3Flac C CXX)
set(CMAKE_CXX_STANDARD 11)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
add_compile_options(-ffunction-sections -fdata-sections -fvisibility=hidden
    "-ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=.")
add_subdirectory(libflac EXCLUDE_FROM_ALL)
add_library(flacJNI SHARED flac_jni.cc flac_parser.cc)
target_link_libraries(flacJNI PRIVATE FLAC log)
target_link_options(flacJNI PRIVATE
    -Wl,-z,max-page-size=16384 -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,--strip-all)
CMAKE

"$cmake/cmake" -S "$scratch" -B "$scratch/build" -G Ninja \
    -DCMAKE_MAKE_PROGRAM="$cmake/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DCMAKE_BUILD_TYPE=MinSizeRel -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-35 \
    -DANDROID_STL=c++_static -DBUILD_SHARED_LIBS=OFF -DBUILD_CXXLIBS=OFF \
    -DBUILD_PROGRAMS=OFF -DBUILD_EXAMPLES=OFF -DBUILD_TESTING=OFF -DBUILD_DOCS=OFF \
    -DINSTALL_MANPAGES=OFF -DWITH_OGG=OFF -DENABLE_MULTITHREADING=OFF
"$cmake/cmake" --build "$scratch/build" --target flacJNI
python3 - "$repo" "$scratch/build/libflacJNI.so" <<'PY'
import pathlib
import runpy
import struct
import sys

repo, binary = map(pathlib.Path, sys.argv[1:])
checker = runpy.run_path(str(repo / "tools/check-16kb-alignment.py"))
elf = binary.read_bytes()
assert elf[4:6] == b"\x02\x01" and struct.unpack_from("<H", elf, 18)[0] == 183, "Expected AArch64 ELF"
alignments = checker["_elf_load_alignments"](elf, str(binary))
assert all(alignment == 16384 for alignment in alignments), alignments
print(f"libflacJNI.so: {len(elf)} bytes; PT_LOAD alignments: {alignments}")
PY
mkdir -p "$(dirname "$output")"
install -m 644 "$scratch/build/libflacJNI.so" "$output"
