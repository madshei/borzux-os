// A small line display. Keep parser state across arbitrarily split tty writes.
export function lineDisplay(){
 let lines='',row=[],col=0,esc='',dirty=false;
 function put(c){while(row.length<col)row.push(' ');if(col<4096)row[col++]=c}
 function feed(text){
  dirty=true;
  for(const c of text){
   if(esc){
    esc+=c;
    if(esc.startsWith('\x1b]')){
     if(c==='\x07'||esc.endsWith('\x1b\\')||esc.length>2048)esc='';
     continue;
    }
    if(esc==='\x1b['||/^\x1b[()*+\-./]$/.test(esc))continue;
    if(esc.startsWith('\x1b[')&&esc.length<64){
     if(!/[@-~]/.test(c))continue;
     const n=Math.min(4096,parseInt(esc.slice(2),10)||0);
     if(c==='K'){if(n===2)row=[];else if(n===1)row.fill(' ',0,col+1);else row.length=Math.min(row.length,col)}
     if(c==='D')col=Math.max(0,col-(n||1));
     if(c==='C')col=Math.min(4096,col+(n||1));
     if(c==='G')col=Math.max(0,n-1);
     if(c==='J'&&n===2){lines='';row=[];col=0}
    }
    esc='';continue;
   }
   if(c==='\x1b')esc=c;
   else if(c==='\b')col=Math.max(0,col-1);
   else if(c==='\r')col=0;
   else if(c==='\n'){lines=(lines+row.join('').trimEnd()+'\n').slice(-40000);row=[];col=0}
   else if(c==='\t')col=Math.min(4096,col+8-col%8);
   else if(c>=' '&&c!=='\x7f')put(c);
  }
 }
 return {feed,currentLine(){return row.join('')},drain(){if(!dirty)return '';dirty=false;return lines+row.join('')}};
}

/** Native console readiness is guest-only; host diagnostics and terminal reports
 * must not invalidate an idle shell. A submitted command must produce a new
 * prompt on a fresh line before the host may inject the poweroff command.
 * Unsubmitted user input remains unsafe, even if its echo resembles a prompt.
 */
export function nativePrompt(distro){
 let display=lineDisplay(),idle=false,awaitLine=false,editing=false;
 const isPrompt=line=>distro==='alpine'
   ? /^(?:~|\/).*\s⇒[ \t]*$/.test(line)
   : /(?:#|\$)\s*$/.test(line);
 return {
  feed(s){
   if(awaitLine&&/[\r\n]/.test(s))awaitLine=false;
   display.feed(s);
   idle=!editing&&!awaitLine&&isPrompt(display.currentLine());
  },
  sent(s){
   idle=false;display=lineDisplay();awaitLine=true;
   // Control-C and a submitted line end an edit; arbitrary keystrokes do not.
   editing=!/[\r\n\x03]$/.test(s);
  },
  get idle(){return idle}
 };
}
