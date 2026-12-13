// Linux input scan codes for the guest's US XKB layout. No shell text channel.
const keys=new Map();
for(const [start,plain,upper] of [
 [2,'1234567890-=','!@#$%^&*()_+'],
 [16,'qwertyuiop[]','QWERTYUIOP{}'],
 [30,"asdfghjkl;'\x60",'ASDFGHJKL:"~'],
 [43,'\\zxcvbnm,./','|ZXCVBNM<>?'],
 [57,' ',''],[28,'\n',''],[15,'\t',''],[14,'\b',''],[1,'\x1b','']
]){
 for(let i=0;i<plain.length;i++){
  keys.set(plain[i],[start+i]);
  if(upper[i])keys.set(upper[i],[42,start+i]);
 }
}
for(const k of 'csazqox')keys.set(String.fromCharCode(k.charCodeAt(0)-96),[29,...keys.get(k)]);
export function typeKeys(device,text){
 if(!device.state.keyboard||!text.length||text.length>24||![...text].every(c=>keys.has(c)))return false;
 for(const c of text){
  const chord=keys.get(c);
  for(const key of chord)device.key(key,true);
  for(let i=chord.length-1;i>=0;i--)device.key(chord[i],false);
 }
 return true;
}
