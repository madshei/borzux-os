# Borzux OS v0.2.2 Alpha — integration notes

## System provenance
- Borzux System v0.1.0-alpha, Actions run 48774150763, artifact 16516828709.
- Archive SHA256: `0fa82aeb93c8db8ac1d69b09ad7142f3c7acf3331379a457e6f80c3285aab576`.
- Debian EROFS: 267276288 bytes; SHA256 `4b58c919b063a8f32219f089ef08c10cc1bad015b3ff72e662d093fcd1f36bfc`.
- Upstream ref unchanged: `v0.3.0-261208-e33fa0c`, ABI 6. No kernel rebuild.
- Import verifies archive and each manifest entry, regenerates image size/hash, preserves embedded image ID. Explicit local Vite inputs prevent use of original remote Debian. Hashed distro URL aliases avoid duplicate EROFS copies. APK verification requires the custom system manifest.
- System artifact expires 2027-01-10. Build needs access to it; if GitHub's built-in token cannot read the other repository's artifact, add repository Actions secret `BORZUX_SYSTEM_TOKEN` with read access to that repository's Actions. Local builds can set `BORZUX_SYSTEM_ZIP` to the exact downloaded ZIP. Do not commit credentials. A pinned release asset would be preferable for long-term builds.

## Resource and UI changes
- Native RAM cap: half available host RAM, subject to safety reserve and existing 4096 MiB runtime ceiling. Recomputed before boot. Disk cap: 80% free internal storage, subject to browser quota, 4 GiB minimum and 1024 GiB upstream ceiling. Existing virtual disks are never shrunk. CPU count is requested up to host/16 limit; actual SMP requires the WebView capability probe and may fall back to one CPU.
- Swap defaults off (`swap=0`); this avoids the observed failure but is not a kernel ZRAM fix.
- Branded host boot banner, web title and diagnostics; glass-inspired native About. Guest's original kernel messages are preserved. The original guest welcome line remains in the upstream base; changing it requires a future system-layer change. Existing overlays may mask system defaults.
- Custom system archive includes Debian configuration, zsh and Oh My Zsh according to its manifest. Verify login, README migration, hostname, repositories and theme on the device; old user modifications are not blindly overwritten.

## Validation
Passed locally: Java boot/resource tests, HTTP range/alias tests, synthetic packager tests, guest tool tests in temporary HOME, exact system ZIP and per-file hashes, actual system binary packaging against synthetic web output and synthetic ZIP with `--require-system`. This is not a compiled Android APK. Actual Vite build, Android build/lint, SMP, guest startup, upgrade/persistence and offline boot remain acceptance tests.

## Acceptance order
1. Back up guest data; keep existing package ID, origin, and signing key. Do not uninstall or clear storage to force an upgrade.
2. Build CI, confirm `--require-system` succeeds. Install on test device or upgrade with matching signing certificate.
3. Clean shutdown, airplane-mode cold boot. Check `cat /etc/hostname`, `getent passwd "$USER"`, `echo "$SHELL"`, `ps -p $$ -o comm=`, `cat /etc/apt/sources.list`, `ls -l ~/README*`, and `cat /proc/swaps`.
4. Check existing files, APT and package state, then marker across restart. Test disk growth on disposable data only. Reconnect network and test `apt update` and application installation.
5. Request 2 cores and inspect capability probe and `grep -c '^processor' /proc/cpuinfo`; do not infer SMP from the selected value. Record actual RAM with `free -m`, filesystem with `df -h`.
