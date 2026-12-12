import { SoundInRingWriter, type SoundInQueue } from "../core/sound-in-ring.ts";

type Port = { postMessage(data: string): void; onmessage: ((ev: MessageEvent<string>) => void) | null };

// 20 ms, mono, signed PCM16 little endian at 48 kHz. Keep interpolation
// phase across chunks so unusual guest rates do not drift over time.
export function converter() {
 let pos = 0, last = 0, previousRate = 0;
 return (encoded: string, rate: number) => {
  if (encoded.length !== 2560 || !Number.isInteger(rate) || rate < 4000 || rate > 192000) throw Error("Invalid PCM format");
  const raw = atob(encoded);
  if (raw.length !== 1920) throw Error("Invalid PCM size");
  const pcm = new Float32Array(960);
  for (let i=0; i<960; i++) pcm[i] = ((raw.charCodeAt(2*i) | (raw.charCodeAt(2*i+1)<<8))<<16>>16)/32768;
  if (rate !== previousRate) { pos = 0; previousRate = rate; }
  const out = new Float32Array(Math.ceil(rate/50)+1);
  let count = 0;
  while (pos <= 959*rate) {
   const i = Math.floor(pos/rate), t = pos/rate-i;
   const a = i<0 ? last : pcm[i]!;
   out[count++] = a + ((pcm[i+1] ?? a)-a)*t;
   pos += 48000;
  }
  pos -= 960*rate;
  last = pcm[959]!;
  return out.subarray(0,count);
 };
}

export function startNativeMic(ring: SharedArrayBuffer|null, queue: SoundInQueue, rate: number,
 state: (s: "running"|"denied"|"unavailable") => void, log: (msg: string) => void) {
 const port = (globalThis as typeof globalThis & {BorzuxMic?:Port}).BorzuxMic;
 if (!port) { log("[native mic] bridge unavailable"); state("unavailable"); return null; }
 const id = crypto.randomUUID();
 const writer = ring ? new SoundInRingWriter(ring) : null;
 const convert = converter();
 let active = true, started = false;
 const close = () => {
  if (!active) return;
  active = false;
  port.onmessage = null;
  document.removeEventListener("visibilitychange", hide);
  try { port.postMessage(id+" stop"); } catch {}
 };
 const fail = (why: string) => {
  close();
  log("[native mic] "+why);
  state(why==="denied" ? "denied" : "unavailable");
 };
 const hide = () => { if (document.hidden) fail("hidden"); };
 document.addEventListener("visibilitychange", hide);
 port.onmessage = ({data}) => {
  if (!active || !data.startsWith(id+" ")) return;
  const body = data.slice(id.length+1);
  if (body.length !== 2560) { fail(body==="denied" ? "denied" : "stopped or unavailable"); return; }
  try {
   const target = writer ? writer.rate() : rate;
   if (target) {
    const samples = convert(body,target);
    if (writer) writer.write(samples); else queue.push(samples,target);
    if (!started) { started=true; state("running"); log("[native mic] PCM 48000 Hz -> "+target+" Hz via "+(writer?"ring":"queue")); }
   }
   port.postMessage(id+" ack");
  } catch { fail("PCM delivery failed"); }
 };
 try { if (document.hidden) fail("hidden"); else port.postMessage(id+" start"); } catch { fail("start failed"); }
 return close;
}
