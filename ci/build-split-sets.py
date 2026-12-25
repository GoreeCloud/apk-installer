#!/usr/bin/env python3
"""Build inert app sets for the disposable emulator: complete, missing a part, mixed signers,
changed after signing, and the same app from another signer.

No imported APKs, personal keys, network or device access.
"""
import os
from pathlib import Path
import sys
import tempfile
import zipfile

from test_packageguard_split_set import key, make


# Android only lets APK Installer see apps with a launcher entry, so the test app declares one.
# It has no code and is never opened.
LAUNCHER = ('<activity android:name="com.goreecloud.apkinstaller.splitfixture.Entry" android:exported="true"><intent-filter>'
            '<action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/>'
            '</intent-filter></activity>')


def pack(target, members):
    with zipfile.ZipFile(target, "x", zipfile.ZIP_STORED) as z:
        for name, path in members:
            z.write(path, name)


def main():
    if len(sys.argv) != 2:
        raise SystemExit("Usage: build-split-sets.py NEW_DIRECTORY")
    os.umask(0o077)
    out = Path(sys.argv[1])
    out.mkdir()
    with tempfile.TemporaryDirectory(prefix="gc-split-sets-") as tmp:
        root = Path(tmp)
        first, second = root / "first.p12", root / "second.p12"
        key(first)
        key(second)
        base = make(root, "base", 'android:versionName="4.2" android:isSplitRequired="true" '
                    'android:requiredSplitTypes="base__abi" android:splitTypes=""', first, LAUNCHER)
        part = 'split="config.{0}" configForSplit="" android:splitTypes="base__abi"'
        x86 = make(root, "x86", part.format("x86_64"), first)
        arm = make(root, "arm", part.format("arm64_v8a"), first)
        english = make(root, "english", 'split="config.en" configForSplit=""', first)
        other = make(root, "other", part.format("x86_64"), second)
        pack(out / "complete.apks", [("splits/base.apk", base), ("splits/x86.apk", x86), ("splits/arm.apk", arm), ("splits/en.apk", english)])
        pack(out / "missing.apks", [("base.apk", base), ("en.apk", english)])
        pack(out / "mixed.apks", [("base.apk", base), ("x86.apk", other)])
        # A one-byte archive comment keeps the file readable but breaks its whole-file signature.
        raw = base.read_bytes()
        if raw[-2:] != b"\0\0" or raw[-22:-18] != b"PK\x05\x06":
            raise RuntimeError("Unexpected archive ending")
        damaged = root / "damaged.apk"
        damaged.write_bytes(raw[:-2] + b"\x01\0x")
        pack(out / "damaged.apks", [("base.apk", damaged), ("x86.apk", x86)])
        stranger = make(root, "stranger", 'android:versionName="4.2" android:isSplitRequired="true" '
                        'android:requiredSplitTypes="base__abi" android:splitTypes=""', second, LAUNCHER)
        pack(out / "stranger.apks", [("base.apk", stranger), ("x86.apk", other)])
    print("SPLIT_SETS: built 5 inert sets")


if __name__ == "__main__":
    main()
