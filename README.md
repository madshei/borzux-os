# Borzux OS v0.2.6 Alpha

See [v0.2.6 release notes and device tests](docs/V026-RELEASE.md). VersionCode 8. Experimental UID-preserving primary account migration (cold boot), mandatory sudo membership, drawer navigation, Native AudioRecord diagnostic, bounded network retries and network status, local crash summaries, reduced-effects battery profile and clean shutdown. Existing account conflicts are refused; no automatic secondary-account merge. Kernel and pinned Borzux System v0.1.0 remain unchanged. Back up before migration; full APK/device tests are pending.


The older release notes below are historical.

# Borzux OS v0.2.4 Alpha

See [v0.2.4 release notes and device tests](docs/V024-RELEASE.md). The user tested eight online CPUs on v0.2.3; its SMP opt-in, kernel, system artifact, application ID and storage origin are unchanged. Version code is 6.

This alpha adds a real Android Download Manager, a Debian Application Manager with actual dpkg/APT output, HTTPS downloads inside Linux, SAF file selection and guest export (32 MiB per file), Android clipboard paste, media permission handling and synchronized fullscreen. No new packages are bundled. Android-managed downloads use host networking independently of guest networking. Test media, file transfer and fullscreen on the device; full Android build has not been run locally.

> Older version notes below are historical. The current build imports the pinned Borzux System Actions artifact (16516828709); if needed configure `BORZUX_SYSTEM_TOKEN` with read access to that repository's Actions, not in source. Use `v0.2.5-alpha` as the base for `v0.2.6-alpha`.

> **v0.2.2 Alpha:** See [integration notes](docs/V022-INTEGRATION.md) for the current system bundle, limits, CI authentication and acceptance tests. Historical v0.2.1 notes below are retained for context.

# Borzux OS — Beyond the Kernel

**v0.2.1-alpha · Madshei**  
Android-hosted Linux workstation, powered by [Unkernel](https://github.com/pithings/unkernel).

![Borzux icon](app/src/main/assets/branding/borzux-icon.png)

> In loving memory of my brother.  
> Forever remembered. Never forgotten.

## Status

The previous 0.2.0 alpha (with the local-kernel and build fixes) was reported to boot Debian 13 on Android 12. A 512 MiB guest with swap disabled was reported healthy, a Home file survived a reboot, and nano was installed and executed after the developer created the missing APT sources list. Those are device observations for 0.2.0, **not** tests of this 0.2.1 build.

This revision reconstructs the known 0.2.0 source and fixes from the delivered archives. The live private repository was not retrieved. Review changes against the latest branch before pushing.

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

The local build requires Python 3.11+, Git, curl, Node 24, pnpm 12.14.0, JDK 17, Gradle 8.9, Android SDK 35 and network access to the pinned upstream and dependency repositories. AndroidX WebKit is now pinned to 1.18.0. Check dependency/SDK compatibility in CI. The generated `app/src/main/assets/runtime/` is deliberately ignored by Git. GitHub Actions creates it, compiles, checks asset sizes and SHA-256 hashes, uploads `Borzux-OS-v0.2.4-alpha` and runs lint. The local tests in this delivery do not compile Android UI classes or run actual guest Linux; no installable APK is included.

## Upgrade and storage precautions

- Back up important Linux data before upgrading; version 0.2.1 keeps the 0.2.0 local origin but cannot guarantee persistence without a device test. Storage from the older remote-site v0.1 origin is still not automatically migrated.
- Different CI debug builds can have different signing certificates. If Android refuses an update, do not uninstall or clear storage to bypass it; test on a separate device/profile or first establish a compatible signing workflow and backup.
- The current Activity/WebView runtime is not a reliable background service. Shut the guest down cleanly before reload; file/blob export support remains limited.
- The loopback server is not a complete isolation boundary against other local apps. Do not expose it externally, use a wildcard allowlist, or use this alpha as a secure sandbox for untrusted software. Keep SMP experimental opt-in disabled unless specifically testing it.

## Attribution and redistribution

Pinned source: https://github.com/pithings/unkernel/tree/v0.3.0-261208-e33fa0c . This source includes available upstream license notices during build. Before public binary distribution, review all licenses and GPL corresponding-source requirements for the exact kernel and distro components and provide required build/source materials. This is a private testing workflow, not a finished redistribution compliance process.
