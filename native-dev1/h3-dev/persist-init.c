#define _GNU_SOURCE
// SPDX-License-Identifier: MIT
// Trusted PID 1 for immutable Debian shell qualification, not a distro init replacement.
#include <stdio.h>
#include <errno.h>
#include <fcntl.h>
#include <sys/syscall.h>
#include <string.h>
static int check(int rc,const char *step){if(rc==0){fprintf(stderr,"DEBIAN_STEP_OK %s\n",step);return 1;}fprintf(stderr,"DEBIAN_STEP_FAIL %s errno=%d %s\n",step,errno,strerror(errno));return 0;}
#include <stdlib.h>
#include <sys/mount.h>
#include <sys/reboot.h>
#include <sys/stat.h>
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
 int mode=ok?phase():0;
 if(!mode)ok=0;
 if(ok)ok=check(mount("/dev/vda","/mnt","erofs",MS_RDONLY|MS_NOSUID|MS_NODEV,NULL),"erofs-mount");
 if(ok)ok=check(mkdir("/upperdisk",0700),"data-dir") && check(mkdir("/merged",0700),"merged-dir");
 if(ok)ok=check(mount("/dev/vdb","/upperdisk","ext4",MS_NODEV|MS_NOSUID,NULL),"data-mount");
 if(ok && mode==1)ok=check(mkdir("/upperdisk/upper",0700),"upper") && check(mkdir("/upperdisk/work",0700),"work");
 if(ok)ok=check(mount("overlay","/merged","overlay",MS_NODEV|MS_NOSUID,"lowerdir=/mnt,upperdir=/upperdisk/upper,workdir=/upperdisk/work"),"overlay");
 if(ok){
  pid_t p=fork();
  if(p==0){
   if(!check(chroot("/merged"),"chroot")||!check(chdir("/"),"chdir"))_exit(125);
   const char *script=mode==1?
    "test ! -e /etc/borzux-persist; test ! -e /home/bxstage7; useradd -m -s /bin/sh bxstage7; printf '%s\\n' borzux-stage7 > /home/bxstage7/proof; chown bxstage7:bxstage7 /home/bxstage7/proof; printf '%s\\n' enabled > /etc/borzux-persist; sync; echo BORZUX_PERSIST_WRITE_OK":
    "test \"$(cat /etc/borzux-persist)\" = enabled; test \"$(cat /home/bxstage7/proof)\" = borzux-stage7; id bxstage7; test \"$(stat -c %U /home/bxstage7/proof)\" = bxstage7; echo BORZUX_PERSIST_READ_OK";
   char *const argv[]={"/bin/sh","-ec",(char *)script,NULL};
   char *const env[]={"PATH=/usr/bin:/bin:/usr/sbin:/sbin","LC_ALL=C","HOME=/",NULL};
   execve(argv[0],argv,env);check(-1,"exec-shell");_exit(126);
  }
  int status=0;
  ok=p>0 && waitpid(p,&status,0)==p && WIFEXITED(status) && WEXITSTATUS(status)==0;
  fprintf(stderr,"DEBIAN_CHILD_STATUS %d\n",status);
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
