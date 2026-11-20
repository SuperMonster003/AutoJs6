"""Size baseline of the inrt template APKs and of packaged sample apps (docs/inrt-slim/ROADMAP.md P0.1, S6).

The report combines three measurements:

1. `apk_size_report.py` (same directory) for each template APK: zip groups, largest entries, DEX bytes per package.
2. resources.arsc per locale: for every locale the bytes of its type chunks plus the bytes of the global string pool
   strings referenced only by that locale (the bytes a locale cut removes from the stored, uncompressed table), the
   number of entries, and the zip bytes of `res/` files referenced only by that locale.
3. Packaged sample apps (P0.4 output): bytes, zip groups and resources.arsc size.

Usage:
  py -3.12 -I tools/size/inrt_size_baseline.py --template ARM64_APK --template UNIVERSAL_APK
      [--sample LABEL=APK ...] [--source TEXT] --json OUT.json --markdown OUT.md [--compare OLD.json]
      [--apkanalyzer PATH] [--no-dex]
  py -3.12 -I tools/size/inrt_size_baseline.py --arsc APK       # print the per-locale table only

`--compare` prints and records the deltas against an earlier baseline (template bytes, arsc locales, samples).

zh-CN:

inrt 模板 APK 与打包样例的体积基线 (docs/inrt-slim/ROADMAP.md P0.1, S6). 报告合并三项: 每个模板 APK 的
`apk_size_report.py` 结果; resources.arsc 按语言的字节 (该语言的类型块字节加上只被该语言引用的全局字符串池字符串字节,
即按语言裁剪时从不压缩存储的表里去掉的字节), 条目数, 以及只被该语言引用的 `res/` 文件的压缩字节; 打包样例 (P0.4 的产物)
的字节, 分组与 resources.arsc 大小. `--compare` 输出并记录与早先基线的差值.
"""
from __future__ import annotations

import argparse
import collections
import datetime
import json
import os
import struct
import sys
import types
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import apk_size_report  # noqa: E402

SCHEMA = "autojs.inrt-size-baseline/v1"
MIB = 1024 * 1024
KIB = 1024

RES_STRING_POOL_TYPE = 0x0001
RES_TABLE_TYPE = 0x0002
RES_TABLE_PACKAGE_TYPE = 0x0200
RES_TABLE_TYPE_TYPE = 0x0201

FLAG_COMPLEX = 0x0001
FLAG_COMPACT = 0x0008
TYPE_FLAG_SPARSE = 0x01
TYPE_FLAG_OFFSET16 = 0x02
TYPE_STRING = 0x03
DEFAULT_LOCALE = "(default)"

# Locales of the host's own 11 values directories (values = default); every other locale comes from libraries.
# zh-CN: 宿主自己的 11 个 values 目录对应的语言 (values 为默认); 其余语言来自依赖库.
HOST_LOCALES = ("en", "zh", "zh-HK", "zh-TW", "ja", "ko", "fr", "es", "ru", "ar")

# Rows of the DEX ownership table (raw bytes attributed by apkanalyzer), same as research-02.
# zh-CN: DEX 归属表的行 (apkanalyzer 归属的原始字节), 与 research-02 相同.
DEX_ROWS = (
    "org.autojs.autojs", "com.android.tools.r8", "androidx", "kotlin", "kotlin.reflect", "org.autojs.plugin",
    "org.mozilla", "com.google.android.material", "io.reactivex", "kotlinx", "com.legacy.android.dx", "org.joda",
)
GROUP_ROWS = (
    ("dex", "DEX"),
    ("resources.arsc", "resources.arsc"),
    ("other/resources", "resources/ (R8 `new_api_database.ser`)"),
    ("res", "res"),
)


def _unpack_code(raw, base):
    """Language or region code of a ResTable_config (two ASCII letters or three packed ones)."""
    if raw[0] & 0x80:
        first = raw[1] & 0x1F
        second = ((raw[1] & 0xE0) >> 5) + ((raw[0] & 0x03) << 3)
        third = (raw[0] & 0x7C) >> 2
        return "".join(chr(base + value) for value in (first, second, third))
    if raw[0] == 0:
        return ""
    return raw.decode("ascii", "replace")


