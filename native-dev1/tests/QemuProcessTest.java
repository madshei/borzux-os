// SPDX-License-Identifier: MIT
package dev.borzux.h3probe;
import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
public final class QemuProcessTest {
    private static void test(Path root, Path fixture, String mode, boolean expected, long deadline) throws Exception {
        Path work=Files.createDirectory(root.resolve(mode));
        Path executable=Files.copy(fixture,work.resolve(mode));
        if (!executable.toFile().setExecutable(true)) throw new AssertionError("chmod");
        Path kernel=Files.createFile(work.resolve("kernel")), initrd=Files.createFile(work.resolve("initrd"));
        boolean passed=false;
        try {
            String result=QemuBoot.run(executable.toFile(),kernel.toFile(),initrd.toFile(),work.toFile(),deadline);
            passed=result.contains("BORZUX_H3_LINUX_OK");
        } catch(IOException error) {
            if(expected) throw error;
            if(mode.equals("timeout") && !error.getMessage().contains("timeout")) throw error;
            if(mode.equals("flood") && !(error.getCause()!=null && error.getCause().getMessage().contains("output limit"))) throw error;
        }
        if(passed!=expected) throw new AssertionError(mode);
        long pid=Long.parseLong(Files.readString(work.resolve("fixture.pid")).trim());
        if(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)) throw new AssertionError("Leaked process: "+mode);
        System.out.println("QEMU_PROCESS_FIXTURE_PASS "+mode);
    }
    public static void main(String[] args) throws Exception {
        Path root=Files.createTempDirectory("qemu-launch-test-");
        Path fixture=Path.of(args[0]).toAbsolutePath();
        try {
            test(root,fixture,"success",true,5000);
            test(root,fixture,"bad-exit",false,5000);
            test(root,fixture,"timeout",false,1000);
            test(root,fixture,"flood",false,5000);
            test(root,fixture,"no-shutdown",false,5000);
            test(root,fixture,"host-shutdown",false,5000);
        } finally {
            try(var paths=Files.walk(root)) {
                for(Path p:paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
        System.out.println("QEMU_PROCESS_LIFECYCLE_PASS");
    }
}
