from pathlib import Path
import hashlib,json,sys,zipfile
assets,out=map(Path,sys.argv[1:])
out.mkdir(parents=True,exist_ok=True)
catalog={}
for id in ('debian','alpine','kali','ubuntu','archlinux'):
    p=assets/(id+'.erofs')
    with p.open('rb') as f: digest=hashlib.file_digest(f,'sha256').hexdigest()
    catalog[id]={'bytes':p.stat().st_size,'sha256':digest}
    p.replace(out/p.name)
(assets/'distro-catalog.json').write_text(json.dumps(catalog,sort_keys=True))
