// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
export const API_VERSION=1;
export class EngineRegistry {
 #engines=new Map();
 register(engine){
  if(!engine||typeof engine.id!=='string'||!/^[a-z][a-z0-9-]*$/.test(engine.id)||typeof engine.probe!=='function'||typeof engine.start!=='function')throw new TypeError('Invalid engine adapter');
  if(this.#engines.has(engine.id))throw Error('Duplicate engine: '+engine.id);
  this.#engines.set(engine.id,engine);
 }
 async list(){
  return Promise.all([...this.#engines.values()].map(async e=>{
   try { const p=await e.probe();return {id:e.id,available:p.available===true,reason:String(p.reason??'')}; }
   catch(err){return {id:e.id,available:false,reason:String(err.message??err)}}
  }));
 }
 startSync(id,config){
  const e=this.#engines.get(id);
  if(!e)throw Error('Unknown engine: '+id);
  const p=e.probe();
  if(p?.then)throw Error('Asynchronous probe requires start()');
  if(p.available!==true)throw Error('Unavailable engine: '+id+' '+(p.reason??''));
  const vm=e.start(config);
  if(vm?.then)throw Error('Asynchronous adapter requires start()');
  return vm;
 }
 async start(id,config){
  const e=this.#engines.get(id);
  if(!e)throw Error('Unknown engine: '+id);
  const p=await e.probe();
  if(p.available!==true)throw Error('Unavailable engine: '+id+' '+(p.reason??''));
  return e.start(config);
 }
}
export function wasmAdapter(host=globalThis){
 return {
  id:'v8-wasm',
  probe:()=>({available:typeof host.bootBorzux==='function'&&typeof host.WebAssembly?.Suspending==='function'&&typeof host.WebAssembly?.promising==='function',reason:'Requires Borzux host and WebAssembly JSPI'}),
  start(c){
   if(!c||typeof c.directory!=='string'||!c.directory)throw TypeError('Missing guest directory');
   if(typeof c.online!=='boolean')throw TypeError('Explicit network policy required');
   if(host.bx&&!host.bx.ended)throw Error('A guest is already active');
   host.bootBorzux(c.directory,c.memoryMiB,c.cpus,c.online,c.diskGiB,c.height??800,c.columns??80,c.rows??24);
   const vm=host.bx;
   return Object.freeze({engine:'v8-wasm',send:s=>vm.send(s),read:()=>vm.drain(),status:()=>({ready:vm.ready,ended:vm.ended,clean:vm.clean,failed:vm.failed}),diagnostics:()=>vm.diagnostics(),sync:()=>vm.sync(),stop:()=>vm.stop()});
  }
 };
}
