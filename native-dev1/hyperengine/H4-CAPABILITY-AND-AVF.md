# H4.0 / H4.1 — KVM, AVF and pKVM Capability Survey

**Status:** H4.0 started; H4.1 feasibility recorded. No hardware acceleration is enabled.

## Device candidate

The device owner supplied a Software Information photograph identifying a Samsung Galaxy S21 FE regional variant **G990E**, Android **16**, One UI **8.0**, kernel **5.4.242**, SELinux **Enforcing**, and Knox **3.12 / API 39**. These values are user-provided evidence and are not an installed-package attestation.

The device is an ARM64 candidate for AVF testing. The Android SDK/API level, CPU vendor, AVF service presence, pKVM state, and app-level access remain to be measured on the device.

## H4.0 — capability survey

The survey must run from the Borzux app process or its instrumentation package. Results obtained only from an adb shell are diagnostic hints, not proof that the app can create a VM.

Required fields:

- Android release and SDK/API level
- ABI and CPU virtualization feature
- presence of `/dev/kvm` and whether the app UID can open it
- `VirtualizationService` / AVF Java API availability
- `android.permission.MANAGE_VIRTUAL_MACHINE` declaration and grant state
- `com.android.virt` APEX and pKVM properties where exposed
- SELinux enforcement and build type
- exact failure reason for every unavailable capability

The app must not request root, change SELinux, mount filesystems, access another app's data, or infer AVF support from a shell-only probe. A denied or absent capability is a valid result.

### Current H4.0 verdict

**CANDIDATE / PENDING DEVICE PROBE**

The photograph makes the S21 FE a strong ARM64 test candidate, but it does not prove AVF or KVM access. H4.0 closes only after the app-process report is collected and signed with the build identity.

## H4.1 — AVF/KVM feasibility

AVF uses Android's `VirtualizationService` and pKVM. The framework is optional, is primarily supported on ARM64, and protected VM creation is permission-controlled. A normal third-party APK cannot assume `MANAGE_VIRTUAL_MACHINE` or platform-signed VM privileges. Therefore Borzux must first test API presence and permission failure modes; it must not silently fall back to an unsafe or differently isolated backend.

Direct KVM and AVF are separate admission paths:

1. **AVF available and app-authorized:** continue to a minimal Microdroid/approved payload proof.
2. **AVF present but app unauthorized:** record `unsupported_for_app`; keep WASM/QEMU-TCG.
3. **`/dev/kvm` present but inaccessible:** record `kvm_device_denied`; do not use shell access as a workaround.
4. **No AVF/KVM capability:** record `tcg_only`.

### H4.1 exit gates

- real app-process capability report
- no root, SELinux bypass, or broad storage permission
- explicit unsupported reason
- no production backend promotion
- reproducible result on the S21 FE and one control device/emulator where available

Until these gates pass, H4.1 is **FEASIBILITY / NOT ENABLED** and H3 WASM remains the production reference.
