# SPDX-License-Identifier: MIT
import hashlib,json,pathlib,subprocess,sys,tempfile,zipfile,shutil,time
def digest(p):
    with open(p,"rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
distro=sys.argv[1]
assert distro in ("alpine","kali","ubuntu","archlinux","fedora","void")
archive,kernel,modules=map(lambda p:pathlib.Path(p).resolve(),sys.argv[2:])
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/"runtime"))
from assets import QUALIFIED
assert digest(archive)==QUALIFIED[distro]
assert digest(kernel)=="1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa"
with tempfile.TemporaryDirectory(prefix="bx-debian-boot-") as work:
    image=pathlib.Path(work)/(distro+".erofs")
    with zipfile.ZipFile(archive) as z,z.open(distro+".erofs") as src,image.open("xb") as dst:shutil.copyfileobj(src,dst)
    pin=digest(image)
    print("DISTRO_EROFS_SHA256",distro,pin,flush=True)
    with image.open("rb") as f:
        f.seek(1024)
        assert f.read(4)==bytes.fromhex("e2e1f5e0")
    size=image.stat().st_size
    assert size>0 and size%512==0
    scripts=pathlib.Path(__file__).resolve().parent
    subprocess.run([sys.executable,str(scripts/"multi-abi.py"),str(image),distro],check=True)
    init=pathlib.Path(work)/"init"
    initrd=pathlib.Path(work)/"initrd.cpio"
    subprocess.run(["aarch64-linux-gnu-gcc","-static","-O2","-Wall","-Wextra","-Werror",f"-DBASE_BYTES={size}ULL",*(["-DFEDORA_DIAGNOSTIC"] if distro=="fedora" else []),str(scripts/"multi-init.c"),"-o",str(init)],check=True)
    subprocess.run([sys.executable,str(scripts/"make-initramfs.py"),str(init),str(initrd),str(modules)],check=True)
    image.chmod(0o400)
    args=["qemu-system-aarch64","-no-user-config","-nodefaults","-machine","virt","-cpu","cortex-a57","-accel","tcg","-smp","1","-m","512M","-display","none","-monitor","none","-nic","none","-qmp","stdio","-serial","file:/proc/self/fd/2","-S","-action","reboot=reset,shutdown=poweroff,panic=exit-failure","-kernel",str(kernel),"-initrd",str(initrd),"-append","console=ttyAMA0 rdinit=/init loglevel=7 panic=0","-blockdev",json.dumps({"driver":"file","filename":str(image),"node-name":"basefile","read-only":True}),"-blockdev",json.dumps({"driver":"raw","file":"basefile","node-name":"base","read-only":True}),"-device","virtio-blk-device,drive=base,serial=BXDISTROBASE"]
    # Separate sibling disks and legacy WASM sentinel, never passed to QEMU.
    siblings=[]
    for other in ("debian","alpine","kali","ubuntu","archlinux","fedora","void","wasm"):
        if other==distro: continue
        folder=pathlib.Path(work)/"isolation"/other
        folder.mkdir(parents=True)
        sibling=folder/"guest-data.raw"
        with sibling.open("xb") as f:f.truncate(16*1024*1024)
        subprocess.run(["mkfs.ext4","-q","-F",str(sibling)],check=True)
        proof=folder/"proof.txt"
        proof.write_text("BORZUX_ISOLATION:"+other+"\n")
        subprocess.run(["debugfs","-w","-R","write "+str(proof)+" /proof.txt",str(sibling)],check=True)
        assert subprocess.check_output(["debugfs","-R","cat /proof.txt",str(sibling)],text=True)==proof.read_text()
        subprocess.run(["e2fsck","-fn",str(sibling)],check=True)
        siblings.append((sibling,digest(sibling),sibling.stat().st_ino,sibling.stat().st_size))
    disk=pathlib.Path(work)/"guest-data.raw"
    with disk.open("xb") as f:f.truncate(64*1024*1024)
    subprocess.run(["mkfs.ext4","-q","-F",str(disk)],check=True)
    identity=(disk.stat().st_ino,disk.stat().st_size)
    args+=["-blockdev",json.dumps({"driver":"file","filename":str(disk),"node-name":"datafile","cache":{"direct":False,"no-flush":False}}),"-blockdev",json.dumps({"driver":"raw","file":"datafile","node-name":"data"}),"-device","virtio-blk-device,drive=data,serial=BXDISTRODATA"]
    for phase in ("write","read"):
        args[args.index("-append")+1]="console=ttyAMA0 rdinit=/init loglevel=7 bx.phase="+phase+" panic=0"
        with tempfile.TemporaryFile() as inp:
            inp.write(b'{"execute":"qmp_capabilities","id":"cap"}\n{"execute":"cont","id":"boot"}\n');inp.seek(0)
            phase_started_ns=time.monotonic_ns()
            p=subprocess.run(args,stdin=inp,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=180)
            phase_wall_ns=time.monotonic_ns()-phase_started_ns
        print("H3_DISTRO_PHASE_WALL_NS",json.dumps({"distro":distro,"phase":phase,"wall_ns":phase_wall_ns}),flush=True)
        console=p.stderr.decode(errors="replace")
        print(console[-24000:])
        events=[json.loads(line) for line in p.stdout.splitlines() if line.strip()]
        assert p.returncode==0
        assert console.splitlines().count("BORZUX_PERSIST_"+phase.upper()+"_OK")==1
        assert console.splitlines().count("BORZUX_H3_PERSIST_OK")==1
        assert "BORZUX_H3_PERSIST_FAIL" not in console and "Kernel panic" not in console
        assert not any("error" in e or e.get("event") in ("RESET","GUEST_PANICKED") for e in events)
        for ident in ("cap","boot"):assert any(e.get("id")==ident and "return" in e for e in events)
        shutdown=[e for e in events if e.get("event")=="SHUTDOWN"]
        assert len(shutdown)==1 and shutdown[0]["data"]["guest"] is True and shutdown[0]["data"]["reason"]=="guest-shutdown"
        assert digest(image)==pin
        assert (disk.stat().st_ino,disk.stat().st_size)==identity
        subprocess.run(["e2fsck","-fn",str(disk)],check=True)
        for sibling,sha,ino,length in siblings:
            assert digest(sibling)==sha and (sibling.stat().st_ino,sibling.stat().st_size)==(ino,length)
        print("H3_STORAGE_SIBLING_UNCHANGED_PASS",distro,phase)
        print("H3_PERSIST_PHASE_PASS",phase)
    print("H3_DISTRO_PERSISTENCE_PASS",distro)
