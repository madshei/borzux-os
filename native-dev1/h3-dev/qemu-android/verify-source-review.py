# SPDX-License-Identifier: MIT
"""Fail closed on missing source inputs; inventory only, not legal approval."""
import hashlib
import pathlib
import sys

root=pathlib.Path(sys.argv[1])
def require(ok, message):
    if not ok: raise SystemExit(message)
def digest(path):
    h=hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024*1024), b""):
            h.update(chunk)
    return h.hexdigest()
lock=(root/"upstream/sources.lock").read_text().splitlines()
require(len(lock)==7, "Expected seven locked upstream sources")
seen=set()
for line in lock:
    name,version,url,sha=line.split()
    require(name not in seen and url.startswith("https://"), "Invalid source lock")
    seen.add(name)
    require(digest(root/"upstream"/(name+".tar"))==sha, "Source archive mismatch: "+name)
requests=(root/"provenance/source-requests.tsv").read_text().splitlines()
require(len(requests)>=4 and len(set(requests))==len(requests), "Incomplete source requests")
for line in requests:
    name,version=line.split("\t")
    package=root/"ubuntu-source"/name
    require(len(list(package.glob("*.dsc")))==1, "Missing source descriptor: "+name)
    require((package/"extracted/debian/changelog").is_file(), "Missing extracted source: "+name)
for rel in ("provenance/commit.txt","provenance/qemu-build-commands.txt",
            "provenance/qemu-buildoptions.json","provenance/qemu-elf.txt",
            "provenance/guest-runtime-packages.tsv","provenance/linux-init.map",
            "guest/linux-init.o","borzux/native-dev1/h3-dev/linux-init.c",
            "borzux/native-dev1/h3-dev/qemu-android/patch-bionic.py",
            "borzux/native-dev1/h3-shared/src/main/java/dev/borzux/engine/AndroidEngineGate.java"):
    require((root/rel).is_file() and (root/rel).stat().st_size>0, "Missing review input: "+rel)
print("H3_SOURCE_REVIEW_INPUTS_PASS")
print("LEGAL_AND_DISTRIBUTION_REVIEW_OPEN")
