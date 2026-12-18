# SPDX-License-Identifier: MIT
import hashlib,json,pathlib,subprocess,sys,tempfile,zipfile,shutil,time
def digest(p):
    with open(p,"rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
archive,kernel,initrd=map(lambda p:pathlib.Path(p).resolve(),sys.argv[1:])
assert digest(archive)=="8f6eb5304f12e693187318abb5d4c716a298edf7d363d4142298ae85574c0b56"
assert digest(kernel)=="1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa"
with tempfile.TemporaryDirectory(prefix="bx-debian-boot-") as work:
    image=pathlib.Path(work)/"debian.erofs"
    with zipfile.ZipFile(archive) as z,z.open("debian.erofs") as src,image.open("xb") as dst:shutil.copyfileobj(src,dst)
    pin="935e7bbb62ecedd1e67a066923ecc9d00ee7b75c7e0c0375882b84ec98664f52"
    assert digest(image)==pin
    image.chmod(0o400)
    args=["qemu-system-aarch64","-no-user-config","-nodefaults","-machine","virt","-cpu","cortex-a57","-accel","tcg","-smp","1","-m","512M","-display","none","-monitor","none","-nic","none","-qmp","stdio","-serial","file:/proc/self/fd/2","-S","-action","reboot=reset,shutdown=poweroff,panic=exit-failure","-kernel",str(kernel),"-initrd",str(initrd),"-append","console=ttyAMA0 rdinit=/init loglevel=7 panic=0","-blockdev",json.dumps({"driver":"file","filename":str(image),"node-name":"basefile","read-only":True}),"-blockdev",json.dumps({"driver":"raw","file":"basefile","node-name":"base","read-only":True}),"-device","virtio-blk-device,drive=base"]
    with tempfile.TemporaryFile() as inp:
        inp.write(b'{"execute":"qmp_capabilities","id":"cap"}\n{"execute":"cont","id":"boot"}\n');inp.seek(0)
        phase_started_ns=time.monotonic_ns()
        p=subprocess.run(args,stdin=inp,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=180)
        phase_wall_ns=time.monotonic_ns()-phase_started_ns
    print("H3_DEBIAN_BOOT_WALL_NS",phase_wall_ns,flush=True)
    console=p.stderr.decode(errors="replace")
    print(console[-24000:])
    events=[json.loads(line) for line in p.stdout.splitlines() if line.strip()]
    assert p.returncode==0
    assert console.splitlines().count("BORZUX_DEBIAN_SHELL_OK")==1
    assert console.splitlines().count("BORZUX_H3_DEBIAN_OK")==1
    assert "BORZUX_H3_DEBIAN_FAIL" not in console and "Kernel panic" not in console
    assert not any("error" in e or e.get("event") in ("RESET","GUEST_PANICKED") for e in events)
    for ident in ("cap","boot"):assert any(e.get("id")==ident and "return" in e for e in events)
    shutdown=[e for e in events if e.get("event")=="SHUTDOWN"]
    assert len(shutdown)==1 and shutdown[0]["data"]["guest"] is True and shutdown[0]["data"]["reason"]=="guest-shutdown"
    assert digest(image)==pin
    print("H3_DEBIAN_REAL_SHELL_READONLY_PASS")
