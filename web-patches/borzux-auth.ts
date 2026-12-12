import "./borzux-auth.css";

// Presentation only: Debian's /bin/login and PAM remain the authority. Never
// resolve guestReady here, run a shell command, or persist a credential.
export type LoginEvent = { kind: "account"; name: string } | { kind: "prompt" | "rejected" | "ready" | "unsupported" };
export function loginEvents(emit: (event: LoginEvent) => void) {
 let tail = "", active = false, done = false;
 const pattern = /(?:^|[\r\n])(?:BORZUX_LOGIN_REQUIRED ([a-z][a-z0-9_-]{0,31})[\r\n]+|(BORZUX_SESSION_READY)[\r\n]+|(Password:)[ \t]*|(Password incorrect|Login incorrect|Authentication failure)[\r\n]+|([a-z0-9_.-]+ login:)[ \t]*)/i;
 return (chunk: string) => {
  if (done) return;
  tail += chunk;
  for (;;) {
   const m = pattern.exec(tail);
   if (!m) break;
   tail = tail.slice(m.index + m[0].length);
   if (m[2]) { done = true; emit({kind:"ready"}); return; }
   if (m[1]) { if (m[1] !== "root" && /^[a-z][a-z0-9_-]{0,31}$/.test(m[1])) { active = true; emit({kind:"account", name:m[1]}); } continue; }
   if (!active) continue;
   if (m[3]) emit({kind:"prompt"});
   else if (m[4]) emit({kind:"rejected"});
   else if (m[5]) emit({kind:"unsupported"});
  }
  // Retain a possible fragmented line. Never retain the console transcript.
  if (tail.length > 1024) tail = tail.slice(-1024);
 };
}

