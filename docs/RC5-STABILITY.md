# Borzux OS v0.2.7 RC5 — Stability candidate

## Scope
- Real RC4 modal was confirmed on the phone after reboot; rotation was reported OK. RC5 removes only the Debian branding block and corresponding CSS. The real Mountain B logo, name selector, password field, classic fallback and existing PAM gate remain.
- System v0.1.5-alpha: default UTF-8 configuration in /etc/environment and /etc/default/locale; system Zsh startup helper maps C/POSIX to C.UTF-8. Actual cause of initial question marks is not yet established (rotation changed the prompt), so this is a candidate fix. CI tests real Zsh locale on the image and as migrated user.
- Snapshot commit budget starts at 30 s; success adapts to twice observed storage time plus 5 s, clamped to 30–90 s; timeouts increase the next budget by 15 s up to 90 s. Existing snapshot abort/cleanup and pre-login guard retained. Longer background saves may still be interrupted by Android.
- Pinned Unkernel kernel, ABI, SMP, APK application ID, localhost origin, compressed EROFS and OPFS format are unchanged. VersionCode 13. No GitHub writes performed.

## Local verification
Executed Chromium UI fixture (simulated guest input, not a live PAM session), TypeScript login stream tests, account wizard fixture, runtime routing anchors, Java configuration/HTTP/privacy tests, web manager interface, downloader, package and README fixtures, boot order/PAM hook fixture, session fixture, locale shell-default fixture and bounded timeout fixture. No full Gradle or ARM64 EROFS/PAM build in this environment. No claim of device verification.

## Open items
Native microphone streaming bridge remains unimplemented; reviewed upstream audio-in.ts: AudioWorklet writes a shared ring or SoundInQueue. Native capture requires explicit permissions and lifecycle, bounded PCM transfer, resampling, ring integration, and tests for start/stop/background/revocation. Camera, GPU, WISP reconnect behavior, OPFS persistence grant and internal login marker visibility remain open. No biometric login or graphical sudo/setup. Authenticated suspended sessions are not re-locked. Upgrade across existing overlays and signing keys needs separate testing.

## Build
1. System branch v0.1.5-alpha from v0.1.4-alpha; replace files with complete source ZIP and push.
2. After System success obtain exact new Artifact ID and SHA-256 from GitHub Actions; update Android repository Variables; keep token secret unchanged.
3. OS branch v0.2.7-rc5 from v0.2.7-rc4; extract full OS ZIP. Check `grep versionName app/build.gradle` and `grep '^VERSION=' scripts/import-system.py` before committing.
4. Push OS and build. Test clean install on a backed-up test device, including PAM, sudo, offline boot, rotation, UTF-8 and suspend. Do not uninstall a production app without backing up its data.
