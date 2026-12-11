# Borzux OS v0.2.7 RC — stabilization candidate

VersionCode 9; same Android application ID, localhost origin, and pinned upstream kernel. Requires Borzux System v0.1.1-alpha, built first. Not a verified release: full APK, real account migration, touch interaction and offline upgrade still require device tests.

## Build order
1. Push system source to a new `v0.1.1-alpha` branch of `madshei/borzux-system`, build in Actions.
2. In Android repo Settings → Secrets and variables → Actions → Variables, set `BORZUX_SYSTEM_ARTIFACT_ID` to the new numeric artifact ID and `BORZUX_SYSTEM_SHA256` to the SHA-256 digest of that exact ZIP (optional `sha256:` prefix). Keep existing `BORZUX_SYSTEM_TOKEN` secret. The old v0.1.0 artifact is intentionally rejected.
3. Push Android source on `v0.2.7-rc`, build and lint. No tokens in source. For local builds `BORZUX_SYSTEM_ZIP` may point to a downloaded ZIP, with the same digest variable.

## Changes
- Removed manual README creation buttons. System v0.1.1 creates README automatically, updates only byte-identical old shipped README and preserves modified files. Single memorial sentence in new templates and About.
- Account wizard is offered once per page when actual Debian guest username is `user`, not based on a stale browser setup flag. Developer Mode exposes recovery. The system image includes an early-init migration helper; runtime retains UID 1000 routing and stages migration before a cold boot. Existing name conflicts are refused. No automatic merge or deletion of secondary accounts. Real failure cause from v0.2.6 is not proven. Back up before testing, ideally on separate test installation.
- App drawer: additional non-passive touch handler on scrolling list, closes on a downward vertical drag from top; normal scrolling, back and explicit close remain. Device test required.
- Developer Mode hides technical panels by default; clean shutdown remains in ordinary Home.
- HTTP 404 logs include a bounded, sanitized local asset path (no query).
- Native microphone probe retained. A streaming Native AudioRecord-to-ALSA bridge is NOT implemented; WebView capture remains unresolved. No new distro selectable in this RC; existing metadata and Alpine image retained for v0.3. No new memory-pressure mechanism beyond v0.2.6 sync policy. No changes to kernel.

## Device acceptance checklist
- Record current account, disk usage and backup important files before upgrading. Do not clear application data to test upgrade.
- Build system, verify digest, build Android and lint.
- Fresh installation on test device: boot offline, choose unused username and password, clean shutdown then cold boot. Run `whoami`, `id`, `echo $HOME`, `echo $SHELL`, `sudo -v`; open another terminal and launch an installed desktop app. Confirm no fallback to root. Existing name conflict must leave both accounts intact.
- Upgrade: verify persistence marker, home files, installed packages, OPFS, README changes and customized README preservation.
- Drawer: scroll to bottom, return to top, drag down from middle of list, repeat after releasing finger and in same gesture; verify back and explicit close.
- SMP: 1/2/4/8 CPU as supported; compare nproc and online list. Check swap off and offline boot.
- Test installation consent, APT, Download Manager, file transfer, clipboard, fullscreen, wallpapers and profiles.
- Native microphone and WebView microphone tests separately; camera and speakers; do not mark microphone fixed unless guest capture succeeds.
- Developer Mode visibility, crash report privacy, 404 path log, network HTTPS, shutdown, cold boot.

## Local verification
Java policy/HTTP/crash-summary fixtures, synthetic APK packager, guest tools, downloader, TypeScript interface fixtures, account setup/migration fixtures, system session fixtures. These are not a full Android build or real guest boot. New touch handler not exercised by browser automation.
