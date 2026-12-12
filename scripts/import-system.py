#!/usr/bin/env python3
"""Import the exact verified Borzux System CI artifact; regenerate distro metadata."""
import hashlib,json,os,pathlib,re,shutil,sys,zipfile
PIN=os.environ.get('BORZUX_SYSTEM_SHA256','').removeprefix('sha256:').lower()
VERSION='0.1.3-alpha'
REF='v0.3.0-261208-e33fa0c'
REQUIRED={'debian.erofs','alpine.erofs','unkernel.wasm','unkernel-up.wasm.gz','unkernel-smp.wasm.gz','upstream-distros.json','virgl.mjs','virgl.wasm','kwvk-naga.wasm'}
def digest(f):
 return hashlib.file_digest(f,'sha256').hexdigest()
def load(archive,out):
 if not re.fullmatch(r"[0-9a-f]{64}",PIN): raise ValueError("Set BORZUX_SYSTEM_SHA256 to the trusted v0.1.3 artifact digest")
 with archive.open('rb') as f:
  if digest(f)!=PIN: raise ValueError('System archive SHA256 mismatch')
 with zipfile.ZipFile(archive) as z:
  names=z.namelist()
  if len(names)!=len(set(names)) or any(pathlib.PurePosixPath(n).name!=n or n in ('.','..') for n in names): raise ValueError('Unexpected archive layout')
  m=json.loads(z.read('system-manifest.json'))
  if m['system_version']!=VERSION or m['upstream_ref']!=REF: raise ValueError('Wrong system version or upstream')
  if set(names)!=set(m['files'])|{'system-manifest.json'} or not REQUIRED<=set(m['files']): raise ValueError('Unexpected system file set')
  out.mkdir(parents=True,exist_ok=True)
  for n,v in m['files'].items():
   if z.getinfo(n).file_size!=v['size']: raise ValueError('Size mismatch: '+n)
   with z.open(n) as f:
    if digest(f)!=v['sha256']: raise ValueError('Hash mismatch: '+n)
   with z.open(n) as src,(out/n).open('wb') as dst: shutil.copyfileobj(src,dst)
  (out/'system-manifest.json').write_bytes(z.read('system-manifest.json'))
 meta=json.loads((out/'upstream-distros.json').read_text())
 if meta['abi']!=6: raise ValueError('Wrong kernel ABI')
 for row in meta['distros']:
  f=row['file']; actual=m['files'][f]
  if row['name']=='debian':
   # Preserve the image identity embedded in /usr/lib/kw-image; this artifact
   # was built from the original distro without rewriting that file.
   row.update(size=actual['size'],sha256=actual['sha256'])
  elif row['size']!=actual['size'] or row['sha256']!=actual['sha256']: raise ValueError('Unchanged distro mismatch')
 (out/'distros.json').write_text(json.dumps(meta,indent=2)+'\n')
 print('Verified system bundle; updated Debian metadata:',next(x for x in meta['distros'] if x['name']=='debian'))
if __name__=='__main__': load(pathlib.Path(sys.argv[1]),pathlib.Path(sys.argv[2]))
