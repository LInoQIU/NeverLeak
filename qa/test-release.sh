#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" app/src/main/java/cn/xiaoyu/ledger/ReleaseCheck.java qa/ReleaseTest.java
java -cp "$tmp" cn.xiaoyu.ledger.ReleaseTest
