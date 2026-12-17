#!/usr/bin/env python3
"""Stage a verified sparse EXT4 disk in private storage; never install into an app."""
import argparse
import gzip
import hashlib
import os
from pathlib import Path
import tempfile
from importlib.machinery import SourceFileLoader

validator = SourceFileLoader("borzux_backup_validator", str(Path(__file__).with_name("verify-legacy-backup.py"))).load_module()

def restore(archive, manifest, distro, base_sha256, output):
    m = validator.read_manifest(manifest, distro, base_sha256)
    output = Path(output)
    if os.path.lexists(output):
        raise FileExistsError("Output already exists; no overwrite allowed")
    if output.suffix != ".ext4":
        raise ValueError("Choose a new .ext4 output")
    h = hashlib.sha256()
    total = 0
    fd, tmp = tempfile.mkstemp(prefix=".borzux-restore-", dir=output.parent)
    try:
        with os.fdopen(fd, "wb") as target, gzip.open(archive, "rb") as source:
            while chunk := source.read(validator.CHUNK):
                if total == 0 and (len(chunk) < 4096 or chunk[1080:1082] != b"\x53\xef"):
                    raise ValueError("Invalid EXT4 superblock")
                total += len(chunk)
                if total > m["logical_bytes"]:
                    raise ValueError("Backup exceeds expected logical length")
                h.update(chunk)
                if chunk.count(0) == len(chunk):
                    target.seek(len(chunk), os.SEEK_CUR)
                else:
                    target.write(chunk)
            if total != m["logical_bytes"] or h.hexdigest() != m["disk_sha256"]:
                raise ValueError("Disk length or digest mismatch")
            target.truncate(total)
            target.flush()
            os.fsync(target.fileno())
        # Verify the staged file itself, including zero-filled sparse holes.
        with open(tmp, "rb") as f:
            actual = hashlib.file_digest(f, "sha256").hexdigest()
        if actual != m["disk_sha256"] or os.stat(tmp).st_size != total:
            raise ValueError("Staged disk verification failed")
        # Hard link publishes without replacing any pre-existing destination.
        os.link(tmp, output)
        return m
    finally:
        os.unlink(tmp)

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("archive")
    p.add_argument("manifest")
    p.add_argument("output")
    p.add_argument("--distro", required=True, choices=sorted(validator.DISTROS))
    p.add_argument("--base-sha256", required=True)
    a = p.parse_args()
    try:
        m = restore(a.archive, a.manifest, a.distro, a.base_sha256.lower(), a.output)
    except (OSError, ValueError, EOFError) as e:
        p.exit(1, f"Restore staging rejected: {e}\n")
    print("Verified staged disk:", m["distro"], m["logical_bytes"], m["disk_sha256"])
    print("Not installed into Android; keep original app and backup.")
