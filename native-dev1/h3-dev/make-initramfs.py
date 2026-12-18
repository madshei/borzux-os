# SPDX-License-Identifier: MIT
# Copyright (C) 2026 Madshei
"""Build a minimal newc archive without root, preserving no host metadata."""
import pathlib
import stat
import sys

out = bytearray()
def pad():
    out.extend(b"\0" * (-len(out) % 4))
def add(name, mode, data=b"", rmajor=0, rminor=0):
    name = name.encode("ascii") + b"\0"
    fields = [0, mode, 0, 0, 2 if stat.S_ISDIR(mode) else 1, 0,
              len(data), 0, 0, rmajor, rminor, len(name), 0]
    out.extend(b"070701" + "".join(f"{n:08x}" for n in fields).encode())
    out.extend(name)
    pad()
    out.extend(data)
    pad()
for directory in ("dev", "sys"):
    add(directory, stat.S_IFDIR | 0o755)
add("dev/console", stat.S_IFCHR | 0o600, rmajor=5, rminor=1)
add("init", stat.S_IFREG | 0o755, pathlib.Path(sys.argv[1]).read_bytes())
if len(sys.argv)==4:
    add("modules", stat.S_IFDIR | 0o700)
    for module in sorted(pathlib.Path(sys.argv[3]).glob("*.ko")):
        add("modules/"+module.name, stat.S_IFREG | 0o400, module.read_bytes())
add("TRAILER!!!", 0)
pathlib.Path(sys.argv[2]).write_bytes(out)
