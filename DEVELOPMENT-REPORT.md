# Borzux OS engineering journal

## 2026-12-16 05:50 UTC · RC3 baseline

Repository madshei/borzux-os, v0.3.0-final. A clean single-branch clone and git log confirmed 8da5698ffb941ce21efe0b5c026ca71daf76d2dc (RC2, Android code 18). git ls-remote confirmed madshei/borzux-system v0.1.6-alpha at 67d8fd8fecac10bfda7469493bb8e260859a5a39. GitHub returned success for the push workflows on both commits. Baseline runs [Android](https://github.com/madshei/borzux-os/actions/runs/49643326156) and [System](https://github.com/madshei/borzux-system/actions/runs/48981794190). Initial sandbox clone failed connecting to proxy; authorized network clone succeeded.

Inspected RELEASE-GATES.md, Android workflow, app Gradle file, DesktopHome, WorkspaceView, MainActivity, runtime desktop/launcher/windows/shell scripts, image generator, interactive bridge, task protocol and check scripts. Native Java, Javet 6.0.2, ARM64 and System artifact 16619926008 are configured. Launcher uses executable presence, installer retains only the last 4096 characters, and the window list follows two child processes. The first Terminator configuration error is unknown. Historical device performance samples had different workloads.

| Milestone | Feature group | Baseline / acceptance work |
|---|---|---|
| RC3 | Shared authenticated X11, desktop entries, window manager, D-Bus, terminal clients, dynamic drawer | Partial shared display. General launch and window identity pending |
| RC3 | IME, key chords, physical input, Unicode and clipboard | Keys fallback. Direct input pending |
| RC3 | Package states, transaction serialization, IDs, logs, repair, space checks, dependency planning | Partial. Verify Terminator with audit, check and status |
| RC3 | Download phases, rate, queue, history, recovery, native cards | RC2 progress UI rejected |
| RC3 | Floating resource monitors, process table, PID-safe CPU samples, memory, disk and network | Full pages, RSS ranking |
| RC3 | Catalog and availability | 12 suggestions, ARM64 validation pending |
| RC3 | Terminal controls, offline boot, SMP, signed APT, persistence, native APK and lint | Baseline CI success. Regression pending |
| RC4 | Liquid Glass, personalization, app drawer, advanced window controls, animations, reduced motion and notifications | Pending RC3 |
| RC4 | Adaptive framebuffer, external display, landscape and TV input | Pending RC3 |
| Final | Controlled performance, security, upgrades, storage recovery, App Center, graphical compatibility and automated acceptance | Pending RC4 |
| Final | Signing, artifact verification, checksums, docs, release, owner device acceptance | Pending automated gates |
| Later | Debian then Alpine, Arch, Fedora, Kali, Void, Ubuntu machines, distro adapters, system images, DE selection, independent kernel, audio and multi-VM | Future milestones |

No new build, APK inspection or device result at baseline.
