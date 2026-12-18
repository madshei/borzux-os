# SPDX-License-Identifier: MIT
"""Measure Linux kernel/initramfs boot-to-ready and clean-shutdown on CI."""
import hashlib
import json
import os
import pathlib
import select
import socket
import statistics
import subprocess
import sys
import tempfile
import time

PIN = "1245bde3616020288f7ed6a823640c3207c58c67212287c139665141f95558aa"
READY = "BORZUX_H3_LINUX_OK"
FAIL = "BORZUX_H3_LINUX_FAIL"
CASES = (1, 2, 4)
REPEATS = 5

def qmp_read_line(sock, pending, timeout):
    deadline = time.monotonic() + timeout
    while b"\n" not in pending:
        remain = deadline - time.monotonic()
        if remain <= 0:
            raise TimeoutError("QMP line timeout")
        ready, _, _ = select.select([sock], [], [], remain)
        if not ready:
            raise TimeoutError("QMP line timeout")
        chunk = sock.recv(65536)
        if not chunk:
            raise RuntimeError("QMP disconnected")
        pending += chunk
    line, pending = pending.split(b"\n", 1)
    return json.loads(line), pending

def run_one(kernel, initrd, vcpus):
    with tempfile.TemporaryDirectory(prefix="bx-h3-boot-") as tmp:
        root = pathlib.Path(tmp)
        serial = root / "serial.log"
        qmp_path = root / "q"
        args = ["qemu-system-aarch64", "-no-user-config", "-nodefaults",
                "-machine", "virt", "-cpu", "cortex-a57", "-accel", "tcg,thread=multi",
                "-smp", str(vcpus), "-m", "512M", "-display", "none", "-monitor", "none",
                "-nic", "none", "-qmp", f"unix:{qmp_path},server=on,wait=off", "-S",
                "-serial", f"file:{serial}", "-action",
                "reboot=reset,shutdown=poweroff,panic=exit-failure",
                "-kernel", str(kernel), "-initrd", str(initrd),
                "-append", "console=ttyAMA0 rdinit=/init quiet panic=0"]
        with (root / "qemu.log").open("wb") as err:
            started = time.monotonic_ns()
            proc = subprocess.Popen(["/usr/bin/time", "-f", "BX_RSS_KIB %M", *args],
                                    stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
                                    stderr=err)
            sock = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
            try:
                deadline = time.monotonic() + 15
                while True:
                    if proc.poll() is not None:
                        raise RuntimeError("QEMU exited before QMP connected")
                    try:
                        sock.connect(str(qmp_path))
                        break
                    except (FileNotFoundError, ConnectionRefusedError):
                        if time.monotonic() >= deadline:
                            raise TimeoutError("QMP connect timeout")
                        time.sleep(0.01)
                pending = b""
                greeting, pending = qmp_read_line(sock, pending, 5)
                assert "QMP" in greeting
                sock.sendall(b'{"execute":"qmp_capabilities","id":"cap"}\r\n')
                try:
                    cap_response, pending = qmp_read_line(sock, pending, 5)
                    assert cap_response.get("id") == "cap" and "return" in cap_response
                except Exception as error:
                    time.sleep(0.05)
                    qemu_output = (root / "qemu.log").read_text(errors="replace")
                    raise RuntimeError(
                        f"QMP capability handshake failed; qemu_exit={proc.poll()}; "
                        f"qemu_log={qemu_output[-3000:]}"
                    ) from error
                cap = True
                boot_started = time.monotonic_ns()
                sock.sendall(b'{"execute":"cont","id":"boot"}\r\n')
                ready_ns = None
                console = ""
                serial_offset = 0
                qmp_events = []
                quit_sent = False
                end_deadline = time.monotonic() + 60
                while time.monotonic() < end_deadline:
                    if serial.exists():
                        with serial.open("rb") as log:
                            log.seek(serial_offset)
                            fresh_bytes = log.read()
                            serial_offset = log.tell()
                        fresh = fresh_bytes.decode(errors="replace")
                    else:
                        fresh = ""
                    if fresh:
                        console += fresh
                        if READY in console and ready_ns is None:
                            ready_ns = time.monotonic_ns() - boot_started
                    if FAIL in console or "Kernel panic" in console:
                        raise RuntimeError("Guest boot failed")
                    for line in pending.split(b"\n")[:-1]:
                        if not line.strip():
                            continue
                        event = json.loads(line)
                        if event.get("id") == "cap" and "return" in event:
                            cap = True
                        qmp_events.append(event)
                    if b"\n" in pending:
                        pending = pending.split(b"\n")[-1]
                    guest_shutdown = any(e.get("event") == "SHUTDOWN" and e.get("data", {}).get("guest") is True and e.get("data", {}).get("reason") == "guest-shutdown" for e in qmp_events)
                    if guest_shutdown and not quit_sent:
                        try:
                            sock.sendall(b'{"execute":"quit","id":"quit"}\r\n')
                        except (BrokenPipeError, ConnectionResetError):
                            # QEMU may close QMP immediately after clean guest shutdown.
                            pass
                        quit_sent = True
                    if proc.poll() is not None and cap and any(e.get("id") == "boot" and "return" in e for e in qmp_events) and guest_shutdown:
                        break
                    readable, _, _ = select.select([sock], [], [], 0.02)
                    if readable:
                        try:
                            chunk = sock.recv(65536)
                        except ConnectionResetError:
                            time.sleep(0.02)
                            continue
                        if not chunk:
                            time.sleep(0.02)
                            continue
                        pending += chunk
                if proc.poll() is None:
                    proc.kill()
                    proc.wait(timeout=5)
                    print("H3_BOOT_TIMEOUT", console[-4000:], qmp_events, (root / "qemu.log").read_text(errors="replace")[-2000:], flush=True)
                    raise TimeoutError("Guest did not shut down before deadline")
                duration = time.monotonic_ns() - started
                if pending.strip():
                    event = json.loads(pending)
                    if event.get("id") == "cap" and "return" in event:
                        cap = True
                    qmp_events.append(event)
                err.flush()
                qemu_output = (root / "qemu.log").read_text(errors="replace")
                rss_lines = [x for x in qemu_output.splitlines() if x.startswith("BX_RSS_KIB ")]
                shutdown = [e for e in qmp_events if e.get("event") == "SHUTDOWN"]
                assert proc.returncode == 0, f"QEMU exit {proc.returncode}: {qemu_output[-2000:]}"
                assert console.count(READY) == 1 and FAIL not in console
                assert ready_ns is not None and ready_ns > 0
                assert cap and any(e.get("id") == "boot" and "return" in e for e in qmp_events) and len(shutdown) == 1
                assert shutdown[0]["data"].get("guest") is True
                assert shutdown[0]["data"].get("reason") == "guest-shutdown"
                assert len(rss_lines) == 1
                rss = int(rss_lines[0].split()[1])
                assert rss > 0
                return {"ready_ns": ready_ns, "wall_ns": duration, "rss_kib": rss}
            finally:
                sock.close()
                if proc.poll() is None:
                    proc.kill()
                    proc.wait(timeout=5)

