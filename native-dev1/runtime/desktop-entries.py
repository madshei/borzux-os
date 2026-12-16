"""XDG discovery and launch inside the ordinary user's Debian session."""
import argparse
import json
import os
from gi.repository import Gio


def visible_entries():
    return {entry.get_id(): entry for entry in Gio.AppInfo.get_all()
            if isinstance(entry, Gio.DesktopAppInfo) and entry.should_show()
            and not entry.get_is_hidden() and entry.get_string("Type") == "Application"}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("operation", choices=("list", "launch"))
    parser.add_argument("desktop_id", nargs="?")
    parser.add_argument("document", nargs="?")
    args = parser.parse_args()
    entries = visible_entries()
    if args.operation == "list":
        print(json.dumps([{"id": key, "name": item.get_display_name(),
                           "executable": os.path.basename(item.get_executable() or "")}
                          for key, item in sorted(entries.items())]))
        return
    entry = entries.get(args.desktop_id)
    if entry is None:
        parser.exit(1, "Desktop entry unavailable\n")
    files = [Gio.File.new_for_path(args.document)] if args.document else []
    entry.launch(files, Gio.AppLaunchContext())


if __name__ == "__main__":
    main()
