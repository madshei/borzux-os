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
for name in ('borzux-manager.ts','borzux-download.sh','borzux-personal.ts','borzux-personal.css','borzux-account.sh','borzux-auth.css','borzux-auth.ts'):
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

# v0.2.5: opt-in real account setup and local-only personalization.
patch('web/src/config.ts', [
 ('borzuxLimits(url);','borzuxLimits(url);\n\ttry { if(url.get("borzuxSetup")==="1") sessionStorage.setItem("borzux.setup.requested","1"); } catch {}')])
patch('web/src/boot.ts', [
 ('import { openPackageManager } from "./borzux-manager.ts";', 'import { openPackageManager } from "./borzux-manager.ts";\nimport { installPersonalization, offerFirstBoot } from "./borzux-personal.ts";'),
 ('window.addEventListener("borzux-app-manager", openPackageManager);','window.addEventListener("borzux-app-manager", openPackageManager);\n\tinstallPersonalization();'),
 ('guestUp = true;', 'guestUp = true;\n\t\tvoid offerFirstBoot();')])
# The upstream installer already handles downloads, APT output, retry and cancel.
# Require user approval before invoking it, and fall back to a real sudo PTY
# when the existing account cannot sudo noninteractively. No root bypass.
patch('web/src/launcher.ts', [
 ('import { SUDO_SH } from "./sudo.ts";', 'import { SUDO_SH } from "./sudo.ts";\nimport { authorizeInstall, openAdminTerminal } from "./borzux-manager.ts";'),
 ('\t\tif (needsWork(plan)) {', '''\t\tif (needsWork(plan)) {
			const pkgs = appPackages(d);
			if (plan.packages && KW.config.guest === "debian") {
				if (!await authorizeInstall(d.title, "Required packages: " + pkgs.join(", ") + "\\nDownloads and installation use the Debian guest. The app itself will run as the normal user.")) return;
				const auth = await vm.exec("sudo", ["-n", "true"]);
				if (auth.exitCode !== 0) {
					await openAdminTerminal(["-o", "DPkg::Lock::Timeout=600", "--no-install-recommends", "--no-remove", "install", "--", ...pkgs], d.title + " authorization");
					ui.toast("Complete sudo in the terminal, then reopen the app. If APT lists are missing, run sudo apt update first.");
					return;
				}
			}''')])
# Do not fetch a random remote wallpaper on boot when a local theme is pinned.
# Retain the original upstream wallpaper preferences for the explicit reset.
patch('web/src/desktop.ts', [
 ('\tconst w = desktop$.get().prefs.wallpaper;\n\tapplyRoot(false);', '''\tconst w = desktop$.get().prefs.wallpaper;
	applyRoot(false);
	window.addEventListener("borzux-wallpaper-reset", () => { void setWallpaper(desktop$.get().prefs.wallpaper); });
	try { if (localStorage.getItem("borzux.wallpaper.local") === "1") { show({ key: "default", luma: DEFAULT_LUMA }, null); return; } } catch {}''')])
# A bounded alternate capture attempt only when an already requested microphone
# could not start. Do not retry denied permissions or camera access.
patch('js/web/user-media.ts', [
 ('\t\tconst msg = (e as { message?: string })?.message || String(e);', '''\t\tconst msg = (e as { message?: string })?.message || String(e);
		if (what === "microphone" && constraints.audio && !constraints.video && name === "NotReadableError") {
			try {
				return { stream: await md.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false }, video: false }) };
			} catch (retry) {
				const failure = retry as { name?: string; message?: string };
				return { error: failure.name === "NotAllowedError" ? "denied" : "failed", message: `${what}: ${name}: ${msg}; alternate capture: ${failure.name ?? "error"}: ${failure.message ?? String(retry)}` };
			}
		}''')])

# RC2: UID 1000 is mandatory only for the Borzux Debian boot, in both
# worker and inline paths. Keep upstream routing for other distros.
patch('js/core/tty.ts', [
 ('new WeakMap<object, { log: (msg: string) => void; settled: boolean }>()', 'new WeakMap<object, { log: (msg: string) => void; settled: boolean; primaryUid: boolean }>()'),
 ('export function watchDefaultUser(vsock: Vsock, log: (msg: string) => void): void {\n\tdefaultUsers.set(vsock, { log, settled: false });', 'export function watchDefaultUser(vsock: Vsock, log: (msg: string) => void, primaryUid = false): void {\n\tdefaultUsers.set(vsock, { log, settled: false, primaryUid });'),
 ('if (!w || w.settled) return openSession(vsock, payload(false), opts);', 'if (!w || w.settled || w.primaryUid) return openSession(vsock, payload(false), opts);')])
