"""Size gate of the inrt template (docs/inrt-slim/ROADMAP.md P7.1): the universal template APK may not grow more than a
limit over the baseline recorded in tools/size/inrt-size-budget.json.

Usage:
  py -3.12 -I tools/size/inrt_size_gate.py [--apk APK] [--budget FILE] [--apkanalyzer PATH] [--no-dex]
  py -3.12 -I tools/size/inrt_size_gate.py --update --source "host <commit>, <how it was built>" [--apk APK] [--budget FILE]

The APK defaults to the newest of `app/build/outputs/apk/inrt/release/*universal*.apk` (`:app:assembleInrtRelease`) and
`app/build/runtime-kit/*-universal/template.apk` (`:app:generateRuntimeKit`, the copy the Runtime Kit ships). The gate
measures the APK without its APK Signing Block, so a signed local build and the unsigned build of CI (no sign.properties)
compare alike. It exits with status 1 when the template is more than `limitBytes` bigger than the baseline and then prints
where it grew: the zip groups (compressed bytes), the DEX packages (defined bytes as `apkanalyzer dex packages` counts
them, uncompressed; skipped with --no-dex or when apkanalyzer is not found), the resources.arsc locales, and how to fix it
(tools/size/inrt_gate_hints.py). A template that shrank by more than the limit passes with a note to lock the gain in.
Status 2: no APK, or an unreadable budget.

`--update` measures the APK and rewrites the baseline of the budget file (the limit stays; edit `limitBytes` by hand). Do
it in the commit that explains an intended growth, or after a size reduction, with the same build as the gate (a local
`:app:assembleInrtRelease` or the Runtime Kit), and name the commit and the build in `--source`.

zh-CN: inrt 模板的体积门禁 (docs/inrt-slim/ROADMAP.md P7.1): universal 模板 APK 比 tools/size/inrt-size-budget.json 记录的基线
大出的部分不得超过上限. APK 默认取 `app/build/outputs/apk/inrt/release/*universal*.apk` (`:app:assembleInrtRelease`) 与
`app/build/runtime-kit/*-universal/template.apk` (`:app:generateRuntimeKit`, 即 Runtime Kit 里的那份) 中较新的一个. 门禁量的是去掉
APK 签名块之后的字节, 所以本机签名的构建与 CI 不签名的构建 (没有 sign.properties) 可以直接比较. 模板比基线大出 `limitBytes` 以上时
退出码为 1, 并列出涨在哪里: zip 分组 (压缩字节), DEX 包 (`apkanalyzer dex packages` 统计的定义字节, 未压缩; 带 --no-dex 或找不到
apkanalyzer 时跳过), resources.arsc 各语言, 以及改法 (tools/size/inrt_gate_hints.py). 模板比基线小出上限以上时照样通过, 并提示更新基线
守住成果. 退出码 2: 找不到 APK, 或预算文件读不了.

`--update` 量一次 APK, 改写预算文件的基线 (上限不变; 改 `limitBytes` 要手工编辑). 在说明有意增长的提交里做, 或在体积降低之后做; 用与
门禁相同的构建 (本机 `:app:assembleInrtRelease` 或 Runtime Kit), 在 `--source` 写明提交与构建方式.

Created by Claude (Opus 5.5) on Nov 27, 2026.
"""
from __future__ import annotations

import argparse
import datetime
import json
import struct
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import apk_size_report  # noqa: E402
import inrt_gate_hints as hints  # noqa: E402
import inrt_size_baseline as baseline  # noqa: E402

ROOT = HERE.parent.parent
BUDGET = HERE / "inrt-size-budget.json"
SCHEMA = "autojs.inrt-size-budget/v1"
KIB = 1024
# DEX packages below this many defined bytes are not recorded (the file stays small); they count as 0 in the comparison.
# zh-CN: 定义字节低于此值的 DEX 包不记录 (文件保持精简), 比较时按 0 计.
DEX_KEEP_BYTES = 2 * KIB
ROW_MIN_BYTES = KIB
ROWS_SHOWN = 12
CHILD_SHARE = 0.8
SIGNING_BLOCK_MAGIC = b"APK Sig Block 42"
UPDATE_HELP = (
    "Update: py -3.12 -I tools/size/inrt_size_gate.py --update --source \"host <commit>, <build>\" after building the template "
    "(:app:assembleInrtRelease, BUILD_GATE_LOCAL=1 not needed); limitBytes (102400 = 100 KiB, decision D77 in docs/inrt-slim/ROADMAP.md) "
    "is edited by hand, only by the maintainer. zh-CN: 构建模板之后运行同一条命令更新基线, 在 --source 写明提交与构建方式; "
    "limitBytes = 102,400 (100 KiB) 是维护者的决定 (docs/inrt-slim/ROADMAP.md D77), 只由维护者手工修改."
)


