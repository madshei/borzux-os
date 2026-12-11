#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
script="$PWD/web-patches/borzux-account.sh"
bash -n "$script"
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
# Run only the setup function, with a stubbed guest command set. Never create
# accounts or change passwords on the build runner.
sed '/^setup_account ||/,$d' "$script" > "$work/function.sh"
cat > "$work/sudo" <<'STUB'
#!/bin/sh
printf '%s\n' "$*" >> "$TEST_LOG"
if [ "$1" = passwd ] && [ "${FAIL_PASSWD:-0}" = 1 ]; then exit 1; fi
STUB
cat > "$work/getent" <<'STUB'
#!/bin/sh
[ "${2:-}" = borzuxexistingfixture ]
STUB
printf '#!/bin/sh\nexit 0\n' > "$work/sync"
chmod +x "$work/sudo" "$work/getent" "$work/sync"
export PATH="$work:$PATH" TEST_LOG="$work/log"
run(){ bash -c 'source "$1"; setup_account' sh "$work/function.sh"; }
printf 'n\n' | run
[[ ! -e "$TEST_LOG" ]]
printf 'y\nFixture\nroot\n' | run && exit 1 || true
[[ ! -e "$TEST_LOG" ]]
printf 'y\nFixture\nborzuxexistingfixture\n' | run && exit 1 || true
[[ ! -e "$TEST_LOG" ]]
printf 'y\nFixture\nborzuxnewfixture\ny\nn\n' | run
[[ ! -e "$TEST_LOG" ]]
printf 'y\nFixture\nborzuxnewfixture\ny\ny\nn\n' | run
grep -Fx 'useradd --create-home --user-group --shell /usr/bin/zsh --comment Fixture -- borzuxnewfixture' "$TEST_LOG"
grep -Fx 'passwd borzuxnewfixture' "$TEST_LOG"
grep -Fx 'usermod -aG sudo -- borzuxnewfixture' "$TEST_LOG"
rm "$TEST_LOG"
printf 'y\nFixture\nborzuxsecondfixture\nn\ny\nn\n' | run
! grep -q '^usermod ' "$TEST_LOG"
rm "$TEST_LOG"
export FAIL_PASSWD=1
printf 'y\nFixture\nborzuxthirdfixture\ny\ny\n' | run && exit 1 || true
! grep -q '^usermod ' "$TEST_LOG"
echo 'Account setup mocked-command tests passed; no real user or password changed.'
