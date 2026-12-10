#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/dev/madshei/unkernel/BootConfig.java tests/BootConfigTest.java tests/stubs/android/content/res/AssetManager.java app/src/main/java/dev/madshei/unkernel/LocalRuntimeServer.java tests/LocalRuntimeServerTest.java
java -ea -cp "$out" BootConfigTest
java -ea -cp "$out" dev.madshei.unkernel.LocalRuntimeServerTest
