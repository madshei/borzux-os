# Optional Debian desktops

Keep Borzux as the default Android launcher. Users should be able to install a Debian desktop with APT and choose its session at launch while keeping the same home directory, user and persistent disk. Desktop packages remain optional downloads.

## Planned milestones after dev6.10

1. Add a graphical session supervisor that starts and stops the display and session bus as the logged-in user. Forward keyboard, pointer, focus and resize events across multiple windows. Preserve the console and allow returning to Borzux after a failed start.
2. Discover installed X11 sessions from Debian session desktop entries and present a session picker. Test Xfce first, including its window manager, two simultaneous apps, logout, and a second login with saved preferences.
3. Validate KDE Plasma separately and expose supported sessions after testing their compositor, display protocol and graphics dependencies. Add Wayland session discovery when a suitable backend is available. Record compatibility per desktop and display protocol.

Show APT's estimated download and installed size before installation. Record host free space, guest disk space, boot memory and interactive performance on the reference Android device. The dev6.10 single-client X11 path does not yet constitute a full desktop session.
