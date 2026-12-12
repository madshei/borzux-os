import { Kernel } from './js/core/kernel.ts';
import {openSync, fstatSync, readSync, readFileSync, closeSync} from 'node:fs';
import {TextDecoder} from 'node:util';

globalThis.bootBorzux = function(dir) {
 const W = WebAssembly;
 if (typeof W.Suspending !== 'function' || typeof W.promising !== 'function')
   throw Error('JSPI unavailable in Node '+process.version);
 let output = '', tail = '', ended = false, wizard = false, tested = false;
 const decoder = new TextDecoder();
 const put = s => {output=(output+s).slice(-65536);};
 const log = line => put('\n[host] '+line+'\n');
 log('Node '+process.version+' / V8 '+process.versions.v8+' / JSPI OK');
 const module = new W.Module(readFileSync(dir+'/kernel.wasm'));
 log('Unkernel UP / '+W.Module.imports(module).length+' imports / 512 MiB');
 const fd = openSync(dir+'/debian.erofs','r');
 const disk = {
  size:fstatSync(fd).size, flags:1, readOnly:true,
  read(offset,views) {
   for(const v of views) {
    for(let i=0;i<v.length;){
     const n=readSync(fd,v,i,v.length-i,offset);
     if(!n)throw Error('Short EROFS read');
     offset+=n; i+=n;
    }
   }
  },write(){throw Error('Read-only base');}
 };
 const vm = new Kernel({module,cpus:1,memoryMiB:512,cmdline:'console=hvc0 rdinit=/init kw.user=1000',
  disks:[disk],log,onStage:stage=>log(stage),
  write(bytes){
   const s=decoder.decode(bytes,{stream:true});
   put(s);tail=(tail+s).slice(-2048);
   // Only the disposable blank image runs this one-time Zsh setup.
   if(!wizard && tail.includes('zsh-newuser-install') && tail.includes('keys in parentheses ---')){
    wizard=true; setTimeout(()=>{if(!ended)vm.sendInput('0')},50);
   }
   if(!tested && /borzux% /.test(tail)){
    tested=true;
    setTimeout(()=>{if(!ended)vm.sendInput("uname -sr; uname -m; id -u; cat /etc/debian_version; printf 'BX_%s\\n' READY\r")},100);
   }
  }});
 function finish(reason){if(!ended){ended=true;closeSync(fd);log(reason)}}
 globalThis.bx={
  drain(){const s=output;output='';return s},
  send(s){if(!ended)vm.sendInput(s)},
  stop(){if(!ended)vm.stop()},
  get ended(){return ended}
 };
 vm.boot().then(r=>finish('Exit '+JSON.stringify(r)),e=>finish('Boot error '+String(e)));
};
