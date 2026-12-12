# Borzux OS v0.2.7 RC6-dev2

## RC6-dev2 • Experimental Android microphone input

Before a fresh boot, open Advanced settings → Developer Mode → Native Linux microphone (experimental). Grant Android microphone permission and boot Debian. The toggle starts off each time the Activity is created. The default capture path remains WebView. Disable the toggle and boot again to return to the default path.

Run this in Debian. The second command discards the raw audio and displays a level meter. Speak after tapping Allow once. For a missing default device, use the hardware card and device shown by the first command with -D plughw:CARD,DEVICE.

```sh
arecord -l
arecord -vv -t raw -f S16_LE -r 48000 -c 1 -d 15 >/dev/null
```

Compare quiet and speaking periods. Check the Android microphone indicator stops after capture, on Home, when backgrounded and on permission revocation. Test Deny and a subsequent new recording, plus a cold boot with the toggle off. Guest applications can retain or transmit audio they receive. Only authorize a trusted guest. If recording is interrupted, close and reopen the ALSA input.

AudioRecord requires mono 48 kHz PCM16. Each 20 ms packet is sent to the origin-restricted main frame over a dedicated WebMessage listener with at most three outstanding packets. An unresponsive receiver stops capture. Linear resampling adapts to the guest rate. The bridge does not log or save samples. Native mode never retries denial through browser capture. There is no claim of audio quality, sustained real-time throughput or hardware compatibility yet.

The build runs tests/test-mic.mjs on the patched pinned upstream source with simulated PCM, the real ring reader and the message queue. CI and device tests are still required.

## Debian accounts and device diagnostics

Build System v0.1.6-alpha first on the ARM64 workflow. Set BORZUX_SYSTEM_ARTIFACT_ID and BORZUX_SYSTEM_SHA256 in the OS repository to the new Actions artifact ID and ZIP digest, keeping the existing token secret. Then build OS v0.2.7-rc6-dev2 (versionCode 15). Keep the signing key, runtime origin and data disk. Back up before testing upgrades. Older overlays may mask image files.

After signing in with the primary account, run `borzux-users` in a Debian terminal without sudo. The Android Linux users button copies this command. Option 1 runs Debian adduser, option 2 runs sudo passwd for an existing secondary account, option 3 opens su - with the target password and option 4 changes your own password. Use lowercase account names. No automatic sudo grant or passwordless login. An account created by useradd may lack a home. Changing a password does not create one. Review locked accounts before setting a password.

Test on a disposable disk. Create a second user, verify whoami, id, pwd and echo "$HOME" inside its shell, then exit and verify the original identity. Cold boot and check borzux-users --list. Glass login, kwtty and Wayland remain bound to UID 1000. A secondary shell does not switch the desktop or provide isolation from the primary session.

In Developer tools, copy the guest diagnostics command and run it inside Debian. Compare nproc and CPU online against requested CPUs, check /proc/swaps and inspect arecord -l. Device enumeration does not record audio or confirm microphone delivery. The native input path is experimental.

Local checks used fixtures. Android build, ARM64 image, real PAM, upgrade and device behavior require CI/device verification.

## Previous release — v0.2.7 RC5

RC4 was reported working on Android 12, including a separate glass login modal and rotation. RC5 removes the Debian logo/text from the modal, retains the original app logo and PAM console integration, sets a UTF-8 default in System v0.1.5 and adapts snapshot commit timeouts. CI and device tests are pending for RC5. Native AudioRecord streaming is deferred. See [RC5 details](docs/RC5-STABILITY.md) and [authentication roadmap](docs/AUTH-ROADMAP.md).

## What changed in 0.2.1

