// SPDX-License-Identifier: MIT
// Trusted PID 1 for immutable Debian shell qualification, not a distro init replacement.
#include <stdio.h>
#include <stdlib.h>
#include <sys/mount.h>
#include <sys/reboot.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>
int main(void){
 int ok=getpid()==1 && mkdir("/mnt",0700)==0 && mount("devtmpfs","/dev","devtmpfs",0,NULL)==0;
 for(int i=0;ok && access("/dev/vda",F_OK)!=0 && i<100;i++)usleep(100000);
 if(ok)ok=mount("/dev/vda","/mnt","erofs",MS_RDONLY|MS_NOSUID|MS_NODEV,NULL)==0;
 if(ok){
  pid_t p=fork();
  if(p==0){
   if(chroot("/mnt")||chdir("/"))_exit(125);
   char *const argv[]={"/bin/sh","-ec","test -r /etc/debian_version; cat /etc/debian_version; test \"$(uname -m)\" = aarch64; test \"$(id -u)\" = 0; printf '%s\\n' BORZUX_DEBIAN_SHELL_OK",NULL};
   char *const env[]={"PATH=/usr/bin:/bin:/usr/sbin:/sbin","LC_ALL=C","HOME=/",NULL};
   execve(argv[0],argv,env);_exit(126);
  }
  int status=0;
  ok=p>0 && waitpid(p,&status,0)==p && WIFEXITED(status) && WEXITSTATUS(status)==0;
  if(umount("/mnt")!=0)ok=0;
 }
 puts(ok?"BORZUX_H3_DEBIAN_OK":"BORZUX_H3_DEBIAN_FAIL");
 fflush(stdout);sync();reboot(RB_POWER_OFF);
 for(;;)pause();
}