def signing_block_bytes(path: Path) -> int:
    """Bytes of the APK Signing Block (0 for an unsigned or v1-only APK)."""
    with open(path, "rb") as stream:
        stream.seek(0, 2)
        size = stream.tell()
        tail_size = min(size, 65536 + 22)
        stream.seek(size - tail_size)
        tail = stream.read()
        eocd = tail.rfind(b"PK\x05\x06")
        if eocd < 0:
            raise ValueError("no end of central directory: %s" % path)
        central = struct.unpack_from("<I", tail, eocd + 16)[0]
        if central < 24:
            return 0
        stream.seek(central - 24)
        footer = stream.read(24)
        if footer[8:] != SIGNING_BLOCK_MAGIC:
            return 0
        return struct.unpack_from("<Q", footer, 0)[0] + 8


def res_files(path: Path):
    """{zip entry under res/: (resource type, entry name)} from the resources.arsc of the APK (release builds shorten the
    file names, so the type comes from the table).
    zh-CN: 从 APK 的 resources.arsc 得到 {res/ 下的条目: (资源类型, 资源名)} (release 构建缩短了文件名, 类型只能从表里取)."""
    with zipfile.ZipFile(path) as archive:
        data = archive.read("resources.arsc")
    _, header_size, total = struct.unpack_from("<HHI", data, 0)
    pool = None
    result = {}
    position = header_size
    while position < total:
        chunk_type, chunk_header, chunk_size = struct.unpack_from("<HHI", data, position)
        if chunk_type == baseline.RES_STRING_POOL_TYPE and pool is None:
            pool = baseline._read_strings(data, position)
        elif chunk_type == baseline.RES_TABLE_PACKAGE_TYPE and pool is not None:
            type_strings, _, key_strings = struct.unpack_from("<III", data, position + 268)
            if not (chunk_header <= type_strings < chunk_size and chunk_header <= key_strings < chunk_size):
                position += chunk_size
                continue
            types = baseline._read_strings(data, position + type_strings)
            keys = baseline._read_strings(data, position + key_strings)
            inner = position + chunk_header
            while inner < position + chunk_size:
                inner_type, inner_header, inner_size = struct.unpack_from("<HHI", data, inner)
                if inner_type == baseline.RES_TABLE_TYPE_TYPE:
                    type_id, flags, _, count, entries_start = struct.unpack_from("<BBHII", data, inner + 8)
                    for relative in baseline._entry_offsets(data, inner, inner_header, flags, count):
                        entry = inner + entries_start + relative
                        first, entry_flags, key = struct.unpack_from("<HHI", data, entry)
                        key_index = first if entry_flags & baseline.FLAG_COMPACT else key
                        for index in baseline._string_values(data, entry):
                            if index < len(pool) and pool[index].startswith("res/"):
                                result[pool[index]] = (types[type_id - 1] if 0 < type_id <= len(types) else "?",
                                                       keys[key_index] if key_index < len(keys) else "?")
                inner += inner_size
        position += chunk_size
    return result


def res_types(path: Path):
    """({resource type: compressed bytes of its res/ files}, [(compressed bytes, "type/name")]) of the APK."""
    names = res_files(path)
    by_type, files = {}, []
    with zipfile.ZipFile(path) as archive:
        for info in archive.infolist():
            if info.filename.startswith("res/") and not info.is_dir():
                kind, name = names.get(info.filename, ("(not in the table)", info.filename))
                by_type[kind] = by_type.get(kind, 0) + info.compress_size
                files.append((info.compress_size, kind, name))
    files.sort(reverse=True)
    return dict(sorted(by_type.items())), files


