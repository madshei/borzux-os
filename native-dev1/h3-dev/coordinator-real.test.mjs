// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
import test from 'node:test';
import assert from 'node:assert/strict';
import {createHyperEngine} from '../hyperengine/coordinator.mjs';
import {createSmokeAdapters} from './smoke.mjs';
const config=Object.freeze({online:false,development:true});
test('unified registry executes real ARM64 native and TCG adapters',async()=>{
 assert.equal(process.arch,'arm64');
 const engine=createHyperEngine({},createSmokeAdapters({
  native:process.env.BX_H3_NATIVE,qemu:process.env.BX_H3_QEMU,image:process.env.BX_H3_IMAGE
 }));
 const listed=await engine.list();
 assert.deepEqual(listed.map(e=>[e.id,e.available]),[
  ['v8-wasm',false],['native-smoke',true],['qemu-tcg-smoke',true]
 ]);
 assert.equal(engine.capabilities('native-smoke').storage,false);
 assert.equal(engine.capabilities('qemu-tcg-smoke').storage,false);
 await assert.rejects(engine.startAsync('v8-wasm',{directory:'/not-opened',online:false}),/Unavailable/);
 for(const id of ['native-smoke','qemu-tcg-smoke']){
  const session=await engine.startAsync(id,config);
  assert.equal(session.engine,id);
  const result=await session.wait();
  assert.equal(result.ended,true);
  assert.equal(result.clean,true,JSON.stringify(result));
  assert.equal(session.read(),'BORZUX_H3_OK\n');
 }
 console.log('H3_UNIFIED_REGISTRY_REAL_ADAPTERS_PASS');
});
