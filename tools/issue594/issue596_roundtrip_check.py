"""Runs the issue #596 round trip tests on a device and counts the results by group (docs/issues/ROADMAP.md P1.1 - P1.3, P6.1 - P6.2, P8.1 - P8.2, P9.1 - P9.2, P12.2, P15.2, P26.1 - P26.2).

Tests: LaunchConfigReversedAliasRoundTripTest (groups a - f), RemoteProjectConfigCloneReversedAliasTest (clone),
ProjectConfigFallbackCoverageTest (groups g - q) and, with --expect fixed only, ProjectConfigCanonicalKeysTest
(group u, "Use canonical keys" of issue #598, D16; builds before P12.2 do not have it).
The outputs of groups c and d are written by the tests to `files/issue596-roundtrip/` of the host; --save-evidence keeps
them in a local directory, --compare checks them byte by byte against a directory saved before.
The times of group p are written to `files/issue596-p8-perf/` and printed. The outputs of the combo cases of group u are
written to `files/issue598-canonical-keys/` and pulled into --work.

    py -3.12 -I tools/issue594/issue596_roundtrip_check.py -s SERIAL --work DIR
        [--host-apk APK --test-apk APK] [--save-evidence DIR] [--compare DIR] [--expect baseline|p6-red|p8-red|p9-red|p15-red|p26-red|fixed] [--why]

--expect baseline (before P1.2): groups a, b and clone are expected to fail (the defect), groups c and d to pass.
--expect p6-red (after P1.2, before P6.2): exactly the cases of groups b, e and f whose key is one of the 10 launchConfig
aliases that the regex fallback lacked (D7) are expected to fail, all other cases to pass.
--expect p8-red (after P6.2, before P8.2): groups a - f and clone are expected to pass; in groups g, h, i and p exactly the
cases that rely on D9 - D11 are expected to fail (all of group g, the canonical keys id / number / time of group h, the
cases of groups i and p listed in P8_RED). Under baseline and p6-red groups g - p are expected as under p8-red.
--expect p9-red (after P8.2, before P9.2): exactly the cases listed in P9_RED are expected to fail (the cases of groups j - m
and p that rely on D13 - D15, and the canonical keys of the buildInfo section of group h, now looked up by that name), all
other cases to pass. Under baseline, p6-red and p8-red the cases of P9_RED are expected to fail as well, and groups j - m
are expected as under p9-red.
--expect p15-red (after P9.2, before P15.2): exactly the cases of groups n and o listed in P15_RED are expected to fail
(key names written with escapes, D18, and unquoted keys, values and section names, D19), all other cases to pass.
Under all the earlier expectations groups n and o are expected as under p15-red.
--expect p26-red (after P15.2, before P26.2): exactly the cases of group q listed in P26_RED are expected to fail (unquoted
list items, D27), all other cases to pass. Under all the earlier expectations group q is expected as under p26-red.
--expect fixed (default): all groups are expected to pass.
--why prints the first line of the failure message of each failed case.

The originals are backed up into --work once and are not put back by this script (see device_common.py).

zh-CN:

在设备上运行 issue #596 的往返测试, 按分组统计结果 (docs/issues/ROADMAP.md P1.1 - P1.3, P6.1 - P6.2, P8.1 - P8.2, P9.1 - P9.2, P12.2, P15.2, P26.1 - P26.2).
只在 --expect fixed 时另跑 ProjectConfigCanonicalKeysTest (u 组, issue #598 的 "改用规范键名", D16; P12.2 之前的构建没有这个类),
其 combo 用例的输出写到 `files/issue598-canonical-keys/` 并拉取到 --work. c 组与 d 组的输出由测试写到宿主的
`files/issue596-roundtrip/`; --save-evidence 把它们保存到本地目录, --compare 与此前保存的目录逐字节比对. p 组的耗时写到
`files/issue596-p8-perf/` 并打印.
--expect baseline (P1.2 之前): a, b 与 clone 组应失败 (缺陷所在), c, d 组应通过. --expect p6-red (P1.2 之后, P6.2 之前):
b, e, f 组中键为正则兜底缺少的 10 个 launchConfig 别名 (D7) 的用例应失败, 恰好这些, 其余用例应通过.
--expect p8-red (P6.2 之后, P8.2 之前): a - f 组与 clone 组应通过; g, h, i, p 组中依赖 D9 - D11 的用例应失败, 恰好这些
(g 组全部, h 组的规范键 id / number / time, i 组与 p 组中列在 P8_RED 的用例). baseline 与 p6-red 下 g - p 组的预期与 p8-red 相同.
--expect p9-red (P8.2 之后, P9.2 之前): 恰好列在 P9_RED 的用例应失败 (j - m 组与 p 组中依赖 D13 - D15 的用例, 以及 h 组
buildInfo 段的规范键, 现按该段名取段), 其余用例应通过. baseline, p6-red 与 p8-red 下 P9_RED 的用例同样应失败, j - m 组的预期与 p9-red 相同.
--expect p15-red (P9.2 之后, P15.2 之前): 恰好 n, o 组中列在 P15_RED 的用例应失败 (用转义写的键名, D18; 未加引号的键, 值与段名, D19),
其余用例应通过. 更早的各个预期下, n, o 组的预期与 p15-red 相同.
--expect p26-red (P15.2 之后, P26.2 之前): 恰好 q 组中列在 P26_RED 的用例应失败 (未加引号的列表项, D27), 其余用例应通过.
更早的各个预期下, q 组的预期与 p26-red 相同.
--expect fixed (默认): 全部应通过. --why 打印每个失败用例的失败信息首行.
原包只备份一次到 --work, 本脚本不装回 (见 device_common.py).
"""
from __future__ import annotations

