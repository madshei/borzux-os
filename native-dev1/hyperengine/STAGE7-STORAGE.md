# H3 Stage 7 — Multi-Distro & Persistence
2026-12-18 — Architecture review candidate (7.1)
Baseline: d2420c13c57b015bc253c598c7d1f410e94c2d4b

## Findings from source review
- runtime/assets.py verifies pinned System and six qualified ZIPs; EROFS
  magic is checked for the six qualified images. This does not establish
  ARM64 ELF ABI or suitability for boot under a standard Linux kernel.
- runtime/disk.mjs uses raw sparse ext4, 4/8/16 GiB, with flush tracking.
  Debian uses data.ext4; others use data-<distro>.ext4. These remain WASM-only.
- QemuBoot.java currently uses a diskless AArch64 virt machine, TCG split-wx,
  512 MiB, one CPU, no NIC, private QMP and guest-shutdown verdict.
- prepare-linux-fixture.sh selects an Ubuntu ARM64 kernel via signed apt
  metadata. Stage 6 verified Image hash
  1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa.
  Selection is not a permanent version pin. Do not silently advance it.
  Built-in versus modular VirtIO, EROFS, ext4 and overlay support is unverified.
- WASM kernel pin 5164cd981975274d0a8d585191bad15662a5eaa9 stays unchanged.

## Storage design v1 (development only)
Private app-owned directory h3-storage-v1/<distro>/, separate from WASM.
Allowlisted distro IDs: debian alpine kali ubuntu archlinux fedora void.
Immutable verified ARM64 base image, dedicated raw ext4 data image, and
manifest recording schema, engine, distro, image hashes, ABI, geometry and
kernel provenance. No shared writable image, qcow backing chain, host
filesystem passthrough, arbitrary QEMU arguments or network.
First 7.2 fixture: fresh 64 MiB raw ext4, not a production size decision.
Attach explicitly as raw VirtIO block, cache=writeback with flushes enabled,
no cache=unsafe, no discard initially. Use fixed internal filenames and
structured blockdev arguments; no user-controlled path interpolation.
Use permanent per-storage lock plus engine admission before staging.
Exclusive creation, fsync file and directory, no overwrite of existing
image; reject symlinks, hardlinks, invalid geometry and manifest mismatch.
Retain locks and quarantine on unconfirmed termination. Clean shutdown
requires guest sync/unmount, QMP guest-shutdown, exit zero and reader end.
Never treat forced stop as clean; offline read-only fsck before recovery.
No automatic repair, migration, resize or access to existing WASM disks.

## 7.1 executable gate
Host policy test verifies disjoint namespaces, fixed distro allowlist,
strict fixture geometry, immutable manifest identity, and rejection of
legacy filenames and traversal. It does not open or modify disks.
Next, inspect actual pinned ARM64 kernel configuration and modules,
and inspect ELF headers in pinned rootfs images before choosing a boot
strategy. If incompatible, report the blocker; separate signed ARM64
distro source requires explicit provenance and qualification.

## Remaining stages
7.2 VirtIO block fixture and flush verification
7.3 Debian ARM64 boot and shell
7.4 persistence across clean reboot
7.5 seven-distro matrix
7.6 Native ABI compatibility (trusted Bionic only until proven otherwise)
7.7 isolation and security
7.8 recovery and migration safety (copies only)
7.9 controlled Android integration
7.10 CI, physical device, final review

No production release or signing changes. No Stage 7 PASS until evidence.

## 7.2 candidate
Host-only disposable raw ext4 fixture, VirtIO block, guest file and directory fsync, unmount, QMP guest shutdown, offline e2fsck and marker verification. Kernel hash must match Stage 6; if the signed apt selection changes or drivers are modular, CI fails closed. Android storage and real distro boot are not yet qualified.

## 7.3 Debian ABI preflight
7.2 host CI 50219997625 emitted H3_VIRTIO_EXT4_FLUSH_PASS using the unchanged kernel. Development CI 50219997585 passed all three jobs. Before attempting real Debian boot, inspect the exact pinned System archive and extracted guest ELF architecture without executing guest code. Fail closed if /bin/sh is not AArch64. No replacement image or conversion authorized. ABI success alone is not a boot verdict; EROFS kernel support and real shell execution remain required.

