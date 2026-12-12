#!/usr/bin/env python3
"""Exercise the exact RC5 patch anchors and numeric budget expressions."""
import ast, json, subprocess
from pathlib import Path
root=Path(__file__).resolve().parents[1]
tree=ast.parse((root/'scripts/patch-upstream.py').read_text())
pairs=None
for node in tree.body:
 if isinstance(node,ast.Expr) and isinstance(node.value,ast.Call):
  call=node.value
  if isinstance(call.func,ast.Name) and call.func.id=='patch':
   try: path,p=map(ast.literal_eval,call.args)
   except (ValueError,TypeError): continue
   if path=='web/src/boot.ts' and any('const SUSPEND_COMMIT_MS = 20000;'==a for a,b in p): pairs=p
assert pairs and len(pairs)==4
fixture='\n'.join(a for a,b in pairs)
for a,b in pairs:
 assert fixture.count(a)==1
 fixture=fixture.replace(a,b)
assert 'commitTimeoutMs: borzuxCommitMs' in fixture
success=pairs[2][1].split('borzuxCommitMs = ')[1].split(';')[0]
failure=pairs[3][1].split('borzuxCommitMs = ')[1].split(';')[0]
js=f'''const assert=require('node:assert/strict');
let tSnap=0,tStored=1000,borzuxCommitMs=30000;
const ok=()=>({success}), fail=()=>({failure});
assert.equal(ok(),30000);tStored=25000;assert.equal(ok(),55000);tStored=100000;assert.equal(ok(),90000);
assert.equal(fail(),45000);borzuxCommitMs=85000;assert.equal(fail(),90000);
'''
subprocess.run(['node','-e',js],check=True)
assert '0.1.6-alpha' in (root/'scripts/import-system.py').read_text()
assert '0.1.6-alpha' in (root/'scripts/verify-apk.py').read_text()
assert "versionName '0.2.7-rc6-dev2'" in (root/'app/build.gradle').read_text()
assert 'versionCode 15' in (root/'app/build.gradle').read_text()
assert 'class="borzux-login-distro"' not in (root/'web-patches/borzux-auth.ts').read_text()
print('RC5 bounded commit budget and release contract fixtures passed.')
