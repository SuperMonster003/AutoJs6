"""Device check of the start directory of panes 2 and up after a real cold start (docs/multi-column/ROADMAP.md P5.4 and
P8.1, appendix A Q2, T34 - T38).

    py -3.12 -I tools/explorer/device_cold_start_check.py SERIAL [--package org.autojs.autojs6]
        [--install-apk PATH --install-test-apk PATH] [--shots DIR]

The device tests of ExplorerPanesDeviceTest start the page anew in the test process; this check stops the app and starts
it from the launcher, the way a user does, and reads the directory of each pane from its path row:
  1. setup: the app is stopped and its preferences (shared_prefs) are copied aside with run-as (a debug build is needed),
     all files access and the notification permission are granted; ExplorerColdStartSetupDeviceTest (opt-in, run with
     `-e coldStart.*`) makes the fixture /storage/emulated/0/mc-cold-start (work, alpha with sub-a, bravo with sub-b),
     the working directory work and "Split" with three panes, before each case;
  2. "Working directory" (the default): after `am force-stop` and a launch from the launcher, every pane shows work;
  3. "Custom directory" with bravo for pane 2 and alpha for pane 3 (not in name order): work, bravo, alpha;
  4. a real tap on sub-b in pane 2 (the app's own list row, located with a read-only uiautomator dump), then HOME;
     "Last directory": work, sub-b, alpha (pane 3 recorded alpha when it opened it);
  5. restore: the app is stopped, its preferences are put back, the fixture is removed, the permissions found before are
     restored.
A phone holds two panes (pane 3 is then not checked), the tablet size three; the number shown is printed. The system
language does not matter (only directory names are read); the layout is expected left to right.

Builds are not made here (`./gradlew :app:assembleAppDebug :app:assembleAppDebugAndroidTest` through the build gate).
Prints PASS / FAIL with the key values only. Exit code 0 when every step passes.

zh-CN: 真实冷启动后第 2 栏起的启动目录的设备检查 (docs/multi-column/ROADMAP.md P5.4 与 P8.1, 附录 A Q2, T34 - T38).
ExplorerPanesDeviceTest 的设备测试在测试进程内重新启动页面; 本检查像用户那样停止应用并从桌面启动, 从各栏的路径行读出各栏的目录:
设置 (以 run-as 另存偏好设置, 授予所有文件访问与通知权限, 每个场景之前由可选运行的 ExplorerColdStartSetupDeviceTest 准备样本目录,
工作目录与三栏分栏), "工作目录" (每栏都是 work), "自定义目录" (第 2 栏 bravo, 第 3 栏 alpha: work, bravo, alpha), 在第 2 栏真实点击
sub-b 后回到桌面, "上次的目录" (work, sub-b, alpha), 最后还原偏好设置, 删除样本目录并恢复原来的权限. 手机容纳两栏 (此时不核对第 3 栏),
平板尺寸容纳三栏. 不在此构建.
"""

import argparse
import pathlib
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_path_menu_check as base  # noqa: E402

FIXTURE_NAME = "mc-cold-start"
FIXTURE = f"/storage/emulated/0/{FIXTURE_NAME}"
PREFS_BACKUP = "files/mc-cold-start-prefs"
SETUP_CLASS = "org.autojs.autojs.ui.explorer.ExplorerColdStartSetupDeviceTest"

results = []


def report(name, passed, detail=""):
    results.append(passed)
    print(f"{'PASS' if passed else 'FAIL'} {name}" + (f" ({detail})" if detail else ""), flush=True)
    return passed


def run_as(serial, package, command):
    return base.shell(serial, f"run-as {package} sh -c '{command}'")


def appops_mode(serial, package):
    match = re.search(r"MANAGE_EXTERNAL_STORAGE: (\w+)", base.shell(serial, f"appops get {package} MANAGE_EXTERNAL_STORAGE"))
    return match.group(1) if match else "default"


def notifications_granted(serial, package):
    return "android.permission.POST_NOTIFICATIONS: granted=true" in base.shell(serial, f"dumpsys package {package}", timeout=120)


def setup(serial, package, choice, **extras):
    """Runs the setup class with the app stopped; True when its one test passed."""
    base.shell(serial, f"am force-stop {package}")
    command = ["am", "instrument", "-w", "-r", "-e", "class", SETUP_CLASS, "-e", "coldStart.choice", choice,
               "-e", "coldStart.root", FIXTURE_NAME]
    for name, value in extras.items():
        command += ["-e", f"coldStart.{name}", str(value)]
    command.append(f"{package}.test/androidx.test.runner.AndroidJUnitRunner")
    out = base.adb(serial, "shell", *command, timeout=600).stdout.decode("utf-8", "replace")
    if "OK (1 test)" in out:
        return True
    print(f"     setup {choice}: {out.strip()[-600:]}")
    return False


def panes(nodes):
    """The current directory of each pane, from the path rows ordered left to right, with the row bounds."""
    bars = sorted((n for n in nodes if n.id == "explorer_path_bar"), key=lambda n: n.bounds[0])
    shown = []
    for bar in bars:
        left, top, right, bottom = bar.bounds
        segments = [n for n in nodes if n.text and n is not bar and left <= n.center[0] <= right and top <= n.center[1] <= bottom]
        shown.append((max(segments, key=lambda n: n.bounds[0]).text if segments else "", bar.bounds))
    return shown


