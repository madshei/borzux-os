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

# Keep technical identifiers and credits intact; replace only the boot presentation.
patch('web/src/boot.ts', [
 ('import { desktop } from "./wm.ts";', 'import { desktop, wm } from "./wm.ts";'),
 ('export function start(): void {', 'export function start(): void {\n\twindow.addEventListener("borzux-show-desktop", () => { for (const w of wm.list()) wm.minimize(w.id); });'),
 ('O: "106;84;24", Y: "255;212;90", S: "232;168;60", H: "255;244;192",', 'O: "124;92;255", Y: "180;140;255", S: "76;203;255", H: "225;210;255",'),
 ('''"...g.GG...",
	"....g.....",
	"..OOOOOO..",
	".OHYYYYYO.",
	".OYEYYEYO.",
	".OBYYYYBO.",
	".OYYYYSSO.",
	"..OOOOOO..",''', '''"..YYYYY...",
	"..Y....Y..",
	"..Y....Y..",
	"..YYYYY...",
	"..Y....Y..",
	"..Y.S..Y..",
	".S.S.S.Y..",
	"S...SYYYY.",'''),
 ('link(REPO, REPO.replace(/^https:\\/\\//, ""))', 'link("https://github.com/madshei/borzux-os", "github.com/madshei/borzux-os")'),
 ('+ intro() + "\\r\\n" + replay);', '+ intro() + "\\r\\n" + replay.replace(/Welcome to Debian GNU\\/Linux 13 \\(trixie\\) on unkernel/g, "Welcome to Borzux OS — Debian 13 (trixie)"));'),
])
patch('web/src/docs.ts', [('export const DOCS_URL = "https://docs.unkernel.dev/";', 'export const DOCS_URL = new URL("/borzux-docs.html", location.origin).href;')])
patch('web/src/components/Docs.tsx', [('aria-label="unkernel\'s documentation"', 'aria-label="Borzux OS documentation"'), ('title="unkernel\'s documentation" {...CREDENTIALLESS}', 'title="Borzux OS documentation"'), ('{new URL(DOCS_URL).host}', '{"Borzux OS · Offline Docs"}'), ('const CREDENTIALLESS = { credentialless: "" } as Record<string, string>;', '')])
patch('web/src/apps/system/docs.ts', [('desc: "unkernel\'s documentation: the SDK, the guest, the page"', 'desc: "Borzux OS offline documentation"')])

p=root/'web/src/boot.ts'
s=p.read_text()
import re
if len(re.findall(r"\bREPO\b",s)) == 1: p.write_text(s.replace("INLINE_ONCE_KEY, REPO, UP_ONCE_KEY", "INLINE_ONCE_KEY, UP_ONCE_KEY"))

# v0.2.4: native Android actions only on the local main-frame origin.
import shutil
for name in ('borzux-manager.ts','borzux-download.sh'):
 shutil.copyfile(pathlib.Path(__file__).resolve().parents[1]/'web-patches'/name,root/'web/src'/name)
patch('web/src/boot.ts',[
 ('import { desktop, wm } from "./wm.ts";', 'import { desktop, wm } from "./wm.ts";\nimport { openPackageManager } from "./borzux-manager.ts";'),
 ('export function start(): void {','export function start(): void {\n\twindow.addEventListener("borzux-app-manager", openPackageManager);'),
 ('guestUp = true;','guestUp = true;\n\t\tif(KW.ready) void KW.ready().then(async vm => { const r = await vm.exec("nproc", []); const n = Number(r.stdout.trim()); if(r.exitCode === 0 && n > 0) (window as unknown as {borzuxGuestCpu?:number}).borzuxGuestCpu = n; }).catch(() => {});')])
patch('web/src/display.ts',[
 ('type FsDoc = Document &', 'import { nativeAction, nativeFullscreen } from "./borzux-manager.ts";\n\ntype FsDoc = Document &'),
 ('export async function toggleFullscreen(): Promise<string | null> {','export async function toggleFullscreen(): Promise<string | null> {\n\tif (nativeAction("fullscreen")) return null;'),
 ('document.addEventListener("fullscreenchange", l);','document.addEventListener("fullscreenchange", l);\n\tdocument.addEventListener("borzux-fullscreenchange", l);'),
 ('document.removeEventListener("fullscreenchange", l);','document.removeEventListener("fullscreenchange", l);\n\t\tdocument.removeEventListener("borzux-fullscreenchange", l);'),
 ('() => !!fsElement());','() => nativeFullscreen() || !!fsElement());')])
patch('web/src/components/applets/Transfers.tsx',[
 ('import { uploadFiles } from "../../drop.ts";', 'import { uploadFiles } from "../../drop.ts";\nimport { nativeAction, openPackageManager, hasNativeBridge, importNativeFile } from "../../borzux-manager.ts";'),
 ('run: () => KW.ui!.pressKey("paste")','run: () => { if (!nativeAction("paste")) KW.ui!.pressKey("paste"); }'),
 ('function sendFiles(): void {', 'function sendFiles(): void {\n\tif (hasNativeBridge()) { void importNativeFile().then(file => uploadFiles([file])).then(paths => { if(paths.length) KW.ui!.toast("File copied to ~/Downloads"); }).catch(e => KW.ui!.toast(String(e))); return; }'),
 ('onClick={sendFiles}>Send files…</button>', 'onClick={sendFiles}>Send files…</button>\n\t\t\t\t\t<button type="button" className="btn btn-sm" onClick={() => nativeAction("downloads")}>Downloads</button>\n\t\t\t\t\t<button type="button" className="btn btn-sm" disabled={!running} onClick={openPackageManager}>Apps / Export</button>')])
# Route Wayland file exports through the selected Android document; do not report
# success before the native write completes. Disk backup remains a v0.3 feature.
patch('web/src/wayland/copyout.ts',[
 ('const a = document.createElement("a");','if (await (await import("../borzux-manager.ts")).saveNative(blob, name)) { rec.finish({ done: blob.size }); return; }\n\t\tconst a = document.createElement("a");'),
 ('\t\trec.finish({ done: blob.size });\n\t\tif (await','\t\tif (await'),
 ('setTimeout(() => URL.revokeObjectURL(a.href), 60_000);','setTimeout(() => URL.revokeObjectURL(a.href), 60_000);\n\t\trec.finish({ done: blob.size });')])
