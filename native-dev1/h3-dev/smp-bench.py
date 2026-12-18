# SPDX-License-Identifier: MIT
"""Fixed total CPU work, isolated QEMU host benchmark; no release tuning."""
import hashlib
import json
import os
import pathlib
import re
import statistics
import subprocess
import sys
import tempfile
import time

PIN = "1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa"
MOD = 2**32
WORKERS = 4
ITERATIONS = 50_000_000
CASES = [(1, "multi"), (2, "multi"), (4, "multi"), (2, "single"), (4, "single")]

def expected(seed, count=ITERATIONS):
    # Exponentiate the affine recurrence modulo 2**32.
    a, b = 1664525, 1013904223
    x = seed
    while count:
        if count & 1:
            x = (a*x + b) % MOD
        a, b = a*a % MOD, (a*b + b) % MOD
        count >>= 1
    return x

def verify_console(output, vcpus=None):
    lines = output.splitlines()
    assert lines.count("BORZUX_H3_SMP_OK") == 1
    assert "BORZUX_H3_SMP_FAIL" not in lines
    stats = re.findall(r"^BX_SMP (\d+) (\d+) (\d+)$", output, re.M)
    assert len(stats) == 1
    online, allowed, elapsed = map(int, stats[0])
    assert online >= allowed > 0 and elapsed > 0
    if vcpus is not None:
        assert online == allowed == vcpus
    rows = [tuple(map(int, row)) for row in
            re.findall(r"^BX_WORKER (\d+) (\d+) (\d+)$", output, re.M)]
    assert len(rows) == WORKERS and sorted(i for i, _, _ in rows) == list(range(WORKERS))
    for i, cpu, checksum in rows:
        assert checksum == expected(i + 1)
        if vcpus is not None:
            assert cpu == i % vcpus
    assert len({cpu for _, cpu, _ in rows}) == min(WORKERS, allowed)
    return elapsed

def verify_qmp(output):
    events = [json.loads(line) for line in output.splitlines() if line.strip()]
    assert not any("error" in e or e.get("event") in ("RESET", "GUEST_PANICKED") for e in events)
    assert all(sum(e.get("id") == i and "return" in e for e in events) == 1
               for i in ("cap", "boot"))
    shutdown = [e for e in events if e.get("event") == "SHUTDOWN"]
    assert len(shutdown) == 1
    assert shutdown[0]["data"]["guest"] is True
    assert shutdown[0]["data"]["reason"] == "guest-shutdown"

def measure(kernel, initrd, vcpus, mode):
    args = ["qemu-system-aarch64", "-no-user-config", "-nodefaults",
            "-machine", "virt", "-cpu", "cortex-a57", "-accel", f"tcg,thread={mode}",
            "-smp", str(vcpus), "-m", "512M", "-display", "none", "-monitor", "none",
            "-nic", "none", "-qmp", "stdio", "-serial", "file:/proc/self/fd/2",
            "-S", "-action", "reboot=reset,shutdown=poweroff,panic=exit-failure",
            "-kernel", str(kernel), "-initrd", str(initrd),
            "-append", "console=ttyAMA0 rdinit=/init quiet panic=0"]
    with tempfile.TemporaryFile() as inp:
        inp.write(b'{"execute":"qmp_capabilities","id":"cap"}\n{"execute":"cont","id":"boot"}\n')
        inp.seek(0)
        start = time.monotonic_ns()
        p = subprocess.run(["/usr/bin/time", "-f", "BX_RSS_KIB %M", *args],
                           stdin=inp, capture_output=True, timeout=180)
        wall = time.monotonic_ns() - start
    console = p.stderr.decode(errors="replace").replace("\r\n", "\n")
    print(console[-4000:], flush=True)
    p.check_returncode()
    elapsed = verify_console(console, vcpus)
    verify_qmp(p.stdout.decode())
    rss = re.findall(r"^BX_RSS_KIB (\d+)$", console, re.M)
    assert len(rss) == 1 and int(rss[0]) > 0
    return {"guest_ns": elapsed, "wall_ns": wall, "rss_kib": int(rss[0])}

def main():
    kernel, initrd = (pathlib.Path(p).resolve() for p in sys.argv[1:3])
    with kernel.open("rb") as f:
        assert hashlib.file_digest(f, "sha256").hexdigest() == PIN
    host_cpus = len(os.sched_getaffinity(0))
    print("H3_SMP_HOST", json.dumps({"affinity_cpus": host_cpus,
          "cpu_max": pathlib.Path("/sys/fs/cgroup/cpu.max").read_text().strip()
          if pathlib.Path("/sys/fs/cgroup/cpu.max").exists() else "unknown"}), flush=True)
    results = {f"{v}-{m}": [] for v, m in CASES}
    for i in range(5):
        for v, m in CASES[i:] + CASES[:i]:
            row = measure(kernel, initrd, v, m)
            results[f"{v}-{m}"].append(row)
            print("H3_SMP_SAMPLE", json.dumps({"vcpus": v, "tcg": m, **row}), flush=True)
    summary = {k: {"median_guest_ns": statistics.median(r["guest_ns"] for r in rows),
                   "median_wall_ns": statistics.median(r["wall_ns"] for r in rows),
                   "median_rss_kib": statistics.median(r["rss_kib"] for r in rows),
                   "min_guest_ns": min(r["guest_ns"] for r in rows),
                   "max_guest_ns": max(r["guest_ns"] for r in rows),
                   "samples": rows} for k, rows in results.items()}
    for row in summary.values():
        row["speedup_vs_1_multi"] = summary["1-multi"]["median_guest_ns"] / row["median_guest_ns"]
    print("H3_SMP_BENCHMARK_PASS", json.dumps(summary, sort_keys=True), flush=True)

if __name__ == "__main__":
    main()
