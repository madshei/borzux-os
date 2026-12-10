import tempfile, pathlib, subprocess, sys, json
root=pathlib.Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory() as d:
 p=pathlib.Path(d); web=p/'web'; release=p/'release'; src=p/'source'; dest=p/'out'
 for x in [web,release,src]: x.mkdir()
 (web/'index.html').write_text('<html>fixture</html>')
 ref='test-tag'
 (web/'app.js').write_text('"https://mirror.unkernel.dev/github/pithings/unkernel/releases/download/test-tag/debian.erofs"')
 for n in ['unkernel.wasm','debian.erofs','alpine.erofs','distros.json']: (release/n).write_text('fixture')
 (src/'LICENSE').write_text('fixture license')
 subprocess.run([sys.executable,str(root/'scripts/package-runtime.py'),str(web),str(release),str(src),ref,str(dest)],check=True)
 assert 'http://127.0.0.1:18765/borzux-local/debian.erofs' in (dest/'app.js').read_text()
 assert json.loads((dest/'borzux-runtime.json').read_text())['upstream_ref']==ref
 assert '\tborzux-local/debian.erofs\n' in (dest/'file-index.txt').read_text()
 (release/'debian.erofs').unlink()
 assert subprocess.run([sys.executable,str(root/'scripts/package-runtime.py'),str(web),str(release),str(src),ref,str(dest)],capture_output=True).returncode!=0
 print('Packager fixture and missing-file checks passed')
