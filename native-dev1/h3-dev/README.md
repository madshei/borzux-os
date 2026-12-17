# H3.0 / H3.1 — first execution slice

Baseline: H2.2 Build 105, commit 44888a0afe79bd7f5319afcb7bd66fd887ad85dd.
This isolated development branch does not trigger the Android preview release workflow.

## What is implemented

- A trusted fixed-workload native C executable and a JNI library sharing the same checksum.
- A minimal AArch64 bare-metal program for QEMU system emulation (virt, TCG, PL011 serial, PSCI power-off), not a Linux guest.
- Developer-only EngineRegistry adapters, strict offline-only diskless configuration, one in-process cross-adapter lease, bounded output, timeout and distinct forced-stop vs verified successful exit. The close event, not the kill request, releases the lease. A success marker plus exit status is required.
- ARM64 Linux execution and JNI tests, existing engine/console unit tests, and an Android API 29 arm64-v8a JNI cross-build. CI results must be checked before declaring any PASS.

These are trusted smoke fixtures, not a sandbox for arbitrary native code, not a production Native or QEMU engine, not an Android execution or distro qualification. Native fixture contains no networking or storage operations; no OS-level egress isolation is claimed. QEMU has no configured NIC, disks, host filesystem sharing or semihosting. The dev runner accepts trusted build paths only; do not expose them to the UI or guest.

## Integration gates

The Android Java bridge still accesses bx.login, bx.terminalReply, bx.requestPoweroff, bx.ttyReady, bx.idle, bx.ended, bx.clean and bx.prepareExit; the disk lock is currently Android-side. Before integrating another backend, define a backend-neutral interactive session and confirmed sync/graceful shutdown, preserve force-stop distinction, and acquire exclusive disk ownership across processes and engines before writable opens. Do not mount or convert existing EROFS/EXT4 disks in these experiments. WASM remains the only production engine.

Android target SDK 35 / minimum 29: Android restricts exec from writable app directories. Prefer packaged NDK/JNI code; the Linux JNI test is not proof the Android sandbox permits arbitrary ELF loading, GNU/Linux syscalls or QEMU TCG executable memory. QEMU system emulation is the candidate for guest-kernel semantics; QEMU user-mode is not equivalent. No KVM, AVF, pKVM, root or SELinux changes. Current arch/wasm kernel is not an ARM64 QEMU boot kernel.

Development QEMU is installed from the runner distribution and its version is recorded; before shipping, pin source/version and toolchain, verify hashes and comply with upstream licenses. No QEMU binary is packaged or distributed by this change. A real Android execution path, compatible independently bootable Linux kernel/rootfs, offline enforcement, storage/account isolation, persistence and device qualification remain open. No speedup claim.

References:
- https://developer.android.com/about/versions/10/behavior-changes-10
- https://developer.android.com/ndk/guides/abis
- https://www.qemu.org/docs/master/system/arm/virt.html
- https://www.qemu.org/docs/master/system/invocation.html

## Baseline invariants

No kernel/system pin, WASM JIT default, image, signing, migration, Android MemoryGuard or existing disk name is changed. Build 105 CI 7/7 distributions and 28/28 scenarios remain historical baseline; the full matrix must pass again on integration. Fedora Android cache-only DNF timeout (120.606 s) and real legacy migration remain OPEN. Do not repeat phone tests without a new hypothesis. H6.1 identity/wiki, H7 core security gate, G11 entire-product security gate retained.

In loving memory of my brother.

## Second development slice

The production WASM session now exposes console state, login input, terminal reply,
poweroff request and asynchronous exit-sync confirmation through an additive API v1
contract. Android uses that contract, not the global bx object. The legacy bx
object remains for existing runtime checks. Forced stop is not a clean halt.

GuestLease centralizes the existing app-private guest.lock for boot, image
download and import; same-JVM canonical-path refusal occurs before a second file
descriptor opens. Cross-process tests exercise actual OS locks. This is a
conservative app-wide lease, not per-disk independent concurrency or a lock
against uncooperative external programs. Future writers must acquire it before
opening any writable guest image, and release only after closing storage.

The development QEMU registry now optionally boots an independently sourced
ARM64 Linux kernel with a generated diskless initramfs and static PID 1. PID 1
requires Linux/aarch64, PID 1, root inside the guest, sysfs, and only loopback
before emitting the success marker and requesting poweroff. No NIC, disk or host
filesystem sharing is configured. The runner kernel package is logged and its
image hashed, not a release pin. No change to production kernel or system pins.
Android device execution, distribution boot, persistent storage, full matrix and
release signing qualification are still required.

## Third development slice: Android sandbox and executable packaging

The separate opt-in :h3-android-probe module targets API 35/minimum 29, has its
own application ID, no network permission, no UI, no production data access,
and no release publication. Its CI-only debug APK packages ARM64 and x86_64 JNI
libraries and a fixed trusted PIE child executable in nativeLibraryDir. It
runs Android instrumentation on an x86_64 API 35 emulator as a normal app UID.
The ARM64 binary is built but not exercised on that emulator. Physical Android
ARM64 execution remains an explicit qualification gate.

The probe checks JNI, normal app UID/PID, permission denial and direct
ProcessBuilder execution from the package manager's native library directory,
with exact output and exit status. Two separate executable-memory checks use
fixed code: anonymous RW to RX transition and memfd-backed separate RW/RX
mappings. No mapping is simultaneously writable and executable, and no
SELinux policy change, root or arbitrary user payload is involved. A positive
errno is reported as UNAVAILABLE, not as successful TCG capability. A crash
or incorrect return fails the instrumentation test. The tests do not establish
general QEMU support. QEMU TCG split-wx and Bionic dependency/packaging still
need a pinned reproducible port and real Linux execution on Android.

Port research references:
- https://developer.android.com/ndk/guides/abis
- https://developer.android.com/guide/topics/manifest/instrumentation-element
- https://www.qemu.org/docs/master/system/invocation.html
- https://github.com/termux/termux-packages/tree/master/packages/qemu-system-x86-64-headless
Termux's Android QEMU port is feasibility evidence, not a Borzux-compatible
binary. No Termux files or binaries are consumed. No production APK, pins,
signing, user disks or WASM options change.
