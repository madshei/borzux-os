// SPDX-License-Identifier: MIT
#include <fcntl.h>
#include <stdio.h>
#include <stdint.h>
#include <inttypes.h>
#include <string.h>
#include <time.h>
#include <sys/mount.h>
#include <sys/reboot.h>
#include <sys/stat.h>
#include <unistd.h>
static uint64_t ns(void){struct timespec t;if(clock_gettime(CLOCK_MONOTONIC,&t))_exit(2);return (uint64_t)t.tv_sec*1000000000ULL+t.tv_nsec;}
int main(void){
    static unsigned char block[65536];
    memset(block,90,sizeof block);
    int ok=getpid()==1 && mkdir("/mnt",0700)==0 && mount("devtmpfs","/dev","devtmpfs",0,NULL)==0;
    for(int i=0;ok && access("/dev/vda",F_OK)!=0 && i<100;i++)usleep(100000);
    if(ok)ok=mount("/dev/vda","/mnt","ext4",MS_NODEV|MS_NOSUID|MS_NOEXEC,NULL)==0;
    uint64_t start=ns(),write_ns=0,read_ns=0;
    if(ok){
        int fd=open("/mnt/payload",O_CREAT|O_EXCL|O_RDWR|O_NOFOLLOW,0600);
        ok=fd>=0;
        for(int i=0;ok&&i<256;i++)ok=write(fd,block,sizeof block)==sizeof block;
        if(ok)ok=fsync(fd)==0;
        int dir=open("/mnt",O_RDONLY|O_DIRECTORY);
        if(dir<0)ok=0;else{if(fsync(dir))ok=0;close(dir);}
        write_ns=ns()-start;start=ns();
        if(ok)ok=lseek(fd,0,SEEK_SET)==0;
        for(int i=0;ok&&i<256;i++){ok=read(fd,block,sizeof block)==sizeof block;for(size_t j=0;ok&&j<sizeof block;j++)ok=block[j]==90;}
        read_ns=ns()-start;
        if(fd>=0&&close(fd))ok=0;
        if(umount("/mnt"))ok=0;
    }
    printf("BX_IO %" PRIu64 " %" PRIu64 "\n",write_ns,read_ns);
    puts(ok?"BORZUX_H3_IO_OK":"BORZUX_H3_IO_FAIL");fflush(stdout);sync();reboot(RB_POWER_OFF);for(;;)pause();
}
