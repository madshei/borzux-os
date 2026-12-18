#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
version=6.8.0-155-generic
work="$(mktemp -d "$RUNNER_TEMP/erofs-modules.XXXXXXXX")"
mkdir -p "$work/lists/partial" "$work/root"
printf '%s\n' 'deb [arch=arm64 signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] https://ports.ubuntu.com/ubuntu-ports noble-updates main' 'deb [arch=arm64 signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] https://ports.ubuntu.com/ubuntu-ports noble-security main' > "$work/sources"
opts=(-o "Dir::Etc::sourcelist=$work/sources" -o Dir::Etc::sourceparts=- -o "Dir::State::lists=$work/lists" -o APT::Architecture=arm64 -o APT::Architectures::=arm64)
apt-get "${opts[@]}" update
cd "$work"
apt-get "${opts[@]}" download "linux-modules-$version:arm64=6.8.0-155.155"
for deb in ./*.deb; do
 test "$(dpkg-deb -f "$deb" Architecture)" = arm64
 test "$(dpkg-deb -f "$deb" Version)" = 6.8.0-155.155
 sha256sum "$deb"
 dpkg-deb -x "$deb" root
done
find root -name 'config-*' -type f -exec grep -HE '^CONFIG_(EROFS_FS|EXT4_FS|VIRTIO_BLK)=' {} \;
depmod -b "$work/root" "$version"
modprobe -d "$work/root" -S "$version" --show-depends erofs > "$work/order"
modprobe -d "$work/root" -S "$version" --show-depends overlay >> "$work/order"
awk '!seen[$0]++' "$work/order" > "$work/unique"
mv "$work/unique" "$work/order"
cat "$work/order"
python3 "$GITHUB_WORKSPACE/native-dev1/h3-dev/pack-persist-modules.py" "$work/root" "$work/order" "$1"
