// SPDX-License-Identifier: MIT
import test from 'node:test';
import assert from 'node:assert/strict';
import {storagePlan,validateManifest} from './storage-policy.mjs';
const distros=['debian','alpine','kali','ubuntu','archlinux','fedora','void'];
test('distinct storage namespaces and cross-distro manifest rejection',()=>{
 const plans=distros.map(storagePlan);
 assert.equal(new Set(plans.map(p=>p.directory)).size,7);
 for(const p of plans){
  const m={...p,baseSha256:'a'.repeat(64),kernelSha256:'b'.repeat(64)};
  validateManifest(p.distro,m);
  for(const other of distros.filter(d=>d!==p.distro))assert.throws(()=>validateManifest(other,m));
  for(const patch of [{directory:'../data.ext4'},{data:'/data.ext4'},{engine:'wasm'},{base:'../base.erofs'},{bytes:0}])assert.throws(()=>validateManifest(p.distro,{...m,...patch}));
 }
});
