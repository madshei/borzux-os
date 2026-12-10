# Borzux OS — Beyond the Kernel

**v0.2.0-alpha · Madshei**  
Android-hosted Linux workstation, powered by [Unkernel](https://github.com/pithings/unkernel).

![Borzux icon](app/src/main/assets/branding/borzux-icon.png)

> In loving memory of my brother.  
> Forever remembered. Never forgotten.

## What changed

- Retains the Android application ID `dev.madshei.unkernel`; version code 2.
- Mountain B branding, density-specific launcher icons, adaptive icon, dark violet native UI, About dialog, and optional desktop glass CSS.
- Native guest RAM selector, device-dependent safety cap, three memory presets, JIT and networking toggles. Other machine settings (CPU, disk, swap, etc.) and app installation use the original upstream web interface, not simulated controls.
- A build-time packager checks out a pinned Unkernel release, obtains its release assets and builds the web interface from that source. Kernel, Debian/Alpine images, and desktop output are intended to be embedded in the APK. The application serves its own bundled static files using a read-only loopback HTTP server; it does not fall back to the public website for the top-level page.
- HTTP Range support is included for distro images. The server sends isolation headers for Web Workers/SMP; actual WebView support is not guaranteed.
- Apps remain on demand; no additional app packages are preinstalled by Borzux. The official catalog and package/launch logic are retained through the upstream web build. Their behavior in the new origin is not yet verified.
- The About dialog and the supplied home README template include the approved memorial. Use Home > Copy Linux README command, paste into the Linux terminal, and execute. It creates `~/README.borzux.md` only if absent, leaving your existing README untouched. Automatic first-boot replacement is not implemented.

## Build on GitHub (first integration build)

1. Extract the source archive **into the existing repository working directory**, including `.github`. Do not delete `.git` or force-push. Preserve any unrelated changes.
2. Commit and push on a branch (recommended); see `git diff` before pushing.
3. Open Actions → **Borzux OS APK** → the latest run. Inspect `Package pinned upstream runtime`, `Build APK` and `Verify APK contains local boot assets`.
4. If they succeed, download **Borzux-OS-v0.2.0-alpha** from Artifacts. Extract the ZIP and install the APK only for testing.

The workflow requires network access to public GitHub/npm resources at build time. It does not need a personal access token. It uses the repository's built-in `github.token` only for the public release metadata request. `upstream-ref.txt` pins the upstream release. The current build is experimental: the release asset list, upstream static output and compatibility with the WebView host have not been tested end-to-end here. If upstream changes or static routes/assets are missing, the workflow may fail before producing an APK. Do not treat artifact verification as proof of a successful Linux boot.

### Local developer build

Requires Linux/macOS shell, Python 3.11+, Git, curl, Node 24, pnpm matching the upstream lockfile, Android SDK 35, JDK 17 and Gradle 8.9. The pinned upstream web build may have extra prerequisites; consult its source.

```sh
bash scripts/test-config.sh
python3 tests/test-package.py
bash scripts/prepare-runtime.sh
gradle --no-daemon :app:assembleDebug
python3 scripts/verify-apk.py app/build/outputs/apk/debug/app-debug.apk
```

Generated `app/src/main/assets/runtime/` is deliberately ignored by Git. GitHub Actions creates this directory before compiling the APK. Without that step, the native app cannot boot. A successful verify step checks the presence, lengths and SHA-256 hashes of the packaged boot files. It does not check all dynamic routes or app downloads.

## Upgrade and storage precautions

- Back up/export important Linux data from the old version before testing. Old runtime storage is scoped to `https://unkernel.dev`; this release uses `http://127.0.0.1:18765`. The old OPFS disk is not automatically migrated and will not be visible in the new origin. Do not uninstall or clear storage without a backup.
- A debug APK from a different GitHub-hosted runner may have a different signing key. An in-place upgrade requires the same signing certificate, even with the same package ID. Stable release signing is not set up in this alpha. Use a disposable test device/profile if necessary.
- Close or suspend the guest cleanly. The runtime still depends on the Activity and WebView; reliable background service, native file sharing and snapshot export are not implemented.
- The Android WebView needs JSPI, Workers and OPFS. SMP additionally needs cross-origin isolation; the Runtime diagnostics page displays these capabilities. Actual guest CPU/RAM may differ from the requested value. The loopback server serves only packaged static files, not user data. The fixed port is required for origin stability; if occupied, boot fails rather than falling back to another origin.
- The base boot assets are meant to be local. Guest apps, network services, some wallpapers/docs, other distro images or GPU support may still need external resources or additional integration. Full first boot in airplane mode has not yet been verified. Remote `.erofs` requests are intentionally blocked in the WebView's request hook; optional distro behavior needs a separate design.
- The native launcher uses a dark glass-inspired gradient; the optional CSS only enhances dialogs/menus where compatible with upstream markup, not a full upstream restyle.

## Test checklist for the first successful APK

See [TEST-ON-DEVICE.md](TEST-ON-DEVICE.md). Local tests cover configuration, static runtime packaging fixtures, the HTTP server with JVM test fixtures, and missing-file handling. They do not compile Android UI classes or boot Linux. No APK is included in this source archive.

## Upstream attribution and redistribution

The pinned version is recorded in `upstream-ref.txt`; source: https://github.com/pithings/unkernel/tree/v0.3.0-261208-e33fa0c . Upstream's page/SDK and kernel have distinct licenses, and the Linux distro contains packages under their own licenses. The packager retains available `LICENSE`, `LICENSE-MIT`, and `THIRD-PARTY.md` files from the exact checkout. A link and notices alone may not satisfy corresponding-source requirements for binary redistribution. Before distributing publicly, review GPL and other licenses, provide corresponding source/build scripts for the exact shipped binaries (including distro components as required), and publish the relevant notices. This is a private testing build workflow, not a completed redistribution compliance process.
