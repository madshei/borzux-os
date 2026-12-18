#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Build-only, no publication or installation.
set -euo pipefail
cd "$(dirname "$0")/../.."
test -n "${RUNNER_TEMP:?}"
test -n "${GITHUB_WORKSPACE:?}"
qemu="${1:?Pass qualified ARM64 QEMU executable}"
test -f "$qemu"
ndk="${ANDROID_HOME:?}/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
python3 h3-dev/qemu-android/verify-elf.py "$ndk/llvm-readelf" "$qemu" arm64-v8a
libs=h3-android-probe/build/generated/probe-libs
mkdir -p "$libs/arm64-v8a"
install -m 755 "$qemu" "$libs/arm64-v8a/libborzux_h3_qemu.so"
# Refuse mixed or stale QEMU inputs rather than deleting anything.
test ! -e "$libs/x86_64/libborzux_h3_qemu.so"
bash h3-dev/qemu-android/prepare-linux-fixture.sh
bash h3-dev/qemu-android/prepare-storage-fixture.sh
bash h3-dev/qemu-android/prepare-debian-fixture.sh
bash h3-dev/build-android-probe.sh
apk=h3-android-probe/build/outputs/apk/debug/h3-android-probe-debug.apk
python3 h3-dev/qemu-android/verify-probe-package.py "$apk" "$qemu" \
    h3-android-probe/build/generated/qemu-assets/qemu "$RUNNER_TEMP/qemu-arm64-sha256.txt" arm64-v8a
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify "$apk"
"$ANDROID_HOME/build-tools/35.0.0/aapt" dump badging "$apk" | grep -E "^package: name='dev\.borzux\.h3probe' "
sha256sum "$apk"
echo ARM64_DEVICE_PROBE_PACKAGE_PASS
