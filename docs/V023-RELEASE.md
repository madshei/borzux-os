# Borzux OS v0.2.3 Alpha

Base: v0.2.2 source archive. System v0.1.0, pinned kernel and Android package ID/origin unchanged. Version code 5. No system rebuild required. Existing storage must not be deleted; APK signature must match for upgrade.

## Changes
- Boot pixel art is a violet/blue B with mountain accent; source link points to Borzux OS. Normal boot replay brands the Debian welcome; kernel/raw diagnostic output retains upstream attribution. Verbose/resumed console can still show original lines.
- Docs points to bundled HTML with no external assets. Existing WM minimizes all windows when native Desktop is tapped during a running session. Dock can restore them.
- CPU >1 prompts for opt-in to WebView profile-level isolation relaxation (local origin only); detailed SAB/Worker/Atomics preflight and requested/effective counts. No guarantee of SMP. Default remains safe single-core; no bypass of actual runtime capability checks.
- Android free storage shown with existing 80% budget; RAM policy unchanged (50% available, safety reserve, maximum 4096 MiB). APT copy commands use sudo.
- About layout, Zsh, sources.list, README migration, kernel, disk origin preserved.

## Verification
Local JVM BootConfig/MemoryPolicy and HTTP fixtures, Python packager fixture (including docs and corrupted asset detection), guest tool fixture, syntax checks passed. Full pinned upstream web build, Android compilation, on-device SMP/desktop/docs and actual data retention are NOT verified here. Patch anchors fail closed if upstream source differs. No GitHub push made.

## Device acceptance
1. Back up files; sync and cleanly shut down v0.2.2. Install as update only with matching signing certificate. Do not uninstall to force it.
2. Test cold boot with airplane mode and Wi-Fi off, README and existing files. Inspect new logo/link; Docs must open offline. Tap Desktop from terminal then restore terminal from Dock.
3. Choose 2 vCPUs and Enable and boot in the explicit consent dialog. Run `nproc`, `cat /sys/devices/system/cpu/online`. If one CPU remains, send Android Home > Runtime / error log (SMP and CAPABILITIES lines) and guest System diagnostics. Do not call SMP fixed without actual nproc > 1.
4. Check About, `echo $SHELL`, `hostname`, `sudo apt update` (online), `swapon --show`.
