#!/usr/bin/env bash
# Offline Linux build using an installed Android SDK and the four bundled Rust libraries.
set -euo pipefail
cd "$(dirname "$0")"
ROOT="$PWD"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
B="${BUILD_TOOLS_PATH:-$SDK/build-tools/35.0.0}"
J="${ANDROID_JAR:-$SDK/platforms/android-35/android.jar}"
test -x "$B/aapt2" && test -f "$J" || { echo 'Install SDK 35 and Build Tools 35.0.0 and set ANDROID_HOME' >&2; exit 1; }
M="$ROOT/app/src/main"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP"/{classes,gen,dex,lib} "$ROOT/build"
cd "$TMP"
"$B/aapt2" compile --dir "$M/res" -o res.zip
sed 's/<manifest /<manifest package="app.neverleak.android" /' "$M/AndroidManifest.xml" > AndroidManifest.xml
variant=NeverLeak
link_opts=()
if [[ "${PREVIEW:-}" == 1 ]]; then
    variant=NeverLeak-preview
    link_opts+=(--rename-manifest-package app.neverleak.android.alpha)
    sed -i 's/android:label="NeverLeak"/android:label="NeverLeak 体验"/' AndroidManifest.xml
fi
"$B/aapt2" link "${link_opts[@]}" -I "$J" --manifest AndroidManifest.xml --java gen -o base.apk res.zip
mapfile -d '' java_files < <(find "$M/java" gen -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath "$J:$B/core-lambda-stubs.jar" -classpath "$ROOT/app/libs/core-3.5.3.jar:$ROOT/app/libs/zip4j-2.12.0.jar" -d classes "${java_files[@]}"
mapfile -d '' class_files < <(find classes -name '*.class' -print0)
"$B/d8" --lib "$J" --min-api 26 --output dex "$ROOT/app/libs/core-3.5.3.jar" "$ROOT/app/libs/zip4j-2.12.0.jar" "${class_files[@]}"
(cd dex && zip -q ../base.apk classes.dex)
for abi in armeabi-v7a arm64-v8a x86 x86_64; do
    mkdir -p "lib/$abi"
    cp "$M/jniLibs/$abi/libtide.so" "lib/$abi/"
done
zip -q -r base.apk lib
"$B/zipalign" -f -P 16 4 base.apk "$ROOT/build/${variant}-unsigned.apk"
cd "$ROOT"
if [[ -n "${SIGN_STORE:-}" ]]; then
    opts=(--ks "$SIGN_STORE")
    if [[ -n "${SIGN_PASSWORD_FILE:-}" ]]; then opts+=(--ks-pass "file:$SIGN_PASSWORD_FILE"); fi
    if [[ -n "${SIGN_ALIAS:-}" ]]; then opts+=(--ks-key-alias "$SIGN_ALIAS"); fi
    "$B/apksigner" sign "${opts[@]}" --out build/${variant}.apk build/${variant}-unsigned.apk
    "$B/apksigner" verify --verbose --print-certs build/${variant}.apk
else
    echo "Unsigned APK at build/${variant}-unsigned.apk"
fi
