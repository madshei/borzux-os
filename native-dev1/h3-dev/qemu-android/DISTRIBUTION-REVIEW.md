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

## Automated review input collection

The ARM64 job now retains the seven verified upstream archives, exact source
and runtime package metadata from the actual guest build, QEMU Meson options
and build commands, ELF evidence, guest link map and relinkable PID 1 object,
NDK provenance and the source of the probe/build scripts. It requests exact
Ubuntu source versions from signed noble Sources indices, extracts and checks
the package identities. Missing versions fail closed; no latest substitution.
The cross-runtime version mapping is checked by obtaining the matching source
packages, but must also be reviewed against their packaging build rules.
These are review inputs, not a declaration of full corresponding-source
compliance. QEMU static dependency relinking materials and actual license
notices still need review; the workflow deliberately does not upload binaries
or review bundles containing binary objects. If an exact old source is not
indexed, use an authenticated archive/snapshot after review, not a newer one.

### CI #13 preflight correction

The new review copy of patch-bionic.py triggered a false positive in the
stage-order test (filename count 2, actual patch execution count 1). The
regression test now distinguishes the invocation from a provenance copy and
still rejects a duplicate invocation. No QEMU build flags or security gates
were relaxed. Source collection and physical device qualification remain open.

## Paired development test delivery

CI #14 collected all six exact Ubuntu source packages (linux, linux-signed,
glibc, gcc-13, gcc-13-cross, cross-toolchain-base) and all seven upstream
archives. To enable the explicitly requested isolated physical-device test,
retain the actual source archives, license notices, build instructions,
provenance and verified relocatable QEMU link objects. The source artifact
must upload successfully before the phone APK artifact; both have equal
retention and access in the same Actions run. No GitHub Release, production
signature or signing key is published. This limited development delivery
supersedes the earlier no-artifact rule only for the paired CI artifacts.
The broader production distribution/legal audit remains open; this is not
legal certification. The physical-device test is still an independent gate.

### CI #15 relink command correction

Run 50149020840 built the ARM64 executable and passed ELF, but the relink
collector rejected the link command. Meson 1.11.1 Ninja backend emits
compiler @output.rsp for long link commands, putting -o inside the response
file. Validate direct and response-file forms, retain the API-29 compiler
wrapper, require unique correct output and ABI, reject nested or out-of-tree
response files, and execute argument vectors without a shell. The actual
relink and ELF checks remain mandatory before delivery. Source:
https://github.com/mesonbuild/meson/blob/1.11.1/mesonbuild/backend/ninjabackend.py