## 7.3 real shell candidate
ABI CI 50220646946 verified 930 ELF files all ELF64 little-endian AArch64, including /bin/sh. Debian EROFS SHA-256 935e7bbb62ecedd1e67a066923ecc9d00ee7b75c7e0c0375882b84ec98664f52. New host QEMU test mounts this exact image read-only, executes its real shell and utilities inside guest chroot, verifies markers, QMP guest shutdown and unchanged image hash. This is a shell qualification, not full Debian init/service or interactive Android qualification. EROFS support remains subject to CI.

### Debian failure investigation
Run 50221064777 verified the exact kernel and image pins but emitted BORZUX_H3_DEBIAN_FAIL before shell success. Original fixture did not report failing syscall; root cause is not yet established. Add explicit errno, child exit status, kernel config and boot logs. Do not change image or kernel pins or weaken the verdict.

Run 50221460854 confirmed EROFS mount ENODEV after successful devtmpfs and VirtIO discovery. Candidate fix: obtain exact-version ARM64 modules via signed Ubuntu apt metadata, resolve EROFS dependency closure, record module hashes, and load only those modules inside guest PID 1 with finit_module flags zero (no forced ABI or signature bypass). Kernel and rootfs hashes remain unchanged. Module package availability, dependency closure and actual guest load are pending CI; no Android host module loading.

## 7.3 scoped host shell qualification — PASS
CI 50221773983, job 154890777569, baseline a1623121db182a364c855989ede611217b23792e.
Exact-version libcrc32c and erofs modules loaded successfully in the guest;
EROFS mount, chroot, real Debian shell and utilities, child exit 0,
unmount, guest QMP shutdown and unchanged image digest passed.
H3_DEBIAN_REAL_SHELL_READONLY_PASS. The ENODEV failure was resolved
by loading the matching EROFS dependency closure, without changing pins.
7.3 host read-only shell scope PASS; full distro init, interactive Android
shell, persistence and device qualification remain open. Next: 7.4.

## 7.4 candidate
Two independent QEMU processes use the same disposable ext4 data disk and immutable Debian base via guest overlayfs. First boot creates a user, owned file and configuration; second verifies them. Both require clean unmount, syncfs, QMP shutdown, offline fsck and unchanged base hash. Exact kernel/module version retained. Overlay module availability and actual execution pending. No existing user disk touched.

Run 50222454469 confirmed reversed VirtIO enumeration: vda 64 MiB ext4, vdb 277552 sectors EROFS. Candidate correction binds roles to fixed serials, expected geometry, kernel read-only flag and filesystem magic, failing closed before mounting on any mismatch. No pin changes. Two-boot verification pending.

## 7.4 scoped host persistence — PASS
CI 50224172725 job 154898584609: both write and read phases passed in separate QEMU processes with the same disposable ext4 disk, immutable pinned Debian EROFS, serial/geometry/magic/read-only role validation, account/file ownership/settings persistence, syncfs, clean unmount, QMP shutdown and offline fsck. Android qualification remains open. Next 7.5: Alpine first, then Kali, Ubuntu, Arch, Fedora and Void, with pinned artifacts and per-distro ABI and shell checks before persistence.

7.5 run 50224612569: Alpine and Kali pass. Fedora/Arch inventory hit unreadable extracted files; keep required shell ELF check strict and report unreadable inventory separately. Void/Ubuntu read-only fsck reported deleted inodes with zero dtime. Hypothesis: guest realtime starts at epoch zero (no RTC driver observed); instrument realtime and initialize deterministic fixture clock before writable mount. Keep fsck gate unchanged, no repair. Root cause requires CI confirmation. Kali/Void also reported skeleton copy warnings; full skeleton qualification remains open.

### 7.5 — host fixture qualification PASS (2026-12-18)

