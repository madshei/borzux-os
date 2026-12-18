# SPDX-License-Identifier: MIT
import hashlib
import io
import pathlib
import tarfile
import tempfile
import unittest
from unittest.mock import patch
import zipfile
import importlib.util
spec = importlib.util.spec_from_file_location("recover", pathlib.Path(__file__).with_name("recover-pixman.py"))
recover = importlib.util.module_from_spec(spec)
spec.loader.exec_module(recover)

class RecoveryTest(unittest.TestCase):
    def test_exact_member_only(self):
        data = b"trusted test source"
        digest = hashlib.sha256(data).hexdigest()
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            for case in ("valid", "wrong-zip", "wrong-source", "duplicate", "missing", "symlink"):
                archive, target = root/(case+".zip"), root/(case+".tar")
                buf = io.BytesIO()
                with tarfile.open(fileobj=buf, mode="w:gz") as t:
                    if case != "missing":
                        for _ in range(2 if case == "duplicate" else 1):
                            entry = tarfile.TarInfo(recover.MEMBER)
                            if case == "symlink":
                                entry.type = tarfile.SYMTYPE
                                entry.linkname = "/etc/passwd"
                                t.addfile(entry)
                            else:
                                content = b"wrong bytes" if case == "wrong-source" else data
                                entry.size = len(content)
                                t.addfile(entry, io.BytesIO(content))
                with zipfile.ZipFile(archive,"w") as z:
                    z.writestr(recover.BUNDLE,buf.getvalue())
                expected = hashlib.sha256(archive.read_bytes()).hexdigest()
                if case == "wrong-zip": expected = "0"*64
                with patch.object(recover,"PIXMAN_SHA",digest):
                    if case == "valid":
                        recover.recover(archive,target,expected)
                        self.assertEqual(target.read_bytes(),data)
                    else:
                        with self.assertRaises(ValueError,msg=case):
                            recover.recover(archive,target,expected)
                        self.assertFalse(target.exists(),case)

if __name__ == "__main__":
    unittest.main()
