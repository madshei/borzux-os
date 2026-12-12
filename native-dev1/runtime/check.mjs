import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';
import assert from 'node:assert/strict';
await import(pathToFileURL(resolve(process.argv[2])));
globalThis.bootBorzux(resolve(process.argv[3]));
let all='',sent=false;
const timeout=setTimeout(()=>{console.error('No guest proof within 60 s');process.exit(1)},60000);
setInterval(()=>{
 const chunk=bx.drain();process.stdout.write(chunk);all+=chunk;
 if(!sent && all.includes('BX_READY\r\n')){
  assert.match(all,/Linux 7\.3\.8\+\r?\naarch64\r?\n1000\r?\n13\.7/);
  sent=true;bx.send("printf 'INPUT_%s\\n' VERIFIED\r");
 }
 if(sent && all.includes('INPUT_VERIFIED')){
  console.log('\nPASS: guest kernel, ARM64, UID, Debian and console input');
  clearTimeout(timeout);bx.stop();process.exit(0);
 }
 if(bx.ended)process.exit(1);
},50);
