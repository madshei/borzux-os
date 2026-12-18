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
    deadline=960
fi
timeout "${deadline}s" adb shell am instrument -w -r "${extra[@]}" dev.borzux.h3probe/.ProbeInstrumentation | tee "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: device_thermal_battery=PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -Eq '^INSTRUMENTATION_RESULT: environment_start_thermal_status=(NONE|LIGHT|MODERATE|SEVERE|CRITICAL|EMERGENCY|SHUTDOWN|UNKNOWN|UNAVAILABLE)$' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -Eq '^INSTRUMENTATION_RESULT: environment_end_battery_capacity_pct=(UNAVAILABLE|[0-9]+)$' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: native_abi=x86_64' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: storage_namespace=PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: storage_lease=PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: native_jni=PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: packaged_process=PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: engine_api_version=1' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: native_adapter=PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: capability_api_version=1' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: native_capability=trusted-fixture-eligible' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_RESULT: result=BORZUX_H3_ANDROID_NATIVE_PASS' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -Eq '^INSTRUMENTATION_RESULT: rw_to_rx=(PASS|UNAVAILABLE errno_or_error=[1-9][0-9]*)' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -Eq '^INSTRUMENTATION_RESULT: split_wx=(PASS|UNAVAILABLE errno_or_error=[1-9][0-9]*)' "$RUNNER_TEMP/h3-android-instrumentation.txt"
grep -q '^INSTRUMENTATION_CODE: -1' "$RUNNER_TEMP/h3-android-instrumentation.txt"
if [[ "${BX_PROBE_QEMU:-0}" == 1 ]]; then
    report="$RUNNER_TEMP/h3-android-instrumentation.txt"
    tr -d '\r' < "$report" > "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: qemu_linux=BORZUX_H3_ANDROID_QEMU_LINUX_PASS' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: qemu_guest_marker=BORZUX_H3_LINUX_OK' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: split_wx=PASS' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_CODE: -1' "$report.normalized"
    grep -Eq '^INSTRUMENTATION_RESULT: qemu_boot_elapsed_ms=[0-9]+$' "$report.normalized"
    while IFS= read -r entry; do
        [[ "$entry" =~ ^(qemu|kernel|initrd)_sha256=[a-f0-9]{64}$ ]]
        grep -Fx "INSTRUMENTATION_RESULT: $entry" "$report.normalized"
    done < "$RUNNER_TEMP/qemu-package-sha256.txt"
    grep -Fx 'INSTRUMENTATION_RESULT: qemu_adapter=PASS' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: engine_exclusion=PASS' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: qemu_capability=trusted-fixture-eligible' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: qmp_shutdown=guest-shutdown' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: qemu_storage_lifecycle=PASS' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: qemu_ext4=PASS' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: qemu_ext4_persistence=PASS' "$report.normalized"
    grep -Fx 'INSTRUMENTATION_RESULT: qemu_storage_isolation=PASS' "$report.normalized"
    grep -Fx "INSTRUMENTATION_RESULT: qemu_${BX_DISTRO:-debian}_persistence=PASS" "$report.normalized"
    echo "H3_ANDROID_${BX_DISTRO^^}_PERSISTENCE_PASS"
    echo H3_ANDROID_STORAGE_ISOLATION_PASS
    echo H3_ANDROID_EXT4_PERSISTENCE_PASS
    echo H3_ANDROID_EXT4_BOOT_PASS
    echo H3_ANDROID_QMP_SHUTDOWN_PASS
    echo H3_ANDROID_CAPABILITY_DETECTION_PASS
    echo H3_ANDROID_ADAPTER_INTEGRATION_PASS
    echo ANDROID_QEMU_STAGE4_PASS
fi
