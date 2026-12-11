#!/usr/bin/env bash
# Fetch a pinned upstream release at BUILD time, never on a user's first boot.
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
ref=$(cat upstream-ref.txt)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
src="$work/unkernel"
git clone --depth 1 --branch "$ref" https://github.com/pithings/unkernel.git "$src"
mkdir -p "$work/release"
# The release's metadata and assets are obtained via GitHub; verify the published
# digests when available. No GitHub PAT is required for public downloads.
python3 "$root/scripts/fetch-release.py" "$ref" "$work/release"
release="$work/release"
mkdir -p "$src/vendor/build/bundle" "$src/vendor/build/distro" "$src/vendor/build/gl-wasm" "$src/vendor/build/vk" "$src/web/kernel"
cp "$release/unkernel.wasm" "$src/vendor/build/bundle/unkernel.wasm"
cp "$release/unkernel.wasm" "$src/web/kernel/unkernel.wasm"
cp "$release/"*.erofs "$release/distros.json" "$src/vendor/build/distro/"
for f in virgl.mjs virgl.wasm; do if [[ -f "$release/$f" ]]; then cp "$release/$f" "$src/vendor/build/gl-wasm/"; cp "$release/$f" "$src/web/kernel/"; fi; done
if [[ -f "$release/kwvk-naga.wasm" ]]; then cp "$release/kwvk-naga.wasm" "$src/vendor/build/vk/"; cp "$release/kwvk-naga.wasm" "$src/web/kernel/"; fi
# Use the version's own web source and dependency lockfile, not a scraped live page.
cd "$src"

export KW_KERNEL_RELEASE="$ref"

echo "Pinned kernel release: $KW_KERNEL_RELEASE"

pnpm install --frozen-lockfile
pnpm build:web
# Find static browser output. Nitro may keep it under .output/public; Vite uses dist.
public=""
for p in web/.output/public web/dist/client web/dist web/.output/public/client; do
  if [[ -f "$p/index.html" ]]; then public="$p"; break; fi
done
# If a Nitro server renders the landing document, capture just that HTML during build.
if [[ -z "$public" && -d web/.output/public && -f web/.output/server/index.mjs ]]; then
  HOST=127.0.0.1 PORT=18766 node web/.output/server/index.mjs >"$work/nitro.log" 2>&1 &
  pid=$!
  for i in {1..30}; do if curl --fail --silent --show-error http://127.0.0.1:18766/ -o web/.output/public/index.html; then public=web/.output/public; break; fi; sleep 1; done
  kill "$pid" || true
  if [[ -z "$public" ]]; then cat "$work/nitro.log"; fi
fi
if [[ -z "$public" ]]; then echo 'ERROR: upstream web build has no static index.html; inspect upstream output layout' >&2; find web -maxdepth 3 -type d | head -80; exit 1; fi
cd "$root"
python3 scripts/package-runtime.py "$src/$public" "$release" "$src" "$ref" app/src/main/assets/runtime
