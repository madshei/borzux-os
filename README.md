# Unkernel Android — 0.1.0-alpha

Experimental Android host for the official [Unkernel](https://unkernel.dev/) runtime. The Linux kernel runs on the device as WebAssembly when the installed Android System WebView supports the required features. This is a hosted-runtime prototype, not an offline/native SDK port. Upstream code and assets are loaded from the official site, not bundled or redistributed here.

## Features and limitations
- Native Android launcher, saved RAM selection (128–4096 MiB, capped conservatively according to device RAM), network and JIT options. Documented URL parameters configure the upstream boot.
- Real upstream desktop, terminal, app catalog, and disk settings are accessible in the embedded page. Disk capacity is configured in Settings > Storage > Disk size; it is not a native Android quota. Upstream app and storage functionality is unverified on WebView.
- WebView origin storage persists across ordinary launches; do not clear application data. Blob export is not implemented. Guest networking may use the upstream proxy.
- No JavaScript-to-native privileged bridge; top-level navigation limited to HTTPS unkernel.dev. No camera/microphone permissions. No background service or independent multi-VM sessions. WebView process death may stop the kernel.
- No offline boot guarantee, custom SDK backend, native file sharing, verified GPU support, or signed release APK. Site updates can change behavior.

## Build
JDK 17, Android SDK 35, Gradle 8.9. Open in Android Studio or run `gradle :app:assembleDebug`. The GitHub Actions workflow installs the required tools and uploads the debug APK as an artifact after build and lint. No Gradle wrapper binary is bundled. Debug signing is not appropriate for a production release.

## GitHub
Create an empty repository `madshei/unkernel-android` and run from this directory:

```sh
git init -b main
git add .
git commit -m 'Initial Android runtime prototype'
git remote add origin https://github.com/madshei/unkernel-android.git
git push -u origin main
```

Authenticate locally with GitHub CLI or credential manager. Never embed a personal access token in the URL or project. In GitHub Actions select the successful Android APK run and download the Unkernel-Android-debug artifact.

## Acceptance tests (device required)
1. Update Android System WebView. Boot with 512 MiB and check JSPI in diagnostics; use `free -m` in guest to verify actual memory.
2. In upstream Settings > Storage set disk size; reboot as requested, verify with `df -h`. Create a test file and confirm it persists after orderly shutdown and relaunch.
3. Open Dock/Apps, install a supported Debian graphical app, launch it and test touch/keyboard.
4. Check network using `curl`, rotate the device, test background/foreground and low memory recovery. Do not treat successful page load as successful kernel boot.
5. Test clean shutdown before reload and document WebView version/device model. Verify data export before relying on it for important files.

## Next architecture milestone
Replace hosted page with version-pinned bundled upstream UI/SDK and assets, preserving a stable secure origin and cross-origin isolation headers as required; implement native storage/file export, verified disk sizing, lifecycle and socket backend. Review upstream MIT/GPL and third-party notices before distributing kernel binaries. See https://github.com/pithings/unkernel .

## Verification status
Only standalone BootConfig tests and static file checks have been executed in the authoring environment. Android Gradle build, device boot, graphical apps and storage persistence have not been tested there.
