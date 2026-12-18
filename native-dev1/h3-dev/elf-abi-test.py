import importlib.util,io,struct,unittest
from pathlib import Path
spec=importlib.util.spec_from_file_location("abi",Path(__file__).with_name("elf-abi.py"))
abi=importlib.util.module_from_spec(spec);spec.loader.exec_module(abi)
def fixture(interp,machine=183,flags=5):
    raw=interp+b"\0"
    h=bytearray(64)
    h[:7]=b"\x7fELF\x02\x01\x01"
    struct.pack_into("<HHI",h,16,3,machine,1)
    struct.pack_into("<Q",h,32,64)
    struct.pack_into("<HHH",h,52,64,56,3)
    ph=lambda t,f,o,n:struct.pack("<IIQQQQQQ",t,f,o,0,0,n,n,1)
    return bytes(h)+ph(1,flags,0,64)+ph(2,4,0,0)+ph(3,4,232,len(raw))+raw
class Test(unittest.TestCase):
    def test_interpreters(self):
        for p,want in [(b"/system/bin/linker64","bionic"),(b"/lib/ld-linux-aarch64.so.1","glibc"),(b"/lib/ld-musl-aarch64.so.1","musl"),(b"/other","unknown-interpreter")]:
            self.assertEqual(abi.classify(io.BytesIO(fixture(p))),want)
    def test_rejections(self):
        for data in [b"",fixture(b"/other",62),fixture(b"/other",flags=7),fixture(b"/other")[:-1]]:
            self.assertEqual(abi.classify(io.BytesIO(data)),"unsupported")
if __name__=="__main__":unittest.main()
