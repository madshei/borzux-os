#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
s=web-patches/borzux-account.sh
bash -n "$s"
w=$(mktemp -d); trap 'rm -rf "$w"' EXIT
sed '/^setup_account$/,$d' "$s" > "$w/function.sh"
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
printf '%s\n' "$*" >> "$TEST_LOG"
case "$1" in
 test) exit 1;;
 passwd) [ "${FAIL_PASSWD:-0}" != 1 ];;
 tee) cat >/dev/null;;
esac
STUB
chmod +x "$w/id" "$w/getent" "$w/sudo"
export PATH="$w:$PATH" TEST_LOG="$w/log"
run(){ bash -c 'source "$1"; setup_account' sh "$w/function.sh"; }
printf 'n\n' | run
printf 'y\nroot\n' | run && exit 1 || true
printf 'y\nborzuxexistingfixture\n' | run && exit 1 || true
printf 'y\nborzuxnewfixture\nn\n' | run
[[ ! -e "$TEST_LOG" ]]
awk '/^#!\/bin\/bash$/{n++} n==2{if($0=="MIGRATE")exit;print}' "$s" > "$w/migrate.sh"
bash -n "$w/migrate.sh"
grep -Fq 'usermod -aG sudo "$name"' "$w/migrate.sh"
grep -Fq 'usermod -l "$name"' "$w/migrate.sh"
printf 'y\nborzuxnewfixture\ny\n' | run
grep -Fxq 'passwd user' "$TEST_LOG"
grep -Fxq 'tee /var/lib/borzux-account/pending' "$TEST_LOG"
rm "$TEST_LOG"
if printf 'y\nborzuxnewfixture\ny\n' | FAIL_PASSWD=1 run; then echo 'Expected password failure'; exit 1; fi
! grep -q '^tee ' "$TEST_LOG"
echo 'Account validation, staging, password failure and migration syntax passed; no real accounts changed.' 
