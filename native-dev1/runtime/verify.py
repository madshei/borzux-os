from pathlib import Path
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
    names=apk.namelist()
    for asset in ('shell.bin','distro-catalog.json','kernel.wasm','host.cjs','cpu.cjs','smp.wasm','data8.bin','data16.bin'):
        with apk.open('assets/'+asset) as a, (Path('app/src/main/assets')/asset).open('rb') as b:
            while True:
                x,y=a.read(1048576),b.read(1048576)
                assert x==y, asset
                if not x: break
    assert not any(n.endswith('.erofs') for n in names), 'RootFS bundled in core APK'
    assert not any(n in names for n in ('assets/desktop.bin','assets/aurora.png','assets/apps.tsv'))
    assert any(n.startswith('lib/arm64-v8a/') and 'javet' in n and n.endswith('.so') for n in names)
    assert not any(n.endswith(('.html','.htm')) or n.startswith('assets/runtime/') for n in names)
    for n in names:
        if n.startswith('classes') and n.endswith('.dex'):
            dex=apk.read(n)
            assert b'Landroid/webkit/WebView;' not in dex, 'WebView reference in DEX'
            for cls in (b'DesktopHome;',b'GraphicalDisplay;',b'WorkspaceView;',b'Glass;'):
                assert b'Ldev/borzux/lab/'+cls not in dex, 'Desktop class present: '+str(cls)
print('Verified native ARM64 runtime, host, UP and SMP kernels and external distro catalog with no WebView references.')
