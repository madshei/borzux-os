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
import java.util.concurrent.atomic.AtomicBoolean;

/** CI-only fixed diskless Linux boot. No untrusted arguments, disk or NIC. */
final class QemuBoot {
    static final int OUTPUT_LIMIT = 131072;
    private QemuBoot() {}
    static String run(File executable, File kernel, File initrd, File work, long timeoutMs) throws Exception {
        return launch(executable, kernel, initrd, work, timeoutMs).await();
    }
    static EngineCoordinator.Session launch(File executable, File kernel, File initrd, File work, long timeoutMs) throws Exception {
        return launch(executable,kernel,initrd,work,timeoutMs,null);
    }
    static EngineCoordinator.Session launch(File executable, File kernel, File initrd, File work, long timeoutMs, File disk) throws Exception {
        return launchFixed(executable,kernel,initrd,work,timeoutMs,disk,null,null,false);
    }
    static EngineCoordinator.Session launchDebian(File executable, File kernel, File initrd, File work, long timeoutMs, File disk, File base, boolean read) throws Exception {
        if (disk==null || base==null || !base.getCanonicalFile().equals(new File(work.getCanonicalFile(),"debian.erofs")) ||
            !java.nio.file.Files.isRegularFile(base.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS) || base.length()!=142106624L)
            throw new IOException("Invalid Debian base fixture");
        return launchFixed(executable,kernel,initrd,work,timeoutMs,disk,base,read?"read":"write",false);
    }
    static EngineCoordinator.Session launchDistro(File executable, File kernel, File initrd, File work, long timeoutMs, File disk, File base, boolean read) throws Exception {
        if(disk==null || base==null || !base.getCanonicalFile().equals(new File(work.getCanonicalFile(),"debian.erofs")) || !java.nio.file.Files.isRegularFile(base.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS) || base.length()<=0 || base.length()>1500L*1024*1024 || base.length()%512!=0) throw new IOException("Invalid distro base");
        return launchFixed(executable,kernel,initrd,work,timeoutMs,disk,base,read?"read":"write",true);
    }
    private static EngineCoordinator.Session launchFixed(File executable, File kernel, File initrd, File work, long timeoutMs, File disk, File base, String phase, boolean multi) throws Exception {
        if (disk!=null && (!disk.getCanonicalFile().equals(new File(work.getCanonicalFile(),"guest-data.raw")) ||
            !java.nio.file.Files.isRegularFile(disk.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS) ||
            disk.length()!=64L*1024*1024)) throw new IOException("Invalid disposable disk");
        if (!executable.isFile() || !kernel.isFile() || !initrd.isFile() || !work.isDirectory())
            throw new IOException("Missing trusted QEMU fixture");
        if (timeoutMs < 1 || timeoutMs > 180000) throw new IllegalArgumentException("Invalid timeout");
        ProcessBuilder builder = new ProcessBuilder(executable.getAbsolutePath(),
            "-no-user-config", "-nodefaults", "-machine", "virt", "-cpu", "cortex-a57",
            "-accel", "tcg,split-wx=on", "-smp", "1", "-m", "512M", "-display", "none",
            "-monitor", "none", "-qmp", "stdio", "-S", "-serial", "file:/proc/self/fd/2", "-nic", "none",
            "-action", "reboot=reset,shutdown=poweroff,panic=exit-failure",
            "-L", work.getAbsolutePath(), "-kernel", kernel.getAbsolutePath(),
            "-initrd", initrd.getAbsolutePath(), "-append", "console=ttyAMA0 rdinit=/init quiet panic=0");
        if (disk!=null) {
            // Fixed relative filename; no caller-supplied QEMU options.
            java.util.Collections.addAll(builder.command(),
                "-blockdev","{\"driver\":\"file\",\"filename\":\"guest-data.raw\",\"node-name\":\"file0\",\"cache\":{\"direct\":false,\"no-flush\":false}}",
                "-blockdev","{\"driver\":\"raw\",\"file\":\"file0\",\"node-name\":\"disk0\"}",
                "-device",base==null?"virtio-blk-device,drive=disk0":"virtio-blk-device,drive=disk0,serial="+(multi?"BXDISTRODATA":"BXDEBIANDATA"));
        }
        if (base!=null) {
            builder.command().set(builder.command().indexOf("-append")+1,"console=ttyAMA0 rdinit=/init loglevel=7 bx.phase="+phase+" panic=0");
            java.util.Collections.addAll(builder.command(),
                "-blockdev","{\"driver\":\"file\",\"filename\":\"debian.erofs\",\"node-name\":\"basefile\",\"read-only\":true}",
                "-blockdev","{\"driver\":\"raw\",\"file\":\"basefile\",\"node-name\":\"base\",\"read-only\":true}",
                "-device","virtio-blk-device,drive=base,serial="+(multi?"BXDISTROBASE":"BXDEBIANBASE"));
        }
        builder.directory(work).redirectErrorStream(false);
        builder.environment().clear();
        builder.environment().put("PATH", "/system/bin");
        builder.environment().put("HOME", work.getAbsolutePath());
        builder.environment().put("TMPDIR", work.getAbsolutePath());
        builder.environment().put("LC_ALL", "C");
        Process process = builder.start();
        try { return new BootSession(process, timeoutMs, disk!=null,phase); }
        catch (Exception | Error failure) { process.destroyForcibly(); throw failure; }
    }

