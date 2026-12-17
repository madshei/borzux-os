// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Trusted packaged Bionic executable only. No shell, external files or caller arguments. */
final class NativeEngineAdapter implements EngineCoordinator.Adapter {
    private final File executable;
    NativeEngineAdapter(File installedNativeDirectory) {
        executable = new File(installedNativeDirectory, "libborzux_h3_exec.so");
    }
    @Override public String id() { return "native-smoke"; }
    @Override public boolean available() { return executable.isFile() && executable.canExecute(); }
    @Override public EngineCoordinator.Session start() throws IOException {
        if (!available()) throw new IOException("Packaged executable absent");
        ProcessBuilder builder = new ProcessBuilder(executable.getAbsolutePath());
        builder.redirectErrorStream(true);
        builder.environment().clear();
        builder.environment().put("PATH", "/system/bin");
        builder.environment().put("LC_ALL", "C");
        Process process = builder.start();
        try { return new NativeSession(process); }
        catch (IOException | RuntimeException | Error failure) { process.destroyForcibly(); throw failure; }
    }
    private static final class NativeSession implements EngineCoordinator.Session {
        private final Process process;
        private final FutureTask<String> reader;
        private final Thread thread;
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        private volatile boolean ended;
        NativeSession(Process process) throws IOException {
            this.process = process;
            process.getOutputStream().close();
            reader = new FutureTask<>(() -> {
                try (InputStream in = process.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    for (int b; (b = in.read()) != -1;) {
                        if (out.size() >= 64) { process.destroyForcibly(); throw new IOException("Native output limit"); }
                        out.write(b);
                    }
                    return new String(out.toByteArray(), StandardCharsets.US_ASCII);
                }
            });
            thread = new Thread(reader, "BorzuxNativeOutput");
            thread.setDaemon(true);
            thread.start();
        }
        public String engine() { return "native-smoke"; }
        public boolean ended() { return ended; }
        public void stop() { if (!ended) { cancelled.set(true); process.destroyForcibly(); } }
        public synchronized String await() throws Exception {
            if (ended) throw new IllegalStateException("Session already consumed");
            try {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0 || !process.waitFor(remaining, TimeUnit.NANOSECONDS))
                    throw new IOException("Native process timeout");
                String output = reader.get(1, TimeUnit.SECONDS);
                if (cancelled.get() || process.exitValue() != 0 || !"BORZUX_H3_OK\n".equals(output))
                    throw new IOException("Native process failed or cancelled");
                return output;
            } finally {
                boolean interrupted = Thread.interrupted();
                try {
                    if (process.isAlive()) process.destroyForcibly();
                    long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                    while (process.isAlive() && System.nanoTime() < until) {
                        try { process.waitFor(100, TimeUnit.MILLISECONDS); }
                        catch (InterruptedException error) { interrupted = true; }
                    }
                    reader.cancel(true);
                    try { thread.join(1000); } catch (InterruptedException error) { interrupted = true; }
                    ended = !process.isAlive() && !thread.isAlive();
                    if (!ended) throw new IOException("Native termination not confirmed");
                } finally { if (interrupted) Thread.currentThread().interrupt(); }
            }
        }
    }
}
