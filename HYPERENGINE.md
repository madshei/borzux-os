# Borzux HyperEngine — Core First. Graphics Later.

Headless-first development branch; desktop RC3 stays on v0.3.0-final. This initial branch separates graphics integration gates from core tests; it does not yet remove graphics assets or Android desktop UI. No claim of multi-engine support until real backends pass integration tests.

## Milestones
- H0: stable headless V8/WASM baseline, independent kernel and signed APT, persistence, network, shutdown.
- H1: versioned engine registry, lifecycle, capability probing, explicit network policy, per-engine resource limits, CLI.
- H2: distro management (Debian, Alpine, Arch Linux ARM, Fedora, Kali, Void, Ubuntu last).
- H3: benchmark native execution and QEMU TCG; add adapters only with actual guest boot and isolation.
- H4: KVM/AVF where Android permissions permit; PRoot and binary translation as distinct workload modes.
- H5: multi-engine scheduler, capability selection and safe isolated disks; no implicit disk migration.
- H6: stable headless platform; separate graphics and audio work afterwards.

## Acceptance
No WebView or root required for baseline. Never weaken signature, storage or shutdown tests. No fake availability for planned backends. Preserve signing keys, application data and historical branches. The current kernel source is pinned in the Borzux fork; existing System 0.1.6 binary remains transitional until independent kernel integration is proven.

Engine registry API version 1 is an initial JavaScript contract; not yet wired to Android UI. Adapter unit tests use a fixture. Headless integration currently exercises the real existing runtime directly. Next: wire adapter into real host and provide CLI, remove desktop dependencies and add real guest lifecycle tests.

In loving memory of my brother.

Headless package management uses Debian's actual CLI (APT/dpkg). Desktop package transaction integration is deferred to the graphics workstream; the known failure remains reproducible with BORZUX_HEADLESS=1 BORZUX_LEGACY_TRANSACTIONS=1 TEST_APT=1. The headless gate requires fresh installation, clean audit, executable verification, simulated rejection and package persistence across reboot. See HYPERENGINE-TEST-REPORT.md.

## H1 integration
H0 baseline: f8a667e3e41020877c57b575209ee4a4febfcc3f, CI 49740873531 success; archived branch hyperengine-h0-baseline. H1 wires the versioned registry into the packaged host bundle, Android boot entry point and real guest integration checks. Existing bx UI bridge remains for backwards compatibility. Tests check discovery, unknown engine rejection, duplicate guest refusal, console, sync, status, clean shutdown and damaged disk rejection. No QEMU/KVM backend is registered until implemented. The sync entry point is only for synchronous adapters; async backends must use the async registry. CI pending. No device validation yet.
