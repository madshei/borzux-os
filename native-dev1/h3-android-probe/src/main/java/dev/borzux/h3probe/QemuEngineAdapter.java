// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import java.io.File;
import java.io.IOException;

/** Fixed packaged TCG executable and private staged fixtures only. */
final class QemuEngineAdapter implements EngineCoordinator.Adapter {
    private final File executable, kernel, initrd, work;
    private final boolean splitWx;
    private final long timeoutMs;
    QemuEngineAdapter(File installedNativeDirectory, File privateFixtureDirectory,
                      boolean splitWx, long timeoutMs) {
        executable = new File(installedNativeDirectory, "libborzux_h3_qemu.so");
        work = privateFixtureDirectory;
        kernel = new File(work, "linux.Image");
        initrd = new File(work, "initramfs.cpio");
        this.splitWx = splitWx;
        this.timeoutMs = timeoutMs;
    }
    public String id() { return "qemu-linux-smoke"; }
    public boolean available() {
        return splitWx && executable.isFile() && executable.canExecute()
            && work.isDirectory() && kernel.isFile() && initrd.isFile();
    }
    public EngineCoordinator.Session start() throws Exception {
        if (!available()) throw new IOException("QEMU fixture or split-W^X unavailable");
        return QemuBoot.launch(executable, kernel, initrd, work, timeoutMs);
    }
}