def measure(path: Path, apkanalyzer=None, with_dex=True):
    report = apk_size_report.analyze(str(path), apkanalyzer, with_dex and apkanalyzer is not None, 0, DEX_KEEP_BYTES)
    signing = signing_block_bytes(path)
    arsc = baseline.apk_arsc(str(path))
    locales = {}
    library = 0
    for name, row in arsc["locales"].items():
        if row["host"] or name == baseline.DEFAULT_LOCALE:
            locales[name] = row["removableBytes"]
        else:
            library += row["removableBytes"]
    locales["(library locales)"] = library
    result = {
        "apk": path.name,
        "bytes": report["bytes"],
        "signingBlockBytes": signing,
        "measuredBytes": report["bytes"] - signing,
        "groups": {name: row["compressed"] for name, row in report["groups"].items()},
        "resTypes": res_types(path)[0],
        "arscLocales": dict(sorted(locales.items())),
    }
    packages = report["dex"].get("packages")
    if packages is not None:
        result["dexPackages"] = {name: row["bytes"] for name, row in sorted(packages.items())}
    return result


def find_apk(root: Path):
    candidates = list((root / "app/build/outputs/apk/inrt/release").glob("*universal*.apk"))
    candidates += list((root / "app/build/runtime-kit").glob("*-universal/template.apk"))
    candidates = [path for path in candidates if path.is_file()]
    return max(candidates, key=lambda path: path.stat().st_mtime) if candidates else None


def load_budget(path: Path):
    document = json.loads(path.read_text(encoding="utf-8"))
    if document.get("schema") != SCHEMA or "baseline" not in document or "limitBytes" not in document:
        raise ValueError("%s is not a %s file" % (path, SCHEMA))
    return document


def deltas(before: dict, after: dict):
    return {name: after.get(name, 0) - before.get(name, 0) for name in set(before) | set(after)}


def specific_rows(before: dict, after: dict):
    """The DEX packages to show: growth of at least ROW_MIN_BYTES, apart from a package whose child package carries
    CHILD_SHARE of its growth (the child is shown instead).
    zh-CN: 要列出的 DEX 包: 增长至少 ROW_MIN_BYTES; 某个子包占了父包增长的 CHILD_SHARE 以上时只列子包."""
    delta = deltas(before, after)
    grown = {name: value for name, value in delta.items() if value >= ROW_MIN_BYTES}
    rows = []
    for name, value in grown.items():
        if any(child.startswith(name + ".") and child_value >= CHILD_SHARE * value for child, child_value in grown.items()):
            continue
        rows.append((name, value))
    # A new package subtree shows as its topmost new package.
    # zh-CN: 新出现的整棵包只列最上层的新包.
    new = {name for name, _ in rows if name not in before}
    rows = [(name, value) for name, value in rows
            if not any(name.startswith(other + ".") for other in new if other != name)]
    rows.sort(key=lambda row: (-row[1], row[0]))
    return rows


def table(title, header, rows):
    lines = [title, "  %-56s %14s %14s %12s" % header]
    lines += ["  %-56s %14s %14s %12s%s" % (name, "{:,}".format(old) if old is not None else "-", "{:,}".format(new),
                                            "{:+,}".format(new - (old or 0)), note) for name, old, new, note in rows]
    return lines