    private static final class BootSession implements EngineCoordinator.Session {
        private final Process process;
        private final FutureTask<String> reader;
        private final Thread thread, qmpThread;
        private final FutureTask<Void> qmp;
        private final long deadline;
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private volatile boolean ended;
        private final boolean storage;
        private final String phase;
        BootSession(Process process, long timeoutMs, boolean storage,String phase) throws IOException {
            this.phase=phase;
            this.storage=storage;
            this.process = process;
            deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            reader = new FutureTask<>(() -> {
                try (InputStream in = process.getErrorStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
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
            thread = new Thread(reader, "BorzuxQemuOutput");
            thread.setDaemon(true);
            qmp = new FutureTask<>(() -> {
                try (InputStream in = process.getInputStream(); java.io.OutputStream out = process.getOutputStream()) {
                    QmpShutdown.confirm(in, out);
                    return null;
                } catch (IOException | RuntimeException error) {
                    process.destroyForcibly();
                    throw error;
                }
            });
            qmpThread = new Thread(qmp, "BorzuxQmp");
            qmpThread.setDaemon(true);
            thread.start();
            qmpThread.start();
        }
        public String engine() { return "qemu-linux-smoke"; }
        public boolean ended() { return ended; }
        public void stop() { if (!ended) { cancelled.set(true); process.destroyForcibly(); } }
        public synchronized String await() throws Exception {
            if (ended) throw new IllegalStateException("Session already consumed");
            try {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0 || !process.waitFor(remaining, TimeUnit.NANOSECONDS))
                    throw new IOException("QEMU boot timeout");
                String output;
                try { output = reader.get(5, TimeUnit.SECONDS); }
                catch (ExecutionException e) { throw new IOException("QEMU console read failed", e.getCause()); }
                if (cancelled.get() || !(phase==null?verifiedMarker(process.exitValue(), output, storage):verifiedDebian(process.exitValue(),output,phase)))
                    throw new IOException("QEMU Linux boot failed or cancelled: exit=" + process.exitValue() +
                        " console=" + output.substring(Math.max(0, output.length() - 1500)));
                try { qmp.get(5, TimeUnit.SECONDS); }
                catch (ExecutionException e) { throw new IOException("QMP guest shutdown unconfirmed", e.getCause()); }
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
                    qmp.cancel(true);
                    try { thread.join(1000); qmpThread.join(1000); } catch (InterruptedException error) { interrupted = true; }
                    ended = !process.isAlive() && !thread.isAlive() && !qmpThread.isAlive();
                    if (!ended) throw new IOException("QEMU termination not confirmed");
                } finally { if (interrupted) Thread.currentThread().interrupt(); }
            }
        }
    }
    static boolean verifiedDebian(int code,String output,String phase) {
        if(code!=0 || !("write".equals(phase)||"read".equals(phase)) || output.contains("BORZUX_H3_PERSIST_FAIL") || output.contains("Kernel panic")) return false;
        int success=0, expected=0, unexpected=0;
        for(String line:output.replace("\r\n","\n").split("\n")) {
            if(line.equals("BORZUX_H3_PERSIST_OK")) success++;
            if(line.equals("BORZUX_PERSIST_"+phase.toUpperCase(java.util.Locale.ROOT)+"_OK")) expected++;
            if(line.equals("BORZUX_PERSIST_"+("write".equals(phase)?"READ":"WRITE")+"_OK")) unexpected++;
        }
        return success==1 && expected==1 && unexpected==0;
    }
    static boolean verified(int code, String output) {
        return verifiedMarker(code,output,false);
    }
    static boolean verifiedMarker(int code,String output,boolean storage) {
        if (code != 0 || output.contains("BORZUX_H3_STORAGE_FAIL") || output.contains("BORZUX_H3_LINUX_FAIL") || output.contains("Kernel panic")) return false;
        int markers = 0;
        for (String line : output.replace("\r\n", "\n").split("\n"))
            if (line.equals(storage?"BORZUX_H3_STORAGE_OK":"BORZUX_H3_LINUX_OK")) markers++;
        return markers == 1;
    }
}
