#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
# Recover only an exact locked upstream source; never extract the bundle.
import hashlib
import pathlib
import tarfile
import zipfile
import sys

PIXMAN_SHA = "d09c44ebc3bd5bee7021c79f922fe8fb2fb57f7320f55e97ff9914d2346a591c"
BUNDLE = "Borzux-H3-ARM64-Corresponding-Source.tar.gz"
MEMBER = "source-review/upstream/pixman.tar"
LIMIT = 16 * 1024 * 1024

def recover(archive, target, expected_zip):
    with open(archive, "rb") as f:
        if hashlib.file_digest(f, "sha256").hexdigest() != expected_zip:
            raise ValueError("Source artifact ZIP digest mismatch")
    with zipfile.ZipFile(archive) as z:
        if z.namelist().count(BUNDLE) != 1:
            raise ValueError("Missing or duplicate source bundle")
        result = None
        with z.open(BUNDLE) as source, tarfile.open(fileobj=source, mode="r|gz") as t:
            for entry in t:
                if entry.name != MEMBER:
                    continue
                if result is not None or not entry.isfile() or not 0 < entry.size <= LIMIT:
                    raise ValueError("Invalid or duplicate Pixman archive")
                with t.extractfile(entry) as f:
                    result = f.read(LIMIT + 1)
        if result is None or hashlib.sha256(result).hexdigest() != PIXMAN_SHA:
            raise ValueError("Pinned Pixman digest mismatch")
        with open(target, "xb") as f:
            f.write(result)

if __name__ == "__main__":
    recover(pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2]),
            "5fd313b526739bae61eaa987faa0c079f18c4e547f50835f32f67cf8abe42917")
    print("PINNED_PIXMAN_RECOVERY_PASS")
