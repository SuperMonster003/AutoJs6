"""Class list assertion of the packaging template (3-Probe Debugger ROADMAP P1.7, D14): an inrt APK must not contain the
debug proxy classes of the remote debugging entry (package org.autojs.autojs.core.plugin.debug and below).

Reads the class definitions of every classes*.dex in each APK (no SDK tools needed) and checks them by package prefix.
Exit status: 0 = every APK meets the expectation, 1 = it does not, 2 = an APK is missing or has no dex.

zh-CN: 打包模板的类清单断言 (3-Probe Debugger ROADMAP P1.7, D14): inrt APK 不得含远程调试入口的调试代理类 (org.autojs.autojs.core.plugin.debug 及其子包).
读取每个 APK 中全部 classes*.dex 的类定义 (不依赖 SDK 工具), 按包前缀检查. 退出码: 0 = 全部符合预期, 1 = 不符合, 2 = APK 不存在或没有 dex.

  py -3.12 -I tools/debug/inrt_debug_classes.py                       # the inrt APKs under app/build/outputs/apk/inrt
  py -3.12 -I tools/debug/inrt_debug_classes.py path/to/inrt.apk
  py -3.12 -I tools/debug/inrt_debug_classes.py --expect present path/to/app.apk   # the host APK must contain them
  py -3.12 -I -m unittest discover -s tools/debug -p "test_*.py"
"""
import argparse
import json
import re
import struct
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_PREFIXES = ("org.autojs.autojs.core.plugin.debug",)
DEFAULT_GLOB = "app/build/outputs/apk/inrt/*/inrt-*.apk"
DEX_NAME = re.compile(r"classes\d*\.dex")
SHOWN_MATCHES = 10


def read_uleb128(data, offset):
    result = shift = 0
    while True:
        byte = data[offset]
        offset += 1
        result |= (byte & 0x7F) << shift
        if byte < 0x80:
            return result, offset
        shift += 7


def dex_class_names(data):
    """The binary names (a.b.C$D) of the classes defined in one dex file. zh-CN: 一个 dex 文件定义的类的二进制名 (a.b.C$D)."""
    if len(data) < 0x70 or data[:4] != b"dex" + bytes([0x0A]):
        raise ValueError("not a dex file")
    string_ids_off = struct.unpack_from("<I", data, 0x3C)[0]
    type_ids_off = struct.unpack_from("<I", data, 0x44)[0]
    class_defs_size, class_defs_off = struct.unpack_from("<II", data, 0x60)
    names = []
    for index in range(class_defs_size):
        type_index = struct.unpack_from("<I", data, class_defs_off + index * 32)[0]
        string_index = struct.unpack_from("<I", data, type_ids_off + type_index * 4)[0]
        string_off = struct.unpack_from("<I", data, string_ids_off + string_index * 4)[0]
        _, start = read_uleb128(data, string_off)
        end = data.index(0, start)
        descriptor = data[start:end].decode("utf-8", errors="replace")
        if descriptor.startswith("L") and descriptor.endswith(";"):
            names.append(descriptor[1:-1].replace("/", "."))
    return names


def apk_class_names(apk):
    """(dex file count, class names) of an APK. zh-CN: APK 的 (dex 文件数, 类名)."""
    names = []
    dex_files = 0
    with zipfile.ZipFile(apk) as archive:
        for entry in archive.namelist():
            if DEX_NAME.fullmatch(entry):
                dex_files += 1
                names.extend(dex_class_names(archive.read(entry)))
    return dex_files, names


def in_packages(name, prefixes):
    return any(name == prefix or name.startswith(prefix + ".") for prefix in prefixes)


def check(apk, prefixes, expect):
    """The report of one APK; `ok` tells whether it meets [expect] (absent / present). zh-CN: 单个 APK 的报告; `ok` 表示是否符合 [expect]."""
    report = {"apk": str(apk), "expect": expect, "prefixes": list(prefixes)}
    if not Path(apk).is_file():
        return {**report, "ok": False, "error": "missing"}
    dex_files, names = apk_class_names(apk)
    if dex_files == 0:
        return {**report, "ok": False, "error": "no dex"}
    matches = sorted(name for name in names if in_packages(name, prefixes))
    ok = not matches if expect == "absent" else bool(matches)
    return {**report, "ok": ok, "dexFiles": dex_files, "classes": len(names), "matches": len(matches),
            "shown": matches[:SHOWN_MATCHES]}


def default_apks():
    return sorted(ROOT.glob(DEFAULT_GLOB))


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("apks", nargs="*", type=Path, help="APKs to check (default: %s)" % DEFAULT_GLOB)
    parser.add_argument("--prefix", action="append", help="package prefix (repeatable; default: %s)" % DEFAULT_PREFIXES[0])
    parser.add_argument("--expect", choices=("absent", "present"), default="absent")
    parser.add_argument("--json", action="store_true", help="print the reports as JSON")
    args = parser.parse_args(argv)
    prefixes = tuple(args.prefix or DEFAULT_PREFIXES)
    apks = args.apks or default_apks()
    if not apks:
        print("FAIL no APK matches %s (build :app:assembleInrtRelease or pass a path)" % DEFAULT_GLOB)
        return 2
    reports = [check(apk, prefixes, args.expect) for apk in apks]
    if args.json:
        print(json.dumps(reports, ensure_ascii=False, indent=2))
    else:
        for report in reports:
            name = Path(report["apk"]).name
            if "error" in report:
                print("FAIL %s: %s" % (name, report["error"]))
                continue
            verdict = "PASS" if report["ok"] else "FAIL"
            print("%s %s: %d dex, %d classes, %d under %s (expect %s)" % (
                verdict, name, report["dexFiles"], report["classes"], report["matches"], ", ".join(prefixes), args.expect))
            for match in report["shown"] if not report["ok"] or args.expect == "present" else ():
                print("  " + match)
    if any("error" in report for report in reports):
        return 2
    return 0 if all(report["ok"] for report in reports) else 1


if __name__ == "__main__":
    sys.exit(main())
