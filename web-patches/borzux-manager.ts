// Borzux OS native bridge and Debian package manager (MIT).
import { KW } from "./kw.ts";
import { readPaths } from "./upload.ts";
import { startTransfer } from "./transfers.ts";
import guestDownloadScript from "./borzux-download.sh?raw";

type Bridge = { postMessage(s: string): void; onmessage: ((e: {data: string}) => void) | null };
const bridge = () => (window as unknown as {BorzuxNative?: Bridge}).BorzuxNative;
export const nativeFullscreen = () => !!(window as unknown as {borzuxNativeFullscreen?: boolean}).borzuxNativeFullscreen;
export function nativeAction(op: string): boolean {
 const b = bridge(); if (!b) return false; b.postMessage(JSON.stringify({op})); return true;
}
let transferring = false;
export const hasNativeBridge = () => !!bridge();
function askNative(b:Bridge, request: object, timeout=30000):Promise<string>{
 return new Promise((resolve,reject)=>{
  const timer=setTimeout(()=>{b.onmessage=null;reject(new Error("Android file transfer timed out"));},timeout);
  b.onmessage=e=>{clearTimeout(timer);b.onmessage=null;const data=String(e.data);if(data.startsWith("error:"))reject(new Error(data.slice(6)));else resolve(data);};
  try{b.postMessage(JSON.stringify(request));}catch(e){clearTimeout(timer);b.onmessage=null;reject(e);}
 });
}
export async function importNativeFile(imageOnly=false):Promise<File>{
 const b=bridge();if(!b)throw new Error("Android file bridge unavailable");
 if(transferring)throw new Error("Another file transfer is active");transferring=true;
 try{
  const meta=JSON.parse(await askNative(b,{op:"import-start",imageOnly},180000)) as {name:string;size:number};
  const parts:ArrayBuffer[]=[];let total=0;
  for(;;){const raw=await askNative(b,{op:"import-read"});if(raw==="eof")break;const decoded=atob(raw);if(!decoded.length||decoded.length>32768)throw new Error("Invalid file chunk");const bytes=new Uint8Array(decoded.length);for(let i=0;i<decoded.length;i++)bytes[i]=decoded.charCodeAt(i);total+=bytes.length;if(total>32*1024*1024)throw new Error("Import limit is 32 MiB per file");parts.push(bytes.buffer);}
  if(meta.size>=0&&meta.size!==total)throw new Error("Selected file changed size during transfer");
  return new File(parts,meta.name,{type:"application/octet-stream"});
 }catch(e){try{b.postMessage(JSON.stringify({op:"import-abort"}));}catch{}throw e;}finally{b.onmessage=null;transferring=false;}
}
export async function saveNative(blob: Blob, name: string): Promise<boolean> {
 const b = bridge(); if (!b) return false;
 if (transferring) throw new Error("Another file transfer is running");
 if (blob.size > 32 * 1024 * 1024) throw new Error("Android export is limited to 32 MiB in this alpha");
 transferring = true;
 const ask=async(request:object,timeout=30000)=>{if(await askNative(b,request,timeout)!=="ok")throw new Error("Invalid Android reply");};
 try {
  await ask({op:"export-start", name, size:blob.size}, 180000);
  for(let offset=0;offset<blob.size;offset+=32768){
   const bytes=new Uint8Array(await blob.slice(offset,offset+32768).arrayBuffer());
   let str=""; for(const byte of bytes) str+=String.fromCharCode(byte);
   await ask({op:"export-chunk",data:btoa(str)});
  }
  await ask({op:"export-end"}); return true;
 } catch(e) { try { b.postMessage(JSON.stringify({op:"export-abort"})); } catch {} throw e; }
 finally { b.onmessage=null; transferring=false; }
}

