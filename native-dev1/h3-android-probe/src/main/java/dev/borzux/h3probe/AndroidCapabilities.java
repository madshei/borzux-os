// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;
final class AndroidCapabilities {
    private AndroidCapabilities() {}
    static { System.loadLibrary("borzux_h3_probe"); }
    static native int uid();
    static native int pid();
    static native String abi();
    // 0 = success; positive errno = unavailable; -1 = incorrect return value.
    static native int executableMemory();
    static native int splitMemory();
}
