#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Copyright (C) 2026 Madshei
set -euo pipefail
cd "$(dirname "$0")/.."
ndk="${ANDROID_HOME:?}/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
out=h3-android-probe/build/generated/probe-libs
for abi in arm64-v8a x86_64; do
    case "$abi" in
      arm64-v8a) triple=aarch64-linux-android ;;
      x86_64) triple=x86_64-linux-android ;;
    esac
    cc="$ndk/${triple}29-clang"
    mkdir -p "$out/$abi"
    "$cc" -D_GNU_SOURCE -DBX_JNI -std=c11 -O2 -Wall -Wextra -Werror -fPIC -shared \
        -Wl,--no-undefined,-z,max-page-size=16384 h3-dev/native-probe.c h3-dev/android-probe.c \
        -o "$out/$abi/libborzux_h3_probe.so"
    "$cc" -std=c11 -O2 -Wall -Wextra -Werror -fPIE -pie \
        -Wl,-z,max-page-size=16384 h3-dev/native-probe.c -o "$out/$abi/libborzux_h3_exec.so"
    "$ndk/llvm-readelf" -h -l -d "$out/$abi/libborzux_h3_exec.so"
    sha256sum "$out/$abi/"*.so
done
gradle --no-daemon -Ph3AndroidProbe :h3-android-probe:assembleDebug
apk=h3-android-probe/build/outputs/apk/debug/h3-android-probe-debug.apk
python3 - "$apk" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
    for abi in ('arm64-v8a', 'x86_64'):
        for name in ('libborzux_h3_exec.so', 'libborzux_h3_probe.so'):
            assert f'lib/{abi}/{name}' in apk.namelist(), (abi, name)
print('ANDROID_PROBE_ABI_PACKAGING_PASS')
PY
"${ANDROID_HOME}/build-tools/35.0.0/aapt" dump permissions "$apk" | tee "$RUNNER_TEMP/probe-permissions.txt"
if grep -q 'uses-permission:' "$RUNNER_TEMP/probe-permissions.txt"; then
    echo "Unexpected Android probe permission" >&2; exit 1
fi
