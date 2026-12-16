import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
import {mkdtempSync,copyFileSync,rmSync,existsSync,writeFileSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {setTimeout as wait} from 'node:timers/promises';
import assert from 'node:assert/strict';
await import(pathToFileURL(resolve(process.argv[2])));
const distro=process.argv[4]??'alpine';
const dir=mkdtempSync(join(tmpdir(),'bx-'+distro+'-'));
try{
 for(const f of ['kernel.wasm',distro+'.erofs'])copyFileSync(join(process.argv[3],f),join(dir,f));
 const debian=join(dir,'data.ext4');writeFileSync(debian,'do not touch');
 for(let i=0;i<2;i++){
  const session=borzuxEngine.start('v8-wasm',{directory:dir,distro,memoryMiB:512,cpus:1,online:false,diskGiB:4,columns:0});
  let output='';
  async function until(fn){for(let j=0;j<2400;j++){output=(output+session.read()).slice(-16000);if(fn())return;if(bx.ended)break;await wait(50);}throw Error(distro+' timeout '+JSON.stringify({status:session.status(),idle:bx.idle,output:output.slice(-3000)}));}
  await until(()=>bx.ready);
  session.send("test \"$(cat /usr/lib/kw-distro)\" = "+distro+" && "+(distro==='alpine'?'apk --version':distro==='archlinux'?'pacman --version':'apt-get --version')+" && echo DISTRO_'PASS'\r");
  await until(()=>output.includes('\nDISTRO_PASS\n')&&bx.idle);
  if(i===0){session.send("echo isolated > ~/bx-h2-marker && echo WRITE_'PASS'\r");await until(()=>output.includes('\nWRITE_PASS\n')&&bx.idle);}
  session.send("grep -qx isolated ~/bx-h2-marker && echo PERSIST_'PASS'\r");
  await until(()=>output.includes('\nPERSIST_PASS\n')&&bx.idle);
  assert.equal(bx.devices().display,false);assert.equal(bx.devices().gpu,false);
  session.send("sync && sudo /usr/local/sbin/poweroff\r");
  await until(()=>bx.ended);
  assert.ok(bx.clean&&!bx.failed);
  assert.equal(readFileSync(debian,'utf8'),'do not touch');
  assert.ok(existsSync(join(dir,'data-'+distro+'.ext4')));
  console.log('PASS '+distro+' boot, persistence and isolated disk '+(i+1));
 }
}finally{rmSync(dir,{recursive:true,force:true})}
