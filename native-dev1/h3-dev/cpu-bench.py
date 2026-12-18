# SPDX-License-Identifier: MIT
import hashlib,json,pathlib,re,statistics,subprocess,sys,time,tempfile
kernel,initrd,native=map(pathlib.Path,sys.argv[1:4])
assert hashlib.sha256(kernel.read_bytes()).hexdigest()=="1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa"
expected=1
for _ in range(200000000): expected=(expected*1664525+1013904223)&0xffffffff
def measure(args,guest):
    start=time.monotonic_ns()
    with tempfile.TemporaryFile() as inp:
        inp.write(b'{"execute":"qmp_capabilities","id":"cap"}\n{"execute":"cont","id":"boot"}\n');inp.seek(0)
        p=subprocess.run(["/usr/bin/time","-f","BX_RSS_KIB %M",*args],stdin=inp,capture_output=True,timeout=180,check=True)
    wall=time.monotonic_ns()-start
    output=p.stderr if guest else p.stdout
    matches=re.findall(rb"^BX_CPU_BENCH (\d+) (\d+)\r?$",output,re.M)
    assert len(matches)==1
    checksum,elapsed=map(int,matches[0])
    assert checksum==expected and elapsed>0
    if guest:
        events=[json.loads(line) for line in p.stdout.splitlines() if line.strip()]
        assert not any("error" in e or e.get("event") in ("RESET","GUEST_PANICKED") for e in events)
        assert all(sum(e.get("id")==i and "return" in e for e in events)==1 for i in ("cap","boot"))
        shutdown=[e for e in events if e.get("event")=="SHUTDOWN"]
        assert len(shutdown)==1 and shutdown[0]["data"]["guest"] is True and shutdown[0]["data"]["reason"]=="guest-shutdown"
    rss=re.findall(rb"^BX_RSS_KIB (\d+)$",p.stderr,re.M)
    assert len(rss)==1 and int(rss[0])>0
    return {"guest_ns":elapsed,"wall_ns":wall,"checksum":checksum,"rss_kib":int(rss[0])}
base=["qemu-system-aarch64","-no-user-config","-nodefaults","-machine","virt","-cpu","cortex-a57","-smp","1","-m","512M","-display","none","-monitor","none","-nic","none","-qmp","stdio","-serial","file:/proc/self/fd/2","-S","-action","reboot=reset,shutdown=poweroff,panic=exit-failure","-kernel",str(kernel),"-initrd",str(initrd),"-append","console=ttyAMA0 rdinit=/init quiet panic=0"]
cases={"host_native":[str(native.resolve())],"tcg_default":base+["-accel","tcg"],"tcg_single":base+["-accel","tcg,thread=single"],"tcg_tb64":base+["-accel","tcg,tb-size=64"],"tcg_tb128":base+["-accel","tcg,tb-size=128"],"tcg_tb256":base+["-accel","tcg,tb-size=256"]}
results={k:[] for k in cases}
for i in range(10):
    for k in list(cases)[i%len(cases):]+list(cases)[:i%len(cases)]:
        row=measure(cases[k],k!="host_native");results[k].append(row);print(k,row,flush=True)
summary={k:{"median_guest_ns":statistics.median(r["guest_ns"] for r in rows),"median_wall_ns":statistics.median(r["wall_ns"] for r in rows),"median_rss_kib":statistics.median(r["rss_kib"] for r in rows),"min_guest_ns":min(r["guest_ns"] for r in rows),"max_guest_ns":max(r["guest_ns"] for r in rows),"samples":rows} for k,rows in results.items()}
print("H3_CPU_BENCHMARK_PASS",json.dumps(summary,sort_keys=True))
