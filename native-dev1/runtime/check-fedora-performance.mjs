import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
import {mkdtempSync,copyFileSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {setTimeout as wait} from 'node:timers/promises';
import assert from 'node:assert/strict';
await import(pathToFileURL(resolve(process.argv[2])));
console.log('JIT_EXPERIMENT '+JSON.stringify({chain:process.env.KW_JIT_CHAIN??'default',v2:process.env.KW_JIT_V2??'default',tail:process.env.KW_JIT_TAIL??'default',node:process.version,v8:process.versions.v8,arch:process.arch,tailValidated:WebAssembly.validate(new Uint8Array([0,97,115,109,1,0,0,0,1,4,1,96,0,0,3,2,1,0,10,6,1,4,0,18,0,11]))}));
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
 const before=bx.performanceStats();
 const start=performance.now();
 // Separate command echo from the result marker and time the entire operation.
 session.send("("+command+") && printf '\\nBX_"+label+"_%s\\n' PASS || printf '\\nBX_"+label+"_%s\\n' FAIL\r");
 await until(()=>new RegExp('\\nBX_'+label+'_(PASS|FAIL)\\r?\\n').test(output)&&bx.idle);
 console.log(label+' elapsed_ms='+Math.round(performance.now()-start)+'\n'+output.slice(-5000)+'\n'+bx.diagnostics());
 const after=bx.performanceStats();
 assert.ok(after.wallMs>=before.wallMs);
 for(const key of ['compiled','failed','refused','compileMs'])assert.ok(Number.isFinite(after.jit[key])&&after.jit[key]>=before.jit[key],key);
 console.log('PERF_STAGE '+JSON.stringify({label,before,after}));
 if(label.startsWith('XML_DOM')||label.startsWith('XML_STREAM')){
  assert.equal(after.jit.failed,before.jit.failed,'JIT failure in '+label);
  assert.equal(after.jit.refused,before.jit.refused,'JIT refusal in '+label);
 }
 assert.match(output,new RegExp('\\nBX_'+label+'_PASS\\r?\\n'));
}
async function boot(cpus,online,jitCost=0,instructionProfile=false){
 output='';
 session=borzuxEngine.start('v8-wasm',{directory:dir,distro:'fedora',memoryMiB:2048,cpus,online,diskGiB:4,columns:80,rows:24,jitCost,instructionProfile});
 await until(()=>bx.ready&&bx.idle,120);
 // The first prompt can precede secondary CPU bring-up (see check.mjs).
 // Preserve strict topology checks; allow at most 25 seconds for convergence.
 const topology=cpus===1?'0':'0-'+(cpus-1);
 await run('CPU'+cpus,'for i in $(seq 1 25); do [ "$(nproc)" = '+cpus+' ] && [ "$(cat /sys/devices/system/cpu/online)" = '+topology+' ] && break; sleep 1; done; nproc; cat /sys/devices/system/cpu/online; test "$(nproc)" = '+cpus+' && test "$(cat /sys/devices/system/cpu/online)" = '+topology);
}
async function halt(){
 assert.equal(bx.requestPoweroff(),true);
 await until(()=>bx.ended,120);
 assert.ok(bx.clean&&!bx.failed);
 session=undefined;
}
try{
 for(const f of ['kernel.wasm','smp.wasm','cpu.cjs','fedora.erofs'])copyFileSync(join(process.argv[3],f),join(dir,f));
 for(const profile of [true,false]){
 await boot(1,false,0,profile);
 // Fixed synthetic RPM-style XML, generated offline using bash builtins.
 // Python and xmllint are not assumed to be installed in the minimal guest.
 await run('XML_FIXTURE', "set -e; f=/tmp/bx-primary.xml; { printf '%s\\n' '<metadata xmlns=\"http://linux.duke.edu/metadata/common\" xmlns:rpm=\"http://linux.duke.edu/metadata/rpm\" packages=\"12000\">'; for ((i=1;i<=12000;i++)); do printf '<package type=\"rpm\"><name>bx-%05d</name><arch>aarch64</arch><version epoch=\"0\" ver=\"1.2.3\" rel=\"1\"/><checksum type=\"sha256\" pkgid=\"YES\">%064d</checksum><summary>Fixed benchmark package</summary><description>Deterministic XML &amp; metadata</description><packager>Borzux</packager><url>https://example.invalid/</url><time file=\"1\" build=\"1\"/><size package=\"100\" installed=\"200\" archive=\"300\"/><location href=\"pkg/%05d.rpm\"/><format><rpm:license>MIT</rpm:license><rpm:provides><rpm:entry name=\"bx-%05d\"/></rpm:provides></format></package>\\n' \"$i\" \"$i\" \"$i\" \"$i\"; done; printf '%s\\n' '</metadata>'; } > \"$f\"; sha256sum \"$f\"; wc -c \"$f\"; test -s \"$f\"");
 // Fedora provides libxml2 through DNF. Use its Python bindings or xmllint
 // only when already present; otherwise the isolated native harness is needed.
 await run('XML_BINARY_ID','sha256sum /usr/bin/xmllint /usr/lib64/libxml2.so.16.1.4 /usr/lib64/libc.so.6');
 await run('XML_TOOLS', 'command -v xmllint || true; command -v python3 || true; rpm -q libxml2 libsolv libsolvext || true; ls -l /usr/lib64/libxml2.so*');
 await run('XML_IDENTITY', "test $(wc -c </tmp/bx-primary.xml) = 7188133 && printf '%s\\n' 'a2044eee1217e631211b2f942ca48831f32da69c285b8810b6490e4d5e7d5e45  /tmp/bx-primary.xml' | sha256sum -c - && command -v xmllint && xmllint --version");
 assert.equal(bx.performanceStats().guestProfile.status,profile?'active':'off');
 for(const [label,args] of [['XML_DOM_COLD','--noout'],['XML_STREAM','--stream --noout'],['XML_DOM_WARM','--noout']]){
  await run(label+(profile?'_ON':'_OFF'),'time xmllint '+args+' /tmp/bx-primary.xml');
 }
 await halt();
 }
 if(process.env.BX_XML_ONLY==='1'){console.log('PASS isolated XML benchmark');}else{
 await boot(1,true);
 await run('MAKECACHE','sudo -n dnf --repo=fedora makecache');
 await run('METADATA_ID','sudo -n find /var/cache/libdnf5 -type f -name repomd.xml -exec sha256sum {} +');
 await run('UP_QUERY','set -o pipefail; sudo -n dnf -C --repo=fedora repoquery nano | grep nano');
 await run('INSTALL','sudo -n dnf -y --setopt=install_weak_deps=False install nano && nano --version && rpm -q nano');
 await halt();
 await boot(2,false);
 await run('SMP_QUERY','set -o pipefail; sudo -n dnf -C --repo=fedora repoquery nano | grep nano');
 await run('PERSIST','nano --version && rpm -q nano');
 await halt();
 await boot(1,false);
 await run('UP_WARM_QUERY','set -o pipefail; sudo -n dnf -C --repo=fedora repoquery nano | grep nano');
 await halt();
 // Identical persistent metadata; each policy gets a fresh UP boot and two queries.
 for(const policy of [0,1,2]){
  await boot(1,false,policy,true);
  assert.equal(bx.performanceStats().jitCostPolicy,policy===0?'auto':String(policy));
  await run('AB_META_'+policy,'sudo -n find /var/cache/libdnf5 -type f -name repomd.xml -exec sha256sum {} +');
  await run('AB_COLD_'+policy,'set -o pipefail; sudo -n dnf -C --repo=fedora repoquery nano | grep nano');
  await run('AB_WARM_'+policy,'set -o pipefail; sudo -n dnf -C --repo=fedora repoquery nano | grep nano');
  const profile=bx.performanceStats().guestProfile;
  assert.ok(['active','unavailable'].includes(profile.status));
  console.log('GUEST_PROFILE '+JSON.stringify(profile));
  await halt();
 }
 assert.equal(process.env.KW_JIT_COST,undefined);
 console.log('PASS Fedora persistent online/offline UP/SMP DNF5 workload');
 }
}finally{
 if(session&&!bx.ended){bx.stop();for(let i=0;i<100&&!bx.ended;i++)await wait(50);}
 rmSync(dir,{recursive:true,force:true});
}
