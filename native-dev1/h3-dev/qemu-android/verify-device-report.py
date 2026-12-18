# SPDX-License-Identifier: MIT
"""Validate a physical-device probe report without treating build-only evidence as execution."""
import hashlib
import pathlib
import re
import sys
import zipfile

KEYS = {"qemu_sha256", "kernel_sha256", "initrd_sha256"}
MEMBERS = {
    "qemu_sha256": "lib/arm64-v8a/libborzux_h3_qemu.so",
    "kernel_sha256": "assets/qemu/linux.Image",
    "initrd_sha256": "assets/qemu/initramfs.cpio",
}

def read_manifest(path):
    rows = pathlib.Path(path).read_text().splitlines()
    result = {}
    for row in rows:
        key, sep, value = row.partition("=")
        if not sep or key not in KEYS or key in result or not re.fullmatch(r"[a-f0-9]{64}", value):
            raise ValueError("Invalid or duplicate fixture hash")
        result[key] = value
    if result.keys() != KEYS:
        raise ValueError("Incomplete fixture hash manifest")
    return result

def verify_apk(apk, expected):
    with zipfile.ZipFile(apk) as archive:
        for key, name in MEMBERS.items():
            if archive.namelist().count(name) != 1:
                raise ValueError("Missing or duplicate APK member: " + name)
            if hashlib.sha256(archive.read(name)).hexdigest() != expected[key]:
                raise ValueError("APK hash mismatch: " + name)
        if "lib/x86_64/libborzux_h3_qemu.so" in archive.namelist():
            raise ValueError("Unexpected x86 QEMU in ARM64 package")

def verify_report(report, expected):
    values = {}
    codes = []
    for line in report.splitlines():
        if line.startswith("INSTRUMENTATION_RESULT: "):
            key, sep, value = line[len("INSTRUMENTATION_RESULT: "):].partition("=")
            if not sep or key in values:
                raise ValueError("Malformed or duplicate result")
            values[key] = value
        elif line.startswith("INSTRUMENTATION_CODE: "):
            codes.append(line.removeprefix("INSTRUMENTATION_CODE: "))
    if codes != ["-1"] or "failure" in values:
        raise ValueError("Instrumentation did not finish successfully")
    required = {
        "native_abi": "arm64-v8a", "native_jni": "PASS", "packaged_process": "PASS",
        "split_wx": "PASS", "result": "BORZUX_H3_ANDROID_NATIVE_PASS",
        "qemu_guest_marker": "BORZUX_H3_LINUX_OK", "qemu_linux": "BORZUX_H3_ANDROID_QEMU_LINUX_PASS",
        "engine_api_version": "1", "native_adapter": "PASS", "qemu_adapter": "PASS",
        "engine_exclusion": "PASS", "capability_api_version": "1",
        "native_capability": "trusted-fixture-eligible", "qemu_capability": "trusted-fixture-eligible",
        "qmp_shutdown": "guest-shutdown",
        **expected,
    }
    for key, value in required.items():
        if values.get(key) != value:
            raise ValueError("Missing or incorrect result: " + key)
    if not re.fullmatch(r"PASS|UNAVAILABLE errno_or_error=[1-9][0-9]*", values.get("rw_to_rx", "")):
        raise ValueError("Missing executable memory result")
    # UI evidence is not hardware attestation; the ADB runner checks its
    # own device metadata independently. If UI metadata exists, enforce it.
    if values.get("probe_entry") == "phone_ui":
        sdk = values.get("android_sdk", "")
        if not re.fullmatch(r"[0-9]+", sdk) or int(sdk) < 29 or values.get("android_build_type") != "user":
            raise ValueError("Invalid physical UI screening metadata")
    elapsed = values.get("qemu_boot_elapsed_ms", "")
    if not re.fullmatch(r"[0-9]+", elapsed) or not 0 < int(elapsed) <= 165000:
        raise ValueError("Invalid elapsed boot time")
    return int(elapsed)

def main():
    mode, apk, manifest, *args = sys.argv[1:]
    expected = read_manifest(manifest)
    verify_apk(apk, expected)
    with zipfile.ZipFile(apk) as archive:
        prefix="assets/qemu/debian/"
        if prefix+"SHA256SUMS" in archive.namelist():
            for key,name in (("distro_base_sha256","debian.erofs"),("distro_initrd_sha256","debian.cpio")):
                if archive.namelist().count(prefix+name)!=1: raise ValueError("Missing or duplicate distro asset")
                with archive.open(prefix+name) as f: expected[key]=hashlib.file_digest(f,"sha256").hexdigest()
            if expected["distro_base_sha256"]!="935e7bbb62ecedd1e67a066923ecc9d00ee7b75c7e0c0375882b84ec98664f52": raise ValueError("Debian base pin mismatch")
            expected.update({key:"PASS" for key in ("qemu_debian_persistence","qemu_ext4","qemu_ext4_persistence","qemu_storage_isolation","qemu_storage_lifecycle","storage_namespace","storage_lease")})
    if mode == "package" and not args:
        print("ARM64_DEVICE_PACKAGE_BYTES_PASS")
    elif mode == "report" and len(args) == 1:
        elapsed = verify_report(pathlib.Path(args[0]).read_text(), expected)
        print("ANDROID_QEMU_ARM64_DEVICE_REPORT_PASS elapsed_ms=" + str(elapsed))
    else:
        raise SystemExit("usage: verify-device-report.py package|report APK MANIFEST [REPORT]")

if __name__ == "__main__":
    main()
