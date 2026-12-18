# H3 Stage 8 — Performance and Stability

8.1 initial host baseline: CI 50303451983, all checksum and QMP checks passed. Five samples, 20 million dependent integer operations. Median native host 21.907 ms; TCG default 96.246 ms; single 135.368 ms; TB128 68.335 ms. High dispersion and different host/guest ISA mean no general speedup claim. No production settings changed.

8.2 follow-up: 200 million operations, ten rotated trials, default/single/TB64/TB128/TB256, per-process peak RSS and wall/guest time. Host CI only, not Android or WASM comparison. Require repeated evidence before selecting a setting.
