# H3 Stage 5 — Physical ARM64 device qualification

Verdict: PASS (one developer-reported physical Android device, phone UI route).

- Tested source commit: 5ff78368811ecdbfac66ec4134695218decca58c
- QEMU source port CI: 50155065964 (3/3 successful jobs)
- H3 development CI: 50155066191 (3/3 successful jobs)
- ARM64 package job: 154662839709
- Phone artifact: 17164810917
- Corresponding source artifact: 17164426477
- APK SHA-256 logged by CI: cf43fb7c05f97faea24c9859bd92f6a026fabf22a7d14fe679fd4e0c90f60c8d
- Phone report: Android API 31, user build, native arm64-v8a, phone_ui.
- QEMU 11.1.4, Linux 6.8.0-155.155, fixed diskless offline guest.
- Elapsed launch/boot/exit test: 2814 ms.
- All three reported fixture hashes match the qualified CI package-byte log.
- Native JNI, packaged process, RW-to-RX, split W^X, exact guest marker and success verdict present.

Evidence is developer-provided screenshot and copied report, not remote
hardware attestation. The phone UI does not measure SELinux state. No ADB
execution or independent installed APK hash measurement is claimed. This
closes the scoped Stage 5 phone execution gate, not a production security
audit, QMP poweroff-event gate, persistence, full distro performance or
multi-device compatibility. The corresponding source delivery was paired
with the test APK; broader distribution/legal review remains open.

Next: Stage 6 HyperEngine Integration. Preserve the existing WASM baseline
and production signing/data. Introduce the native/QEMU adapters behind
explicit development capability gates; no automatic migration or fallback
across writable disks. No release or production APK changes.

Production reference at review: 44888a0afe79bd7f5319afcb7bd66fd887ad85dd.

## Developer-provided phone report

```text
INSTRUMENTATION_RESULT: android_build_type=user
INSTRUMENTATION_RESULT: android_sdk=31
INSTRUMENTATION_RESULT: initrd_sha256=49f57786db5526ffdb601dcd4595062b9fe9343c49940c192b9b76a2ed0dd1cd
INSTRUMENTATION_RESULT: kernel_sha256=1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa
INSTRUMENTATION_RESULT: native_abi=arm64-v8a
INSTRUMENTATION_RESULT: native_jni=PASS
INSTRUMENTATION_RESULT: packaged_process=PASS
INSTRUMENTATION_RESULT: probe_entry=phone_ui
INSTRUMENTATION_RESULT: qemu_boot_elapsed_ms=2814
INSTRUMENTATION_RESULT: qemu_guest_marker=BORZUX_H3_LINUX_OK
INSTRUMENTATION_RESULT: qemu_linux=BORZUX_H3_ANDROID_QEMU_LINUX_PASS
INSTRUMENTATION_RESULT: qemu_sha256=472d699a70e9ce5fabd4db6202c4c4f22201e6c7ba826e5b148df547aed2bf97
INSTRUMENTATION_RESULT: result=BORZUX_H3_ANDROID_NATIVE_PASS
INSTRUMENTATION_RESULT: rw_to_rx=PASS
INSTRUMENTATION_RESULT: split_wx=PASS
INSTRUMENTATION_CODE: -1
```
