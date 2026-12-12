#!/usr/bin/env python3
"""Optional real Chromium UI fixture (requires playwright + chromium).
No actual Linux VM or real password is used. Run after test-glass-login.sh.
"""
import argparse, base64, os, shutil, subprocess, tempfile
from pathlib import Path
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument('--screenshot', type=Path)
args = parser.parse_args()
with tempfile.TemporaryDirectory() as temp:
    work = Path(temp)
    subprocess.run([os.environ.get('TSC','tsc'), '--target','es2022','--module','commonjs','--lib','esnext,dom,dom.iterable','--strict','--outDir',temp,str(root/'web-patches/borzux-auth.ts')],check=True)
    shutil.copyfile(root/'web-patches/borzux-auth.css', work/'style.css')
    shutil.copyfile(root/'app/src/main/assets/branding/borzux-icon.png', work/'borzux-login-logo.png')
    (work/'index.html').write_text('''<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1"><link rel="stylesheet" href="/style.css"><style>body{margin:0;background:#111522;color:#e3def0;font:14px system-ui}nav{display:flex;justify-content:space-around;align-items:center;padding:18px 8px;background:#1c1b2b;border-bottom:1px solid #474060}nav button{padding:10px 20px;border:1px solid #74629b;border-radius:20px;background:#242239;color:white}h2{font-weight:500;margin:20px}pre{padding:16px;line-height:1.75;color:#b9c9d6;white-space:pre-wrap}#term{margin:10px;border:1px solid #45435b;background:linear-gradient(145deg,#191b31,#132533);min-height:70vh}</style><nav><button>Home</button><button>Desktop</button><button>Full screen</button></nav><h2>Console</h2><section id="term"><pre>Borzux OS · Beyond the Kernel · Powered by Unkernel\n\n[ OK ] Checked browser features\n[ OK ] Downloaded local kernel\n[ OK ] Compiled the kernel\n[ OK ] Allocated 512 MiB of memory\n[ OK ] Attached the Debian image\n[ OK ] Started Debian\n\nBooted on 6 CPUs\n\nPassword:</pre></section>''')
    js = (work/'borzux-auth.js').read_text()
    # Inline only the test transport to accommodate isolated browser runners.
    # The package test independently verifies the exact offline logo bytes.
    logo = base64.b64encode((work/'borzux-login-logo.png').read_bytes()).decode()
    js = js.replace('/borzux-login-logo.png','data:image/png;base64,'+logo)
    html=(work/'index.html').read_text().replace('<link rel="stylesheet" href="/style.css">','<style>'+(work/'style.css').read_text()+'</style>')
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=shutil.which('chromium') or None,headless=True,args=['--no-sandbox'])
        page = browser.new_page(viewport={'width':392,'height':761},device_scale_factor=2,is_mobile=True,has_touch=True)
        errors=[]; page.on('pageerror',lambda e: errors.append(str(e)))
        page.set_content(html)
        page.add_script_tag(content='(()=>{const exports={}; const require=()=>{};'+js+';window.sent=[];window.makeLogin=()=>exports.createGlassLogin(x=>window.sent.push(x));window.login=window.makeLogin();})();')
        def feed(text): page.evaluate('(text)=>window.login.feed(text)',text)
        d=page.locator('.borzux-login-dialog'); field=page.locator('#borzux-login-password'); button=d.locator('[type=submit]')
        feed('Password: '); assert d.count()==0
        feed('\r\nBORZUX_LOGIN_REQUIRED madshei\r\n'); assert d.is_visible(); assert field.is_disabled()
        assert page.locator('#borzux-login-user').input_value()=='madshei'; assert d.locator('option').count()==1
        assert d.locator('.borzux-login-distro').count()==0 and 'Debian' not in d.inner_text()
        feed('Welcome to Debian\r\nPass'); assert field.is_disabled(); feed('word: '); assert field.is_enabled()
        page.wait_for_function("document.querySelector('.borzux-login-logo')?.naturalWidth === 512")
        assert page.evaluate('window.login.isBlockingConsole()')
        if args.screenshot: page.screenshot(path=str(args.screenshot),animations='disabled')
        field.fill('fixture-wrong'); d.locator('.borzux-login-reveal').click(); assert field.get_attribute('type')=='text'; d.locator('.borzux-login-reveal').click(); assert field.get_attribute('type')=='password'
        button.click(); assert field.input_value()=='' and button.is_disabled(); assert page.evaluate('window.sent')==['fixture-wrong\r']
        page.evaluate("document.querySelector('.borzux-login-form').dispatchEvent(new Event('submit',{cancelable:true}))"); assert len(page.evaluate('window.sent'))==1
        feed('\r\nPassword incorrect\r\nPassword: '); assert d.is_visible() and field.is_enabled(); assert 'Incorrect password' in d.locator('[role=status]').inner_text()
        # Third failure/respawn, primary account retained.
        feed('\r\nBORZUX_LOGIN_REQUIRED madshei\r\nPassword: '); assert field.is_enabled(); assert page.locator('#borzux-login-user').input_value()=='madshei'
        field.fill('fixture-correct'); field.press('Enter'); assert page.evaluate('window.sent')[-1]=='fixture-correct\r'; assert d.is_visible() and field.is_disabled()
        feed('\r\nBORZUX_SESSION_READY\r\n'); assert d.count()==0; assert not page.evaluate('window.login.isBlockingConsole()')
        feed('\r\nBORZUX_LOGIN_REQUIRED madshei\r\nPassword: '); assert d.count()==0
        # Unexpected username prompt must not forward subsequent password input.
        page.evaluate('window.login=window.makeLogin()'); feed('\r\nBORZUX_LOGIN_REQUIRED othername\r\nPassword: '); assert field.is_enabled(); feed('\r\nborzux login: Password: '); assert field.is_disabled()
        d.locator('.borzux-login-classic').click(); assert d.count()==0; assert not page.evaluate('window.login.isBlockingConsole()'); feed('\r\nBORZUX_LOGIN_REQUIRED othername\r\nPassword: '); assert d.count()==0
        page.evaluate('window.login.stop();window.login=window.makeLogin()'); feed('\r\nBORZUX_SESSION_READY\r\n'); assert d.count()==0
        # Real responsive DOM: dialog fits narrow portrait and scrolls on landscape.
        page.evaluate('window.login=window.makeLogin()'); feed('\r\nBORZUX_LOGIN_REQUIRED othername\r\nPassword: ')
        for size in ({'width':320,'height':568},{'width':800,'height':360}):
            page.set_viewport_size(size); box=d.bounding_box(); assert box and box['x']>=-1 and box['x']+box['width']<=size['width']+1 and box['height']<=size['height']+1
        assert not errors, errors
        browser.close()
        print('Chromium glass login UI fixture passed: actual logo, modal, masked input, visibility toggle, retry, single send, readiness, classic fallback and responsive layout.')
