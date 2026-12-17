// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
import {API_VERSION,EngineRegistry,wasmAdapter} from './engine.mjs';

// One session per coordinator; existing Android GuestLease remains the
// cross-process storage lock. No automatic fallback or disk migration.
export function createHyperEngine(host=globalThis, developmentAdapters=[]) {
 const registry=new EngineRegistry(), adapters=new Map();
 function register(adapter){registry.register(adapter);adapters.set(adapter.id,adapter)}
 register(wasmAdapter(host));
 for(const adapter of developmentAdapters) {
  if(!['native-smoke','qemu-tcg-smoke','qemu-linux-smoke'].includes(adapter.id))throw Error('Unapproved development adapter');
  register(adapter);
 }
 let owner=null;
 function acquire(id,config) {
  if(!adapters.has(id))throw Error('Unknown engine: '+id);
  if(owner) {
   if(!owner.session||owner.session.status().ended!==true)throw Error('A guest is already active');
   owner=null;
  }
  if(host.bx&&host.bx.ended!==true)throw Error('A guest is already active outside the coordinator');
  if(id!=='v8-wasm') {
   if(!config||Reflect.ownKeys(config).length!==2||config.online!==false||config.development!==true||
       !Object.hasOwn(config,'online')||!Object.hasOwn(config,'development'))
     throw Error('Explicit offline development fixture required');
   config={online:false};
  }
  owner={id,session:null};
  return {token:owner,config};
 }
 function finish(token,session) {
  if(!session||session.engine!==token.id||typeof session.status!=='function')
   throw Error('Invalid session; coordinator quarantined');
  token.session=session;
  return session;
 }
 function start(id,config) {
   if(!adapters.has(id))throw Error('Unknown engine: '+id);
   if(id!=='v8-wasm')throw Error('Development backend requires startAsync');
   const {token,config:c}=acquire(id,config);
   let session;
   try {session=registry.startSync(id,c);}
   catch(error) {
    if(!host.bx||host.bx.ended===true)owner=null;
    throw error;
   }
   return finish(token,session);
 }
 return Object.freeze({
  version:API_VERSION,
  list:()=>registry.list(),
  capabilities:id=>registry.capabilities(id),
  start,
  async startAsync(id,config) {
   if(id==='v8-wasm')return start(id,config);
   const {token,config:c}=acquire(id,config);
   const adapter=adapters.get(id);
   let probe;
   try {
    probe=await adapter.probe();
    if(probe.available!==true)throw Error('Unavailable engine: '+id+' '+(probe.reason??''));
   } catch(error) {owner=null;throw error;}
   // A launch rejection after admission can leave an uncertain process;
   // retain ownership until the coordinator is explicitly disposed.
   return finish(token,await adapter.start(c));
  }
 });
}
