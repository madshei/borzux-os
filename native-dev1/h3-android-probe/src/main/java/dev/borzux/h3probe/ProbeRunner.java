// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Process;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import dev.borzux.lab.NativeProbe;

/** Shared fixed test; never reads any Borzux guest directory. */
final class ProbeRunner {
    private ProbeRunner() {}
    static final class Result {
        final Bundle values;
        final boolean passed;
        Result(Bundle values, boolean passed) { this.values = values; this.passed = passed; }
        String report() {
            StringBuilder out = new StringBuilder();
            java.util.TreeSet<String> keys = new java.util.TreeSet<>(values.keySet());
            for (String key : keys) {
                String value = values.getString(key, "").replace('\r', ' ').replace('\n', ' ');
                out.append("INSTRUMENTATION_RESULT: ").append(key).append('=').append(value).append('\n');
            }
            return out.append("INSTRUMENTATION_CODE: ").append(passed ? -1 : 0).append('\n').toString();
        }
    }
    private static File stage(Context context, File directory, String name) throws Exception {
        File output = new File(directory, name);
        try (InputStream in = context.getAssets().open("qemu/" + name);
             java.io.FileOutputStream out = new java.io.FileOutputStream(output)) {
            byte[] buffer = new byte[65536];
            long total = 0;
            for (int n; (n = in.read(buffer)) != -1;) {
                total += n;
                require(total <= 96L * 1024 * 1024, "Fixture too large");
                out.write(buffer, 0, n);
            }
        }
        return output;
    }
    private static String sha256(File file) throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        try (InputStream in = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) != -1;) digest.update(buffer, 0, n);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte value : digest.digest()) hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        return hex.toString();
    }
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static String child(Context context) throws Exception {
        File executable = new File(context.getApplicationInfo().nativeLibraryDir, "libborzux_h3_exec.so");
        require(executable.isFile(), "Packaged executable absent");
        java.lang.Process p = new ProcessBuilder(executable.getAbsolutePath())
            .redirectErrorStream(true).start();
        try {
            require(p.waitFor(5, TimeUnit.SECONDS), "Native process timeout");
            require(p.exitValue() == 0, "Native process exit " + p.exitValue());
            try (InputStream in = p.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                for (int b; (b = in.read()) != -1;) {
                    require(output.size() < 64, "Unexpected child output");
                    output.write(b);
                }
                return new String(output.toByteArray(), StandardCharsets.US_ASCII);
            }
        } finally { if (p.isAlive()) p.destroyForcibly(); }
    }
    // Serializes the activity and instrumentation in the same process.
    static synchronized Result run(Context c, boolean qemuBoot, boolean physicalOnly) {
        Bundle result = new Bundle();
        try {
            require(c.getPackageName().equals("dev.borzux.h3probe"), "Unexpected target");
            require(c.getApplicationInfo().targetSdkVersion == 35, "Unexpected target SDK");
            require(Process.myUid() >= 10000 && AndroidCapabilities.uid() == Process.myUid()
                && AndroidCapabilities.pid() == Process.myPid(), "Not ordinary Android app UID");
            require(c.checkSelfPermission(android.Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED,
                "Internet permission must be denied");
            require(NativeProbe.checksum() == 8390656L, "Native checksum mismatch");
            String abi = AndroidCapabilities.abi();
            require(abi.equals("arm64-v8a") || abi.equals("x86_64"), "Unexpected ABI");
            result.putString("native_abi", abi);
            if (physicalOnly) {
                require(abi.equals("arm64-v8a"), "Physical ARM64 probe requires arm64-v8a");
                require(android.os.Build.VERSION.SDK_INT >= 29, "Android API 29 required");
                require("user".equals(android.os.Build.TYPE), "Ordinary user build required");
                require(android.os.Build.SUPPORTED_ABIS.length > 0
                    && "arm64-v8a".equals(android.os.Build.SUPPORTED_ABIS[0]), "Unexpected primary ABI");
                result.putString("android_sdk", Integer.toString(android.os.Build.VERSION.SDK_INT));
                result.putString("android_build_type", android.os.Build.TYPE);
                result.putString("probe_entry", "phone_ui");
                // Metadata is screening information, not hardware attestation.
            }
            result.putString("native_jni", "PASS");
            require(child(c).equals("BORZUX_H3_OK\n"), "Native child output mismatch");
            result.putString("packaged_process", "PASS");
            int rx = AndroidCapabilities.executableMemory();
            int split = AndroidCapabilities.splitMemory();
            result.putString("rw_to_rx", rx == 0 ? "PASS" : "UNAVAILABLE errno_or_error=" + rx);
            result.putString("split_wx", split == 0 ? "PASS" : "UNAVAILABLE errno_or_error=" + split);
            require(rx >= 0 && split >= 0, "Generated code returned incorrect value");
            if (qemuBoot) {
                require(split == 0, "QEMU split-W^X prerequisite unavailable");
                File work = java.nio.file.Files.createTempDirectory(c.getCacheDir().toPath(), "qemu-").toFile();
                File kernel = new File(work, "linux.Image"), initrd = new File(work, "initramfs.cpio");
                try {
                    stage(c, work, kernel.getName());
                    stage(c, work, initrd.getName());
                    File executable = new File(c.getApplicationInfo().nativeLibraryDir, "libborzux_h3_qemu.so");
                    result.putString("qemu_sha256", sha256(executable));
                    result.putString("kernel_sha256", sha256(kernel));
                    result.putString("initrd_sha256", sha256(initrd));
                    long started = android.os.SystemClock.elapsedRealtime();
                    String console = QemuBoot.run(executable, kernel, initrd, work, 150000);
                    require(QemuBoot.verified(0, console), "Guest marker absent");
                    result.putString("qemu_guest_marker", "BORZUX_H3_LINUX_OK");
                    result.putString("qemu_boot_elapsed_ms", Long.toString(android.os.SystemClock.elapsedRealtime() - started));
                    result.putString("qemu_linux", "BORZUX_H3_ANDROID_QEMU_LINUX_PASS");
                } finally {
                    kernel.delete(); initrd.delete(); work.delete();
                }
            }
            result.putString("result", "BORZUX_H3_ANDROID_NATIVE_PASS");
            return new Result(result, true);
        } catch (Throwable error) {
            result.putString("failure", error.getClass().getName() + ": " + error.getMessage());
            return new Result(result, false);
        }
    }
}