def _ascii(raw):
    return raw.split(b"\0", 1)[0].decode("ascii", "replace")


def locale_of_config(data, offset):
    """Locale label (`lang[-Script][-REGION][-variant]`, or `(default)`) of the ResTable_config at [offset]."""
    size = struct.unpack_from("<I", data, offset)[0]
    language = _unpack_code(data[offset + 8:offset + 10], ord("a"))
    region = _unpack_code(data[offset + 10:offset + 12], ord("0"))
    script = _ascii(data[offset + 36:offset + 40]) if size >= 40 else ""
    variant = _ascii(data[offset + 40:offset + 48]) if size >= 48 else ""
    if not language and not region:
        return DEFAULT_LOCALE
    return "-".join(part for part in (language or "und", script, region, variant) if part)


def _string_sizes(data, offset):
    """Bytes of every string of the pool at [offset] (encoded data, terminator, offset slot and style spans)."""
    _, header_size, _ = struct.unpack_from("<HHI", data, offset)
    count, style_count, flags, strings_start, styles_start = struct.unpack_from("<IIIII", data, offset + 8)
    offsets = struct.unpack_from("<%dI" % count, data, offset + header_size)
    style_offsets = struct.unpack_from("<%dI" % style_count, data, offset + header_size + 4 * count)
    utf8 = flags & 0x100
    base = offset + strings_start
    sizes = []
    for relative in offsets:
        start = position = base + relative
        if utf8:
            position += 2 if data[position] & 0x80 else 1
            length = data[position]
            position += 1
            if length & 0x80:
                length = ((length & 0x7F) << 8) | data[position]
                position += 1
            end = position + length + 1
        else:
            length = struct.unpack_from("<H", data, position)[0]
            position += 2
            if length & 0x8000:
                length = ((length & 0x7FFF) << 16) | struct.unpack_from("<H", data, position)[0]
                position += 2
            end = position + 2 * length + 2
        sizes.append(end - start + 4)
    for index, relative in enumerate(style_offsets):
        position = offset + styles_start + relative
        spans = 0
        while struct.unpack_from("<I", data, position)[0] != 0xFFFFFFFF:
            spans += 1
            position += 12
        sizes[index] += 12 * spans + 4 + 4
    return sizes


def _read_strings(data, offset):
    """Decoded strings of the pool at [offset] (only used for `res/` file paths)."""
    _, header_size, _ = struct.unpack_from("<HHI", data, offset)
    count, _, flags, strings_start, _ = struct.unpack_from("<IIIII", data, offset + 8)
    offsets = struct.unpack_from("<%dI" % count, data, offset + header_size)
    utf8 = flags & 0x100
    base = offset + strings_start
    result = []
    for relative in offsets:
        position = base + relative
        if utf8:
            position += 2 if data[position] & 0x80 else 1
            length = data[position]
            position += 1
            if length & 0x80:
                length = ((length & 0x7F) << 8) | data[position]
                position += 1
            result.append(data[position:position + length].decode("utf-8", "replace"))
        else:
            length = struct.unpack_from("<H", data, position)[0]
            position += 2
            if length & 0x8000:
                length = ((length & 0x7FFF) << 16) | struct.unpack_from("<H", data, position)[0]
                position += 2
            result.append(data[position:position + 2 * length].decode("utf-16-le", "replace"))
    return result


def _entry_offsets(data, offset, header_size, flags, count):
    position = offset + header_size
    if flags & TYPE_FLAG_SPARSE:
        for index in range(count):
            _, slot = struct.unpack_from("<HH", data, position + 4 * index)
            yield slot * 4
    elif flags & TYPE_FLAG_OFFSET16:
        for slot in struct.unpack_from("<%dH" % count, data, position):
            if slot != 0xFFFF:
                yield slot * 4
    else:
        for slot in struct.unpack_from("<%dI" % count, data, position):
            if slot != 0xFFFFFFFF:
                yield slot


