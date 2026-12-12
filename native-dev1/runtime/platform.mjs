import {Worker} from 'node:worker_threads';
import {NetStack} from './js/core/net.ts';
import {directBackend} from './js/node/net.ts';
import {resolve} from 'node:path';

export function platform(dir,online,log){
 const workers=new Set();
 const backend=online?directBackend():undefined;
 if(backend){
  const lookup=backend.lookup.bind(backend);
  backend.lookup=name=>name.toLowerCase()==='borzux'?Promise.resolve(['127.0.1.1']):lookup(name);
 }
 const net=backend?new NetStack({backend,hostLoopback:false,log}):undefined;
 let closed=false;
 function spawnCpu(init){
  const w=new Worker(resolve(dir,'cpu.cjs'));
  workers.add(w);
  const terminate=()=>{if(workers.delete(w))void w.terminate()};
  try{w.unref();w.postMessage(init)}catch(error){terminate();throw error}
  return {listen(h){
   w.on('message',m=>{if(!closed)h.message(m)});
   w.on('error',e=>{if(!closed)h.error(e)});
  },terminate};
 }
 return {net,spawnCpu,
  get workers(){return workers.size},
  close(){
   closed=true;
   for(const w of workers)void w.terminate();
   workers.clear();
   net?.close();backend?.close();
  }};
}
