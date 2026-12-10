#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/dev/madshei/unkernel/BootConfig.java tests/BootConfigTest.java
java -cp "$out" BootConfigTest
