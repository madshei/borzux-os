from pathlib import Path
import hashlib,json,sys,zipfile,os
assets,out=map(Path,sys.argv[1:])
out.mkdir(parents=True,exist_ok=True)
catalog={}
for id in ('debian','alpine','kali','ubuntu','archlinux'):
    p=assets/(id+'.erofs')
    with p.open('rb') as f: digest=hashlib.file_digest(f,'sha256').hexdigest()
    catalog[id]={'bytes':p.stat().st_size,'sha256':digest,'url':'https://github.com/madshei/borzux-os/releases/download/h2.1-build-'+os.environ.get('GITHUB_RUN_NUMBER','local')+'-'+os.environ.get('GITHUB_RUN_ATTEMPT','1')+'/'+p.name}
    p.replace(out/p.name)
(assets/'distro-catalog.json').write_text(json.dumps(catalog,sort_keys=True))