p=root/'js/core/tty.ts'; s=p.read_text()
old='...(asDefault ? { user: DEFAULT_USER, asDefault } : {})'
if s.count(old)!=2: raise SystemExit('Unexpected default session routing')
s=s.replace(old,'...(opts.user === undefined && defaultUsers.get(vsock)?.primaryUid ? { user: 1000 } : asDefault ? { user: DEFAULT_USER, asDefault } : {})')
p.write_text(s)
patch('js/core/instance.ts', [
 ('watchDefaultUser(vm.vsock, opts.log ?? ((m: string) => console.error(m)))', 'watchDefaultUser(vm.vsock, opts.log ?? ((m: string) => console.error(m)), /(?:^|\\s)kw\\.user=1000(?:\\s|$)/.test(vm.cmdline))'),
 ('watchDefaultUser(vsock, log);', 'watchDefaultUser(vsock, log, /(?:^|\\s)kw\\.user=1000(?:\\s|$)/.test(cmdline));')])
# RC2: the WASM bundle overwrites cfg.cmdline, so set the primary UID afterwards.
patch('web/src/boot.ts', [
 ('if (!cfg.append && bundle.cmdline) cfg.cmdline = cfg.root ? `${bundle.cmdline} kw.root=${cfg.root}` : bundle.cmdline;', 'if (!cfg.append && bundle.cmdline) cfg.cmdline = cfg.root ? `${bundle.cmdline} kw.root=${cfg.root}` : bundle.cmdline;\n\t\tif (cfg.guest === "debian") cfg.cmdline = cfg.cmdline.split(/\\s+/).filter(w => w && !w.startsWith("kw.user=")).join(" ") + " kw.user=1000";')])
patch('web/src/boot.ts', [
 ('import { showcaseFromUrl, waitPort } from "./launcher.ts";', 'import { showcaseFromUrl, waitPort, setLauncher } from "./launcher.ts";'),
 ('for (const w of wm.list()) wm.minimize(w.id);', 'setLauncher(false); for (const w of wm.list()) wm.minimize(w.id);')])
patch('web/src/themes/mobile/AppList.tsx', [
 ('{variant === "drawer" && <span className="m-grabber" aria-hidden="true" />}', '''{variant === "drawer" && <button type="button" aria-label="Close app drawer" style={{minHeight:32,touchAction:"none",width:"100%",display:"grid",placeItems:"center"}} onClick={close} onPointerDown={e=>e.currentTarget.setPointerCapture(e.pointerId)} onPointerUp={close}><span className="m-grabber" aria-hidden="true" /></button>}
                <button type="button" className="m-chip" aria-label="Return to desktop" onClick={close}>Close apps ×</button>'''),
 ('aria-label="All apps" tabIndex={-1}>','aria-label="All apps" tabIndex={-1} onClick={e=>{if(e.target===e.currentTarget) close();}}>')])

# RC: take over a downward touch drag only when the list is at its top.
patch('web/src/themes/mobile/AppList.tsx', [
 ('const onEnter = () =>', """useEffect(() => {
        const el = scroller.current;
        if (!el) return;
        let x=0, y=0, armed=false, dragging=false;
        const start=(e:TouchEvent)=>{const p=e.touches[0]; armed=!!p && e.touches.length===1 && !(e.target as Element).closest('input'); dragging=false; if(p){x=p.clientX;y=p.clientY;}};
        const move=(e:TouchEvent)=>{const p=e.touches[0];if(!armed||!p||e.touches.length!==1)return; if(el.scrollTop>1){x=p.clientX;y=p.clientY;return;} const dy=p.clientY-y, dx=p.clientX-x; if(!dragging && Math.abs(dx)>Math.abs(dy) && Math.abs(dx)>12){armed=false;return;} if(dy<0){y=p.clientY;return;} if(dy>12 && dy>Math.abs(dx)){dragging=true;if(e.cancelable)e.preventDefault();root.current?.style.setProperty('--m-lift',`${dy}px`);if(dy>90){armed=false;setLauncher(false);}}};
        const end=()=>{armed=false;dragging=false;root.current?.style.removeProperty('--m-lift');};
        el.addEventListener('touchstart',start,{passive:true});el.addEventListener('touchmove',move,{passive:false});el.addEventListener('touchend',end);el.addEventListener('touchcancel',end);
        return()=>{el.removeEventListener('touchstart',start);el.removeEventListener('touchmove',move);el.removeEventListener('touchend',end);el.removeEventListener('touchcancel',end);};
    }, []);
    const onEnter = () =>""")])

