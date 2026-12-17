#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Copyright (C) 2026 Madshei
set -euo pipefail
cd "$(dirname "$0")/.."
apk=h3-android-probe/build/outputs/apk/debug/h3-android-probe-debug.apk
test -f "$apk"
adb install -r -t "$apk"
# Require an ordinary x86_64 Android emulator in CI; ARM64 phone is a separate gate.
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
adb shell getprop ro.build.version.sdk
extra=()
deadline=60
if [[ "${BX_PROBE_QEMU:-0}" == 1 ]]; then
    extra=(-e qemu_boot true)
    deadline=180
fi
timeout "${deadline}s" adb shell am instrument -w -r "${extra[@]}" dev.borzux.h3probe/.ProbeInstrumentation | tee "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: native_abi=x86_64' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: native_jni=PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: packaged_process=PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: result=BORZUX_H3_ANDROID_NATIVE_PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -Eq '^INSTRUMENTATION_RESULT: rw_to_rx=(PASS|UNAVAILABLE errno_or_error=[1-9][0-9]*)' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -Eq '^INSTRUMENTATION_RESULT: split_wx=(PASS|UNAVAILABLE errno_or_error=[1-9][0-9]*)' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_CODE: -1' "$RUNNER_TEMP/h3-android-instrumentation.txt"
if [[ "${BX_PROBE_QEMU:-0}" == 1 ]]; then
    grep -q '^INSTRUMENTATION_RESULT: qemu_linux=BORZUX_H3_ANDROID_QEMU_LINUX_PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
fi
