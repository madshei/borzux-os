# H2.2 XML performance comparison

Android Build 99, M2007J3SG, Android 12, Node 26.10.0, V8 14.6.202.34,
UP, 2048 MiB, offline, JIT auto, instruction profiling enabled.
Fixture: 7,188,133 bytes, SHA-256
a2044eee1217e631211b2f942ca48831f32da69c285b8810b6490e4d5e7d5e45.

| Stage | Android seconds |
| --- | ---: |
| Bash fixture generation | 15.777 |
| DOM first | 5.621 |
| Streaming | 4.826 |
| DOM repeat | 5.795 |

Warm DOM diagnostic interval: 791 additional instruction samples (541 libxml2,
248 libc, 2 loader), 44 new JIT compilations, 51.828 ms direct compile time,
no additional disk read/write bytes, no dropped samples. The interval includes
shell/diagnostic overhead; instruction samples are not a CPU time profile.
No causal claim about JIT quality follows from these counters alone.

Build 100 requires identical fixture hash/size, active profiler and successful
xmllint DOM/stream/DOM runs in existing x86_64-host WASM CI. Each stage emits
guest time plus host elapsed and before/after diagnostics. Existing DNF,
persistence, offline, SMP, signing and migration checks remain intact.

The first DOM run is first parser invocation on the generated fixture, not a
guaranteed cold filesystem cache. CI vs phone is not a controlled hardware
comparison. Native ARM64 reference on the same hardware, profiler-off control,
real metadata scaling and ELF symbol resolution remain future experiments.
