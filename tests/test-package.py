import tempfile, pathlib, subprocess, sys, json, gzip, zipfile, hashlib
root=pathlib.Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory() as d:
 p=pathlib.Path(d); web=p/'web'; release=p/'release'; src=p/'source'; dest=p/'out'
 for x in [web,release,src]: x.mkdir()
 (web/'index.html').write_text('<html>fixture</html>')
 ref='test-tag'
 (web/'app.js').write_text('"https://mirror.unkernel.dev/github/pithings/unkernel/releases/download/test-tag/debian.erofs"')
 (web/'app.js').write_text((web/'app.js').read_text()+';"https://mirror.unkernel.dev/github/pithings/unkernel/releases/download/test-tag/unkernel-up.wasm.gz"')
 (release/'unkernel-up.wasm.gz').write_bytes(gzip.compress(b'\x00asmfixture'))
 (release/'unkernel-smp.wasm.gz').write_bytes(gzip.compress(b'\x00asmsmpfixture'))
 with (web/'app.js').open('a') as f: f.write(';"https://mirror.unkernel.dev/github/pithings/unkernel/releases/download/test-tag/unkernel-smp.wasm.gz"')
 (web/'app.js.gz').write_bytes(gzip.compress((web/'app.js').read_bytes()))
 (web/'index.html.gz').write_bytes(gzip.compress((web/'index.html').read_bytes()))
 (web/'standalone.gz').write_bytes(gzip.compress(b'fixture'))
 for n in ['unkernel.wasm','debian.erofs','alpine.erofs','distros.json']: (release/n).write_text('fixture')
 (src/'LICENSE').write_text('fixture license')
 subprocess.run([sys.executable,str(root/'scripts/package-runtime.py'),str(web),str(release),str(src),ref,str(dest)],check=True)
 assert 'http://127.0.0.1:18765/borzux-local/debian.erofs' in (dest/'app.js').read_text()
 assert 'http://127.0.0.1:18765/borzux-local/unkernel-up.wasm.gz' in (dest/'app.js').read_text()
 assert gzip.decompress((dest/'borzux-local/unkernel-up.wasm.gz.bin').read_bytes())==b'\x00asmfixture'
 assert gzip.decompress((dest/'borzux-local/unkernel-smp.wasm.gz.bin').read_bytes())==b'\x00asmsmpfixture'
 assert 'http://127.0.0.1:18765/borzux-local/unkernel-smp.wasm.gz' in (dest/'app.js').read_text()
 assert not (dest/'app.js.gz').exists()
 assert not (dest/'index.html.gz').exists()
 assert not (dest/'standalone.gz').exists()
 assert gzip.decompress((dest/'standalone.gz.bin').read_bytes())==b'fixture'
 assert 'app.js.gz' not in (dest/'file-index.txt').read_text()
 assert json.loads((dest/'borzux-runtime.json').read_text())['upstream_ref']==ref
 assert '\tborzux-local/debian.erofs\t' in (dest/'file-index.txt').read_text()
 assert (dest/'borzux-probe-v021.html').is_file()
 assert (dest/'borzux-probe-worker.js').is_file()
 assert (dest/'borzux-login-logo.png').read_bytes() == (root/'app/src/main/assets/branding/borzux-icon.png').read_bytes()
 assert 'Offline Docs' in (dest/'borzux-docs.html').read_text()
 for line in (dest/'file-index.txt').read_text().splitlines():
  size,name,digest=line.split('\t'); data=(dest/name).read_bytes()
  assert len(data)==int(size)
  assert hashlib.sha256(data).hexdigest()==digest
 # A synthetic APK validates verifier logic; never claim it is installable.
 apk=p/'fixture.apk'
 with zipfile.ZipFile(apk,'w') as z:
  for file in dest.rglob('*'):
   if file.is_file(): z.write(file,'assets/runtime/'+file.relative_to(dest).as_posix())
  z.writestr('res/test.png',b'fixture')
 subprocess.run([sys.executable,str(root/'scripts/verify-apk.py'),str(apk)],check=True)
 # Corrupt an indexed asset without changing its size: hash validation must fail.
 bad=p/'corrupt-fixture.apk'
 with zipfile.ZipFile(apk) as srczip, zipfile.ZipFile(bad,'w') as dstzip:
  for name in srczip.namelist():
   data=srczip.read(name)
   if name=='assets/runtime/app.js': data=b'X'+data[1:]
   dstzip.writestr(name,data)
 assert subprocess.run([sys.executable,str(root/'scripts/verify-apk.py'),str(bad)],capture_output=True).returncode!=0
 (release/'debian.erofs').unlink()
 assert subprocess.run([sys.executable,str(root/'scripts/package-runtime.py'),str(web),str(release),str(src),ref,str(dest)],capture_output=True).returncode!=0
 print('Packager fixture and missing-file checks passed')
