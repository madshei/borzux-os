# SPDX-License-Identifier: MIT
import pathlib,stat,struct,subprocess,sys,tempfile,importlib.util
spec=importlib.util.spec_from_file_location('elf_abi',pathlib.Path(__file__).with_name('elf-abi.py'))
abi=importlib.util.module_from_spec(spec);spec.loader.exec_module(abi)
image=pathlib.Path(sys.argv[1]).resolve()
distro=sys.argv[2]
with tempfile.TemporaryDirectory(prefix="bx-distro-abi-") as work:
    root=pathlib.Path(work)/"root"
    subprocess.run(["fsck.erofs","--extract="+str(root),str(image)],check=True)
    counts={}
    unreadable=[]
    for p in root.rglob("*"):
        if not stat.S_ISREG(p.lstat().st_mode): continue
        try:
            with p.open("rb") as f: h=f.read(64)
        except PermissionError:
            # Only change the mode of the disposable extracted regular file,
            # never the immutable image or a guest symlink.
            original=stat.S_IMODE(p.lstat().st_mode)
            try:
                p.chmod(original|stat.S_IRUSR)
                with p.open("rb") as f: h=f.read(64)
            finally:
                p.chmod(original)
        if h[:4]==b"\x7fELF" and len(h)>=20 and h[5] in (1,2):
            key=(h[4],h[5],struct.unpack_from("<H" if h[5]==1 else ">H",h,18)[0])
            counts[key]=counts.get(key,0)+1
    print("DISTRO_ELF_ABI_COUNTS",counts)
    print("DISTRO_ABI_SCAN_UNREADABLE",unreadable)
    assert not unreadable
    # Resolve guest absolute symlinks inside the extracted guest, never host.
    def guest_path(name):
        pending=name.split("/"); parts=[]; links=0
        while pending:
            part=pending.pop(0)
            if part in ("","."): continue
            if part=="..":
                if not parts: raise ValueError("Guest path escape")
                parts.pop(); continue
            p=root.joinpath(*parts,part)
            if p.is_symlink():
                links+=1
                if links>40: raise ValueError("Symlink loop")
                target=str(p.readlink())
                if target.startswith("/"): parts=[]
                pending=target.split("/")+pending
            else: parts.append(part)
        return root.joinpath(*parts)
    shell=guest_path("/bin/sh")
    with shell.open("rb") as f: h=f.read(64)
    if h[:6]!=b"\x7fELF\x02\x01" or struct.unpack_from("<H",h,18)[0]!=183:
        raise SystemExit("DISTRO_ARM64_SHELL_INCOMPATIBLE: do not convert or replace pinned image")
    with shell.open("rb") as f: family=abi.classify(f)
    print("DISTRO_REAL_SHELL_INTERPRETER",distro,family)
    expected={"alpine":"musl","kali":"glibc","ubuntu":"glibc","archlinux":"glibc","fedora":"glibc"}
    if distro in expected and family!=expected[distro]: raise SystemExit("Unexpected shell interpreter")
    if family not in ("glibc","musl","no-interpreter"): raise SystemExit("Unsupported guest shell ABI")
    # Inspect the real loader and direct dependencies without host execution.
    import re
    if family in ("glibc","musl"):
        loader=guest_path({"glibc":"/lib/ld-linux-aarch64.so.1","musl":"/lib/ld-musl-aarch64.so.1"}[family])
        if not stat.S_ISREG(loader.lstat().st_mode): raise SystemExit("Guest loader missing")
        with loader.open("rb") as f: lh=f.read(64)
        if lh[:7]!=b"\x7fELF\x02\x01\x01" or struct.unpack_from("<H",lh,18)[0]!=183: raise SystemExit("Guest loader ABI mismatch")
        dynamic=subprocess.check_output(["readelf","-dW",str(shell)],text=True)
        needed=re.findall(r"\(NEEDED\).*?\[([^\]]+)\]",dynamic)
        if not needed or any("/" in n for n in needed): raise SystemExit("Invalid direct dependencies")
        print("DISTRO_REAL_SHELL_NEEDED",needed)
        print("DISTRO_REAL_LOADER_ARM64_PASS",family)
    print("H3_DISTRO_ARM64_SHELL_ABI_PASS",distro)
