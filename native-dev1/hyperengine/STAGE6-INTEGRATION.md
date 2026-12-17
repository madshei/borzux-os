# H3 Stage 6 — HyperEngine integration

Status: IN PROGRESS. Stage 5 evidence: commit f0e2ac72d8fc042fe078a0134914380a90ee8659.

1. Review the existing JS API and Android session bridge.
2. Add shared coordinator, explicit development-only admission and session ownership.
3. Attach real Android Native/QEMU runners to a common lifecycle contract.
4. Qualify capability detection, termination and QMP shutdown evidence.
5. Exercise the real WASM baseline and Android integration; review and deliver an isolated test APK with matching source.
6. Obtain a device report only when the integrated path introduces a new test hypothesis.

No automatic fallback or disk migration, no kernel/system pin changes.
The WASM API v1 synchronous entry point is preserved. Native is a trusted
Android executable backend, not a Linux/glibc executable loader. QEMU currently
boots a fixed diskless guest. Full distributions/persistence belong to Stage 7.
A stop request is not proof of process death or guest poweroff.

Delivery: verified APK and corresponding-source links, explicit installation
and testing instructions. GitHub Actions artifacts are ZIP containers, not
direct APK downloads. No fabricated download URL, no production key publication,
no production release or migration.