# RC2: guest PAM gates kwtty. Keep host launches waiting until the console
# login succeeds instead of repeatedly timing out before a user types a password.
patch('web/src/boot.ts', [
 ('let guestUp = false, stopped = false;', 'let guestUp = false, stopped = false, borzuxSessionReady = false;'),
 ('const checkReady = () => { if (guestUp && vm && !stopped) readyResolve(vm); };', 'const checkReady = () => { if (guestUp && vm && !stopped && (cfg.guest !== "debian" || borzuxSessionReady || resumed)) readyResolve(vm); };'),
 ('function watchUser(t: string) {\n\t\tif (safeSeen && baseSeen) return;\n\t\tuserTail = (userTail + t).slice(-2048);', 'function watchUser(t: string) {\n\t\tuserTail = (userTail + t).slice(-2048);\n\t\tif (!borzuxSessionReady && /(?:^|[\\r\\n])BORZUX_SESSION_READY(?:\\r?\\n)/.test(userTail)) { borzuxSessionReady = true; checkReady(); }\n\t\tif (safeSeen && baseSeen) return;'),
 ('baseSeen = true;\n\t\t\tconst reason', 'baseSeen = true;\n\t\t\tborzuxSessionReady = true; checkReady();\n\t\t\tconst reason')])

# RC4: real glass dialog over the console; only the guest PAM marker can
# release guestReady. Bind input to hvc0 directly, never the active tab.
patch('web/src/boot.ts', [
 ('import { desktop, wm } from "./wm.ts";', 'import { desktop, wm } from "./wm.ts";\nimport { createGlassLogin } from "./borzux-auth.ts";'),
 ('const send = (s: string | Uint8Array) => vm?.write(s);', 'let glassLogin: ReturnType<typeof createGlassLogin> | null = null;\n\tconst send = (s: string | Uint8Array) => glassLogin?.isBlockingConsole() ? undefined : vm?.write(s);'),
 ('let guestUp = false, stopped = false, borzuxSessionReady = false;', 'glassLogin = cfg.guest === "debian" ? createGlassLogin(s => vm?.write(s)) : null;\n\tlet guestUp = false, stopped = false, borzuxSessionReady = false;'),
 ('stopped = true;\n\t\treadyReject(new Error(why));', 'stopped = true;\n\t\tglassLogin?.stop();\n\t\treadyReject(new Error(why));'),
 ('userTail = (userTail + t).slice(-2048);\n\t\tif (!borzuxSessionReady', 'if (!borzuxSessionReady && !resumed) glassLogin?.feed(t);\n\t\tuserTail = (userTail + t).slice(-2048);\n\t\tif (!borzuxSessionReady'),
 ('if (!borzuxSessionReady && /(?:^|[\\r\\n])BORZUX_SESSION_READY(?:\\r?\\n)/.test(userTail)) { borzuxSessionReady = true; checkReady(); }', 'if (!borzuxSessionReady && /(?:^|[\\r\\n])BORZUX_SESSION_READY(?:\\r?\\n)/.test(userTail)) { glassLogin?.stop(); borzuxSessionReady = true; checkReady(); }'),
 ('baseSeen = true;\n\t\t\tborzuxSessionReady = true;', 'baseSeen = true;\n\t\t\tglassLogin?.stop();\n\t\t\tborzuxSessionReady = true;'),
 ('KW.suspend = async ({ hold = false } = {}) => {', 'KW.suspend = async ({ hold = false } = {}) => {\n\t\tif (cfg.guest === "debian" && !borzuxSessionReady && !resumed) throw new Error("Finish Linux login before suspending");'),
 ('running: running && !!vm && !ended() && isRunning(ui$().get()) && !suspending,', 'running: running && !!vm && !ended() && isRunning(ui$().get()) && !suspending && (cfg.guest !== "debian" || borzuxSessionReady || !!resumed),'),
])

# RC5: bounded adaptive commit budget. Preserve upstream abort/cleanup semantics.
patch('web/src/boot.ts', [
 ('const SUSPEND_COMMIT_MS = 20000;', 'let borzuxCommitMs = 30000;'),
 ('commitTimeoutMs: SUSPEND_COMMIT_MS,', 'commitTimeoutMs: borzuxCommitMs,'),
 ('tStored = performance.now() - t0;', 'tStored = performance.now() - t0;\n\t\t\t\tborzuxCommitMs = Math.min(90000, Math.max(30000, Math.ceil((tStored - tSnap) * 2 + 5000)));'),
 ('if (ended()) throw e;\n\t\t\t// Refused before the copy', 'if (ended()) throw e;\n\t\t\tif (e instanceof SnapshotCommitError && /timeout|did not finish/i.test(String(e) + " " + String(e.cause))) { borzuxCommitMs = Math.min(90000, borzuxCommitMs + 15000); ui.hostLog(`[host] next snapshot commit budget: ${borzuxCommitMs} ms`); }\n\t\t\t// Refused before the copy'),
])
