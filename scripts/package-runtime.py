#!/usr/bin/env python3
"""Package browser output and release boot assets; keep app downloads on demand."""
import hashlib,json,pathlib,re,shutil,sys,gzip
public,release,source=map(pathlib.Path,sys.argv[1:4]); ref=sys.argv[4]; dest=pathlib.Path(sys.argv[5])
required=['unkernel.wasm','debian.erofs','alpine.erofs','distros.json']
for n in required:
 if not (release/n).is_file(): raise SystemExit('Missing '+n)
if not (public/'index.html').is_file(): raise SystemExit('Missing upstream web entry')
if dest.exists(): shutil.rmtree(dest)
shutil.copytree(public,dest,ignore=shutil.ignore_patterns('*.map','.DS_Store'))
# Android's asset merger strips the .gz suffix, so precompressed web
# sidecars collide with their plain counterparts. Serve plain files locally.
removed=0
for compressed in sorted(dest.rglob('*.gz')):
 if compressed.is_file() and compressed.with_suffix('').is_file():
  compressed.unlink()
  removed+=1
print('Removed',removed,'redundant gzip sidecars')
local=dest/'borzux-local'; local.mkdir(exist_ok=True)
for name in required+['virgl.wasm','virgl.mjs','kwvk-naga.wasm']:
 if (release/name).is_file(): shutil.copyfile(release/name,local/name)
# Store gzip bytes under a non-.gz asset name: AGP strips .gz suffixes.
variants=sorted(release.glob('unkernel*.wasm.gz'))
if not (release/'unkernel-up.wasm.gz').is_file(): raise SystemExit('Missing UP kernel')
for p in variants:
 with gzip.open(p,'rb') as f:
  if f.read(4)!=b'\x00asm': raise SystemExit('Invalid WASM: '+p.name)
 shutil.copyfile(p,local/(p.name+'.bin'))
# Rewrite only full, matching boot asset URLs, not upstream repository links or apps.
origin='http://127.0.0.1:18765/borzux-local/'
names=required+[p.name for p in variants]
pattern=re.compile(r'https://(?:mirror\.unkernel\.dev/github/|github\.com/)pithings/unkernel/releases/download/'+re.escape(ref)+r'/('+ '|'.join(re.escape(n) for n in sorted(names,key=len,reverse=True))+r')(?![a-zA-Z0-9_.-])')
remote_kernel=re.compile(r'https://(?:mirror\.unkernel\.dev/github/|github\.com/)pithings/unkernel/releases/download/[^/\s"\x27]+/unkernel[^/\s"\x27]*\.wasm(?:\.gz)?')
rewritten=0
for p in dest.rglob('*'):
 if p.is_file() and p.suffix in {'.js','.mjs','.json','.html'}:
  data=p.read_text(encoding='utf-8'); new,count=pattern.subn(lambda m:origin+m.group(1),data)
  rewritten+=count
  if remote_kernel.search(new): raise SystemExit('Unmapped remote kernel in '+str(p))
  if data!=new: p.write_text(new,encoding='utf-8')
print('Localized boot URLs:',rewritten)
# Preserve matching upstream license notices alongside the runtime.
licenses=dest/'borzux-licenses'; licenses.mkdir(exist_ok=True)
for name in ['LICENSE','LICENSE-MIT','THIRD-PARTY.md']:
 if (source/name).is_file(): shutil.copyfile(source/name,licenses/name)
if not (licenses/'LICENSE').exists(): raise SystemExit('Missing upstream license')
# Store origin/version and checksums for inspection (not a substitute for runtime testing).
manifest={'upstream_ref':ref,'upstream_source':'https://github.com/pithings/unkernel/tree/'+ref,'boot_assets':{}}
for name in required+[p.name+'.bin' for p in variants]:
 p=local/name
 if p.stat().st_size==0: raise SystemExit('Empty '+name)
 with p.open('rb') as f: sha=hashlib.file_digest(f,'sha256').hexdigest()
 manifest['boot_assets'][name]={'size':p.stat().st_size,'sha256':sha}
(dest/'borzux-runtime.json').write_text(json.dumps(manifest,indent=2)+'\n')
# The local HTTP host uses sizes to stream byte ranges without loading Debian into RAM.
index=dest/'file-index.txt'
if index.exists(): index.unlink()
with index.open('w') as f:
 for p in sorted(dest.rglob('*')):
  if p.is_file() and p!=index: f.write(f'{p.stat().st_size}\t{p.relative_to(dest).as_posix()}\n')
print('Runtime packaged:',sum(p.stat().st_size for p in dest.rglob('*') if p.is_file()),'bytes')
