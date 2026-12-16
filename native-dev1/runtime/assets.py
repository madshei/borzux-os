"""Extract only the hash-pinned UP and SMP kernels and Debian base."""
from pathlib import Path
import hashlib,gzip,sys,zipfile
def verify(data_or_file, expected):
    digest=hashlib.sha256(data_or_file).hexdigest() if isinstance(data_or_file,bytes) else hashlib.file_digest(data_or_file,'sha256').hexdigest()
    if digest!=expected: raise ValueError('Unexpected SHA-256 '+digest)
def extract(archive, target):
    with open(archive,'rb') as f:
        verify(f,'8f6eb5304f12e693187318abb5d4c716a298edf7d363d4142298ae85574c0b56')
    target.mkdir(exist_ok=True,parents=True)
    with zipfile.ZipFile(archive) as z:
        kernel=gzip.decompress(z.read('unkernel-up.wasm.gz'))
        smp=gzip.decompress(z.read('unkernel-smp.wasm.gz'))
        assert smp[:4]==b'\x00asm' and kernel[:4]==b'\x00asm'
        (target/'smp.wasm').write_bytes(smp)
        debian=z.read('debian.erofs')
        (target/'kernel.wasm').write_bytes(kernel)
        (target/'debian.erofs').write_bytes(debian)
        (target/'alpine.erofs').write_bytes(z.read('alpine.erofs'))
if __name__=='__main__':extract(sys.argv[1],Path(sys.argv[2]))
