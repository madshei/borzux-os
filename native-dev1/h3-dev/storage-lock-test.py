# SPDX-License-Identifier: MIT
"""Host-only permanent inode lease test; never touches installed guest data."""
import fcntl, os, pathlib, subprocess, sys, tempfile
child = """
import fcntl, os, sys
fd=os.open(sys.argv[1],os.O_RDWR|os.O_NOFOLLOW)
try:
    fcntl.flock(fd,fcntl.LOCK_EX|fcntl.LOCK_NB)
except BlockingIOError:
    sys.exit(73)
sys.exit(0)
"""
with tempfile.TemporaryDirectory() as work:
    lock=pathlib.Path(work)/"guest.lock"
    fd=os.open(lock,os.O_CREAT|os.O_EXCL|os.O_RDWR|os.O_NOFOLLOW,0o600)
    inode=os.fstat(fd).st_ino
    try:
        fcntl.flock(fd,fcntl.LOCK_EX|fcntl.LOCK_NB)
        assert subprocess.run([sys.executable,"-c",child,str(lock)]).returncode==73
        assert lock.stat().st_ino==inode
    finally:
        os.close(fd)
    assert subprocess.run([sys.executable,"-c",child,str(lock)]).returncode==0
    assert lock.stat().st_ino==inode
    print("H3_HOST_STORAGE_LOCK_EXCLUSION_PASS")
