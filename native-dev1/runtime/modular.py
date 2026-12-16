from pathlib import Path
import hashlib,json,sys,zipfile,os
assets,out=map(Path,sys.argv[1:])
out.mkdir(parents=True,exist_ok=True)
catalog={}
def digest(p):
    with p.open('rb') as f: return hashlib.file_digest(f,'sha256').hexdigest()
for id in ('debian','alpine','kali','ubuntu','archlinux','fedora','void'):
    p=assets/(id+'.erofs')
    raw=out/p.name
    p.replace(raw)
    archive=out/(id+'.zip')
    with zipfile.ZipFile(archive,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as z:
        z.write(raw,raw.name)
    with zipfile.ZipFile(archive) as z:
        assert z.namelist()==[raw.name] and z.getinfo(raw.name).file_size==raw.stat().st_size
        with z.open(raw.name) as f: assert hashlib.file_digest(f,'sha256').hexdigest()==digest(raw)
    catalog[id]={'bytes':raw.stat().st_size,'sha256':digest(raw),'downloadBytes':archive.stat().st_size,'downloadSha256':digest(archive),'url':'https://github.com/madshei/borzux-os/releases/download/h2.2-build-'+os.environ.get('GITHUB_RUN_NUMBER','local')+'-'+os.environ.get('GITHUB_RUN_ATTEMPT','1')+'/'+archive.name}
    print(id,catalog[id]['downloadBytes'],catalog[id]['bytes'])
(assets/'distro-catalog.json').write_text(json.dumps(catalog,sort_keys=True))
