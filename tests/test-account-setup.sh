#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
s=web-patches/borzux-account.sh
bash -n "$s"
w=$(mktemp -d); trap 'rm -rf "$w"' EXIT
# Run the real wizard against a temporary state path and mocked user/password.
sed '/^setup_account$/,$d' "$s" | sed "s|/var/lib/borzux-account|$w/state|g" > "$w/function.sh"
cat > "$w/id" <<'STUB'
#!/bin/sh
case "$1" in -un) echo user;; -u) echo 1000;; esac
STUB
cat > "$w/getent" <<'STUB'
#!/bin/sh
[ "${2:-}" = borzuxexistingfixture ]
STUB
cat > "$w/sudo" <<'STUB'
#!/bin/sh
case "$1" in
 -v) echo "Unexpected sudo validation" >&2; exit 97;;
 -n) shift; [ "$1" = true ] || exit 98; [ "${FAIL_AUTH:-0}" != 1 ];;
 test) [ "$2" != -x ] || exit 0; exec "$@";;
 passwd) [ "${FAIL_PASSWD:-0}" != 1 ];;
 *) exec "$@";;
esac
STUB
chmod +x "$w/id" "$w/getent" "$w/sudo"
export PATH="$w:$PATH"
run(){ bash -c 'source "$1"; setup_account' sh "$w/function.sh"; }
if printf 'y\n' | FAIL_AUTH=1 run; then echo 'Expected bootstrap authorization failure'; exit 1; fi
[[ ! -e "$w/state/pending" ]]
printf 'n\n' | run
[[ -f "$w/state/deferred" && ! -e "$w/state/pending" ]]
printf 'y\nroot\n' | run && exit 1 || true
printf 'y\nborzuxexistingfixture\n' | run && exit 1 || true
printf 'y\nborzuxnewfixture\nn\n' | run
[[ ! -e "$w/state/pending" ]]
if printf 'y\nborzuxnewfixture\ny\n' | FAIL_PASSWD=1 run; then echo 'Expected password failure'; exit 1; fi
[[ ! -e "$w/state/pending" ]]
printf 'y\nborzuxnewfixture\ny\n' | run
[[ $(cat "$w/state/pending") == borzuxnewfixture ]]
[[ $(stat -c %a "$w/state/pending") == 600 ]]
[[ ! -e "$w/state/deferred" ]]
# A second wizard cannot overwrite an existing request.
printf 'y\nothername\ny\n' | run
[[ $(cat "$w/state/pending") == borzuxnewfixture ]]
echo 'Account wizard: validation, deferral, password failure, atomic staging and pending protection passed.'
