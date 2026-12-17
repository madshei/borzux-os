# SPDX-License-Identifier: MIT
"""Relink from the supplied objects; validate the real compiler invocation."""
import pathlib
import shlex
import subprocess
import sys

DRIVERS = {"aarch64-linux-android29-clang", "aarch64-linux-android29-clang++",
           "x86_64-linux-android29-clang", "x86_64-linux-android29-clang++"}

def validate(command, build, ndk, abi=None):
    args = shlex.split(command)
    if not args:
        raise ValueError("Empty link command")
    driver = pathlib.Path(args[0])
    if not driver.is_absolute() or driver.parent.resolve() != ndk.resolve() or driver.name not in DRIVERS:
        raise ValueError("Unexpected NDK compiler driver: " + driver.name)
    if abi:
        prefix = {"arm64-v8a": "aarch64-", "x86_64": "x86_64-"}[abi]
        if not driver.name.startswith(prefix):
            raise ValueError("Wrong link ABI")
    expanded = []
    for arg in args[1:]:
        if arg.startswith("@"):
            response = (build / arg[1:]).resolve()
            if not response.is_relative_to(build.resolve()) or response.suffix != ".rsp" or not response.is_file():
                raise ValueError("Unexpected or missing response file")
            contents = shlex.split(response.read_text())
            if any(x.startswith("@") for x in contents):
                raise ValueError("Nested linker response file")
            expanded.extend(contents)
        else:
            expanded.append(arg)
    outputs = [expanded[i+1] for i,x in enumerate(expanded[:-1]) if x == "-o"]
    if len(outputs) != 1 or (build / outputs[0]).resolve() != (build / "qemu-system-aarch64").resolve():
        raise ValueError("Unexpected final QEMU link output")
    if any(x in (";", "&&", "||", "|", ">", "<") for x in expanded):
        raise ValueError("Unexpected shell operator")
    return args

def main():
    root = pathlib.Path(__file__).resolve().parent
    ndk = pathlib.Path(sys.argv[1]).resolve()
    abi = sys.argv[2] if len(sys.argv)>2 else None
    build = root/"build/qemu"
    def expand(s):
        return s.replace("@BUILD_ROOT@",str(root)).replace("@NDK_BIN@",str(ndk))
    originals={}
    try:
        for path in root.rglob("*.rsp"):
            originals[path]=path.read_text()
            path.write_text(expand(originals[path]))
        args=validate(expand((root/"link-command.txt").read_text()),build,ndk,abi)
        subprocess.run(args,cwd=build,check=True)
    finally:
        for path,text in originals.items(): path.write_text(text)
    print("QEMU_RELINK_PASS")

if __name__ == "__main__":
    main()
