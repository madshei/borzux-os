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
removed=0; renamed=0
for compressed in sorted(dest.rglob('*.gz')):
 if not compressed.is_file(): continue
 if compressed.with_suffix('').is_file():
  compressed.unlink(); removed+=1
 else:
  # AGP can strip a lone .gz suffix as well; retain raw compressed bytes using an alias.
  target=compressed.with_name(compressed.name+'.bin')
  if target.exists(): raise SystemExit('Gzip alias collision: '+str(target))
  compressed.rename(target); renamed+=1
print('Removed',removed,'redundant gzip sidecars; preserved',renamed,'standalone gzip assets')
local=dest/'borzux-local'; local.mkdir(exist_ok=True)
optional=[n for n in ('virgl.wasm','virgl.mjs','kwvk-naga.wasm') if (release/n).is_file()]
for name in required+optional: shutil.copyfile(release/name,local/name)
# The local Vite build emits content-addressed distro paths. Keep one physical
# copy in borzux-local; the HTTP server aliases exactly the new SHA prefix.
if (release/'system-manifest.json').is_file():
 meta=json.loads((release/'distros.json').read_text())
 for row in meta['distros']:
  candidate=dest/'distros'/(row['name']+'-'+row['sha256'][:16]+'.erofs')
  if not candidate.is_file(): raise SystemExit('Local web build missing distro: '+str(candidate))
  with candidate.open('rb') as f: digest=hashlib.file_digest(f,'sha256').hexdigest()
  if candidate.stat().st_size!=row['size'] or digest!=row['sha256']: raise SystemExit('Local web distro mismatch: '+str(candidate))
  candidate.unlink()
# Store gzip bytes under a non-.gz asset name: AGP strips .gz suffixes.
variants=sorted(release.glob('unkernel*.wasm.gz'))
if not (release/'unkernel-up.wasm.gz').is_file(): raise SystemExit('Missing UP kernel')
for p in variants:
 with gzip.open(p,'rb') as f:
  if f.read(4)!=b'\x00asm': raise SystemExit('Invalid WASM: '+p.name)
 shutil.copyfile(p,local/(p.name+'.bin'))
# Rewrite only full, matching boot asset URLs, not upstream repository links or apps.
origin='http://127.0.0.1:18765/borzux-local/'
names=required+optional+[p.name for p in variants]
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
for name in required+optional+[p.name+'.bin' for p in variants]:
 p=local/name
 if p.stat().st_size==0: raise SystemExit('Empty '+name)
 with p.open('rb') as f: sha=hashlib.file_digest(f,'sha256').hexdigest()
 manifest['boot_assets'][name]={'size':p.stat().st_size,'sha256':sha}
if (release/'system-manifest.json').is_file():
 manifest['system']=json.loads((release/'system-manifest.json').read_text())
 for name in ['system-manifest.json','oh-my-zsh-LICENSE.txt','debian-packages.txt','oh-my-zsh.commit','upstream-source.txt']:
  if (release/name).is_file(): shutil.copyfile(release/name,licenses/name)
(dest/'borzux-runtime.json').write_text(json.dumps(manifest,indent=2)+'\n')
# Local, dependency-free capability probe, not the upstream VM itself.
branding=pathlib.Path(__file__).resolve().parents[1]/'app/src/main/assets/branding'
shutil.copyfile(branding/'probe.html',dest/'borzux-probe-v021.html')
shutil.copyfile(branding/'probe-worker.js',dest/'borzux-probe-worker.js')
shutil.copyfile(branding/'docs.html',dest/'borzux-docs.html')
shutil.copyfile(branding/'borzux-icon.png',dest/'borzux-login-logo.png')
# The HTTP host uses sizes for Range and content hashes for safe revalidation.
# Retain the origin and use content hashes rather than trusting filenames across APK upgrades.
index=dest/'file-index.txt'
if index.exists(): index.unlink()
with index.open('w') as f:
 for p in sorted(dest.rglob('*')):
  if p.is_file() and p!=index:
   rel=p.relative_to(dest).as_posix()
   if '\t' in rel or '\n' in rel: raise SystemExit('Invalid asset filename')
   with p.open('rb') as asset: digest=hashlib.file_digest(asset,'sha256').hexdigest()
   f.write(f'{p.stat().st_size}\t{rel}\t{digest}\n')
print('Runtime packaged:',sum(p.stat().st_size for p in dest.rglob('*') if p.is_file()),'bytes')
