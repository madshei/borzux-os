# H3 physical-device distribution gate

Status: OPEN. No binary upload or public release is authorized by this file.

The phone probe is an isolated developer app, not Build 106. The source port
uses QEMU 11.1.4 (GPLv2 as a whole), pinned source archives and in-tree patches.
The minimal guest contains an Ubuntu ARM64 Linux kernel and a statically linked
PID 1. Before distributing an APK, prepare and verify corresponding source and
notices for all shipped components, including modified QEMU, statically linked
libraries and the exact guest kernel and libc/toolchain runtime inputs as
applicable. Do not equate the seven download hashes with complete compliance.

## Required evidence

- Exact commit and workflow run, APK SHA-256, native executable/kernel/initrd
  hashes, APK signature and target ABI.
- All seven verified upstream source archives, the applied QEMU changes and
  build/configuration scripts; license notices from the exact source versions.
- Exact Ubuntu binary package and source package names/versions and hashes.
  Obtain the matching unsigned kernel source when the binary package is signed.
  Retain the package build instructions, source packages and relevant notices.
- Static guest init linkage inventory, corresponding sources and any relinking
  materials required by applicable licenses. Review GLib and other static
  dependencies as well as QEMU itself.
- Review actual source bundle completeness and distribution method, including
  equivalent source access alongside the binary and retention. Keep this gate
  open until reviewed; no APK artifact upload or signing-key publication.

References:
https://www.qemu.org/docs/master/about/license.html
https://www.qemu.org/license-gpl-2/
https://ubuntu.com/project/docs/contributors/setup/get-the-source-of-a-package/

## Phone operation after authorized distribution or local build

Launch Borzux H3 Probe, select Run ARM64 Native & QEMU Test once, keep the app
open, then Copy report. This runs the same ProbeRunner as CI instrumentation
and emits the same report keys. The UI accepts no file paths or guest input,
requests no Android permissions and never opens any production disk. Do not
paste device serials, account details or unrelated logs. Report verification
requires the corresponding trusted APK and hash manifest. A report is evidence,
not device attestation; record device model/API and SELinux status separately
where feasible. The ADB route remains available for stronger device screening.
