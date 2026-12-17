// SPDX-License-Identifier: MIT
package dev.borzux.h3probe;
import java.nio.file.*;
public final class QemuAdapterTest {
    interface Action { void run() throws Exception; }
    static void reject(Action action) throws Exception {
        try { action.run(); } catch (IllegalStateException | IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected admission refusal");
    }
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("qemu-adapter-");
        try {
            Path qemu=Files.copy(Path.of(args[0]),dir.resolve("libborzux_h3_qemu.so"));
            if (!qemu.toFile().setExecutable(true)) throw new AssertionError("chmod");
            Files.createFile(dir.resolve("linux.Image"));
            Files.createFile(dir.resolve("initramfs.cpio"));
            assert !new QemuEngineAdapter(dir.toFile(),dir.toFile(),false,5000).available();
            EngineCoordinator engines=new EngineCoordinator();
            engines.register(new QemuEngineAdapter(dir.toFile(),dir.toFile(),true,5000));
            engines.register(new NativeEngineAdapter(dir.toFile()));
            assert engines.list().get("qemu-linux-smoke");
            reject(()->engines.start("qemu-linux-smoke",false,false));
            reject(()->engines.start("qemu-linux-smoke",true,true));
            var session=engines.start("qemu-linux-smoke",true,false);
            reject(()->engines.start("qemu-linux-smoke",true,false));
            reject(()->engines.start("native-smoke",true,false));
            assert session.await().contains("BORZUX_H3_LINUX_OK") && session.ended();
            var again=engines.start("qemu-linux-smoke",true,false);
            again.stop();
            try { again.await(); throw new AssertionError("Cancelled session passed"); }
            catch(java.io.IOException expected) { assert again.ended(); }
            System.out.println("H3_QEMU_ADAPTER_LIFECYCLE_PASS");
        } finally {
            try(var paths=Files.walk(dir)) {
                for(Path p:paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
