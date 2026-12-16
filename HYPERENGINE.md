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

## Headless Android preview
The application now uses a terminal-only Activity. Removed desktop classes, X11 bridge, graphics asset generators, app catalog, graphical integration tests and desktop runtime disk from this branch. The guest receives a small shell-only bootstrap disk at /dev/wdc to retain current terminal initialization and account compatibility. Kernel configuration does not expose a guest display or GPU; CI verifies this and the absence of framebuffer/DRM nodes. Native Android terminal drawing, accessibility and app icon remain necessary for interactive use. The pinned transitional kernel and Debian base may still contain dormant graphics drivers or libraries; they have not been rebuilt or purged here. No user files or installed packages are deleted. The desktop branch remains unchanged. Preview package ID remains dev.borzux.lab.preview030, so it is separate from main but may update an older preview with the same signing key. Version 0.3.0-h1-headless, code 20. CI and device tests pending.

## H1 independent integration and device baseline
Build 68 bfd6e7e7427d632b667d517023c41a4aeb59b5da archived on hyperengine-h1-build68. Owner Android 12 M2007J3SG test: SMP2 1024 MiB, boot 1680 ms, PSS 406–408 MiB, idle sample CPU 7%, guest used 35 MiB, APT_OK and HEADLESS_OK, clean read-only EXT4 shutdown and h1-test.txt persistence after boot. Short sampling, not leak or long-duration proof. Kernel CI 49745851033 and System CI 49745911324 succeeded. Pin kernel 5164cd981975274d0a8d585191bad15662a5eaa9 and exact System artifact 16976005154, whole archive SHA256 8f6eb5304f12e693187318abb5d4c716a298edf7d363d4142298ae85574c0b56 (upload log). Archive hash authenticates all extracted bytes; WASM magic checked. Prior artifact no longer used. Integration CI pending. Future graphical phase uses optional Xfce with Borzux GTK/XFWM theme; no desktop-from-scratch, no mandatory desktop in headless.

## Build 69 device sample
Owner reported Android 12, 6 vCPU, 1024 MiB configured, 949 MiB visible, 50 MiB used, 388 MiB PSS, 7% CPU, 1156 ms runtime ready, disk sync acknowledged, no display/GPU. uname retains upstream reproducible Linux tree stamp. Not a controlled comparison. H1 APK and artifact names now include stage and CI run number. No kernel artifact change in this naming revision.

## H2 preview
Selectable Debian and experimental Alpine using pinned System 0.1.7 base images. Debian keeps data.ext4; Alpine uses data-alpine.ext4. Alpine uses raw shell output (not Debian Zsh/PAM setup); authentication and Android usability still need qualification. Other distributions intentionally rejected until compatible. H2 not complete.

H2 CI 49764701148: all Debian regression tests and six engine unit tests passed; Alpine failed before boot because the host unconditionally opened Debian shell.bin. Fix: only attach/read shell bootstrap for Debian. Alpine regression intentionally stages no shell.bin. Pending CI.

Build 72 (49767565195): Debian regression passed; Alpine reached its actual interactive prompt `~ ⇒ `, then readiness timed out because the host only recognized # and $. Include the Alpine arrow prompt in readiness and idle detection. No tests removed. Pending CI.

CI 49769378525: Alpine still reached prompt but raw-tail matcher timed out. Use normalized terminal current line for readiness/idle (including ANSI/OSC fixture), use incremental raw output on Android Alpine, and wait for idle between persistence commands. Timeout now includes status and escaped output. CI pending.

H2 network policy: direct networking defaults to enabled for fresh preferences; previously saved explicit offline settings remain unchanged. Engine API still requires explicit network policy. Offline CI coverage stays enabled.

H2 four-distro preview: Kali and Ubuntu offline/online SDK qualification passed in System CI 49778056198. Pin their artifact ZIPs and branded Alpine 49777133456; separate all four data disks. Android Runtime test matrix checks actual boot, package-manager executable, file persistence and clean halt. Qualification images have temporary passwordless sudo and are not release-certified. Existing Debian/Alpine data preserved. Network default on. Pending Android CI/device validation.

CI 49782584322: Debian and branded Alpine passed; Kali booted to Bash but readiness never set. Root cause: native-console processing was still gated on distro==='alpine', despite other distros selecting that path. Central sessionStrategy now governs bootstrap, raw terminal transport, readiness and idle consistently. Added strategy coverage for all four distros. This is a shared-console fix; explicit guest readiness/idle protocol remains future hardening, not implemented here.

CI 49784762575: Kali boot, native console, APT version and write/read all passed. Shutdown failed with sudo: poweroff: command not found, and hostname resolution warning. Use the existing distro lifecycle entry point /usr/local/sbin/poweroff explicitly in app and tests, avoiding sudo secure_path differences without forcing VM shutdown. System image builder separately fixes hostname/hosts and secure_path (b153407e); OS still pins previous qualified images until new artifacts pass and are pinned. CI pending.

H2 Arch preview: System CI 49796253681 passed signed rootfs, online/offline boot and pacman transaction. Pin Arch artifact 16997034650, corrected Kali/Ubuntu from 49787352361. Preserve existing disk names; Arch uses data-archlinux.ext4. Full Arch image (~1.28 GiB compressed ZIP) retained for this preview without untested package pruning. Stream extraction and APK comparisons to bound memory. Pending Android CI and device tests.
