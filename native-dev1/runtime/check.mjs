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
async function boot(round){
 bootBorzux(dir,round===1?512:384);
 let screen='',sent=false,synced=false,shutdown=false;
 for(let i=0;i<2400;i++){
  const chunk=bx.drain();if(chunk)screen=chunk;
  if(!sent && screen.includes('borzux% ')){
   sent=true;
   bx.send('uname -sr; uname -m; id -u; cat /etc/debian_version\r');
   bx.send("grep '^/dev/wdb /data ext4 rw' /proc/mounts\r");
   if(round===1)bx.send('echo borzux-test > ~/persist-test\r');
   bx.send("grep -qx borzux-test ~/persist-test && printf 'DISK_%s\\n' OK\r");
  }
  if(!synced&&screen.includes('\nDISK_OK\n')){synced=true;bx.sync()}
  if(!shutdown&&screen.includes('Disk sync acknowledged')){
   shutdown=true;bx.send('sync && sudo -n poweroff\r');
  }
  if(bx.ended)break;
  await wait(25);
 }
 console.log(screen.slice(-1300));
 assert.ok(shutdown&&bx.ended&&bx.clean&&!bx.failed);
 assert.match(screen,/Linux 7\.3\.8\+\naarch64\n1000\n13\.7/);
 assert.match(screen,/\/dev\/wdb \/data ext4 rw/);
 assert.doesNotMatch(screen,/borzux% uuname/);
 assert.equal(statSync(image).size,4*1024**3);
 console.log('PASS cold boot '+round);
}
try{
 for(const f of ['kernel.wasm','debian.erofs'])copyFileSync(join(process.argv[3],f),join(dir,f));
 await boot(1);await boot(2);
 writeFileSync(image,'invalid fixture');
 assert.throws(()=>bootBorzux(dir),/Short disk|Invalid data/);
 assert.equal(readFileSync(image,'utf8'),'invalid fixture');
 console.log('PASS persistent user file, sync, shutdown, invalid disk and console editing');
}finally{rmSync(dir,{recursive:true,force:true})}
