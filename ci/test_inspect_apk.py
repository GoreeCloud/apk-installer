#!/usr/bin/env python3
"""Offline checks of inspect_apk.py with small made-up archives."""
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile
from inspect_apk import inspect


def dex(owner, method):
    """The smallest DEX tables that name one method of one class."""
    text = [owner, method]
    header, strings_at, types_at, methods_at = 112, 112, 120, 124
    data_at = methods_at + 8
    body, offsets = b"", []
    for value in text:
        offsets.append(data_at + len(body))
        body += bytes([len(value)]) + value.encode() + b"\0"
    out = bytearray(header)
    out[0:8] = b"dex\n035\0"
    out[40:44] = b"\x78\x56\x34\x12"
    struct.pack_into("<4I", out, 56, 2, strings_at, 1, types_at)
    struct.pack_into("<2I", out, 88, 1, methods_at)
    out += struct.pack("<2I", *offsets) + struct.pack("<I", 0) + struct.pack("<HHI", 0, 0, 1) + body
    return bytes(out)


class InspectTest(unittest.TestCase):
    def check(self, owner="Lcom/goreecloud/Example;", method="run", extra=None, comment=b"", prefix=b""):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "app.apk"
            with zipfile.ZipFile(path, "w") as z:
                z.writestr("classes.dex", dex(owner, method))
                if extra:
                    z.writestr(extra, b"x")
                z.comment = comment
            if prefix:
                path.write_bytes(prefix + path.read_bytes())
            return inspect(path)

    def test_ordinary_app(self):
        facts = self.check()
        self.assertEqual((facts["code_files"], facts["types"], facts["methods"]), (1, 1, 1))
        for key in ("sensitive_code", "sensitive_text", "extra_archives", "layout_problems"):
            self.assertFalse(facts[key], key)

    def test_sensitive_code(self):
        for owner, method, topic in (
            ("Ldalvik/system/DexClassLoader;", "<init>", "code loaded at run time"),
            ("Ljava/lang/Runtime;", "exec", "running commands"),
            ("Ljava/net/Socket;", "<init>", "network"),
            ("Landroid/telephony/TelephonyManager;", "getImei", "messages, calls and contacts"),
            ("Landroid/content/pm/PackageManager;", "setComponentEnabledSetting", "hiding itself"),
        ):
            self.assertIn(topic, self.check(owner, method)["sensitive_code"])

    def test_ordinary_use_of_the_same_class(self):
        self.assertFalse(self.check("Ljava/lang/Runtime;", "availableProcessors")["sensitive_code"])

    def test_sensitive_text(self):
        self.assertEqual(self.check(method="pm install -r")["sensitive_text"], ["pm install"])

    def test_hidden_archive(self):
        self.assertEqual(self.check(extra="assets/payload.apk")["extra_archives"], ["assets/payload.apk"])

    def test_layout(self):
        self.assertIn("archive comment", self.check(comment=b"note")["layout_problems"])
        self.assertTrue(self.check(prefix=b"junk")["layout_problems"])
        self.assertTrue(self.check(extra="../outside")["layout_problems"])

    def test_not_an_app(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "app.apk"
            with zipfile.ZipFile(path, "w") as z:
                z.writestr("note.txt", b"x")
            with self.assertRaises(ValueError):
                inspect(path)


if __name__ == "__main__":
    unittest.main(verbosity=2)
