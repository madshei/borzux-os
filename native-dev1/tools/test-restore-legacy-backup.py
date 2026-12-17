import gzip
import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from importlib.machinery import SourceFileLoader

r = SourceFileLoader("restore", str(Path(__file__).with_name("restore-legacy-backup.py"))).load_module()

class RestoreTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.p = Path(self.temp.name)
        self.data = bytearray(3 * (1 << 20))
        self.data[1080:1082] = b"\x53\xef"
        self.data[-1] = 7
        # Small synthetic fixture only; production geometry stays strict.
        old = r.validator.SIZES
        r.validator.SIZES = {len(self.data)}
        self.addCleanup(setattr, r.validator, "SIZES", old)
        self.a = self.p / "disk.gz"
        self.a.write_bytes(gzip.compress(self.data))
        self.m = self.p / "disk.json"
        self.meta = dict(version=1, distro="fedora", logical_bytes=len(self.data),
                         disk_sha256=hashlib.sha256(self.data).hexdigest(), erofs_sha256="a"*64)
        self.m.write_text(json.dumps(self.meta))
        self.out = self.p / "new.ext4"

    def run_restore(self, base="a"*64):
        return r.restore(self.a, self.m, "fedora", base, self.out)

    def test_roundtrip(self):
        self.run_restore()
        self.assertEqual(self.out.read_bytes(), self.data)
        self.assertLess(self.out.stat().st_blocks * 512, len(self.data))

    def test_existing(self):
        self.out.write_bytes(b"keep")
        with self.assertRaises(FileExistsError): self.run_restore()
        self.assertEqual(self.out.read_bytes(), b"keep")

    def test_base_mismatch(self):
        with self.assertRaises(ValueError): self.run_restore("b"*64)
        self.assertFalse(self.out.exists())

    def test_digest_mismatch(self):
        self.meta["disk_sha256"] = "b"*64
        self.m.write_text(json.dumps(self.meta))
        with self.assertRaises(ValueError): self.run_restore()
        self.assertFalse(self.out.exists())
        self.assertFalse(list(self.p.glob(".borzux-restore-*")))

    def test_truncated(self):
        self.a.write_bytes(gzip.compress(self.data[:-1]))
        with self.assertRaises(ValueError): self.run_restore()
        self.assertFalse(self.out.exists())

if __name__ == "__main__":
    unittest.main()
