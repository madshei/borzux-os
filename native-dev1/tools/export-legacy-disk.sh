#!/usr/bin/env bash
# Read-only export of a stopped legacy debuggable Borzux installation.
set -euo pipefail
umask 077
if [[ $# != 3 ]]; then
  echo "Usage: bash export-legacy-disk.sh ADB_SERIAL DISTRO NEW_BACKUP.ext4.gz" >&2
  exit 2
fi
serial="$1"; distro="$2"; out="$3"
case "$distro" in
  debian) disk=data.ext4 ;;
  alpine|kali|ubuntu|archlinux|fedora|void) disk="data-$distro.ext4" ;;
  *) echo "Unsupported distribution" >&2; exit 2 ;;
esac
[[ "$out" == *.ext4.gz && ! -e "$out" && ! -L "$out" ]] || {
  echo "Choose a new .ext4.gz output file; existing files are not overwritten" >&2; exit 2;
}
package=dev.borzux.lab
remote="no_backup/$disk"
a=(adb -s "$serial")
remote_check() {
  local result
  result="$("${a[@]}" shell "if pidof $package >/dev/null 2>&1; then echo RUNNING; else echo STOPPED; fi" | tr -d '\r')"
  [[ "$result" == STOPPED ]] || { echo "Cleanly power off the guest and stop Borzux before exporting" >&2; return 1; }
}
remote_hash() {
  local result
  result="$("${a[@]}" shell run-as "$package" sha256sum "$remote" | tr -d '\r')"
  [[ "$result" =~ ^([0-9a-f]{64})[[:space:]] ]] || { echo "Cannot read source hash" >&2; return 1; }
  printf '%s\n' "${BASH_REMATCH[1]}"
}
remote_check
size="$("${a[@]}" shell run-as "$package" stat -c %s "$remote" | tr -d '\r')"
case "$size" in 4294967296|8589934592|17179869184) ;; *) echo "Unexpected disk geometry: $size" >&2; exit 1 ;; esac
before="$(remote_hash)"
tmp="$(mktemp "${out}.partial.XXXXXX")"
trap 'rm -f -- "$tmp"' EXIT
echo "Exporting $distro ($size logical bytes); source remains untouched." >&2
"${a[@]}" exec-out run-as "$package" cat "$remote" | gzip -1 > "$tmp"
# Verify the full logical length, ext4 magic and digest without a 4-16 GiB
# intermediate file. Python reads the gzip stream in bounded chunks.
python3 - "$tmp" "$size" "$before" <<'PY'
import gzip, hashlib, sys
p, size, expected = sys.argv[1:]
h = hashlib.sha256()
total = 0
with gzip.open(p, "rb") as f:
    first = f.read(4096)
    if first[1080:1082] != b"\x53\xef":
        raise SystemExit("Invalid EXT4 superblock")
    h.update(first)
    total += len(first)
    while chunk := f.read(1024 * 1024):
        total += len(chunk)
        if total > int(size):
            raise SystemExit("Unexpected backup length")
        h.update(chunk)
if total != int(size) or h.hexdigest() != expected:
    raise SystemExit("Backup verification failed")
print("Verified logical bytes:", total)
print("Verified SHA-256:", h.hexdigest())
PY
remote_check
after="$(remote_hash)"
[[ "$before" == "$after" ]] || { echo "Source changed; backup rejected" >&2; exit 1; }
# Atomic no-clobber publication in the same directory.
ln -- "$tmp" "$out"
echo "Verified backup: $out"
echo "Keep original app and backup. Restore is a separate, unqualified operation."
