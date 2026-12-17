#!/usr/bin/env python3
"""Resolve file offsets from readelf -lW -Ws, without guessing stripped symbols."""
import re
import sys

def resolve(report, offsets):
    segments = []
    symbols = []
    for line in report.splitlines():
        p = line.split()
        if p and p[0] == "LOAD" and len(p) >= 8 and "E" in p[6:-1]:
            segments.append((int(p[1],16), int(p[2],16), int(p[4],16)))
        if len(p)>=8 and re.fullmatch(r"\d+:",p[0]) and p[3]=="FUNC" and p[6]!="UND":
            addr, size = int(p[1],16), int(p[2])
            if size: symbols.append((addr,size,p[7]))
    if not segments: raise ValueError("no executable PT_LOAD")
    for off in offsets:
        matches = [va+off-base for base,va,size in segments if base<=off<base+size]
        if len(matches)!=1:
            yield f"{off:#x} unresolved mapping"
            continue
        va=matches[0]
        hits=sorted((size,addr,name) for addr,size,name in symbols if addr<=va<addr+size)
        if hits:
            _,addr,name=hits[0]
            yield f"{off:#x} ELF_VA={va:#x} {name}+{va-addr:#x}"
        else: yield f"{off:#x} ELF_VA={va:#x} unresolved (no containing function)"
if __name__=="__main__":
    with open(sys.argv[1]) as f: report=f.read()
    print("\n".join(resolve(report,[int(x,0) for x in sys.argv[2:]])))
