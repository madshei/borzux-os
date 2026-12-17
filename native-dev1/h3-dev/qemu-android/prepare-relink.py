# SPDX-License-Identifier: MIT
"""Retain and verify the actual QEMU relink inputs without a signing key."""
import pathlib
import shlex
import shutil
import subprocess
import sys

original, review, ndk = (pathlib.Path(x).resolve() for x in sys.argv[1:4])
abi = sys.argv[4]
build = original / "build/qemu"
dest = review / "relink"
suffixes = {".o", ".a", ".rsp", ".ld", ".lds", ".syms", ".map", ".ver"}
for path in build.rglob("*"):
    if path.is_file() and path.suffix in suffixes:
        out = dest / path.relative_to(original)
        out.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(path, out)
for path in (original/"prefix/lib").rglob("*.a"):
    if path.is_file():
        out = dest / path.relative_to(original)
        out.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(path, out)
command = subprocess.check_output(["ninja", "-t", "commands", "qemu-system-aarch64"], cwd=build, text=True).splitlines()[-1]
args = shlex.split(command)
if not args or pathlib.Path(args[0]).resolve().parent != ndk or "-o" not in args or args[args.index("-o")+1] != "qemu-system-aarch64":
    raise SystemExit("Unexpected final QEMU link command")
# Response files may contain absolute build paths as well.
for path in dest.rglob("*.rsp"):
    text = path.read_text()
    path.write_text(text.replace(str(original), "@BUILD_ROOT@").replace(str(ndk), "@NDK_BIN@"))
command = command.replace(str(original), "@BUILD_ROOT@").replace(str(ndk), "@NDK_BIN@")
(dest/"link-command.txt").write_text(command+"\n")
script = pathlib.Path(__file__).with_name("relink-qemu.py")
shutil.copy2(script, dest/"relink-qemu.py")
subprocess.run([sys.executable,str(dest/"relink-qemu.py"),str(ndk)],check=True)
subprocess.run([sys.executable,str(pathlib.Path(__file__).with_name("verify-elf.py")),str(ndk/"llvm-readelf"),str(dest/"build/qemu/qemu-system-aarch64"),abi],check=True)
# Do not include an unnecessary second executable in the source artifact.
(dest/"build/qemu/qemu-system-aarch64").unlink()
print("QEMU_RELINK_INPUTS_PASS")
