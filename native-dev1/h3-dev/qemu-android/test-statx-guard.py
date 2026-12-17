# SPDX-License-Identifier: MIT
"""Exercise the actual statx patch source and API boundary with a C preprocessor."""
import ast
import pathlib
import subprocess
import unittest

HERE = pathlib.Path(__file__).resolve().parent

class StatxGuardTest(unittest.TestCase):
    def test_api_boundary(self):
        tree = ast.parse((HERE / "patch-bionic.py").read_text())
        replacements = [n for n in ast.walk(tree) if isinstance(n, ast.Call)
                        and isinstance(n.func, ast.Name) and n.func.id == "replace"
                        and ast.literal_eval(n.args[0]) == "block/file-posix.c"]
        self.assertEqual(len(replacements), 2)
        old = ast.literal_eval(replacements[0].args[1])
        new = ast.literal_eval(replacements[0].args[2])
        self.assertIn("struct statx stx;", old)
        guard = new.rsplit("\n", 1)[0]
        source = guard + "\nSTATX_ENABLED\n#endif\nFALLBACK_PRESENT\n"
        for label, defines, expected in [
            ("linux", [], True),
            ("android29", ["-D__ANDROID__=1", "-D__ANDROID_API__=29"], False),
            ("android30", ["-D__ANDROID__=1", "-D__ANDROID_API__=30"], True),
            ("android35", ["-D__ANDROID__=1", "-D__ANDROID_API__=35"], True),
        ]:
            with self.subTest(label=label):
                out = subprocess.check_output(
                    ["cc", "-E", "-P", "-x", "c", "-DSTATX_DIOALIGN=8192", *defines, "-"],
                    input=source, text=True)
                self.assertEqual("STATX_ENABLED" in out, expected)
                self.assertIn("FALLBACK_PRESENT", out)

if __name__ == "__main__":
    unittest.main()
