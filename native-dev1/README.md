# Borzux Native • 0.3.0 dev3 + dev4

Build from the native-dev3-4 branch. The module path stays native-dev1. The workflow retains System 0.1.6 (artifact 16619926008) and the original Unkernel commit. Native Node/V8 runs locally without WebView.

## Install

Borzux-Preview34 uses dev.borzux.lab.preview34 with a separate empty disk. Use it alongside dev2 when signing keys differ. Borzux-Native-dev3-4 uses dev.borzux.lab, version code 4. Never uninstall a populated guest to resolve a signing conflict. The four optional Actions secrets BX_STORE_B64 (base64 keystore), BX_STORE_PASSWORD, BX_KEY_ALIAS and BX_KEY_PASSWORD enable owner signing for the standard debug APK. Keep your key and credentials private. A new key cannot update a previous build signed with a different key. With no configured keystore CI uses its temporary debug key.

## Device checks

Tap the configuration bar before boot. Start with two CPUs, 768 MiB and direct network enabled for trusted workloads. The network defaults off at app launch. Check CPU online a few seconds after the prompt, then use Tools to prepare commands. Inspect them and press Send. Use only a trusted guest. Direct sockets can reach LAN devices. There is no inbound forwarding. Node uses host IPv4 DNS and TCP/UDP. Guest APT uses the image's signed Debian sources. This early guest has privileged initial setup and a line console. Avoid private credentials.

```sh
nproc
cat /sys/devices/system/cpu/online
df -h /data
getent ahostsv4 deb.debian.org
sudo -n apt-get update
sudo -n apt-get install -y hello
hello
```

At the idle prompt choose Power → Power off. Wait for Clean shutdown. Boot with networking disabled. Check that hello still runs and that /sys/class/net/eth0 is absent. On a worker error return to one CPU. The operating system may kill the host under memory pressure. UI CPU percent covers the Android process and can exceed 100% across cores. PSS and disk allocation are approximate MiB. CPU threads are host worker counts; use nproc and sysfs to verify guest availability.

New disks can be 4, 8 or 16 GiB. Existing disks keep their size. The sparse file grows with use and does not reserve free space. Clearing data or uninstalling deletes it. A lock prevents concurrent boot. Sync before leaving. Background sync cannot guarantee survival of an abrupt kill. The hostname alias is provided via the direct resolver only. Offline sudo may warn about hostname resolution. No graphics, microphone, multi-user desktop or network port forwarding in this native build.

## Reproduction

Build with Node 24, Python 3.11+, e2fsprogs, JDK 17, Gradle 8.9 and Android SDK 35. From the module, set SYSTEM_ZIP to the original Actions ZIP and run bash runtime/build.sh then gradle --no-daemon :app:assembleDebug :app:lintDebug. Set TEST_APT=1 and TEST_SEEDS=1 to include the CI integration checks. These run in disposable images. The APT check uses a temporary list with the official Debian trixie main HTTPS repository and leaves signature checks enabled. Device performance and network behavior require Android tests.

- https://github.com/pithings/unkernel/tree/e33fa0cd7c874eda0f3d586eb58832b14ccea7b1
- https://github.com/madshei/borzux-system/actions/runs/48981794190
- https://github.com/caoccao/Javet/tree/6.0.2
