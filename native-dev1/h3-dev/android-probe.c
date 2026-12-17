// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
// Fixed constant-return code only; no external executable bytes accepted.
#include <jni.h>
#include <errno.h>
#include <stdint.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/syscall.h>
#include <unistd.h>

#if defined(__aarch64__)
// BTI c, mov w0,#42, ret
static const uint32_t code[] = {0xd503245f, 0x52800540, 0xd65f03c0};
#define BX_ABI "arm64-v8a"
#elif defined(__x86_64__)
// endbr64, mov eax,42, ret
static const uint8_t code[] = {0xf3,0x0f,0x1e,0xfa,0xb8,42,0,0,0,0xc3};
#define BX_ABI "x86_64"
#else
#error Unsupported probe ABI
#endif

static int execute_fixed(void *address) {
    __builtin___clear_cache((char *)address, (char *)address + sizeof(code));
    int (*function)(void) = (int (*)(void))address;
    return function() == 42 ? 0 : -1;
}

JNIEXPORT jint JNICALL Java_dev_borzux_h3probe_AndroidCapabilities_uid(JNIEnv *e,jclass c) {
    (void)e; (void)c; return (jint)getuid();
}
JNIEXPORT jint JNICALL Java_dev_borzux_h3probe_AndroidCapabilities_pid(JNIEnv *e,jclass c) {
    (void)e; (void)c; return (jint)getpid();
}
JNIEXPORT jstring JNICALL Java_dev_borzux_h3probe_AndroidCapabilities_abi(JNIEnv *e,jclass c) {
    (void)c; return (*e)->NewStringUTF(e,BX_ABI);
}
JNIEXPORT jint JNICALL Java_dev_borzux_h3probe_AndroidCapabilities_executableMemory(JNIEnv *e,jclass c) {
    (void)e; (void)c;
    long page = sysconf(_SC_PAGESIZE);
    if (page <= 0) return EINVAL;
    size_t size = (size_t)page;
    void *p = mmap(NULL,size,PROT_READ|PROT_WRITE,MAP_PRIVATE|MAP_ANONYMOUS,-1,0);
    if (p == MAP_FAILED) return errno;
    memcpy(p,code,sizeof(code));
    __builtin___clear_cache((char *)p,(char *)p+sizeof(code));
    int result = mprotect(p,size,PROT_READ|PROT_EXEC) == 0 ? execute_fixed(p) : errno;
    if (munmap(p,size) != 0 && result == 0) result = errno;
    return result;
}
JNIEXPORT jint JNICALL Java_dev_borzux_h3probe_AndroidCapabilities_splitMemory(JNIEnv *e,jclass c) {
    (void)e; (void)c;
#if defined(SYS_memfd_create)
    long page = sysconf(_SC_PAGESIZE);
    if (page <= 0) return EINVAL;
    size_t size = (size_t)page;
    int fd = (int)syscall(SYS_memfd_create,"borzux-h3-fixed",1U /* MFD_CLOEXEC */);
    if (fd < 0) return errno;
    int result = 0;
    void *rw = MAP_FAILED, *rx = MAP_FAILED;
    if (ftruncate(fd,(off_t)size) != 0) { result = errno; goto done; }
    rw = mmap(NULL,size,PROT_READ|PROT_WRITE,MAP_SHARED,fd,0);
    if (rw == MAP_FAILED) { result = errno; goto done; }
    rx = mmap(NULL,size,PROT_READ|PROT_EXEC,MAP_SHARED,fd,0);
    if (rx == MAP_FAILED) { result = errno; goto done; }
    memcpy(rw,code,sizeof(code));
    __builtin___clear_cache((char *)rw,(char *)rw+sizeof(code));
    result = execute_fixed(rx);
done:
    if (rw != MAP_FAILED && munmap(rw,size) != 0 && result == 0) result = errno;
    if (rx != MAP_FAILED && munmap(rx,size) != 0 && result == 0) result = errno;
    if (close(fd) != 0 && result == 0) result = errno;
    return result;
#else
    return ENOSYS;
#endif
}