def cold_start(serial, package, expected, timeout=90):
    """Stops the app, starts it from the launcher and waits until the panes show [expected] (as many as are shown, at
    least two); the names shown last."""
    base.shell(serial, f"am force-stop {package}")
    time.sleep(1)
    base.launch(serial, package)
    deadline = time.monotonic() + timeout
    names = []
    while time.monotonic() < deadline:
        names = [name for name, _ in panes(base.dump(serial))]
        if len(names) >= 2 and names == expected[:len(names)]:
            break
        time.sleep(1.5)
    return names


def enter_in_pane(serial, pane, name, timeout=20):
    """Taps the directory row [name] inside pane [pane] (0-based) and waits until its path row ends with it."""
    nodes = base.dump(serial)
    shown = panes(nodes)
    if len(shown) <= pane:
        return False
    left, _, right, _ = shown[pane][1]
    row = next((n for n in nodes if n.id == "name" and n.text == name and left <= n.center[0] <= right), None)
    if row is None:
        return False
    base.tap(serial, row)
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        shown = panes(base.dump(serial))
        if len(shown) > pane and shown[pane][0] == name:
            return True
        time.sleep(1)
    return False


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--install-apk")
    parser.add_argument("--install-test-apk")
    parser.add_argument("--shots", help="save a screenshot of each cold start to this directory")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    serial, package = args.serial, args.package
    if args.shots:
        pathlib.Path(args.shots).mkdir(parents=True, exist_ok=True)

    api = int(base.shell(serial, "getprop ro.build.version.sdk") or 0)
    print(f"device {serial} api={api}")
    if api < 30:
        raise SystemExit("API 30+ is expected (all files access by appops)")
    for apk in (args.install_apk, args.install_test_apk):
        if apk:
            installed = base.adb(serial, "install", "-r", "-d", "-g", apk, timeout=600)
            print(f"installed: {pathlib.Path(apk).name}: {installed.stdout.decode('utf-8', 'replace').strip().splitlines()[-1:]}")
    if "uid=" not in run_as(serial, package, "id"):
        raise SystemExit(f"run-as {package} fails: a debug build is expected")

    mode = appops_mode(serial, package)
    granted = api < 33 or notifications_granted(serial, package)
    base.shell(serial, f"am force-stop {package}")
    saved = run_as(serial, package, f"rm -rf {PREFS_BACKUP} && cp -r shared_prefs {PREFS_BACKUP} && echo saved")
    report("setup", saved.endswith("saved"), f"preferences saved, all files access {mode} -> allow, notifications granted before={granted}")
    try:
        base.shell(serial, f"rm -rf {FIXTURE}")
        base.shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE allow")
        if api >= 33:
            base.shell(serial, f"pm grant {package} android.permission.POST_NOTIFICATIONS")

        # 2. Working directory. zh-CN: 工作目录.
        expected = ["work", "work", "work"]
        names = cold_start(serial, package, expected) if setup(serial, package, "working", panes=3, forgetLast="true") else []
        base.screenshot(serial, args.shots, f"cold-start-{api}-working.png")
        report("working directory: every pane", len(names) >= 2 and names == expected[:len(names)], f"{len(names)} pane(s): {names}")

        # 3. Custom directories, not in name order. zh-CN: 自定义目录, 不按名称顺序.
        expected = ["work", "bravo", "alpha"]
        names = cold_start(serial, package, expected) if setup(serial, package, "custom", panes=3, dirs="bravo,alpha") else []
        base.screenshot(serial, args.shots, f"cold-start-{api}-custom.png")
        report("custom directory of each pane", len(names) >= 2 and names == expected[:len(names)], f"{len(names)} pane(s): {names}")

        # 4. A real tap in pane 2, then the last directories. zh-CN: 在第 2 栏真实点击, 然后核对上次的目录.
        entered = len(names) >= 2 and enter_in_pane(serial, 1, "sub-b")
        base.key(serial, "KEYCODE_HOME")
        time.sleep(2)
        expected = ["work", "sub-b", "alpha"]
        names = cold_start(serial, package, expected) if setup(serial, package, "last", panes=3) else []
        base.screenshot(serial, args.shots, f"cold-start-{api}-last.png")
        report("last directory of each pane", entered and len(names) >= 2 and names == expected[:len(names)],
               f"entered sub-b in pane 2={entered}, {len(names)} pane(s): {names}")
    finally:
        base.shell(serial, f"am force-stop {package}")
        restored = run_as(serial, package, f"rm -rf shared_prefs && cp -r {PREFS_BACKUP} shared_prefs && rm -rf {PREFS_BACKUP} && echo restored")
        base.shell(serial, f"rm -rf {FIXTURE}")
        if mode != "allow":
            base.shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE {mode}")
        if not granted:
            base.shell(serial, f"pm revoke {package} android.permission.POST_NOTIFICATIONS")
        fixture_gone = not base.shell(serial, f"ls {FIXTURE} 2>/dev/null")
        report("restore", restored.endswith("restored") and fixture_gone and appops_mode(serial, package) == mode,
               f"preferences restored, fixture removed={fixture_gone}, all files access {appops_mode(serial, package)}")
    passed = all(results)
    print(f"overall: {'PASS' if passed else 'FAIL'} ({sum(results)} / {len(results)})")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
