import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

HELPER = Path(__file__).resolve().parents[1] / "runtime/desktop-entries.py"


class DesktopEntries(unittest.TestCase):
    def test_precedence_launch_and_hidden(self):
        with tempfile.TemporaryDirectory() as root:
            home, system = [Path(root) / d for d in ("home", "system")]
            env = dict(os.environ, XDG_DATA_HOME=str(home), XDG_DATA_DIRS=str(system))
            for base in (home, system):
                (base / "applications").mkdir(parents=True)
            def entry(base, name, extra=""):
                (base / "applications" / name).write_text(
                    "[Desktop Entry]\nType=Application\nName=Probe\nExec=/usr/bin/touch " +
                    root + "/launched\n" + extra)
            def run(*args):
                return subprocess.run(["/usr/bin/python3", HELPER, *args], env=env,
                                      capture_output=True, text=True)
            entry(system, "hidden.desktop")
            entry(home, "hidden.desktop", "Hidden=true\n")
            entry(system, "skip.desktop", "NoDisplay=true\n")
            entry(system, "missing.desktop", "TryExec=/no/such/app\n")
            entry(home, "unlisted.desktop")
            self.assertEqual([x["id"] for x in json.loads(run("list").stdout)], ["unlisted.desktop"])
            self.assertNotEqual(run("launch", "hidden.desktop").returncode, 0)
            self.assertEqual(run("launch", "unlisted.desktop").returncode, 0)
            import time
            for _ in range(50):
                if (Path(root) / "launched").exists():
                    break
                time.sleep(.02)
            self.assertTrue((Path(root) / "launched").exists())


if __name__ == "__main__":
    unittest.main()
