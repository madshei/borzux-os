# H3 Stage 8 — Performance and Stability

8.1 initial host baseline: CI 50303451983, all checksum and QMP checks passed. Five samples, 20 million dependent integer operations. Median native host 21.907 ms; TCG default 96.246 ms; single 135.368 ms; TB128 68.335 ms. High dispersion and different host/guest ISA mean no general speedup claim. No production settings changed.

8.2 follow-up: 200 million operations, ten rotated trials, default/single/TB64/TB128/TB256, per-process peak RSS and wall/guest time. Host CI only, not Android or WASM comparison. Require repeated evidence before selecting a setting.

Follow-up CI 50303995991 passed: default 575.783 ms / 255692 KiB; TB64 575.697 ms / 251132 KiB; TB128 575.090 ms / 251282 KiB; TB256 574.893 ms / 251192 KiB; single 575.735 ms / 255578 KiB. No meaningful CPU gain established. TB64 is a memory candidate only. WASM and Android regression jobs succeeded (50303995920, 50303995915). Stage 8.3 measures a fixed 64 MiB write/read workload at 256/512/768 MiB guest RAM, default versus TB64, five rotated trials. Host-only; no production change.

8.3 host memory CI 50305870196 passed. TB64 peak RSS medians 296456/300332/306532 KiB at 256/512/768 MiB guest RAM. Retain 512 MiB pending distro qualification. 8.4 compares buffered and direct host file IO with flushes enabled, five fresh disposable ext4 images per mode, 16 MiB verified payload, guest fsync and QMP shutdown, offline fsck and payload hash. Read timing includes guest cache and verification; not cold disk throughput. No production change.

