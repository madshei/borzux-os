# Borzux OS 0.2.0 — acceptance checklist

Run against a successful APK artifact. Back up the old app and use a test device/profile. Record device/Android/WebView versions, upstream ref, screenshots and logs. A checked box means observed on the device, not assumed from the build.

- [ ] Android launcher shows Mountain B icon and Borzux OS label.
- [ ] About shows Beyond the Kernel, memorial and upstream attribution.
- [ ] Native RAM/JIT/network preferences survive restarting the app.
- [ ] With airplane mode on before first launch, start Debian using local assets. Confirm actual terminal prompt, then run `uname -a`, `cat /etc/os-release`, `free -m`, `nproc`, `df -h`.
- [ ] No external kernel/distro network fetch is necessary. Browser desktop has no missing resources that prevent operation. Record any failure in Runtime diagnostics.
- [ ] Guest's CPU, RAM, disk size and swap settings apply after a clean reboot; verify with guest commands. Check System monitor matches guest readings.
- [ ] Create a test file under Home and shut down cleanly; after reopening, verify file persists. Check separately after force-stop (after clean guest shutdown).
- [ ] Turn on network; find a lightweight app in the existing catalog (e.g. calculator), install, launch, cleanly reboot, confirm it remains installed.
- [ ] Install and start Xfce/Thunar as supported, test touch, keyboard and window controls.
- [ ] Copy the custom README command and execute in guest; verify `README.borzux.md` exists and original README remains unchanged.
- [ ] Toggle Glass accents and compare dialogs/menus. Verify controls remain readable.
- [ ] Test rotating the phone, switching away and returning, and a clean shutdown. Record if WebView is killed or session lost; background execution is not guaranteed.
- [ ] Test installation/update using same signing certificate; do not delete the old app to bypass a signing mismatch without a backup.

If CI fails, expand the first failing step and copy the error text. If boot fails, capture the Runtime diagnostics and full guest boot log. Do not share PATs, signing keys or private data.
