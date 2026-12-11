#!/usr/bin/env python3
"""Narrow source patches against the pinned upstream, no kernel patching."""
import pathlib,sys
root=pathlib.Path(sys.argv[1])
def patch(path, pairs):
 p=root/path; s=p.read_text()
 for old,new in pairs:
  if s.count(old)!=1: raise SystemExit(f'Expected exactly one patch anchor in {path}: {old[:100]!r}')
  s=s.replace(old,new)
 p.write_text(s)
limits='''// Borzux native budget, retained for same-tab guest reboots.
let borzuxRam = 4096, borzuxDisk = 1024;
export const borzuxRamCap = () => borzuxRam;
function borzuxLimits(url: URLSearchParams) {
 const get = (name: string, min: number, max: number) => {
  let value = url.get(name);
  try { if (value !== null) sessionStorage.setItem(name, value); else value = sessionStorage.getItem(name); } catch {}
  const n = value === null ? max : Number(value);
  return Number.isInteger(n) && n >= min && n <= max ? n : max;
 };
 borzuxRam = get("borzuxRamCap",64,4096);
 borzuxDisk = get("borzuxDiskCap",4,1024);
}
'''
patch('web/src/config.ts',[
 ('export function dataSizeCap(est:',limits+'\nexport function dataSizeCap(est:'),
 ('if (est?.quota === undefined) return Infinity;', 'if (est?.quota === undefined) return Math.max(DATA_SIZE_DEFAULT, have, borzuxDisk);'),
 ('Math.floor(Math.max(0, est.quota - other) / 1073741824)', 'Math.min(borzuxDisk, Math.floor(Math.max(0, est.quota - other) / 1073741824))'),
 ('const url = new URLSearchParams(search);','const url = new URLSearchParams(search);\n\tborzuxLimits(url);'),
 ('const memParam = params.get("mem");','let memParam = params.get("mem");'),
 ('const auto = autoMemoryMiB({ mobile });','const auto = autoMemoryMiB({ mobile });\n\tauto.mib = Math.min(auto.mib, borzuxRam);\n\tif(memParam !== null && Number(memParam) > borzuxRam) { memParam=String(borzuxRam); params.set("mem",memParam); }'),
 ('dataSizeGiB: dataSizeParam(params.get("datasize")),','dataSizeGiB: Math.min(borzuxDisk,dataSizeParam(params.get("datasize"))),'),
 ('return mobile || memMiB <= ZRAM_AUTO_MAX_MIB ? "zram" : null;', 'void mobile; void memMiB; return null; // Borzux defaults to no swap; explicit zram/zswap remain available.')])
patch('web/src/components/Options.tsx',[
 ('dataSizeCap, DEFAULT_DISTRO', 'dataSizeCap, borzuxRamCap, DEFAULT_DISTRO'),
 ('[...SIZES, cfg.memAutoMiB, ...(cfg.memParam ? [Number(cfg.memParam)] : [])]','[...SIZES, cfg.memAutoMiB, borzuxRamCap(), ...(cfg.memParam ? [Number(cfg.memParam)] : [])].filter(n => n <= borzuxRamCap())')])
patch('web/index.html',[('<title>unkernel</title>','<title>Borzux OS — Beyond the Kernel</title>')])
# Only replace presentation text, not technical module identifiers or credits.
patch('web/src/ui.ts',[('L.push(`unkernel diagnostics,','L.push(`Borzux OS diagnostics,')])
patch('web/src/boot.ts',[('${SGR.bold}unkernel${SGR.off} ${SGR.dim}· Linux on WebAssembly','${SGR.bold}Borzux OS${SGR.off} ${SGR.dim}· Beyond the Kernel · Powered by Unkernel')])
print('Applied Borzux host resource and presentation patches to pinned upstream')
