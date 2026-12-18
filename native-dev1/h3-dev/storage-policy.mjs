// SPDX-License-Identifier: MIT
import {requireDistro} from '../hyperengine/distros.mjs';
export const FIXTURE_BYTES=64*1024*1024;
export function storagePlan(distro){
 requireDistro(distro);
 return Object.freeze({schema:1,engine:'qemu',distro,abi:'aarch64',
  directory:'h3-storage-v1/'+distro,base:'base.erofs',data:'guest-data.raw',
  manifest:'manifest.json',bytes:FIXTURE_BYTES});
}
export function validateManifest(distro,m){
 const p=storagePlan(distro);
 if(!m||typeof m!=='object'||Array.isArray(m))throw Error('Invalid manifest');
 const keys=[...Object.keys(p),'baseSha256','kernelSha256'];
 if(Object.keys(m).length!==keys.length||keys.some(k=>!Object.hasOwn(m,k)))throw Error('Manifest fields');
 for(const k of Object.keys(p))if(m[k]!==p[k])throw Error('Manifest identity');
 for(const k of ['baseSha256','kernelSha256'])if(typeof m[k]!=='string'||!/^[a-f0-9]{64}$/.test(m[k]))throw Error('Manifest digest');
 return p;
}
