"""Generate compact EXT4 seeds for new 8/16 GiB disks on the build host only."""
import gzip,os,struct,subprocess,sys,tempfile
from pathlib import Path
out=Path(sys.argv[1])
block=4096
for gb in (8,16):
    size=gb<<30
    with tempfile.TemporaryDirectory() as d:
        path=Path(d)/'data.ext4'
        with path.open('wb') as f:f.truncate(size)
        subprocess.run(['mkfs.ext4','-q','-F','-b','4096','-m','1','-L','kwdata',
            '-E','lazy_itable_init=1,lazy_journal_init=1',str(path)],check=True)
        subprocess.run(['e2fsck','-fn',str(path)],check=True)
        pieces={}
        with path.open('rb',buffering=0) as f:
            pos=0
            while pos<size:
                try:start=os.lseek(f.fileno(),pos,os.SEEK_DATA)
                except OSError as exc:
                    if exc.errno==6:break
                    raise
                pos=os.lseek(f.fileno(),start,os.SEEK_HOLE)
                f.seek(start)
                for off in range(start,pos,block):
                    buf=f.read(block)
                    if buf.strip(b'\0'):pieces[off//block]=buf
        assert pieces[0][1080:1082]==b'\x53\xef'
        with gzip.open(out/f'data{gb}.bin','wb') as f:
            f.write(struct.pack('<8sQII',b'KWSPARS1',size,block,len(pieces)))
            for index in pieces:f.write(struct.pack('<Q',index))
            for buf in pieces.values():f.write(buf)
