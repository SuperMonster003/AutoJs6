"""Runs the issue #598 device tests of the project config page and the samples (docs/issues/ROADMAP.md P12.1 / P12.2).

Test class: Issue598ProjectConfigPageDeviceTest. samplesReadLikeBefore, pageOffersCanonicalKeysOnlyForAliasKeys and
pageRewritesProjectJsonWithCanonicalKeys always run; --package also runs packagedAppsKeepLaunchConfig, which packs the 3 layout
samples before and after P12.1 and the device project before and after "Use canonical keys" with the real APK Builder template
plugin (official signature, see packaged_usefeatures_check.py) and compares the project.json packed into each pair.
The screenshots of the page, the open overflow menu and the dialog, and the summary of the packed pairs, are pulled from
`files/issue598-page/` of the host into `<work>/issue598-page/`. Output: one PASS / FAIL line per test and the key values only.

    py -3.12 -I tools/issue594/issue598_page_check.py -s SERIAL --work DIR [--host-apk APK --test-apk APK --template-apk APK] [--package]

The originals are backed up into --work once and are not put back by this script; put them back with:

    py -3.12 -I tools/issue594/device_common.py restore -s SERIAL --work DIR

zh-CN:

运行 issue #598 项目配置页与样例的设备测试 (docs/issues/ROADMAP.md P12.1 / P12.2). 测试类 Issue598ProjectConfigPageDeviceTest:
samplesReadLikeBefore, pageOffersCanonicalKeysOnlyForAliasKeys 与 pageRewritesProjectJsonWithCanonicalKeys 总会运行;
--package 另跑 packagedAppsKeepLaunchConfig, 用真实的 APK Builder 模板插件 (官方签名, 见 packaged_usefeatures_check.py)
打包 P12.1 前后的 3 个布局样例与 "改用规范键名" 前后的设备项目, 比较每一对打包进去的 project.json.
页面, 展开的溢出菜单与对话框的截图, 以及打包结果的摘要, 从宿主的 `files/issue598-page/` 拉取到 `<work>/issue598-page/`.
每个测试输出一行 PASS / FAIL, 只含关键数值. 原包只备份一次到 --work, 本脚本不装回 (用 device_common.py restore 装回).
"""
from __future__ import annotations

import argparse
import json
import pathlib
import shutil
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from device_common import HOST_FILES, TEMPLATE, adb, backup, enable_template, install, instrument  # noqa: E402

TEST_CLASS = "org.autojs.autojs.apkbuilder.template.Issue598ProjectConfigPageDeviceTest"
EVIDENCE = f"{HOST_FILES}/issue598-page"
ARG_PACKAGE = "autojs.issue598.package"
ALWAYS = ("samplesReadLikeBefore", "pageOffersCanonicalKeysOnlyForAliasKeys", "pageRewritesProjectJsonWithCanonicalKeys")
PACKAGING = "packagedAppsKeepLaunchConfig"


def first_failure_lines(out):
    """{test: first line of its stack} from the raw `am instrument -r` output."""
    lines = {}
    current = {}
    for line in out.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: "):
            key, _, value = line.removeprefix("INSTRUMENTATION_STATUS: ").partition("=")
            current[key] = value
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            if line.strip().endswith(("-1", "-2")):
                lines[current.get("test", "?")] = current.get("stack", "").strip().splitlines()[0][:300] if current.get("stack") else "?"
            current = {}
    return lines


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    parser.add_argument("--template-apk")
    parser.add_argument("--package", action="store_true", help="also pack the samples and the device project (template plugin)")
    args = parser.parse_args()

    serial = args.serial
    work = pathlib.Path(args.work).resolve()
    work.mkdir(parents=True, exist_ok=True)
    backup(serial, work)
    for apk in (args.host_apk, args.test_apk, args.template_apk):
        if apk:
            install(serial, apk, "-d")
    if args.package:
        enable_template(serial, work)
    adb(serial, "shell", "rm", "-rf", EVIDENCE)

    extras = ["-e", ARG_PACKAGE, "true"] if args.package else []
    results, out = instrument(serial, TEST_CLASS, *extras)
    stacks = first_failure_lines(out)
    expected = list(ALWAYS) + ([PACKAGING] if args.package else [])
    failures = []
    for test in expected:
        status = results.get(f"Issue598ProjectConfigPageDeviceTest#{test}", "missing")
        ok = status == "pass"
        print(f"{'PASS' if ok else 'FAIL'} {test}: {status}" + ("" if ok else f" ({stacks.get(test, '?')})"))
        if not ok:
            failures.append(test)
    if not args.package:
        status = results.get(f"Issue598ProjectConfigPageDeviceTest#{PACKAGING}", "missing")
        print(f"info {PACKAGING}: {status} (opt-in, pass --package)")

    pulled = work / "issue598-page"
    shutil.rmtree(pulled, ignore_errors=True)
    adb(serial, "pull", EVIDENCE, str(work))
    adb(serial, "shell", "rm", "-rf", EVIDENCE)
    files = sorted(p.name for p in pulled.iterdir()) if pulled.is_dir() else []
    print(f"info evidence: {', '.join(files) or 'none'} in {pulled}")
    summary = pulled / "packed-summary.json"
    if summary.is_file():
        for label, entry in json.loads(summary.read_text(encoding="utf-8")).items():
            print(f"info packed {label}: same={entry['same']} launchConfig={json.dumps(entry['launchConfig'], ensure_ascii=False)}")
    template_installed = f"package:{TEMPLATE}" in adb(serial, "shell", "pm", "list", "packages", TEMPLATE).stdout.split()
    print(f"info template plugin installed: {template_installed}")

    print(f"{'PASS' if not failures else 'FAIL'} issue598 page ({len(expected) - len(failures)}/{len(expected)} tests passed)")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
