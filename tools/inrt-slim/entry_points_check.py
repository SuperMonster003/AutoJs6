"""System entry points of the host and of packaged apps (docs/inrt-slim/ROADMAP.md P1.1).

Asks the package manager (and the app widget service) which components answer the entry points that P1.1 moved to the app
flavor, and prints one PASS / FAIL line per entry point with the number of host components and the packaged apps found:

- widget: `dumpsys appwidget` providers and receivers of APPWIDGET_UPDATE;
- tiles: services of android.service.quicksettings.action.QS_TILE;
- tasker: activities of com.twofortyfouram.locale.intent.action.EDIT_SETTING;
- openScript / openZip: activities answering VIEW of a content: script (application/x-javascript) and of a zip file.

An entry point passes when the host still has at least one component for it and none of the given packaged apps has one.
Run it once with the host before the change to record the host counts it should keep.

Usage:
  py -3.12 -I tools/inrt-slim/entry_points_check.py -s SERIAL --packaged PACKAGE[,PACKAGE...] [--host org.autojs.autojs6]

zh-CN: 宿主与打包应用的系统入口 (docs/inrt-slim/ROADMAP.md P1.1). 向包管理器 (与小组件服务) 查询哪些组件响应 P1.1 移到 app 风味的入口,
每个入口输出一行 PASS / FAIL, 带宿主组件数与查到的打包应用: 小组件 (`dumpsys appwidget` 的提供者与 APPWIDGET_UPDATE 接收器),
磁贴 (QS_TILE 服务), Tasker (EDIT_SETTING 活动), 打开脚本 / 打开 zip (响应 content: 脚本与 zip 文件 VIEW 的活动).
宿主仍至少有一个组件且给定的打包应用都没有时通过. 改动前用旧宿主先跑一次, 记下宿主应保持的组件数.
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys


def shell(serial, command):
    out = subprocess.run(["adb", "-s", serial, "shell", command], capture_output=True, text=True, encoding="utf-8",
                         errors="replace")
    return out.stdout


def components(text):
    """Component names (package/class) in a query or dumpsys output, without duplicates, in order."""
    found = re.findall(r"\b([a-zA-Z][\w.]*)/(\.?[\w.$]+)", text)
    seen = []
    for package, name in found:
        item = f"{package}/{name}"
        if item not in seen:
            seen.append(item)
    return seen


def widget_providers(serial):
    text = shell(serial, "dumpsys appwidget")
    providers = text.split("Providers:", 1)[-1].split("Hosts:", 1)[0] if "Providers:" in text else ""
    receivers = shell(serial, "cmd package query-receivers --brief -a android.appwidget.action.APPWIDGET_UPDATE")
    return components(providers) + [c for c in components(receivers) if c not in components(providers)]


QUERIES = {
    "widget": widget_providers,
    "tiles": lambda serial: components(shell(serial, "cmd package query-services --brief -a android.service.quicksettings.action.QS_TILE")),
    "tasker": lambda serial: components(shell(serial, "cmd package query-activities --brief -a com.twofortyfouram.locale.intent.action.EDIT_SETTING")),
    "openScript": lambda serial: components(shell(
        serial, "cmd package query-activities --brief -a android.intent.action.VIEW -d content://inrt.slim/check.js -t application/x-javascript")),
    "openZip": lambda serial: components(shell(
        serial, "cmd package query-activities --brief -a android.intent.action.VIEW -d content://inrt.slim/check.zip -t application/zip")),
}


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--packaged", required=True, help="comma separated package names of packaged apps")
    parser.add_argument("--host", default="org.autojs.autojs6")
    args = parser.parse_args()
    packaged = [p for p in args.packaged.split(",") if p]
    missing = [p for p in packaged if f"package:{p}" not in shell(args.serial, f"pm list packages {p}").split()]
    if missing:
        sys.exit(f"not installed: {', '.join(missing)}")
    failures = 0
    for name, query in QUERIES.items():
        found = query(args.serial)
        host = [c for c in found if c.split("/", 1)[0] == args.host]
        apps = sorted({c.split("/", 1)[0] for c in found if c.split("/", 1)[0] in packaged})
        ok = bool(host) and not apps
        failures += not ok
        print(f"{'PASS' if ok else 'FAIL'} {name}: host {len(host)}, packaged apps {apps or 'none'}")
    print(f"{'PASS' if not failures else 'FAIL'} entry points: {len(QUERIES) - failures} / {len(QUERIES)}")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
