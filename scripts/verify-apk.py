import hashlib,json,sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
 prefix='assets/runtime/'
 m=json.loads(apk.read(prefix+'borzux-runtime.json'))
 assert 'unkernel-up.wasm.gz.bin' in m['boot_assets'], 'Missing compressed UP kernel'
 for name in m['boot_assets']:
  path=prefix+'borzux-local/'+name; info=apk.getinfo(path); expected=m['boot_assets'][name]
  assert info.file_size==expected['size'] and info.file_size>0,path
  with apk.open(path) as f: assert hashlib.file_digest(f,'sha256').hexdigest()==expected['sha256'],path
 assert apk.getinfo(prefix+'index.html').file_size>0
 assert any(n.startswith('res/') and n.endswith('.png') for n in apk.namelist())
 print('APK includes the pinned kernel, both root images, web entry and image resources.')