def _string_values(data, entry):
    """Global string pool indices referenced by the entry at [entry]."""
    size, flags, key = struct.unpack_from("<HHI", data, entry)
    if flags & FLAG_COMPACT:
        if (flags >> 8) & 0xFF == TYPE_STRING:
            yield key
        return
    if flags & FLAG_COMPLEX:
        _, count = struct.unpack_from("<II", data, entry + 8)
        position = entry + size
        for _ in range(count):
            data_type, value = struct.unpack_from("<BI", data, position + 7)
            if data_type == TYPE_STRING:
                yield value
            position += 12
        return
    data_type, value = struct.unpack_from("<BI", data, entry + size + 3)
    if data_type == TYPE_STRING:
        yield value


def arsc_locales(arsc, files=None):
    """Per-locale bytes of a resources.arsc ([files]: zip entry name -> compressed bytes, for `res/` files)."""
    data = memoryview(arsc).tobytes()
    kind, header_size, total = struct.unpack_from("<HHI", data, 0)
    if kind != RES_TABLE_TYPE:
        raise ValueError("not a resources.arsc table")
    chunks = collections.Counter()
    entries = collections.Counter()
    configs = collections.defaultdict(set)
    users = collections.defaultdict(set)
    pool = None
    position = header_size
    while position < total:
        chunk_type, chunk_header, chunk_size = struct.unpack_from("<HHI", data, position)
        if chunk_type == RES_STRING_POOL_TYPE and pool is None:
            pool = position
        elif chunk_type == RES_TABLE_PACKAGE_TYPE:
            inner = position + chunk_header
            while inner < position + chunk_size:
                inner_type, inner_header, inner_size = struct.unpack_from("<HHI", data, inner)
                if inner_type == RES_TABLE_TYPE_TYPE:
                    type_id, flags, _, count, entries_start = struct.unpack_from("<BBHII", data, inner + 8)
                    locale = locale_of_config(data, inner + 20)
                    chunks[locale] += inner_size
                    configs[locale].add(type_id)
                    for relative in _entry_offsets(data, inner, inner_header, flags, count):
                        entries[locale] += 1
                        for index in _string_values(data, inner + entries_start + relative):
                            users[index].add(locale)
                inner += inner_size
        position += chunk_size
    if pool is None:
        raise ValueError("resources.arsc has no global string pool")
    sizes = _string_sizes(data, pool)
    strings = _read_strings(data, pool) if files is not None else None
    exclusive = collections.Counter()
    exclusive_count = collections.Counter()
    file_bytes = collections.Counter()
    file_count = collections.Counter()
    shared = 0
    for index, locales in users.items():
        if index >= len(sizes):
            continue
        if len(locales) == 1:
            (locale,) = locales
            exclusive[locale] += sizes[index]
            exclusive_count[locale] += 1
            if strings is not None and strings[index].startswith("res/") and strings[index] in files:
                file_bytes[locale] += files[strings[index]]
                file_count[locale] += 1
        else:
            shared += sizes[index]
    pool_bytes = struct.unpack_from("<I", data, pool + 4)[0]
    rows = {}
    for locale in sorted(chunks, key=lambda name: (name != DEFAULT_LOCALE, -(chunks[name] + exclusive[name]))):
        rows[locale] = {
            "typeChunkBytes": chunks[locale],
            "exclusiveStringBytes": exclusive[locale],
            "exclusiveStrings": exclusive_count[locale],
            "removableBytes": chunks[locale] + exclusive[locale],
            "entries": entries[locale],
            "types": len(configs[locale]),
            "exclusiveFileBytes": file_bytes[locale],
            "exclusiveFiles": file_count[locale],
            "host": locale in HOST_LOCALES,
        }
    library = [name for name, row in rows.items() if name != DEFAULT_LOCALE and not row["host"]]
    return {
        "arscBytes": len(data),
        "globalStringPoolBytes": pool_bytes,
        "sharedStringBytes": shared,
        "locales": rows,
        "summary": {
            "hostLocales": sorted(name for name in rows if rows[name]["host"]),
            "libraryLocales": len(library),
            "hostLocaleRemovableBytes": sum(rows[name]["removableBytes"] for name in rows if rows[name]["host"]),
            "libraryLocaleRemovableBytes": sum(rows[name]["removableBytes"] for name in library),
            "defaultBytes": rows.get(DEFAULT_LOCALE, {}).get("removableBytes", 0),
        },
    }


