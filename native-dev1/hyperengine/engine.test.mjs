// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
import test from 'node:test';
import assert from 'node:assert/strict';
import {EngineRegistry,wasmAdapter} from './engine.mjs';
test('registry rejects unknown and duplicate adapters',async()=>{
 const r=new EngineRegistry(),e={id:'fixture',probe:()=>({available:false}),start(){throw Error('must not start')}};
 r.register(e);assert.throws(()=>r.register(e),/Duplicate/);
 await assert.rejects(r.start('missing',{}),/Unknown/);
 await assert.rejects(r.start('fixture',{}),/Unavailable/);
 assert.equal((await r.list())[0].available,false);
});
test('probe failures are reported',async()=>{
 const r=new EngineRegistry();r.register({id:'broken',probe(){throw Error('unsupported')},start(){}});
 assert.deepEqual(await r.list(),[{id:'broken',available:false,reason:'unsupported'}]);
});
test('V8 adapter preserves network policy and refuses concurrent guests',async()=>{
 let args;const host={WebAssembly:{Suspending(){},promising(){}},bootBorzux(...a){args=a;this.bx={ended:false,ready:true,send(){},drain(){return 'fixture'},diagnostics(){return 'fixture'},sync(){},stop(){this.ended=true}}}};
 const r=new EngineRegistry();r.register(wasmAdapter(host));
 await assert.rejects(r.start('v8-wasm',{directory:'/tmp/fixture'}),/network policy/);
 const vm=await r.start('v8-wasm',{directory:'/tmp/fixture',memoryMiB:512,cpus:2,online:false,diskGiB:4});
 assert.deepEqual(args,['/tmp/fixture',512,2,false,4,800,80,24,'debian',0,false]);
 assert.equal(vm.read(),'fixture');assert.equal(vm.status().ready,true);
 await assert.rejects(r.start('v8-wasm',{directory:'/tmp/fixture',online:false}),/already active/);
 vm.stop();assert.equal(vm.status().ended,true);
});

test('synchronous registry supports JNI and rejects unknown engines',()=>{
 const r=new EngineRegistry();
 r.register({id:'fixture',probe:()=>({available:true}),start:c=>c});
 assert.deepEqual(r.startSync('fixture',{online:false}),{online:false});
 assert.throws(()=>r.startSync('missing',{}),/Unknown/);
 r.register({id:'async-probe',probe:async()=>({available:true}),start(){throw Error('must not start')}});
 assert.throws(()=>r.startSync('async-probe',{}),/Asynchronous probe/);
});

test('resource limits and capability contract',()=>{
 const host={WebAssembly:{Suspending(){},promising(){}},bootBorzux(){throw Error('must not start')}};
 const r=new EngineRegistry();r.register(wasmAdapter(host));
 assert.equal(r.capabilities('v8-wasm').display,false);
 assert.deepEqual(r.capabilities('v8-wasm').limits.diskGiB,[4,8,16]);
 for(const config of [{cpus:3},{memoryMiB:17},{diskGiB:99},{cpus:2,memoryMiB:256}])assert.throws(()=>r.startSync('v8-wasm',{directory:'/tmp/fixture',online:false,...config}),/Unsupported|SMP requires/);
});

test('reject unqualified distro and path traversal',()=>{const r=new EngineRegistry();r.register(wasmAdapter({WebAssembly:{Suspending(){},promising(){}},bootBorzux(){throw Error('must not start')}}));for(const distro of ['../debian','unknown','fedora/../debian','void/../debian'])assert.throws(()=>r.startSync('v8-wasm',{directory:'/tmp/fixture',online:false,distro}),/Unsupported distro/);});

test('all seven qualified distros have distinct persistent storage',async()=>{const {DISTROS,diskName}=await import('./distros.mjs');assert.deepEqual(DISTROS.map(diskName),['data.ext4','data-alpine.ext4','data-kali.ext4','data-ubuntu.ext4','data-archlinux.ext4','data-fedora.ext4','data-void.ext4']);});

test('all native-console distributions use the same session strategy',async()=>{const {DISTROS,sessionStrategy}=await import('./distros.mjs');assert.deepEqual(DISTROS.map(sessionStrategy),['debian-bootstrap','native-console','native-console','native-console','native-console','native-console','native-console']);assert.throws(()=>sessionStrategy('unknown'),/Unsupported distro/);});

test('Fedora is admitted as an isolated native-console guest',async()=>{const {validateWasmConfig}=await import('./engine.mjs');const {diskName,sessionStrategy}=await import('./distros.mjs');assert.equal(validateWasmConfig({directory:'/tmp/fixture',distro:'fedora',online:false}).distro,'fedora');assert.equal(diskName('fedora'),'data-fedora.ext4');assert.equal(sessionStrategy('fedora'),'native-console');});

test('Void is admitted as an isolated native-console guest',async()=>{const {validateWasmConfig}=await import('./engine.mjs');const {diskName,sessionStrategy}=await import('./distros.mjs');assert.equal(validateWasmConfig({directory:'/tmp/fixture',distro:'void',online:false}).distro,'void');assert.equal(diskName('void'),'data-void.ext4');assert.equal(sessionStrategy('void'),'native-console');});

test('experimental profiling config is explicit and UP-only for pinned JIT cost',async()=>{
 const {validateWasmConfig}=await import('./engine.mjs');
 const base={directory:'/tmp/fixture',online:false};
 assert.equal(validateWasmConfig(base).jitCost,0);
 assert.equal(validateWasmConfig(base).instructionProfile,false);
 assert.equal(validateWasmConfig({...base,jitCost:1,instructionProfile:true}).jitCost,1);
 for(const c of [{jitCost:3},{jitCost:'1'},{instructionProfile:1},{cpus:2,jitCost:2}])assert.throws(()=>validateWasmConfig({...base,...c}),/profiling configuration|requires UP/);
});

test('interactive session delegates to the original VM, not mutable host globals',async()=>{
 const calls=[];let ended=false;
 const vm={ready:true,ttyReady:true,idle:true,login:'1 user',clean:false,failed:false,
 get ended(){return ended},send:s=>calls.push(['send',s]),drain:()=> 'console',
 diagnostics:()=> 'diag',sync:()=>calls.push(['sync']),stop:()=>{ended=true;calls.push(['stop'])},
 loginInput:(id,s)=>{calls.push(['login',id,s]);return true},
 terminalReply:s=>calls.push(['reply',s]),requestPoweroff:()=>{calls.push(['power']);return true},
 prepareExit:async()=>false};
 const host={WebAssembly:{Suspending(){},promising(){}},bootBorzux(){this.bx=vm}};
 const r=new EngineRegistry();r.register(wasmAdapter(host));
 const session=r.startSync('v8-wasm',{directory:'/tmp/fixture',online:false});
 host.bx={}; // session must retain original VM reference
 assert.deepEqual(session.consoleState(),{ready:true,idle:true,login:'1 user'});
 assert.equal(session.loginInput(1,'secret\\r'),true);session.terminalReply('reply');
 assert.equal(session.requestPoweroff(),true);assert.equal(session.status().ended,false);
 assert.equal(await session.prepareExit(),false);
 session.stop();assert.equal(session.status().ended,true);
 assert.deepEqual(calls,[['login',1,'secret\\r'],['reply','reply'],['power'],['stop']]);
});
