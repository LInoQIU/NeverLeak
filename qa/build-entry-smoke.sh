#!/usr/bin/env bash
# Requires an isolated, empty preview signed with the same temporary test certificate.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?SDK 35}" "${SIGN_STORE:?test keystore}" "${SIGN_PASSWORD_FILE:?test password file}"
b=$ANDROID_HOME/build-tools/35.0.0
j=$ANDROID_HOME/platforms/android-35/android.jar
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp"/{gen,app,classes,dex} build
cat > "$tmp/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="app.neverleak.android.qa">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
  <application android:label="NeverLeak Entry QA"/>
  <instrumentation android:name="app.neverleak.android.EntrySmoke" android:targetPackage="app.neverleak.android.alpha"/>
</manifest>
XML
"$b/aapt2" link -I "$j" --manifest "$tmp/AndroidManifest.xml" -o "$tmp/qa.apk"
"$b/aapt2" compile --dir app/src/main/res -o "$tmp/res.zip"
sed 's/<manifest /<manifest package="app.neverleak.android" /' app/src/main/AndroidManifest.xml > "$tmp/app.xml"
"$b/aapt2" link -I "$j" --manifest "$tmp/app.xml" --java "$tmp/gen" -o "$tmp/base.apk" "$tmp/res.zip"
compile=(java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$j:$b/core-lambda-stubs.jar")
mapfile -t sources < <(find app/src/main/java "$tmp/gen" -name '*.java')
"${compile[@]}" -d "$tmp/app" -cp app/libs/core-3.5.3.jar "${sources[@]}"
"${compile[@]}" -d "$tmp/classes" -cp "$tmp/app" qa/EntrySmoke.java
mapfile -t classes < <(find "$tmp/classes" -name '*.class')
"$b/d8" --min-api 26 --lib "$j" --classpath "$tmp/app" --output "$tmp/dex" "${classes[@]}"
(cd "$tmp/dex" && zip -q ../qa.apk classes.dex)
"$b/zipalign" -f 4 "$tmp/qa.apk" "$tmp/aligned.apk"
"$b/apksigner" sign --ks "$SIGN_STORE" --ks-pass "file:$SIGN_PASSWORD_FILE" --out build/EntrySmoke.apk "$tmp/aligned.apk"
