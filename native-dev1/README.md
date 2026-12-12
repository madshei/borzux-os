# Borzux Native • 0.3.0 dev2

The Android module remains in native-dev1/ so it can build from the existing project. This branch builds dev2 of dev.borzux.lab (versionCode 2) separately from RC6. Installing over dev1 requires matching signing keys. GitHub-hosted debug builds may use different keys. Uninstalling or clearing data removes this app's private disk. Keep important files elsewhere.

## Storage and power

The first boot expands the embedded Unkernel KWSPARS1 seed to a sparse 4 GiB EXT4 image in noBackupFilesDir. The host opens /dev/wda read-only and the guest mounts /dev/wdb at /data. Only written blocks occupy physical space. Deleting files inside Linux may not return space to Android. A Java file lock prevents concurrent boots. Wrong-sized disks or an invalid EXT4 magic number stop boot without replacing the disk. These checks do not repair damaged filesystems. The app does not import RC6 data.

At an idle shell choose Power → Power off. This types sync && sudo -n poweroff in the guest. Wait for Clean shutdown before closing. If sudo needs authentication the noninteractive request fails. Do not enter credentials in this line console. Sync alone requests a guest flush. Background sync and Activity teardown are best effort and cannot guarantee data survival after a forced stop. Android can kill the process without warning. The console is a line display with basic cursor controls, not a full terminal emulator.

## Device test

Boot with 512 MiB. Run the first group, shut down cleanly, select 384 MiB and boot again. Run the second group. Check that the marker survived, the requested memory changed and the prompt does not repeat the first character.

```sh
df -h /data /
echo dev2 > ~/native-check
free -m
# After clean shutdown and a new boot
cat ~/native-check
free -m
```

App PSS estimates Android process memory separately from Linux free. 256 through 1024 MiB are selectable subject to an Android memory check. One CPU, offline guest, no desktop or microphone yet. The initial account has bootstrap privileges. Use only for testing.

## Build and verification

The native-dev2 workflow fetches System ZIP 16619926008 and verifies its SHA-256. It pins Unkernel e33fa0cd7c874eda0f3d586eb58832b14ccea7b1 and runs two real guest boots on Linux before building the APK. For local builds run SYSTEM_ZIP=/absolute/path/system.zip bash runtime/build.sh then gradle --no-daemon :app:assembleDebug :app:lintDebug. Use Node 24, Python 3.11+, JDK 17, Gradle 8.9 and Android SDK 35. The host tests only use a temporary directory. They do not prove Android behavior.

The Linux fixture can print a sudo hostname lookup warning because the pinned guest has no mapping for borzux. The shutdown assertion checks the EXT4 read-only transition and halt. The build remains experimental. Review licenses and corresponding source obligations before distribution.

- https://github.com/pithings/unkernel/tree/e33fa0cd7c874eda0f3d586eb58832b14ccea7b1
- https://github.com/madshei/borzux-system/actions/runs/48981794190
- https://github.com/caoccao/Javet/tree/6.0.2
