// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';
import {DISTROS,diskName} from '../hyperengine/distros.mjs';
import {storagePlan,validateManifest,FIXTURE_BYTES} from './storage-policy.mjs';
const dirs=new Set();
for(const d of DISTROS){
 const p=storagePlan(d);
 assert(!dirs.has(p.directory));dirs.add(p.directory);
 assert.notEqual(p.data,diskName(d));
 assert.equal(p.bytes,FIXTURE_BYTES);
 const m={...p,baseSha256:'a'.repeat(64),kernelSha256:'b'.repeat(64)};
 assert.deepEqual(validateManifest(d,m),p);
 for(const bad of [{data:diskName(d)},{directory:'../guest'},{bytes:0},{engine:'v8-wasm'},{abi:'x86_64'},{baseSha256:'bad'},{extra:true}])
  assert.throws(()=>validateManifest(d,{...m,...bad}));
}
for(const d of ['../debian','/debian','data.ext4','DEBIAN','',null])assert.throws(()=>storagePlan(d));
console.log('H3_STAGE7_STORAGE_POLICY_PASS');
