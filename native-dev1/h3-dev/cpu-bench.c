// SPDX-License-Identifier: MIT
#include <stdint.h>
#include <stdio.h>
#include <time.h>
#include <unistd.h>
#include <sys/reboot.h>
#include <inttypes.h>
static uint64_t ns(void) {
    struct timespec t;
    if(clock_gettime(CLOCK_MONOTONIC,&t)) _exit(2);
    return (uint64_t)t.tv_sec*1000000000ULL+t.tv_nsec;
}
int main(void) {
    volatile uint32_t x=1;
    uint64_t start=ns();
    for(uint32_t i=0;i<200000000U;i++) x=x*1664525U+1013904223U;
    uint64_t elapsed=ns()-start;
    printf("BX_CPU_BENCH %" PRIu32 " %" PRIu64 "\n",x,elapsed);
    fflush(stdout);
    if(getpid()==1){reboot(RB_POWER_OFF);for(;;)pause();}
    return 0;
}
