# SPDX-License-Identifier: MIT
import pathlib,sys,subprocess,hashlib
root=pathlib.Path(sys.argv[1]).resolve()
out=pathlib.Path(sys.argv[3]);out.mkdir()
names=[]
for line in pathlib.Path(sys.argv[2]).read_text().splitlines():
    fields=line.split()
    if fields[0]=="builtin":continue
    if len(fields)!=2 or fields[0]!="insmod":raise ValueError("Unexpected module dependency")
    p=pathlib.Path(fields[1]).resolve()
    if not p.is_relative_to(root) or not p.is_file():raise ValueError("Module path")
    name=p.name.split(".ko")[0]
    if not name.replace("_","").replace("-","").isalnum():raise ValueError("Module name")
    cmd={".zst":["zstd","-dc"],".xz":["xz","-dc"],".gz":["gzip","-dc"]}.get(p.suffix)
    data=subprocess.check_output(cmd+[str(p)]) if cmd else p.read_bytes()
    if data[:6]!=b"\x7fELF\x02\x01" or data[18:20]!=b"\xb7\x00":raise ValueError("Module ABI")
    target=f"{len(names):02d}.ko"
    (out/target).write_bytes(data);names.append(name)
    print("GUEST_MODULE",target,name,hashlib.sha256(data).hexdigest())
if not names or "erofs" not in names or "overlay" not in names or len(names)>32:raise ValueError("EROFS dependency closure")
