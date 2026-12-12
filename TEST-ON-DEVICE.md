# v0.2.7 RC2 device acceptance

1. Back up files from RC1. Fresh install on the test device is recommended for the first RC2 test; it cannot prove an upgrade preserves data. Do not uninstall a production installation just to test migration.
2. Record APK size and System Debian EROFS size. Confirm CI was green including system real-account and compression checks.
3. Disable Wi-Fi/mobile data, boot with 4 CPU, 960 MiB RAM, swap off and 4 GiB disk; check `nproc`, `free -m`, `cat /proc/cmdline` and diagnostics. Confirm local Debian and SMP boot.
4. Accept initial setup, enter unused username and password, confirm `Migration armed`, run `sudo poweroff`, then cold boot. Do not resume a saved snapshot.
5. Enter a deliberately incorrect password once in the console; confirm no shell/app access. Then enter correct password. Run `whoami`, `id`, `getent passwd 1000`, `echo $HOME`, `echo $SHELL`, `cat /proc/cmdline`, and `sudo -k; sudo -n true; sudo -v`. Do not send password or shadow hashes. New terminal and graphical app must be the same UID 1000. Setup should no longer pop up.
6. Create a persistent Home file, install an app via App Catalog (after restoring internet), verify sudo auth and application startup; clean reboot and check files and account again.
7. Optional separate fresh fixture: decline setup; reboot; verify no repeated prompt. Use Developer Mode → Account setup / recovery to resume. On failure collect `sudo ls -la /var/lib/borzux-account`, `sudo cat /var/lib/borzux-account/migration.log`, and full diagnostics.
8. Check drawer drag from top of scrolling list, same gesture and separate gesture, Back, fullscreen, custom wallpapers, profiles, desktop and app installer.
9. Test native mic and WebView mic separately, actual camera preview/speaker, downloads, file transfer, clipboard, HTTPS, crash report privacy and 404 paths.
10. Test background suspend/resume separately (authenticated sessions stay unlocked in RC2). Test upgrade only with identical signing key, an independent backup and a retained copy of the old data disk; previous overlay files can mask new system files. Record any differences.
