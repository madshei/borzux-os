#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Development-only fixture, separate from the diskless phone package.
set -euo pipefail
cd "$(dirname "$0")/../.."
assets=h3-android-probe/build/generated/qemu-assets/qemu
test -f "$assets/linux.Image"
echo "1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa  $assets/linux.Image" | sha256sum -c -
work="$(mktemp -d "$RUNNER_TEMP/storage-fixture.XXXXXXXX")"
aarch64-linux-gnu-gcc -static -O2 -Wall -Wextra -Werror h3-dev/storage-init.c -o "$work/init"
python3 h3-dev/make-initramfs.py "$work/init" "$work/storage.cpio"
aarch64-linux-gnu-gcc -DREAD_FIXTURE -static -O2 -Wall -Wextra -Werror h3-dev/storage-init.c -o "$work/read-init"
python3 h3-dev/make-initramfs.py "$work/read-init" "$work/read.cpio"
truncate -s 64M "$work/storage.raw"
mkfs.ext4 -q -F "$work/storage.raw"
e2fsck -fn "$work/storage.raw"
mkdir -p "$assets/storage"
install -m 644 "$work/storage.cpio" "$assets/storage/initramfs.cpio"
install -m 644 "$work/read.cpio" "$assets/storage/read.cpio"
install -m 644 "$work/storage.raw" "$assets/storage/guest-data.raw"
(cd "$assets/storage"; sha256sum initramfs.cpio guest-data.raw read.cpio > SHA256SUMS)
echo H3_ANDROID_STORAGE_FIXTURE_PREPARED
