#!/bin/sh
# Borzux guest utilities. Run inside Debian, not in the Android host or on the developer PC.
set -eu
write_readme() {
    file="$HOME/README.borzux.md"
    if [ -e "$file" ] || [ -L "$file" ]; then
        printf 'Existing README preserved: %s\n' "$file"
        return 0
    fi
    (umask 022; set -C; cat > "$file" <<'BORZUX_README'
# Borzux OS

Beyond the Kernel

Version 0.2.7 RC6-dev2 — Created by Madshei. Powered by Unkernel.

- Desktop settings manage CPU, RAM, swap and the persistent disk.
- The kernel and base Debian image are bundled. Extra apps install on demand.
- Use Swap OFF if the ZRAM initialization fails.
- Use `sync` and a clean shutdown before leaving the VM.
- Back up your data before resetting storage or changing runtime versions.

Project: https://github.com/madshei/borzux-os
Upstream: https://github.com/pithings/unkernel

In loving memory of my brother.
BORZUX_README
    )
    printf 'Created %s\n' "$file"
}
case "${1:-report}" in
  create)
    marker="$HOME/.borzux-persistence-v021"
    if [ ! -e "$marker" ] && [ ! -L "$marker" ]; then
      (umask 077; set -C; printf 'Borzux persistence v0.2.1: %s\n' "$(date -u '+%Y-%m-%dT%H:%M:%SZ')" > "$marker")
    fi
    sync
    cat "$marker"
    echo 'Save this output; cleanly shut down, reopen, then run Verify marker.' ;;
  verify)
    marker="$HOME/.borzux-persistence-v021"
    if [ ! -f "$marker" ] || ! grep -q '^Borzux persistence v0.2.1: ' "$marker"; then echo 'FAIL: marker missing or invalid'; exit 1; fi
    cat "$marker"
    echo 'Marker exists. Compare its exact value with the original after reboot.'
    if command -v nano >/dev/null 2>&1; then nano --version | head -n 1; fi ;;
  report)
    echo '=== Kernel and CPU ==='; uname -a; nproc; cat /proc/cmdline
    for key in online present possible; do
      path="/sys/devices/system/cpu/$key"
      if [ -r "$path" ]; then printf 'CPU %s: ' "$key"; cat "$path"; fi
    done
    echo '=== ALSA capture devices (no recording) ==='
    if [ -r /proc/asound/pcm ]; then cat /proc/asound/pcm; else echo 'ALSA PCM list unavailable'; fi
    if command -v arecord >/dev/null; then arecord -l 2>&1 || echo 'Capture enumeration failed'; fi
    echo '=== Memory and swap ==='; free -m; cat /proc/swaps
    if [ -r /sys/block/zram0/disksize ]; then cat /sys/block/zram0/disksize; fi
    echo '=== Storage ==='; df -h; mount
    echo '=== Kernel warnings ==='; dmesg | grep -Ei 'error|fail|warn|oom|panic|out of memory' || true
    echo '=== APT sources (file names) ==='; ls -l /etc/apt/sources.list /etc/apt/sources.list.d 2>/dev/null || true ;;
  readme) write_readme ;;
  readme-auto)
    # Install only our own login hook, never overwrite the existing README or arbitrary user files.
    dir="$HOME/.local/share/borzux"; hook="$dir/readme-login.sh"; profile="$HOME/.profile"
    mkdir -p "$dir"
    if [ -L "$dir" ] || [ -L "$hook" ] || [ -L "$profile" ]; then echo 'Refusing to modify symlink'; exit 1; fi
    if [ ! -e "$hook" ]; then
      (umask 077; set -C; cat > "$hook" <<'BORZUX_LOGIN_HOOK'
#!/bin/sh
# BORZUX MANAGED LOGIN HOOK v0.2.1
file="$HOME/README.borzux.md"
if [ ! -e "$file" ] && [ ! -L "$file" ]; then
  (umask 022; set -C; cat > "$file" <<'BORZUX_LOGIN_README'
# Borzux OS

Beyond the Kernel

Version 0.2.7 RC6-dev2 — Created by Madshei. Powered by Unkernel.

- Desktop settings manage CPU, RAM, swap and the persistent disk.
- The kernel and base Debian image are bundled. Extra apps install on demand.
- Use Swap OFF if the ZRAM initialization fails.
- Use `sync` and a clean shutdown before leaving the VM.
- Back up your data before resetting storage or changing runtime versions.

Project: https://github.com/madshei/borzux-os
Upstream: https://github.com/pithings/unkernel

In loving memory of my brother.
BORZUX_LOGIN_README
  )
fi
BORZUX_LOGIN_HOOK
      )
    elif ! grep -Fqx '# BORZUX MANAGED LOGIN HOOK v0.2.1' "$hook"; then echo 'Existing hook preserved; inspect manually'; exit 1; fi
    if [ -e "$profile" ] && [ ! -f "$profile" ]; then echo 'Refusing non-regular profile'; exit 1; fi
    if [ ! -f "$profile" ] || ! grep -Fqx '# BORZUX README LOGIN v0.2.1' "$profile"; then
      if [ -f "$profile" ]; then
        backup="$HOME/.profile.borzux-v021.bak"
        if [ -e "$backup" ] || [ -L "$backup" ]; then echo 'Profile backup already exists; inspect manually'; exit 1; fi
        (umask 077; set -C; cat "$profile" > "$backup")
      fi
      printf '\n%s\n%s\n' '# BORZUX README LOGIN v0.2.1' '[ ! -r "$HOME/.local/share/borzux/readme-login.sh" ] || sh "$HOME/.local/share/borzux/readme-login.sh"' >> "$profile"
    fi
    write_readme
    echo 'Login hook installed. Future login shells that source ~/.profile can recreate the README if missing.' ;;
  apt-repair)
    if [ "$(id -u)" != 0 ]; then echo 'Run this in the Debian guest as root'; exit 1; fi
    if [ ! -r /etc/os-release ]; then echo 'Cannot verify distribution'; exit 1; fi
    . /etc/os-release
    if [ "${ID:-}" != debian ] || [ "${VERSION_CODENAME:-}" != trixie ]; then echo 'Only Debian trixie is supported'; exit 1; fi
    if [ ! -r /usr/share/keyrings/debian-archive-keyring.gpg ]; then echo 'Missing Debian signing keyring; repair manually'; exit 1; fi
    # Do not overwrite any configured source, including disabled or custom entries.
    for f in /etc/apt/sources.list /etc/apt/sources.list.d/*.list /etc/apt/sources.list.d/*.sources; do
      if [ -e "$f" ] || [ -L "$f" ]; then echo "Existing APT source preserved: $f"; exit 0; fi
    done
    mkdir -p /etc/apt/sources.list.d
    (umask 022; set -C; cat > /etc/apt/sources.list.d/borzux.sources <<'BORZUX_APT'
Types: deb
URIs: http://deb.debian.org/debian
Suites: trixie trixie-updates
Components: main
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg

Types: deb
URIs: http://deb.debian.org/debian-security
Suites: trixie-security
Components: main
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg
BORZUX_APT
    )
    echo 'Created signed official Debian sources. Run apt-get update to test connectivity.' ;;
  *) echo 'Unknown Borzux guest action'; exit 2 ;;
esac
