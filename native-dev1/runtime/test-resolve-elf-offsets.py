import unittest
from runpy import run_path
from pathlib import Path
resolve = run_path(str(Path(__file__).with_name('resolve-elf-offsets.py')))['resolve']
class ResolveTest(unittest.TestCase):
    def test_offsets(self):
        report="LOAD 0x1000 0x3000 0x3000 0x100 0x200 R E 0x1000\n 1: 00003010 16 FUNC GLOBAL DEFAULT 1 f\n"
        self.assertEqual(list(resolve(report,[0x1014,0x1020,0x1100])),["0x1014 ELF_VA=0x3014 f+0x4","0x1020 ELF_VA=0x3020 unresolved (no containing function)","0x1100 unresolved mapping"])
    def test_missing(self):
        with self.assertRaises(ValueError): list(resolve("",[0]))
if __name__=="__main__": unittest.main()
