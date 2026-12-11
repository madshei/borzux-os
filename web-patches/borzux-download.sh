#!/bin/sh
# Arguments: validated HTTPS URL, conservative basename, pre-created unique temp path.
# Output: curl progress to stderr; completed byte count to stdout. Never overwrite.
set -eu
url=$1 name=$2 temp=$3
case "$url" in https://*) ;; *) echo 'Only HTTPS downloads are supported' >&2; exit 2;; esac
case "$name" in ''|.|..|*[!A-Za-z0-9._-]*) echo 'Invalid destination filename' >&2; exit 2;; esac
cd "$HOME/Downloads"
case "$temp" in .borzux-part-*) ;; *) exit 2;; esac
[ -f "$temp" ] && [ ! -L "$temp" ] || exit 2
trap 'rm -f -- "$temp"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM HUP
[ ! -e "$name" ] && [ ! -L "$name" ] || { echo 'Destination already exists' >&2; exit 1; }
curl --fail --location --proto '=https' --proto-redir '=https' --connect-timeout 30 --retry 2 --retry-delay 2 --retry-max-time 1800 --max-time 1800 --progress-bar --output "$temp" -- "$url"
# link fails if another process created destination while downloading.
ln -T -- "$temp" "$name"
stat -c %s -- "$name"
