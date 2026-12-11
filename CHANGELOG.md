## v0.2.3 Alpha

- Borzux boot pixel mark and repository link; branded replay of Debian welcome.
- Bundled offline Docs and desktop minimize action.
- Explicit SMP consent at boot and detailed preflight results; actual SMP remains device-dependent.
- Show actual free Android storage; sudo package commands.

# v0.2.2 Alpha

- Integrate pinned Borzux System artifact and verify its exact contents.
- Native dynamic RAM/disk budgets and upstream desktop limits.
- Default swap off; preserve SMP probe/fallback.
- Branded host messages and glass-inspired About.
- See `docs/V022-INTEGRATION.md` for unverified device behavior.

# Changelog

## 0.2.1-alpha — integration candidate

- Memory budget and Auto RAM, CPU selection with Worker/SAB preflight and optional local-origin WebView isolation API.
- Experimental ZRAM-off request, with manual desktop Swap OFF as the known workaround.
- Strict external boot-asset interception, offline guest option, test helpers for persistence and clean shutdown.
- Bounded diagnostics, HTTP cache revalidation and document-load timing.
- Native glass cards and conservative desktop CSS.
- Safe guest README/login-hook and Debian package commands, missing-source repair helper.
- Restored the two manual repository fixes (`KW_KERNEL_RELEASE`, `includeSubdomains="false"`); versionCode 3.
- Local fixture tests passed; Android compilation, first offline boot, SMP guest boot and device acceptance are pending.

## 0.2.0-alpha + fixes — observed working baseline

- Mountain B branding and memorial About, local packaged kernel and Debian/Alpine images.
- Fixed duplicate `.gz` resources, pinned kernel ABI, network security XML, and compressed local kernel URL.
- Reported APK build/install and Debian ARM64 boot successful; swap-off workaround, Home marker persistence after reboot, and nano installation/execution after APT sources repair.
