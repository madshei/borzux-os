import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
import {mkdtempSync,copyFileSync,rmSync,statSync,writeFileSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {setTimeout as wait} from 'node:timers/promises';
import assert from 'node:assert/strict';
import {checkWindows} from './check-windows.mjs';
import {lineDisplay} from './console.mjs';

const headless=process.env.BORZUX_HEADLESS==='1';
const legacyTransactions=!headless||process.env.BORZUX_LEGACY_TRANSACTIONS==='1';
const term=lineDisplay();
term.feed('%       \r\x1b[');term.feed('Kborzux% u\bu');term.feed('name\r\n');
assert.equal(term.drain(),'borzux% uname\n');
term.feed('abc\rXY\x1b[K');assert.equal(term.drain(),'borzux% uname\nXY');
await import(pathToFileURL(resolve(process.argv[2])));
const dir=mkdtempSync(join(tmpdir(),'bx-ci-'));
const image=join(dir,'data.ext4');
assert.equal(borzuxEngine.version,1);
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
 assert.equal(session.status().ready,true);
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
 if(tall&&!headless){
  send('sudo -n cat /dev/wdc | /usr/bin/perl - 1067');
  await until(/Borzux desktop page 0\n$/);
  assert.equal(Buffer.from(bx.frame(),'base64').length,480*1067*4);
  bx.tap(144,991);await until(/Borzux desktop page 1\n$/);
  bx.tap(284,401);await until(/Borzux desktop page 4\n$/);
  bx.tap(432,991);await until(/Desktop closed\nborzux% $/);
  console.log('PASS 480x1067 portrait dock and app coordinates');
 }
 if(gb===4){
  if(!previous){
   send("sudo -n /usr/sbin/adduser --disabled-password --gecos '' bxguest && echo ADDED_'OK'");
   await until('\nADDED_OK\n');
  }
  send("borzux-users --list | grep '^bxguest ' && test -d /home/bxguest && sudo -n -iu bxguest id -un");
  // sudo can flush queued input when restoring its tty after the child exits.
  await until(/\nbxguest\nborzux% $/);
  if(!headless){
  send("sudo -n cat /dev/wdc | /usr/bin/perl");
  await until('Borzux desktop page 0');
  assert.match(bx.diagnostics(),/fb0 480x800/);
  let frame=bx.frame();
  assert.equal(Buffer.from(frame,'base64').length,480*800*4);
  assert.equal(bx.frame(),'');
  for(const [x,y,page] of [[144,720,1],[84,264,4],[240,720,2],[336,720,3]]){
   bx.tap(x,y);
   await until('Borzux desktop page '+page);
   const next=bx.frame();assert.ok(next.length>100&&next!==frame);frame=next;
  }
  bx.tap(432,720);await until(/Desktop closed\nborzux% $/);
  for(let retry=0;retry<100&&bx.frame()!=='-';retry++)await wait(20);
  assert.equal(bx.frame(),'-');
  assert.match(bx.diagnostics(),/fb0 detached/);
  assert.match(bx.diagnostics(),/taps accepted=5\/5/);
  console.log('PASS desktop pixels, tablet, drawer, details, files, users, exit and secondary shell');
  }
  console.log('PASS secondary user shell');
 }
 if(online && gb===4&&!headless){
  send('sudo -n cat /dev/wdc | /usr/bin/perl - 800');
  await until(/Borzux desktop page 0\n$/);
  bx.tap(210,560);
  await until(/y\/yes or n\/no\] $/);
  send('maybe');
  await until(/Try again\.\nUpdate APT and install\? \[y\/yes or n\/no\] $/);
  send('n');
  await until(/Installation cancelled\.\nDesktop closed\nborzux% $/);
  send('sudo -n cat /dev/wdc | /usr/bin/perl - 800');
  await until(/Borzux desktop page 0\n$/);
  bx.tap(210,560);
  await until(/y\/yes or n\/no\] $/);
  send(' NO ');
  await until(/NO\nInstallation cancelled\.\nDesktop closed\nborzux% $/);
  console.log('PASS installer retry, repeated tap and first-answer cancellation');
 }
 if(apt){
  send("echo 'deb https://deb.debian.org/debian trixie main' > /tmp/ci.list");
  send("a() { sudo -n apt-get -o Dir::Etc::sourcelist=/tmp/ci.list -o Dir::Etc::sourceparts=- -o Acquire::Retries=2 -o Acquire::Languages=none -o Acquire::ForceIPv4=true -o Acquire::https::Timeout=25 \"$@\"; }");
  const packages=headless?'hello nano vim':'hello xvfb xauth xdotool x11-apps xfonts-base xterm mousepad nano vim wmctrl openbox python3-gi dbus-daemon x11-utils';
  send("a update && a install -y --no-install-recommends "+packages+" && hello && echo APT_'PASS' || echo APT_'FAIL'");
  await until(/\nAPT_(PASS|FAIL)\n/,2100);
  console.log(screen.slice(-1600));
  assert.ok(screen.includes('\nAPT_PASS\n'));
  console.log('PASS signed APT update, install and execution via direct backend');
  await until(/APT_PASS\nborzux% $/);
  if(!headless){
  send("sudo -n cat /dev/wdc | /usr/bin/perl");
  await until(/Borzux desktop page 0\n$/);
  bx.tap(210,560);
  await until(/X11 first frame|X11 closed status=/,100);
  if(!screen.includes('X11 first frame'))throw Error(screen.slice(-1300));
  await wait(1800);
  let frame=Buffer.from(bx.frame(),'base64');
  assert.equal(frame.length,480*800*4);
  const top=f=>f.subarray(0,480*150*4);
  if(process.env.RUNNER_TEMP)writeFileSync(join(process.env.RUNNER_TEMP,'x-before.rgba'),frame);
  let changed=false;
  for(const x of [235,332,145,425]){
   bx.tap(x,560);
   await wait(1700);
   const next=bx.frame();
   if(next.length>100 && !top(frame).equals(top(Buffer.from(next,'base64')))){
    changed=true;
    if(process.env.RUNNER_TEMP)writeFileSync(join(process.env.RUNNER_TEMP,'x-after.rgba'),Buffer.from(next,'base64'));
    break;
   }
  }
  await until('X11 pointer delivered');
  assert.ok(changed,'X11 calculator readout did not change');
  bx.tap(396,759);
  await until('X11 closed status=0');
  await until(/X11 closed status=0\nBorzux desktop page 0\n$/);
  bx.tap(432,720);
  await until(/Desktop closed\nborzux% $/);
  console.log('PASS X11 xcalc guest launch, readout change after tap, return to shell');
  async function type(text){
   for(let i=0;i<text.length;i+=6){
    assert.ok(bx.keys(text.slice(i,i+6)));
    await wait(550);
   }
  }
  for(const [app,x,y] of [['xterm',84,394],['mousepad',292,264]]){
   send("sudo -n cat /dev/wdc | /usr/bin/perl - 800");
   await until(/Borzux desktop page 0\n$/);
   bx.tap(144,721);await until(/Borzux desktop page 1\n$/);
   bx.tap(x,y);await until(/Borzux desktop page 4\n$/);
   bx.tap(200,561);
   await until(new RegExp('X11 input ready '+app+'|X11 closed status=[1-9]'),100);
   if(!bx.keyboard)throw Error(screen.slice(-1500));
   await wait(1800);
   const before=bx.frame();
   assert.ok(before.length>100);
   await type(app==='xterm'?'echo ok > /tmp/bxkeys\n':'a');
   await wait(1200);
   const typed=bx.frame();
   assert.ok(typed.length>100 && typed!==before,'X11 input failed '+app);
   if(process.env.RUNNER_TEMP)writeFileSync(join(process.env.RUNNER_TEMP,'x-'+app+'.rgba'),Buffer.from(typed,'base64'));
   if(app==='xterm')await type('exit\n');
   else {await type('\x1a');await wait(700);bx.tap(396,759)}
   await until(/X11 closed status=0\nBorzux desktop page 1\n$/,55);
   bx.tap(432,720);await until(/Desktop closed\nborzux% $/);
   if(app==='xterm'){
    send("grep -qx ok /tmp/bxkeys && echo KEY_'PASS'");
    await until(/KEY_PASS\nborzux% $/);
   }
   console.log('PASS X11 focus, keyboard and exit '+app);
  }
  for(const [app,x] of [['nano',84],['vim',188]]){
   send('sudo -n cat /dev/wdc | /usr/bin/perl - 800');
   await until(/Borzux desktop page 0\n$/);
   bx.tap(144,721);await until(/Borzux desktop page 1\n$/);
   bx.tap(x,264);await until(/Borzux desktop page 4\n$/);
   bx.tap(200,561);
   await until('X11 input ready '+app,100);
   await wait(2400);
   assert.ok(bx.keyboard && bx.frame().length>100);
   await type(app==='nano'?'\x18':'\x1b:q\n');
   await until(/X11 closed status=0\nBorzux desktop page 1\n$/,55);
   bx.tap(432,720);await until(/Desktop closed\nborzux% $/);
   console.log('PASS editor launch and exit via XTerm '+app);
  }
  send("mkdir -p ~/000-bx && echo sample > ~/000-bx/demo.txt && echo FILE_'OK'");
  await until(/FILE_OK\nborzux% $/);
  send('sudo -n cat /dev/wdc | /usr/bin/perl - 800');
  await until(/Borzux desktop page 0\n$/);
  bx.tap(240,721);await until(/Borzux desktop page 2\n$/);
  bx.tap(120,292);await until(/page 2\nBorzux desktop page 2\n$/);
  bx.tap(120,292);await until(/X11 input ready mousepad\nX11 first frame\n$/,100);
  await wait(1700);
  bx.tap(396,759);
  await until(/X11 closed status=0\nBorzux desktop page 2\n$/,55);
  bx.tap(432,720);await until(/Desktop closed\nborzux% $/);
  console.log('PASS Home folder navigation and Mousepad file launch');
  }
 }
 session.sync();await until('Disk sync acknowledged');
 send('sync && sudo -n poweroff');await until(null);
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
 for(const f of ['kernel.wasm','smp.wasm','cpu.cjs','debian.erofs','desktop.bin'])copyFileSync(join(assets,f),join(dir,f));
 await boot(1,false,4,false);
 await boot(2,true,4,true,process.env.TEST_APT==='1');
 if(process.env.TEST_APT==='1'&&!headless)await checkWindows(dir);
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
   if(!legacyTransactions){
    // Headless uses the real distro package manager via its interactive TTY.
    // The known-broken desktop transaction protocol remains independently testable.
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
   }else{
   const results=new Map();
   async function reply(op){
    for(let i=0;i<(op==="install"?42000:6000);i++){
     const event=bx.taskReply();
     if(event){const e=JSON.parse(event);results.set(e.op,e.data);}
     if(results.has(op)){const data=results.get(op);results.delete(op);return data;}
     assert.ok(!bx.ended);await wait(50);
    }
    throw Error("Desktop worker timeout: "+op);
   }
   async function launcher(op,arg='',page=0){
    assert.ok(bx.task(op,arg,page));return reply(op);
   }
   const apps=await launcher('apps');assert.equal(apps.installed.length,readFileSync(new URL("./apps.tsv",import.meta.url),"utf8").trimEnd().split("\n").length);
   const files=await launcher('files');assert.ok(files.items.some(([name])=>Buffer.from(name,'hex').toString()==='README'));
   assert.ok((await launcher('files','2e2e')).error);
   if(turn===0){
    assert.ok(bx.task('plan','0'));
    bx.send("echo TTY_'DURING_APT'\r");
    await waitFor(()=>output.includes('\r\nTTY_DURING_APT')&&bx.idle);
    assert.ok((await launcher('files')).items);
    assert.ok((await reply('plan')).plan);
    console.log('Nano before transaction:',JSON.stringify({installed:apps.installed[0],state:apps.states?.[0]}));
    const nano=await launcher('install','0');
    if(!nano.done){
     const progress=await launcher('progress');
     const latest=progress.history?.[0];
     const inventory=await launcher('apps');
     // Never turn this diagnostic into a success fallback.
     console.error('Nano transaction evidence:',JSON.stringify({reply:nano,progress,latest,installed:inventory.installed?.[0],state:inventory.states?.[0]}));
    }
    assert.ok(nano.done,JSON.stringify(nano));
    assert.ok(nano.id,'Missing Nano transaction id');
    const nanoTx=(await launcher('progress')).history.find(item=>item.id===nano.id);
    assert.equal(nanoTx?.phase,'Completed','Nano transaction not persisted');
    if(!headless){
    const term=await launcher('install','3');
    assert.ok(term.done,term.error);
    const tx=(await launcher('progress')).history.find(item=>item.id===term.id);
    assert.equal(tx.phase,'Completed');
    bx.send("test -z \"$(dpkg --audit)\" && sudo -n apt-get check && dpkg-query -W -f='\${Status}' terminator | grep -qx 'install ok installed' && echo CONFIG_'PASS'\r");
    await waitFor(()=>output.includes('\r\nCONFIG_PASS')&&bx.idle);
    }else{
     bx.send("test -z \"$(dpkg --audit)\" && sudo -n apt-get check && dpkg-query -W -f='\${Status}' nano | grep -qx 'install ok installed' && echo CONFIG_'PASS'\r");
     await waitFor(()=>output.includes('\r\nCONFIG_PASS')&&bx.idle);
    }
   }
   assert.equal((await launcher('apps')).installed[0],1);
   console.log('PASS native launcher Home, live inventory and direct Nano install');
   }
   bx.send('echo xy');await wait(300);bx.send('\x1b[D0\r');
   await waitFor(()=>output.includes('\r\nx0y')&&bx.idle);
   bx.send('sync && sudo -n poweroff\r');await waitFor(()=>bx.ended);
   assert.ok(bx.clean);
   console.log('PASS interactive Zsh, Oh My Zsh, terminal size and inline editing, boot '+(turn+1));
  }
 }
 writeFileSync(image,'invalid fixture');
 assert.throws(()=>startEngine(512,1,false,4,800),/Invalid data/);
 assert.equal(readFileSync(image,'utf8'),'invalid fixture');
 console.log('PASS EXT4 persistence, sync, shutdown, damaged disk refusal and console');
}finally{rmSync(dir,{recursive:true,force:true})}
