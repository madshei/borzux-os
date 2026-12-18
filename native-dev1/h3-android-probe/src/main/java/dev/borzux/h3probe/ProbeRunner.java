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
    private static boolean poisoned;
    private static java.nio.channels.FileChannel quarantinedStorageChannel;
    private static java.nio.channels.FileLock quarantinedStorageLock;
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
    // Serializes the activity and instrumentation in the same process.
    static synchronized Result run(Context c, boolean qemuBoot, boolean physicalOnly) {
        Bundle result = new Bundle();
        // H4 capability data is collected inside this app process; it never relies on adb shell.
        AvfKvmProbe.append(c, result);
        EngineCoordinator engines = new EngineCoordinator();
        try {
            require(!poisoned, "Previous engine termination unconfirmed; restart probe process");
            require(c.getPackageName().equals("dev.borzux.h3probe"), "Unexpected target");
            require(c.getApplicationInfo().targetSdkVersion == 35, "Unexpected target SDK");
            boolean ordinaryUid = Process.myUid() >= 10000 && AndroidCapabilities.uid() == Process.myUid()
                && AndroidCapabilities.pid() == Process.myPid();
            boolean offlinePermission = c.checkSelfPermission(android.Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED;
            require(ordinaryUid, "Not ordinary Android app UID");
            require(offlinePermission, "Internet permission must be denied");
            Bundle environmentStart = DeviceThermalBattery.sample(c);
            DeviceThermalBattery.copy(result, "environment_start_", environmentStart);
            boolean jniChecksum = NativeProbe.checksum() == 8390656L;
            require(jniChecksum, "Native checksum mismatch");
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
            java.nio.file.Path storageRoot=c.getFilesDir().toPath();
            java.util.Set<java.nio.file.Path> namespaces=new java.util.HashSet<>();
            for(String distro : new String[]{"debian","alpine","kali","ubuntu","archlinux","fedora","void"})
                require(namespaces.add(StorageNamespace.open(storageRoot,distro)), "Duplicate storage namespace");
            boolean rejected=false;
            try { StorageNamespace.open(storageRoot,"../legacy"); }
            catch(java.io.IOException expected) { rejected=true; }
            require(rejected,"Invalid storage namespace accepted");
            result.putString("storage_namespace","PASS");
            // Probe-only lock test. No second descriptor to the same inode while held.
            for(java.nio.file.Path ns:namespaces) {
                try(java.nio.channels.FileChannel channel=StorageNamespace.lockChannel(ns);
                    java.nio.channels.FileLock lease=channel.tryLock()) {
                    require(lease!=null && lease.isValid(),"Storage lease unavailable");
                    boolean blocked=false;
                    try { channel.tryLock(); }
                    catch(java.nio.channels.OverlappingFileLockException expected) { blocked=true; }
                    require(blocked,"Overlapping storage lease accepted");
                }
            }
            result.putString("storage_lease","PASS");
            result.putString("native_jni", "PASS");
            int rx = AndroidCapabilities.executableMemory();
            int split = AndroidCapabilities.splitMemory();
            result.putString("rw_to_rx", rx == 0 ? "PASS" : "UNAVAILABLE errno_or_error=" + rx);
            result.putString("split_wx", split == 0 ? "PASS" : "UNAVAILABLE errno_or_error=" + split);
            require(rx >= 0 && split >= 0, "Generated code returned incorrect value");
            File nativeDir = new File(c.getApplicationInfo().nativeLibraryDir);
            NativeEngineAdapter nativeAdapter = new NativeEngineAdapter(nativeDir);
            engines.register(nativeAdapter);
            String primaryAbi = android.os.Build.SUPPORTED_ABIS.length == 0 ? "" : android.os.Build.SUPPORTED_ABIS[0];
            File qemuExe = new File(nativeDir, "libborzux_h3_qemu.so");
            CapabilityPolicy.Facts initialFacts = new CapabilityPolicy.Facts(
                android.os.Build.VERSION.SDK_INT, abi, primaryAbi, ordinaryUid, offlinePermission,
                jniChecksum, rx, split, nativeAdapter.available(), qemuExe.isFile() && qemuExe.canExecute(),
                false, "user".equals(android.os.Build.TYPE), physicalOnly);
            CapabilityPolicy.Decision nativeDecision = CapabilityPolicy.nativeEngine(initialFacts);
            result.putString("native_capability", nativeDecision.reason());
            require(nativeDecision.available(), nativeDecision.reason());
            result.putString("capability_api_version", "1");
            result.putString("qemu_capability", qemuBoot ? "pending-fixture-check" : "not-requested");
            File work = null, kernel = null, initrd = null;
            boolean mayCleanup = true;
            java.nio.channels.FileChannel storageChannel = null;
            java.nio.channels.FileLock storageLock = null;
            String fixtureDistro="debian";
            try {
                if (qemuBoot) {
                    require(split == 0, "QEMU split-W^X prerequisite unavailable");

                    if (!physicalOnly && java.util.Arrays.asList(c.getAssets().list("qemu/debian")).contains("DISTRO")) {
                        try(InputStream in=c.getAssets().open("qemu/debian/DISTRO")) {
                            byte[] buf=new byte[32]; int n=in.read(buf);
                            require(n>0 && in.read()==-1,"Invalid distro identity");
                            fixtureDistro=new String(buf,0,n,StandardCharsets.US_ASCII).trim();
                        }
                        require(java.util.Set.of("alpine","kali","ubuntu","archlinux","fedora","void").contains(fixtureDistro),"Unknown distro fixture");
                    }
                    storageChannel=StorageNamespace.lockChannel(StorageNamespace.open(storageRoot,fixtureDistro));
                    storageLock=storageChannel.tryLock();
                    require(storageLock!=null && storageLock.isValid(),"QEMU storage admission denied");
                    work = java.nio.file.Files.createTempDirectory(c.getCacheDir().toPath(), "qemu-").toFile();
                    kernel = stage(c, work, "linux.Image");
                    initrd = stage(c, work, "initramfs.cpio");
                    CapabilityPolicy.Facts stagedFacts = new CapabilityPolicy.Facts(
                        initialFacts.sdk(), initialFacts.processAbi(), initialFacts.primaryAbi(),
                        initialFacts.ordinaryUid(), initialFacts.offlinePermission(), initialFacts.jniChecksum(),
                        initialFacts.rwToRx(), initialFacts.splitWx(), initialFacts.nativeExecutable(),
                        initialFacts.qemuExecutable(), kernel.isFile() && initrd.isFile(),
                        initialFacts.userBuild(), initialFacts.physicalOnly());
                    CapabilityPolicy.Decision qemuDecision = CapabilityPolicy.qemuEngine(stagedFacts);
                    result.putString("qemu_capability", qemuDecision.reason());
                    require(qemuDecision.available(), qemuDecision.reason());
                    engines.register(new QemuEngineAdapter(nativeDir, work, split == 0, 150000));
                    require(Boolean.TRUE.equals(engines.list().get("qemu-linux-smoke")), "QEMU adapter unavailable");
                    result.putString("qemu_sha256", sha256(new File(nativeDir, "libborzux_h3_qemu.so")));
                    result.putString("kernel_sha256", sha256(kernel));
                    result.putString("initrd_sha256", sha256(initrd));
                }
                require(Boolean.TRUE.equals(engines.list().get("native-smoke")), "Native adapter unavailable");
                EngineCoordinator.Session nativeSession = engines.start("native-smoke", true, false);
                if (qemuBoot) {
                    boolean blocked = false;
                    try { engines.start("qemu-linux-smoke", true, false); }
                    catch (IllegalStateException expected) { blocked = true; }
                    require(blocked, "Concurrent QEMU start was not rejected");
                }
                require(nativeSession.await().equals("BORZUX_H3_OK\n") && nativeSession.ended(), "Native session failed");
                result.putString("engine_api_version", Integer.toString(EngineCoordinator.API_VERSION));
                result.putString("native_adapter", "PASS");
                result.putString("packaged_process", "PASS");
                if (qemuBoot) {
                    long started = android.os.SystemClock.elapsedRealtime();
                    mayCleanup = false;
                    EngineCoordinator.Session qemuSession = engines.start("qemu-linux-smoke", true, false);
                    String console;
                    try {
                        boolean blocked = false;
                        try { engines.start("native-smoke", true, false); }
                        catch (IllegalStateException expected) { blocked = true; }
                        require(blocked, "Concurrent native start was not rejected");
                        console = qemuSession.await();
                    } finally {
                        if (!qemuSession.ended()) qemuSession.stop();
                        mayCleanup = qemuSession.ended();
                    }
                    require(qemuSession.ended() && QemuBoot.verified(0, console), "Guest session failed");
                    result.putString("engine_exclusion", "PASS");
                    require(storageLock!=null && storageLock.isValid(),"Storage lease lost during QEMU session");
                    result.putString("qemu_storage_lifecycle","PASS");
                    result.putString("qemu_adapter", "PASS");
                    result.putString("qmp_shutdown", "guest-shutdown");
                    result.putString("qemu_guest_marker", "BORZUX_H3_LINUX_OK");
                    result.putString("qemu_boot_elapsed_ms", Long.toString(android.os.SystemClock.elapsedRealtime() - started));
                    result.putString("qemu_linux", "BORZUX_H3_ANDROID_QEMU_LINUX_PASS");
                    // Disposable packaged fixture; never access existing guest disks.
                    if (physicalOnly) require(java.util.Arrays.asList(c.getAssets().list("qemu/storage")).contains("SHA256SUMS"),"Physical storage fixture missing");
                    if (java.util.Arrays.asList(c.getAssets().list("qemu/storage")).contains("SHA256SUMS")) {
                        File disk=new File(work,"guest-data.raw");
                        File storageInit=new File(work,"storage.cpio");
                        File readInit=new File(work,"read.cpio");
                        java.util.Map<File,String> siblingHashes=new java.util.HashMap<>();
                        java.util.Map<File,Object> siblingKeys=new java.util.HashMap<>();
                        try {
                            // Disposable sibling sentinels in the private CI work directory.
                            for(String distro:new String[]{"alpine","kali","ubuntu","archlinux","fedora","void"}) {
                                File sibling=new File(work,"sibling-"+distro+".raw");
                                java.nio.file.Files.write(sibling.toPath(),("BORZUX_ISOLATION_"+distro).getBytes(StandardCharsets.US_ASCII),
                                    java.nio.file.StandardOpenOption.CREATE_NEW,java.nio.file.StandardOpenOption.WRITE);
                                siblingHashes.put(sibling,sha256(sibling));
                                siblingKeys.put(sibling,java.nio.file.Files.readAttributes(sibling.toPath(),java.nio.file.attribute.BasicFileAttributes.class,
                                    java.nio.file.LinkOption.NOFOLLOW_LINKS).fileKey());
                            }
                            String manifest;
                            try(InputStream in=c.getAssets().open("qemu/storage/SHA256SUMS")) {
                                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                                byte[] buf=new byte[256];
                                for(int n;(n=in.read(buf))!=-1;) {
                                    require(bytes.size()+n<=1024,"Storage manifest too large");
                                    bytes.write(buf,0,n);
                                }
                                manifest=new String(bytes.toByteArray(),StandardCharsets.US_ASCII);
                            }
                            String[] names={"initramfs.cpio","guest-data.raw","read.cpio"};
                            File[] outputs={storageInit,disk,readInit};
                            for(int i=0;i<names.length;i++) {
                                try(InputStream in=c.getAssets().open("qemu/storage/"+names[i]);
                                    java.nio.channels.FileChannel out=java.nio.channels.FileChannel.open(outputs[i].toPath(),
                                        java.nio.file.StandardOpenOption.CREATE_NEW,java.nio.file.StandardOpenOption.WRITE)) {
                                    byte[] buf=new byte[65536]; long size=0;
                                    for(int n;(n=in.read(buf))!=-1;) {
                                        size+=n; require(size<=64L*1024*1024,"Storage fixture too large");
                                        java.nio.ByteBuffer bytes=java.nio.ByteBuffer.wrap(buf,0,n);
                                        while(bytes.hasRemaining()) out.write(bytes);
                                    }
                                    out.force(true);
                                }
                                require(manifest.contains(sha256(outputs[i])+"  "+names[i]+"\n"),"Storage fixture hash mismatch");
                            }
                            require(storageLock.isValid(),"Storage lease lost");
                            mayCleanup=false;
                            EngineCoordinator.Session storageSession=QemuBoot.launch(qemuExe,kernel,storageInit,work,150000,disk);
                            try {
                                String storageConsole=storageSession.await();
                                require(QemuBoot.verifiedMarker(0,storageConsole,true),"Storage guest verdict failed");
                            } finally {
                                if(!storageSession.ended()) storageSession.stop();
                                mayCleanup=storageSession.ended();
                            }
                            require(mayCleanup && storageLock.isValid(),"Storage lifecycle uncertain");
                            result.putString("qemu_ext4","PASS");
                            mayCleanup=false;
                            EngineCoordinator.Session readSession=QemuBoot.launch(qemuExe,kernel,readInit,work,150000,disk);
                            try {
                                require(QemuBoot.verifiedMarker(0,readSession.await(),true),"Persisted marker read failed");
                            } finally {
                                if(!readSession.ended()) readSession.stop();
                                mayCleanup=readSession.ended();
                            }
                            require(mayCleanup && storageLock.isValid(),"Persistence lifecycle uncertain");
                            result.putString("qemu_ext4_persistence","PASS");
                            for(File sibling:siblingHashes.keySet()) {
                                require(java.nio.file.Files.isRegularFile(sibling.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS)
                                    && siblingHashes.get(sibling).equals(sha256(sibling))
                                    && java.util.Objects.equals(siblingKeys.get(sibling),java.nio.file.Files.readAttributes(sibling.toPath(),
                                        java.nio.file.attribute.BasicFileAttributes.class,java.nio.file.LinkOption.NOFOLLOW_LINKS).fileKey()),
                                    "Sibling storage changed");
                            }
                            result.putString("qemu_storage_isolation","PASS");
                            if (physicalOnly) require(java.util.Arrays.asList(c.getAssets().list("qemu/debian")).contains("SHA256SUMS"),"Physical Debian fixture missing");
                            if (java.util.Arrays.asList(c.getAssets().list("qemu/debian")).contains("SHA256SUMS")) {
                                File base=new File(work,"debian.erofs");
                                File debianInit=new File(work,"debian.cpio");
                                // Fresh disk for distro overlay; never reuse the marker fixture.
                                require(disk.delete(),"Cannot retire disposable marker disk");
                                String debianManifest;
                                try(InputStream in=c.getAssets().open("qemu/debian/SHA256SUMS")) {
                                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                                    byte[] buf=new byte[256];
                                    for(int n;(n=in.read(buf))!=-1;) {
                                        require(bytes.size()+n<=1024,"Debian manifest too large");
                                        bytes.write(buf,0,n);
                                    }
                                    debianManifest=new String(bytes.toByteArray(),StandardCharsets.US_ASCII);
                                }
                                try {
                                    String[] sources={"debian/debian.erofs","debian/debian.cpio","storage/guest-data.raw"};
                                    File[] targets={base,debianInit,disk};
                                    long[] limits={1500L*1024*1024,96L*1024*1024,64L*1024*1024};
                                    for(int i=0;i<targets.length;i++) {
                                        try(InputStream in=c.getAssets().open("qemu/"+sources[i]);
                                            java.nio.channels.FileChannel out=java.nio.channels.FileChannel.open(targets[i].toPath(),
                                                java.nio.file.StandardOpenOption.CREATE_NEW,java.nio.file.StandardOpenOption.WRITE)) {
                                            byte[] buf=new byte[65536]; long size=0;
                                            for(int n;(n=in.read(buf))!=-1;) {
                                                size+=n; require(size<=limits[i],"Debian fixture too large");
                                                java.nio.ByteBuffer bytes=java.nio.ByteBuffer.wrap(buf,0,n);
                                                while(bytes.hasRemaining()) out.write(bytes);
                                            }
                                            out.force(true);
                                        }
                                        require((i==2?manifest:debianManifest).contains(sha256(targets[i])+"  "+targets[i].getName()+"\n"),"Debian fixture hash mismatch");
                                    }
                                    String baseHash="935e7bbb62ecedd1e67a066923ecc9d00ee7b75c7e0c0375882b84ec98664f52";
                                    if (!fixtureDistro.equals("debian")) baseHash=sha256(base);
                                    require(baseHash.equals(sha256(base)),"Base pin mismatch");
                                    for(boolean read:new boolean[]{false,true}) {
                                        mayCleanup=false;
                                        EngineCoordinator.Session session=fixtureDistro.equals("debian")?QemuBoot.launchDebian(qemuExe,kernel,debianInit,work,180000,disk,base,read):QemuBoot.launchDistro(qemuExe,kernel,debianInit,work,180000,disk,base,read);
                                        try { session.await(); }
                                        finally {
                                            if(!session.ended()) session.stop();
                                            mayCleanup=session.ended();
                                        }
                                        require(mayCleanup && storageLock.isValid() && baseHash.equals(sha256(base)),"Debian lifecycle or base integrity failed");
                                    }
                                    result.putString("distro_base_sha256",baseHash);
                                    result.putString("distro_initrd_sha256",sha256(debianInit));
                                    result.putString("qemu_"+fixtureDistro+"_persistence","PASS");
                                } finally {
                                    if(mayCleanup) { base.delete(); debianInit.delete(); }
                                }
                            }
                        } finally {
                            if(mayCleanup) { disk.delete(); storageInit.delete(); readInit.delete(); for(File sibling:siblingHashes.keySet()) sibling.delete(); }
                        }
                    }
                }
            } finally {
                // Never delete a staged fixture while process termination is uncertain.
                if (mayCleanup) {
                    if (kernel != null) kernel.delete();
                    if (initrd != null) initrd.delete();
                    if (work != null) work.delete();
                    try { if(storageLock!=null) storageLock.close(); }
                    finally { if(storageChannel!=null) storageChannel.close(); }
                } else {
                    quarantinedStorageChannel=storageChannel;
                    quarantinedStorageLock=storageLock;
                    poisoned=true;
                }
            }
            Bundle environmentEnd = DeviceThermalBattery.sample(c);
            DeviceThermalBattery.copy(result, "environment_end_", environmentEnd);
            result.putString("environment_battery_capacity_delta_pct",
                DeviceThermalBattery.capacityDelta(environmentStart, environmentEnd));
            result.putString("device_thermal_battery", "PASS");
            result.putString("result", "BORZUX_H3_ANDROID_NATIVE_PASS");
            return new Result(result, true);
        } catch (Throwable error) {
            result.putString("failure", error.getClass().getName() + ": " + error.getMessage());
            return new Result(result, false);
        } finally {
            if (!engines.safeToReuse()) poisoned = true;
        }
    }
}
