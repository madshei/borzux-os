import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
import {mkdtempSync,copyFileSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {setTimeout as wait} from 'node:timers/promises';
import assert from 'node:assert/strict';
await import(pathToFileURL(resolve(process.argv[2])));
const dir=mkdtempSync(join(tmpdir(),'bx-fedora-benchmark-'));
let session;
async function until(fn,seconds=600){
 const deadline=Date.now()+seconds*1000;
 while(Date.now()<deadline){
  const chunk=session.read();if(chunk){output=(output+chunk).slice(-24000);}
  if(fn())return;
  if(bx.ended)break;
  await wait(50);
 }
 throw Error('Fedora benchmark timeout: '+output.slice(-5000)+'\n'+bx.diagnostics());
}
let output='';
async function run(label,command){
 output='';
 const start=performance.now();
 // Separate command echo from the result marker and time the entire operation.
 session.send("("+command+") && printf '\\nBX_"+label+"_%s\\n' PASS || printf '\\nBX_"+label+"_%s\\n' FAIL\r");
 await until(()=>new RegExp('\\nBX_'+label+'_(PASS|FAIL)\\r?\\n').test(output)&&bx.idle);
 console.log(label+' elapsed_ms='+Math.round(performance.now()-start)+'\n'+output.slice(-5000)+'\n'+bx.diagnostics());
 assert.match(output,new RegExp('\\nBX_'+label+'_PASS\\r?\\n'));
}
async function boot(cpus,online){
 output='';
 session=borzuxEngine.start('v8-wasm',{directory:dir,distro:'fedora',memoryMiB:2048,cpus,online,diskGiB:4,columns:80,rows:24});
 await until(()=>bx.ready&&bx.idle,120);
 await run('CPU'+cpus,'test "$(nproc)" = '+cpus);
}
async function halt(){
 assert.equal(bx.requestPoweroff(),true);
 await until(()=>bx.ended,120);
 assert.ok(bx.clean&&!bx.failed);
 session=undefined;
}
try{
 for(const f of ['kernel.wasm','smp.wasm','cpu.cjs','fedora.erofs'])copyFileSync(join(process.argv[3],f),join(dir,f));
 await boot(1,true);
 await run('DOWNLOAD','sudo -n dnf --repo=fedora makecache');
 await run('UP_QUERY','sudo -n dnf -C --repo=fedora repoquery nano | grep -q nano');
 await run('INSTALL','sudo -n dnf -y --setopt=install_weak_deps=False install nano && nano --version && rpm -q nano');
 await halt();
 await boot(2,false);
 await run('SMP_QUERY','sudo -n dnf -C --repo=fedora repoquery nano | grep -q nano');
 await run('PERSIST','nano --version && rpm -q nano');
 await halt();
 await boot(1,false);
 await run('UP_WARM_QUERY','sudo -n dnf -C --repo=fedora repoquery nano | grep -q nano');
 await halt();
 console.log('PASS Fedora persistent online/offline UP/SMP DNF5 workload');
}finally{
 if(session&&!bx.ended){bx.stop();for(let i=0;i<100&&!bx.ended;i++)await wait(50);}
 rmSync(dir,{recursive:true,force:true});
}
