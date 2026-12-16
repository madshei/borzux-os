import * as fs from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {decodeKwsparse} from './js/core/kwsparse.ts';
import {F_FLUSH, FlushTracker} from './js/core/block.ts';

const sizes=[4,8,16];
function transfer(fd,off,views,writing,limit){
 for(const v of views){
  if(!Number.isSafeInteger(off)||off<0||off+v.length>limit)throw Error('Disk bounds');
  for(let i=0;i<v.length;){
   const n=(writing?fs.writeSync:fs.readSync)(fd,v,i,v.length-i,off);
   if(n<=0)throw Error('Short disk I/O');
   off+=n;i+=n;
  }
 }
}
// The Android lock covers staging, boot, guest I/O and final fsync.
export function openData(dir,module,log,gb=4,distro='debian'){
 if(!['debian','alpine'].includes(distro))throw Error('Unsupported distro');
 const path=dir+(distro==='debian'?'/data.ext4':'/data-alpine.ext4');
 if(fs.existsSync(path))gb=fs.statSync(path).size/2**30;
 if(!sizes.includes(gb))throw Error('Invalid data disk size. Preserved original.');
 const SIZE=gb*2**30;
 if(!fs.existsSync(path)){
  const seed=gb===4?WebAssembly.Module.customSections(module,'unkernel.datadisk')[0]:fs.readFileSync(dir+'/data'+gb+'.bin');
  const img=decodeKwsparse(gunzipSync(Buffer.from(seed)));
  if(img.size!==SIZE||img.blockSize!==4096)throw Error('Unexpected seed geometry');
  const temp=path+'.new';
  const f=fs.openSync(temp,'w',0o600);
  try{
   fs.ftruncateSync(f,SIZE);
   img.indices.forEach((b,i)=>transfer(f,b*img.blockSize,[img.block(i)],true,SIZE));
   fs.fsyncSync(f);
  }finally{fs.closeSync(f)}
  fs.renameSync(temp,path);
  const parent=fs.openSync(dir,'r');
  try{fs.fsyncSync(parent)}finally{fs.closeSync(parent)}
  log('Created private sparse data.ext4');
 }
 const fd=fs.openSync(path,'r+'), tracker=new FlushTracker();
 try{
  const header=Buffer.alloc(2);
  transfer(fd,1080,[header],false,SIZE);
  if(fs.fstatSync(fd).size!==SIZE||header.readUInt16LE()!==0xef53)
    throw Error('Invalid data disk. Preserved original; boot refused.');
 }catch(e){fs.closeSync(fd);throw e}
 let failed=false;
 function guard(fn){
  try{return fn()}catch(e){if(!failed)log('Data disk I/O failure: '+e.message);failed=true;throw e}
 }
 return {
  size:SIZE,flags:F_FLUSH,persistent:true,
  get failed(){return failed},
  get flushSeq(){return tracker.flushSeq},
  whenFlushed(after){return tracker.whenFlushed(after)},
  read(off,views){guard(()=>transfer(fd,off,views,false,SIZE))},
  write(off,views){guard(()=>transfer(fd,off,views,true,SIZE))},
  flush(){const seq=tracker.begin();guard(()=>fs.fsyncSync(fd));tracker.done(seq)},
  close(){try{this.flush()}finally{fs.closeSync(fd)}}
 };
}
