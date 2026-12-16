"""Extract only the hash-pinned UP and SMP kernels and Debian base."""
from pathlib import Path
import hashlib,gzip,sys,zipfile,shutil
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
'kali':'bbd800f492bd2d888fe44dfa43093dc3a1ccb2e6a07e1f4299492783a9081fe1',
'ubuntu':'a26bacb3ab8d2c5bfd0e35d824e5e69c036c4ae9f4530c7b2fe5406cd81eed19',
'archlinux':'9a9dc360316a1eda331312c05d74b73cd1f4f532e932848537432769122f3487',
'fedora':'544e0a5429e3e07a2400df7d89e943ebbc663b43ec6afcf643c03601f572ca12',
'void':'299d5102dc4393af69b0773731be7e96a6cbe1c8a883875de2d05d2449f87f13'}
def qualified(directory,target):
    for distro,digest in QUALIFIED.items():
        path=directory/(distro+'.zip')
        with path.open('rb') as f: verify(f,digest)
        with zipfile.ZipFile(path) as z:
            name=distro+'.erofs'
            with z.open(name) as src, (target/name).open('wb') as dst:
                header=src.read(1028)
                assert header[1024:1028]==bytes.fromhex('e2e1f5e0'), 'Invalid EROFS'
                dst.write(header)
                shutil.copyfileobj(src,dst,1024*1024)
if __name__=='__main__':
    extract(sys.argv[1],Path(sys.argv[2]))
    qualified(Path(sys.argv[3]),Path(sys.argv[2]))

