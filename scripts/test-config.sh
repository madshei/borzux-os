#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/dev/madshei/unkernel/CrashSummary.java tests/CrashSummaryTest.java app/src/main/java/dev/madshei/unkernel/ProfilePolicy.java tests/ProfilePolicyTest.java app/src/main/java/dev/madshei/unkernel/TransferPolicy.java tests/TransferPolicyTest.java app/src/main/java/dev/madshei/unkernel/BootConfig.java app/src/main/java/dev/madshei/unkernel/MemoryPolicy.java app/src/main/java/dev/madshei/unkernel/RuntimeLog.java tests/BootConfigTest.java tests/stubs/android/content/res/AssetManager.java app/src/main/java/dev/madshei/unkernel/LocalRuntimeServer.java tests/LocalRuntimeServerTest.java
java -ea -cp "$out" BootConfigTest
java -ea -cp "$out" ProfilePolicyTest
java -ea -cp "$out" dev.madshei.unkernel.TransferPolicyTest
java -ea -cp "$out" dev.madshei.unkernel.LocalRuntimeServerTest

java -ea -cp "$out" dev.madshei.unkernel.CrashSummaryTest
