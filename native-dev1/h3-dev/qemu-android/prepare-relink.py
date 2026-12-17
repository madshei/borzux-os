# SPDX-License-Identifier: MIT
"""Retain and verify the actual QEMU relink inputs without a signing key."""
import pathlib
import importlib.util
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
# Meson can put every linker argument, including -o, into a Ninja rspfile.
# Validate the actual compiler invocation without resolving its ABI wrapper.
script = pathlib.Path(__file__).with_name("relink-qemu.py")
spec = importlib.util.spec_from_file_location("relink_qemu", script)
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)
commands = subprocess.check_output(["ninja", "-t", "commands", "qemu-system-aarch64"], cwd=build, text=True).splitlines()
candidates = []
for command in commands:
    try:
        module.validate(command, build, ndk, abi)
    except ValueError:
        continue
    candidates.append(command)
if len(candidates) != 1:
    raise SystemExit("Expected one QEMU link invocation; found " + str(len(candidates)))
command = candidates[0]
print("QEMU_LINK_COMMAND_VALIDATED", "response-file" if "@" in command else "direct")
# Response files may contain absolute build paths as well.
for path in dest.rglob("*.rsp"):
    text = path.read_text()
    path.write_text(text.replace(str(original), "@BUILD_ROOT@").replace(str(ndk), "@NDK_BIN@"))
command = command.replace(str(original), "@BUILD_ROOT@").replace(str(ndk), "@NDK_BIN@")
(dest/"link-command.txt").write_text(command+"\n")
shutil.copy2(script, dest/"relink-qemu.py")
subprocess.run([sys.executable,str(dest/"relink-qemu.py"),str(ndk),abi],check=True)
subprocess.run([sys.executable,str(pathlib.Path(__file__).with_name("verify-elf.py")),str(ndk/"llvm-readelf"),str(dest/"build/qemu/qemu-system-aarch64"),abi],check=True)
# Do not include an unnecessary second executable in the source artifact.
(dest/"build/qemu/qemu-system-aarch64").unlink()
print("QEMU_RELINK_INPUTS_PASS")
