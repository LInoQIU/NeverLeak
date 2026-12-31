#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
JAR="$PWD/app/libs/core-3.5.3.jar"
BUILD=$(mktemp -d)
trap 'rm -rf "$BUILD"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$JAR" -d "$BUILD" app/src/main/java/app/neverleak/android/QrFrames.java qa/FrameTest.java
java -cp "$JAR:$BUILD" app.neverleak.android.FrameTest
