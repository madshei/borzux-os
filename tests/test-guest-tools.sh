#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
script="$PWD/app/src/main/assets/branding/guest-tools.sh"
sh -n "$script"
export HOME=$(mktemp -d)
trap 'rm -rf "$HOME"' EXIT
printf 'personal original\n' > "$HOME/README.md"
printf 'export BORZUX_FIXTURE=1\n' > "$HOME/.profile"
sh "$script" create
cp "$HOME/.borzux-persistence-v021" "$HOME/expected"
sh "$script" create
sh "$script" verify
cmp "$HOME/expected" "$HOME/.borzux-persistence-v021"
sh -s -- readme-auto < "$script"
sh "$script" readme-auto
[[ $(grep -c '^# BORZUX README LOGIN v0.2.1$' "$HOME/.profile") == 1 ]]
grep -q 'personal original' "$HOME/README.md"
grep -q 'export BORZUX_FIXTURE=1' "$HOME/.profile.borzux-v021.bak"
cmp "$HOME/README.borzux.md" app/src/main/assets/branding/README.md
cp "$HOME/README.borzux.md" "$HOME/expected-readme"
printf 'personal edited borzux readme\n' > "$HOME/README.borzux.md"
sh "$script" readme
sh "$HOME/.local/share/borzux/readme-login.sh"
grep -q 'personal edited borzux readme' "$HOME/README.borzux.md"
rm "$HOME/README.borzux.md"
sh "$HOME/.local/share/borzux/readme-login.sh"
cmp "$HOME/expected-readme" "$HOME/README.borzux.md"
grep -q 'In loving memory' "$HOME/README.borzux.md"
echo 'Guest tools fixture passed (temporary home; no actual guest boot or APT changes).'
sed -e "s|/sys/devices/system/cpu|$HOME/cpu|g" -e "s|/proc/asound/pcm|$HOME/pcm|g" -e 's/echo .*Kernel warnings.*$/true/' "$script" > "$HOME/report.sh"
mkdir "$HOME/cpu"
echo 0-1 > "$HOME/cpu/online"
echo 'capture 1' > "$HOME/pcm"
sh "$HOME/report.sh" report > "$HOME/report.log"
grep -Fxq 'CPU online: 0-1' "$HOME/report.log"
grep -Fxq 'capture 1' "$HOME/report.log"
