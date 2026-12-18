# SPDX-License-Identifier: MIT
"""Repeat fresh, diskless Linux boots to detect lifecycle and stability failures."""
import importlib.util
import json
import pathlib
import statistics
import sys
import time

bench_path = pathlib.Path(__file__).with_name("boot-bench.py")
spec = importlib.util.spec_from_file_location("h3_boot_bench", bench_path)
bench = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bench)

def main():
    kernel, initrd = (pathlib.Path(p).resolve() for p in sys.argv[1:3])
    repeats = int(sys.argv[3]) if len(sys.argv) > 3 else 20
    assert 20 <= repeats <= 40, "repeat count must be between 20 and 40"
    rows = []
    overall = time.monotonic_ns()
    for index in range(repeats):
        row = bench.run_one(kernel, initrd, 1)
        rows.append(row)
        print("H3_STABILITY_SAMPLE", json.dumps({"index": index + 1, **row}), flush=True)
    total = time.monotonic_ns() - overall
    ready = [row["ready_ns"] for row in rows]
    rss = [row["rss_kib"] for row in rows]
    summary = {"repeats": repeats, "successes": len(rows), "failures": 0,
        "median_ready_ns": statistics.median(ready),
        "range_ready_ns": [min(ready), max(ready)], "max_ready_ns": max(ready),
        "median_rss_kib": statistics.median(rss),
        "range_rss_kib": [min(rss), max(rss)], "total_wall_ns": total}
    print("H3_STABILITY_PASS", json.dumps(summary, sort_keys=True), flush=True)

if __name__ == "__main__":
    main()
