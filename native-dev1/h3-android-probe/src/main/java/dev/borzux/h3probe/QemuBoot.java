// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/** CI-only fixed diskless Linux boot. No untrusted arguments, disk or NIC. */
final class QemuBoot {
    static final int OUTPUT_LIMIT = 131072;
    private QemuBoot() {}
    static String run(File executable, File kernel, File initrd, File work, long timeoutMs) throws Exception {
        if (!executable.isFile() || !kernel.isFile() || !initrd.isFile() || !work.isDirectory())
            throw new IOException("Missing trusted QEMU fixture");
        if (timeoutMs < 1 || timeoutMs > 180000) throw new IllegalArgumentException("Invalid timeout");
        ProcessBuilder builder = new ProcessBuilder(executable.getAbsolutePath(),
            "-no-user-config", "-nodefaults", "-machine", "virt", "-cpu", "cortex-a57",
            "-accel", "tcg,split-wx=on", "-smp", "1", "-m", "512M", "-display", "none",
            "-monitor", "none", "-serial", "stdio", "-nic", "none",
            "-action", "reboot=reset,shutdown=poweroff,panic=exit-failure",
            "-L", work.getAbsolutePath(), "-kernel", kernel.getAbsolutePath(),
            "-initrd", initrd.getAbsolutePath(), "-append", "console=ttyAMA0 rdinit=/init quiet panic=0");
        builder.directory(work).redirectErrorStream(true);
        builder.environment().clear();
        builder.environment().put("PATH", "/system/bin");
        builder.environment().put("HOME", work.getAbsolutePath());
        builder.environment().put("TMPDIR", work.getAbsolutePath());
        builder.environment().put("LC_ALL", "C");
        Process process = builder.start();
        FutureTask<String> reader = new FutureTask<>(() -> {
            try (InputStream in = process.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                for (int n; (n = in.read(buffer)) != -1;) {
                    if (n > OUTPUT_LIMIT - out.size()) {
                        process.destroyForcibly();
                        throw new IOException("QEMU output limit exceeded");
                    }
                    out.write(buffer, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        });
        Thread thread = new Thread(reader, "BorzuxQemuOutput");
        thread.setDaemon(true);
        try {
            process.getOutputStream().close();
            thread.start();
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS))
                throw new IOException("QEMU boot timeout");
            String output;
            try { output = reader.get(5, TimeUnit.SECONDS); }
            catch (ExecutionException e) { throw new IOException("QEMU console read failed", e.getCause()); }
            if (!verified(process.exitValue(), output)) throw new IOException("QEMU Linux boot failed: exit=" +
                process.exitValue() + " console=" + output.substring(Math.max(0, output.length() - 1500)));
            return output;
        } finally {
            boolean interrupted = Thread.interrupted();
            boolean stopped = false;
            try {
                if (process.isAlive()) process.destroyForcibly();
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (process.isAlive() && System.nanoTime() < deadline) {
                    try { process.waitFor(100, TimeUnit.MILLISECONDS); }
                    catch (InterruptedException e) { interrupted = true; }
                }
                stopped = !process.isAlive();
            } finally {
                reader.cancel(true);
                try { thread.join(1000); }
                catch (InterruptedException e) { interrupted = true; }
                if (interrupted) Thread.currentThread().interrupt();
            }
            if (!stopped) throw new IOException("QEMU process did not terminate");
        }
    }
    static boolean verified(int code, String output) {
        if (code != 0 || output.contains("BORZUX_H3_LINUX_FAIL") || output.contains("Kernel panic")) return false;
        int markers = 0;
        for (String line : output.replace("\r\n", "\n").split("\n"))
            if (line.equals("BORZUX_H3_LINUX_OK")) markers++;
        return markers == 1;
    }
}