def apk_arsc(path):
    with zipfile.ZipFile(path) as archive:
        files = {info.filename: info.compress_size for info in archive.infolist() if info.filename.startswith("res/")}
        info = archive.getinfo("resources.arsc")
        result = arsc_locales(archive.read("resources.arsc"), files)
        result["arscStored"] = info.compress_type == zipfile.ZIP_STORED
        result["arscZipBytes"] = info.compress_size
        return result


def sample_report(label, path):
    report = apk_size_report.analyze(path, None, False, 10, 0)
    groups = report["groups"]
    return {
        "label": label,
        "name": report["name"],
        "bytes": report["bytes"],
        "sha256": report["sha256"],
        "entries": report["entries"],
        "dexFiles": report["dex"]["files"],
        "groups": {name: groups[name]["compressed"] for name in groups},
    }


def mib(value):
    return value / MIB


def dex_row(packages, name):
    record = packages.get(name)
    return record["bytes"] if record else None


def render(document):
    lines = ["# inrt 体积基线", "",
             "生成时间: %s; 来源: %s" % (document["generatedAt"], document.get("source") or "-"), "",
             "口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. "
             "压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的定义字节 (不含共享的字符串, 类型, 方法与字段表), "
             "折合 APK 时乘模板表的 \"压缩 DEX / 定义字节\" (每次实测, 不用固定系数; P4.3 实测 0.685).", ""]
    templates = document["templates"]
    lines += ["## 模板", "", "| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 | 压缩 DEX / 定义字节 |",
              "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |"]
    for report in templates:
        total = report["dex"].get("total") or {}
        dex = report["groups"].get("dex", {}).get("compressed")
        lines.append("| %s | %s | %.2f | %d | %d | %s | %s | %s |" % (
            report["name"], format(report["bytes"], ","), mib(report["bytes"]), report["entries"], report["dex"]["files"],
            "%.2f" % mib(total["bytes"]) if total else "-", format(total["defined"], ",") if total else "-",
            "%.3f" % (dex / total["bytes"]) if total and total.get("bytes") and dex else "-"))
    lines += ["", "### 分组 (压缩 MiB)", "", "| 组 | " + " | ".join(r["name"] for r in templates) + " |",
              "| --- |" + " ---: |" * len(templates)]
    for key, label in GROUP_ROWS:
        lines.append("| %s | %s |" % (label, " | ".join(
            "%.2f" % mib(r["groups"].get(key, {}).get("compressed", 0)) for r in templates)))
    lines.append("| lib | %s |" % " | ".join(
        "%.2f" % mib(sum(v["compressed"] for k, v in r["groups"].items() if k.startswith("lib"))) for r in templates))
    lines.append("| 其余 (assets, 松散资源, 清单, 签名) | %s |" % " | ".join(
        "%.2f" % mib(sum(v["compressed"] for k, v in r["groups"].items() if k not in dict(GROUP_ROWS) and not k.startswith("lib")))
        for r in templates))
    packages = (templates[0]["dex"].get("packages") or {}) if templates else {}
    if packages:
        lines += ["", "### DEX 归属 (%s, 原始 MiB)" % templates[0]["name"], "", "| 包 | 原始 MiB |", "| --- | ---: |"]
        for name in DEX_ROWS:
            value = dex_row(packages, name)
            lines.append("| `%s` | %s |" % (name, "%.2f" % mib(value) if value is not None else "-"))
    lines += ["", "## resources.arsc 按语言", ""]
    for report in templates:
        arsc = report["arsc"]
        summary = arsc["summary"]
        lines += ["### %s" % report["name"], "",
                  "resources.arsc %s 字节 (%s, zip 内 %s 字节), 全局字符串池 %s 字节, 多语言共享的字符串 %s 字节. "
                  "宿主 10 种非默认语言合计可裁 %s 字节 (%.2f MiB), 依赖库独有的 %d 种语言合计 %s 字节 (%.2f MiB), 默认配置 %s 字节." % (
                      format(arsc["arscBytes"], ","), "不压缩存储" if arsc["arscStored"] else "压缩存储",
                      format(arsc["arscZipBytes"], ","), format(arsc["globalStringPoolBytes"], ","),
                      format(arsc["sharedStringBytes"], ","), format(summary["hostLocaleRemovableBytes"], ","),
                      mib(summary["hostLocaleRemovableBytes"]), summary["libraryLocales"],
                      format(summary["libraryLocaleRemovableBytes"], ","), mib(summary["libraryLocaleRemovableBytes"]),
                      format(summary["defaultBytes"], ",")), "",
                  "可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.", "",
                  "| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |",
                  "| --- | ---: | ---: | ---: | ---: | ---: | ---: |"]
        rows = arsc["locales"]
        shown = [DEFAULT_LOCALE] if DEFAULT_LOCALE in rows else []
        shown += [name for name in rows if rows[name]["host"]]
        shown += [name for name in rows if name not in shown][:10]
        for name in shown:
            row = rows[name]
            lines.append("| %s%s | %s | %.1f | %s | %s (%d) | %d | %d (%s) |" % (
                name, "" if row["host"] or name == DEFAULT_LOCALE else " (库)", format(row["removableBytes"], ","),
                row["removableBytes"] / KIB, format(row["typeChunkBytes"], ","), format(row["exclusiveStringBytes"], ","),
                row["exclusiveStrings"], row["entries"], row["exclusiveFiles"], format(row["exclusiveFileBytes"], ",")))
        lines.append("")
    if document["samples"]:
        lines += ["## 打包样例", "", "| 样例 | APK | 字节 | MiB | DEX | resources.arsc | res | lib |", "| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |"]
        for sample in document["samples"]:
            groups = sample["groups"]
            lib = sum(v for k, v in groups.items() if k.startswith("lib"))
            lines.append("| %s | %s | %s | %.2f | %.2f | %.2f | %.2f | %.2f |" % (
                sample["label"], sample["name"], format(sample["bytes"], ","), mib(sample["bytes"]), mib(groups.get("dex", 0)),
                mib(groups.get("resources.arsc", 0)), mib(groups.get("res", 0)), mib(lib)))
        lines.append("")
    if document.get("comparison"):
        lines += ["## 与早先基线比较 (%s)" % document["comparison"]["baseline"], "", "| 项 | 早先 | 现在 | 差 |", "| --- | ---: | ---: | ---: |"]
        for row in document["comparison"]["rows"]:
            lines.append("| %s | %s | %s | %s |" % (row["item"], format(row["before"], ",") if row["before"] is not None else "-",
                                                  format(row["after"], ",") if row["after"] is not None else "-",
                                                  "%+d" % row["delta"] if row["delta"] is not None else "-"))
        lines.append("")
    lines += ["## 原始报告", "", "下面是 `apk_size_report.py` 对模板的完整输出.", ""]
    args = types.SimpleNamespace(dex_depth=4, dex_min_kib=60, top=30)
    raw = apk_size_report.render_markdown(templates, {}, args)
    lines += ["#" + line if line.startswith("#") else line for line in raw.splitlines()[2:]]
    return "\n".join(lines).rstrip() + "\n"


