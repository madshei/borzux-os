# v0.2.6 device checks

See [current acceptance tests](docs/V026-RELEASE.md#device-acceptance). Test account migration only after a verified backup.

# v0.2.5 device checks

See [current acceptance tests](docs/V025-RELEASE.md#device-acceptance). Prior version tests below remain regression tests.

# Current device acceptance: v0.2.4 Alpha

See [v0.2.4 release checklist](docs/V024-RELEASE.md#device-acceptance-checklist). The earlier checklist below is historical.

# Borzux OS 0.2.1 — device acceptance, in order

A checked test means the actual 0.2.1 APK passed on a device. Prior 0.2.0 success is not a substitute. Back up files first; retain the old working APK and do not clear application data. A fresh-profile first-boot test must be done on a separate test profile/device if necessary. Record device, Android/WebView version, artifact/commit and complete logs (review them for secrets).

## Gate 0 — CI and upgrade
- [ ] Build, Verify APK, Upload APK and Android lint succeed. Check `SMP asset bundled:` in verifier output. The new AndroidX dependency must resolve with the existing SDK/toolchain.
- [ ] Install the APK using the same signing certificate for in-place upgrades; if not possible, do not uninstall the existing app without a verified backup.
- [ ] Verify Mountain B launcher icon, name, About memorial, original catalog and version 0.2.1.

## Gate 1 — critical: persistence and offline boot
1. Start with one CPU, RAM 512 MiB if host budget permits, experimental SMP off, desktop Swap OFF. Leave networking on initially to verify the baseline.
2. In native Home > Diagnostics, copy Create persistence marker, paste into the Linux terminal, record the exact timestamped marker. An existing `~/borzux-test.txt` from 0.2.0 should remain if upgrading in-place.
3. Run `sync && poweroff` in Linux (or use upstream clean Shutdown); wait until the guest has stopped. Close the app. In Android enable airplane mode and explicitly switch Wi-Fi off. Open the app, switch Guest networking OFF, then boot.
4. [ ] The actual terminal prompt appears with internet unavailable, not merely the desktop document. `uname -a`, `cat /etc/os-release`, `free -m`, `nproc`, `df -h` execute. Capture upstream System diagnostics: kernel and Debian URLs must both be local `127.0.0.1:18765`.
5. [ ] Paste Verify marker after reboot. Compare exact contents with the saved marker; verify `nano --version` (if installed before shutdown). Repeat after a clean guest shutdown plus Android force-stop, then after rebooting Android. Never force-stop while disk writes are active for this acceptance test.
6. [ ] If available, repeat a first launch on a clean test profile with networking physically disconnected. This tests that no previously downloaded/cached data was required.

## Gate 2 — ZRAM and RAM
- [ ] Verify boot with the new Request ZRAM off toggle ON and desktop Swap OFF at 512 MiB. Record:
  ```sh
  cat /proc/cmdline
  free -m
  cat /proc/swaps
  cat /sys/block/zram0/disksize
  dmesg | grep -Ei 'error|fail|warn|oom|panic|out of memory' || true
  ```
- [ ] Confirm the guest actually sees the expected parameter and no active swap or allocation warning. If parameter is ignored/duplicated or boot fails, turn native request OFF and retain upstream Swap OFF; send the full log. Do not claim a root-cause ZRAM fix. Testing enabled ZRAM or altered sizes requires separate controlled investigation of the pinned init script/allocator.
- [ ] Auto RAM recommendation and manual Eco/Balanced/Performance reflect current Android available memory. Reopen Home when other apps use RAM; do not intentionally stress or exhaust the phone. Lower guest allocation if needed. Confirm guest free -m corresponds to the requested RAM (minus reservations). No live memory resize expected.

## Gate 3 — multicore
- [ ] Baseline `nproc` = 1.
- [ ] Select 2 vCPUs with experimental switch OFF, cleanly reboot. If shared-memory probe fails, expect one CPU and an explicit fallback reason in Runtime log; capture it.
- [ ] Optional: after reading the security warning, enable experimental local-origin shared memory, select 2 vCPUs, cleanly reboot. Confirm `crossOriginIsolated`, SAB, successful Worker round-trip and requested/effective CPUs in log. In Linux run `nproc` and `cat /proc/cpuinfo`; only nproc=2 plus usable shell counts as actual 2-CPU guest success. Repeat with 4 only after 2 is stable. If failure or boot hangs, restart with 1 CPU and experiment OFF. Never weaken policies globally.

## Gate 4 — diagnostics and performance
- [ ] Native Runtime log opens, can copy/clear, and includes HTTP/renderer errors and timings when present. Paste guest report command for actual `dmesg`; console capture is not equivalent to full kernel log.
- [ ] Compare three cold and three warm boots on the same settings. Record desktop-document time from Runtime log, actual guest-ready time from upstream diagnostics and HTTP served/revalidated counts. No performance target until measured; ETag 304 is not by itself a faster guest boot.

## Gate 5 — UI, README, package manager
- [ ] Native cards and switches usable in portrait/landscape, at large font sizes; optional glass toggle changes upstream compatible semantic dialogs/menus without breaking controls. Reopen native and desktop settings; verify disk size, swap, JIT, App Catalog unchanged.
- [ ] Create README command preserves existing README and creates README.borzux.md. Login hook setup must be explicitly pasted once; verify profile backup, one marker line after rerun, and correct README after a login shell. Do not delete a personal README to test; use a test home/profile.
- [ ] With internet restored and Guest networking ON, run `apt-get update`; check existing `/etc/apt/sources.list` and `.d` filenames. Use Repair missing Debian sources only if truly absent; it is conservative and will skip existing sources. Do not disable signature validation.
- [ ] Install nano or htop through the provided copied command; check `dpkg-query -W nano`, run nano, cleanly reboot and verify it remains installed. Test remove only a disposable package. Upstream graphical catalog: install a lightweight app, open and verify touch/keyboard. Native app manager does not yet have direct execution or progress integration.

Do not merge to main or claim a stable release until critical gates pass. Send the first failed CI step or the actual guest log and runtime log; never send PATs or signing keys.
