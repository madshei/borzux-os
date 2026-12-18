// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.lab;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.util.HashSet;
import java.util.Set;

/** Conservative one-writer lease for the entire app-private guest directory.
 * All engines and image operations must use this same permanent lock inode.
 * Never unlink or replace guest.lock. The OS releases locks on process exit.
 */
public final class GuestLease implements AutoCloseable {
    private static final Set<String> ACTIVE = new HashSet<>();
    // Strong references keep quarantined file descriptors and OS locks alive
    // until process exit. Never unlink the permanent lock inode.
    private static final Set<GuestLease> QUARANTINED = new HashSet<>();
    private final String path;
    private final RandomAccessFile file;
    private final FileLock lock;
    private boolean closed, retained;
    private GuestLease(String path, RandomAccessFile file, FileLock lock) {
        this.path = path; this.file = file; this.lock = lock;
    }
    public static GuestLease acquire(File directory) throws IOException {
        String path = new File(directory, "guest.lock").getCanonicalPath();
        // Reject before opening another channel: closing a second descriptor
        // can release POSIX process locks on the same inode.
        synchronized (ACTIVE) {
            if (!ACTIVE.add(path)) throw new IOException("Guest storage already in use");
        }
        RandomAccessFile file = null;
        boolean acquired = false;
        try {
            file = new RandomAccessFile(path, "rw");
            FileLock lock;
            try { lock = file.getChannel().tryLock(); }
            catch (OverlappingFileLockException e) { throw new IOException("Guest storage already in use", e); }
            if (lock == null) throw new IOException("Guest storage already in use");
            GuestLease lease = new GuestLease(path, file, lock);
            acquired = true;
            return lease;
        } finally {
            if (!acquired) {
                try { if (file != null) file.close(); }
                finally { synchronized (ACTIVE) { ACTIVE.remove(path); } }
            }
        }
    }
    /** Fail closed when an engine may still access storage. Process exit is
     * the only release path; this does not assert a clean guest shutdown. */
    public synchronized void retainUntilProcessExit() {
        if (closed) throw new IllegalStateException("Guest lease already closed");
        retained = true;
        synchronized (ACTIVE) { QUARANTINED.add(this); }
    }
    @Override public synchronized void close() throws IOException {
        if (closed || retained) return;
        closed = true;
        try { lock.release(); } finally {
            try { file.close(); } finally { synchronized (ACTIVE) { ACTIVE.remove(path); } }
        }
    }
}
