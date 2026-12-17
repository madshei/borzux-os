# SPDX-License-Identifier: MIT
import importlib.util
import pathlib
import struct
import unittest

spec = importlib.util.spec_from_file_location("verify_elf", pathlib.Path(__file__).with_name("verify-elf.py"))
elf = importlib.util.module_from_spec(spec)
spec.loader.exec_module(elf)

def fixture(machine=183, load_flags=5, alignment=16384, stack=6, relro=64, loader=b"/system/bin/linker64\0"):
    data = bytearray(4096)
    data[:7] = b"\x7fELF\x02\x01\x01"
    struct.pack_into("<HHIQQQIHHHHHH", data, 16, 3, machine, 1, 0x100, 64, 0, 0, 64, 56, 4, 0, 0, 0)
    for i, segment in enumerate([
        (1, load_flags, 0, 0, 0, 4096, 4096, alignment),
        (3, 4, 512, 512, 0, len(loader), len(loader), 1),
        (0x6474e551, stack, 0, 0, 0, 0, 0, 16),
        (0x6474e552, 4, 768, 768, 0, relro, relro, 1),
    ]):
        struct.pack_into("<IIQQQQQQ", data, 64 + i * 56, *segment)
    data[512:512 + len(loader)] = loader
    return bytes(data)

class Tests(unittest.TestCase):
    def test_valid(self):
        elf.verify_headers(fixture(), "arm64-v8a")
        elf.verify_headers(fixture(machine=62), "x86_64")
    def test_reject(self):
        for kwargs in ({"machine":62}, {"load_flags":7}, {"alignment":4096}, {"stack":7}, {"relro":0}, {"loader":b"/lib/ld-linux.so\0"}):
            with self.subTest(kwargs=kwargs), self.assertRaises(ValueError):
                elf.verify_headers(fixture(**kwargs), "arm64-v8a")
        with self.assertRaises(ValueError):
            elf.verify_headers(fixture()[:100], "arm64-v8a")
    def test_dynamic(self):
        valid = "(NEEDED) Shared library: [libc.so]\n(FLAGS) BIND_NOW\n"
        self.assertEqual(elf.verify_dynamic(valid), {"libc.so"})
        for invalid in ("(RUNPATH)", "(TEXTREL)", "(NEEDED) Shared library: [libstdc++.so]"):
            with self.assertRaises(ValueError):
                elf.verify_dynamic(valid + invalid)
        with self.assertRaises(ValueError):
            elf.verify_dynamic("(NEEDED) Shared library: [libc.so]")
if __name__ == "__main__":
    unittest.main()
