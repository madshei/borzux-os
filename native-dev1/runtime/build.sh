#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
assets="$PWD/app/src/main/assets"
if [[ -z "${SYSTEM_ZIP:-}" ]];then
  SYSTEM_ZIP="$work/system.zip"
  gh api repos/madshei/borzux-system/actions/artifacts/16976005154/zip > "$SYSTEM_ZIP"
fi
qualified="${QUALIFIED_DIR:-$work/qualified}"
mkdir -p "$qualified"
if [[ -z "${QUALIFIED_DIR:-}" ]];then
 gh api repos/madshei/borzux-system/actions/artifacts/16988730759/zip > "$qualified/alpine.zip"
 gh api repos/madshei/borzux-system/actions/artifacts/16994517688/zip > "$qualified/kali.zip"
 gh api repos/madshei/borzux-system/actions/artifacts/16994517827/zip > "$qualified/ubuntu.zip"
 gh api repos/madshei/borzux-system/actions/artifacts/17006785170/zip > "$qualified/archlinux.zip"
 gh api repos/madshei/borzux-system/actions/artifacts/17038624766/zip > "$qualified/fedora.zip"
 gh api repos/madshei/borzux-system/actions/artifacts/17054585606/zip > "$qualified/void.zip"
fi
python3 runtime/assets.py "$SYSTEM_ZIP" "$assets" "$qualified"
git init -q "$work/up"
git -C "$work/up" fetch -q --depth=1 https://github.com/madshei/borzux-kernel.git 5164cd981975274d0a8d585191bad15662a5eaa9
git -C "$work/up" checkout -q --detach FETCH_HEAD
test "$(git -C "$work/up" rev-parse HEAD)" = 5164cd981975274d0a8d585191bad15662a5eaa9
rev=8e3f188f0163b652e8c899bc47aae5ba66cfce45
git init -q "$work/omz"
git -C "$work/omz" fetch -q --depth=1 https://github.com/ohmyzsh/ohmyzsh.git "$rev"
git -C "$work/omz" archive --format=tar.gz "$rev" > "$work/omz.tar.gz"
rm -f "$assets/desktop.bin" "$assets/aurora.png" "$assets/apps.tsv"
python3 runtime/shell-image.py "$assets/shell.bin" "$work/omz.tar.gz"
python3 runtime/seeds.py "$assets"
cp runtime/{host,interactive,console,disk,platform}.mjs "$work/up/"
cp hyperengine/{engine,distros,coordinator}.mjs "$work/up/"
npx --yes esbuild@0.25.12 "$work/up/host.mjs" --bundle --platform=node --format=cjs --target=node24 --outfile="$assets/host.cjs"
npx --yes esbuild@0.25.12 "$work/up/js/node/cpu-entry.ts" --bundle --platform=node --format=cjs --target=node24 --outfile="$assets/cpu.cjs"
node runtime/check.mjs "$assets/host.cjs" "$assets"

node runtime/check-alpine.mjs "$assets/host.cjs" "$assets"

for distro in kali ubuntu archlinux fedora void; do node runtime/check-alpine.mjs "$assets/host.cjs" "$assets" "$distro"; done

if [[ "${TEST_FEDORA:-0}" == 1 ]]; then node runtime/check-fedora-performance.mjs "$assets/host.cjs" "$assets"; fi

if [[ "${TEST_H22_MATRIX:-0}" == 1 ]]; then
 for distro in debian alpine kali ubuntu archlinux fedora void; do
  node runtime/check-h22-matrix.mjs "$assets/host.cjs" "$assets" "$distro"
 done
fi

if [[ "${TEST_H3_UNIFIED:-0}" == 1 ]]; then
 node h3-dev/check-unified-runtime.mjs "$assets/host.cjs" "$assets"
fi

python3 runtime/modular.py "$assets" "$PWD/distro-images"
