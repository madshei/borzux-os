// SPDX-License-Identifier: MIT
package dev.borzux.h3probe;
public final class QemuBootTest {
    public static void main(String[] args) {
        check(QemuBoot.verified(0,"boot\r\nBORZUX_H3_LINUX_OK\r\n"));
        check(!QemuBoot.verified(1,"BORZUX_H3_LINUX_OK\n"));
        check(!QemuBoot.verified(0,"prefix BORZUX_H3_LINUX_OK\n"));
        check(!QemuBoot.verified(0,"BORZUX_H3_LINUX_OK\nBORZUX_H3_LINUX_OK\n"));
        check(!QemuBoot.verified(0,"BORZUX_H3_LINUX_OK\nKernel panic"));
        check(!QemuBoot.verified(0,"BORZUX_H3_LINUX_FAIL\n"));
        System.out.println("QEMU_BOOT_VERDICT_TEST_PASS");
    }
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Invalid boot verdict");
    }
}
