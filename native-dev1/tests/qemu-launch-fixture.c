// SPDX-License-Identifier: MIT
// Test-only subprocess: validates the fixed launcher flags, never emulates Linux.
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <stdlib.h>
static int pair(int argc, char **argv, const char *key, const char *value) {
    for (int i=1;i+1<argc;i++) if (!strcmp(argv[i],key) && !strcmp(argv[i+1],value)) return 1;
    return 0;
}
int main(int argc, char **argv) {
    if (!pair(argc,argv,"-nic","none") || !pair(argc,argv,"-accel","tcg,split-wx=on")
        || !pair(argc,argv,"-qmp","stdio") || !pair(argc,argv,"-serial","file:/proc/self/fd/2")
        || !pair(argc,argv,"-display","none") || !pair(argc,argv,"-monitor","none")
        || !pair(argc,argv,"-action","reboot=reset,shutdown=poweroff,panic=exit-failure")) return 7;
    for(int i=1;i<argc;i++) if(!strcmp(argv[i],"-drive") || !strcmp(argv[i],"-netdev") || !strcmp(argv[i],"-virtfs")) return 8;
    const char *mode = strrchr(argv[0], '/');
    mode = mode ? mode+1 : argv[0];
    FILE *f=fopen("fixture.pid","w");
    if (!f) return 9;
    fprintf(f,"%ld\n",(long)getpid()); fclose(f);
    char command[256];
    puts("{\"QMP\":{\"version\":{},\"capabilities\":[]}}"); fflush(stdout);
    if (!fgets(command,sizeof command,stdin) || !strstr(command,"qmp_capabilities")) return 11;
    puts("{\"return\":{},\"id\":\"caps\"}"); fflush(stdout);
    if (!fgets(command,sizeof command,stdin) || !strstr(command,"\"cont\"")) return 12;
    puts("{\"return\":{},\"id\":\"run\"}"); fflush(stdout);
    if (!strcmp(mode,"timeout")) { for (;;) pause(); }
    if (!strcmp(mode,"flood")) {
        for(int i=0;i<200000;i++) if(fputc('X',stderr)==EOF) return 10;
        return fflush(stderr)!=0;
    }
    fputs("BORZUX_H3_LINUX_OK\n",stderr); fflush(stderr);
    if (strcmp(mode,"no-shutdown")) {
        if (!strcmp(mode,"host-shutdown"))
            puts("{\"event\":\"SHUTDOWN\",\"data\":{\"guest\":false,\"reason\":\"host-signal\"}}");
        else
            puts("{\"event\":\"SHUTDOWN\",\"data\":{\"guest\":true,\"reason\":\"guest-shutdown\"}}");
        fflush(stdout);
    }
    return !strcmp(mode,"bad-exit") ? 1 : 0;
}
