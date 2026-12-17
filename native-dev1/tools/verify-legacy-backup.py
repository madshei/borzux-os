#!/usr/bin/env python3
"""Verify a legacy export against its manifest and an independently trusted base.
Read-only; never restores or modifies the disk.
"""
import argparse
import gzip
import hashlib
import json
import re
from pathlib import Path

DISTROS = {"debian", "alpine", "kali", "ubuntu", "archlinux", "fedora", "void"}
SIZES = {4 << 30, 8 << 30, 16 << 30}
CHUNK = 1 << 20

def read_manifest(manifest, distro, base_sha256):
    if Path(manifest).stat().st_size > 4096:
        raise ValueError("Manifest too large")
    m = json.loads(Path(manifest).read_text(encoding="utf-8"))
    if not isinstance(m, dict) or set(m) != {"version", "distro", "logical_bytes", "disk_sha256", "erofs_sha256"}:
        raise ValueError("Invalid manifest fields")
    if type(m["version"]) is not int or m["version"] != 1 or m["distro"] != distro or distro not in DISTROS:
        raise ValueError("Unsupported manifest or wrong distribution")
    size = m["logical_bytes"]
    if type(size) is not int or size not in SIZES:
        raise ValueError("Invalid disk geometry")
    for k in ("disk_sha256", "erofs_sha256"):
        if not isinstance(m[k], str) or not re.fullmatch(r"[a-f0-9]{64}", m[k]):
            raise ValueError("Invalid digest")
    if not re.fullmatch(r"[a-f0-9]{64}", base_sha256) or m["erofs_sha256"] != base_sha256:
        raise ValueError("EROFS base mismatch")
    return m

def verify(archive, manifest, distro, base_sha256):
    m = read_manifest(manifest, distro, base_sha256)
    size = m["logical_bytes"]
    h = hashlib.sha256()
    total = 0
    with gzip.open(archive, "rb") as f:
        first = f.read(4096)
        if len(first) != 4096 or first[1080:1082] != b"\x53\xef":
            raise ValueError("Invalid EXT4 superblock")
        h.update(first)
        total = len(first)
        while chunk := f.read(CHUNK):
            total += len(chunk)
            if total > size:
                raise ValueError("Backup exceeds expected logical length")
            h.update(chunk)
    if total != size or h.hexdigest() != m["disk_sha256"]:
        raise ValueError("Disk length or digest mismatch")
    return m

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("archive")
    p.add_argument("manifest")
    p.add_argument("--distro", required=True, choices=sorted(DISTROS))
    p.add_argument("--base-sha256", required=True, help="Trusted expected EROFS digest, not copied from manifest")
    a = p.parse_args()
    try:
        m = verify(a.archive, a.manifest, a.distro, a.base_sha256.lower())
    except (OSError, ValueError, EOFError) as e:
        p.exit(1, f"Backup rejected: {e}\n")
    print("Verified backup:", m["distro"], m["logical_bytes"], m["disk_sha256"])
    print("Read-only verification complete; no restore performed.")