def main():
    kernel, initrd = (pathlib.Path(p).resolve() for p in sys.argv[1:3])
    with kernel.open("rb") as f:
        assert hashlib.file_digest(f, "sha256").hexdigest() == PIN
    print("H3_BOOT_HOST", json.dumps({
        "affinity_cpus": len(os.sched_getaffinity(0)),
        "cpu_max": pathlib.Path("/sys/fs/cgroup/cpu.max").read_text().strip()
                   if pathlib.Path("/sys/fs/cgroup/cpu.max").exists() else "unknown"
    }), flush=True)
    results = {str(n): [] for n in CASES}
    for i in range(REPEATS):
        order = list(CASES[i % len(CASES):]) + list(CASES[:i % len(CASES)])
        for n in order:
            row = run_one(kernel, initrd, n)
            results[str(n)].append(row)
            print("H3_BOOT_SAMPLE", json.dumps({"vcpus": n, **row}), flush=True)
    summary = {k: {"median_ready_ns": statistics.median(x["ready_ns"] for x in rows),
                   "range_ready_ns": [min(x["ready_ns"] for x in rows),
                                      max(x["ready_ns"] for x in rows)],
                   "median_wall_ns": statistics.median(x["wall_ns"] for x in rows),
                   "median_rss_kib": statistics.median(x["rss_kib"] for x in rows),
                   "samples": rows} for k, rows in results.items()}
    for row in summary.values():
        row["speedup_vs_1_vcpu"] = summary["1"]["median_ready_ns"] / row["median_ready_ns"]
    print("H3_BOOT_BENCHMARK_PASS", json.dumps(summary, sort_keys=True), flush=True)

if __name__ == "__main__":
    main()