8.4 host storage CI [50306425159](https://github.com/madshei/borzux-os/actions/runs/50306425159) passed at 640290cb88634efa2f1dd9aa87c89833a7c1a1a8. All five buffered and five direct runs passed QMP, guest payload validation, read-only offline fsck and independent payload SHA-256. Medians (ms; observed range in parentheses):

| Mode | Write + fsync | Cached read + verify | Total QEMU wall |
| --- | ---: | ---: | ---: |
| Buffered | 407.697 (393.078–426.430) | 89.875 (87.844–90.911) | 1677.046 (1632.213–1715.234) |
| Direct | 392.916 (363.318–406.717) | 87.724 (87.338–89.249) | 1622.158 (1594.350–1734.753) |

Direct host file IO reduced median write+sync time by 3.6% in this small sample, with overlapping ranges; not evidence for a general performance gain or Android storage behavior. Flushes remained enabled. H3 development CI 50306425055 and pinned WASM regression 50306424929 also passed. Keep existing production settings and user storage unchanged.

8.5 SMP and Multi-Core host baseline: four pinned pthread workers, each performing 50 million dependent integer operations with independently verified checksums (fixed total work of 200 million operations). Compare explicit MTTCG at 1/2/4 vCPUs and single-thread TCG controls at 2/4 vCPUs, five rotated trials per case. Same pinned ARM64 kernel, 512 MiB guest RAM, default TB cache, no NIC or disks. Each run verifies guest online/allowed CPU count, per-worker CPU affinity and checksum, exact QMP handshake and guest-originated shutdown. Report guest elapsed time, total host wall time, process peak RSS, range and scaling relative to 1 vCPU. Host affinity/cgroup capacity is logged; oversubscription can limit observed scaling. Native fixture and negative gate tests passed. CI [50316856984](https://github.com/madshei/borzux-os/actions/runs/50316856984), H3 Native/QEMU [50316856715](https://github.com/madshei/borzux-os/actions/runs/50316856715), and pinned WASM regression [50316856537](https://github.com/madshei/borzux-os/actions/runs/50316856537) all passed.

Results (five rotated samples per case; fixed 200M total guest operations):

| vCPU / TCG | Median guest time (ms) | Range (ms) | Peak RSS (KiB) | Speedup vs 1-vCPU multi |
| --- | ---: | ---: | ---: | ---: |
| 1 / multi | 643.221 | 640.311–643.965 | 258044 | 1.00x |
| 2 / multi | 322.004 | 309.034–328.796 | 262312 | 2.00x |
| 4 / multi | 243.005 | 240.879–254.202 | 268252 | 2.65x |
| 2 / single | 638.509 | 635.237–764.573 | 263260 | 1.01x |
| 4 / single | 582.840 | 581.946–587.146 | 268552 | 1.10x |

The CI runner exposed four CPUs to the job; cgroup CPU quota was unavailable. The 4-vCPU MTTCG case used the full observed runner affinity, and process RSS rose by about 10 MiB from 1 to 4 vCPUs. This supports SMP scaling for this CPU-bound fixture on this host, not a phone performance claim. Stage 8.5 host benchmark is complete. No Android/WASM performance comparison, physical-device qualification or production tuning was done; boot, thermal, stress and seven-distro work remain separate stages.

8.6 Boot Optimization measures time from each fresh QEMU process launch to the single guest PID 1 readiness marker on the pinned Linux ARM64 kernel + minimal initramfs fixture, at 1/2/4 vCPUs with TCG multi, five rotated runs each. Captures readiness latency, full process lifetime through QMP-verified guest shutdown, and peak RSS. The readiness marker follows Linux/aarch64 validation and a read-only sysfs mount; it does not represent distro shell, desktop or Android app readiness. Host CI only; host file cache is not cleared between samples. CI [50325800678](https://github.com/madshei/borzux-os/actions/runs/50325800678) passed at e069fc7acb30919e4626b2aa14de8fb067b53dcd with five samples per vCPU count. Boot-to-ready is measured from the QMP `cont` command; total QEMU wall time starts before process launch.

| vCPU / TCG | Median ready (ms) | Range (ms) | Median total wall (ms) | Median peak RSS (KiB) |
| --- | ---: | ---: | ---: | ---: |
| 1 / multi | 1174.374 | 1168.278–1181.289 | 1302.880 | 256152 |
| 2 / multi | 1510.358 | 1471.357–1540.048 | 1644.947 | 262128 |
| 4 / multi | 2108.615 | 2096.400–2166.332 | 2233.700 | 265660 |

In this minimal boot workload, 2 vCPUs took 28.6% longer and 4 vCPUs 79.6% longer than 1 vCPU to reach readiness; peak RSS also rose by about 9.3 MiB from 1 to 4 vCPUs. This fixture has no distro userspace and does not clear host file cache, so it is a host-only diagnostic rather than a device prediction. No production boot configuration changes.

## 8.7 Thermal & Battery observability

The isolated Android probe samples elapsed realtime, Android thermal status, power-save state, battery capacity, charge counter, current, battery temperature, voltage and plugged state at the beginning and end of its run. Missing sensors are reported as `UNAVAILABLE`.

The API 35 x86_64 emulator confirmed telemetry reporting in CI [50326247323](https://github.com/madshei/borzux-os/actions/runs/50326247323). The physical ARM64 probe report supplied by the user then passed on an ordinary Android API 31 `user` build (`native_abi=arm64-v8a`, `INSTRUMENTATION_CODE: -1`). The 36.951-second run reported `device_thermal_battery=PASS`, thermal status `NONE` at both snapshots, battery temperature 39.2°C at both snapshots, and a 5.532-second Debian QEMU boot.

| Battery observation | Start | End |
| --- | ---: | ---: |
| Capacity | 87% | 88% |
| Charge counter | 2675091 µAh | 2700260 µAh |
| Current | -2195311 µA | -2286131 µA |
| Voltage | 4405 mV | 4412 mV |
| Temperature | 39.2°C | 39.2°C |
| Plugged / power-save | 1 / false | 1 / false |

The report also passed the Linux guest marker, Debian persistence, ext4 persistence, storage isolation/lifecycle, QMP guest shutdown, native/JNI and memory permission checks. This closes the physical probe smoke gate for stages 8.7 and 8.10. The short run was performed while plugged in; it does not measure battery endurance or sustained thermal behavior.


## 8.8 Stress & Stability

A CI harness performs 20 fresh boots of the pinned, diskless ARM64 Linux fixture at one vCPU. Every boot must reach the unique ready marker, receive QMP capability and boot acknowledgements, shut down cleanly as a guest, exit QEMU with status 0, and produce a valid RSS sample. The workflow reports each sample and aggregate readiness/RSS ranges. CI [50325800721](https://github.com/madshei/borzux-os/actions/runs/50325800721) passed all 20 cycles with zero failures: median ready 1161.535 ms (range 1124.262–1209.623 ms), median peak RSS 256178 KiB (range 254012–256840 KiB), total 26.093 s. It exercises repeated lifecycle stability on a CI host; it is not a thermal soak or handset endurance test.


## 8.9 Seven-distro benchmark

The host CI bench now records actual QEMU wall time for each verified persistence write/read boot (Debian records its read-only shell boot). It reuses the Stage 7 pinned EROFS artifacts, exact digest checks, ext4 `e2fsck`, sibling isolation checks and clean guest QMP shutdown. CI [50324930976](https://github.com/madshei/borzux-os/actions/runs/50324930976) passed Debian plus the six pinned distro fixtures. One write/read pair was measured per distro on that host; values are samples, not medians.

| Distro | Write boot (ms) | Read boot (ms) |
| --- | ---: | ---: |
| Debian | 2416.169 | — |
| Alpine | 1628.251 | 1509.022 |
| Kali | 4012.973 | 3581.293 |
| Ubuntu | 4033.168 | 3545.328 |
| Arch Linux | 3420.828 | 3031.727 |
| Fedora | 4341.316 | 3053.260 |
| Void | 4084.980 | 3729.693 |

These are host-specific timing observations; no handset speed claim follows.


## 8.10 Final CI & Physical Test

The final reusable workflow [50326247323](https://github.com/madshei/borzux-os/actions/runs/50326247323) passed native/Android regression, QEMU Android source builds and seven guest boots, the 20-cycle stability check, and all seven distro jobs. It emitted `H3_STAGE8_AUTOMATED_FINAL_CI_PASS`. The user-provided physical ARM64 API 31 probe report also passed, including Debian persistence and clean QMP shutdown; this completes the planned Stage 8.10 CI and physical smoke gates.

The run retained `borzux-h3-arm64-phone-probe` and `borzux-h3-arm64-corresponding-source` artifacts. No production settings or release status were changed. The single short, plugged-in phone run is an observational qualification and makes no endurance claim.
