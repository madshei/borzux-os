# SPDX-License-Identifier: MIT
import importlib.util
import pathlib
import sys
import unittest

spec = importlib.util.spec_from_file_location("bench", pathlib.Path(__file__).with_name("smp-bench.py"))
bench = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bench)

def fixture():
    return "BX_SMP 2 2 123\n" + "".join(
        f"BX_WORKER {i} {i % 2} {bench.expected(i+1)}\n" for i in range(4)
    ) + "BORZUX_H3_SMP_OK\n"

class GateTest(unittest.TestCase):
    def test_recurrence(self):
        for seed in range(1, 5):
            x = seed
            for n in range(50):
                self.assertEqual(bench.expected(seed, n), x)
                x = (x*1664525 + 1013904223) % 2**32

    def test_console(self):
        self.assertEqual(bench.verify_console(fixture(), 2), 123)
        for bad in (fixture().replace("BX_SMP 2 2", "BX_SMP 1 1"),
                    fixture().replace("BX_WORKER 0 0", "BX_WORKER 0 1"),
                    fixture().replace(str(bench.expected(1)), "0"),
                    fixture().replace("BORZUX_H3_SMP_OK", "BORZUX_H3_SMP_FAIL"),
                    fixture()+fixture()):
            with self.assertRaises(AssertionError):
                bench.verify_console(bad, 2)

    def test_qmp(self):
        events = '\n'.join(['{"id":"cap","return":{}}', '{"id":"boot","return":{}}',
                            '{"event":"SHUTDOWN","data":{"guest":true,"reason":"guest-shutdown"}}'])
        bench.verify_qmp(events)
        for bad in (events.replace("true", "false"), events+'\n{"event":"RESET"}',
                    events.replace('{"id":"boot","return":{}}', '{"id":"boot","error":{}}')):
            with self.assertRaises(AssertionError):
                bench.verify_qmp(bad)

if __name__ == "__main__":
    if len(sys.argv) > 1:
        bench.verify_console(pathlib.Path(sys.argv.pop(1)).read_text())
    unittest.main()
