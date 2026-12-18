#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
cd "$(dirname "$0")/../.."
assets=h3-android-probe/build/generated/qemu-assets/qemu
work="$(mktemp -d "$RUNNER_TEMP/debian-fixture.XXXXXXXX")"
gh api repos/madshei/borzux-system/actions/artifacts/16976005154/zip > "$work/system.zip"
echo "8f6eb5304f12e693187318abb5d4c716a298edf7d363d4142298ae85574c0b56  $work/system.zip" | sha256sum -c -
mkdir "$assets/debian"
python3 - "$work/system.zip" "$assets/debian/debian.erofs" <<'PY'
import sys,zipfile,shutil
with zipfile.ZipFile(sys.argv[1]) as z:
    assert z.namelist().count("debian.erofs")==1
    assert z.getinfo("debian.erofs").file_size==142106624
    with z.open("debian.erofs") as src,open(sys.argv[2],"xb") as dst:
        shutil.copyfileobj(src,dst)
PY
echo "935e7bbb62ecedd1e67a066923ecc9d00ee7b75c7e0c0375882b84ec98664f52  $assets/debian/debian.erofs" | sha256sum -c -
aarch64-linux-gnu-gcc -static -O2 -Wall -Wextra -Werror h3-dev/persist-init.c -o "$work/init"
bash h3-dev/qemu-android/prepare-persist-modules.sh "$work/closure"
python3 h3-dev/make-initramfs.py "$work/init" "$assets/debian/debian.cpio" "$work/closure"
(cd "$assets/debian"; sha256sum debian.erofs debian.cpio > SHA256SUMS)
