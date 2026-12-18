#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
cd "$(dirname "$0")/../.."
distro="$1"
case "$distro" in
 alpine) id=16988730759;;
 kali) id=16994517688;;
 ubuntu) id=16994517827;;
 archlinux) id=17006785170;;
 fedora) id=17038624766;;
 void) id=17054585606;;
 *) exit 2;;
esac
assets=h3-android-probe/build/generated/qemu-assets/qemu/debian
work="$(mktemp -d "$RUNNER_TEMP/multi-fixture.XXXXXXXX")"
gh api "repos/madshei/borzux-system/actions/artifacts/$id/zip" > "$work/system.zip"
mkdir "$assets"
python3 - "$distro" "$work/system.zip" "$assets/debian.erofs" <<'PY'
import sys,zipfile,shutil,hashlib
sys.path.insert(0,"runtime")
from assets import QUALIFIED
distro,archive,target=sys.argv[1:]
with open(archive,"rb") as f: assert hashlib.file_digest(f,"sha256").hexdigest()==QUALIFIED[distro]
with zipfile.ZipFile(archive) as z:
    name=distro+".erofs"
    assert z.namelist().count(name)==1
    size=z.getinfo(name).file_size
    assert 0<size<=1500*1024*1024 and size%512==0
    with z.open(name) as src,open(target,"xb") as dst:
        shutil.copyfileobj(src,dst)
with open(target,"rb") as f:
    f.seek(1024)
    assert f.read(4)==bytes.fromhex("e2e1f5e0")
PY
size="$(stat -c %s "$assets/debian.erofs")"
flags=()
if [[ "$distro" == fedora ]]; then flags+=(-DFEDORA_DIAGNOSTIC); fi
aarch64-linux-gnu-gcc -static -O2 -Wall -Wextra -Werror "-DBASE_BYTES=${size}ULL" "${flags[@]}" h3-dev/multi-init.c -o "$work/init"
bash h3-dev/qemu-android/prepare-persist-modules.sh "$work/closure"
python3 h3-dev/make-initramfs.py "$work/init" "$assets/debian.cpio" "$work/closure"
printf '%s\n' "$distro" > "$assets/DISTRO"
(cd "$assets"; sha256sum debian.erofs debian.cpio > SHA256SUMS)
