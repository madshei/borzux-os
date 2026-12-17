#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Explicitly selected, ordinary ARM64 Android device only. Never uninstall.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
apk="${1:?Pass isolated probe APK}"
manifest="${2:?Pass trusted fixture SHA-256 manifest}"
report="${3:?Pass a new report output path}"
test ! -e "$report"
test -n "${ANDROID_SERIAL:?Select the test device explicitly with ANDROID_SERIAL}"
adb=(adb -s "$ANDROID_SERIAL")
prop() { "${adb[@]}" shell getprop "$1" | tr -d '\r'; }
test "$("${adb[@]}" get-state)" = device
test "$(prop ro.product.cpu.abi)" = arm64-v8a
sdk="$(prop ro.build.version.sdk)"
[[ "$sdk" =~ ^[0-9]+$ && "$sdk" -ge 29 ]]
test "$(prop ro.kernel.qemu)" != 1
test "$(prop ro.boot.qemu)" != 1
test "$(prop ro.build.type)" = user
test "$("${adb[@]}" shell getenforce | tr -d '\r')" = Enforcing
python3 "$here/verify-device-report.py" package "$apk" "$manifest"
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
"$tools/apksigner" verify "$apk"
"$tools/aapt" dump badging "$apk" | grep -E "^package: name='dev\.borzux\.h3probe' "
# Never replace a previously installed package, even a probe.
if "${adb[@]}" shell pm path dev.borzux.h3probe | grep -q '^package:'; then
    echo "Probe already installed; stop rather than replace it" >&2
    exit 1
fi
echo "Device preflight: ARM64 API $sdk, user build, SELinux Enforcing, no reported emulator flags"
"${adb[@]}" install -t "$apk"
# Only this isolated app may be force-stopped if the bounded test fails.
if ! timeout 180s "${adb[@]}" shell am instrument -w -r -e qemu_boot true \
    dev.borzux.h3probe/.ProbeInstrumentation | tee "$report"; then
    "${adb[@]}" shell am force-stop dev.borzux.h3probe || true
    exit 1
fi
python3 "$here/verify-device-report.py" report "$apk" "$manifest" "$report"
echo ARM64_DEVICE_EXECUTION_TEST_PASS
