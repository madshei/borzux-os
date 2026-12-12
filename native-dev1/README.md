# Borzux Native • 0.3.0 dev1

This standalone Android application boots a disposable Linux console using Javet Node/V8, JSPI and the existing Unkernel UP WebAssembly kernel. There is no WebView, browser permission, localhost server, OPFS or network permission in its app code. Only native-dev1/ is built by the included workflow. Older Android files in the parent checkout belong to RC6 and are outside the build. The separate dev.borzux.lab package never opens the RC6 app's data.

## Install the source on a new branch

From a clean checkout of madshei/borzux-os at v0.2.7-rc6-dev2, create branch native-dev1. Extract the archive at the repository root, including the hidden .github directory. The sole existing file replaced on that branch is .github/workflows/android.yml. Commit that workflow and the native-dev1 directory together. Push the branch. Keep the existing BORZUX_SYSTEM_TOKEN with read access to System Actions. Avoid merging this workflow over the RC6 branch.

The workflow checks System artifact 16619926008 against its exact SHA-256, extracts the read-only Debian EROFS and uniprocessor kernel, pins upstream commit e33fa0cd7c874eda0f3d586eb58832b14ccea7b1 and bundles the kernel host. Artifact expiration was reported as 2027-01-11 UTC. Archive the original Actions ZIP before expiration. For a local build run the commands below from this directory with Node 24, Python 3.11+, JDK 17, Gradle 8.9, Android SDK 35 and access to build dependencies.

```bash
SYSTEM_ZIP=/absolute/path/to/Borzux-System-v0.1.6-alpha.zip bash runtime/build.sh
gradle --no-daemon :app:assembleDebug :app:lintDebug
python3 runtime/verify.py app/build/outputs/apk/debug/app-debug.apk
```

## Acceptance on Android

Install the native debug APK alongside RC6 on an ARM64 Android 10+ phone. Tap Boot. The app copies about 147 MiB of assets to private storage and requests 512 MiB of guest RAM. Confirm JSPI OK, Linux boot output and BX_READY after the shell reports the kernel, ARM architecture, UID and Debian version. Type a short command such as pwd and tap Send, then test Ctrl+C and Stop. Test a second boot. A successful CI Linux smoke test alone does not establish Android compatibility.

This is a simple line console with limited control sequence handling. It automatically answers 0 only at the bundled Zsh first-use wizard and sends version checks at the fresh prompt. Commands use the guest's fresh user account with the image's initial privileges. Do not use secrets or untrusted code. Stop discards the session. There is no writable data disk, account migration, graphical desktop, audio, guest network, SMP or suspend support yet. The app does not import RC6 accounts. A process crash in the embedded engine can end the app. Launch RC6-dev2 again at any time.

## Provenance and local evidence

The tested Linux host used Node 24.24.0 and the pinned core TypeScript source without a browser. Two source-host smoke runs passed. The bundled CJS build, Javet runtime and Android APK still require CI and device tests. See HOST-TEST.txt. No generated kernel, root filesystem, Javet library or upstream source tree is redistributed in this source patch. Before distributing an APK review third-party licenses and corresponding source obligations for Unkernel, Linux, Debian and Javet.

- https://github.com/pithings/unkernel/tree/e33fa0cd7c874eda0f3d586eb58832b14ccea7b1
- https://github.com/madshei/borzux-system/actions/runs/48981794190
- https://github.com/caoccao/Javet/tree/6.0.2
