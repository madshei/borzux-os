export function shellChannel(cols,rows,send){
 let started=false,init=false,tail='',raw='',idle=false,promptTail='';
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
    send('stty cols '+cols+' rows '+rows+"; export TERM=xterm-256color; sudo -n cat /dev/wdc | /usr/bin/perl - shell && echo BX_'TTY_START' || echo BX_'TTY_FAILED'; exec /usr/bin/zsh -i\r");
   }
   const match=/BX_TTY_(START|FAILED)\r?\n/.exec(tail);
   if(init&&match){
    started=true;
    raw='\x1b[96mBorzux OS\x1b[0m  ·  Debian  /  arm64\r\n'+(match[1]==='FAILED'?'Oh My Zsh setup failed.\r\n':'')+tail.slice(match.index+match[0].length);
   }
  },
  drain(){const out=raw;raw='';return out},
  sent(){idle=false;promptTail='';},
  get idle(){return idle;},
  get ready(){return started}
 };
}
