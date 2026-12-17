#!/usr/bin/env bash
set -euo pipefail
test "$(uname -m)" = aarch64
image="$(realpath "$1")"
work="$(mktemp -d)"
trap 'sudo rm -rf -- "$work"' EXIT
root="$work/root"
mkdir "$root"
sudo fsck.erofs --extract="$root" "$image"
sudo mkdir -p "$root/tmp"
sudo install -m 755 runtime/xml-fixture.sh "$root/tmp/bx-fixture.sh"
sudo chroot "$root" /bin/bash /tmp/bx-fixture.sh
sudo chroot "$root" /bin/bash -c 'test "$(wc -c </tmp/bx-primary.xml)" = 7188133; echo "a2044eee1217e631211b2f942ca48831f32da69c285b8810b6490e4d5e7d5e45  /tmp/bx-primary.xml" | sha256sum -c -; xmllint --version; sha256sum /usr/bin/xmllint /usr/lib64/libxml2.so.16.1.4 /usr/lib64/libc.so.6; for mode in DOM STREAM WARM; do echo "NATIVE_XML_$mode"; if [[ "$mode" = STREAM ]]; then time xmllint --stream --noout /tmp/bx-primary.xml || exit 1; else time xmllint --noout /tmp/bx-primary.xml || exit 1; fi; done'
# Inspect the exact binary used in the guest; symbol table can be stripped.
sudo readelf -n -lW -Ws "$root/usr/lib64/libxml2.so.16.1.4" > "$2"
