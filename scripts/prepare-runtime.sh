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
if [[ "$ref" != "v0.3.0-261208-e33fa0c" ]]; then echo 'System bundle requires the pinned ABI-compatible upstream'; exit 1; fi
bundle=${BORZUX_SYSTEM_ZIP:-$work/system.zip}
if [[ ! -f "$bundle" ]]; then
  artifact=${BORZUX_SYSTEM_ARTIFACT_ID:?Set BORZUX_SYSTEM_ARTIFACT_ID to the v0.1.6 artifact ID}
  [[ "$artifact" =~ ^[0-9]+$ ]] || { echo "Invalid artifact ID" >&2; exit 1; }
  GH_TOKEN="${BORZUX_SYSTEM_TOKEN:-${GH_TOKEN:-}}" gh api "repos/madshei/borzux-system/actions/artifacts/$artifact/zip" > "$bundle" || { echo "Cannot download pinned system artifact. Check expiry and configure BORZUX_SYSTEM_TOKEN with Actions read on borzux-system." >&2; exit 1; }
fi
python3 "$root/scripts/import-system.py" "$bundle" "$work/release"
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
# Explicit local inputs win over the release selector (which otherwise ignores
# vendor/build on CI). The pinned checkout still defines the matching ABI.
export KW_KERNEL="$src/vendor/build/bundle/unkernel.wasm"
export KW_DISTROS="$src/vendor/build/distro"
echo "Pinned kernel release: $KW_KERNEL_RELEASE"
# Record the exact upstream swap/CPU options for debugging without editing the kernel.
git grep -n -m 5 -e "kw.zram" -e "kw-zram" -- web guest | head -80 || true
python3 "$root/scripts/patch-upstream.py" "$src"
python3 "$root/scripts/patch-mic.py" "$src"
node "$root/tests/test-mic.mjs" "$src"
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
