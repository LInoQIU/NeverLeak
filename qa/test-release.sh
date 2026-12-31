#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" app/src/main/java/app/neverleak/android/ReleaseCheck.java qa/ReleaseTest.java
java -cp "$tmp" app.neverleak.android.ReleaseTest
