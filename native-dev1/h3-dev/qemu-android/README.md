# Independent Android QEMU port — first build candidate

QEMU 11.1.4, Android NDK r27c (27.2.12479018), Android API 29, AArch64 host,
AArch64 system emulation, TCG only. This candidate cross-builds upstream sources
and a small set of static target dependencies. No Termux package or executable
is installed, no existing Borzux disk is opened, and no APK is published.
The source checksums are taken from the respective packaging recipes in
https://github.com/termux/termux-packages/tree/5ae0c00e412dac6db810bf4756296ac50bb3d3c7
and verified before extraction. They are development pins, not final release
approval or independent verification of upstream signing keys.

The CI build intentionally fails closed if Bionic compatibility, missing
dependencies, toolchain constraints or ELF verification fail. This is a first
upstream cross-build attempt, not a finished Android port. The upstream Termux
recipes contain Android-specific changes (including ARM64 setjmp handling);
none are silently imported here. Review failures before introducing narrowly
scoped, licensed compatibility patches. No SELinux changes or security bypass.

The ELF gate requires an AArch64 PIE with Android linker64, no RPATH/RUNPATH,
no text relocations, no writable-executable load segment and a small system
library allowlist. Successful ELF verification still does not establish that
TCG executes inside an app sandbox. Before integration, pin remaining host
tools/transitive sources, verify upstream provenance/security fixes, validate
firmware/data packaging, retain corresponding sources and licensing notices,
and run the actual Linux guest on Android. No redistribution in this workflow.

References:
- https://www.qemu.org/docs/master/devel/build-system.html
- https://developer.android.com/ndk/guides/abis
- https://github.com/termux/termux-packages/blob/5ae0c00e412dac6db810bf4756296ac50bb3d3c7/packages/qemu-system-x86-64-headless/build.sh

WASM Build 105 remains the production reference. Fedora performance and real
data migration remain open. No production pins, signing or disks changed.

## Cross-build attempt 2

Run 50080863331 failed at GLib's mandatory intl dependency on Bionic, after
source checks and libffi/PCRE2 builds. GLib 2.90.2's own wrap file pins
proxy-libintl 0.5 and its SHA-256. Stage that verified source locally;
keep --wrap-mode nodownload. Source provenance:
https://github.com/GNOME/glib/blob/2.90.2/subprojects/proxy-libintl.wrap

Development run 50080988420 passed Android API 35 x86_64 instrumentation:
JNI, packaged PIE process, anonymous RW to RX and split W^X all PASS.
Physical ARM64 execution and full QEMU Android execution remain open.

## Cross-build attempt 3

Run 50082048443 verified all seven source archives and built GLib, libffi,
PCRE2, Pixman and libfdt. It reached QEMU configure but mkvenv offline could
not supply setuptools/wheel for QEMU's tooling group. Use Python 3.12.12
and explicitly pinned host-only tooling versions, including QEMU 11.1.4's
specified Meson/pycotap/qemu.qmp versions. Keep QEMU configure offline.
Source: https://github.com/qemu/qemu/blob/v11.1.4/pythondeps.toml
Host Python package versions are pinned; wheel hashes and upstream signature
qualification remain release gates. This is a build-tool fix, not a Bionic
or TCG security relaxation.

## Android guest boot gate

Cross-build both Android host ABIs, still targeting only ARM64 system emulation.
The x86_64 CI job packages the verified Bionic PIE and a signed Ubuntu archive
ARM64 Linux kernel plus generated diskless initramfs into the opt-in probe app.
The runtime uses fixed arguments, TCG split-wx=on, no NIC, no persistent disk,
no host share, no root or Internet permission, a bounded console reader and
process timeout. Success requires exact PID 1 marker, exit 0 and no panic or
failure marker. No release or uploaded APK. KVM is only used for the outer CI
Android emulator, not the inner QEMU guest. Physical ARM64 Android remains
separate. The test only runs if cross-build and ELF gate succeed. Kernel package
selection is development-only; package version/hashes must be pinned for release.

## CI runner compatibility

Run 50082810141 stopped at setup-python: Python 3.12.12 is not published for
Ubuntu 26.04 x64. The official actions/python-versions manifest lists it for
Ubuntu 24.04 x64; pin that runner label. Run 50083162539 did not schedule jobs;
remove the runner.temp reference from job-level environment and use RUNNER_TEMP
only inside steps. The Java verdict test is an independent prerequisite job
so it can report without waiting for QEMU compilation. No production changes.

## Packaging and lifecycle qualification

The ELF gate now reads ELF64 program headers directly, checks ABI, exact
Android interpreter, non-executable stack, GNU_RELRO, immediate binding,
entry in an executable file-backed LOAD, no W+X LOAD, 16 KiB segment
alignment and bounds, no dynamic search path or text relocations, and a
system-library allowlist. Negative fixtures must be rejected. This is a
structural gate, not device execution or complete security assurance.

The fixed launcher tests now run real trusted subprocess fixtures for normal
exit, incorrect exit, timeout and excess output; check process termination.
These are lifecycle checks, not Linux guest boots. Timeout and forced kill
are never clean shutdown. No user disks, production engine or APK publication.

## Bionic shared memory compatibility

Run 50083463921 reached Meson configure for both Android ABIs but failed at
mandatory librt discovery because Bionic has neither named POSIX shm_open
nor librt. QEMU 11.1.4 already provides qemu_memfd_create, with CLOEXEC,
ftruncate and error cleanup. Restrict qemu_shm_alloc on Android to that
anonymous descriptor implementation, propagating failure instead of creating
named temporary files. Skip librt only for __ANDROID__, disable ivshmem on
that target, and retain the non-Android code unchanged. Exact source contexts
must match before applying. No Termux patch code imported, no SELinux change.
The patch is a build candidate and still needs compile and execution evidence.
Upstream references:
https://github.com/qemu/qemu/blob/v11.1.4/meson.build
https://github.com/qemu/qemu/blob/v11.1.4/util/oslib-posix.c
https://github.com/qemu/qemu/blob/v11.1.4/util/memfd.c

