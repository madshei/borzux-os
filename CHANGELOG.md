## v0.2.7 RC5 — Login branding, UTF-8 and suspend stability

- Retain the real Mountain B logo and remove Debian branding from the login modal only; Debian remains the bundled operating system.
- Require System v0.1.5-alpha with UTF-8 default locale and Zsh startup normalization.
- Use an adaptive 30–90 second snapshot commit budget; keep upstream transaction abort/rollback and pre-login suspend guard.
- Preserve PAM, sudo policy, offline boot, kernel and disk format. Native audio bridge is not yet implemented.
- VersionCode 13. ARM64 and Android builds and device regression tests are pending.

## v0.2.7 RC4 — Glass login dialog

- Separate modal over console with actual bundled Borzux logo, Debian branding, primary account selector, masked password and retry status.
- Require System v0.1.4: PID 1 publishes the real primary name before login, including respawns.
- Direct hvc0 input only after a real password prompt; clear field after submission; preserve existing PAM readiness and classic console fallback.
- No new passwordless policy, biometric authentication or session re-lock. Full device acceptance pending.

## v0.2.7 RC3 — Setup and login retry fixes

- Probe actual noninteractive sudo rather than `sudo -v` on the bootstrap account.
- Require System v0.1.3 with fixed-name PAM retries.
- Glass-style frame around the real login console; no new credential input.
- Document future biometric bridge; no biometric authentication enabled.

## v0.2.7 RC2 — Account security and system size

- Migrate UID 1000 before `kw/rc` starts the Wayland relay; guard against live-account mutation and retain rollback and audit logs.
- Apply `kw.user=1000` after the WASM bundle command line, and route Debian sessions by numeric UID in worker and inline modes.
- Stage requests atomically, distinguish deferred, pending and failed states, and use guest PAM login before enabling host-created guest sessions once a password is set.
- Require the v0.1.3-alpha system manifest and a smaller compressed Debian EROFS; preserve existing local boot assets and origin.
- VersionCode 10; real device tests pending.

## v0.2.7 RC — Stabilization

- System v0.1.1 integration, account setup retry, drawer gesture, automatic README, Developer Mode and 404 diagnostics.
- Native microphone streaming and device acceptance remain open.

## v0.2.6 Alpha — Optimization & Stability

- Experimental primary Debian account rename on clean boot; UID/GID 1000 retained, mandatory sudo, password entered in guest PTY, root-only recovery copy. Existing account/home conflicts refused.
- UID-based SDK session routing and console selection without replacing the bundled kernel.
- Explicit App Drawer close, handle gesture and Android Back/Desktop routing.
- Native microphone diagnostic; no audio samples stored. Actual guest microphone capture still requires device testing.
- Android app traffic sampling, guest HTTPS/Wisp connection probe, bounded APT and curl retries; existing Wisp reconnect retained.
- Local minimal Java crash/renderer summaries and runtime error count; user-initiated copy only.
- Battery profile reduced effects, best-effort filesystem sync on memory pressure, interactive clean shutdown.
- See docs/V026-RELEASE.md for safety limitations and device tests.

## v0.2.5 Alpha — Personalization & Performance

- Resource-limited CPU/RAM profiles, offline wallpaper presets, local image import and expanded glass.
- Catalog authorization and real interactive sudo fallback; retain normal-user app execution.
- Local camera/mic/speaker tests and one alternate microphone capture attempt on NotReadableError.
- Optional first-run terminal account setup; real separate personal account with optional sudo; default desktop-account migration not implemented.
- Retain v0.2.4 download and transfer managers; rate-limit-aware Maven build retry.
- See docs/V025-RELEASE.md for tests and limitations.

## v0.2.4 Alpha — Application, Download & Transfer Manager

- Retain v0.2.3 SMP, origin, system bundle, Zsh, About, boot branding and Docs.
- Native Android HTTPS DownloadManager with persisted job IDs, actual byte counts, status, manual refresh and cancellation.
- Debian Application Manager reads dpkg database, executes confirmed APT actions in guest, displays actual process output and APT status; no install simulation or automatic preinstall.
- Linux HTTPS URL downloads via curl, temporary file and atomic no-overwrite publication to ~/Downloads; cancellation and transfer history.
- Android SAF input file chooser, opt-in camera/mic permissions, explicit clipboard paste, limited guest-to-Android SAF save (32 MiB), fullscreen synchronization and nproc-based CPU status.
- Device verification pending; full backup/mount/background VM features remain future work.

## v0.2.3 Alpha

- Borzux boot pixel mark and repository link; branded replay of Debian welcome.
- Bundled offline Docs and desktop minimize action.
- Explicit SMP consent at boot and detailed preflight results; actual SMP remains device-dependent.
- Show actual free Android storage; sudo package commands.

# v0.2.2 Alpha

- Integrate pinned Borzux System artifact and verify its exact contents.
- Native dynamic RAM/disk budgets and upstream desktop limits.
- Default swap off; preserve SMP probe/fallback.
- Branded host messages and glass-inspired About.
- See `docs/V022-INTEGRATION.md` for unverified device behavior.

# Changelog

## 0.2.1-alpha — integration candidate

- Memory budget and Auto RAM, CPU selection with Worker/SAB preflight and optional local-origin WebView isolation API.
- Experimental ZRAM-off request, with manual desktop Swap OFF as the known workaround.
- Strict external boot-asset interception, offline guest option, test helpers for persistence and clean shutdown.
- Bounded diagnostics, HTTP cache revalidation and document-load timing.
- Native glass cards and conservative desktop CSS.
- Safe guest README/login-hook and Debian package commands, missing-source repair helper.
- Restored the two manual repository fixes (`KW_KERNEL_RELEASE`, `includeSubdomains="false"`); versionCode 3.
- Local fixture tests passed; Android compilation, first offline boot, SMP guest boot and device acceptance are pending.

## 0.2.0-alpha + fixes — observed working baseline

- Mountain B branding and memorial About, local packaged kernel and Debian/Alpine images.
- Fixed duplicate `.gz` resources, pinned kernel ABI, network security XML, and compressed local kernel URL.
- Reported APK build/install and Debian ARM64 boot successful; swap-off workaround, Home marker persistence after reboot, and nano installation/execution after APT sources repair.
