# SPDX-License-Identifier: MIT
"""Require byte identity between qualified QEMU/Linux fixtures and APK."""
import hashlib
import pathlib
import sys
import zipfile

if len(sys.argv) not in (5, 6):
    raise SystemExit("usage: verify-probe-package.py APK QEMU ASSETS MANIFEST [ABI]")
apk, executable, asset_dir, manifest = map(pathlib.Path, sys.argv[1:5])
abi = sys.argv[5] if len(sys.argv) == 6 else "x86_64"
if abi not in ("arm64-v8a", "x86_64"):
    raise SystemExit("Unsupported ABI")
members = {
    "qemu_sha256": (f"lib/{abi}/libborzux_h3_qemu.so", executable),
    "kernel_sha256": ("assets/qemu/linux.Image", asset_dir / "linux.Image"),
    "initrd_sha256": ("assets/qemu/initramfs.cpio", asset_dir / "initramfs.cpio"),
}
lines = []
with zipfile.ZipFile(apk) as archive:
    for key, (member, source) in members.items():
        if archive.namelist().count(member) != 1:
            raise SystemExit(f"Missing or duplicate APK member: {member}")
        expected = hashlib.sha256(source.read_bytes()).hexdigest()
        actual = hashlib.sha256(archive.read(member)).hexdigest()
        if actual != expected:
            raise SystemExit(f"APK member changed: {member}")
        lines.append(f"{key}={expected}")
        print(f"ANDROID_QEMU_PACKAGE_BYTES_PASS {member} {expected}")
manifest.write_text("\n".join(lines) + "\n")