Debian: run 50224172725. Alpine, Ubuntu, Arch, Void, Fedora and Kali: run 50227048101, all six jobs successful. Exact pinned ARM64 rootfs shell, two independent boots, persisted account/file/settings, clean shutdown and offline EXT4 checks. Fixes: disposable extraction read permissions for ELF inventory; deterministic guest clock before writable mounts; read-only guest procfs for shadow account tools; private tmpfs with only guest /dev/null. Fedora diagnostic additionally checks .bash_logout content and ownership. Full skeleton metadata, full distro init/services, Android storage and physical qualification remain open. No production dispatch or migration enabled.

### 7.6 — Native compatibility (started)

Separate Android Bionic host executables from Linux guest ELF ABI. ARM64 machine alone does not establish native compatibility. Inspect PT_INTERP and dynamic dependencies; distinguish Bionic, glibc, musl and static/unknown. Fail closed for unsupported native execution; retain existing WASM production dispatch and QEMU guest path. No root, linker substitution, host library injection or arbitrary guest executable launch. Next: implement and test ELF classification against pinned rootfs and Android fixtures.

### 7.6 — scoped ABI compatibility PASS

Runs 50247173406 and 50247173464 confirm real ARM64 shell interpreter and loader in all seven pinned rootfs images; Alpine musl, other six glibc. Direct DT_NEEDED inventory and real guest shell execution verified (Debian execution in earlier 7.4). Android Bionic QEMU PIE dependency allowlist and native fixture execution were qualified in stages 3–6. This is not authorization for arbitrary guest ELF execution on Android; transitive dependency inventory and general native Linux compatibility remain unqualified. Production remains WASM-only.

### 7.7 — isolation qualification in progress

Policy tests passed in run 50246158406. Add real two-boot sibling sentinel integrity checks; these do not substitute for Android path/lease enforcement or real multi-disk isolation.

### 7.7 — host fixture isolation PASS (2026-12-18)

- Runs 50249574199 and 50249574163: seven pinned distro fixtures, fourteen real QEMU boots, clean shutdown and offline ext4 checks; separate sibling ext4 images with distinct proof files retain their SHA-256, inode and size. Sibling images are deliberately not attached to the guest.
- Run 50250441744: namespace/manifest rejection tests and independent-process host flock exclusion on a permanent inode passed. This host test is not the Android Java lease implementation.
- Runs 50250441537 and 50250441909: development and VirtIO storage workflows succeeded.

Host fixture scope is complete. Android storage admission, real device isolation and lifecycle enforcement remain open for 7.9/7.10; no production dispatch, migration or user disk changes are authorized. Next: 7.8 recovery and migration safety, using disposable fixtures only.

### 7.8 — disposable host recovery fixtures PASS

Run 50251497848 verifies read-only damaged-image inspection, unchanged source/legacy sentinel, interrupted staging, no-overwrite publication, verified copy, and paused QEMU kill. Run 50251767168 verifies normal VirtIO flush and forced QEMU termination after the guest write-start marker; offline e2fsck -fn returned 0 and image SHA-256 remained unchanged during inspection. This does not establish durability of unflushed writes, repair of arbitrary corruption, or real migration. The copy-publication fixture is not a production migration implementation. No user disk is migrated or repaired.

### 7.9 — Android integration admission

Next gate: development-only private storage namespace, permanent lease, verified base/kernel identities, exclusive staging and fail-closed admission before any QEMU disk attachment. Retain production WASM-only dispatch. Device qualification and real migration remain separate gates.


### 7.9 Android integration — scoped development PASS

Commit 39a7caeb43c04d0155e310dae9051276d4058dda; QEMU CI 50261683195 and Android development CI 50261683156: all six jobs succeeded. Actual x86_64 Android emulator logs contain H3_ANDROID_STORAGE_ISOLATION_PASS, H3_ANDROID_EXT4_PERSISTENCE_PASS and H3_ANDROID_EXT4_BOOT_PASS. This qualifies the disposable EXT4 fixture across two independent QEMU boots and six sibling sentinel files, not seven full Android distro boots. ARM64 package build and smoke passed; physical storage persistence remains unqualified. Production dispatch, migration and existing user disks remain unchanged.

### 7.10 Final qualification — OPEN

