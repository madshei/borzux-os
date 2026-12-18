# SPDX-License-Identifier: MIT
"""Host-only disposable VirtIO fixture. No user paths or writable base."""
import hashlib, json, os, pathlib, subprocess, tempfile, sys
PIN="1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa"
kernel=pathlib.Path(sys.argv[1]).resolve()
initrd=pathlib.Path(sys.argv[2]).resolve()
with kernel.open("rb") as f:
    if hashlib.file_digest(f,"sha256").hexdigest()!=PIN:
        raise SystemExit("Stage 6 kernel pin mismatch")
with tempfile.TemporaryDirectory(prefix="bx-h3-storage-") as work:
    disk=pathlib.Path(work)/"guest-data.raw"
    with disk.open("xb") as f:
        f.truncate(64*1024*1024)
    subprocess.run(["mkfs.ext4","-q","-F",str(disk)],check=True)
    args=["qemu-system-aarch64","-no-user-config","-nodefaults","-machine","virt",
          "-cpu","cortex-a57","-accel","tcg","-smp","1","-m","512M",
          "-display","none","-monitor","none","-nic","none","-qmp","stdio",
          "-serial","file:/proc/self/fd/2","-S","-action",
          "reboot=reset,shutdown=poweroff,panic=exit-failure",
          "-kernel",str(kernel),"-initrd",str(initrd),
          "-append","console=ttyAMA0 rdinit=/init quiet panic=0",
          "-blockdev",json.dumps({"driver":"file","filename":str(disk),"node-name":"file0","cache":{"direct":False,"no-flush":False}}),
          "-blockdev",json.dumps({"driver":"raw","file":"file0","node-name":"disk0"}),
          "-device","virtio-blk-device,drive=disk0"]
    commands='{"execute":"qmp_capabilities","id":"cap"}\n{"execute":"cont","id":"boot"}\n'
    if len(sys.argv)==4 and sys.argv[3]=="crash":
        import time
        with tempfile.TemporaryFile() as inp, tempfile.TemporaryFile() as out, tempfile.TemporaryFile() as err:
            inp.write(commands.encode()); inp.seek(0)
            q=subprocess.Popen(args,stdin=inp,stdout=out,stderr=err)
            try:
                deadline=time.monotonic()+120
                while time.monotonic()<deadline:
                    if b"BORZUX_CRASH_WRITE_STARTED" in os.pread(err.fileno(),1048576,0): break
                    if q.poll() is not None: raise RuntimeError("Guest exited before crash marker")
                    time.sleep(.05)
                else: raise RuntimeError("Crash marker timeout")
                q.kill()
                assert q.wait(timeout=10)<0
            finally:
                if q.poll() is None: q.kill(); q.wait(timeout=10)
        with disk.open("rb") as f: before=hashlib.file_digest(f,"sha256").hexdigest()
        result=subprocess.run(["e2fsck","-fn",str(disk)],capture_output=True,text=True)
        print(result.stdout,result.stderr)
        with disk.open("rb") as f: assert hashlib.file_digest(f,"sha256").hexdigest()==before
        assert result.returncode in (0,4), "Unexpected inspection failure"
        print("H3_ACTIVE_GUEST_CRASH_INSPECTION_PASS",result.returncode)
        sys.exit(0)
    # Keep monitor stdin open until guest exit; communicate closes it, so
    # supply commands via a regular temporary file (EOF is not a verdict).
    with tempfile.TemporaryFile() as inp:
        inp.write(commands.encode()); inp.seek(0)
        p=subprocess.run(args,stdin=inp,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=180)
    events=[json.loads(line) for line in p.stdout.splitlines() if line.strip()]
    console=p.stderr.decode(errors="replace").splitlines()
    print(p.stderr.decode(errors="replace")[-4000:])
    assert p.returncode==0 and console.count("BORZUX_H3_STORAGE_OK")==1
    assert "BORZUX_H3_STORAGE_FAIL" not in console
    assert not any("error" in e or e.get("event") in ("RESET","GUEST_PANICKED") for e in events)
    assert any(e.get("id")=="cap" and "return" in e for e in events)
    assert any(e.get("id")=="boot" and "return" in e for e in events)
    shutdown=[e for e in events if e.get("event")=="SHUTDOWN"]
    assert len(shutdown)==1 and shutdown[0]["data"]["guest"] is True and shutdown[0]["data"]["reason"]=="guest-shutdown"
    subprocess.run(["e2fsck","-fn",str(disk)],check=True)
    marker=subprocess.check_output(["debugfs","-R","cat /marker",str(disk)])
    assert marker==b"BORZUX_STORAGE_V1\n"
    print("H3_VIRTIO_EXT4_FLUSH_PASS")