import argparse
import pathlib
import shutil
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from device_common import HOST_FILES, adb, backup, install, instrument  # noqa: E402

PACKAGE = "org.autojs.autojs.apkbuilder.template"
ROUND_TRIP = f"{PACKAGE}.LaunchConfigReversedAliasRoundTripTest"
CLONE = f"{PACKAGE}.RemoteProjectConfigCloneReversedAliasTest"
FALLBACK = f"{PACKAGE}.ProjectConfigFallbackCoverageTest"
CANONICAL = f"{PACKAGE}.ProjectConfigCanonicalKeysTest"
EVIDENCE = f"{HOST_FILES}/issue596-roundtrip"
PERF_EVIDENCE = f"{HOST_FILES}/issue596-p8-perf"
CANONICAL_EVIDENCE = f"{HOST_FILES}/issue598-canonical-keys"
GROUPS = ("a", "b", "c", "d", "e", "f", "clone", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "u")
# Group u exists from P12.2 on and runs only with --expect fixed.
# zh-CN: u 组自 P12.2 起才有, 只在 --expect fixed 时运行.
FIXED_ONLY_GROUPS = {"u"}
P8_GROUPS = {"g", "h", "i", "p"}
P9_GROUPS = {"j", "k", "l", "m"}
P15_GROUPS = {"n", "o"}
P26_GROUPS = {"q"}
FAILING_IN_BASELINE = {"a", "b", "clone"}
# The launchConfig aliases that the regex fallback parser lacked before P6.2 (D7).
D7_ALIASES = {"showLogs", "displayLogs", "showSplash", "hideSplash", "showLauncher", "hideLauncher",
              "bootRun", "bootAutoStart", "autoStartOnBoot", "splashText"}
