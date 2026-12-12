"""Patch the pinned input source, retaining its original path by default."""
import sys, shutil
from pathlib import Path
web=Path(sys.argv[1])/'js/web'
shutil.copyfile(Path(__file__).resolve().parents[1]/'web-patches/borzux-mic.ts',web/'borzux-mic.ts')
p=web/'audio-in.ts'
s=p.read_text()
def before(anchor,body):
 global s
 if s.count(anchor)!=1: raise SystemExit('Unexpected microphone anchor '+anchor)
 s=s.replace(anchor,body+anchor)
before('import type { SoundEvent', 'import { startNativeMic } from "./borzux-mic.ts";\n')
before('let stream: MediaStream | null', '''const nativeInput = typeof location !== "undefined" && new URLSearchParams(location.search).get("borzuxMic") === "1";
 let stopNative: (()=>void)|null = null;
 ''')
before('epoch++;','stopNative?.(); stopNative = null;\n  ')
before('if (stream) {\n\t\t\tif (!ring)', '''if (nativeInput) {
   stopNative?.();
   set("asking");
   stopNative = startNativeMic(ring, queue, want, next => {
    refused = next === "denied";
    set(next);
   }, log);
   return;
  }
  ''')
before('if (!ring) node?.port.postMessage({ t: "rate", rate: 0 });','if (nativeInput) { stopNative?.(); stopNative = null; set("idle"); }\n    ')
before('mode: node ?', 'modeNative: nativeInput, ')
s=s.replace('modeNative: nativeInput, mode: node ?', 'mode: (node || (nativeInput && state === "running")) ?').replace('ctx?.sampleRate ?? 0','ctx?.sampleRate ?? (nativeInput && state === "running" ? 48000 : 0)')
p.write_text(s)
