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
