import {EngineRegistry,wasmAdapter,API_VERSION} from './engine.mjs';
import {desktopTasks} from './tasks.mjs';
import {shellChannel} from './interactive.mjs';
import {typeKeys} from './keyboard.mjs';
import {platform} from './platform.mjs';
import {Kernel} from './js/core/kernel.ts';
import {openSync,fstatSync,readSync,readFileSync,closeSync} from 'node:fs';
import {TextDecoder} from 'node:util';
import {openData} from './disk.mjs';
import {lineDisplay} from './console.mjs';

globalThis.bootBorzux=function(dir,memoryMiB=512,cpus=1,online=false,gb=4,height=800,cols=0,rows=20){
 if(!Number.isInteger(height)||height<800||height>1120)throw Error('Invalid portrait height');
 if(![1,2,4,6,8].includes(cpus)||typeof online!=='boolean')throw Error('Invalid machine configuration');
 if(![256,384,512,768,1024,1536,2048].includes(memoryMiB))throw Error('Invalid RAM preset');
 const zero=performance.now(),stages=[];
 let allocated=0,syncResult='none',frames=0,taps=0,accepted=0,exit='running',attachments=0;
 function mark(name){stages.push(name+' @'+Math.round(performance.now()-zero)+'ms')}
 const W=WebAssembly;
 if(typeof W.Suspending!=='function'||typeof W.promising!=='function')throw Error('Missing JSPI');
 let remounted=false,ended=false,tail='',ready=false,syncing=false,clean=false;
 const decoder=new TextDecoder(),screen=lineDisplay();
 const tty=cols?shellChannel(Math.min(240,Math.max(12,cols|0)),Math.min(140,Math.max(4,rows|0)),s=>setTimeout(()=>{if(!ended)vm.sendInput(s)},10)):null;
 const log=s=>screen.feed('\n[host] '+s+'\n');
 log('Node '+process.version+' / JSPI OK / '+memoryMiB+' MiB');
 const module=new W.Module(readFileSync(dir+(cpus>1?'/smp.wasm':'/kernel.wasm')));
 mark("compiled");
 const io=platform(dir,online,log);
 log('Requested CPUs '+cpus+' / '+(online?'direct TCP, UDP, DNS':'offline'));
 const data=openData(dir,module,log,gb);
 mark("disk");
 let fd,vm;
 function finish(result){
  if(ended)return;
  ended=true;
  exit=['halt','error','stop','trap','panic'].includes(result.kind)?result.kind:'other';
  io.close();
  try{data.close();clean=remounted&&result.kind==='halt'&&!data.failed}
  catch(e){log('Final disk flush failed: '+e.message)}
  finally{if(fd!==undefined)closeSync(fd)}
  log('Exit '+result.kind+' '+(result.reason||''));
 }
 try{
  fd=openSync(dir+'/debian.erofs','r');
  const base={size:fstatSync(fd).size,flags:1,readOnly:true,
   read(off,views){for(const v of views)for(let i=0;i<v.length;){
    const n=readSync(fd,v,i,v.length-i,off);
    if(!n)throw Error('Short EROFS read');i+=n;off+=n;
   }},write(){throw Error('Read-only base')}};
  const bytes=readFileSync(dir+'/desktop.bin');
  const desktop={size:bytes.length,flags:1,readOnly:true,
   read(offset,views){for(const v of views){v.set(bytes.subarray(offset,offset+v.length));offset+=v.length}},
   write(){throw Error('Read-only desktop')}};
  const tasks=desktopTasks();
  let previous=null,rgba;
  vm=new Kernel({display:{width:480,height},onDisplay:m=>{if(m)attachments++},module,cpus,spawnCpu:io.spawnCpu,net:io.net,memoryMiB,cmdline:'console=hvc0 rdinit=/init kw.user=1000',
   disks:cols?[base,data,desktop,tasks.disk]:[base,data,desktop],log,onStage:(stage,detail)=>{
    if(stage==='memory')allocated=detail.mib;
    if(['memory','instantiate','start','exit'].includes(stage))mark(stage);
    log(stage);
   },write(bytes){
    const s=decoder.decode(bytes,{stream:true});
    if(tty)tty.feed(s);else screen.feed(s);tail=(tail+s).slice(-2048);
    if(!ready&&tail.includes('BORZUX_SESSION_READY')){ready=true;mark('session')}
    if(tail.includes('kw-shutdown: /data is clean'))remounted=true;
    if(tail.includes('zsh-newuser-install')&&tail.includes('keys in parentheses ---')){
     tail='';setTimeout(()=>{if(!ended)vm.sendInput('0')},40);
    }
   }});
  globalThis.bx={
   task:tasks.request,taskReply:tasks.poll,
   get login(){return tty?.login??''},loginInput(id,text){return tty?.loginInput(id,text)??false},
   // Never collect console text, commands, frame contents or network endpoints.
   diagnostics(){
    const n=io.net?.stats,m=vm.display.mode;
    return [
     'Node '+process.version+' / V8 '+process.versions.v8+' / JSPI OK',
     'Kernel '+(cpus>1?'SMP':'UP')+' / allocated '+allocated+' MiB / host CPU threads '+(1+io.workers),
     'Session ready='+ready+' / exit='+exit+' / clean='+clean,
     'Disk failed='+data.failed+' / sync='+(syncing?'pending':syncResult),
     n?'Packets rx='+n.rx+' tx='+n.tx+' / DNS '+n.dns+' TCP '+n.tcpOpened+' UDP '+n.udpOpened:'Network offline',
     'fb0 '+(m?m.width+'x'+m.height+' stride='+m.stride:'detached')+' / opens '+attachments+' / frames '+frames,
     'Keyboard open='+vm.evdev.state.keyboard+' / tablet open='+vm.evdev.tabletOpen+' / taps accepted='+accepted+'/'+taps,
     'Runtime stages (since Node boot) '+stages.join(', ')
    ].join('\n');
   },
   frame(){
    const m=vm.display.mode;
    if(!m||m.width!==480||m.height!==height){previous=null;return '-'}
    const px=vm.display.pixels();
    if(!px)return '-';
    if(previous&&previous.equals(px))return '';
    previous=Buffer.from(px);
    rgba=vm.display.readRGBA(rgba)?.data;
    if(rgba)frames++;
    return rgba?Buffer.from(rgba.buffer,rgba.byteOffset,rgba.byteLength).toString('base64'):'-';
   },
   get keyboard(){return !ended && vm.evdev.state.keyboard},
   keys(text){return !ended && typeKeys(vm.evdev,text)},
   tap(x,y){
    taps++;
    if(!ended&&vm.display.mode&&x>=0&&x<480&&y>=0&&y<height){
     // Reassert both axes after reopening evdev, even on a repeated tap.
     vm.evdev.moveTo((x+.25)/480,(y+.25)/height);
     vm.evdev.moveTo((x+.5)/480,(y+.5)/height);
     if(vm.evdev.tabletButton(272,true))accepted++;vm.evdev.tabletButton(272,false);
    }
   },
   info(){const n=io.net?.stats;return (1+io.workers)+' CPU threads · '+(n?'DNS '+n.dns+' · TCP '+n.tcpOpened+' · UDP '+n.udpOpened:'Offline')},
   drain:tty?tty.drain:screen.drain,get ttyReady(){return tty?.ready??ready},get idle(){return !!tty?.idle},send(s){if(!ended){tty?.sent();vm.sendInput(s)}},
   get ready(){return ready},get ended(){return ended},get clean(){return clean},
   get failed(){return data.failed},
   sync(){if(ended||syncing)return;syncing=true;
    vm.requestSync({timeout:8000}).then(ok=>{syncResult=ok&&!data.failed?'acknowledged':'unconfirmed';if(!ended)log(ok&&!data.failed?'Disk sync acknowledged':'Sync not confirmed')})
     .catch(e=>{syncResult='error';log(String(e))}).finally(()=>{syncing=false})},
   prepareExit(){vm.requestSync({timeout:3000}).finally(()=>{globalThis.saved=true})},
   stop(){if(!ended)vm.stop()}
  };
  vm.boot().then(finish,e=>finish({kind:'error',reason:String(e)}));
 }catch(e){finish({kind:'error'});throw e}
};

// Synchronous entry point for the Android JNI bridge; async registry remains
// available for future external backends. Legacy bx remains for existing UI.
const engineRegistry=new EngineRegistry();
engineRegistry.register(wasmAdapter());
globalThis.borzuxEngine=Object.freeze({
 version:API_VERSION,
 list:()=>engineRegistry.list(),
 start:(id,config)=>engineRegistry.startSync(id,config)
});
