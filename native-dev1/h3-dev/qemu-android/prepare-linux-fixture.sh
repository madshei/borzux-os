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
dpkg-deb -x ./*.deb extracted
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
aarch64-linux-gnu-gcc -static -O2 -Wall -Wextra -Werror h3-dev/linux-init.c -o "$work/linux-init"
python3 h3-dev/make-initramfs.py "$work/linux-init" "$assets/initramfs.cpio"
sha256sum "$assets/linux.Image" "$assets/initramfs.cpio"