def compare(document, baseline_path):
    with open(baseline_path, encoding="utf-8") as stream:
        baseline = json.load(stream)
    rows = []

    def add(item, before, after):
        rows.append({"item": item, "before": before, "after": after,
                     "delta": after - before if before is not None and after is not None else None})

    old_templates = {apk_size_report.apk_key(r["name"]): r for r in baseline.get("templates", [])}
    for report in document["templates"]:
        old = old_templates.get(apk_size_report.apk_key(report["name"]))
        add(report["name"], old["bytes"] if old else None, report["bytes"])
        old_locales = old["arsc"]["locales"] if old else {}
        add(report["name"] + " resources.arsc", old["arsc"]["arscBytes"] if old else None, report["arsc"]["arscBytes"])
        for name, row in report["arsc"]["locales"].items():
            if row["host"] or name == DEFAULT_LOCALE:
                add("%s arsc %s" % (report["name"], name), old_locales.get(name, {}).get("removableBytes"), row["removableBytes"])
    old_samples = {s["label"]: s for s in baseline.get("samples", [])}
    for sample in document["samples"]:
        old = old_samples.get(sample["label"])
        add("sample " + sample["label"], old["bytes"] if old else None, sample["bytes"])
    return {"baseline": os.path.basename(baseline_path), "rows": rows}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--template", action="append", default=[], help="inrt template APK (repeatable)")
    parser.add_argument("--sample", action="append", default=[], help="LABEL=APK of a packaged sample app (repeatable)")
    parser.add_argument("--source", help="free text recorded as the source (commit, versionCode, plugin)")
    parser.add_argument("--json")
    parser.add_argument("--markdown")
    parser.add_argument("--compare", help="earlier baseline JSON written by this script")
    parser.add_argument("--apkanalyzer")
    parser.add_argument("--no-dex", action="store_true")
    parser.add_argument("--arsc", help="print the per-locale table of this APK and exit")
    args = parser.parse_args(argv)

    if args.arsc:
        result = apk_arsc(args.arsc)
        print("resources.arsc %s bytes, string pool %s, shared strings %s" % (
            format(result["arscBytes"], ","), format(result["globalStringPoolBytes"], ","), format(result["sharedStringBytes"], ",")))
        for name, row in result["locales"].items():
            print("  %-14s removable %10s  chunks %10s  strings %10s (%5d)  entries %6d  files %d" % (
                name, format(row["removableBytes"], ","), format(row["typeChunkBytes"], ","),
                format(row["exclusiveStringBytes"], ","), row["exclusiveStrings"], row["entries"], row["exclusiveFiles"]))
        return 0
    if not args.template:
        parser.error("--template is required (or --arsc)")

    apkanalyzer = None if args.no_dex else apk_size_report.find_apkanalyzer(args.apkanalyzer)
    if not args.no_dex and not apkanalyzer:
        print("apkanalyzer not found; pass --apkanalyzer or --no-dex", file=sys.stderr)
        return 2
    templates = []
    for path in args.template:
        report = apk_size_report.analyze(path, apkanalyzer, not args.no_dex, 30, 32 * KIB)
        report["arsc"] = apk_arsc(path)
        # The ABI splits share the DEX files; the package table is kept once.
        # zh-CN: 各 ABI 分包的 DEX 相同, 包表只保留一份.
        if templates and report["dex"].get("total") and report["dex"].get("total") == templates[0]["dex"].get("total"):
            report["dex"].pop("packages", None)
            report["dex"]["packagesSameAs"] = templates[0]["name"]
        templates.append(report)
    samples = []
    for item in args.sample:
        label, _, path = item.partition("=")
        if not path:
            parser.error("--sample needs LABEL=APK")
        samples.append(sample_report(label, path))
    document = {"schema": SCHEMA, "generatedAt": datetime.datetime.now().isoformat(timespec="seconds"),
                "source": args.source, "templates": templates, "samples": samples}
    if args.compare:
        document["comparison"] = compare(document, args.compare)
    if args.json:
        Path(args.json).parent.mkdir(parents=True, exist_ok=True)
        with open(args.json, "w", encoding="utf-8", newline="\n") as stream:
            json.dump(document, stream, ensure_ascii=False, indent=1)
            stream.write("\n")
    if args.markdown:
        Path(args.markdown).parent.mkdir(parents=True, exist_ok=True)
        with open(args.markdown, "w", encoding="utf-8", newline="\n") as stream:
            stream.write(render(document))
    for report in templates:
        summary = report["arsc"]["summary"]
        print("%s: %s bytes (%.2f MiB); arsc %s bytes, host locales removable %s, library locales %d removable %s" % (
            report["name"], format(report["bytes"], ","), mib(report["bytes"]), format(report["arsc"]["arscBytes"], ","),
            format(summary["hostLocaleRemovableBytes"], ","), summary["libraryLocales"],
            format(summary["libraryLocaleRemovableBytes"], ",")))
    for sample in samples:
        print("sample %s: %s bytes (%.2f MiB)" % (sample["label"], format(sample["bytes"], ","), mib(sample["bytes"])))
    for row in (document.get("comparison") or {}).get("rows", []):
        if row["delta"]:
            print("  delta %s: %+d" % (row["item"], row["delta"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
