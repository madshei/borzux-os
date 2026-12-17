import {requireDistro} from './distros.mjs';
// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
export const API_VERSION=1;
export const WASM_LIMITS=Object.freeze({memoryMiB:Object.freeze([256,384,512,768,1024,1536,2048]),cpus:Object.freeze([1,2,4,6,8]),diskGiB:Object.freeze([4,8,16])});
export function validateWasmConfig(c){
 if(!c||typeof c.directory!=='string'||!c.directory)throw TypeError('Missing guest directory');
 if(typeof c.online!=='boolean')throw TypeError('Explicit network policy required');
 const config={...c,distro:c.distro??'debian',memoryMiB:c.memoryMiB??512,cpus:c.cpus??1,diskGiB:c.diskGiB??4};
 requireDistro(config.distro);
 config.jitCost=c.jitCost??0;
 config.instructionProfile=c.instructionProfile??false;
 if(![0,1,2].includes(config.jitCost)||typeof config.instructionProfile!=='boolean')throw RangeError('Unsupported profiling configuration');
 if(config.jitCost!==0&&config.cpus!==1)throw RangeError('Experimental JIT cost requires UP');
 for(const field of Object.keys(WASM_LIMITS))if(!WASM_LIMITS[field].includes(config[field]))throw RangeError('Unsupported '+field);
 if(config.cpus>1&&config.memoryMiB<512)throw RangeError('SMP requires at least 512 MiB');
 return config;
}
export class EngineRegistry {
 #engines=new Map();
 register(engine){
  if(!engine||typeof engine.id!=='string'||!/^[a-z][a-z0-9-]*$/.test(engine.id)||typeof engine.probe!=='function'||typeof engine.start!=='function')throw new TypeError('Invalid engine adapter');
  if(this.#engines.has(engine.id))throw Error('Duplicate engine: '+engine.id);
  this.#engines.set(engine.id,engine);
 }
 capabilities(id){const e=this.#engines.get(id);if(!e)throw Error('Unknown engine: '+id);return e.capabilities?.()??{};}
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
  capabilities:()=>({architecture:'aarch64',isolation:'guest-kernel',display:false,network:['offline','direct'],limits:WASM_LIMITS}),
  probe:()=>({available:typeof host.bootBorzux==='function'&&typeof host.WebAssembly?.Suspending==='function'&&typeof host.WebAssembly?.promising==='function',reason:'Requires Borzux host and WebAssembly JSPI'}),
  start(c){
   c=validateWasmConfig(c);
   if(host.bx&&!host.bx.ended)throw Error('A guest is already active');
   host.bootBorzux(c.directory,c.memoryMiB,c.cpus,c.online,c.diskGiB,c.height??800,c.columns??80,c.rows??24,c.distro,c.jitCost,c.instructionProfile);
   const vm=host.bx;
   return Object.freeze({
    engine:'v8-wasm',send:s=>vm.send(s),read:()=>vm.drain(),
    status:()=>({ready:vm.ready,ended:vm.ended,clean:vm.clean,failed:vm.failed}),
    diagnostics:()=>vm.diagnostics(),sync:()=>vm.sync(),stop:()=>vm.stop(),
    // Additive v1 interactive session contract. No UI dependency on the host global.
    consoleState:()=>({ready:vm.ttyReady===true,idle:vm.idle===true,login:vm.login??''}),
    loginInput:(id,text)=>vm.loginInput(id,text),
    terminalReply:s=>vm.terminalReply(s),
    requestPoweroff:()=>vm.requestPoweroff(),
    prepareExit:()=>vm.prepareExit()
   });
  }
 };
}
