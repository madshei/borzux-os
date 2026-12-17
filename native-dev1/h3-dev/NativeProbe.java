// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.lab;
public final class NativeProbe {
    private NativeProbe() {}
    static { System.loadLibrary("borzux_h3_probe"); }
    public static native long checksum();
    public static void main(String[] args) {
        if (checksum() != 8390656L) throw new AssertionError("Native checksum mismatch");
        System.out.println("BORZUX_H3_JNI_OK");
    }
}