def explain(base: dict, now: dict, apk: Path = None):
    lines = []
    group_rows = [(name, base["groups"].get(name), now["groups"].get(name, 0), "")
                  for name, value in sorted(deltas(base["groups"], now["groups"]).items(), key=lambda kv: -kv[1])
                  if abs(value) >= ROW_MIN_BYTES]
    if group_rows:
        lines += table("zip groups (compressed bytes):", ("group", "baseline", "now", "delta"), group_rows)
    type_rows = [(name, base.get("resTypes", {}).get(name), now["resTypes"].get(name, 0), "")
                 for name, value in sorted(deltas(base.get("resTypes", {}), now["resTypes"]).items(), key=lambda kv: -kv[1])
                 if abs(value) >= ROW_MIN_BYTES]
    if type_rows:
        lines += table("res/ files by resource type (compressed bytes):", ("type", "baseline", "now", "delta"), type_rows)
        grown = [name for name, old, new, _ in type_rows if new - (old or 0) > 0]
        if grown and apk is not None:
            largest = [entry for entry in res_types(apk)[1] if entry[1] in grown][:ROWS_SHOWN // 2]
            lines.append("  largest files now in the types that grew: " + ", ".join(
                "%s/%s %s" % (kind, name, "{:,}".format(size)) for size, kind, name in largest))
    if "dexPackages" in base and "dexPackages" in now:
        rows = specific_rows(base["dexPackages"], now["dexPackages"])
        if rows:
            shown = [(name, base["dexPackages"].get(name), now["dexPackages"].get(name, 0),
                      "" if name in base["dexPackages"] else "  (not in the baseline: new, or under %d KiB then)" % (
                          DEX_KEEP_BYTES // KIB)) for name, _ in rows[:ROWS_SHOWN]]
            lines += table("DEX packages that grew (defined bytes, uncompressed; %d of %d rows):" % (len(shown), len(rows)),
                           ("package", "baseline", "now", "delta"), shown)
    elif "dexPackages" in base:
        lines.append("DEX packages: not measured (apkanalyzer not found or --no-dex); pass --apkanalyzer to see them")
    locale_rows = [(name, base["arscLocales"].get(name), now["arscLocales"].get(name, 0), "")
                   for name, value in sorted(deltas(base["arscLocales"], now["arscLocales"]).items(), key=lambda kv: -kv[1])
                   if abs(value) >= ROW_MIN_BYTES]
    if locale_rows:
        lines += table("resources.arsc by locale (bytes a locale cut removes):", ("locale", "baseline", "now", "delta"),
                       locale_rows)
    return lines


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--apk", help="the universal template APK (default: the newest build of the repository)")
    parser.add_argument("--budget", default=str(BUDGET))
    parser.add_argument("--apkanalyzer")
    parser.add_argument("--no-dex", action="store_true", help="skip the DEX packages (no apkanalyzer)")
    parser.add_argument("--update", action="store_true", help="rewrite the baseline of the budget file from the APK")
    parser.add_argument("--source", help="with --update: the commit and the build the baseline comes from")
    parser.add_argument("--root", default=str(ROOT), help=argparse.SUPPRESS)
    args = parser.parse_args(argv)
    apk = Path(args.apk) if args.apk else find_apk(Path(args.root))
    if apk is None or not apk.is_file():
        print("no template APK%s; build :app:assembleInrtRelease (or :app:generateRuntimeKit) first, or pass --apk" % (
            " at " + str(apk) if apk else ""), file=sys.stderr)
        return 2
    budget_path = Path(args.budget)
    apkanalyzer = None if args.no_dex else apk_size_report.find_apkanalyzer(args.apkanalyzer)
    if args.update:
        if not args.source:
            print("--update needs --source (the commit and the build)", file=sys.stderr)
            return 2
        document = load_budget(budget_path) if budget_path.is_file() else {"schema": SCHEMA, "limitBytes": 100 * KIB}
        if apkanalyzer is None and not args.no_dex:
            print("apkanalyzer not found: the baseline needs the DEX packages; pass --apkanalyzer", file=sys.stderr)
            return 2
        now = measure(apk, apkanalyzer, not args.no_dex)
        old = document.get("baseline")
        now = {"source": args.source, "measuredAt": datetime.date.today().isoformat(), **now}
        document = {"schema": SCHEMA, "about": UPDATE_HELP, "limitBytes": document["limitBytes"], "baseline": now}
        budget_path.write_text(json.dumps(document, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
        print("baseline updated: %s %s bytes without the signing block%s" % (
            now["apk"], "{:,}".format(now["measuredBytes"]),
            "" if not old else " (was %s, %s)" % ("{:,}".format(old["measuredBytes"]),
                                                  "{:+,}".format(now["measuredBytes"] - old["measuredBytes"]))))
        return 0
    try:
        document = load_budget(budget_path)
    except (OSError, ValueError) as error:
        print("budget unreadable: %s" % error, file=sys.stderr)
        return 2
    base, limit = document["baseline"], document["limitBytes"]
    now = measure(apk, apkanalyzer, not args.no_dex and "dexPackages" in base)
    growth = now["measuredBytes"] - base["measuredBytes"]
    summary = "%s %s bytes without the signing block, baseline %s (%s), %s (%+.2f%%), limit %s" % (
        now["apk"], "{:,}".format(now["measuredBytes"]), "{:,}".format(base["measuredBytes"]), base.get("source", "?"),
        "{:+,}".format(growth), 100.0 * growth / base["measuredBytes"], "{:+,}".format(limit))
    if growth > limit:
        print("FAIL size gate: " + summary)
        for line in explain(base, now, apk):
            print(line)
        hints.show("size")
        return 1
    print("PASS size gate: " + summary)
    if growth < -limit:
        print("note: the template is %s bytes below the baseline; lock the gain in with --update (see the docstring)" % (
            "{:,}".format(-growth)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