export function createGlassLogin(sendConsole: (data: string) => void) {
 let dialog: HTMLDialogElement | undefined, password: HTMLInputElement | undefined;
 let user: HTMLSelectElement | undefined, submit: HTMLButtonElement | undefined;
 let status: HTMLElement | undefined, reveal: HTMLButtonElement | undefined;
 let waiting = false, rejected = false, classic = false, finished = false, unexpected = false;
 // Guest login has a 90-second deadline. Stop UI submission earlier so a
 // stale prompt is not reused after a login timeout.
 let until = 0;
 const clear = () => { if (password) { password.value = ""; password.type = "password"; } if (reveal) { reveal.textContent = "Show"; reveal.setAttribute("aria-pressed", "false"); } };
 const enable = (on: boolean) => { waiting = on; if(password) password.disabled = !on; if(submit) submit.disabled = !on; if(reveal) reveal.disabled = !on; };
 const close = () => { enable(false); clear(); if(dialog?.open) dialog.close(); dialog?.remove(); dialog = undefined; password = undefined; user = undefined; submit = undefined; status = undefined; reveal = undefined; };
 const finish = () => { finished = true; close(); document.removeEventListener("visibilitychange", hidden); };
 function open(name: string) {
  if (finished || classic) return;
  if (!dialog) {
   const d = document.createElement("dialog"); d.className = "borzux-login-dialog"; d.setAttribute("aria-labelledby", "borzux-login-title");
   // Only constant markup: the account name is inserted using textContent.
   d.innerHTML = `<form class="borzux-login-form" autocomplete="off">
    <header><img class="borzux-login-logo" src="/borzux-login-logo.png" alt="Borzux OS"><h1 id="borzux-login-title">Borzux OS</h1><p class="borzux-login-tagline">Beyond the Kernel</p></header>
    <div class="borzux-login-distro"><svg viewBox="0 0 32 32" aria-hidden="true"><path d="M22 7C11-2 1 11 8 22c3 5 8 8 13 9C10 25 6 19 10 11c3-6 13-7 15 1 2 6-5 10-9 6-3-3 0-7 3-6-5-3-10 3-6 8 5 6 16 0 15-8-1-8-9-13-17-10" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg><span><strong>Debian</strong><small>GNU/Linux 13 (trixie)</small></span></div>
    <label for="borzux-login-user">Username</label><select id="borzux-login-user" aria-label="Username"></select>
    <label for="borzux-login-password">Password</label><div class="borzux-login-password-row"><input id="borzux-login-password" type="password" autocomplete="off" autocapitalize="none" spellcheck="false" maxlength="512" required disabled><button type="button" class="borzux-login-reveal" aria-label="Toggle password visibility" aria-pressed="false" disabled>Show</button></div>
    <p class="borzux-login-status" role="status" aria-live="polite">Waiting for Linux login…</p>
    <button class="borzux-login-submit" type="submit" disabled>→ Login</button>
    <button class="borzux-login-classic" type="button">Use classic console</button><small class="borzux-login-footer">Secured by Linux PAM</small>
   </form>`;
   document.body.append(d); dialog = d;
   password = d.querySelector<HTMLInputElement>("input")!; user = d.querySelector<HTMLSelectElement>("select")!;
   status = d.querySelector<HTMLElement>("[role=status]")!; submit = d.querySelector<HTMLButtonElement>("[type=submit]")!; reveal = d.querySelector<HTMLButtonElement>(".borzux-login-reveal")!;
   reveal.addEventListener("click", () => { if(!password || !waiting || !reveal) return; const show = password.type === "password"; password.type = show ? "text" : "password"; reveal.textContent = show ? "Hide" : "Show"; reveal.setAttribute("aria-pressed", String(show)); });
   d.addEventListener("cancel", e => e.preventDefault());
   d.querySelector(".borzux-login-classic")!.addEventListener("click", () => { classic = true; close(); });
   d.querySelector("form")!.addEventListener("submit", e => {
    e.preventDefault(); if (!waiting || !password || !status || !dialog?.open || finished) return;
    if (performance.now() >= until) { clear(); enable(false); status.textContent = "Login prompt expired. Wait for the next attempt or use classic console."; return; }
    // Never submit control characters: they can edit or interrupt a tty line.
    if (!password.value || /[\u0000-\u001f\u007f-\u009f]/.test(password.value)) { clear(); status.textContent = "Enter a password without control characters."; return; }
    const value = password.value; clear(); enable(false); status.textContent = "Authenticating…";
    // The exact hvc0 console, not whichever terminal is currently selected.
    // The prompt must have been observed first. PAM is responsible for ECHO.
    try { sendConsole(value + "\r"); } catch { status.textContent = "Console input unavailable. Use classic console to recover."; }
   });
   try { d.showModal(); } catch { classic = true; close(); return; }
  }
  until = performance.now() + 60_000; unexpected = false; clear(); enable(false);
  if(user) { const opt = document.createElement("option"); opt.value = name; opt.textContent = name; user.replaceChildren(opt); }
  if(status) status.textContent = rejected ? "Incorrect password. Waiting to retry…" : "Waiting for Linux login…";
 }
 const feed = loginEvents(event => {
  if (event.kind === "ready") { finish(); return; }
  if (finished || classic) return;
  if (event.kind === "account") { open(event.name); return; }
  if (!dialog?.open || !status) return;
  if (event.kind === "prompt" && !unexpected && performance.now() < until) { enable(true); status.textContent = rejected ? "Incorrect password. Please try again." : "Enter your Linux password."; }
  else if (event.kind === "rejected") { rejected = true; clear(); enable(false); status.textContent = "Incorrect password. Waiting to retry…"; }
  else if (event.kind === "unsupported") { unexpected = true; clear(); enable(false); status.textContent = "Unexpected login prompt. Use classic console to recover."; }
 });
 // Clear a typed but unsubmitted password when leaving the app.
 const hidden = () => { if (document.hidden) clear(); };
 document.addEventListener("visibilitychange", hidden);
 return { feed, isBlockingConsole: () => !!dialog?.open, stop: finish };
}
