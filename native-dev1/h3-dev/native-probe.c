// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
#include <stdint.h>
static uint64_t checksum(void) {
    volatile uint64_t sum = 0;
    for (uint64_t i = 1; i <= 4096; ++i) sum += i;
    return sum;
}
#ifdef BX_JNI
#include <jni.h>
JNIEXPORT jlong JNICALL Java_dev_borzux_lab_NativeProbe_checksum(JNIEnv *env, jclass type) {
    (void)env; (void)type;
    return (jlong)checksum();
}
#else
#include <stdio.h>
int main(void) {
    if (checksum() != UINT64_C(8390656)) return 1;
    return puts("BORZUX_H3_OK") < 0 ? 2 : 0;
}
#endif
