# Borzux OS v0.2.7 RC3 — Stabilization, account security and size

VersionCode 10, application ID `dev.madshei.unkernel`, origin `http://127.0.0.1:18765/`, unchanged pinned Unkernel kernel `v0.3.0-261208-e33fa0c`. Requires Borzux System **v0.1.3-alpha**. Source candidate, not a built or device-verified APK.

## Why RC1 failed
- Real diagnostic: `usermod: user user is currently used by process 174`.
- The pinned upstream `/usr/lib/kw/rc` starts the Wayland relay as the console user. RC1 inserted migration after this call. RC2 runs migration before it, after the initramfs mounts the persistent overlay and `/proc`.
- `web/src/boot.ts` overwrote the command line with the embedded WASM bundle after RC1 appended `kw.user`. RC2 sets the UID after that overwrite and addresses UID 1000 in both worker and inline host session paths. The actual Wayland script resolves numeric UID to its login name before `su`.
- RC1's `NOPASSWD` rule remained because migration rolled back. RC2 removes that dedicated rule after successful rename and validates sudo policy. Failed migration restores the original account and rule.
- RC1 used uncompressed EROFS; its actual artifact contained a 267280384-byte Debian image. RC2 uses LZ4HC level 12 with the same kernel, checks the image is smaller, and reads back the complete image after mount. No package is deliberately removed. Final size/boot performance are not known until CI/device testing.

## Account workflow
1. On a clean install, boot Debian and complete the initial setup wizard. Enter an unused Linux username; confirm and choose a password. Input to `passwd` is not echoed. Wait for `Migration armed`.
2. Save work and run `sudo poweroff`. Boot again from Home; do not resume an older snapshot.
3. Console login uses `/bin/login` and Debian PAM. Enter the Linux password in the console. The guest kwtty service is held until PAM opens a session; a root-owned tmpfs marker releases it. New terminal/app launches wait for the guest readiness marker.
4. Check `whoami`, `id`, `echo $HOME`, `getent passwd 1000`, `cat /proc/cmdline`. Normal guest sessions must use the chosen name with UID/GID 1000, not root.
5. Run `sudo -k`, then `sudo -n true` (must fail on migrated account), then `sudo -v` (must prompt). Verify an incorrect password fails and the right one succeeds. Test App Catalog installation via the existing admin PTY fallback.
6. If declined, the wizard records deferred state and can be reopened from Developer Mode → Account setup / recovery. Pending/failed state is not automatically re-offered. For failure: `sudo ls -la /var/lib/borzux-account` and `sudo cat /var/lib/borzux-account/migration.log` (no password output). Do not send password or shadow hashes.

The first-run bootstrap permits original `user` without a password until setup; if migration fails it retains the recovery account's previous sudo policy. This is guest login protection on cold boot, not disk encryption, a secure Android-host boundary, or a full Liquid Glass login page. An already authenticated suspended session is not relocked. Do not treat the feature as production security until the actual guest/Android tests pass.

## Build order
1. Push system source to a new `v0.1.3-alpha` branch of `madshei/borzux-system`, build in Actions. The system CI runs real ARM64 chroot migration, PAM console login and sudo authentication on a disposable copy before packing. It rejects a larger image or readback mismatch.
2. Obtain the new Artifact ID and exact ZIP SHA-256 from the successful System run. In Android repo Settings → Secrets and variables → Actions → Variables, update `BORZUX_SYSTEM_ARTIFACT_ID` and `BORZUX_SYSTEM_SHA256`. Keep existing `BORZUX_SYSTEM_TOKEN` secret. The previous v0.1.1 artifact is intentionally rejected.
3. Push Android source on `v0.2.7-rc3`; build and lint. No tokens in source. For local builds `BORZUX_SYSTEM_ZIP` may point to a downloaded ZIP, with the same digest variable.

## Local verification performed
- Android Java policy, local HTTP, crash summary, synthetic APK packager, README/guest tools, downloader, TypeScript interface fixtures: passed.
- Atomic account staging, deferral, invalid names, name conflict, failure, pending protection, boot/routing anchors and simulated migration rollback: passed.
- Real x86_64 isolated chroot using actual shadow `usermod`, `groupmod`, `visudo` and sudo policy: passed. UID/GID, Home data, audio/video/input/users/sudo groups preserved; dedicated NOPASSWD rule removed.
- Real local libpam/pam_unix with a minimal synthetic login stack and production PAM hook: wrong password rejected, correct password created root-owned readiness marker. Full Debian login stack and real ARM64 image tests are configured in CI but not run locally.
- Full Android Gradle/Vite build, actual EROFS compression/mount, Android WebView, device boot/login and graphics remain pending. The local environment lacks ARM64 runner, EROFS tools, SDK and upstream git network access.

## Unchanged/deferred
SMP, offline local assets, OPFS, application ID/origin, README preservation, single memorial sentence, drawer fixes, profiles, downloads, file transfer and existing diagnostic tools are retained from RC1. Native AudioRecord-to-ALSA streaming, full graphical login, persistent-storage grant, upgrade across older overlays, TV mode and distro manager require further work. No GitHub push has been performed.

## RC3 delta
The verified RC2 device results are retained. RC3 corrects bootstrap sudo validation, pins System v0.1.3 and styles the native login console. Full graphical authentication and biometrics are not implemented. Local fixture tests passed; the new ARM64 retry test and APK build are pending.
