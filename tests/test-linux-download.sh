#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
script=$PWD/web-patches/borzux-download.sh
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
export HOME="$work/home"; mkdir -p "$HOME/Downloads" "$work/bin"
# curl is mocked: test actual publication and failure handling, not connectivity.
cat > "$work/bin/curl" <<'MOCK'
#!/bin/sh
set -eu
out=
while [ "$#" -gt 0 ]; do
 case "$1" in --output) out=$2; shift 2;; *) shift;; esac
done
printf 'borzux' > "$out"
if [ "${MOCK_FAIL:-0}" = 1 ]; then exit 22; fi
if [ "${MOCK_RACE:-0}" = 1 ]; then mkdir race; fi
MOCK
chmod +x "$work/bin/curl"; export PATH="$work/bin:$PATH"
makepart(){ (cd "$HOME/Downloads" && mktemp .borzux-part-XXXXXXXX); }
part=$(makepart); test "$(sh "$script" https://example.org/file demo.txt "$part")" = 6
[[ $(cat "$HOME/Downloads/demo.txt") = borzux && ! -e "$HOME/Downloads/$part" ]]
part=$(makepart); if sh "$script" https://example.org/file demo.txt "$part"; then exit 1; fi
[[ $(cat "$HOME/Downloads/demo.txt") = borzux && ! -e "$HOME/Downloads/$part" ]]
part=$(makepart); if MOCK_FAIL=1 sh "$script" https://example.org/file failed.txt "$part"; then exit 1; fi
[[ ! -e "$HOME/Downloads/failed.txt" && ! -e "$HOME/Downloads/$part" ]]
part=$(makepart); if MOCK_RACE=1 sh "$script" https://example.org/file race "$part"; then exit 1; fi
[[ -d "$HOME/Downloads/race" && -z $(ls -A "$HOME/Downloads/race") && ! -e "$HOME/Downloads/$part" ]]
part=$(makepart); if sh "$script" http://example.org/file nope.txt "$part"; then exit 1; fi
part=$(makepart); if sh "$script" https://example.org/file '../escape' "$part"; then exit 1; fi
[[ ! -e "$HOME/escape" ]]
echo 'Guest downloader fixture: success, no overwrite, curl failure, destination race and invalid inputs passed'
