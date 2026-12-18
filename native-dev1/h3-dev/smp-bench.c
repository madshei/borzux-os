// SPDX-License-Identifier: MIT
#define _GNU_SOURCE
#include <inttypes.h>
#include <pthread.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/reboot.h>
#include <time.h>
#include <unistd.h>

enum { WORKERS = 4, ITERATIONS = 50000000 };
static pthread_barrier_t ready;
struct worker { uint32_t seed, checksum; int cpu; };
static void require(int ok) { if (!ok) { fputs("BORZUX_H3_SMP_FAIL\n", stderr); fflush(stderr); _exit(2); } }
static uint64_t ns(void) {
    struct timespec t;
    require(clock_gettime(CLOCK_MONOTONIC, &t) == 0);
    return (uint64_t)t.tv_sec * 1000000000ULL + t.tv_nsec;
}
static void barrier(void) {
    int r = pthread_barrier_wait(&ready);
    require(r == 0 || r == PTHREAD_BARRIER_SERIAL_THREAD);
}
static void *run(void *arg) {
    struct worker *w = arg;
    cpu_set_t set;
    CPU_ZERO(&set);
    CPU_SET(w->cpu, &set);
    require(pthread_setaffinity_np(pthread_self(), sizeof(set), &set) == 0);
    barrier(); /* all workers are pinned */
    barrier(); /* common timed start */
    require(sched_getcpu() == w->cpu);
    volatile uint32_t x = w->seed;
    for (uint32_t i = 0; i < ITERATIONS; ++i) x = x * 1664525U + 1013904223U;
    require(sched_getcpu() == w->cpu);
    w->checksum = x;
    return NULL;
}
int main(void) {
    cpu_set_t set;
    require(sched_getaffinity(0, sizeof(set), &set) == 0);
    int cpus[CPU_SETSIZE], n = 0;
    for (int i = 0; i < CPU_SETSIZE; ++i) if (CPU_ISSET(i, &set)) cpus[n++] = i;
    require(n > 0);
    long online = sysconf(_SC_NPROCESSORS_ONLN);
    require(online > 0);
    pthread_t threads[WORKERS];
    struct worker workers[WORKERS];
    require(pthread_barrier_init(&ready, NULL, WORKERS + 1) == 0);
    for (int i = 0; i < WORKERS; ++i) {
        workers[i] = (struct worker){.seed = (uint32_t)(i + 1), .cpu = cpus[i % n]};
        require(pthread_create(&threads[i], NULL, run, &workers[i]) == 0);
    }
    barrier();
    uint64_t start = ns();
    barrier();
    for (int i = 0; i < WORKERS; ++i) require(pthread_join(threads[i], NULL) == 0);
    uint64_t elapsed = ns() - start;
    require(pthread_barrier_destroy(&ready) == 0);
    printf("BX_SMP %ld %d %" PRIu64 "\n", online, n, elapsed);
    for (int i = 0; i < WORKERS; ++i)
        printf("BX_WORKER %d %d %" PRIu32 "\n", i, workers[i].cpu, workers[i].checksum);
    puts("BORZUX_H3_SMP_OK");
    fflush(stdout);
    if (getpid() == 1) { reboot(RB_POWER_OFF); for (;;) pause(); }
    return 0;
}
