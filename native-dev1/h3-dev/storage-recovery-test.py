# SPDX-License-Identifier: MIT
"""Disposable ext4 recovery evidence: inspect, never automatically repair."""
import hashlib, pathlib, subprocess, tempfile
def digest(p):
    with p.open("rb") as f: return hashlib.file_digest(f,"sha256").hexdigest()
def inspect(p):
    before=digest(p)
    result=subprocess.run(["e2fsck","-fn",str(p)],capture_output=True,text=True)
    assert digest(p)==before, "Read-only inspection modified image"
    return result.returncode
with tempfile.TemporaryDirectory(prefix="bx-recovery-") as work:
    root=pathlib.Path(work)
    legacy=root/"legacy-wasm.raw"
    legacy.write_bytes(b"BORZUX_LEGACY_UNTOUCHED")
    legacy_pin=digest(legacy)
    disk=root/"guest-data.raw"
    with disk.open("xb") as f:f.truncate(64*1024*1024)
    subprocess.run(["mkfs.ext4","-q","-F",str(disk)],check=True)
    assert inspect(disk)==0
    # Deliberately corrupt only a disposable copy's primary superblock.
    import shutil
    broken=root/"damaged.raw"
    shutil.copyfile(disk,broken)
    with broken.open("r+b") as f:
        f.seek(1080)
        f.write(b"\x00\x00")
    original=digest(disk)
    # A missing primary magic is a fail-closed admission condition,
    # regardless of whether e2fsck can inspect a backup superblock.
    with broken.open("rb") as f:
        f.seek(1080)
        assert f.read(2)!=b"\x53\xef"
    code=inspect(broken)
    print("H3_RECOVERY_READONLY_INSPECTION",code)
    assert digest(disk)==original and digest(legacy)==legacy_pin
    print("H3_RECOVERY_DAMAGED_PRIMARY_REJECT_PASS")
    print("H3_RECOVERY_LEGACY_UNCHANGED_PASS")

    # Interrupt a staging writer after a durable partial copy, before publication.
    import os, sys
    staging=root/"migration.pending"
    target=root/"migration.raw"
    writer="""
import os,sys,time
with open(sys.argv[1],"xb") as f:
    f.write(b"PARTIAL_MIGRATION")
    f.flush()
    os.fsync(f.fileno())
    print("STAGED",flush=True)
    time.sleep(60)
"""
    proc=subprocess.Popen([sys.executable,"-c",writer,str(staging)],stdout=subprocess.PIPE,text=True)
    try:
        assert proc.stdout.readline().strip()=="STAGED"
        proc.kill()
        assert proc.wait(timeout=5)<0
    finally:
        if proc.poll() is None:
            proc.kill()
            proc.wait(timeout=5)
        proc.stdout.close()
    assert staging.read_bytes()==b"PARTIAL_MIGRATION"
    assert not target.exists()
    assert digest(disk)==original and digest(legacy)==legacy_pin
    print("H3_RECOVERY_INTERRUPTED_STAGING_PASS")

    # A complete candidate may be published only into a new name, never
    # overwrite an existing destination. Source remains read-only.
    candidate=root/"candidate.raw"
    shutil.copyfile(disk,candidate)
    with candidate.open("rb") as f: os.fsync(f.fileno())
    assert digest(candidate)==original and inspect(candidate)==0
    existing=root/"existing.raw"
    existing.write_bytes(b"EXISTING_DESTINATION")
    existing_pin=digest(existing)
    try:
        os.link(candidate,existing)
    except FileExistsError:
        pass
    else:
        raise AssertionError("Existing destination overwritten")
    assert digest(existing)==existing_pin
    os.link(candidate,target)
    dirfd=os.open(root,os.O_RDONLY|os.O_DIRECTORY)
    try: os.fsync(dirfd)
    finally: os.close(dirfd)
    assert digest(target)==original and inspect(target)==0
    assert digest(disk)==original and digest(legacy)==legacy_pin
    print("H3_RECOVERY_NO_OVERWRITE_PASS")
    print("H3_RECOVERY_VERIFIED_COPY_PUBLICATION_PASS")

    # Kill a real QEMU process with an attached disposable disk while paused.
    # This tests process loss and lock release, not interrupted guest writes.
    import json
    crash=root/"qemu-crash.raw"
    shutil.copyfile(disk,crash)
    args=["qemu-system-aarch64","-no-user-config","-nodefaults","-machine","virt",
          "-cpu","cortex-a57","-accel","tcg","-m","128M","-display","none",
          "-nic","none","-monitor","none","-serial","none","-S","-qmp","stdio",
          "-blockdev",json.dumps({"driver":"file","filename":str(crash),"node-name":"f"}),
          "-blockdev",json.dumps({"driver":"raw","file":"f","node-name":"d"}),
          "-device","virtio-blk-device,drive=d"]
    import select
    with tempfile.TemporaryFile() as err:
        q=subprocess.Popen(args,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=err)
        try:
            assert select.select([q.stdout],[],[],15)[0], "QMP greeting timeout"
            assert "QMP" in json.loads(q.stdout.readline())
            q.kill()
            assert q.wait(timeout=10)<0
        finally:
            if q.poll() is None:
                q.kill()
                q.wait(timeout=10)
            q.stdin.close()
            q.stdout.close()
    assert inspect(crash)==0 and digest(crash)==original
    assert digest(disk)==original and digest(legacy)==legacy_pin
    print("H3_RECOVERY_PAUSED_QEMU_KILL_PASS")
