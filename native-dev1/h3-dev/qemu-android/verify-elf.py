# SPDX-License-Identifier: MIT
# Copyright (C) 2026 Madshei
"""Fail closed on unexpected host ABI, loader or shared dependencies."""
import re
import subprocess
import sys

readelf, binary, abi = sys.argv[1:]
machine = {'arm64-v8a': r'AArch64', 'x86_64': r'(?:Advanced Micro Devices )?X86-64'}[abi]
def inspect(*args):
    return subprocess.check_output([readelf, *args, binary], text=True)
header = inspect("-h")
segments = inspect("-lW")
dynamic = inspect("-dW")
assert re.search(r"Machine:\s+" + machine, header, re.I), header
assert re.search(r"Type:\s+DYN\b", header), header
assert "/system/bin/linker64" in segments, segments
assert not re.search(r"\bRPATH\b|\bRUNPATH\b|\bTEXTREL\b", dynamic), dynamic
assert not re.search(r"^\s*LOAD\s+.*\bRWE\b", segments, re.M), segments
needed = set(re.findall(r"Shared library: \[([^\]]+)\]", dynamic))
allowed = {"libc.so", "libm.so", "libdl.so", "liblog.so", "libz.so"}
assert "libc.so" in needed and needed <= allowed, needed
print("ANDROID_QEMU_ELF_PASS", sorted(needed))
