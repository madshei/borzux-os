# Native dev6.2 + dev6.3

Install the parallel Borzux-623-Test APK to keep an existing lab instance intact.
Each package owns its own disk. The previous debug signing key is not included.
Choose RAM and CPU before boot. Direct networking is opt-in. Enable it for the
first installation. At the primary Debian prompt select Desktop, then Start.

* System starts the X11 calculator or offers setup.
* Apps offers 12 tools. Mousepad and XTerm support local X11 launch.
  Select either icon, then Install in Terminal. Type yes if you approve
  the package list. Review APT's size and confirmation prompt. Open Desktop
  again, select the icon and choose Open in X11. The server runs one client
  at a time. Other shortcuts remain package installers.
* In XTerm and Mousepad tap Keyboard in the bottom bar. Type sends a buffer
  without a newline. Enter also sends Return. The supported layout is US ASCII
  with a few control keys. Shortcuts act immediately and dismiss the dialog.
  Avoid secrets. XTerm uses Bash. Type exit and press Enter to end cleanly.
  Close terminates XTerm and its running session. In Mousepad Close requests
  quit so you can respond to the save dialog. Save before leaving the app.
* Back hides the framebuffer without stopping the guest. Terminal on the
  desktop dock exits the desktop. Shut down from the primary console with Power.
* Portrait mode computes a 480 pixel wide surface with 800–1120 rows at boot.
  The X11 client occupies all but the last 80 rows. Rotation scales the same
  surface. A single tap maps to a left click. Dragging is not supported.
* Accounts created with Tools are locked secondary accounts accessed via sudo.
  Password login is not implemented.

The guest launches a local Xvfb with a private authority file and TCP disabled.
Only the reader of the bundled desktop disk requires sudo during launch.
Keyboard input travels through Linux evdev and XTEST. Console input is separate.
The host diagnostic summary omits typed strings. The build tests actual X11
clients on Debian ARM64 and saves test-only screenshots from the CI machine.
