# H3 Stage 6 — HyperEngine integration

Status: IN PROGRESS. Stage 5 evidence: commit f0e2ac72d8fc042fe078a0134914380a90ee8659.

1. Review the existing JS API and Android session bridge.
2. Add shared coordinator, explicit development-only admission and session ownership.
3. Attach real Android Native/QEMU runners to a common lifecycle contract.
4. Qualify capability detection, termination and QMP shutdown evidence.
5. Exercise the real WASM baseline and Android integration; review and deliver an isolated test APK with matching source.
6. Obtain a device report only when the integrated path introduces a new test hypothesis.

No automatic fallback or disk migration, no kernel/system pin changes.
The WASM API v1 synchronous entry point is preserved. Native is a trusted
Android executable backend, not a Linux/glibc executable loader. QEMU currently
boots a fixed diskless guest. Full distributions/persistence belong to Stage 7.
A stop request is not proof of process death or guest poweroff.

Delivery: verified APK and corresponding-source links, explicit installation
and testing instructions. GitHub Actions artifacts are ZIP containers, not
direct APK downloads. No fabricated download URL, no production key publication,
no production release or migration.

## 6.2 registry acceptance

The production factory continues to register WASM only. Development adapters
are injected explicitly and share the same coordinator, including the actual
Linux-host native and TCG smoke adapters (not mock availability). The new CI
test requires a real ARM64 host, discovery of all three entries with honest
WASM unavailability in that fixture, real native and TCG execution through
the common startAsync interface, and successful termination. WASM remains
covered by its existing contract tests; the full packaged seven-distro
regression is required in 6.7. Legacy active host VMs also block admission.
Android backend wiring is 6.3–6.4 and not claimed by this registry milestone.

6.2 real registry gate PASS: CI 50160546453 job 154681979626 emitted
H3_UNIFIED_REGISTRY_REAL_ADAPTERS_PASS. Other Android jobs were still running
when this result was recorded.

## 6.3 Native Android adapter (implementation candidate)

The isolated Android probe now launches the same packaged native fixture
through a Java API-v1 development coordinator/session contract. The JNI
checksum remains independent evidence. Admission explicitly requires offline
development, known engine ID, availability, and exclusive session ownership.
The adapter accepts no user command, guest directory or arbitrary arguments.
Output is bounded; cancellation, timeout, nonzero exit or wrong marker cannot
pass. Ownership is retained until process and reader termination are observed;
uncertain launch quarantines the coordinator. Host subprocess lifecycle tests
and actual Android instrumentation must pass before 6.3 is closed.
This is the Android-side counterpart to the JS registry, not yet a unified
production dispatch bridge. QEMU adapter integration follows in 6.4.

6.3 development CI 50160961461: 3/3 successful jobs, host lifecycle PASS,
Android API35 x86_64 sandbox native_adapter=PASS, engine_api_version=1.
Scoped native adapter gate passed; physical integrated path and production
dispatch bridge still pending.

## 6.4 QEMU adapter candidate

QemuBoot now exposes a bounded Session while preserving the previous fixed
QEMU invocation and verdict. Native and QEMU are registered in the same Java
development coordinator, with explicit admission and observed termination.
The probe checks mutual exclusion in both directions. Host tests exercise
the real launcher and adapter; actual Android boot must emit qemu_adapter and
engine_exclusion PASS. No persistent disk, network, arbitrary arguments or
automatic fallback. QMP and a production dispatch bridge remain open.

## 6.5 Capability detection candidate

CapabilityPolicy distinguishes trusted-fixture eligibility from executed
success. It evaluates real Android API, process ABI, primary ABI, ordinary
app UID/PID match, denied Internet permission, JNI checksum, executable
memory integrity, packaged executables and staged fixtures. Split W^X is
mandatory for QEMU, not for the native fixed executable. Physical-only
screening requires ARM64 and user build, but is not hardware attestation.
A 16-case Java matrix tests positive and negative admission. Actual Android
instrumentation must additionally report capability_api_version=1 and
trusted-fixture-eligible for the selected engines. No automatic selection,
KVM claim, root, SELinux bypass, or production storage access. CI pending.

6.4 and 6.5 scoped gates PASS in runs 50162188447 and 50162188306,
including actual x86_64 Android adapter integration/capability markers.
Earlier ARM64 build failed on upstream Cairographics download timeout,
not a compiler error; the newer build and paired source delivery passed.

## 6.6 and 6.7 candidates

QMP is on private process stdin/stdout (no socket or network). The guest is
held with -S until the QMP handshake and cont request. Separate bounded
stderr console and QMP reader; require successful replies, exact guest
shutdown event, no reset/panic, correct Linux marker, successful process exit,
and both readers stopped. Host QMP parser and real subprocess fixtures include
missing, host-triggered, duplicate and malformed shutdown cases. Android
compatibility of the stderr file chardev must be established by real CI.
Uncertain termination quarantines future probe runs in the same process.
The Java coordinator and JS production factory remain separate boundaries;
the production dispatch bridge is still open.

Independent read-only development CI invokes the existing pinned seven-distro
WASM runtime build and H2.2 matrix without production APK signing or release.
The v1 unknown-engine error and legacy VM admission guard are preserved.
CI and device evidence are pending; do not close either milestone yet.

## 6.8 final review candidate

The previous host registry tests did not execute real WASM with both
real development adapters in the same coordinator. The regression CI now
boots the pinned Alpine runtime, rejects cross-engine admission while
WASM is active, shuts it down, runs actual native and bare-metal TCG
fixtures through the same coordinator, then reboots Alpine and verifies
the persisted marker and unrelated disk sentinel. The Linux-host native
architecture is the CI runner architecture, not Android device proof.
The existing seven-distribution matrix is retained unchanged.

