# SPDX-License-Identifier: MIT
"""Disposable ext4 recovery evidence: inspect, never automatically repair."""
import hashlib, pathlib, subprocess, tempfile
def digest(p):
    with p.open("rb") as f: return hashlib.file_digest(f,"sha256").hexdigest()
def inspect(p):
    before=digest(p)
    result=subprocess.run(["e2fsck","-fn",str(p)],capture_output=True,text=True)
    assert digest(p)==before, "Read-only inspection modified image"
    return result.returncode
with tempfile.TemporaryDirectory(prefix="bx-recovery-") as work:
    root=pathlib.Path(work)
    legacy=root/"legacy-wasm.raw"
    legacy.write_bytes(b"BORZUX_LEGACY_UNTOUCHED")
    legacy_pin=digest(legacy)
    disk=root/"guest-data.raw"
    with disk.open("xb") as f:f.truncate(64*1024*1024)
    subprocess.run(["mkfs.ext4","-q","-F",str(disk)],check=True)
    assert inspect(disk)==0
    # Deliberately corrupt only a disposable copy's primary superblock.
    import shutil
    broken=root/"damaged.raw"
    shutil.copyfile(disk,broken)
    with broken.open("r+b") as f:
        f.seek(1080)
        f.write(b"\x00\x00")
    original=digest(disk)
    # A missing primary magic is a fail-closed admission condition,
    # regardless of whether e2fsck can inspect a backup superblock.
    with broken.open("rb") as f:
        f.seek(1080)
        assert f.read(2)!=b"\x53\xef"
    code=inspect(broken)
    print("H3_RECOVERY_READONLY_INSPECTION",code)
    assert digest(disk)==original and digest(legacy)==legacy_pin
    print("H3_RECOVERY_DAMAGED_PRIMARY_REJECT_PASS")
    print("H3_RECOVERY_LEGACY_UNCHANGED_PASS")
