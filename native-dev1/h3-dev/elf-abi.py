# SPDX-License-Identifier: MIT
"""Offline ELF classification, never an execution authorization."""
import struct

def classify(f):
    f.seek(0,2); size=f.tell(); f.seek(0)
    h=f.read(64)
    if len(h)!=64 or h[:7]!=b"\x7fELF\x02\x01\x01": return "unsupported"
    kind,machine,version=struct.unpack_from("<HHI",h,16)
    off=struct.unpack_from("<Q",h,32)[0]
    eh,ents,n=struct.unpack_from("<HHH",h,52)
    if machine!=183 or kind not in (2,3) or version!=1 or eh!=64 or ents!=56 or not 0<n<=1024 or off<64 or off+n*56>size: return "unsupported"
    interp=None; dynamic=False; load=False
    for i in range(n):
        f.seek(off+i*56)
        typ,flags,pos,va,pa,fs,ms,align=struct.unpack("<IIQQQQQQ",f.read(56))
        if pos+fs>size: return "unsupported"
        if typ==1:
            if fs>ms or flags&3==3: return "unsupported"
            load=True
        if typ==2: dynamic=True
        if typ==3:
            if interp is not None or not 2<=fs<=256: return "unsupported"
            f.seek(pos); raw=f.read(fs)
            if raw[-1:]!=b"\0" or b"\0" in raw[:-1]: return "unsupported"
            interp=raw[:-1]
    if not load: return "unsupported"
    if interp is None: return "no-interpreter" # includes shared objects; not proof of static execution
    if not dynamic: return "unsupported"
    return {b"/system/bin/linker64":"bionic",b"/lib/ld-linux-aarch64.so.1":"glibc",b"/lib/ld-musl-aarch64.so.1":"musl"}.get(interp,"unknown-interpreter")
