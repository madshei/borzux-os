// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import android.app.Activity;
import android.app.Instrumentation;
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

/** CI only: fixed trusted code; never reads any Borzux guest directory. */
public final class ProbeInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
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
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context c = getTargetContext();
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
            result.putString("native_jni", "PASS");
            require(child(c).equals("BORZUX_H3_OK\n"), "Native child output mismatch");
            result.putString("packaged_process", "PASS");
            int rx = AndroidCapabilities.executableMemory();
            int split = AndroidCapabilities.splitMemory();
            result.putString("rw_to_rx", rx == 0 ? "PASS" : "UNAVAILABLE errno_or_error=" + rx);
            result.putString("split_wx", split == 0 ? "PASS" : "UNAVAILABLE errno_or_error=" + split);
            require(rx >= 0 && split >= 0, "Generated code returned incorrect value");
            result.putString("result", "BORZUX_H3_ANDROID_NATIVE_PASS");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.getClass().getName() + ": " + error.getMessage());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
