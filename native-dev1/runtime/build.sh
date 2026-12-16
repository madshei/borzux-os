#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
assets="$PWD/app/src/main/assets"
if [[ -z "${SYSTEM_ZIP:-}" ]];then
  SYSTEM_ZIP="$work/system.zip"
  gh api repos/madshei/borzux-system/actions/artifacts/16619926008/zip > "$SYSTEM_ZIP"
fi
python3 runtime/assets.py "$SYSTEM_ZIP" "$assets"
git clone --depth 1 --branch v0.3.0-261208-e33fa0c https://github.com/madshei/borzux-kernel.git "$work/up"
test "$(git -C "$work/up" rev-parse HEAD)" = e33fa0cd7c874eda0f3d586eb58832b14ccea7b1
rev=8e3f188f0163b652e8c899bc47aae5ba66cfce45
git init -q "$work/omz"
git -C "$work/omz" fetch -q --depth=1 https://github.com/ohmyzsh/ohmyzsh.git "$rev"
git -C "$work/omz" archive --format=tar.gz "$rev" > "$work/omz.tar.gz"
rm -f "$assets/desktop.bin" "$assets/aurora.png" "$assets/apps.tsv"
python3 runtime/shell-image.py "$assets/shell.bin" "$work/omz.tar.gz"
python3 runtime/seeds.py "$assets"
cp runtime/{host,interactive,console,disk,platform}.mjs "$work/up/"
cp hyperengine/engine.mjs "$work/up/"
npx --yes esbuild@0.25.12 "$work/up/host.mjs" --bundle --platform=node --format=cjs --target=node24 --outfile="$assets/host.cjs"
npx --yes esbuild@0.25.12 "$work/up/js/node/cpu-entry.ts" --bundle --platform=node --format=cjs --target=node24 --outfile="$assets/cpu.cjs"
node runtime/check.mjs "$assets/host.cjs" "$assets"
