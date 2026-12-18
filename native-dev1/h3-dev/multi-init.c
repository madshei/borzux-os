#define _GNU_SOURCE
// SPDX-License-Identifier: MIT
// Trusted PID 1 for immutable Debian shell qualification, not a distro init replacement.
#include <stdio.h>
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <time.h>
#include <linux/fs.h>
#include <sys/ioctl.h>
#include <sys/syscall.h>
#include <string.h>
static int check(int rc,const char *step){if(rc==0){fprintf(stderr,"DEBIAN_STEP_OK %s\n",step);return 1;}fprintf(stderr,"DEBIAN_STEP_FAIL %s errno=%d %s\n",step,errno,strerror(errno));return 0;}
#include <stdlib.h>
#include <sys/mount.h>
#include <sys/reboot.h>
#include <sys/stat.h>
#include <sys/sysmacros.h>
#include <sys/wait.h>
#include <unistd.h>
static int load_modules(void){
 for(int i=0;i<32;i++){
  char path[64];snprintf(path,sizeof(path),"/modules/%02d.ko",i);
  int fd=open(path,O_RDONLY|O_NOFOLLOW);
  if(fd<0)return errno==ENOENT && i>0;
  int rc=(int)syscall(SYS_finit_module,fd,"",0);
  int saved=errno;close(fd);errno=saved;
  if(!check(rc,path))return 0;
 }
 return 1;
}
/* Identify the two fixed fixture disks by VirtIO serial, read-only state,
 * geometry and superblock. Never infer role from enumeration order. */