# The canonical keys of the build section that the regex fallback parser lacked before P8.2 (D10).
D10_BUILD_KEYS = {"id", "number", "time"}
# The cases of groups i and p that fail before P8.2 (D9 - D11, and the list values read in one pass); the others pass before and after.
# zh-CN: i 组与 p 组中在 P8.2 之前失败的用例 (D9 - D11, 以及一遍读取的列表值); 其余用例修复前后都通过.
P8_RED = {
    "i": {"node-permissions-after", "agent-id-before-build", "agent-id-after-build", "node-generic-words",
          "bun-generic-words", "agent-generic-words", "string-brackets-and-section-names", "escaped-quotes-in-section",
          "comments-with-brackets", "truncated-node-at-end", "truncated-agent-at-end", "section-name-case-variants",
          "no-root-object", "string-list-with-commas"},
    "p": {"node-section-1mb", "assets-1mb"},
}
# The cases that fail before P9.2 (D13 - D15); the other cases of groups j - m are controls that pass before and after.
# zh-CN: 在 P9.2 之前失败的用例 (D13 - D15); j - m 组的其余用例是修复前后都通过的对照.
P9_RED = {
    "h": {"buildInfo-id", "buildInfo-number", "buildInfo-time"},
    "j": {"launch", "Launch-capitalized", "launch_config", "LaunchConfig-capitalized", "buildInfo", "build_info",
          "BUILD-upper-case", "launch-and-buildInfo", "launchConfig-then-launch", "launch-null"},
    "k": {"quote-and-backslash-in-name", "value-ending-with-backslash", "control-escapes-in-slug",
          "slash-and-apostrophe-in-main", "unicode-escapes-in-name-and-versionName", "backslash-newline-in-name",
          "escapes-in-lists", "tab-in-build-id"},
    "l": {"single-quoted-base", "mixed-quotes", "single-quoted-lists", "brackets-in-single-quoted-string",
          "brackets-in-single-quoted-string-before-node", "double-quoted-keys-in-single-quoted-string",
          "single-quoted-node-section", "single-quoted-generic-words-at-top-level", "single-quoted-build-section"},
    "m": {"escaped-apostrophe-in-single-quoted-name", "double-quotes-in-single-quoted-name",
          "single-quoted-launch-alias-with-escapes", "single-quoted-buildInfo-with-tab", "escapes-in-single-quoted-list",
          "escaped-apostrophe-and-brackets-in-single-quoted-string", "unicode-in-single-quoted-icon"},
    "p": {"escaped-string-1mb", "single-quoted-string-1mb"},
}
# The cases that fail before P15.2 (D18 / D19). Counter examples the old patterns also got wrong (an escaped quote or a
# quote inside a literal followed by a key name, section names written with escapes or unquoted) are listed as well; the
# other two cases of group o pass before and after.
# zh-CN: 在 P15.2 之前失败的用例 (D18 / D19). 旧模式同样读错的反例 (被转义的引号或字面量中间的引号后接键名, 用转义写或
# 未加引号的段名) 也列在这里; o 组的另外两例修复前后都通过.
P15_RED = {
    "n": {"escaped-top-level-keys", "escaped-alias-keys", "escaped-keys-in-launchConfig-and-build", "escaped-section-names",
          "escaped-single-quoted-keys", "escaped-node-section-name", "escaped-bun-and-agent-section-names",
          "escaped-generic-words-outside-top-level", "escaped-quote-in-key-name"},
    "o": {"unquoted-keys-and-values", "unquoted-keys-quoted-values", "numbers-and-keywords-as-string-values",
          "unquoted-launchConfig-and-build", "unquoted-section-aliases", "unquoted-generic-words-at-top-level",
          "unquoted-node-section-name", "unquoted-permissions-in-node-section", "unquoted-generic-words-in-launchConfig",
          "quote-inside-unquoted-key"},
}
# The cases that fail before P26.2 (D27): the lists with unquoted items, semicolons, comments or empty items, which the fallback
# parser did not read before. The counter examples whose lists are not read (T121) keep the same key written before them and
# pass before and after.
# zh-CN: 在 P26.2 之前失败的用例 (D27): 含未加引号的项, 分号, 注释或空项的列表, 此前兜底不读. 列表不被读取的反例 (T121)
# 保留写在前面的同名键, 修复前后都通过.
P26_RED = {
    "q": {"unquoted-list-items", "mixed-quoted-and-unquoted-items", "special-characters-in-quoted-items",
          "numbers-and-keywords-as-items", "semicolons-and-comments-in-lists", "empty-items-and-trailing-comma",
          "unquoted-lists-in-node-bun-agent", "generic-word-lists"},
}


