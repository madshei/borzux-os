// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
// AArch64 bare-metal fixture for QEMU virt; no Linux, disk or host services.
.section .text
.global _start
_start:
    mov x0, #0
    mov x1, #1
1:  add x0, x0, x1
    add x1, x1, #1
    cmp x1, #4096
    b.ls 1b
    movz x3, #0x0800
    movk x3, #0x0080, lsl #16
    cmp x0, x3
    b.ne 4f
    adr x1, message
    mov x2, #0x09000000
2:  ldrb w0, [x1], #1
    cbz w0, 4f
3:  ldr w4, [x2, #0x18]
    tbnz w4, #5, 3b
    str w0, [x2]
    b 2b
4:  movz x0, #8
    movk x0, #0x8400, lsl #16
    hvc #0
5:  wfe
    b 5b
message:
    .asciz "BORZUX_H3_OK\n"