- Retains application ID `dev.madshei.unkernel`, default WebView profile and origin `http://127.0.0.1:18765/`; versionCode 3. No deliberate disk reset, origin migration or `data=0` boot.
- Pins the source and build-time kernel release to `v0.3.0-261208-e33fa0c` (including `KW_KERNEL_RELEASE`), with compressed UP/SMP variants served from the APK if present. Standalone gzip files are stored under safe `.gz.bin` names and served through their original URL; duplicate gzip sidecars are removed. Optional renderer assets present in the release are localized and verified as well.
- Auto RAM uses Android available/total memory and a conservative reserve; default target 512 MiB. Manual presets remain subject to the budget. The app does not perform live guest memory resizing or guarantee avoidance of Android OOM.
- Requests `append=kw.zram%3D0` by default as an **experimental** swap-off mitigation. The exact pinned guest's interpretation must be verified via `/proc/cmdline` and `/proc/swaps`. The proven workaround is the upstream desktop's Swap OFF setting. The ZRAM allocator/root cause has not been fixed.
- CPU selector requests 1/2/4/8 vCPUs subject to available host threads. Before SMP boot, a local Worker tests shared WebAssembly memory; requires isolation, successful shared-memory round-trip and the SMP release asset. Otherwise requests one CPU. AndroidX WebKit 1.18.0 enables an optional, explicitly consented experimental allowlist for the local origin only, with Document-Isolation-Policy. It is not enabled by default, does not provide renderer isolation and is not retained across app reopening. A successful preflight is not a guarantee of SMP guest boot.
- Offline guest mode adds `net=0` and blocks external HTTP(S) requests seen by the app's WebView and service-worker interception hooks. External boot assets are blocked even when online. This is not a general network sandbox; test with airplane mode and Wi-Fi off. Extra apps, other distros, graphics, wallpapers and online help may need a network.
- New runtime log panel collects bounded WebView console, local server/HTTP and renderer events in process memory; no upload. Guest `dmesg` output is not necessarily captured by the WebView, so copy the guest diagnostics command for actual kernel logs. Review logs before sharing.
- ETag/content-hash revalidation for bundled assets; retains HTTP Range streaming. Records desktop document loading time, not Linux prompt/ready time. No device performance gain measured yet.
- Glass-inspired Native cards and improved optional desktop CSS; retains original upstream desktop and App Catalog instead of replacing its functionality. Full upstream redesign is not complete.
- Guest utilities copy reviewed shell commands into the Linux terminal: persistence marker, verification, diagnostics, clean shutdown, safe README and optional login hook, package commands and conservative missing-sources repair. No arbitrary guest shell bridge, no simulated install status. README hook requires one-time setup and a login shell which sources `~/.profile`; the existing upstream/personal README is not overwritten. The package panel does not yet execute commands directly or track progress.
- APT repair is opt-in, for Debian trixie only, and writes a signed official deb822 source file only if no `.list` or `.sources` exists. It never replaces existing repositories or disables signing checks. Real mirror/proxy reachability needs testing.

## Build on GitHub

Use a new branch based on the latest `v0.2-alpha`; see [CHANGELOG.md](CHANGELOG.md) and [TEST-ON-DEVICE.md](TEST-ON-DEVICE.md). Do not delete `.git` or force-push. No GitHub PAT is needed by the workflow; the built-in token is used for public release metadata only.

```sh
bash scripts/test-config.sh
python3 tests/test-package.py
bash tests/test-guest-tools.sh
bash scripts/prepare-runtime.sh
gradle --no-daemon :app:assembleDebug
python3 scripts/verify-apk.py app/build/outputs/apk/debug/app-debug.apk
gradle --no-daemon :app:lintDebug
```

The local build requires Python 3.11+, Git, curl, Node 24, pnpm 12.14.0, JDK 17, Gradle 8.9, Android SDK 35 and network access to the pinned upstream and dependency repositories. AndroidX WebKit is now pinned to 1.18.0. Check dependency/SDK compatibility in CI. The generated `app/src/main/assets/runtime/` is deliberately ignored by Git. GitHub Actions creates it, compiles, checks asset sizes and SHA-256 hashes, uploads `Borzux-OS-v0.2.7-rc5` and runs lint. The local tests in this delivery do not compile Android UI classes or run actual guest Linux; no installable APK is included.

## Upgrade and storage precautions

- Back up important Linux data before upgrading; version 0.2.1 keeps the 0.2.0 local origin but cannot guarantee persistence without a device test. Storage from the older remote-site v0.1 origin is still not automatically migrated.
- Different CI debug builds can have different signing certificates. If Android refuses an update, do not uninstall or clear storage to bypass it; test on a separate device/profile or first establish a compatible signing workflow and backup.
- The current Activity/WebView runtime is not a reliable background service. Shut the guest down cleanly before reload; file/blob export support remains limited.
- The loopback server is not a complete isolation boundary against other local apps. Do not expose it externally, use a wildcard allowlist, or use this alpha as a secure sandbox for untrusted software. Keep SMP experimental opt-in disabled unless specifically testing it.

## Attribution and redistribution

Pinned source: https://github.com/pithings/unkernel/tree/v0.3.0-261208-e33fa0c . This source includes available upstream license notices during build. Before public binary distribution, review all licenses and GPL corresponding-source requirements for the exact kernel and distro components and provide required build/source materials. This is a private testing workflow, not a finished redistribution compliance process.
