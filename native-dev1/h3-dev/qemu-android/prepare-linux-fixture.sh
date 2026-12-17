#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# CI-only Ubuntu ARM64 Linux boot fixture from signed apt metadata.
set -euo pipefail
cd "$(dirname "$0")/../.."
work="$(mktemp -d "$RUNNER_TEMP/arm64-linux.XXXXXXXX")"
mkdir -p "$work/lists/partial" "$work/packages"
cat > "$work/arm64.list" <<EOF
deb [arch=arm64 signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] https://ports.ubuntu.com/ubuntu-ports noble main
deb [arch=arm64 signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] https://ports.ubuntu.com/ubuntu-ports noble-updates main
deb [arch=arm64 signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] https://ports.ubuntu.com/ubuntu-ports noble-security main
EOF
opts=(-o "Dir::Etc::sourcelist=$work/arm64.list" -o Dir::Etc::sourceparts=- -o "Dir::State::lists=$work/lists" -o APT::Architecture=arm64 -o APT::Architectures::=arm64)
apt-get "${opts[@]}" update
pkg="$(apt-cache "${opts[@]}" depends linux-image-generic:arm64 | awk '/Depends: linux-image-[0-9].*-generic/ {print $2; exit}')"
test -n "$pkg"
cd "$work/packages"
apt-get "${opts[@]}" download "$pkg"
test "$(find . -maxdepth 1 -name '*.deb' | wc -l)" -eq 1
for deb in ./*.deb; do
    test "$(dpkg-deb -f "$deb" Architecture)" = arm64
    dpkg-deb -f "$deb" Package Version Architecture
    sha256sum "$deb"
    if [[ -n "${BX_SOURCE_REVIEW_DIR:-}" ]]; then
        mkdir -p "$BX_SOURCE_REVIEW_DIR/guest" "$BX_SOURCE_REVIEW_DIR/provenance"
        dpkg-deb -f "$deb" > "$BX_SOURCE_REVIEW_DIR/provenance/guest-kernel-control.txt"
        sha256sum "$deb" > "$BX_SOURCE_REVIEW_DIR/provenance/guest-kernel-deb-sha256.txt"
        cp "$work/arm64.list" "$BX_SOURCE_REVIEW_DIR/provenance/guest-apt-sources.list"
    fi
    dpkg-deb -x "$deb" extracted
done
kernel="$(find extracted/boot -name 'vmlinuz-*' -type f -print -quit)"
test -n "$kernel"
cd "$GITHUB_WORKSPACE/native-dev1"
assets=h3-android-probe/build/generated/qemu-assets/qemu
mkdir -p "$assets"
if gzip -t "$work/packages/$kernel" 2>/dev/null; then
    gzip -dc "$work/packages/$kernel" > "$assets/linux.Image"
else
    cp "$work/packages/$kernel" "$assets/linux.Image"
fi
python3 - "$assets/linux.Image" <<'PY'
import pathlib, sys
p = pathlib.Path(sys.argv[1])
with p.open("rb") as f:
    header = f.read(64)
if len(header) != 64 or header[56:60] != b"ARM\x64":
    raise SystemExit("Expected uncompressed ARM64 Linux Image magic")
if not 64 < p.stat().st_size <= 96 * 1024 * 1024:
    raise SystemExit("Unexpected ARM64 Image size")
print("ARM64_LINUX_IMAGE_PASS", p.stat().st_size)
PY
aarch64-linux-gnu-gcc -O2 -Wall -Wextra -Werror -c h3-dev/linux-init.c -o "$work/linux-init.o"
aarch64-linux-gnu-gcc -static "$work/linux-init.o" -Wl,-Map,"$work/linux-init.map" -o "$work/linux-init"
if [[ -n "${BX_SOURCE_REVIEW_DIR:-}" ]]; then
    cp "$work/linux-init.o" "$BX_SOURCE_REVIEW_DIR/guest/"
    cp "$work/linux-init.map" "$BX_SOURCE_REVIEW_DIR/provenance/"
    aarch64-linux-gnu-gcc --version > "$BX_SOURCE_REVIEW_DIR/provenance/guest-compiler.txt"
    for package in libc6-dev-arm64-cross libc6-arm64-cross "libgcc-$(aarch64-linux-gnu-gcc -dumpversion | cut -d. -f1)-dev-arm64-cross"; do
        dpkg-query -W -f='${Package}\t${Version}\t${source:Package}\t${source:Version}\n' "$package"
    done > "$BX_SOURCE_REVIEW_DIR/provenance/guest-runtime-packages.tsv"
fi
python3 h3-dev/make-initramfs.py "$work/linux-init" "$assets/initramfs.cpio"
sha256sum "$assets/linux.Image" "$assets/initramfs.cpio"
