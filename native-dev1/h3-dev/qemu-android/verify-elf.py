# SPDX-License-Identifier: MIT
# Copyright (C) 2026 Madshei
"""Validate a packaged Android PIE; no host library fallback or executable stack."""
import pathlib
import re
import struct
import subprocess
import sys

ALLOWED = {"libc.so", "libm.so", "libdl.so", "liblog.so", "libz.so"}
MACHINES = {"arm64-v8a": 183, "x86_64": 62}

def require(condition, message):
    if not condition:
        raise ValueError(message)

def verify_headers(data, abi):
    require(len(data) >= 64 and data[:7] == b"\x7fELF\x02\x01\x01", "Expected ELF64 little-endian v1")
    kind, machine, version, entry, phoff, _, _, ehsize, phsize, phnum, *_ = struct.unpack_from("<HHIQQQIHHHHHH", data, 16)
    require(kind == 3 and machine == MACHINES[abi] and version == 1, "Wrong ELF type or ABI")
    require(ehsize == 64 and phsize == 56 and 0 < phnum <= 1024 and phoff >= 64 and phoff + phsize * phnum <= len(data), "Invalid program headers")
    loads, interpreters, stacks, relros = [], [], [], []
    for i in range(phnum):
        typ, flags, offset, vaddr, _, filesz, memsz, align = struct.unpack_from("<IIQQQQQQ", data, phoff + i * phsize)
        require(offset <= len(data) and filesz <= len(data) - offset, "Invalid segment bounds")
        if typ == 1: # PT_LOAD
            require(filesz <= memsz and not (flags & 2 and flags & 1), "Writable executable or invalid LOAD")
            require(align >= 16384 and align & (align - 1) == 0 and offset % align == vaddr % align, "LOAD is not 16 KiB compatible")
            loads.append((flags, vaddr, filesz))
        elif typ == 3: # PT_INTERP
            interpreters.append(data[offset:offset + filesz])
        elif typ == 0x6474e551: # PT_GNU_STACK
            stacks.append(flags)
        elif typ == 0x6474e552: # PT_GNU_RELRO
            relros.append(memsz)
    require(interpreters == [b"/system/bin/linker64\0"], "Expected exactly one Android linker64 interpreter")
    require(len(stacks) == 1 and not stacks[0] & 1, "Missing or executable GNU_STACK")
    require(any(relros), "Missing GNU_RELRO")
    require(any(flags & 1 and start <= entry < start + size for flags, start, size in loads), "Entry not in file-backed executable LOAD")

def verify_dynamic(dynamic):
    require(not re.search(r"\b(?:RPATH|RUNPATH|TEXTREL)\b", dynamic), "Unexpected dynamic search path or text relocation")
    needed = set(re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", dynamic))
    require("libc.so" in needed and needed <= ALLOWED, f"Unexpected shared dependencies: {sorted(needed)}")
    require(re.search(r"\(BIND_NOW\)|\(FLAGS\).*?\bBIND_NOW\b|\(FLAGS_1\).*?\bNOW\b", dynamic), "Missing immediate binding")
    return needed

def main():
    readelf, binary, abi = sys.argv[1:]
    verify_headers(pathlib.Path(binary).read_bytes(), abi)
    dynamic = subprocess.check_output([readelf, "-dW", binary], text=True)
    needed = verify_dynamic(dynamic)
    print("ANDROID_QEMU_ELF_PASS", abi, sorted(needed))

if __name__ == "__main__":
    main()