def group_of(name):
    """`LaunchConfigReversedAliasRoundTripTest#roundTrip[a-hideLogs-true]` -> `a`; the clone test -> `clone`."""
    if name.startswith("RemoteProjectConfigCloneReversedAliasTest#"):
        return "clone"
    if "[" in name:
        return name.split("[", 1)[1].split("-", 1)[0]
    return "?"


def key_of(name):
    """`LaunchConfigReversedAliasRoundTripTest#roundTrip[f-showLogs-true]` -> `showLogs`."""
    parts = name.split("[", 1)[-1].split("-")
    return parts[1] if "[" in name and len(parts) > 1 else ""


def label_of(name):
    """`ProjectConfigFallbackCoverageTest#fallback[h-build-id]` -> `build-id`."""
    return name.split("[", 1)[-1].rstrip("]").split("-", 1)[-1] if "[" in name else ""


def fails_before_p8(name):
    group, label = group_of(name), label_of(name)
    if group == "g":
        return True
    if group == "h":
        return label.rsplit("-", 1)[-1] in D10_BUILD_KEYS
    return label in P8_RED.get(group, set())


def fails_before_p9(name):
    return label_of(name) in P9_RED.get(group_of(name), set())


def fails_before_p15(name):
    return label_of(name) in P15_RED.get(group_of(name), set())


def fails_before_p26(name):
    return label_of(name) in P26_RED.get(group_of(name), set())


def should_fail(name, expect):
    group = group_of(name)
    if expect == "fixed":
        return False
    if expect == "p26-red" or group in P26_GROUPS:
        return fails_before_p26(name)
    if expect == "p15-red" or group in P15_GROUPS:
        return fails_before_p15(name)
    if expect == "p9-red" or group in P9_GROUPS:
        return fails_before_p9(name)
    if group in P8_GROUPS:
        return fails_before_p8(name) or fails_before_p9(name)
    if expect == "p8-red":
        return False
    if expect == "baseline" and group in FAILING_IN_BASELINE:
        return True
    return group in ("b", "e", "f") and key_of(name) in D7_ALIASES


