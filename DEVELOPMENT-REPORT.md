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

## 2026-12-16 05:55 UTC · RC3 desktop foundation and package discovery

Baseline journal d0ec978 pushed. Implementation [9690ce3](https://github.com/madshei/borzux-os/commit/9690ce3) pushed. Changes in runtime/{desktop-entries.py,desktop.py,windows.pl,launcher.pl,interactive.mjs,tasks.mjs,check*.mjs}, DesktopHome, MainActivity, app/build.gradle and android.yml. GIO enumerates desktop IDs and launches as the ordinary user, Openbox and wmctrl expose EWMH windows, and the terminal inherits the session environment. Xvfb uses a private authorization file, no TCP listener and no reset after the final window closes. Package inventory uses dpkg-query. The GUI has a generic icon fallback. Added a unit test covering user overrides, Hidden, NoDisplay, TryExec, unknown entry launch. Added a guest integration scenario for a previously unknown xmessage entry, Mousepad and XTerm, independent focus, input and close.

Local PASS: /usr/bin/python3 native-dev1/tests/test_entries.py (Ran 1 test, OK), node --check native-dev1/runtime/check-windows.mjs, perl -c native-dev1/runtime/launcher.pl (syntax OK).
[CI 58](https://github.com/madshei/borzux-os/actions/runs/49730084325) FAIL: Gradle could not fetch javet-node-android:6.0.2 POM; Maven Central returned HTTP 429 before Java compilation. Guest tests NOT RUN, no APK. A HEAD request to the same POM on the Google-hosted Central mirror returned HTTP 200. Configure that mirror only for com.caoccao.javet and retain the same pinned version.

117 unique catalog package names validated against https://deb.debian.org/debian/dists/trixie/main/binary-arm64/Packages.xz. geogebra-classic absent, included gnuplot-qt. Availability includes architecture-independent packages; runtime compatibility untested. Android reads the same TSV as the guest build. Original framebuffer artwork still renders its 12 historical tiles. python3 native-dev1/runtime/desktop.py /tmp/bx-test-desktop.bin followed by perl -c returned syntax OK. Next: worker transactions, input and resource panels.

## 2026-12-16 05:58 UTC · RC3 integration

Starting [534ac87](https://github.com/madshei/borzux-os/commit/534ac87) pushed; [CI 59](https://github.com/madshei/borzux-os/actions/runs/49730371236) advanced past Android compile/lint and into guest checks. Native monitor dialogs use independent process cells and guest /proc/stat deltas keyed by PID and process start time. GraphicalDisplay exposes an Android input connection and named physical keys. The Keys dialog remains available by holding the IME button. Device input and visual acceptance NOT RUN.

Installer now checks configured package state, records the subprocess exit status, first recognized error, bounded context and tail, keeps up to 16 atomic guest transaction snapshots under the user's home, and reads APT status records. Added persistent history display, and a guest integration assertion for Terminator followed by dpkg audit, apt-get check and dpkg-query. The original owner-reported failure has no proven root cause. The new controlled guest check is pending CI.

Commands: prove native-dev1/tests/transactions.t (5 tests PASS, including a failure followed by 1500 additional lines), python3 native-dev1/runtime/desktop.py /tmp/bx-test-desktop.bin; perl -c /tmp/bx-test-desktop.bin (syntax OK); node --check native-dev1/runtime/check.mjs (exit 0); python3 tests/check_catalog.py /tmp/borzux-trixie.xz (117 suggestions PASS). No new APK inspected.

## 2026-12-16 06:02 UTC · RC3 package recovery and session controls

[dd32e1c](https://github.com/madshei/borzux-os/commit/dd32e1c) pushed; [CI 60](https://github.com/madshei/borzux-os/actions/runs/49730815455) passed compilation, lint and host tests, guest suite running. The App Drawer now opens the graphical session independently of application launch, so terminal programs can use the same display. Holding the IME button opens a window list with EWMH focus and close, text clipboard actions and the compatibility keyboard. Repair requires an explicit in-app confirmation before dpkg --configure -a, apt-get check and dpkg --audit. Waiting packages require plan review. Downloads use APT's archive plan and count only completed archive files. The displayed average is based on those bytes and elapsed time. No ETA is inferred from APT's configuration percentage.

Tests: prove native-dev1/tests/transactions.t PASS (5 assertions); generated Perl guest program syntax OK. On the host, apt-get --print-uris without privileges failed writing extended_states for an already-installed automatic package. The guest now performs that operation inside the authorized install. Guest end-to-end gates and APK evidence pending.
