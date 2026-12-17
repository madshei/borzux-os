// SPDX-License-Identifier: MIT
import test from 'node:test';
import assert from 'node:assert/strict';
import {createHyperEngine} from './coordinator.mjs';
function hostFixture(){
 const host={WebAssembly:{Suspending(){},promising(){}},bootBorzux(){
  this.bx={ready:true,ended:false,send(){},drain(){return ''},diagnostics(){return ''},stop(){this.ended=true}};
 }};
 return host;
}
function adapter(id,gate=Promise.resolve()){
 let started=0,ended=false;
 return {id,probe:async()=>({available:true}),capabilities:()=>({storage:false}),
  async start(c){assert.deepEqual(c,{online:false});started++;await gate;
   return {engine:id,status:()=>({ended}),stop(){},finish(){ended=true}};
  },count:()=>started};
}
const wasm={directory:'/fixture',online:false},dev={online:false,development:true};
test('explicit development selection and no automatic fallback',async()=>{
 const native=adapter('native-smoke'),r=createHyperEngine(hostFixture(),[native]);
 assert.equal(r.version,1);assert.equal((await r.list()).length,2);
 for(const c of [{online:false},{online:true,development:true},{...dev,directory:'/disk'},{...dev,diskGiB:4}])
  await assert.rejects(r.startAsync('native-smoke',c),/Explicit offline/);
 assert.equal(native.count(),0);
 assert.throws(()=>r.start('native-smoke',dev),/startAsync/);
 assert.equal((await r.startAsync('native-smoke',dev)).engine,'native-smoke');
});
test('lease covers pending start and actual backend termination',async()=>{
 let release;const gate=new Promise(r=>release=r);
 const native=adapter('native-smoke',gate),qemu=adapter('qemu-linux-smoke'),r=createHyperEngine(hostFixture(),[native,qemu]);
 const pending=r.startAsync('native-smoke',dev);
 assert.throws(()=>r.start('v8-wasm',wasm),/already active/);
 await assert.rejects(r.startAsync('qemu-linux-smoke',dev),/already active/);
 release();const s=await pending;s.stop();
 assert.throws(()=>r.start('v8-wasm',wasm),/already active/);
 s.finish();const w=r.start('v8-wasm',wasm);
 await assert.rejects(r.startAsync('qemu-linux-smoke',dev),/already active/);
 w.stop();assert.equal((await r.startAsync('qemu-linux-smoke',dev)).engine,'qemu-linux-smoke');
});
test('default factory registers WASM only',async()=>{
 const r=createHyperEngine(hostFixture());assert.deepEqual((await r.list()).map(x=>x.id),['v8-wasm']);
 await assert.rejects(r.startAsync('native-smoke',dev),/Unknown engine/);
});
test('unavailable probe releases, uncertain launch quarantines',async()=>{
 assert.throws(()=>createHyperEngine(hostFixture(),[adapter('other')]),/Unapproved/);
 const unavailable={id:'native-smoke',probe:()=>({available:false}),start(){throw Error('must not start')}};
 const r=createHyperEngine(hostFixture(),[unavailable]);await assert.rejects(r.startAsync('native-smoke',dev),/Unavailable/);
 r.start('v8-wasm',wasm).stop();
 const broken={id:'native-smoke',probe:()=>({available:true}),start(){throw Error('uncertain launch')}};
 const q=createHyperEngine(hostFixture(),[broken]);await assert.rejects(q.startAsync('native-smoke',dev),/uncertain launch/);
 assert.throws(()=>q.start('v8-wasm',wasm),/already active/);
});

test('reject a legacy host VM outside coordinator ownership',async()=>{
 const host=hostFixture();host.bootBorzux();
 const native=adapter('native-smoke'),r=createHyperEngine(host,[native]);
 await assert.rejects(r.startAsync('native-smoke',dev),/already active outside/);
 assert.equal(native.count(),0);
 host.bx.stop();assert.equal((await r.startAsync('native-smoke',dev)).engine,'native-smoke');
});
test('invalid adapter session never releases ownership',async()=>{
 const r=createHyperEngine(hostFixture(),[{id:'native-smoke',probe:()=>({available:true}),start:()=>({engine:'other',status:()=>({ended:true})})}]);
 await assert.rejects(r.startAsync('native-smoke',dev),/quarantined/);
 assert.throws(()=>r.start('v8-wasm',wasm),/already active/);
});

test('sync unknown engine preserves v1 error and legacy VM guard after prior session',async()=>{
 const host=hostFixture(),r=createHyperEngine(host,[adapter('native-smoke')]);
 assert.throws(()=>r.start('missing',{}),/Unknown engine/);
 r.start('v8-wasm',wasm).stop();host.bootBorzux();
 await assert.rejects(r.startAsync('native-smoke',dev),/already active outside/);
});
