// SPDX-License-Identifier: MIT
package dev.borzux.h3probe;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

public final class NativeEngineAdapterTest {
    interface Action { void run() throws Exception; }
    static void reject(Action action) throws Exception {
        try { action.run(); } catch (Exception expected) { return; }
        throw new AssertionError("Expected rejection");
    }
    static void fixture(Path path, String body) throws Exception {
        Files.writeString(path, "#!/bin/sh\n"+body+"\n");
        if (!path.toFile().setExecutable(true)) throw new AssertionError("chmod");
    }
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("borzux-native-adapter-test");
        Path executable=dir.resolve("libborzux_h3_exec.so");
        try {
            EngineCoordinator registry=new EngineCoordinator();
            registry.register(new NativeEngineAdapter(dir.toFile()));
            assert !registry.list().get("native-smoke");
            reject(()->registry.start("native-smoke",true,false));
            fixture(executable,"printf 'BORZUX_H3_OK\\n'");
            assert registry.list().get("native-smoke");
            reject(()->registry.start("native-smoke",false,false));
            reject(()->registry.start("native-smoke",true,true));
            var first=registry.start("native-smoke",true,false);
            reject(()->registry.start("native-smoke",true,false));
            assert first.await().equals("BORZUX_H3_OK\n") && first.ended();
            fixture(executable,"printf 'BORZUX_H3_OK\\n'; exit 1");
            var bad=registry.start("native-smoke",true,false);
            reject(bad::await); assert bad.ended();
            fixture(executable,"while :; do :; done");
            var stopped=registry.start("native-smoke",true,false);
            stopped.stop(); reject(stopped::await); assert stopped.ended();
            fixture(executable,"while :; do printf 1234567890; done");
            var flood=registry.start("native-smoke",true,false);
            reject(flood::await); assert flood.ended();
            fixture(executable,"while :; do :; done");
            var timeout=registry.start("native-smoke",true,false);
            reject(timeout::await); assert timeout.ended();
            System.out.println("H3_NATIVE_ADAPTER_LIFECYCLE_PASS");
        } finally { Files.deleteIfExists(executable); Files.deleteIfExists(dir); }
    }
}
