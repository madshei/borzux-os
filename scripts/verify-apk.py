#!/usr/bin/env python3
"""Verify packaged boot assets and the local HTTP index. Not a real boot test."""
import hashlib,json,os,sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
 prefix='assets/runtime/'
 m=json.loads(apk.read(prefix+'borzux-runtime.json'))
 assert 'unkernel-up.wasm.gz.bin' in m['boot_assets'], 'Missing compressed UP kernel'
 for name in ('unkernel.wasm','debian.erofs','alpine.erofs','distros.json'):
  assert name in m['boot_assets'], 'Missing manifest entry: '+name
 for name in m['boot_assets']:
  path=prefix+'borzux-local/'+name; info=apk.getinfo(path); expected=m['boot_assets'][name]
  assert info.file_size==expected['size'] and info.file_size>0,path
  with apk.open(path) as f: assert hashlib.file_digest(f,'sha256').hexdigest()==expected['sha256'],path
 if '--require-system' in sys.argv:
  system=m['system']
  assert system['system_version']=='0.1.6-alpha'
  assert system['files']['debian.erofs']['size'] < 267280384, 'Debian image did not shrink' 
  assert m['boot_assets']['debian.erofs']==system['files']['debian.erofs']
  assert 'unkernel-smp.wasm.gz.bin' in m['boot_assets']
 seen=set()
 for line in apk.read(prefix+'file-index.txt').decode('utf-8').splitlines():
  size,name,digest=line.split('\t')
  assert name not in seen, 'Duplicate index: '+name
  seen.add(name)
  path=prefix+name
  assert apk.getinfo(path).file_size==int(size),path
  with apk.open(path) as f: assert hashlib.file_digest(f,'sha256').hexdigest()==digest,path
 for name in ('index.html','borzux-probe-v021.html','borzux-probe-worker.js','borzux-runtime.json','borzux-login-logo.png'):
  assert name in seen and apk.getinfo(prefix+name).file_size>0,name
 for name in m['boot_assets']:
  assert 'borzux-local/'+name in seen,name
 assert any(n.startswith('res/') and n.endswith('.png') for n in apk.namelist())
 print('APK includes indexed, hash-verified pinned kernel, both root images, web entry, CPU probe and icon resources.')
 print('SMP asset bundled:', 'unkernel-smp.wasm.gz.bin' in m['boot_assets'])

print('APK bytes:', os.path.getsize(sys.argv[1]))
