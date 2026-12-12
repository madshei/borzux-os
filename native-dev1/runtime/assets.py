"""Extract only the hash-pinned UP and SMP kernels and Debian base."""
from pathlib import Path
import hashlib,gzip,sys,zipfile
def verify(data_or_file, expected):
    digest=hashlib.sha256(data_or_file).hexdigest() if isinstance(data_or_file,bytes) else hashlib.file_digest(data_or_file,'sha256').hexdigest()
    if digest!=expected: raise ValueError('Unexpected SHA-256 '+digest)
def extract(archive, target):
    with open(archive,'rb') as f:
        verify(f,'6e70c188ae6ee4ad4e62435603b7f0fc4b40937e1daae99d08209b1831b74356')
    target.mkdir(exist_ok=True,parents=True)
    with zipfile.ZipFile(archive) as z:
        kernel=gzip.decompress(z.read('unkernel-up.wasm.gz'))
        verify(kernel,'e0e3869c8a863001a3d6e109f4e42127c25a67064d7213d0402fd5321b7ac881')
        smp=gzip.decompress(z.read('unkernel-smp.wasm.gz'))
        verify(smp,'eb96c54d2a0bc77cf40681dd35ba35fab7f95b76a37b3678c8702f0ef27b05ea')
        (target/'smp.wasm').write_bytes(smp)
        debian=z.read('debian.erofs')
        verify(debian,'8674a4c6d486d3b15d3f3d9f5bd049aaa736a620dcea47b9d72530ba5757b054')
        (target/'kernel.wasm').write_bytes(kernel)
        (target/'debian.erofs').write_bytes(debian)
if __name__=='__main__':extract(sys.argv[1],Path(sys.argv[2]))
