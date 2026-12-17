// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
// Trusted diskless PID 1; success requires a real Linux kernel and no guest NIC.
#include <dirent.h>
#include <stdio.h>
#include <string.h>
#include <sys/mount.h>
#include <sys/reboot.h>
#include <sys/utsname.h>
#include <unistd.h>

static int offline(void) {
    DIR *d = opendir("/sys/class/net");
    if (!d) return 0;
    int lo = 0, other = 0;
    struct dirent *entry;
    while ((entry = readdir(d))) {
        if (!strcmp(entry->d_name, ".") || !strcmp(entry->d_name, "..")) continue;
        if (!strcmp(entry->d_name, "lo")) lo++;
        else other++;
    }
    closedir(d);
    return lo == 1 && other == 0;
}
int main(void) {
    struct utsname u;
    int ok = getpid() == 1 && getuid() == 0 &&
        uname(&u) == 0 && !strcmp(u.sysname, "Linux") &&
        !strcmp(u.machine, "aarch64") &&
        mount("sysfs", "/sys", "sysfs", MS_RDONLY | MS_NOSUID | MS_NODEV | MS_NOEXEC, NULL) == 0 &&
        offline();
    if (ok) {
        printf("BORZUX_H3_LINUX_OK\n");
    } else {
        printf("BORZUX_H3_LINUX_FAIL\n");
    }
    fflush(stdout);
    sync();
    reboot(RB_POWER_OFF);
    // Never return from PID 1. Host deadline handles failed poweroff.
    for (;;) pause();
}
