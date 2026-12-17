# SPDX-License-Identifier: MIT
"""Create paired source and APK artifacts for the isolated developer test."""
import hashlib
import pathlib
import shutil
import sys
import tarfile
import zipfile

review, apk, manifest, output = (pathlib.Path(x).resolve() for x in sys.argv[1:5])
run, commit = sys.argv[5:7]
def digest(p):
    h=hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda:f.read(1024*1024),b""): h.update(chunk)
    return h.hexdigest()
def require(ok,msg):
    if not ok: raise SystemExit(msg)
require((review/"provenance/commit.txt").read_text().strip()==commit,"Source commit mismatch")
require((review/"relink/link-command.txt").is_file(),"Missing relink command")
require(any((review/"relink").rglob("*.o")),"Missing relink objects")
require(any((review/"relink").rglob("*.a")),"Missing relink archives")
notices=review/"notices"
notices.mkdir(exist_ok=True)
names={"copying","copying.lib","license","licence","license.txt","licence.txt","copyright","notice","notice.txt","gpl","bsd"}
for line in (review/"upstream/sources.lock").read_text().splitlines():
    name,version,url,sha=line.split()
    archive=review/"upstream"/(name+".tar")
    require(digest(archive)==sha,"Source hash mismatch "+name)
    found=0
    with tarfile.open(archive,"r:*") as t:
        for member in t:
            parts=pathlib.PurePosixPath(member.name).parts
            if (not member.isfile() or not parts or ".." in parts or parts[0]=="/" or
                member.size>4*1024*1024 or parts[-1].lower() not in names and
                not parts[-1].lower().startswith(("copying.","license.","licence."))):
                continue
            target=notices/name/pathlib.Path(*parts)
            target.parent.mkdir(parents=True,exist_ok=True)
            with t.extractfile(member) as f, target.open("wb") as out: shutil.copyfileobj(f,out)
            found+=1
    require(found>0,"No license notice found in "+name)
    print("SOURCE_LICENSE_NOTICES_COLLECTED",name,found)
for package in (review/"ubuntu-source").iterdir():
    extracted=package/"extracted"
    for relative in ("COPYING","COPYING.LIB","LICENSE","debian/copyright","debian.master/copyright"):
        path=extracted/relative
        if path.is_file():
            target=notices/"ubuntu"/package.name/relative
            target.parent.mkdir(parents=True,exist_ok=True)
            shutil.copy2(path,target)
# Exact source archive files already contain the original license texts.
phone=output/"phone"
sources=output/"sources"
phone.mkdir(parents=True,exist_ok=False)
sources.mkdir(parents=True,exist_ok=False)
apk_name="Borzux-H3-ARM64-Probe.apk"
source_name="Borzux-H3-ARM64-Corresponding-Source.tar.gz"
shutil.copy2(apk,phone/apk_name)
shutil.copy2(manifest,phone/"fixture-sha256.txt")
# Exclude redundant extracted Ubuntu trees; exact .dsc and source tarballs remain.
with tarfile.open(sources/source_name,"w:gz",compresslevel=3) as t:
    def keep(info):
        if info.name.startswith("source-review/ubuntu-source/") and "extracted" in pathlib.PurePosixPath(info.name).parts: return None
        return info
    t.add(review,arcname="source-review",filter=keep)
apk_hash=digest(phone/apk_name)
source_hash=digest(sources/source_name)
summary=f"Commit: {commit}\nCI run: {run}\nAPK SHA-256: {apk_hash}\nSource bundle SHA-256: {source_hash}\n"
readme=(
    "Borzux H3 ARM64 physical-device developer probe. Not a production release.\n"+summary+
    "Both artifacts are available from the same Actions run:\n"
    f"https://github.com/madshei/borzux-os/actions/runs/{run}\n"
    "Source artifact: borzux-h3-arm64-corresponding-source. "
    "It includes original source archives, exact Ubuntu source packages, "
    "Borzux probe/build scripts, license notices, and tested QEMU relink inputs.\n"
    "QEMU is GPLv2 as a whole; individual components retain their licenses. "
    "No restrictions on lawful modification or relinking are imposed. "
    "See notices and original source licenses.\n"
    "To test: install only dev.borzux.h3probe (do not replace Main/Test), "
    "open Borzux H3 Probe, select Run ARM64 Native & QEMU Test, keep it open, "
    "then Copy report. Do not send device serials.\n"
    "No root, no SELinux change, no network permission. "
    "Physical execution is not proven until a real device report is verified.\n"
)
(phone/"README.txt").write_text(readme)
(sources/"README.txt").write_text(readme)
(phone/"SHA256SUMS").write_text(f"{apk_hash}  {apk_name}\n")
(sources/"SHA256SUMS").write_text(f"{source_hash}  {source_name}\n")
shutil.copy2(review/"borzux/native-dev1/h3-dev/qemu-android/verify-device-report.py",phone/"verify-device-report.py")
print("ARM64_DEVICE_DELIVERY_INPUTS_PASS",apk_hash,source_hash)
