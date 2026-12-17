# SPDX-License-Identifier: MIT
import importlib.util
import pathlib
import tempfile
import unittest
import zipfile
import hashlib

spec = importlib.util.spec_from_file_location("device", pathlib.Path(__file__).with_name("verify-device-report.py"))
device = importlib.util.module_from_spec(spec)
spec.loader.exec_module(device)
expected = {key: hashlib.sha256(key.encode()).hexdigest() for key in device.KEYS}
fields = {
    "native_abi":"arm64-v8a", "native_jni":"PASS", "packaged_process":"PASS",
    "split_wx":"PASS", "rw_to_rx":"PASS", "result":"BORZUX_H3_ANDROID_NATIVE_PASS",
    "qemu_guest_marker":"BORZUX_H3_LINUX_OK", "qemu_linux":"BORZUX_H3_ANDROID_QEMU_LINUX_PASS",
    "engine_api_version":"1", "native_adapter":"PASS", "qemu_adapter":"PASS",
    "engine_exclusion":"PASS", "capability_api_version":"1",
    "native_capability":"trusted-fixture-eligible", "qemu_capability":"trusted-fixture-eligible",
    "qmp_shutdown":"guest-shutdown",
    "qemu_boot_elapsed_ms":"5742", **expected,
}
def report(values):
    return "".join(f"INSTRUMENTATION_RESULT: {key}={value}\n" for key,value in values.items()) + "INSTRUMENTATION_CODE: -1\n"

class DeviceReportTest(unittest.TestCase):
    def test_valid(self):
        self.assertEqual(device.verify_report(report(fields),expected),5742)
    def test_reject(self):
        for key,value in [("native_abi","x86_64"),("split_wx","UNAVAILABLE errno_or_error=1"),("qemu_sha256","0"*64),("qemu_boot_elapsed_ms","0"),("qemu_guest_marker","missing"),("failure","error"),("qmp_shutdown","host-signal"),("engine_exclusion","FAIL")]:
            with self.subTest(key=key), self.assertRaises(ValueError):
                device.verify_report(report({**fields,key:value}),expected)
        for key in fields:
            with self.subTest(missing=key), self.assertRaises(ValueError):
                device.verify_report(report({k:v for k,v in fields.items() if k!=key}),expected)
        with self.assertRaises(ValueError):
            device.verify_report(report(fields)+"INSTRUMENTATION_CODE: -1\n",expected)
        with self.assertRaises(ValueError):
            device.verify_report(report(fields)+"INSTRUMENTATION_RESULT: native_abi=arm64-v8a\n",expected)
    def test_package(self):
        with tempfile.TemporaryDirectory() as tmp:
            p=pathlib.Path(tmp)
            manifest=p/"hashes"
            manifest.write_text("".join(f"{k}={v}\n" for k,v in expected.items()))
            self.assertEqual(device.read_manifest(manifest),expected)
            apk=p/"probe.apk"
            with zipfile.ZipFile(apk,"w") as z:
                for k,v in device.MEMBERS.items(): z.writestr(v,k)
            device.verify_apk(apk,expected)
            with self.assertRaises(ValueError):
                device.verify_apk(apk,{**expected,"qemu_sha256":"0"*64})
            manifest.write_text("qemu_sha256="+"0"*64+"\n")
            with self.assertRaises(ValueError): device.read_manifest(manifest)
if __name__ == "__main__":
    unittest.main()
