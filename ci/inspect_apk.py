#!/usr/bin/env python3
"""Read-only facts about one APK: archive layout, sensitive code references, native code. Not malware clearance."""
import json
from pathlib import Path
import struct
import sys
import zipfile

MAX_APK = 134217728
MAX_DEX = 67108864
# Things malware uses and this app never needs. Each is a class, or a class and method.
FORBIDDEN = {
    "code loaded at run time": ["Ldalvik/system/DexClassLoader;", "Ldalvik/system/InMemoryDexClassLoader;", "Ldalvik/system/DexFile;"],
    "running commands": ["Ljava/lang/Runtime;->exec", "Ljava/lang/ProcessBuilder;"],
    "network": ["Ljava/net/URL;->openConnection", "Ljava/net/Socket;", "Ljavax/net/ssl/", "Landroid/webkit/WebView;", "Landroid/app/DownloadManager;"],
    "messages, calls and contacts": ["Landroid/telephony/SmsManager;", "Landroid/telephony/TelephonyManager;", "Landroid/provider/ContactsContract"],
    "device control": ["Landroid/app/admin/DevicePolicyManager;", "Landroid/accessibilityservice/AccessibilityService;", "Landroid/media/projection/"],
    "hiding itself": ["Landroid/content/pm/PackageManager;->setComponentEnabledSetting", "Landroid/content/pm/PackageManager;->setApplicationEnabledSetting"],
}
FORBIDDEN_TEXT = ["/system/bin/su", "/system/xbin/su", "pm install", "android.permission.BIND_ACCESSIBILITY_SERVICE"]


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def uleb(data, at):
    value = shift = 0
    for _ in range(5):
        byte = data[at]
        at += 1
        value |= (byte & 0x7F) << shift
        if byte < 0x80:
            return value, at
        shift += 7
    raise ValueError("Bad DEX length")


def dex_facts(data):
    """Return the method references and text of one DEX file."""
    require(len(data) >= 112 and data[:4] == b"dex\n" and data[40:44] == b"\x78\x56\x34\x12", "Not a DEX file")
    strings_n, strings_at, types_n, types_at = struct.unpack_from("<4I", data, 56)
    methods_n, methods_at = struct.unpack_from("<2I", data, 88)
    text = []
    for i in range(strings_n):
        _, start = uleb(data, struct.unpack_from("<I", data, strings_at + 4 * i)[0])
        text.append(data[start:data.index(b"\0", start)].decode("utf-8", "replace"))
    types = [text[struct.unpack_from("<I", data, types_at + 4 * i)[0]] for i in range(types_n)]
    methods = set()
    for i in range(methods_n):
        owner, _, name = struct.unpack_from("<HHI", data, methods_at + 8 * i)
        methods.add(types[owner] + "->" + text[name])
    return methods, set(types), set(text)


def layout_problems(path):
    """Archive oddities that Android tolerates and scanners distrust."""
    problems = []
    data = path.read_bytes()
    with zipfile.ZipFile(path) as z:
        entries = z.infolist()
        names = [e.filename for e in entries]
        if len(names) != len(set(names)):
            problems.append("repeated names")
        if z.comment:
            problems.append("archive comment")
        if not entries or min(e.header_offset for e in entries) != 0:
            problems.append("data before the first file")
        for e in entries:
            if e.flag_bits & 1:
                problems.append("encrypted flag: " + e.filename)
            if e.compress_type not in (0, 8):
                problems.append("unusual compression: " + e.filename)
            if e.filename.startswith("/") or ".." in e.filename.split("/") or "\\" in e.filename:
                problems.append("unsafe name: " + e.filename)
            local = struct.unpack_from("<4s5H3I2H", data, e.header_offset)
            name = data[e.header_offset + 30:e.header_offset + 30 + local[9]].decode("utf-8", "replace")
            if local[0] != b"PK\x03\x04" or name != e.filename or local[3] != e.compress_type:
                problems.append("local header differs: " + e.filename)
    return problems


def inspect(path):
    require(path.is_file() and not path.is_symlink() and 0 < path.stat().st_size <= MAX_APK, "Outside artifact bounds")
    methods, types, text = set(), set(), set()
    with zipfile.ZipFile(path) as z:
        names = z.namelist()
        dex = [n for n in names if "/" not in n and n.startswith("classes") and n.endswith(".dex")]
        require(dex, "No code found")
        for name in dex:
            require(z.getinfo(name).file_size <= MAX_DEX, "Oversized DEX")
            m, c, s = dex_facts(z.read(name))
            methods |= m
            types |= c
            text |= s
    references = methods | types
    sensitive = {}
    for topic, patterns in FORBIDDEN.items():
        found = sorted(r for r in references if any(r.startswith(p) for p in patterns))
        if found:
            sensitive[topic] = found
    marks = sorted(t for t in FORBIDDEN_TEXT if any(t in s for s in text))
    return {
        "size": path.stat().st_size,
        "code_files": len(dex),
        "types": len(types),
        "methods": len(methods),
        "native_code": sorted(n for n in names if n.endswith(".so")),
        "extra_archives": sorted(n for n in names if n.lower().endswith((".apk", ".jar", ".dex", ".zip", ".so.bin")) and n not in dex),
        "layout_problems": layout_problems(path),
        "sensitive_code": sensitive,
        "sensitive_text": marks,
    }


def main():
    require(len(sys.argv) in (2, 3) and (len(sys.argv) == 2 or sys.argv[2] == "--strict"), "Expected one APK, and --strict or nothing")
    facts = inspect(Path(sys.argv[1]))
    print(json.dumps(facts, indent=1))
    if len(sys.argv) == 3:
        require(not facts["sensitive_code"] and not facts["sensitive_text"] and not facts["extra_archives"]
                and not facts["layout_problems"], "This APK has something it should not have")
        print("APK_CONTENT_CONTRACT: passed; not malware clearance")


if __name__ == "__main__":
    main()
