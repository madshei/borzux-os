// Two independent channels: package transactions and read-only desktop queries.
// The guest publishes the completion header after it has written the payload.
export function desktopTasks(){
 const block=4096, span=32, memory=Buffer.alloc(block*span*2);
 let serial=0;
 const jobs=[null,null];
 function request(op,arg='',page=0){
  if(!['plan','install','repair','apps','files','progress','metrics','xlaunch','xtap','xstroke','xkey','xclose','xfocus','xsession','xcopy','xlist'].includes(op)||!/^[a-f0-9]*$/.test(arg)||arg.length>3900||!Number.isSafeInteger(page)||page<0)return false;
  const slot=+(op==='plan'||op==='install'||op==='repair');
  if(jobs[slot])return false;
  const offset=slot*block*span;
  jobs[slot]={id:++serial,op};
  memory.fill(0,offset,offset+block*2);
  memory.write([serial,op,arg||'-',page].join(' ')+'\n',offset);
  return true;
 }
 function poll(){
  for(let slot=0;slot<2;slot++){
   const job=jobs[slot];if(!job)continue;
   const offset=slot*block*span;
   const header=memory.toString('ascii',offset+block,offset+block+64);
   const match=/^(\d+) (\d+)\n/.exec(header);
   if(!match||+match[1]!==job.id)continue;
   const len=+match[2];
   let data;
   try{if(len>(span-2)*block)throw Error();data=JSON.parse(memory.toString('utf8',offset+block*2,offset+block*2+len));}
   catch{data={error:'Invalid desktop reply'};}
   memory.fill(0,offset,offset+span*block);jobs[slot]=null;return JSON.stringify({op:job.op,data});
  }
  return '';
 }
 const disk={size:memory.length,flags:0,readOnly:false,
  read(offset,views){for(const v of views){v.set(memory.subarray(offset,offset+v.length));offset+=v.length}},
  write(offset,views){for(const v of views){memory.set(v,offset);offset+=v.length}},
  flush(){},discard(){}};
 return {request,poll,disk};
}
