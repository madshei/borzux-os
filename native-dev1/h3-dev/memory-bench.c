// SPDX-License-Identifier: MIT
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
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
    const size_t n=64U*1024U*1024U;
    volatile unsigned char *p=malloc(n);
    if(!p) return 2;
    uint64_t start=ns(),sum=0;
    for(size_t i=0;i<n;i++) p[i]=1;
    for(size_t i=0;i<n;i++) sum+=p[i];
    uint64_t elapsed=ns()-start;
    printf("BX_MEM_BENCH %" PRIu64 " %" PRIu64 "\n",sum,elapsed);
    fflush(stdout);
    free((void*)p);
    if(getpid()==1){reboot(RB_POWER_OFF);for(;;)pause();}
    return sum==n?0:3;
}
