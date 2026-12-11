# Borzux OS v0.2.6 Alpha — Optimization & Stability

VersionCode 8. Source package, not a compiled APK. Base: v0.2.5. App ID `dev.madshei.unkernel`, origin `http://127.0.0.1:18765/`, pinned upstream `v0.3.0-261208-e33fa0c`, Borzux System v0.1.0 artifact and SMP opt-in unchanged. No wipe or storage backend change. The account work is in the guest overlay and web runtime, so this release does not require a separate Borzux System build.

## Primary account (experimental)

Home → Appearance & identity → Configure primary Linux account. On a new installation the existing first-boot terminal setup offers the new flow. Choose an unused Linux username; confirm the rename; enter and confirm a password in the real guest PTY. The migration is staged as root and runs during the next cold boot, before console or kwtty sessions. Save work, issue `sudo poweroff`, wait for the guest to stop, and boot again. Do not resume a saved snapshot for this test.

The new flow renames `user` (UID/GID 1000), moves its home and retains UID/GID, adds the renamed account to sudo, removes the original dedicated `kw-user` rule after backing it up, and validates sudoers. The SDK's default distro sessions explicitly request UID 1000; Debian console gets `kw.user=1000`. Existing explicit-user operations remain explicit. This assumes the pinned images have UID 1000; Alpine and any other distro require their own acceptance tests. The pinned kwtty binary supports numeric account lookup; no binary/kernel rebuild was performed. Passwords are not read by JS/Android. Account DB recovery copies contain sensitive hashes and stay root-only in `/var/lib/borzux-account/recovery`; never share them.

Important: this is experimental. Before account migration, back up important files externally, keep the old APK and test on a disposable profile first. A previously created secondary account with the requested name, group or home causes refusal. There is no automatic merge/deletion of secondary accounts. Do not clear app data or manually delete either account. Other names may have been stored in app config/scripts; full migration of those references is not established. The simulated rollback is best effort; partial filesystem moves/power loss may require manual recovery. A pre-existing secondary account remains until a separate reviewed migration. The old v0.2.5 runtime should not be used to boot a renamed account without reverting the account database, as that runtime expects the fixed name `user`.

## Roadmap work and reported bugs

- App Drawer: explicit close button, tappable/pullable grabber, backdrop handling, Desktop event closes launcher, Android Back checks drawer before leaving the desktop.
- Microphone: Home → Diagnostics → Native microphone test. Explicit Android permission and foreground `AudioRecord` tests (MIC/VOICE_RECOGNITION, 48/16 kHz, mono PCM16); peak RMS and sample count only. No PCM stored. Native success diagnoses the WebView issue; it does not fix guest capture or implement a native ALSA bridge.
- Network: app-wide native RX/TX sample and Android validation state; explicit Debian mirror HTTPS check with bounded retry, user-driven; bounded retries for Borzux APT and Linux downloads. Existing upstream Wisp backend retries on new connections after closure/backoff; existing TCP streams are not transparently resumed. No new native guest networking/port forwarding. Real throughput not benchmarked.
- Optimization: Battery Saver reduces blur/shadow; memory pressure issues a throttled best-effort filesystem sync; Clean shutdown opens a real guest sudo poweroff terminal after confirmation. No forced memory resize or CPU stop, no benchmark claims.
- Crash Reporter: local last Java exception type/stack frames (no messages), last renderer event, current runtime error count; preview and copy/clear. No upload. Existing raw Runtime log and System Diagnostics remain available, review before copying. No full kernel crash dump or automatic remote reporting.
- Retain v0.2.4 downloads/transfers, v0.2.5 wallpapers/profiles, About and SMP. No Distro Manager UI yet; intended for v0.3.0 with Debian/Alpine first. System bundle remains v0.1.0; a future version can integrate account handling into base images.

## Local verification performed

- BootConfig/MemoryPolicy/ProfilePolicy/TransferPolicy Java tests, HTTP Range and isolation fixture.
- CrashSummary Java test verifies exception message/URL omitted.
- TypeScript manager/personalization against small local contract fixtures (not full upstream typecheck).
- Account wizard mocked cancellation, invalid/conflicting names, staging and password failure; bash syntax.
- Primary migration simulated guest account database and home: success, sudo group, file preservation, rollback after groupmod failure, conflict refusal. Real Linux account commands were mocked.
- Existing guest helpers, Linux download tests (mock curl), packaging and APK verifier fixtures.
- Actual pinned system ZIP verified with SHA-256 and manifest; Debian image SHA-256 `4b58c919b063a8f32219f089ef08c10cc1bad015b3ff72e662d093fcd1f36bfc`.
- New upstream patch anchors checked using GitHub against pinned ref. Full clone/build unavailable in local environment (DNS/network inaccessible; Android SDK not installed).

## Device acceptance

1. GitHub Actions: build, verify, lint. Keep previous APK and back up data. Do not uninstall or clear data.
2. Before any rename, boot existing account, verify `nproc`, `whoami`, `id`, APT, persistence marker, offline boot, app catalog, wallpaper, downloads/transfers.
3. Test Drawer: tap grabber, swipe down at top, Close apps, Android Back, Desktop, select app. Check no terminal closes unexpectedly.
4. Native microphone test and WebView microphone test separately; report both. Camera/guest sound remain separate tests.
5. Network status, explicit guest HTTPS test, download a small file; retry behavior on reconnection. No speed claim from idle counters.
6. Crash report preview/copy/clear; verify no passwords, URLs or terminal output in minimal report. Do not induce a crash on a live disk.
7. Clean shutdown and reboot; check persistence and guest kernel errors. Test battery profile and compare boot times at identical CPU/RAM.
8. On a disposable test install only, configure an unused username, set password, shut down cleanly, boot again. Verify console and new terminal, `whoami`, `id`, `echo $HOME`, `getent passwd user`, `getent passwd <name>`, `sudo -v`, `sudo apt update`, old Home marker, and desktop app installation. Confirm no unexpected root sessions. Also test conflicting name refusal. If the account does not migrate, do not delete accounts; send the error from the migration wizard/boot, with no passwords or hashes.
9. Reconfirm 2 and 8 vCPU in guest, offline Docs, OPFS persistence, and normal user execution of graphical apps. Do not declare stable before these checks.
