import {requireDistro,sessionStrategy} from './distros.mjs';
import {EngineRegistry,wasmAdapter,API_VERSION} from './engine.mjs';
import {shellChannel} from './interactive.mjs';
import {platform} from './platform.mjs';
import {Kernel} from './js/core/kernel.ts';
import {openSync,fstatSync,readSync,readFileSync,closeSync} from 'node:fs';
import {TextDecoder} from 'node:util';
import {openData,ioMeter} from './disk.mjs';
import {lineDisplay,nativePrompt} from './console.mjs';

globalThis.bootBorzux=function(dir,memoryMiB=512,cpus=1,online=false,gb=4,height=800,cols=0,rows=20,distro='debian',jitCost=0,instructionProfile=false){
 requireDistro(distro);
 if(![0,1,2].includes(jitCost)||typeof instructionProfile!=='boolean'||(jitCost!==0&&cpus!==1))throw RangeError('Invalid profiling configuration');
 const bootstrap=sessionStrategy(distro)==='debian-bootstrap';
 // Height retained only for old engine callers; no guest display is configured.
 if(![1,2,4,6,8].includes(cpus)||typeof online!=='boolean')throw Error('Invalid machine configuration');
 if(![256,384,512,768,1024,1536,2048].includes(memoryMiB))throw Error('Invalid RAM preset');
 const zero=performance.now(),stages=[];
 let allocated=0,syncResult='none',exit='running';
 function mark(name){stages.push(name+' @'+Math.round(performance.now()-zero)+'ms')}
 const W=WebAssembly;
 if(typeof W.Suspending!=='function'||typeof W.promising!=='function')throw Error('Missing JSPI');
 let remounted=false,ended=false,tail='',ready=false,syncing=false,clean=false,consoleRaw='';
 const decoder=new TextDecoder(),screen=lineDisplay(),prompt=nativePrompt(distro);
 const tty=cols&&bootstrap?shellChannel(Math.min(240,Math.max(12,cols|0)),Math.min(140,Math.max(4,rows|0)),s=>setTimeout(()=>{if(!ended)vm.sendInput(s)},10)):null;
 const log=s=>screen.feed('\n[host] '+s+'\n');
 log('Node '+process.version+' / JSPI OK / '+memoryMiB+' MiB');
 const module=new W.Module(readFileSync(dir+(cpus>1?'/smp.wasm':'/kernel.wasm')));
 mark("compiled");
 const io=platform(dir,online,log);
 log('Requested CPUs '+cpus+' / '+(online?'direct TCP, UDP, DNS':'offline'));
 const data=openData(dir,module,log,gb,distro);
 mark("disk");
 const baseMeter=ioMeter();
 let fd,vm;
 const previousCost=process.env.KW_JIT_COST;
 function finish(result){
  if(ended)return;
  ended=true;
  exit=['halt','error','stop','trap','panic'].includes(result.kind)?result.kind:'other';
  if(jitCost!==0){if(previousCost===undefined)delete process.env.KW_JIT_COST;else process.env.KW_JIT_COST=previousCost;}
  io.close();
  try{data.close();clean=remounted&&result.kind==='halt'&&!data.failed}
  catch(e){log('Final disk flush failed: '+e.message)}
  finally{if(fd!==undefined)closeSync(fd)}
  log('Exit '+result.kind+' '+(result.reason||''));
 }
 try{
  fd=openSync(dir+'/'+distro+'.erofs','r');
  const base={size:fstatSync(fd).size,flags:1,readOnly:true,
   read(off,views){baseMeter.measure('read',views,()=>{for(const v of views)for(let i=0;i<v.length;){
    const n=readSync(fd,v,i,v.length-i,off);
    if(!n)throw Error('Short EROFS read');i+=n;off+=n;
   }})},write(){throw Error('Read-only base')}};
  const disks=[base,data];
  if(bootstrap){
  const bytes=readFileSync(dir+'/shell.bin');
  const shell={size:bytes.length,flags:1,readOnly:true,
   read(offset,views){for(const v of views){v.set(bytes.subarray(offset,offset+v.length));offset+=v.length}},
   write(){throw Error('Read-only shell bootstrap')}};
   disks.push(shell);
  }
  if(jitCost!==0)process.env.KW_JIT_COST=String(jitCost);
  vm=new Kernel({module,cpus,profile:instructionProfile?{hz:0,insns:1000000}:undefined,spawnCpu:io.spawnCpu,net:io.net,memoryMiB,cmdline:'console=hvc0 rdinit=/init kw.user=1000',
   disks,log,onStage:(stage,detail)=>{
    if(stage==='memory')allocated=detail.mib;
    if(['memory','instantiate','start','exit'].includes(stage))mark(stage);
    log(stage);
   },write(bytes){
    const s=decoder.decode(bytes,{stream:true});
    if(tty)tty.feed(s);else screen.feed(s);tail=(tail+s).slice(-2048);
    if(!bootstrap){
     if(cols)consoleRaw+=s;
     prompt.feed(s);
    }
    if(!ready&&(bootstrap?tail.includes('BORZUX_SESSION_READY'):prompt.idle)){ready=true;mark('session')}
    if(tail.includes('kw-shutdown: /data is clean'))remounted=true;
    if(tail.includes('zsh-newuser-install')&&tail.includes('keys in parentheses ---')){
     tail='';setTimeout(()=>{if(!ended)vm.sendInput('0')},40);
    }
   }});
  // Opt-in instruction samples: only system library/executable basenames, never
  // raw guest paths, command names, PIDs, addresses outside system binaries or user data.
  function guestProfile(){
   if(!instructionProfile)return {status:'off'};
   if(!vm.profiler)return {status:ready?'unavailable':'pending'};
   const r=vm.profiler.report();
   const system=p=>/^\/(?:usr\/)?(?:lib64|lib|bin|sbin)\/(?:[A-Za-z0-9_.+-]+\/)*[A-Za-z0-9_.+-]+$/.test(p)&&!p.split('/').includes('..');
   return {status:'active',period:r.insnPeriod,durationMs:r.durationMs,totals:r.totals,
    files:r.files.filter(x=>system(x.path)).slice(0,12).map(x=>({file:x.path.split('/').pop(),samples:x.insnSamples})),
    sites:r.sites.filter(x=>system(x.path)).slice(0,12).map(x=>({file:x.path.split('/').pop(),offset:x.off,samples:x.insnSamples}))};
  }
  // Session-local counters; instruction profiling is explicitly opt-in.
  function performanceStats(){
   return {wallMs:performance.now()-zero,hostArch:process.arch,hostPlatform:process.platform,
    requestedCpus:cpus,effectiveCpus:vm.cpus,cpuLimit:vm.cpuLimit?.reason??null,
    memory64:vm.memory64,sharedMemory:vm.sharedMemory,
    jitCostPolicy:jitCost===0?(process.env.KW_JIT_COST??'auto'):String(jitCost),
    guestProfile:guestProfile(),
    jit:vm.jitStatsAll(),jitPerCpu:vm.jitStatsPerCpu(),
    scheduler:{...vm.stats},baseIO:baseMeter.snapshot(),dataIO:data.metrics()};
  }
  globalThis.bx={
   performanceStats,
   get login(){return tty?.login??''},loginInput(id,text){return tty?.loginInput(id,text)??false},
   // Never collect console text, commands, frame contents or network endpoints.
   diagnostics(){
    const n=io.net?.stats;
    return [
     'Node '+process.version+' / V8 '+process.versions.v8+' / JSPI OK',
     'Distro '+distro,
     'Kernel '+(cpus>1?'SMP':'UP')+' / allocated '+allocated+' MiB / host CPU threads '+(1+io.workers),
     'Session ready='+ready+' / exit='+exit+' / clean='+clean,
     'Disk failed='+data.failed+' / sync='+(syncing?'pending':syncResult),
     n?'Packets rx='+n.rx+' tx='+n.tx+' / DNS '+n.dns+' TCP '+n.tcpOpened+' UDP '+n.udpOpened:'Network offline',
     'Headless / guest display='+vm.devicesPresent().display+' / GPU='+vm.devicesPresent().gpu,
     'Runtime stages (since Node boot) '+stages.join(', '),
     'Performance '+JSON.stringify(performanceStats())
    ].join('\n');
   },
   devices(){return vm.devicesPresent()},
   info(){const n=io.net?.stats;return (1+io.workers)+' CPU threads · '+(n?'DNS '+n.dns+' · TCP '+n.tcpOpened+' · UDP '+n.udpOpened:'Offline')},
   drain:tty?tty.drain:!bootstrap&&cols?()=>{const out=consoleRaw;consoleRaw='';return out}:screen.drain,get ttyReady(){return tty?.ready??ready},get idle(){return tty?!!tty.idle:ready&&prompt.idle},
   send(s){if(!ended){tty?.sent();if(!tty){tail='';prompt.sent(s)}vm.sendInput(s)}},
   terminalReply(s){if(!ended&&typeof s==='string'&&s.length<=512&&/^(?:\x1b\[[?=>]?[0-9;]*[cRn]|\x1b\[[?0-9;]*\$y)+$/.test(s))vm.sendInput(s)},
   requestPoweroff(){if(ended||!ready||!this.idle)return false;this.send('sync && sudo /usr/local/sbin/poweroff\r');return true},
   get ready(){return ready},get ended(){return ended},get clean(){return clean},
   get failed(){return data.failed},
   sync(){if(ended||syncing)return;syncing=true;
    vm.requestSync({timeout:8000}).then(ok=>{syncResult=ok&&!data.failed?'acknowledged':'unconfirmed';if(!ended)log(ok&&!data.failed?'Disk sync acknowledged':'Sync not confirmed')})
     .catch(e=>{syncResult='error';log(String(e))}).finally(()=>{syncing=false})},
   prepareExit(){
    if(ended){globalThis.saved=true;return Promise.resolve(clean&&!data.failed)}
    return vm.requestSync({timeout:3000}).then(ok=>ok===true&&!data.failed,()=>false)
     .finally(()=>{globalThis.saved=true})},
   stop(){if(!ended)vm.stop()}
  };
  vm.boot().then(finish,e=>finish({kind:'error',reason:String(e)}));
 }catch(e){finish({kind:'error'});throw e}
};

// Synchronous entry point for the Android JNI bridge; async registry remains
// available for future external backends. Legacy bx remains for existing runtime regression callers.
const engineRegistry=new EngineRegistry();
engineRegistry.register(wasmAdapter());
globalThis.borzuxEngine=Object.freeze({
 version:API_VERSION,
 list:()=>engineRegistry.list(),
 capabilities:id=>engineRegistry.capabilities(id),
 start:(id,config)=>engineRegistry.startSync(id,config)
});
