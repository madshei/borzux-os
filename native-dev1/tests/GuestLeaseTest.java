// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.lab;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

public final class GuestLeaseTest {
    private static void mustRefuse(File dir) throws Exception {
        try (GuestLease ignored = GuestLease.acquire(dir)) {
            throw new AssertionError("Concurrent writer admitted");
        } catch (IOException expected) {
            if (!expected.getMessage().contains("already in use")) throw expected;
        }
    }
    private static void child(File dir, String mode) throws Exception {
        Process p = new ProcessBuilder(new File(System.getProperty("java.home"),"bin/java").getPath(),
            "-cp",System.getProperty("java.class.path"),GuestLeaseTest.class.getName(),
            mode,dir.getPath()).inheritIO().start();
        if (!p.waitFor(10,TimeUnit.SECONDS)) { p.destroyForcibly(); throw new AssertionError("Child timeout"); }
        if (p.exitValue()!=0) throw new AssertionError("Child exit "+p.exitValue());
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=0) {
            File dir=new File(args[1]);
            if(args[0].equals("refuse"))mustRefuse(dir);
            else if(args[0].equals("acquire"))try(GuestLease ignored=GuestLease.acquire(dir)){}
            else if(args[0].equals("quarantine")){
                try(GuestLease held=GuestLease.acquire(dir)){
                    held.retainUntilProcessExit();
                }
                mustRefuse(dir);
                child(dir,"refuse");
                System.out.println("GUEST_LEASE_QUARANTINE_HELD_PASS");
            }
            else throw new AssertionError("Invalid mode");
            return;
        }
        File dir=Files.createTempDirectory("borzux-lease-").toFile();
        File lock=new File(dir,"guest.lock");
        try {
            try(GuestLease ignored=GuestLease.acquire(dir)){
                mustRefuse(dir);
                child(dir,"refuse");
            }
            if(!lock.isFile())throw new AssertionError("Lock inode removed");
            child(dir,"acquire");
            try(GuestLease ignored=GuestLease.acquire(dir)){}
            child(dir,"quarantine");
            // OS lock must be released by process exit, not by close().
            child(dir,"acquire");
            if(!lock.isFile())throw new AssertionError("Quarantine removed lock inode");
            System.out.println("GUEST_LEASE_QUARANTINE_EXIT_RELEASE_PASS");
            System.out.println("GUEST_LEASE_PASS");
        } finally {
            Files.deleteIfExists(lock.toPath());Files.deleteIfExists(dir.toPath());
        }
    }
}