static int disk_role(const char *name){
 char sys[128],dev[64],serial[64]={0};
 snprintf(sys,sizeof(sys),"/sys/block/%s/serial",name);
 int fd=open(sys,O_RDONLY);
 if(fd<0)return 0;
 ssize_t n=read(fd,serial,sizeof(serial)-1);close(fd);
 if(n<=0)return 0;
 serial[strcspn(serial,"\r\n")]=0;
 snprintf(dev,sizeof(dev),"/dev/%s",name);
 fd=open(dev,O_RDONLY|O_NOFOLLOW);
 if(fd<0)return -1;
 struct stat st;unsigned long long bytes=0;int ro=-1;
 unsigned char magic[4]={0};
 int ok=fstat(fd,&st)==0 && S_ISBLK(st.st_mode) &&
    ioctl(fd,BLKGETSIZE64,&bytes)==0 && ioctl(fd,BLKROGET,&ro)==0;
 int role=0;
 if(ok && strcmp(serial,"BXDISTROBASE")==0 && ro==1 &&
    bytes==BASE_BYTES && pread(fd,magic,4,1024)==4 &&
    memcmp(magic,"\xe2\xe1\xf5\xe0",4)==0)role=1;
 if(ok && strcmp(serial,"BXDISTRODATA")==0 && ro==0 &&
    bytes==67108864ULL && pread(fd,magic,2,1080)==2 &&
    memcmp(magic,"\x53\xef",2)==0)role=2;
 close(fd);
 fprintf(stderr,"PERSIST_DISK %s serial=%s bytes=%llu ro=%d role=%d\n",name,serial,bytes,ro,role);
 return role?role:-1;
}
static int phase(void){
 char buf[1024]={0};int fd=open("/proc/cmdline",O_RDONLY);
 if(fd<0)return 0;
 ssize_t n=read(fd,buf,sizeof(buf)-1);close(fd);
 if(n<=0)return 0;
 if(strstr(buf," bx.phase=write "))return 1;
 if(strstr(buf," bx.phase=read "))return 2;
 return 0;
}
int main(void){
 int ok=getpid()==1 && check(mkdir("/mnt",0700),"mkdir") && check(mount("devtmpfs","/dev","devtmpfs",0,NULL),"devtmpfs");
 for(int i=0;ok && access("/dev/vda",F_OK)!=0 && i<100;i++)usleep(100000);
 if(ok)ok=check(access("/dev/vda",F_OK),"virtio-device");
 if(ok)ok=load_modules();
 if(ok)ok=check(mkdir("/proc",0700),"proc-dir") && check(mount("proc","/proc","proc",MS_NOSUID|MS_NODEV|MS_NOEXEC,NULL),"proc");
 struct timespec now={0};
 if(ok)ok=check(clock_gettime(CLOCK_REALTIME,&now),"clock-read");
 fprintf(stderr,"PERSIST_CLOCK_INITIAL %lld\n",(long long)now.tv_sec);
 /* Offline fixture has no trusted RTC. Set a deterministic nonzero test epoch
  * before any writable filesystem is mounted, to avoid epoch-zero dtime. */
 if(ok && now.tv_sec<1700000000){struct timespec fixture={1700000000,0};ok=check(clock_settime(CLOCK_REALTIME,&fixture),"fixture-clock");}
 if(ok)ok=check(clock_gettime(CLOCK_REALTIME,&now),"clock-verify") && now.tv_sec>=1700000000;
 fprintf(stderr,"PERSIST_CLOCK_READY %lld\n",(long long)now.tv_sec);
 int mode=ok?phase():0;
 if(!mode)ok=0;
 if(ok)ok=check(mount("sysfs","/sys","sysfs",MS_RDONLY|MS_NODEV|MS_NOSUID|MS_NOEXEC,NULL),"sysfs");
 for(int i=0;ok && access("/dev/vdb",F_OK)!=0 && i<100;i++)usleep(100000);
 int a=ok?disk_role("vda"):0,b=ok?disk_role("vdb"):0;
 const char *base=a==1?"/dev/vda":"/dev/vdb";
 const char *data=a==2?"/dev/vda":"/dev/vdb";
 if(ok && !((a==1 && b==2)||(a==2 && b==1))){fprintf(stderr,"PERSIST_DISK_IDENTITY_FAIL\n");ok=0;}
 if(ok)ok=check(mount(base,"/mnt","erofs",MS_RDONLY|MS_NOSUID|MS_NODEV,NULL),"erofs-mount");
 if(ok)ok=check(mkdir("/upperdisk",0700),"data-dir") && check(mkdir("/merged",0700),"merged-dir");
 if(ok)ok=check(mount(data,"/upperdisk","ext4",MS_NODEV|MS_NOSUID,NULL),"data-mount");
 if(ok && mode==1)ok=check(mkdir("/upperdisk/upper",0700),"upper") && check(mkdir("/upperdisk/work",0700),"work");
 if(ok)ok=check(mount("overlay","/merged","overlay",MS_NODEV|MS_NOSUID,"lowerdir=/mnt,upperdir=/upperdisk/upper,workdir=/upperdisk/work"),"overlay");
 int guest_proc=0, guest_dev=0;
 /* Private guest tmpfs: expose only the required null device, not devtmpfs. */
 if(ok){guest_dev=check(mount("tmpfs","/merged/dev","tmpfs",MS_NOSUID|MS_NOEXEC,"mode=0755,size=64k"),"guest-dev");ok=guest_dev;}
 if(ok)ok=check(mknod("/merged/dev/null",S_IFCHR|0666,makedev(1,3)),"guest-null") && check(chmod("/merged/dev/null",0666),"guest-null-mode");
 /* Test whether shadow's fd-based copy requires procfs inside the guest chroot.
  * This is guest-only, read-only and explicitly unmounted before overlay. */
 if(ok){guest_proc=check(mount("proc","/merged/proc","proc",MS_RDONLY|MS_NOSUID|MS_NODEV|MS_NOEXEC,NULL),"guest-proc");ok=guest_proc;}
 if(ok){
  pid_t p=fork();
  if(p==0){
   if(!check(chroot("/merged"),"chroot")||!check(chdir("/"),"chdir"))_exit(125);
   /* Diagnose skeleton copying on the real guest before account creation.
    * Require exact content and ownership after useradd; warnings are failures. */
#ifdef FEDORA_DIAGNOSTIC
   const char *script=mode==1?
    "set -x; command -v sha256sum; command -v cut; ls -ld /etc/skel /home /tmp; ls -la /etc/skel; mkdir /tmp/bx-copy; cp -a /etc/skel/. /tmp/bx-copy/; test \"$(sha256sum /etc/skel/.bash_logout | cut -d ' ' -f1)\" = \"$(sha256sum /tmp/bx-copy/.bash_logout | cut -d ' ' -f1)\"; useradd -m -s /bin/sh bxstage7 2>/tmp/bx-useradd.log; cat /tmp/bx-useradd.log; test ! -s /tmp/bx-useradd.log; test \"$(sha256sum /etc/skel/.bash_logout | cut -d ' ' -f1)\" = \"$(sha256sum /home/bxstage7/.bash_logout | cut -d ' ' -f1)\"; test \"$(stat -c %U /home/bxstage7/.bash_logout)\" = bxstage7; printf '%s\\n' borzux-stage7 > /home/bxstage7/proof; chown bxstage7:bxstage7 /home/bxstage7/proof; printf '%s\\n' enabled > /etc/borzux-persist; sync; echo BORZUX_PERSIST_WRITE_OK":
    "test \"$(cat /etc/borzux-persist)\" = enabled; test \"$(cat /home/bxstage7/proof)\" = borzux-stage7; id bxstage7; test \"$(stat -c %U /home/bxstage7/proof)\" = bxstage7; test \"$(sha256sum /etc/skel/.bash_logout | cut -d ' ' -f1)\" = \"$(sha256sum /home/bxstage7/.bash_logout | cut -d ' ' -f1)\"; echo BORZUX_PERSIST_READ_OK";
#else
   const char *script=mode==1?
    "test -r /etc/os-release; cat /etc/os-release; test \"$(uname -m)\" = aarch64; test ! -e /etc/borzux-persist; test ! -e /home/bxstage7; if test -x /usr/sbin/useradd || test -x /sbin/useradd; then useradd -m -s /bin/sh bxstage7 2>/tmp/bx-useradd.log; cat /tmp/bx-useradd.log; test ! -s /tmp/bx-useradd.log; else adduser -D -s /bin/sh bxstage7; fi; if test -d /etc/skel; then find /etc/skel -type f -exec /bin/sh -ec 'for src do dst=/home/bxstage7/${src#/etc/skel/}; test -f \"$dst\"; test \"$(sha256sum < \"$src\")\" = \"$(sha256sum < \"$dst\")\"; test \"$(stat -c %u \"$dst\")\" = \"$(id -u bxstage7)\"; done' sh {} +; fi; printf '%s\\n' borzux-stage7 > /home/bxstage7/proof; chown bxstage7:bxstage7 /home/bxstage7/proof; printf '%s\\n' enabled > /etc/borzux-persist; sync; echo BORZUX_PERSIST_WRITE_OK":
    "test \"$(cat /etc/borzux-persist)\" = enabled; test \"$(cat /home/bxstage7/proof)\" = borzux-stage7; id bxstage7; test \"$(stat -c %U /home/bxstage7/proof)\" = bxstage7; if test -d /etc/skel; then find /etc/skel -type f -exec /bin/sh -ec 'for src do dst=/home/bxstage7/${src#/etc/skel/}; test -f \"$dst\"; test \"$(sha256sum < \"$src\")\" = \"$(sha256sum < \"$dst\")\"; test \"$(stat -c %u \"$dst\")\" = \"$(id -u bxstage7)\"; done' sh {} +; fi; echo BORZUX_PERSIST_READ_OK";
#endif
   char *const argv[]={"/bin/sh","-ec",(char *)script,NULL};
   char *const env[]={"PATH=/usr/bin:/bin:/usr/sbin:/sbin","LC_ALL=C","HOME=/",NULL};
   execve(argv[0],argv,env);check(-1,"exec-shell");_exit(126);
  }
  int status=0;
  ok=p>0 && waitpid(p,&status,0)==p && WIFEXITED(status) && WEXITSTATUS(status)==0;
  fprintf(stderr,"DEBIAN_CHILD_STATUS %d\n",status);
  if(guest_proc && !check(umount("/merged/proc"),"guest-proc-unmount"))ok=0;
  if(guest_dev && !check(umount("/merged/dev"),"guest-dev-unmount"))ok=0;
  if(!check(umount("/merged"),"overlay-unmount"))ok=0;
  int fd=open("/upperdisk",O_RDONLY|O_DIRECTORY);
  if(fd<0)ok=0;else{if(!check(syncfs(fd),"data-syncfs"))ok=0;close(fd);}
  if(!check(umount("/upperdisk"),"data-unmount"))ok=0;
  if(!check(umount("/mnt"),"base-unmount"))ok=0;
 }
 puts(ok?"BORZUX_H3_PERSIST_OK":"BORZUX_H3_PERSIST_FAIL");
 fflush(stdout);sync();reboot(RB_POWER_OFF);
 for(;;)pause();
}
