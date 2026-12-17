// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
// Real host integration: packaged WASM runtime and trusted one-shot fixtures
// share one coordinator. This is not Android production dispatch.
import assert from 'node:assert/strict';
import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
import {mkdtempSync,copyFileSync,rmSync,statSync,writeFileSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {setTimeout as wait} from 'node:timers/promises';
import {createHyperEngine} from '../hyperengine/coordinator.mjs';
import {createSmokeAdapters} from './smoke.mjs';

await import(pathToFileURL(resolve(process.argv[2])));
const assets=resolve(process.argv[3]);
const registry=createHyperEngine(globalThis,createSmokeAdapters({
 native:process.env.BX_H3_NATIVE,qemu:process.env.BX_H3_QEMU,image:process.env.BX_H3_IMAGE
}));
assert.deepEqual((await registry.list()).map(e=>[e.id,e.available]),[
 ['v8-wasm',true],['native-smoke',true],['qemu-tcg-smoke',true]
]);
const dir=mkdtempSync(join(tmpdir(),'bx-h3-unified-'));
const wasm={directory:dir,distro:'alpine',memoryMiB:512,cpus:1,online:false,diskGiB:4,columns:80,rows:24};
const fixture={online:false,development:true};
let active;
async function until(s,predicate){
 let output='';
 const deadline=Date.now()+120000;
 while(Date.now()<deadline){
  output=(output+s.read()).slice(-32000);
  if(predicate(output))return;
  if(s.status().ended)break;
  await wait(50);
 }
 throw Error('Unified WASM test timeout: '+output.slice(-2000));
}
async function boot(write){
 const session=registry.start('v8-wasm',wasm);active=session;
 await until(session,()=>session.consoleState().ready&&session.consoleState().idle);
 await assert.rejects(registry.startAsync('native-smoke',fixture),/already active/);
 await assert.rejects(registry.startAsync('qemu-tcg-smoke',fixture),/already active/);
 session.send((write?'echo unified-h3 > ~/bx-h3-marker && ':'')+
  "grep -qx unified-h3 ~/bx-h3-marker && echo UNIFIED_'PASS'\r");
 await until(session,o=>/\nUNIFIED_PASS\r?\n/.test(o)&&session.consoleState().idle);
 assert.equal(session.requestPoweroff(),true);
 await until(session,()=>session.status().ended);
 assert.equal(session.status().clean,true);
 assert.equal(session.status().failed,false);
 active=null;
}
try{
 for(const f of ['kernel.wasm','alpine.erofs'])copyFileSync(join(assets,f),join(dir,f));
 const sentinel=join(dir,'data.ext4'),disk=join(dir,'data-alpine.ext4');
 writeFileSync(sentinel,'unrelated disk sentinel');
 await boot(true);
 const before=statSync(disk);
 for(const id of ['native-smoke','qemu-tcg-smoke']){
  // Ownership must cover asynchronous probe/start, even for fast fixtures.
  const pending=registry.startAsync(id,fixture);
  assert.throws(()=>registry.start('v8-wasm',wasm),/already active/);
  active=await pending;
  const result=await active.wait();
  assert.equal(result.ended,true);assert.equal(result.clean,true,JSON.stringify(result));
  assert.equal(active.read(),'BORZUX_H3_OK\n');
  active=null;
 }
 const after=statSync(disk);
 assert.deepEqual([after.ino,after.size,after.mtimeMs],[before.ino,before.size,before.mtimeMs]);
 assert.equal(readFileSync(sentinel,'utf8'),'unrelated disk sentinel');
 await boot(false);
 assert.equal(readFileSync(sentinel,'utf8'),'unrelated disk sentinel');
 console.log('H3_REAL_THREE_ENGINE_COORDINATOR_PASS');
}finally{
 if(active&&!active.status().ended){
  active.stop();
  if(active.wait)await active.wait();
  else for(let i=0;i<100&&!active.status().ended;i++)await wait(50);
 }
 if(!active||active.status().ended)rmSync(dir,{recursive:true,force:true});
}
