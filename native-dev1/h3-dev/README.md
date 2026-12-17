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