The ARM64 report verifier now requires the Stage 6 adapter, capability,
exclusion and QMP shutdown markers, in addition to the three package
fixture hashes. A Stage 5 report cannot qualify Stage 6. These checks are
not attestation of the entire APK or physical hardware.

Closure gates: host real-three-engine marker, pinned regression, Android
QMP and adapter integration, paired ARM64 APK/source, device report on the
new path, and review of the Android production dispatch boundary. No
promotion or release, no implicit migration, no claim of completion while
any gate remains open.

## 6.8 review follow-up

CI 50165219251 passed the complete pinned H2.2 seven-distro matrix and
H3_REAL_THREE_ENGINE_COORDINATOR_PASS. CI 50165219253 passed all three
development jobs. CI 50165219301 launcher and ARM64 package passed but
x86_64 was blocked by the Cairographics transport timeout. Previous run
50164595026 x86_64 failed because QmpShutdownTest was not compiled in the
packaging step. This change compiles that test in both places and adds
the upstream-announced X.Org mirror for identical Pixman 0.46.4 bytes:
https://www.mail-archive.com/pixman@lists.freedesktop.org/msg04824.html
Only transport failure permits mirror retry; the existing SHA-256 remains
mandatory and no source pin changes.

The production MainActivity and isolated Android probe now share
AndroidEngineGate admission and ownership code. MainActivity obtains a
WASM-only lease before staging, uses its engine ID for the actual Javet
dispatch, and releases only after confirmed guest end and runtime close.
Uncertain termination quarantines the process-local gate. The existing
GuestLease remains the storage lock. The development coordinator uses the
same gate with offline-only native and QEMU admission. Production Native/QEMU
execution and persistent guest migration are intentionally not enabled.
The two APKs still have different permission and data boundaries; this
is shared Android admission, not a claim that the production APK can run
all three backends. New Android build/lint, QMP boot, lifecycle and device
evidence remain required.

### Storage ownership review
Commit 29 introduced a process-local admission quarantine, but its
try-with-resources storage lease could still release on uncertain runtime
termination. Retain the actual GuestLease and strong file descriptor
reference until process exit before leaving that scope. Image download/import
temporary-file cleanup must also occur only while holding GuestLease, never
after failed acquisition or after unlocking. The lock inode remains permanent;
no disk, image, or existing user data is removed as a quarantine remedy.
The host test requires same-process and independent-process refusal after
quarantined close, followed by successful acquisition after holder exit.
New CI verification pending.

### Source transport recovery

Run 50215123354 x86_64 failed on both Cairographics and X.Org transport
timeouts. The exact upstream Pixman 0.46.4 archive is retained in source
artifact 17167113740 (run 50165219301). As a temporary third transport
route, CI retrieves this specific source artifact only on both upstream
transport failures, checks the entire ZIP's recorded SHA-256, selects
only the exact regular pixman.tar member, rejects duplicate or malformed
members, and independently verifies its unchanged sources.lock hash.
No prior binary is reused. Artifact expiry is 2027-01-16; this is not
a permanent mirror and recovery fails closed if unavailable. The shared
Android gate source is now also included in the paired source archive.
Commit 30 host CI 50215550005 emitted shared admission PASS,
GUEST_LEASE_QUARANTINE_HELD_PASS and GUEST_LEASE_QUARANTINE_EXIT_RELEASE_PASS.
Full Android QMP execution and physical qualification remain open.

## Stage 6 closure — 2026-12-18

Qualified development baseline: 4cc797b6a3bee4a65df4f6d3e3f0c5d60654eba7.
- Development CI 50215930845: all three jobs successful.
- QEMU Android CI 50215930770: all three jobs successful; real Android
  QMP guest shutdown marker H3_ANDROID_QMP_SHUTDOWN_PASS.
- WASM regression CI 50215930780: all seven H2.2 matrix distributions PASS,
  H3_REAL_THREE_ENGINE_COORDINATOR_PASS and H3_WASM_PINNED_REGRESSION_PASS.
- ARM64 APK artifact 17190589055; corresponding source 17191940937.
- Developer phone report (user supplied screenshot and text): Android API 31,
  user build, arm64-v8a, phone_ui, engine/capability API 1, engine_exclusion
  PASS, native_adapter PASS, qemu_adapter PASS, both trusted-fixture-eligible,
  native_jni PASS, packaged_process PASS, rw_to_rx PASS, split_wx PASS,
  BORZUX_H3_LINUX_OK, BORZUX_H3_ANDROID_QEMU_LINUX_PASS,
  qmp_shutdown=guest-shutdown, BORZUX_H3_ANDROID_NATIVE_PASS,
  instrumentation code -1, boot elapsed 2807 ms.
- All three reported fixture hashes match ANDROID_QEMU_PACKAGE_BYTES_PASS
  in ARM64 job 154871614723:
  qemu e1908a2204f944e2d6ae902415ca921d704e5fdbeac95a8c30e3b4ba60123ae9
  kernel 1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa
  initrd 49f57786db5526ffdb601dcd4595062b9fe9343c49940c192b9b76a2ed0dd1cd

6.1–6.8 PASS for the explicitly scoped development integration baseline.
This is not hardware attestation, production three-engine dispatch, full
distribution qualification for Native/QEMU, performance qualification,
migration approval or a release. Production WASM-only admission remains.
Stage 7 must qualify isolated distribution images and persistence before
any user disk admission. Probe launcher branding remains pending.
Build 105 exceptions and all release/security gates remain open.