## Stages 1–3: build and review

Run 50084496970 failed on both ABIs before the Bionic patch was executed:
build.sh contained a duplicated configure/build tail and unterminated grep
quote. Restore a single ordered pipeline and apply the source patch immediately
after checksum verification. Add bash -n and build-contract tests before any
cross-build. Target static dependency metadata is requested with pkg-config
--static; the final binary remains dynamically linked Android PIE. Stage 4
Android guest boot is opt-in via workflow_dispatch input run_android_boot;
pushes qualify the two cross-builds and ELF gates only. No release artifact.

## Android API 29 statx compatibility

Run 50103598109 applied the shared-memory patch on both ABIs and reached
compilation, failing in block/file-posix.c because statx is unavailable at
API 29. Bionic declares statx starting at API 30 (NDK r27 sys/stat.h).
Guard only the optional STATX_DIOALIGN probe; retain existing ioctl and
alignment fallback logic, do not raise minSdk or introduce syscall shims.
Check the exact upstream context and preprocess Linux/API 29/30/35 cases.
The preceding run's H3 development CI 50103598044 passed all three jobs.
The new port CI still must prove full compilation and ELF validation.
Reference: https://android.googlesource.com/platform/bionic/+/master/libc/include/sys/stat.h

## Stage 4: actual Android boot qualification

Run 50126916053 passed both Bionic QEMU 11.1.4 cross-builds and both ELF
checks. H3 development run 50126915989 passed all three jobs. Stage 4 now
runs automatically for relevant development-branch pushes on the x86_64
Android API 35 emulator; manual dispatch retains the opt-in flag. The ARM64
host job remains a cross-build only. The package gate compares exact bytes of
QEMU, kernel and initramfs, and the instrumentation hashes installed/staged
files. Require split W^X, exact guest marker, successful process exit and
no panic/failure marker. Explicit QEMU reboot=reset prevents a reboot from
being treated as an automatic successful exit; duplicate markers fail.
This trusted diskless PID 1 requests PSCI/Linux poweroff. QMP event validation
and persistent disk shutdown are separate integration gates. Kernel package
identity and SHA-256 are logged, and ARM64 Image magic is checked. No upload
or release APK, no user disk, no permissions or production changes.

## Stage 5: physical ARM64 device qualification

Stage 4 run 50141655007 passed actual ARM64 Linux guest execution inside
Android API 35 x86_64, elapsed 5742 ms including launch and exit. It used
kernel 6.8.0-155.155 and exact packaged and installed SHA-256 checks.
Stage 5 builds a separate dev.borzux.h3probe APK in the ARM64 cross-build
job, verifies the ARM64 ELF and all fixture bytes and verifies the APK
signature and package name. There is no artifact upload or release; the
repository is public and corresponding-source/license/provenance review
must precede binary distribution. Build 105 remains untouched.

For an authorized developer with a Linux build environment and Android SDK,
use the same pinned workflow setup (NDK r27c, Python tooling, Gradle 8.9,
Java 17, ARM64 cross GCC) in a clean checkout. Set GITHUB_WORKSPACE to the
checkout and RUNNER_TEMP to a fresh writable directory. From native-dev1:

```sh
BX_QEMU_ABI=arm64-v8a BX_QEMU_OUT="$RUNNER_TEMP/qemu-port" bash h3-dev/qemu-android/build.sh
bash h3-dev/qemu-android/prepare-arm64-probe.sh "$RUNNER_TEMP/qemu-port/qemu-system-aarch64"
# Select only the authorized physical test device using adb devices.
# Set ANDROID_SERIAL explicitly; never share its value in a report.
bash h3-dev/qemu-android/run-arm64-device.sh \
  h3-android-probe/build/outputs/apk/debug/h3-android-probe-debug.apk \
  "$RUNNER_TEMP/qemu-arm64-sha256.txt" "$RUNNER_TEMP/arm64-device-report.txt"
```

The device runner checks ARM64, API >=29, ordinary user build, SELinux
Enforcing, no reported emulator flags and explicit device selection before
install. These are screening checks, not hardware attestation. It refuses to
replace an existing probe, never uninstalls anything, and has no access to
production Borzux data. A successful report requires actual ARM64 JNI,
packaged PIE, split W^X, exact Linux marker, successful process exit and
matching fixture hashes. A report parser rejects missing, duplicate, wrong ABI,
wrong hash or failed results. Physical-device execution remains unverified
until an authorized real-device test report is returned. Debug-only probe is
not a production security qualification. No root, no SELinux change.

## Phone-only entry point

The standalone activity uses the same fixed ProbeRunner as instrumentation.
The user explicitly starts the ARM64 test and copies a report; no ADB is
required for the test itself once a qualified APK is available. The activity
requires ARM64 and an ordinary user build, does not claim hardware attestation
or SELinux verification from the UI, and never starts automatically. The
separate ADB path still screens SELinux and emulator flags. No public binary
upload: see DISTRIBUTION-REVIEW.md for the open corresponding-source gate.

## Stage 5 result — PASS

The developer-reported physical ARM64 Android API 31 user-build test passed
with a 2814 ms diskless launch/boot/exit and three matching CI fixture hashes.
See [Stage 5 evidence](STAGE5-QUALIFICATION.md). Paired CI artifacts were
successfully delivered; this supersedes the earlier build-only status.
The phone UI does not attest hardware or measure SELinux status. Stage 6
integration is next; production remains unchanged.
