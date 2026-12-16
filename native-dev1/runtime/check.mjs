import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
import {mkdtempSync,copyFileSync,rmSync,statSync,writeFileSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {setTimeout as wait} from 'node:timers/promises';
import assert from 'node:assert/strict';
import {lineDisplay} from './console.mjs';

const term=lineDisplay();
term.feed('%       \r\x1b[');term.feed('Kborzux% u\bu');term.feed('name\r\n');
assert.equal(term.drain(),'borzux% uname\n');
term.feed('abc\rXY\x1b[K');assert.equal(term.drain(),'borzux% uname\nXY');
await import(pathToFileURL(resolve(process.argv[2])));
const dir=mkdtempSync(join(tmpdir(),'bx-ci-'));
const image=join(dir,'data.ext4');
assert.equal(borzuxEngine.version,1);
assert.equal(borzuxEngine.capabilities('v8-wasm').display,false);
assert.throws(()=>borzuxEngine.start('v8-wasm',{directory:dir,online:false,cpus:3}),/Unsupported cpus/);
assert.equal((await borzuxEngine.list()).find(e=>e.id==='v8-wasm')?.available,true);
assert.throws(()=>borzuxEngine.start('missing',{}),/Unknown engine/);
function startEngine(memoryMiB,cpus,online,diskGiB,height,columns=0,rows=20){
 return borzuxEngine.start('v8-wasm',{directory:dir,memoryMiB,cpus,online,diskGiB,height,columns,rows});
}
async function boot(cpus,online,gb,previous,apt=false){
 const tall=gb===8;
 const session=startEngine(apt?1024:cpus===1?384:512,cpus,online,gb,tall?1067:800);
 assert.equal(session.engine,'v8-wasm');
 assert.throws(()=>startEngine(512,1,false,gb,800),/already active/);
 let screen='';
 async function until(tag,seconds=50){
  const limit=Date.now()+seconds*1000;
  while(Date.now()<limit){
   const part=session.read();if(part)screen=part;
   if(tag instanceof RegExp ? tag.test(screen) : tag ? screen.includes(tag) : bx.ended)return;
   if(bx.ended)break;
   await wait(35);
  }
  console.error(screen.slice(-3300));throw Error('Missing guest result '+tag);
 }
 const send=s=>session.send(s+'\r');
 await until('borzux% ');
 send("echo private_'fixture_729'");
 await until('\nprivate_fixture_729\n');
 assert.doesNotMatch(bx.diagnostics(),/private_|fixture_729|borzux%|\/home\//);
 assert.match(session.diagnostics(),/Session ready=true/);
 const perf=bx.performanceStats();
 assert.equal(perf.requestedCpus,cpus);
 assert.ok(perf.jitPerCpu.length>=1);
 assert.ok(Number.isFinite(perf.jit.compileMs));
 assert.ok(perf.baseIO.read.ops>0);
 assert.ok(perf.baseIO.read.bytes>0);
 assert.match(session.diagnostics(),/Performance \{/);
 assert.equal(session.status().ready,true);
 assert.equal(bx.devices().display,false);
 assert.equal(bx.devices().gpu,false);
 send("test ! -e /dev/fb0 && test ! -e /dev/dri/card0 && echo HEADLESS_'OK'");
 await until('\nHEADLESS_OK\n');
 send('uname -sr; uname -m; id -u; cat /etc/debian_version');
 await until('\n13.7\n');
 assert.match(screen,/Linux 7\.3\.8\+\n(?:aarch64\n1000\n13\.7)/);
 assert.doesNotMatch(screen,/borzux% uuname/);
 send("grep '^/dev/wdb /data ext4 rw' /proc/mounts");
 await until('\n/dev/wdb /data ext4 rw');
 send('for i in {1..25}; do [ $(nproc) = '+cpus+' ] && break; sleep 1; done');
 send("printf 'CPUS_%s\\n' $(nproc); cat /sys/devices/system/cpu/online");
 await until('\nCPUS_'+cpus+'\n'+(cpus===1?'0':'0-'+(cpus-1))+'\n');
 if(online){
  send("grep -q eth0 /proc/net/route && getent hosts borzux && echo NET_'OK'");
  await until('\nNET_OK\n');
 }else{
  send("test ! -e /sys/class/net/eth0 && echo OFF_'OK'");
  await until('\nOFF_OK\n');
 }
 if(!previous)send('echo borzux-test > ~/persist-test');
 send("grep -qx borzux-test ~/persist-test && echo DISK_'OK'");
 await until('\nDISK_OK\n');
 console.log('PASS guest online CPUs='+cpus+' network='+online+' disk='+gb+' GiB');
 if(gb===4){
  if(!previous){
   send("sudo -n /usr/sbin/adduser --disabled-password --gecos '' bxguest && echo ADDED_'OK'");
   await until('\nADDED_OK\n');
  }
  send("borzux-users --list | grep '^bxguest ' && test -d /home/bxguest && sudo -n -iu bxguest id -un");
  // sudo can flush queued input when restoring its tty after the child exits.
  await until(/\nbxguest\nborzux% $/);
  console.log('PASS secondary user shell');
 }
 if(apt){
  send("echo 'deb https://deb.debian.org/debian trixie main' > /tmp/ci.list");
  send("a() { sudo -n apt-get -o Dir::Etc::sourcelist=/tmp/ci.list -o Dir::Etc::sourceparts=- -o Acquire::Retries=2 -o Acquire::Languages=none -o Acquire::ForceIPv4=true -o Acquire::https::Timeout=25 \"$@\"; }");
  const packages='hello nano vim';
  send("a update && a install -y --no-install-recommends "+packages+" && hello && echo APT_'PASS' || echo APT_'FAIL'");
  await until(/\nAPT_(PASS|FAIL)\n/,2100);
  console.log(screen.slice(-1600));
  assert.ok(screen.includes('\nAPT_PASS\n'));
  console.log('PASS signed APT update, install and execution via direct backend');
  await until(/APT_PASS\nborzux% $/);
 }
 session.sync();await until('Disk sync acknowledged');
 send('sync && sudo -n /usr/local/sbin/poweroff');await until(null);
 assert.match(bx.diagnostics(),/sync=acknowledged/);
 assert.match(bx.diagnostics(),/clean=true/);
 console.log('PASS structured diagnostics, console exclusion, sync and shutdown');
 assert.ok(bx.clean&&!bx.failed,screen.slice(-850));
 assert.deepEqual(session.status(),{ready:true,ended:true,clean:true,failed:false});
 console.log('PASS HyperEngine real guest lifecycle and concurrent-start refusal');
 assert.equal(statSync(image).size,gb*2**30);
}
try{
 const assets=process.argv[3];
 for(const f of ['kernel.wasm','smp.wasm','cpu.cjs','debian.erofs','shell.bin'])copyFileSync(join(assets,f),join(dir,f));
 await boot(1,false,4,false);
 await boot(2,true,4,true,process.env.TEST_APT==='1');
 if(process.env.TEST_SEEDS==='1'){
  for(const gb of [8,16]){
   rmSync(image);
   copyFileSync(join(assets,'data'+gb+'.bin'),join(dir,'data'+gb+'.bin'));
   await boot(gb===8?4:2,false,gb,false);
  }
 }
 if(process.env.TEST_HIGH_CPU==='1')for(const n of [4,6,8])await boot(n,true,4,true);
 if(process.env.TEST_APT==='1'){
  rmSync(image);
  for(let turn=0;turn<2;turn++){
   const session=startEngine(512,2,true,4,1067,48,18);
   assert.equal(session.engine,'v8-wasm');
   let output='';
   const waitFor=async(done,iterations=6000)=>{
    for(let i=0;i<iterations;i++){
     output=(output+bx.drain()).slice(-8000);
     if(done())return;
     if(bx.ended)break;
     await wait(50);
    }
    throw Error('Interactive terminal timeout '+JSON.stringify(output.slice(-800)));
   };
   await waitFor(()=>bx.idle);
   bx.send("whence -w omz; stty size; print -r -- SHELL_'PASS'\r");
   await waitFor(()=>output.includes('omz: function')&&output.includes('18 48')&&output.includes('\r\nSHELL_PASS')&&bx.idle);
    const marker=async(name,command,iterations=6000)=>{
     const success=name+'_PASS',failure=name+'_FAIL';
     bx.send(command+" && echo "+name+"_'PASS' || echo "+name+"_'FAIL'\r");
     await waitFor(()=> (output.includes('\r\n'+success+'\r\n')||output.includes('\r\n'+failure+'\r\n'))&&bx.idle,iterations);
     assert.ok(output.includes('\r\n'+success+'\r\n'),name+' failed: '+output.slice(-3000));
    };
    if(turn===0){
     await marker('FRESH',"! dpkg-query -W -f='\${Status}' nano 2>/dev/null | grep -qx 'install ok installed'");
     await marker('PACKAGE',"sudo -n apt-get update && sudo -n env DEBIAN_FRONTEND=noninteractive apt-get -y --no-install-recommends install nano",42000);
    }
    await marker('AUDIT',"test -z \"$(dpkg --audit)\" && sudo -n apt-get check && dpkg-query -W -f='\${Status}' nano | grep -qx 'install ok installed' && nano --version >/dev/null");
    if(turn===0)await marker('REJECT',"! sudo -n apt-get -s install borzux-ci-nonexistent-package-729 >/dev/null 2>&1");
    console.log('PASS headless signed APT, Nano execution, package audit and persistence (boot '+(turn+1)+')');
   bx.send('echo xy');await wait(300);bx.send('\x1b[D0\r');
   await waitFor(()=>output.includes('\r\nx0y')&&bx.idle);
   bx.send('sync && sudo -n /usr/local/sbin/poweroff\r');await waitFor(()=>bx.ended);
   assert.ok(bx.clean);
   console.log('PASS interactive Zsh, Oh My Zsh, terminal size and inline editing, boot '+(turn+1));
  }
 }
 writeFileSync(image,'invalid fixture');
 assert.throws(()=>startEngine(512,1,false,4,800),/Invalid data/);
 assert.equal(readFileSync(image,'utf8'),'invalid fixture');
 console.log('PASS EXT4 persistence, sync, shutdown, damaged disk refusal and console');
}finally{rmSync(dir,{recursive:true,force:true})}
