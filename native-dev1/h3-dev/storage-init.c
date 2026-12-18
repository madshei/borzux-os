// SPDX-License-Identifier: MIT
// Fixed disposable storage fixture; never formats or repairs a disk.
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/mount.h>
#include <sys/reboot.h>
#include <sys/stat.h>
#include <unistd.h>
int main(void) {
    const char marker[]="BORZUX_STORAGE_V1\n";
    int ok=getpid()==1 && mkdir("/mnt",0700)==0 &&
        mount("devtmpfs","/dev","devtmpfs",0,NULL)==0;
    for(int i=0;ok && access("/dev/vda",F_OK)!=0 && i<100;i++) usleep(100000);
    if(ok) ok=mount("/dev/vda","/mnt","ext4",MS_NODEV|MS_NOSUID|MS_NOEXEC,NULL)==0;
    if(ok){
#ifdef READ_FIXTURE
        char actual[sizeof(marker)]={0};
        int fd=open("/mnt/marker",O_RDONLY|O_NOFOLLOW);
        if(fd<0) ok=0;
        else {
            ok=read(fd,actual,sizeof(actual))==sizeof(marker)-1 && memcmp(actual,marker,sizeof(marker)-1)==0;
            if(close(fd)!=0) ok=0;
        }
#else
        int fd=open("/mnt/marker",O_WRONLY|O_CREAT|O_EXCL|O_NOFOLLOW,0600);
        if(fd<0) ok=0;
        else {
            ok=write(fd,marker,sizeof(marker)-1)==sizeof(marker)-1 && fsync(fd)==0;
            if(close(fd)!=0) ok=0;
        }
#endif
        int dir=open("/mnt",O_RDONLY|O_DIRECTORY);
        if(dir<0) ok=0;
        else { if(fsync(dir)!=0) ok=0; close(dir); }
#ifdef CRASH_FIXTURE
        if(ok){
            int fd=open("/mnt/volatile",O_WRONLY|O_CREAT|O_EXCL|O_NOFOLLOW,0600);
            if(fd>=0){
                char block[4096]={1};
                if(write(fd,block,sizeof(block))==sizeof(block)){
                    puts("BORZUX_CRASH_WRITE_STARTED"); fflush(stdout);
                    for(;;){ if(pwrite(fd,block,sizeof(block),0)!=sizeof(block)) break; }
                }
                close(fd);
            }
            ok=0;
        }
#endif
        if(umount("/mnt")!=0) ok=0;
    }
    puts(ok?"BORZUX_H3_STORAGE_OK":"BORZUX_H3_STORAGE_FAIL");
    fflush(stdout); sync(); reboot(RB_POWER_OFF);
    for(;;) pause();
}
