// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

/** Admission facts, not hardware attestation or performance predictions. */
final class CapabilityPolicy {
    record Facts(int sdk, String processAbi, String primaryAbi, boolean ordinaryUid,
                 boolean offlinePermission, boolean jniChecksum, int rwToRx, int splitWx,
                 boolean nativeExecutable, boolean qemuExecutable, boolean qemuFixtures,
                 boolean userBuild, boolean physicalOnly) {}
    record Decision(boolean available, String reason) {}
    static Decision nativeEngine(Facts f) {
        if (f.sdk() < 29) return new Decision(false, "api-below-29");
        if (!"arm64-v8a".equals(f.processAbi()) && !"x86_64".equals(f.processAbi()))
            return new Decision(false, "unsupported-process-abi");
        if (!f.ordinaryUid()) return new Decision(false, "non-app-uid");
        if (!f.offlinePermission()) return new Decision(false, "internet-permission-present");
        if (f.physicalOnly() && (!"arm64-v8a".equals(f.processAbi())
                || !"arm64-v8a".equals(f.primaryAbi()) || !f.userBuild()))
            return new Decision(false, "physical-arm64-screening-failed");
        if (!f.jniChecksum()) return new Decision(false, "jni-checksum-failed");
        if (f.rwToRx() < 0 || f.splitWx() < 0)
            return new Decision(false, "executable-memory-integrity-failed");
        if (!f.nativeExecutable()) return new Decision(false, "native-executable-missing");
        return new Decision(true, "trusted-fixture-eligible");
    }
    static Decision qemuEngine(Facts f) {
        Decision base = nativeEngine(f);
        if (!base.available()) return base;
        if (f.splitWx() != 0) return new Decision(false, "split-wx-unavailable");
        if (!f.qemuExecutable()) return new Decision(false, "qemu-executable-missing");
        if (!f.qemuFixtures()) return new Decision(false, "qemu-fixtures-missing");
        return new Decision(true, "trusted-fixture-eligible");
    }
}