export function authorizeInstall(title:string,details:string):Promise<boolean>{
 if(document.getElementById("borzux-admin-authorization"))return Promise.resolve(false);
 return new Promise(resolve=>{const d=document.createElement("dialog");d.id="borzux-admin-authorization";d.className="borzux-personal-dialog";const heading=document.createElement("h2");heading.textContent="Administrator authorization";const body=document.createElement("p");body.textContent=title+" requires permission to change the Debian guest. Android root is not used.";const pre=document.createElement("pre");pre.style.cssText="white-space:pre-wrap;overflow-wrap:anywhere;max-height:36vh;overflow:auto";pre.textContent=details;const actions=document.createElement("div");actions.className="borzux-personal-actions";let allowed=false;for(const label of ["Cancel","Authorize & Continue"]){const b=document.createElement("button");b.type="button";b.textContent=label;b.onclick=()=>{allowed=label!=="Cancel";d.close();};actions.append(b);}d.append(heading,body,pre,actions);d.addEventListener("close",()=>{d.remove();resolve(allowed);},{once:true});document.body.append(d);d.showModal();});
}
export async function openAdminTerminal(args:string[],label="Package authorization"):Promise<void>{
 if(!KW.windows)throw new Error("Open Linux before installing packages");
 // The password is requested by sudo on a real guest PTY, never read by JS.
 await KW.windows.open({name:label,window:"new",file:"/bin/sh",args:["-c",'sudo apt-get -o Acquire::Retries=2 "$@"; s=$?; printf "\\nAPT exited %s. Return to the app catalog after success.\\n" "$s"; exec /usr/bin/zsh -l',"sh",...args]});
}
const packages = ["nano","htop","curl","git","python3","tmux","wget","vim","neovim","build-essential","openssh-client","zip","unzip","alsa-utils"];
const valid = (name:string) => /^[a-z0-9][a-z0-9+.-]{0,127}$/.test(name);
let busy=false;
const el = <K extends keyof HTMLElementTagNameMap>(tag:K,text?:string) => {const e=document.createElement(tag);if(text)e.textContent=text;return e;};
export function openPackageManager():void {
 if(document.getElementById("borzux-package-manager"))return;
 const dialog=el("dialog");dialog.id="borzux-package-manager";dialog.style.cssText="color:#eee9ff;background:#1a2030;border:1px solid #625184;border-radius:20px;padding:20px;width:min(92vw,650px);max-height:85dvh;overflow:auto;box-shadow:0 12px 50px #0009;font:14px/1.5 system-ui";
 const title=el("h2","Borzux Application Manager");dialog.append(title,el("p","Debian APT · install only when requested. Existing Dock apps retain their own installers and transfer progress."));
 const controls=el("div");controls.style.cssText="display:flex;flex-wrap:wrap;gap:8px;margin:12px 0";dialog.append(controls);
 const name=el("input");name.placeholder="Debian package name";name.setAttribute("aria-label","Package name");name.style.cssText="padding:8px;background:#080d18;color:white;border:1px solid #625184;border-radius:8px;max-width:100%";controls.append(name);
 const select=el("select");select.setAttribute("aria-label","Suggested packages");for(const pkg of packages){const o=el("option",pkg);o.value=pkg;select.append(o);}select.onchange=()=>name.value=select.value;name.value=packages[0]!;controls.append(select);
 const output=el("pre");output.style.cssText="white-space:pre-wrap;overflow-wrap:anywhere;max-height:40vh;overflow:auto;background:#080d18;padding:12px;border-radius:10px";
 const status=el("p","Ready");status.setAttribute("role","status");
 const btn=(label:string,action:()=>void)=>{const b=el("button",label);b.type="button";b.style.cssText="padding:9px 13px;border-radius:10px;background:#40365b;color:white;border:1px solid #7565a0";b.onclick=action;controls.append(b);return b;};
 async function query(all:boolean){if(busy)return;busy=true;status.textContent="Reading actual dpkg database…";try{if(KW.config.guest!=="debian"||!KW.ready)throw new Error("Boot Debian first");const vm=await KW.ready();const p=name.value.trim();if(!all&&!valid(p))throw new Error("Invalid package name");const r=await vm.exec("dpkg-query",["-W","-f=${binary:Package} ${Version} ${db:Status-Status}\\n",...(all?[]:[p])]);output.textContent=(all?r.stdout.split("\n").filter(line=>line.endsWith(" installed")).join("\n"):r.stdout||r.stderr||"No matching package").slice(0,100000);status.textContent=r.exitCode===0?"Package database read":"Not installed or query failed";}catch(e){status.textContent=String(e);}finally{busy=false;}}
 async function apt(op:"install"|"remove"|"update"){
  if(busy)return;const pkg=name.value.trim();if(op!=="update"&&!valid(pkg)){status.textContent="Invalid package name";return;}
  if(op==="update"&&!await authorizeInstall("APT update","Refresh Debian package lists. Keep Linux running until it finishes."))return;
  busy=true;status.textContent="Running APT…";output.textContent="";const append=(t:string)=>{output.textContent=((output.textContent||"")+t).slice(-60000);output.scrollTop=output.scrollHeight;};
  try{if(KW.config.guest!=="debian"||!KW.ready)throw new Error("Boot Debian first");const vm=await KW.ready();
   if(op!=="update"){
    const plan=await vm.exec("apt-get",["-s",...(op==="install"?["--no-remove"]:[]),op,"--",pkg]);
    const proposed=(plan.stdout+"\n"+plan.stderr).trim();output.textContent=proposed.slice(0,60000);
    if(plan.exitCode!==0)throw new Error("APT plan failed. Try APT update or review the package name.");
    if(!await authorizeInstall(`APT ${op} ${pkg}`,proposed.slice(0,12000))){status.textContent="Cancelled before making changes";return;}
   }
   const auth=await vm.exec("sudo",["-n","true"]);
   if(auth.exitCode!==0){await openAdminTerminal(["-o","DPkg::Lock::Timeout=60",...(op==="update"?["update"]:[...(op==="install"?["--no-remove"]:[]),op,"--",pkg])]);status.textContent="Complete sudo authorization in the Linux terminal, then refresh package status.";dialog.close();return;}
   const args=["-n","apt-get","-o","Acquire::Retries=2","-o","DPkg::Lock::Timeout=60","-o","APT::Status-Fd=1",...(op==="update"?["update"]:["-y",...(op==="install"?["--no-remove"]:[]),op,"--",pkg])];
   const proc=await vm.spawn("sudo",args,{pty:false});void proc.stdin.close().catch(()=>{});
   const read=async(stream:ReadableStream<Uint8Array>)=>{const rd=stream.getReader(),dec=new TextDecoder();let tail="";try{for(;;){const {done,value}=await rd.read();if(done)break;const text=dec.decode(value,{stream:true});append(text);tail=(tail+text).slice(-4096);const lines=tail.split("\n");tail=lines.pop()||"";for(const line of lines){const match=/^(?:dlstatus|pmstatus):[^:]*:([0-9.]+):(.*)$/.exec(line);if(match)status.textContent=`${op}: ${match[1]}% · ${match[2]}`;}}append(dec.decode());}finally{rd.releaseLock();}};
   await Promise.all([read(proc.stdout),read(proc.stderr)]);const end=await proc.ended;if(end.type!=="exit"||end.code!==0)throw new Error(end.type==="exit"?`APT exit ${end.code}`:"APT stopped");status.textContent="APT completed successfully. Refresh package status to verify.";
  }catch(e){status.textContent=String(e);append("\n"+String(e));}finally{busy=false;}
 }
 async function linuxDownload(){
  if(busy)return;
  const raw=prompt("HTTPS URL to download directly into Linux", "https://");if(!raw)return;
  let url:URL;try{url=new URL(raw);if(url.protocol!=="https:"||url.username||url.password)throw new Error();}catch{status.textContent="Enter an HTTPS URL without embedded credentials";return;}
  const suggested=(url.pathname.split("/").pop()||"download").replace(/[^A-Za-z0-9._-]/g,"_").slice(0,120);
  const name=prompt("Save to ~/Downloads as (existing files are never overwritten)",suggested);if(!name)return;
  if(!/^[A-Za-z0-9._-]{1,120}$/.test(name)||name==="."||name===".."){status.textContent="Invalid filename";return;}
  if(!confirm(`Download ${name} inside Linux? Uses the guest network and disk.`))return;
  busy=true;status.textContent="Preparing Linux download…";output.textContent="";let cancelled=false;let close:(()=>void)|undefined;
  const rec=startTransfer({kind:"download",name,path:`~/Downloads/${name}`,cancel:()=>{cancelled=true;close?.();}});
  const stop=btn("Cancel Linux download",()=>{cancelled=true;close?.();});
  let timer:ReturnType<typeof setInterval>|undefined;
  let cleanup:(()=>Promise<unknown>)|undefined;
  try{
   if(KW.config.guest!=="debian"||!KW.ready)throw new Error("Boot Debian first");
   const vm=await KW.ready();const tmp=await vm.exec("/bin/sh",["-c",'cd "$HOME" && mkdir -p Downloads && cd Downloads && mktemp .borzux-part-XXXXXXXX']);const temp=tmp.stdout.trim();
   if(tmp.exitCode!==0||!/^\.borzux-part-[A-Za-z0-9]+$/.test(temp))throw new Error("Could not create temporary file");
   cleanup=()=>vm.exec("/bin/sh",["-c",'cd "$HOME/Downloads" && rm -f -- "$1"',"sh",temp]);if(cancelled)throw new Error("Cancelled");
   const proc=await vm.spawn("/bin/sh",["-c",guestDownloadScript,"sh",url.href,name,temp],{pty:false});
   close=()=>{void proc.close().catch(()=>{});};if(cancelled)close();void proc.stdin.close().catch(()=>{});
   let checking=false;
   timer=setInterval(()=>{if(checking)return;checking=true;void vm.exec("/bin/sh",["-c",'cd "$HOME/Downloads" && stat -c %s -- "$1"',"sh",temp],{timeout:3000}).then(r=>{const n=Number(r.stdout.trim());if(r.exitCode===0&&Number.isFinite(n))rec.progress(n);}).catch(()=>{}).finally(()=>{checking=false;});},1000);
   const read=async(stream:ReadableStream<Uint8Array>,log:boolean)=>{const rd=stream.getReader(),dec=new TextDecoder();let result="";try{for(;;){const {done,value}=await rd.read();if(done)break;const chunk=dec.decode(value,{stream:true});result=(result+chunk).slice(-60000);if(log){output.textContent=result;output.scrollTop=output.scrollHeight;const matches=[...result.matchAll(/([0-9]+(?:\.[0-9]+)?)%/g)];const pct=matches.at(-1)?.[1];if(pct)status.textContent=`Linux download: ${pct}%`;}}return result+dec.decode();}finally{rd.releaseLock();}};
   const [stdout]=await Promise.all([read(proc.stdout,false),read(proc.stderr,true)]);const end=await proc.ended;
   if(end.type!=="exit"||end.code!==0)throw new Error(end.type==="exit"?`curl exited ${end.code}`:"Download stopped");
   const bytes=Number(stdout.trim());if(!Number.isSafeInteger(bytes)||bytes<0)throw new Error("Invalid completed size");rec.finish({done:bytes});status.textContent=`Saved ~/Downloads/${name} (${bytes} bytes)`;
  }catch(e){if(cancelled){rec.cancelled();status.textContent="Download cancelled";}else{rec.fail(e);status.textContent=String(e);}}
  finally{if(timer!==undefined)clearInterval(timer);if(cleanup)try{await cleanup();}catch{}stop.remove();busy=false;}
 }
 btn("Linux URL download",()=>void linuxDownload());
 btn("Check",()=>void query(false));btn("Installed packages",()=>void query(true));btn("Install",()=>void apt("install"));btn("Remove",()=>void apt("remove"));btn("APT update",()=>void apt("update"));btn("Android downloads",()=>{if(!nativeAction("downloads"))status.textContent="Android bridge unavailable";});
 btn("Export guest file",()=>{if(busy)return;const path=prompt("Absolute Linux path (file only; up to 32 MiB)","/home/user/Downloads/");if(!path||!path.startsWith("/")||!KW.ready)return;busy=true;void (async()=>{const rec=startTransfer({kind:"save",name:path,path});try{const vm=await KW.ready!();const check=await vm.exec("/bin/sh",["-c",'test -f "$1" && stat -c %s -- "$1"',"sh",path]);const size=Number(check.stdout.trim());if(check.exitCode!==0||!Number.isFinite(size)||size>32*1024*1024)throw new Error("Not a regular file or exceeds 32 MiB");const {name,blob}=await readPaths(vm,[path]);if(!await saveNative(blob,name))throw new Error("Android save bridge unavailable");rec.finish({done:blob.size});status.textContent="File saved to selected Android destination";}catch(e){rec.fail(e);status.textContent=String(e);}finally{busy=false;}})();});
 btn("Close",()=>{if(busy){status.textContent="Wait for active work to finish (Linux download can be cancelled).";return;}dialog.close();});dialog.addEventListener("cancel",e=>{if(busy)e.preventDefault();});dialog.append(status,output);dialog.addEventListener("close",()=>dialog.remove());document.body.append(dialog);dialog.showModal();
}
