/* SPDX-License-Identifier: MIT */
ENTRY(_start)
PHDRS { code PT_LOAD FLAGS(5); }
SECTIONS {
    . = 0x40080000;
    .text : { *(.text*) } :code
    /DISCARD/ : { *(.note*) *(.comment*) }
}
