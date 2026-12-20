#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?Point ANDROID_NDK_HOME at Android NDK r27c or newer}"
TOOL="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/${NDK_HOST:-linux-x86_64}/bin"
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
build_one() {
    local abi=$1 target=$2 cc=$3
    local var="CARGO_TARGET_${target^^}_LINKER"
    export "${var//-/_}=$TOOL/${cc}26-clang"
    cargo build --release --locked --manifest-path engine/Cargo.toml --target "$target"
    mkdir -p "app/src/main/jniLibs/$abi"
    cp "engine/target/$target/release/libtide.so" "app/src/main/jniLibs/$abi/"
}
build_one x86 i686-linux-android i686-linux-android
build_one arm64-v8a aarch64-linux-android aarch64-linux-android
build_one armeabi-v7a armv7-linux-androideabi armv7a-linux-androideabi
build_one x86_64 x86_64-linux-android x86_64-linux-android
