# SPDX-License-Identifier: MIT
"""Preflight the pinned build script and reject duplicated stages."""
import pathlib
import re
import subprocess
import unittest

HERE = pathlib.Path(__file__).resolve().parent

class BuildContract(unittest.TestCase):
    def test_syntax_and_order(self):
        path = HERE / "build.sh"
        subprocess.run(["bash", "-n", str(path)], check=True)
        s = path.read_text()
        self.verify_stages(s)
    def verify_stages(self, s):
        stages = [
            'python3 "$here/patch-bionic.py" "$root/src/qemu"',
            'build_autoconf libffi',
            '"$root/src/qemu/configure"',
            'ninja -d keeprsp -j"$jobs" qemu-system-aarch64',
            'python3 "$here/verify-elf.py"',
            'echo "ANDROID_QEMU_CROSSBUILD_PASS $abi"',
        ]
        for stage in stages:
            self.assertEqual(s.count(stage), 1, stage)
        self.assertEqual([s.index(stage) for stage in stages], sorted(s.index(stage) for stage in stages))
        self.assertIn('--disable-download', s)
        self.assertIn('--disable-kvm', s)
        self.assertIn('--disable-user', s)
    def test_review_copy_is_not_patch_execution(self):
        script = (HERE / "build.sh").read_text()
        self.verify_stages(script + '\ncp "$here/patch-bionic.py" "$review/provenance/"\n')
        with self.assertRaises(AssertionError):
            self.verify_stages(script + '\npython3 "$here/patch-bionic.py" "$root/src/qemu"\n')
    def test_source_pins(self):
        rows = [line.split() for line in (HERE / "sources.lock").read_text().splitlines()]
        self.assertEqual(len(rows), 7)
        self.assertEqual({r[0] for r in rows}, {"qemu", "glib", "libffi", "pcre2", "pixman", "dtc", "proxylibintl"})
        for name, version, url, sha in rows:
            self.assertRegex(name, r"^[a-z0-9]+$")
            self.assertTrue(version and url.startswith("https://"))
            self.assertIsNotNone(re.fullmatch(r"[a-f0-9]{64}", sha))

if __name__ == "__main__":
    unittest.main()
