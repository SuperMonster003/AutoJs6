#!/usr/bin/env python3
"""Replay the two scripts of issue #590 on one device and check what the report described.

Issue #590 (ColorOS 17, 6.8.0): a key callback registered with events.onKeyDown ran click(275, 155) only once and late,
then the host stopped responding; findOne(500) inside a callback failed with "UI thread cannot be blocked"; after the
script ended, the memory diagnostics sometimes warned that its runtime was not reclaimed. The listeners now run on the
script's main thread (f4097a6f89).

The script brings the host to the front (then the Bun fixture activity of the test APK when it is installed, so the
taps land on a harmless page), pushes the reporter's two scripts with a receipt added, launches each through
RunIntentActivity with the local path as Intent data (as the reporter does), presses the comma key `--presses` times on
a virtual USB keyboard registered through the `hid` tool (uhid), and reads the receipt the script writes to the host's
external files directory. The virtual keyboard matters: its events travel the real input path through the accessibility
input filter, whereas events injected with `input keyevent` skip that filter and never reach onKeyEvent. Script 1 must
run its callback once per press on the script thread, with click() returning true and the UI thread still answering a
post within a second; script 2 must get a findOne result (a node or null) per press without an error. Each script exits
by itself after the last press; within `--reclaim-wait` seconds the global console must not warn that the runtime was
not reclaimed, and the host must neither crash nor ANR. Each script runs `--rounds` times.

The host is force-stopped first so no earlier script is still running; that removes its accessibility service from the
enabled list, so the script enables it again through settings and waits until dumpsys accessibility lists it as bound
(the list is left enabled afterwards).

Usage:
  python tools/issue590/reporter_scenarios.py -s <serial> [--presses 5] [--rounds 2] [--reclaim-wait 15] [--keep]

Exit code: 0 when every check passed.

zh-CN: 在一台设备上复现 issue #590 报告者的两个脚本: 先把宿主切到前台 (装有测试包时再把 Bun 夹具活动切到前面, 让点按落在无害的页面上),
推送加了回执的两个脚本, 经 RunIntentActivity (本地路径作 Intent data) 启动, 用 hid 工具注册的虚拟 USB 键盘按 --presses 次逗号键
(input keyevent 注入的事件绕过无障碍输入过滤器, 到不了 onKeyEvent), 读取脚本写到宿主外部文件目录的回执.
脚本 1 每次按键都要在脚本线程执行回调, click 返回 true, UI 线程 1 秒内响应 post; 脚本 2 每次都要得到 findOne 结果且无报错;
脚本自行退出后 --reclaim-wait 秒内全局控制台不得出现 "runtime 未被回收" 警告, 宿主不崩溃也不 ANR. 每个脚本跑 --rounds 轮.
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
SERVICE = PACKAGE + "/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher"
TEST_PACKAGE = PACKAGE + ".test"
FIXTURE_ACTIVITY = TEST_PACKAGE + "/org.autojs.autojs.engine.BunAutomationFixtureActivity"
RUN_ACTIVITY = PACKAGE + "/org.autojs.autojs.external.open.RunIntentActivity"
REMOTE_DIR = "/sdcard/Download/issue590"
RECEIPT_DIR = f"/sdcard/Android/data/{PACKAGE}/files"
RECLAIM_WORDS = ("未被回收", "not reclaimed")
HID_TOOL = "/system/bin/hid"
# USB HID boot-protocol keyboard report descriptor (8-byte reports: modifiers, reserved, six key usages).
# zh-CN: USB HID boot 协议键盘的报告描述符 (8 字节报告: 修饰键, 保留, 六个键位).
HID_KEYBOARD_DESCRIPTOR = [5, 1, 9, 6, 161, 1, 5, 7, 25, 224, 41, 231, 21, 0, 37, 1, 117, 1, 149, 8, 129, 2, 149, 1, 117, 8, 129, 3,
                           149, 5, 117, 1, 5, 8, 25, 1, 41, 5, 145, 2, 149, 1, 117, 3, 145, 3, 149, 6, 117, 8, 21, 0, 37, 101, 5, 7,
                           25, 0, 41, 101, 129, 0, 192]
HID_USAGE_COMMA = 0x36

COMMON = """
var expected = __PRESSES__;
var receipt = new java.io.File(context.getExternalFilesDir(null), 'issue590-__TAG__.json').getAbsolutePath();
var ui = new android.os.Handler(android.os.Looper.getMainLooper());
function write() { files.write(receipt, JSON.stringify(state)); }
function onUi() { return android.os.Looper.getMainLooper().isCurrentThread() ? 'ui' : 'script'; }
function finish(delay) { setTimeout(function () { write(); exit(); }, delay); }
"""

# Script 1 as reported: events.observeKey(); function aaa() { click(275, 155); } events.onKeyDown("comma", aaa);
# zh-CN: 报告者的脚本 1 原样, 加了计数, click 返回值, 耗时与 UI 线程响应的记录.
SCRIPT1 = COMMON + """
var state = { tag: '__TAG__', callbacks: 0, clicks: [], clickMs: [], uiMs: [], threads: [], error: null };
events.observeKey();
function aaa() {
    var t = Date.now();
    var ok = click(275, 155);
    state.callbacks++;
    state.clicks.push(ok);
    state.clickMs.push(Date.now() - t);
    state.threads.push(onUi());
    var posted = Date.now();
    ui.post(function () { state.uiMs.push(Date.now() - posted); });
    write();
    if (state.callbacks >= expected) finish(1500);
}
events.onKeyDown("comma", aaa);
write();
setTimeout(function () { state.error = 'timeout'; finish(0); }, 60000);
"""

# Script 2 as reported: events.observeKey(); events.onKeyDown("comma", function () { log(className('ImageView')
# .clickable(true).longClickable(true).findOne(500)); });
# zh-CN: 报告者的脚本 2 原样, 加了结果, 错误与耗时的记录.
SCRIPT2 = COMMON + """
var state = { tag: '__TAG__', callbacks: 0, results: [], findMs: [], errors: [], threads: [], error: null };
events.observeKey();
events.onKeyDown("comma", function () {
    var t = Date.now();
    try {
        var node = className('ImageView').clickable(true).longClickable(true).findOne(500);
        log(node);
        state.results.push(node === null ? 'null' : 'node');
    } catch (e) {
        state.errors.push(String(e));
    }
    state.findMs.push(Date.now() - t);
    state.threads.push(onUi());
    state.callbacks++;
    write();
    if (state.callbacks >= expected) finish(500);
});
write();
setTimeout(function () { state.error = 'timeout'; finish(0); }, 60000);
"""


def adb(serial: str, *args: str) -> str:
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=False).stdout


def hid_commands(presses: int, interval_ms: int = 1200) -> str:
    """Commands for the `hid` tool, one JSON object per line: register a keyboard, give the system time to configure it,
    then press and release the comma key `presses` times. The tool unregisters the keyboard when the file ends.
    zh-CN: 给 hid 工具的命令, 每行一个 JSON 对象: 注册键盘, 等系统配置好, 再按下并释放逗号键 presses 次; 文件结束时工具注销键盘."""
    def line(**fields) -> str:
        return json.dumps({"id": 1, **fields})

    lines = [line(command="register", name="AutoJs6 test keyboard", vid=0x18d1, pid=1, bus="usb", descriptor=HID_KEYBOARD_DESCRIPTOR),
             line(command="delay", duration=2000)]
    for _ in range(presses):
        lines += [line(command="report", report=[0, 0, HID_USAGE_COMMA, 0, 0, 0, 0, 0]), line(command="delay", duration=80),
                  line(command="report", report=[0] * 8), line(command="delay", duration=interval_ms)]
    return "\n".join(lines) + "\n"


def service_bound(serial: str) -> bool:
    for line in adb(serial, "shell", "dumpsys", "accessibility").splitlines():
        if line.strip().startswith("Bound services:"):
            return "label=AutoJs6" in line
    return False


def enable_accessibility(serial: str) -> bool:
    """Adds the host service to enabled_accessibility_services and waits for it to bind; writes the list once more when
    the first binding stays pending (as after am force-stop).
    zh-CN: 把宿主服务加进 enabled_accessibility_services 并等它绑定; 首次绑定一直挂起 (force-stop 之后常见) 时再写一次列表."""
    def put(services: list[str]) -> None:
        adb(serial, "shell", "settings", "put", "secure", "enabled_accessibility_services", ":".join(services) or '""')

    current = adb(serial, "shell", "settings", "get", "secure", "enabled_accessibility_services").strip()
    services = [s for s in current.split(":") if s and s != "null"]
    if SERVICE not in services:
        services.append(SERVICE)
    put(services)
    adb(serial, "shell", "settings", "put", "secure", "accessibility_enabled", "1")
    for attempt in range(2):
        deadline = time.monotonic() + 10
        while time.monotonic() < deadline:
            if service_bound(serial):
                return True
            time.sleep(0.5)
        put([s for s in services if s != SERVICE])
        time.sleep(2)
        put(services)
    return service_bound(serial)


def launcher_activity(serial: str) -> str | None:
    out = adb(serial, "shell", "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
              "-c", "android.intent.category.LAUNCHER", PACKAGE)
    for line in out.splitlines():
        line = line.strip()
        if line.startswith(PACKAGE + "/") and "leakcanary" not in line:
            return line
    return None


def bring_to_front(serial: str) -> str:
    """Starts the host launcher activity, then the Bun fixture when the test APK is installed; returns what is in front.
    zh-CN: 启动宿主启动器活动, 装有测试包时再启动 Bun 夹具; 返回前台的是哪个."""
    activity = launcher_activity(serial)
    if activity:
        adb(serial, "shell", "am", "start", "-n", activity)
        time.sleep(3)
    if adb(serial, "shell", "pm", "path", TEST_PACKAGE).strip():
        adb(serial, "shell", "am", "start", "-n", FIXTURE_ACTIVITY)
        time.sleep(2)
        return "Bun fixture"
    return "host launcher"


def read_receipt(serial: str, tag: str) -> dict | None:
    text = adb(serial, "shell", "cat", f"{RECEIPT_DIR}/issue590-{tag}.json").strip()
    if not text.startswith("{"):
        return None
    try:
        return json.loads(text)
    except json.JSONDecodeError:
        return None


def wait_receipt(serial: str, tag: str, timeout: float, ready) -> dict | None:
    deadline = time.monotonic() + timeout
    receipt = None
    while time.monotonic() < deadline:
        receipt = read_receipt(serial, tag)
        if receipt and ready(receipt):
            return receipt
        time.sleep(0.5)
    return receipt


class Report:
    def __init__(self) -> None:
        self.failed = 0

    def check(self, ok: bool, name: str, detail: str = "") -> None:
        if not ok:
            self.failed += 1
        print(f"{'PASS' if ok else 'FAIL'} {name}" + (f": {detail}" if detail else ""))


def run_round(serial: str, report: Report, tag: str, remote: str, hid_remote: str, presses: int, reclaim_wait: float, label: str) -> None:
    mark = adb(serial, "shell", "date", "+%m-%d %H:%M:%S.000").strip()
    pid = adb(serial, "shell", "pidof", PACKAGE).strip()
    adb(serial, "shell", "rm", "-f", f"{RECEIPT_DIR}/issue590-{tag}.json")
    adb(serial, "shell", "am", "start", "-n", RUN_ACTIVITY, "-d", remote)
    if wait_receipt(serial, tag, 15, lambda r: True) is None:
        report.check(False, f"{label} started", "no receipt within 15 s")
        return
    adb(serial, "shell", "hid", hid_remote)
    receipt = wait_receipt(serial, tag, 20, lambda r: r.get("callbacks", 0) >= presses)
    callbacks = receipt.get("callbacks", 0) if receipt else 0
    report.check(callbacks == presses, f"{label} callbacks", f"{callbacks}/{presses}")
    if receipt:
        threads = receipt.get("threads", [])
        report.check(bool(threads) and all(t == "script" for t in threads), f"{label} callbacks on the script thread",
                     ",".join(sorted(set(threads))) or "none")
        if tag.startswith("script1"):
            clicks = receipt.get("clicks", [])
            report.check(len(clicks) == presses and all(clicks), f"{label} click(275, 155) returned true",
                         f"{sum(1 for c in clicks if c)}/{len(clicks)}")
            ms = receipt.get("clickMs", [])
            report.check(bool(ms) and max(ms) < 3000, f"{label} click duration", f"{min(ms) if ms else '?'}-{max(ms) if ms else '?'} ms")
            # The UI post lands only once the script is done with the callback; the final write happens 1.5 s later.
            # zh-CN: UI post 要等回调结束才落地; 最后一次写回执在 1.5 s 之后.
            final = wait_receipt(serial, tag, 10, lambda r: len(r.get("uiMs", [])) >= presses) or receipt
            ui_ms = final.get("uiMs", [])
            report.check(len(ui_ms) == presses and max(ui_ms, default=10**9) < 1000, f"{label} UI thread answered each post",
                         f"{len(ui_ms)}/{presses}, max {max(ui_ms) if ui_ms else '?'} ms")
        else:
            results = receipt.get("results", [])
            errors = receipt.get("errors", [])
            report.check(len(results) == presses and not errors, f"{label} findOne(500) in the callback",
                         f"{len(results)} results ({','.join(sorted(set(results))) or '-'}), {len(errors)} errors" + (f": {errors[0][:120]}" if errors else ""))
        report.check(receipt.get("error") is None, f"{label} script error", str(receipt.get("error")))
    # Let the script exit by itself, then give the memory diagnostics time to report an unreclaimed runtime.
    # zh-CN: 等脚本自行退出, 再给内存诊断足够时间报告未回收的 runtime.
    time.sleep(2 + reclaim_wait)
    log = adb(serial, "logcat", "-d", "-T", mark)
    reclaim = [l for l in log.splitlines() if any(w in l for w in RECLAIM_WORDS)]
    anr = [l for l in log.splitlines() if "ANR in " + PACKAGE in l or ("am_anr" in l and PACKAGE in l)]
    report.check(not reclaim, f"{label} runtime reclaimed after exit", f"{len(reclaim)} warnings within {reclaim_wait:.0f} s")
    pid_now = adb(serial, "shell", "pidof", PACKAGE).strip()
    report.check(not anr and pid_now == pid, f"{label} host alive without ANR",
                 f"{len(anr)} ANR lines, pid {'unchanged' if pid_now == pid else f'{pid} -> {pid_now or 'gone'}'}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--presses", type=int, default=5)
    parser.add_argument("--rounds", type=int, default=2)
    parser.add_argument("--reclaim-wait", type=float, default=15)
    parser.add_argument("--keep", action="store_true", help="leave the pushed scripts and receipts on the device")
    args = parser.parse_args()
    serial = args.serial

    report = Report()
    version_line = next((l.strip() for l in adb(serial, "shell", "dumpsys", "package", PACKAGE).splitlines() if "versionCode=" in l), "?")
    print(f"device {serial}: {PACKAGE} {version_line}")
    if HID_TOOL not in adb(serial, "shell", "ls", HID_TOOL):
        print(f"FAIL hid tool: {HID_TOOL} is missing, no virtual keyboard to press keys with")
        return 1
    adb(serial, "shell", "am", "force-stop", PACKAGE)
    front = bring_to_front(serial)
    print(f"in front: {front}")
    if not enable_accessibility(serial):
        print("FAIL accessibility service: AutoJs6 did not bind within 25 s")
        return 1
    print("accessibility service: bound")
    adb(serial, "shell", "mkdir", "-p", REMOTE_DIR)
    with tempfile.TemporaryDirectory() as tmp:
        hid_local = pathlib.Path(tmp) / "hid.json"
        hid_local.write_text(hid_commands(args.presses), encoding="utf-8")
        hid_remote = f"{REMOTE_DIR}/hid.json"
        adb(serial, "push", str(hid_local), hid_remote)
        for tag, source in (("script1", SCRIPT1), ("script2", SCRIPT2)):
            local = pathlib.Path(tmp) / f"{tag}.js"
            local.write_text(source.replace("__PRESSES__", str(args.presses)).replace("__TAG__", tag), encoding="utf-8")
            remote = f"{REMOTE_DIR}/{tag}.js"
            adb(serial, "push", str(local), remote)
            for round_index in range(1, args.rounds + 1):
                run_round(serial, report, tag, remote, hid_remote, args.presses, args.reclaim_wait, f"{tag} round {round_index}")
    if not args.keep:
        adb(serial, "shell", "rm", "-rf", REMOTE_DIR)
        adb(serial, "shell", "sh", "-c", f"rm -f {RECEIPT_DIR}/issue590-*.json")
    print(f"total: {report.failed} failed")
    return 1 if report.failed else 0


if __name__ == "__main__":
    sys.exit(main())
