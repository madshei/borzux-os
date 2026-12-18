#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Collect exact, signed-index source packages and provenance for review only.
# No binary/artifact upload. Missing versions are failures, not substituted.
set -euo pipefail
review="${BX_SOURCE_REVIEW_DIR:?}"
cd "${GITHUB_WORKSPACE:?}"
test -d "$review/upstream"
test -f "$review/provenance/guest-kernel-control.txt"
mkdir -p "$review/ubuntu-source" "$review/borzux" "$review/provenance"
git rev-parse HEAD > "$review/provenance/commit.txt"
git archive HEAD native-dev1/h3-dev native-dev1/h3-android-probe native-dev1/h3-shared native-dev1/build.gradle native-dev1/settings.gradle native-dev1/gradle.properties native-dev1/tests .github/workflows/h3-qemu-port.yml | tar -xf - -C "$review/borzux"
# Keep exact archive digests and avoid trusting an unsigned third-party mirror.
lists="$(mktemp -d "$RUNNER_TEMP/source-index.XXXXXXXX")"
mkdir -p "$lists/lists/partial"
cat > "$lists/source.list" <<'EOF'
deb-src [signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] https://archive.ubuntu.com/ubuntu noble main
deb-src [signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] https://archive.ubuntu.com/ubuntu noble-updates main
deb-src [signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] https://security.ubuntu.com/ubuntu noble-security main
EOF
opts=(-o "Dir::Etc::sourcelist=$lists/source.list" -o Dir::Etc::sourceparts=- -o "Dir::State::lists=$lists/lists")
apt-get "${opts[@]}" update
python3 - "$review" <<'PY' > "$review/provenance/source-requests.tsv"
import pathlib, re, sys
p=pathlib.Path(sys.argv[1])/"provenance"
control={}
for line in (p/"guest-kernel-control.txt").read_text().splitlines():
    if line and not line[0].isspace() and ":" in line:
        k,v=line.split(":",1); control[k]=v.strip()
version=control["Version"]
source=control.get("Source","linux")
m=re.fullmatch(r"([a-z0-9.+-]+)(?: \(([^()]+)\))?",source)
if not m: raise SystemExit("Unrecognized kernel source field")
name,source_version=m[1],m[2] or version
if name not in ("linux","linux-signed"): raise SystemExit("Unexpected generic kernel source")
requests={(name,source_version),("linux",version)}
for line in (p/"guest-runtime-packages.tsv").read_text().splitlines():
    binary,version,source,source_version=line.split("\t")
    if not source or not source_version: raise SystemExit("Missing source metadata")
    requests.add((source,source_version))
    upstream=re.sub(r"cross[0-9]+$", "", version)
    if upstream == version: raise SystemExit("Unknown cross package version mapping")
    if binary.startswith("libc6"):
        requests.add(("glibc",upstream))
    elif binary.startswith("libgcc-"):
        match=re.fullmatch(r"libgcc-([0-9]+)-dev-arm64-cross",binary)
        if not match: raise SystemExit("Unexpected GCC runtime package")
        requests.add(("gcc-"+match[1],upstream))
    else: raise SystemExit("Unexpected runtime package")
for name,version in sorted(requests):
    if not re.fullmatch(r"[a-z0-9.+-]+",name) or not re.fullmatch(r"[A-Za-z0-9.+:~_-]+",version):
        raise SystemExit("Invalid source request")
    print(name+"\t"+version)
PY
while IFS=$'\t' read -r name version; do
    target="$review/ubuntu-source/$name"
    mkdir -p "$target"
    (
        cd "$target"
        apt-get "${opts[@]}" source --download-only --only-source "$name=$version"
        test "$(find . -maxdepth 1 -name '*.dsc' | wc -l)" -eq 1
        # apt verifies against the authenticated Sources index; dpkg-source
        # verifies the archive checksums and extracts the source for review.
        dpkg-source -x ./*.dsc "$target/extracted"
        test -f "$target/extracted/debian/changelog"
        actual="$(dpkg-parsechangelog -l "$target/extracted/debian/changelog" -S Version)"
        test "$actual" = "$version"
        test "$(dpkg-parsechangelog -l "$target/extracted/debian/changelog" -S Source)" = "$name"
        echo "EXACT_UBUNTU_SOURCE_PASS $name $version"
    )
done < "$review/provenance/source-requests.tsv"
# NDK toolchain notice and version inventory; not a claim of license approval.
ndk="${ANDROID_HOME:?}/ndk/27.2.12479018"
cp "$ndk/source.properties" "$review/provenance/ndk-source.properties"
for file in "$ndk"/NOTICE*; do
    if [[ -f "$file" ]]; then cp "$file" "$review/provenance/"; fi
done
python3 "$GITHUB_WORKSPACE/native-dev1/h3-dev/qemu-android/verify-source-review.py" "$review"
