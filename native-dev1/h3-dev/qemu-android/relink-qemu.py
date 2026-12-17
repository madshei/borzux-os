# SPDX-License-Identifier: MIT
"""Recreate the QEMU executable from supplied objects and target archives."""
import pathlib
import shlex
import subprocess
import sys

root=pathlib.Path(__file__).resolve().parent
ndk=pathlib.Path(sys.argv[1]).resolve()
build=root/"build/qemu"
def expand(s):
    return s.replace("@BUILD_ROOT@",str(root)).replace("@NDK_BIN@",str(ndk))
# Restore response files after linking so the bundle remains relocatable.
originals={}
try:
    for path in root.rglob("*.rsp"):
        originals[path]=path.read_text()
        path.write_text(expand(originals[path]))
    args=shlex.split(expand((root/"link-command.txt").read_text()))
    if not args or pathlib.Path(args[0]).resolve().parent!=ndk:
        raise SystemExit("Unexpected linker path")
    subprocess.run(args,cwd=build,check=True)
finally:
    for path,text in originals.items(): path.write_text(text)
print("QEMU_RELINK_PASS")
