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

## Build 102 evidence and Build 103 experiment

Same ARM64 runner native DOM/stream/repeat: 0.048/0.040/0.049 s.
WASM with profiler off: 1.575/1.377/1.406 s. This is whole execution-path
cost, not a measurement of WebAssembly alone.
Pinned kernel js/core/jit.ts already exposes KW_JIT_CHAIN and KW_JIT_V2.
The A64 emitter supports compiled region chaining and optional region module
format v2. Test the existing mechanisms before inventing a new optimization.
Build 103 adds separate fresh-process runs of chain off, v2 with chain requested,
and v2 without chain, on the same ARM64 runner. Tail-call validation is logged;
requested chaining is not proof of effective kernel chaining. Compare guest
real time and correctness, not host compile time alone. No production default
or kernel pin is changed. Stats-only kernel and exact symbol resolution remain
separate work if these experiments do not establish a useful candidate.

## Build 103 result / Build 104
Profiler-off DOM/stream/warm totals: default 4.303 s, no-chain 4.602 s, v2 4.924 s, v2-no-chain 5.306 s. Keep defaults. Build 104 resolves Android libxml2 sample offsets against executable PT_LOAD mappings of the pinned Fedora ELF; gaps without containing function symbols remain unresolved. No production speedup claimed. Next candidate must be based on measured execution evidence.

## Build 105 consolidated qualification
Fix resolver test import (hyphenated filename). Add seven-distro four-mode matrix on disposable CI disks: UP online, SMP offline, SMP online, UP offline; signed package-manager installation, secondary account and access checks, persistence, disk isolation and clean shutdown. Existing tests remain mandatory. No production JIT change: Build 103 did not establish a faster candidate. H2.2 remains open until matrix, Android and performance acceptance evidence are reviewed; a CI pass alone is not Android qualification. Do not remove existing user data.
