# v0.2.7 RC device checks

- Record current account, disk usage and backup important files before upgrading. Do not clear application data to test upgrade.
- Build system, verify digest, build Android and lint.
- Fresh installation on test device: boot offline, choose unused username and password, clean shutdown then cold boot. Run `whoami`, `id`, `echo $HOME`, `echo $SHELL`, `sudo -v`; open another terminal and launch an installed desktop app. Confirm no fallback to root. Existing name conflict must leave both accounts intact.
- Upgrade: verify persistence marker, home files, installed packages, OPFS, README changes and customized README preservation.
- Drawer: scroll to bottom, return to top, drag down from middle of list, repeat after releasing finger and in same gesture; verify back and explicit close.
- SMP: 1/2/4/8 CPU as supported; compare nproc and online list. Check swap off and offline boot.
- Test installation consent, APT, Download Manager, file transfer, clipboard, fullscreen, wallpapers and profiles.
- Native microphone and WebView microphone tests separately; camera and speakers; do not mark microphone fixed unless guest capture succeeds.
- Developer Mode visibility, crash report privacy, 404 path log, network HTTPS, shutdown, cold boot.