def failure_messages(out):
    """{test name: first line of the failure stack} parsed from the raw `am instrument -r` output."""
    messages = {}
    current = {}
    stack_open = False
    for line in out.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: "):
            key, _, value = line.removeprefix("INSTRUMENTATION_STATUS: ").partition("=")
            current[key] = value
            stack_open = key == "stack"
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            if line.strip().endswith(("-1", "-2")):
                name = f"{current.get('class', '?').rsplit('.', 1)[-1]}#{current.get('test', '?')}"
                messages[name] = current.get("stack", "").strip()
            current = {}
            stack_open = False
        elif stack_open and not current.get("stack", "").strip():
            current["stack"] = line
    return messages


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    parser.add_argument("--save-evidence", help="local directory to keep the outputs of groups c and d")
    parser.add_argument("--compare", help="local directory saved before, compared byte by byte")
    parser.add_argument("--expect", choices=["baseline", "p6-red", "p8-red", "p9-red", "p15-red", "p26-red", "fixed"], default="fixed")
    parser.add_argument("--why", action="store_true", help="print the first line of the failure message of each failed case")
    args = parser.parse_args()

    serial = args.serial
    work = pathlib.Path(args.work).resolve()
    work.mkdir(parents=True, exist_ok=True)
    backup(serial, work)
    for apk in (args.host_apk, args.test_apk):
        if apk:
            install(serial, apk, "-d")
    adb(serial, "shell", "rm", "-rf", EVIDENCE, PERF_EVIDENCE, CANONICAL_EVIDENCE)

    classes = [ROUND_TRIP, CLONE, FALLBACK] + ([CANONICAL] if args.expect == "fixed" else [])
    results, out = instrument(serial, ",".join(classes))
    if not results:
        sys.exit("instrument: no results; " + " | ".join(out.strip().splitlines()[-4:])[:600])
    messages = failure_messages(out)
    failures = []
    for group in GROUPS:
        if group in FIXED_ONLY_GROUPS and args.expect != "fixed":
            continue
        names = [n for n in results if group_of(n) == group]
        passed = sum(results[n] == "pass" for n in names)
        failed = {n for n in names if results[n] != "pass"}
        expected = {n for n in names if should_fail(n, args.expect)}
        ok = bool(names) and failed == expected
        detail = f"{passed} passed, {len(failed)} failed of {len(names)}" + (f", expected {len(expected)} to fail" if expected else "")
        print(f"{'PASS' if ok else 'FAIL'} group {group}: {detail}")
        label = lambda n: n.split("[", 1)[-1].rstrip("]") if "[" in n else n.split("#", 1)[-1]
        if failed - expected:
            print(f"  failed unexpectedly: {', '.join(sorted(map(label, failed - expected)))}")
        if expected - failed:
            print(f"  passed unexpectedly: {', '.join(sorted(map(label, expected - failed)))}")
        for n in sorted(failed):
            if args.why or n not in expected:
                print(f"  why {label(n)}: {messages.get(n, '?')[:300]}")
        if not ok:
            failures.append(group)
    unknown = [n for n in results if group_of(n) not in GROUPS]
    if unknown:
        failures.append("unknown")
        print(f"FAIL unknown tests: {', '.join(unknown)}")

    pulled = work / "issue596-roundtrip"
    shutil.rmtree(pulled, ignore_errors=True)
    adb(serial, "pull", EVIDENCE, str(work), check=True)
    adb(serial, "shell", "rm", "-rf", EVIDENCE)
    files = sorted(p.name for p in pulled.iterdir()) if pulled.is_dir() else []
    print(f"info evidence: {len(files)} files of groups c and d")
    perf = work / "issue596-p8-perf"
    shutil.rmtree(perf, ignore_errors=True)
    adb(serial, "pull", PERF_EVIDENCE, str(work))
    adb(serial, "shell", "rm", "-rf", PERF_EVIDENCE)
    for p in sorted(perf.iterdir()) if perf.is_dir() else []:
        print(f"info perf {p.stem}: {p.read_text(encoding='utf-8').strip()}")
    if args.expect == "fixed":
        canonical = work / "issue598-canonical-keys"
        shutil.rmtree(canonical, ignore_errors=True)
        adb(serial, "pull", CANONICAL_EVIDENCE, str(work))
        adb(serial, "shell", "rm", "-rf", CANONICAL_EVIDENCE)
        count = len(list(canonical.iterdir())) if canonical.is_dir() else 0
        print(f"info canonical keys evidence: {count} files in {canonical}")
    if args.save_evidence:
        target = pathlib.Path(args.save_evidence).resolve()
        shutil.rmtree(target, ignore_errors=True)
        shutil.copytree(pulled, target)
        print(f"info evidence saved to {target}")
    if args.compare:
        before = pathlib.Path(args.compare).resolve()
        names = sorted(p.name for p in before.iterdir())
        differs = [n for n in names if not (pulled / n).is_file() or (pulled / n).read_bytes() != (before / n).read_bytes()]
        extra = sorted(set(files) - set(names))
        ok = not differs and not extra and bool(names)
        print(f"{'PASS' if ok else 'FAIL'} evidence identical to {before.name}: {len(names) - len(differs)}/{len(names)} same"
              + (f", differ {', '.join(differs)}" if differs else "") + (f", extra {', '.join(extra)}" if extra else ""))
        if not ok:
            failures.append("compare")

    print(f"{'PASS' if not failures else 'FAIL'} issue596 round trip ({args.expect}): "
          f"{sum(v == 'pass' for v in results.values())}/{len(results)} tests passed")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
