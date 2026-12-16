export function shellChannel(cols,rows,send){
 let started=false,init=false,tail='',raw='',idle=false,promptTail='',auth='',account='',challenge=0;
 const setup='stty cols '+cols+' rows '+rows+'; export TERM=xterm-256color; export BX_SESSION_DIR=$(mktemp -d /tmp/bx-session-XXXXXXXX) || exit 1; test -d "$BX_SESSION_DIR" || exit 1; export DISPLAY=:85 XAUTHORITY="$BX_SESSION_DIR/auth" DBUS_SESSION_BUS_ADDRESS="unix:path=$BX_SESSION_DIR/bus"; '+
   "sudo -n cat /dev/wdc | /usr/bin/perl - shell && echo BX_'TTY_START' || echo BX_'TTY_FAILED'; exec /usr/bin/zsh -i";
 // Existing preview images can have a locked default account. Prompt only for
 // an account with an enrolled password. Privileged package work starts later.
 const login='u=$(id -un); state=$(sudo -n passwd -S "$u") || exit 1; set -- $state; '+
   'if [ "$2" = P ]; then while :; do printf "\\nBX_LOGIN_%s %s\\n" WAIT "$u"; '+
   'LC_ALL=C su -s /bin/sh -c true "$u" && break; done; fi; printf "\\nBX_LOGIN_%s\\n" DONE; '+setup;
 return {
  feed(s){
   if(started){
    raw+=s;
    promptTail=(promptTail+s).slice(-600);
    const plain=promptTail.replace(/\x1b\[[\d;?]*[ -/]*[@-~]|\x1b[=>]|\x0f/g,'');
    idle=/(?:❯|borzux%) $/.test(plain);
    return;
   }
   tail=(tail+s).slice(-4096);
   if(!init&&/borzux% (?:\x1b\[[\d;?]*[a-zA-Z]|\x1b=)*$/.test(tail)){
    init=true;tail='';
    send("exec /bin/sh -c '"+login.replaceAll("'","'\\''")+"'\r");
   }
   if(!init)return;
   const wait=/(?:^|\n)BX_LOGIN_WAIT ([^\r\n ]+)\r?\n/.exec(tail);
   if(wait){
    account=wait[1];challenge++;auth='waiting';tail=tail.slice(wait.index+wait[0].length);
   }
   if(auth==='waiting'&&/Password:\s*$/.test(tail)){
    auth='password';tail='';raw+='\r\n'+account+' · Linux login\r\nPassword: ';
   }
   if(/(?:^|\n)BX_LOGIN_DONE\r?\n/.test(tail)){auth='';account='';}
   const match=/BX_TTY_(START|FAILED)\r?\n/.exec(tail);
   if(match){
    started=true;auth='';account='';
    raw='\x1b[96mBorzux OS\x1b[0m  ·  Debian  /  arm64\r\n'+(match[1]==='FAILED'?'Oh My Zsh setup failed.\r\n':'')+tail.slice(match.index+match[0].length);
   }
  },
  drain(){const out=raw;raw='';return out},
  sent(){idle=false;promptTail='';},
  get login(){return auth==='password'?challenge+' '+account:''},
  loginInput(id,text){
   if(auth!=='password'||id!==challenge||typeof text!=='string')return false;
   if(!/^[^\x00-\x07\x09-\x1f]*[\r\n]?$/.test(text))return false;
   if(/[\r\n]$/.test(text))auth='submitted';
   send(text);return true;
  },
  get idle(){return idle;},get ready(){return started}
 };
}
