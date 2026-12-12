"""Exercise the exact account/RC4 patch statements in sequence on fixtures."""
from pathlib import Path
import ast
p=Path(__file__).resolve().parents[1]/'scripts/patch-upstream.py'
s=p.read_text(); tree=ast.parse(s)
patches=[]
for node in tree.body:
 if isinstance(node,ast.Expr) and isinstance(node.value,ast.Call):
  call=node.value
  if isinstance(call.func,ast.Name) and call.func.id=='patch' and len(call.args)==2:
   try: path,pairs=map(ast.literal_eval,call.args)
   except (ValueError,TypeError): continue
   if path=='web/src/boot.ts' and any('BORZUX_SESSION_READY' in b or 'kw.user=1000' in b or 'createGlassLogin' in b for a,b in pairs): patches+=pairs
assert len(patches)==14, len(patches)
# Create a fixture from the old anchors, excluding those introduced by an
# earlier patch, and retain the sequence of patches from the real script.
fixture=''
for a,b in patches:
 if not any(a in earlier_new for earlier_old,earlier_new in patches[:patches.index((a,b))]):
  fixture += a+'\n'
for a,b in patches:
 assert fixture.count(a)==1, a
 fixture=fixture.replace(a,b)
assert fixture.index('bundle.cmdline;') < fixture.index('kw.user=1000')
assert '.split(/\\s+/)' in fixture
assert 'borzuxSessionReady || resumed' in fixture
assert 'BORZUX_SESSION_READY' in fixture
assert 'createGlassLogin(s => vm?.write(s))' in fixture
assert 'glassLogin?.isBlockingConsole()' in fixture
assert 'glassLogin?.feed(t)' in fixture
assert 'glassLogin?.stop()' in fixture
assert 'Finish Linux login before suspending' in fixture
assert 'borzux-auth-console' not in fixture
assert s.count('defaultUsers.get(vsock)?.primaryUid ? { user: 1000 }')==1
print('RC4 runtime routing, login modal, console gating and snapshot guard patch anchors passed.')
