# SPDX-License-Identifier: MIT
# Copyright (C) 2026 Madshei
"""Narrow QEMU 11.1.4 Bionic compatibility; fail if upstream context changes."""
import pathlib
import sys

root = pathlib.Path(sys.argv[1])
def replace(path, old, new):
    p = root / path
    text = p.read_text()
    if text.count(old) != 1:
        raise RuntimeError(f"Unexpected upstream context: {path}")
    p.write_text(text.replace(old, new, 1))

replace("meson.build", """rt = not_found
if host_os != 'windows'
  have_shm_open = cc.has_function('shm_open')""", """# Bionic has no POSIX named shared memory or separate librt.
borzux_android = cc.get_define('__ANDROID__') == '1'
rt = not_found
if host_os != 'windows' and not borzux_android
  have_shm_open = cc.has_function('shm_open')""")
replace("meson.build", "have_ivshmem = config_host_data.get('CONFIG_EVENTFD')",
    "have_ivshmem = not borzux_android and config_host_data.get('CONFIG_EVENTFD')")
replace("util/oslib-posix.c", '#include "qemu/mmap-alloc.h"',
    '#include "qemu/mmap-alloc.h"\n#ifdef __ANDROID__\n#include "qemu/memfd.h"\n#endif')
replace("util/oslib-posix.c", """int qemu_shm_alloc(size_t size, Error **errp)
{
    g_autoptr(GString) shm_name""", """int qemu_shm_alloc(size_t size, Error **errp)
{
#ifdef __ANDROID__
    /* Anonymous descriptor only. Propagate failure; no pathname fallback. */
    return qemu_memfd_create("qemu-shm", size, false, 0, 0, errp);
#else
    g_autoptr(GString) shm_name""")
replace("util/oslib-posix.c", """                         "failed to resize POSIX shared memory to %zu", size);
        close(fd);
        return -1;
    }

    return fd;
}""", """                         "failed to resize POSIX shared memory to %zu", size);
        close(fd);
        return -1;
    }

    return fd;
#endif
}""")
print("BIONIC_SHM_COMPAT_PATCH_APPLIED")

# Android exposes statx only from API 30. Preserve QEMU's existing alignment
# probes on API 29; do not guess alignment, add syscall shims or raise minSdk.
replace("block/file-posix.c", "#if defined(__linux__) && defined(STATX_DIOALIGN)\n    struct statx stx;",
    "#if defined(__linux__) && defined(STATX_DIOALIGN) && \\\n    (!defined(__ANDROID__) || __ANDROID_API__ >= 30)\n    struct statx stx;")
replace("block/file-posix.c", "#endif /* defined(__linux__) && defined(STATX_DIOALIGN) */",
    "#endif /* STATX_DIOALIGN and libc statx availability */")
print("BIONIC_STATX_API29_PATCH_APPLIED")
