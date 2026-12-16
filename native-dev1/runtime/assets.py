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
QUALIFIED={
'alpine':'8c3050584da077e79be4ebf32a5bdbe521b53d46b268689af1ff5d76af1597cb',
'kali':'23377b914a69288ac3504d69e487258389469f0668dc1e69465680a23b95929e',
'ubuntu':'3bd806c8f0d7b10070ddc7e2429beeb14d126d8ef4cd376a62a789981db987e2'}
def qualified(directory,target):
    for distro,digest in QUALIFIED.items():
        path=directory/(distro+'.zip')
        with path.open('rb') as f: verify(f,digest)
        with zipfile.ZipFile(path) as z:
            name=distro+'.erofs'
            data=z.read(name)
            assert data[1024:1028]==bytes.fromhex('e2e1f5e0'), 'Invalid EROFS'
            (target/name).write_bytes(data)
if __name__=='__main__':
    extract(sys.argv[1],Path(sys.argv[2]))
    qualified(Path(sys.argv[3]),Path(sys.argv[2]))

