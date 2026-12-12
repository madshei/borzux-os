# Borzux OS v0.2.7 RC4 — Liquid Glass Login

Requires Borzux System v0.1.4-alpha. Pinned upstream, application ID, localhost origin, compressed EROFS and disk format are unchanged. VersionCode 12.

## Implementation
- A native HTML dialog in the trusted local WebView floats over the real console. It uses the original Mountain B application icon bundled offline, Debian branding, the current UID 1000 account, masked password field, visibility control, retry feedback and a classic-console fallback.
- PID 1 emits `BORZUX_LOGIN_REQUIRED <name>` before each real Debian login process. This message does not authorize anything. The host enables the password control only after the actual English `Password:` prompt. Wrong-password and respawn output is handled across fragmented console chunks.
- The dialog sends a single input line directly to hvc0; it does not call shell commands, inject credentials through `sudo`, set the guest readiness marker, store a password, or verify a password itself. The common console input path is blocked while the modal is open. The field is cleared after submission or when the document becomes hidden. Android autofill is disabled for this local VM WebView (including its descendants). Guest PAM still owns terminal echo, authentication and session readiness. The real system CI test checks ECHO at the password prompt. The UI uses a conservative 60-second submission deadline inside a guest login cycle configured for 90 seconds.
- A cold-boot Debian snapshot is refused before authentication to avoid restoring an incomplete login dialog. Already authenticated snapshots retain the existing resume behavior. This is not a session lock feature, disk encryption, or a hardened guest/host trust boundary. The trusted runtime sees the password transiently; the input is not persisted by Borzux. Classic console remains available for prompt or input compatibility problems.
- The selector lists the single configured primary account by design. Root is not listed; no multi-user support is introduced.

## Verification
Locally passed: TypeScript compile, stream parser (fragmentation, wrong password, retries, root exclusion), Chromium DOM fixture (logo, modal, masked input, visibility, one submission, readiness, retry, fallback, narrow and landscape layout), boot-order/PAM-hook fixture, Java policy/HTTP-server fixtures, runtime packager and indexed logo integrity, account wizard fixture, guest tools and downloader fixtures. The system migration regression fixture was attempted but did not complete within the local execution timeout; unchanged migration logic is covered by the previously successful RC3 device/CI tests, not claimed revalidated here.

Actual full upstream Vite build, Android Gradle/lint, native ARM64 image compression and real ARM64 PAM/echo tests must run in GitHub CI; then test on Android. The Chromium fixture substitutes simulated guest console output and embeds the existing logo bytes solely for the test transport. It is not a VM integration test. The screenshot is a browser fixture, not an installed APK.

## Acceptance
1. Clean install RC4 on a test device after backup. Complete the existing terminal Setup and cold boot. Confirm the selected username is correct and logo is visible offline.
2. Enter incorrect passwords repeatedly; confirm no shell or app access and no username re-prompt, then enter the correct password. Dialog must close only after guest session readiness. Verify sudo independently.
3. Try classic console fallback; check keyboard/rotation, fullscreen, backgrounding before login, and that no password appears in diagnostics. Never share real password or shadow hashes. Test successful authenticated suspend/resume and offline boot.
4. Check APK size, CPU count, persistence, drawer and app installation against RC3.

Graphical initial setup, graphical sudo, biometrics, session re-lock and the two other issues mentioned but not described are not implemented in this update.
