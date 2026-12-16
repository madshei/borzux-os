import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
import {mkdtempSync,copyFileSync,rmSync,existsSync,writeFileSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {setTimeout as wait} from 'node:timers/promises';
import assert from 'node:assert/strict';
import {lineDisplay} from './console.mjs';
await import(pathToFileURL(resolve(process.argv[2])));
const distro=process.argv[4]??'alpine';
const dir=mkdtempSync(join(tmpdir(),'bx-'+distro+'-'));
try{
 for(const f of ['kernel.wasm',distro+'.erofs'])copyFileSync(join(process.argv[3],f),join(dir,f));
 const debian=join(dir,'data.ext4');writeFileSync(debian,'do not touch');
 for(let i=0;i<(distro==='alpine'?3:2);i++){
  const session=borzuxEngine.start('v8-wasm',{directory:dir,distro,memoryMiB:512,cpus:1,online:false,diskGiB:4,columns:32,rows:24});
  let output='';const display=lineDisplay();
  async function until(fn){for(let j=0;j<2400;j++){display.feed(session.read());const normalized=display.drain();if(normalized)output=normalized.slice(-16000);if(fn())return;if(bx.ended)break;await wait(50);}throw Error(distro+' timeout '+JSON.stringify({status:session.status(),idle:bx.idle,output:output.slice(-3000)}));}
  await until(()=>bx.ready&&bx.idle);
  if(i===2){
   session.sync();await wait(300);assert.ok(bx.idle,'initial shell remains ready after host sync');
   assert.equal(bx.requestPoweroff(),true,'Android power path from initial Alpine prompt');
   await until(()=>bx.ended);assert.ok(bx.clean&&!bx.failed);console.log('PASS Alpine initial prompt shutdown');continue;
  }
  session.send("test \"$(cat /usr/lib/kw-distro)\" = "+distro+" && "+(distro==='alpine'?'apk --version':distro==='archlinux'?'pacman --version':distro==='fedora'?'dnf --version':distro==='void'?'xbps-install --version':'apt-get --version')+" && echo DISTRO_'PASS'\r");
  assert.equal(bx.requestPoweroff(),false,'shutdown rejected while command is running');
  await until(()=>output.includes('\nDISTRO_PASS\n')&&bx.idle);
  if(distro==='void'){session.send("test \"$(readlink /usr/sbin)\" = /usr/bin && sudo xbps-pkgdb -a && echo XBPS_'PASS'\r");await until(()=>output.includes('\nXBPS_PASS\n')&&bx.idle);}
  if(i===0){session.send("echo isolated > ~/bx-h2-marker && echo WRITE_'PASS'\r");await until(()=>output.includes('\nWRITE_PASS\n')&&bx.idle);}
  session.send("grep -qx isolated ~/bx-h2-marker && echo PERSIST_'PASS'\r");
  await until(()=>output.includes('\nPERSIST_PASS\n')&&bx.idle);
  assert.equal(bx.devices().display,false);assert.equal(bx.devices().gpu,false);
  assert.equal(bx.requestPoweroff(),true,"Android power path from idle prompt");
  await until(()=>bx.ended);
  assert.ok(bx.clean&&!bx.failed);
  assert.equal(readFileSync(debian,'utf8'),'do not touch');
  assert.ok(existsSync(join(dir,'data-'+distro+'.ext4')));
  console.log('PASS '+distro+' boot, persistence and isolated disk '+(i+1));
 }
}finally{rmSync(dir,{recursive:true,force:true})}
