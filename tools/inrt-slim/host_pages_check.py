"""Host pages smoke after the manifest moves of docs/inrt-slim/ROADMAP.md P1.1 / P1.3.

Runs `org.autojs.autojs.ui.HostPagesSmokeDeviceTest` (host test APK, app flavor) and prints one PASS / FAIL line per page
with the time to RESUMED: home, settings, about, editor (read-only content), build page (no source), Plugin Center and its
settings, theme colors, color libraries, trash and its settings, documentation, log. The device must be unlocked.

With --host-apk / --test-apk the originals are pulled once into --work (tools/issue594/device_common.py) and the given APKs
are installed; `restore` installs the originals back. Without them the installed host and test APKs are used (for example
right after tools/inrt-slim/smoke/smoke_check.py with --keep-app, before its `restore`).

Usage:
  py -3.12 -I tools/inrt-slim/host_pages_check.py -s SERIAL --work DIR [--host-apk APK --test-apk APK]
  py -3.12 -I tools/inrt-slim/host_pages_check.py restore -s SERIAL --work DIR

zh-CN: docs/inrt-slim/ROADMAP.md P1.1 / P1.3 清单移动之后的宿主页面冒烟. 运行 `org.autojs.autojs.ui.HostPagesSmokeDeviceTest`
(宿主测试包, app 风味), 每页输出一行 PASS / FAIL 与到达 RESUMED 的耗时: 主页, 设置, 关于, 编辑器 (只读内容), 打包页 (不带源文件),
插件中心及其设置, 主题色, 颜色库, 回收站及其设置, 文档, 日志. 设备须处于解锁状态.
带 --host-apk / --test-apk 时原包只备份一次到 --work (tools/issue594/device_common.py) 并安装给定的 APK, `restore` 装回原包.
不带时使用已安装的宿主与测试包 (例如紧接 tools/inrt-slim/smoke/smoke_check.py 之后, 在其 `restore` 之前).
"""
from __future__ import annotations

import argparse
import json
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "issue594"))

from device_common import HOST, HOST_FILES, TEST, adb, backup, install, instrument, restore  # noqa: E402

TEST_CLASS = "org.autojs.autojs.ui.HostPagesSmokeDeviceTest"
RESULT = "inrt-slim-host-pages.json"


def run(serial, work, host_apk, test_apk):
    work.mkdir(parents=True, exist_ok=True)
    if host_apk or test_apk:
        if not (host_apk and test_apk):
            sys.exit("--host-apk and --test-apk go together")
        backup(serial, work, (HOST, TEST))
        install(serial, host_apk)
        install(serial, test_apk)
    adb(serial, "shell", "input keyevent KEYCODE_WAKEUP")
    remote = f"{HOST_FILES}/{RESULT}"
    adb(serial, "shell", f"rm -f {remote}")
    results, out = instrument(serial, TEST_CLASS)
    with tempfile.TemporaryDirectory() as folder:
        local = Path(folder) / RESULT
        pulled = adb(serial, "pull", remote, str(local)).returncode == 0
        pages = json.loads(local.read_text(encoding="utf-8")) if pulled else {}
    adb(serial, "shell", f"rm -f {remote}")
    failures = 0
    for name, page in pages.items():
        ok = page.get("ok") is True
        failures += not ok
        detail = f"{page.get('page')}, {page.get('ms', '-')} ms"
        if not ok:
            detail += f", {page.get('state', '')} {page.get('error', '')}".rstrip()
        print(f"{'PASS' if ok else 'FAIL'} {name}: {detail}")
    if not pages:
        failures += 1
        print(f"FAIL {TEST_CLASS.rsplit('.', 1)[-1]}: no result file; {results or 'no test result'}; {out.strip()[-400:]}")
    elif list(results.values()) != ["pass"] and not failures:
        failures += 1
        print(f"FAIL {TEST_CLASS.rsplit('.', 1)[-1]}: {results}")
    print(f"{'PASS' if not failures else 'FAIL'} host pages: {len(pages) - failures if pages else 0} / {len(pages)} opened")
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("command", nargs="?", choices=["run", "restore"], default="run")
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    args = parser.parse_args()
    work = Path(args.work)
    if args.command == "restore":
        sys.exit(1 if restore(args.serial, work) else 0)
    sys.exit(1 if run(args.serial, work, args.host_apk, args.test_apk) else 0)


if __name__ == "__main__":
    main()
