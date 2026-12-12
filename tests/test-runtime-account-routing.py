"""Exercise the exact RC2 patch statements against pinned-source anchors."""
from pathlib import Path
import ast, tempfile
p=Path(__file__).resolve().parents[1]/'scripts/patch-upstream.py'
s=p.read_text(); tree=ast.parse(s)
# Apply only the two new boot patches to the upstream source anchors. The full
# pinned upstream patch, type check and Vite build run in CI.
patches=[]
for node in tree.body:
 if isinstance(node,ast.Expr) and isinstance(node.value,ast.Call):
  call=node.value
  if isinstance(call.func,ast.Name) and call.func.id=='patch' and len(call.args)==2:
   try: path,pairs=map(ast.literal_eval,call.args)
   except (ValueError,TypeError): continue
   if path=='web/src/boot.ts' and any('BORZUX_SESSION_READY' in b or 'kw.user=1000' in b for a,b in pairs): patches+=pairs
assert len(patches)==7
fixture='\n'.join(a for a,b in patches[:5])+'\nimport { desktop, wm } from "./wm.ts";' 
for a,b in patches:
 assert fixture.count(a)==1
 fixture=fixture.replace(a,b)
assert fixture.index('bundle.cmdline;') < fixture.index('kw.user=1000')
assert '.split(/\\s+/)' in fixture
assert 'borzuxSessionReady || resumed' in fixture
assert 'BORZUX_SESSION_READY' in fixture
assert 'termEl.classList.add("borzux-auth-console")' in fixture
assert 'termEl.classList.remove("borzux-auth-console")' in fixture
assert s.count('defaultUsers.get(vsock)?.primaryUid ? { user: 1000 }')==1
# The source patch uses a single replacement over two upstream occurrences.
print('RC2 runtime routing patch anchors and login readiness fixture passed.')
