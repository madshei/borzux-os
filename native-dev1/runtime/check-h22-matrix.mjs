import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
import {mkdtempSync,copyFileSync,rmSync,readFileSync,writeFileSync,existsSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {setTimeout as wait} from 'node:timers/promises';
import assert from 'node:assert/strict';
await import(pathToFileURL(resolve(process.argv[2])));
const distro=process.argv[4];
const installers={
 alpine:'sudo -n apk update && sudo -n apk add nano',
 debian:'sudo -n apt-get update && sudo -n env DEBIAN_FRONTEND=noninteractive apt-get -y --no-install-recommends install nano',
 ubuntu:'sudo -n apt-get update && sudo -n env DEBIAN_FRONTEND=noninteractive apt-get -y --no-install-recommends install nano',
 kali:'sudo -n apt-get update && sudo -n env DEBIAN_FRONTEND=noninteractive apt-get -y --no-install-recommends install nano',
 archlinux:'sudo -n pacman -Syu --noconfirm --needed nano',
 fedora:'sudo -n dnf -y --setopt=install_weak_deps=False install nano',
 void:'sudo -n xbps-install -Suy && sudo -n xbps-install -y nano'
};
assert.ok(Object.hasOwn(installers,distro));
const dir=mkdtempSync(join(tmpdir(),'bx-matrix-'+distro+'-'));
const own=distro==='debian'?'data.ext4':'data-'+distro+'.ext4';
const other=distro==='debian'?'data-alpine.ext4':'data.ext4';
let session,output='';
async function until(fn,seconds=120){
 const end=Date.now()+seconds*1000;
 while(Date.now()<end){
  const chunk=session.read();if(chunk)output=(output+chunk).slice(-32000);
  if(fn())return;
  if(bx.ended)break;
  await wait(50);
 }
 throw Error(distro+' timeout: '+output.slice(-5000)+' '+bx.diagnostics());
}
async function run(label,cmd,seconds=120){
 output='';
 session.send('('+cmd+") && printf '\\nBX_"+label+"_%s\\n' PASS || printf '\\nBX_"+label+"_%s\\n' FAIL\r");
 const re=new RegExp('\\nBX_'+label+'_(PASS|FAIL)\\r?\\n');
 await until(()=>re.test(output)&&bx.idle,seconds);
 assert.match(output,new RegExp('\\nBX_'+label+'_PASS\\r?\\n'),distro+' '+label+' '+output.slice(-5000));
 console.log('PASS MATRIX '+distro+' '+label);
}
try{
 for(const f of ['kernel.wasm','smp.wasm','cpu.cjs',distro+'.erofs',...(distro==='debian'?['shell.bin']:[])])copyFileSync(join(process.argv[3],f),join(dir,f));
 writeFileSync(join(dir,other),'isolation sentinel');
 for(const [cpus,online] of [[1,true],[2,false],[2,true],[1,false]]){
  const suffix=cpus+'_'+(online?'ONLINE':'OFFLINE');
  output='';
  session=borzuxEngine.start('v8-wasm',{directory:dir,distro,cpus,online,memoryMiB:2048,diskGiB:4,columns:80,rows:24});
  await until(()=>bx.ready&&bx.idle);
  await run('CPU_'+suffix,'for i in $(seq 1 25); do [ "$(nproc)" = '+cpus+' ] && break; sleep 1; done; test "$(nproc)" = '+cpus+' && test "$(cat /sys/devices/system/cpu/online)" = '+(cpus===1?'0':'0-1'));
  await run('IDENTITY_'+suffix,'test "$(cat /usr/lib/kw-distro)" = '+distro+' && test "$(uname -m)" = aarch64 && test "$(id -u)" = 1000 && test ! -e /dev/fb0 && test ! -e /dev/dri/card0');
  await run('NETWORK_'+suffix,online?'test -e /sys/class/net/eth0 && grep -q eth0 /proc/net/route':'test ! -e /sys/class/net/eth0');
  if(cpus===1&&online){
   await run('INSTALL',installers[distro]+' && nano --version',1200);
   await run('ACCOUNT_CREATE',"if command -v useradd >/dev/null 2>&1 || sudo -n sh -c 'command -v useradd >/dev/null'; then sudo -n useradd -m -s /bin/sh bxmatrix; else sudo -n adduser -D -s /bin/sh bxmatrix; fi");
   await run('WRITE','umask 077; echo '+distro+' > ~/bx-matrix-private; sudo -n -u bxmatrix sh -c \'umask 077; echo persistent > "$HOME/bx-matrix-user"\'');
  }
  await run('ACCOUNT_'+suffix,'test "$(sudo -n -u bxmatrix id -un)" = bxmatrix && sudo -n -u bxmatrix test -f /home/bxmatrix/bx-matrix-user && sudo -n -u bxmatrix sh -c \'! sudo -n true 2>/dev/null\' && sudo -n -u bxmatrix sh -c \'! cat /home/borzux/bx-matrix-private 2>/dev/null\'');
  await run('PERSIST_'+suffix,'grep -qx '+distro+' ~/bx-matrix-private && nano --version && sudo -n -u bxmatrix grep -qx persistent /home/bxmatrix/bx-matrix-user');
  assert.equal(bx.requestPoweroff(),true);await until(()=>bx.ended);
  assert.ok(bx.clean&&!bx.failed);
  assert.ok(existsSync(join(dir,own)));
  assert.equal(readFileSync(join(dir,other),'utf8'),'isolation sentinel');
  console.log('PASS MATRIX '+distro+' SHUTDOWN_'+suffix);
  session=undefined;
 }
 console.log('PASS H2.2 MATRIX '+distro);
}finally{
 if(session&&!bx.ended){bx.stop();for(let i=0;i<100&&!bx.ended;i++)await wait(50);}
 rmSync(dir,{recursive:true,force:true});
}
