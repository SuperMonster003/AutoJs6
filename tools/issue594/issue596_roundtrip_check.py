"""Runs the issue #596 round trip tests on a device and counts the results by group (docs/issues/ROADMAP.md P1.1 - P1.3, P6.1 - P6.2).

Tests: LaunchConfigReversedAliasRoundTripTest (groups a - f) and RemoteProjectConfigCloneReversedAliasTest (clone).
The outputs of groups c and d are written by the tests to `files/issue596-roundtrip/` of the host; --save-evidence keeps
them in a local directory, --compare checks them byte by byte against a directory saved before.

    py -3.12 -I tools/issue594/issue596_roundtrip_check.py -s SERIAL --work DIR
        [--host-apk APK --test-apk APK] [--save-evidence DIR] [--compare DIR] [--expect baseline|p6-red|fixed]

--expect baseline (before P1.2): groups a, b and clone are expected to fail (the defect), groups c and d to pass.
--expect p6-red (after P1.2, before P6.2): exactly the cases of groups b, e and f whose key is one of the 10 launchConfig
aliases that the regex fallback lacked (D7) are expected to fail, all other cases to pass.
--expect fixed (default): all groups are expected to pass.

The originals are backed up into --work once and are not put back by this script (see device_common.py).

zh-CN:

在设备上运行 issue #596 的往返测试, 按分组统计结果 (docs/issues/ROADMAP.md P1.1 - P1.3). c 组与 d 组的输出由测试写到宿主的
`files/issue596-roundtrip/`; --save-evidence 把它们保存到本地目录, --compare 与此前保存的目录逐字节比对.
--expect baseline (P1.2 之前): a, b 与 clone 组应失败 (缺陷所在), c, d 组应通过. --expect p6-red (P1.2 之后, P6.2 之前):
b, e, f 组中键为正则兜底缺少的 10 个 launchConfig 别名 (D7) 的用例应失败, 恰好这些, 其余用例应通过. --expect fixed (默认): 全部应通过.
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
EVIDENCE = f"{HOST_FILES}/issue596-roundtrip"
GROUPS = ("a", "b", "c", "d", "e", "f", "clone")
FAILING_IN_BASELINE = {"a", "b", "clone"}
# The launchConfig aliases that the regex fallback parser lacked before P6.2 (D7).
D7_ALIASES = {"showLogs", "displayLogs", "showSplash", "hideSplash", "showLauncher", "hideLauncher",
              "bootRun", "bootAutoStart", "autoStartOnBoot", "splashText"}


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


def should_fail(name, expect):
    group = group_of(name)
    if expect == "fixed":
        return False
    if expect == "baseline" and group in FAILING_IN_BASELINE:
        return True
    return group in ("b", "e", "f") and key_of(name) in D7_ALIASES


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    parser.add_argument("--save-evidence", help="local directory to keep the outputs of groups c and d")
    parser.add_argument("--compare", help="local directory saved before, compared byte by byte")
    parser.add_argument("--expect", choices=["baseline", "p6-red", "fixed"], default="fixed")
    args = parser.parse_args()

    serial = args.serial
    work = pathlib.Path(args.work).resolve()
    work.mkdir(parents=True, exist_ok=True)
    backup(serial, work)
    for apk in (args.host_apk, args.test_apk):
        if apk:
            install(serial, apk, "-d")
    adb(serial, "shell", "rm", "-rf", EVIDENCE)

    results, out = instrument(serial, f"{ROUND_TRIP},{CLONE}")
    if not results:
        sys.exit("instrument: no results; " + " | ".join(out.strip().splitlines()[-4:])[:600])
    failures = []
    for group in GROUPS:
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
