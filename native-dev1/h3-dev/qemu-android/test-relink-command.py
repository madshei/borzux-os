# SPDX-License-Identifier: MIT
import importlib.util
import pathlib
import shlex
import tempfile
import unittest

spec=importlib.util.spec_from_file_location("relink",pathlib.Path(__file__).with_name("relink-qemu.py"))
relink=importlib.util.module_from_spec(spec)
spec.loader.exec_module(relink)

class LinkCommandTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root=pathlib.Path(self.temp.name)
        self.build=self.root/"build"
        self.ndk=self.root/"ndk/bin"
        self.build.mkdir()
        self.ndk.mkdir(parents=True)
        self.driver=str(self.ndk/"aarch64-linux-android29-clang")
    def test_direct_and_response(self):
        direct=self.driver+" -o qemu-system-aarch64 main.o"
        self.assertEqual(relink.validate(direct,self.build,self.ndk,"arm64-v8a"),shlex.split(direct))
        rsp=self.build/"qemu-system-aarch64.rsp"
        rsp.write_text("-o qemu-system-aarch64 main.o -Wl,-z,now")
        command=self.driver+" @qemu-system-aarch64.rsp"
        self.assertEqual(relink.validate(command,self.build,self.ndk,"arm64-v8a"),shlex.split(command))
    def test_wrong_output_and_abi(self):
        for command in [self.driver+" -o other main.o",
                        self.driver+" -o qemu-system-aarch64 -o other main.o",
                        "/usr/bin/cc -o qemu-system-aarch64 main.o",
                        str(self.ndk/"x86_64-linux-android29-clang")+" -o qemu-system-aarch64 main.o"]:
            with self.subTest(command=command),self.assertRaises(ValueError):
                relink.validate(command,self.build,self.ndk,"arm64-v8a")
    def test_bad_response(self):
        outside=self.root/"outside.rsp"
        outside.write_text("-o qemu-system-aarch64 main.o")
        rsp=self.build/"nested.rsp"
        rsp.write_text("@other.rsp -o qemu-system-aarch64 main.o")
        for arg in ["@missing.rsp","@../outside.rsp","@nested.rsp"]:
            with self.subTest(arg=arg),self.assertRaises(ValueError):
                relink.validate(self.driver+" "+arg,self.build,self.ndk,"arm64-v8a")
if __name__=="__main__":
    unittest.main()
