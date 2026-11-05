#!/usr/bin/env python3
"""Check issue #587 on one device: RunIntentActivity launches local scripts, and Intent options built from
concatenated strings are kept.

Issue #587 has two parts. (1) Since 6.8.0 `RunIntentActivity` answered "cannot handle the file" to a local path passed as
Intent data without a `file://` scheme (fixed by a7310f8e2a). (2) `app.startActivity({ data: 'mqqwpa://...' + uin, ... })`
only opened QQ: a string built at run time is a Rhino ConsString, which `parseUriRhinoWithRuntime` did not accept, so
the Intent lost its data (the same held for `action`, `flags` and `extras`).

The script brings the host to the front, pushes a probe script and launches it through RunIntentActivity in three
shapes (data without a scheme, a file:// URI, the `path` extra). Each launch writes a receipt to the host's external
files directory: the probe builds an Intent from concatenated `data` / `action` / `flags` / `extras` and records what
the Intent kept, plus `app.intentToShell` of the same options. One PASS / FAIL line per check with the key value; the
receipts and the pushed scripts are removed unless `--keep`.

Usage:
  python tools/issue587/device_intent_check.py -s <serial> [--keep]

Exit code: 0 when every check passed.

zh-CN: 在一台设备上核对 issue #587 的两部分: (1) RunIntentActivity 对不带 file:// 的本地路径 (以及 file:// URI 与 path extra) 都能启动脚本;
(2) app.intent / app.startActivity / app.intentToShell 的 data, action, flags, extras 为运行时拼接的字符串 (Rhino ConsString) 时不再丢失.
先把宿主切到前台, 推送探针脚本并经 RunIntentActivity 以三种形式启动, 读取脚本写到宿主外部文件目录的回执, 每项打印一行 PASS / FAIL 与关键值.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import subprocess
import sys
import tempfile
import time

PACKAGE = "org.autojs.autojs6"
RUN_ACTIVITY = PACKAGE + "/org.autojs.autojs.external.open.RunIntentActivity"
REMOTE_DIR = "/sdcard/Download/issue587"
RECEIPT_DIR = f"/sdcard/Android/data/{PACKAGE}/files"
UIN = 123456
EXPECTED_DATA = f"mqqwpa://im/chat?chat_type=group&uin={UIN}&version=1&src_type=web"
FLAG_ACTIVITY_NEW_TASK = 0x10000000

# The probe keeps every option a run-time concatenation, as the reporter's script does.
# zh-CN: 探针里的每个选项都是运行时拼接的字符串, 与报告者的脚本一致.
PROBE = """
var tag = '__TAG__';
var uin = __UIN__;
var data = 'mqqwpa://im/chat?chat_type=group&uin=' + uin + '&version=1&src_type=web';
var result = { tag: tag };
// The reporter's shape: only data is concatenated.
// zh-CN: 报告者的写法: 只有 data 是拼接的.
try {
    var reporter = app.intent({ action: 'VIEW', data: data, packageName: 'com.tencent.mobileqq' });
    result.reporterData = String(reporter.getDataString());
} catch (e) {
    result.reporterError = String(e);
}
// Every option concatenated.
// zh-CN: 每个选项都是拼接的.
var head = 'VI';
var action = head + 'EW';
var mode = 'new';
var flags = mode + '_task';
try {
    var built = app.intent({ action: action, data: data, packageName: 'com.tencent.mobileqq', flags: flags, extras: { k: 'v' + uin } });
    result.data = String(built.getDataString());
    result.action = String(built.getAction());
    result.pkg = String(built.getPackage());
    result.flags = built.getFlags();
    result.extra = String(built.getStringExtra('k'));
} catch (e) {
    result.intentError = String(e);
}
try {
    result.shell = app.intentToShell({ action: action, data: data, extras: { k: 'v' + uin } });
} catch (e) {
    result.shellError = String(e);
}
files.write(new java.io.File(context.getExternalFilesDir(null), 'issue587-' + tag + '.json').getAbsolutePath(), JSON.stringify(result));
"""

# (tag, description, am start arguments after the component)
# zh-CN: (标记, 说明, am start 组件之后的参数)
SHAPES = (
    ("plain", "data is a local path without a scheme", lambda path: ["-d", path]),
    ("file", "data is a file:// URI", lambda path: ["-d", "file://" + path]),
    ("extra", "path extra", lambda path: ["-e", "path", path]),
)


def adb(serial: str, *args: str) -> str:
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=False).stdout


def launcher_activity(serial: str) -> str | None:
    out = adb(serial, "shell", "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
              "-c", "android.intent.category.LAUNCHER", PACKAGE)
    for line in out.splitlines():
        line = line.strip()
        if line.startswith(PACKAGE + "/") and "leakcanary" not in line:
            return line
    return None


def bring_host_to_front(serial: str) -> None:
    """Starts the host's launcher activity so RunIntentActivity runs in a foreground process. The host is not
    force-stopped: that would also remove its accessibility service from the enabled list.
    zh-CN: 启动宿主的启动器活动, 让 RunIntentActivity 在前台进程中运行. 不 force-stop 宿主: 那会把它的无障碍服务从启用列表里清掉."""
    activity = launcher_activity(serial)
    if activity:
        adb(serial, "shell", "am", "start", "-n", activity)
        time.sleep(4)


def wait_receipt(serial: str, tag: str, timeout: float) -> dict | None:
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        text = adb(serial, "shell", "cat", f"{RECEIPT_DIR}/issue587-{tag}.json").strip()
        if text.startswith("{"):
            try:
                return json.loads(text)
            except json.JSONDecodeError:
                pass
        time.sleep(0.5)
    return None


class Report:
    def __init__(self) -> None:
        self.failed = 0

    def check(self, ok: bool, name: str, detail: str = "") -> None:
        if not ok:
            self.failed += 1
        print(f"{'PASS' if ok else 'FAIL'} {name}" + (f": {detail}" if detail else ""))


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--keep", action="store_true", help="leave the pushed scripts and receipts on the device")
    args = parser.parse_args()
    serial = args.serial

    report = Report()
    version = adb(serial, "shell", "dumpsys", "package", PACKAGE)
    version_line = next((l.strip() for l in version.splitlines() if "versionCode=" in l), "?")
    print(f"device {serial}: {PACKAGE} {version_line}")
    mark = adb(serial, "shell", "date", "+%m-%d %H:%M:%S.000").strip()
    bring_host_to_front(serial)
    adb(serial, "shell", "mkdir", "-p", REMOTE_DIR)

    receipts: dict[str, dict] = {}
    with tempfile.TemporaryDirectory() as tmp:
        for tag, description, arguments in SHAPES:
            local = pathlib.Path(tmp) / f"probe_{tag}.js"
            local.write_text(PROBE.replace("__TAG__", tag).replace("__UIN__", str(UIN)), encoding="utf-8")
            remote = f"{REMOTE_DIR}/probe_{tag}.js"
            adb(serial, "push", str(local), remote)
            adb(serial, "shell", "rm", "-f", f"{RECEIPT_DIR}/issue587-{tag}.json")
            started = time.monotonic()
            adb(serial, "shell", "am", "start", "-n", RUN_ACTIVITY, *arguments(remote))
            receipt = wait_receipt(serial, tag, 20)
            report.check(receipt is not None, f"launch ({description})",
                         f"script ran, {time.monotonic() - started:.1f} s" if receipt else "no receipt within 20 s")
            if receipt:
                receipts[tag] = receipt

    if receipts:
        tag, receipt = next(iter(receipts.items()))
        print(f"intent checks from the '{tag}' receipt")
        if "reporterError" in receipt:
            report.check(False, "app.intent (reporter's options)", receipt["reporterError"].splitlines()[0])
        else:
            report.check(receipt.get("reporterData") == EXPECTED_DATA, "data kept (reporter's options)", str(receipt.get("reporterData")))
        if "intentError" in receipt:
            report.check(False, "app.intent (every option concatenated)", receipt["intentError"].splitlines()[0])
        else:
            report.check(receipt.get("data") == EXPECTED_DATA, "data kept (concatenated string)", str(receipt.get("data")))
            report.check(receipt.get("action") == "android.intent.action.VIEW", "action short form kept", str(receipt.get("action")))
            report.check(receipt.get("pkg") == "com.tencent.mobileqq", "package kept", str(receipt.get("pkg")))
            report.check(receipt.get("flags") == FLAG_ACTIVITY_NEW_TASK, "flags kept", str(receipt.get("flags")))
            report.check(receipt.get("extra") == f"v{UIN}", "string extra kept", str(receipt.get("extra")))
        if "shellError" in receipt:
            report.check(False, "app.intentToShell", receipt["shellError"])
        else:
            shell = str(receipt.get("shell"))
            report.check("-d " + EXPECTED_DATA in shell and f"'v{UIN}'" in shell and "'android.intent.action.VIEW'" in shell,
                         "intentToShell keeps data, action and extra", shell)
        same = all(json.dumps({k: v for k, v in r.items() if k != "tag"}, sort_keys=True)
                   == json.dumps({k: v for k, v in receipt.items() if k != "tag"}, sort_keys=True) for r in receipts.values())
        report.check(same, "all launches gave the same intent", f"{len(receipts)} receipts")

    log = adb(serial, "logcat", "-d", "-T", mark)
    boundary = [l for l in log.splitlines() if "ScriptIntentBoundaryException" in l or "SCRIPT_INTENT_URI_SCHEME_UNSUPPORTED" in l]
    report.check(not boundary, "no script intent boundary error in logcat", f"{len(boundary)} lines")

    if not args.keep:
        adb(serial, "shell", "rm", "-rf", REMOTE_DIR)
        adb(serial, "shell", "sh", "-c", f"rm -f {RECEIPT_DIR}/issue587-*.json")
    print(f"total: {report.failed} failed")
    return 1 if report.failed else 0


if __name__ == "__main__":
    sys.exit(main())
