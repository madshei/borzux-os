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
git clone --depth 1 --branch v0.3.0-261208-e33fa0c https://github.com/pithings/unkernel.git "$work/up"
test "$(git -C "$work/up" rev-parse HEAD)" = e33fa0cd7c874eda0f3d586eb58832b14ccea7b1
python3 runtime/desktop.py "$assets/desktop.bin"
python3 runtime/seeds.py "$assets"
cp runtime/{host,console,disk,platform,keyboard}.mjs "$work/up/"
npx --yes esbuild@0.25.12 "$work/up/host.mjs" --bundle --platform=node --format=cjs --target=node24 --outfile="$assets/host.cjs"
npx --yes esbuild@0.25.12 "$work/up/js/node/cpu-entry.ts" --bundle --platform=node --format=cjs --target=node24 --outfile="$assets/cpu.cjs"
node runtime/check.mjs "$assets/host.cjs" "$assets"