Require seven pinned distro write/read boots, Android storage lifecycle and isolation evidence, WASM regression, ARM64 physical storage qualification, and exact APK/source artifact provenance. Host fixture evidence must not be substituted for full Android distro execution. No production enablement or migration until the remaining gates pass.

#### Physical ARM64 storage fixture evidence — 2026-12-18

Developer-provided phone UI report (Android SDK 31, user build, arm64-v8a) for commit 7193394796b169098bb1fce1426433e889e22168, CI 50265238950 and 50265238938 (six successful jobs). Phone artifact 17212706944; paired source artifact 17212502307. Reported qemu_ext4, qemu_ext4_persistence, qemu_storage_isolation, qemu_storage_lifecycle, storage_lease, storage_namespace, engine_exclusion, rw_to_rx and split_wx all PASS; qmp_shutdown=guest-shutdown; instrumentation code -1. Initial diskless boot 2709 ms (not total persistence test duration).

Reported QEMU SHA256 0521bb0388d3d9f0821e543265bb9bb89178c4dc0432d72cba5dc82bb0e82c5f, kernel 1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa, initrd 49f57786db5526ffdb601dcd4595062b9fe9343c49940c192b9b76a2ed0dd1cd match CI package logs. This is developer-reported fixture execution, not hardware attestation or independent installed APK verification. Full seven-distro Android execution remains open. UI description still says diskless and should be corrected before subsequent delivery.

#### Seven-distro Android and physical Debian evidence — 2026-12-18

Run 50279388463 emitted H3_ANDROID_<DISTRO>_PERSISTENCE_PASS for Debian, Alpine, Kali, Ubuntu, Archlinux, Fedora and Void on Android x86_64. Run 50283107242 completed all nine jobs; ARM64_DEVICE_PROBE_PACKAGE_PASS and ARM64_DEVICE_DELIVERY_INPUTS_PASS. Host regression runs 50272760726 and 50272760594 passed all seven; WASM pinned regression 50272760649 passed.

Developer phone report for commit cdb3e0c73e725a8733ebe633970ba483a5152434: SDK 31 user arm64-v8a, phone_ui, qemu_debian_persistence=PASS, qemu_ext4_persistence=PASS, storage isolation/lifecycle/namespace/lease, engine exclusion, native/JNI, RW-to-RX and split W^X PASS; guest-shutdown; instrumentation -1. Initial diskless boot 2815 ms, not total distro duration. QEMU SHA256 61d9bc0d1acaa7c67ab9a7ab049bc7df754b5780e97d044c5fe759937f12c5f9 matches ARM64 CI; Debian base 935e7bbb62ecedd1e67a066923ecc9d00ee7b75c7e0c0375882b84ec98664f52 matches pinned image. Reported distro initrd 39dd8d02c76a29c2fd3adc7ae503685008779b732969d4e6e68ae1226ffe6b66 not independently matched to APK bytes. APK artifact 17220049140, SHA256 905b3eb1bef0199cad1178fa17336df80d481fbed57dbd80086b3c35593585e9; paired source 17221237150. Developer report is not hardware attestation.

7.10 execution evidence passes within fixture scope; final provenance review remains open. Android sibling sentinels are not actual sibling ext4 disks; direct fixture launch is not production coordinator admission. Six other distros have emulator, not physical-device, evidence. Full init/services, real migration, production dispatch and distribution review remain unqualified. Do not mark production ready.

### 7.10 final development fixture qualification — PASS

Independent archive inspection: downloaded artifact 17220049140; computed ZIP SHA256 491e9300abd9707fe992dc4bdd17a0996004736a263b91971a686709dff72ef9 and APK SHA256 905b3eb1bef0199cad1178fa17336df80d481fbed57dbd80086b3c35593585e9 match CI. Computed all five embedded QEMU/kernel/initrd/Debian base/Debian initrd hashes match the developer phone report exactly; Debian SHA256SUMS also matches both embedded assets. This resolves the outstanding fixture provenance check, not independent installed APK attestation. Stage 7 development fixture scope PASS; production restrictions and limitations above remain. Stage 8 performance and stability may begin without enabling production QEMU or touching existing disks.
