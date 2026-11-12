"""Reproduces issue #594 on a device: a packaged app whose permissions leave out FOREGROUND_SERVICE crashes when its
foreground service is switched on (docs/issues/ROADMAP.md P2.1 / P2.5).

Steps: install the given host / test / template APKs, build the apps with the opt-in producer
(Issue594ForegroundServiceProducerDeviceTest, real APK Builder template plugin), check the permissions of each built
manifest and of the project.json left on disk, then install and launch each app of --run. The script of the app calls
ForegroundService.start() like the "Foreground service" switch of a packaged app and records the result.
Output: one PASS / FAIL line per check with key values only.

    py -3.12 -I tools/issue594/issue594_fgs_check.py -s SERIAL --work DIR
        [--host-apk APK --test-apk APK --template-apk APK] [--apps custom,default] [--run custom,default]
        [--scenario fixed|guarded] [--keep-apps]

Apps: `custom` declares only the 4 permissions of the report, `default` keeps the default permissions.

Scenarios:
- fixed (default): every built manifest declares FOREGROUND_SERVICE and FOREGROUND_SERVICE_SPECIAL_USE; for every app
  of --run, start() returns true, the service is running in the foreground, the process is alive, no crash; then
  stop() (the switch turned off) makes the service leave while the process lives on (test APKs with the stop step).
  On a host without the fix this reports FAIL, with the crash line and the top frame of the cause.
- guarded: a host without the packaging fix together with a template whose Runtime Kit has the runtime guard; the custom
  manifest lacks both permissions, start() returns false, the service is not running, the process is alive, no crash.

The originals are backed up into --work once (see device_common.py) and are not put back by this script, so runs before
and after a fix share one backup. Put them back with:

    py -3.12 -I tools/issue594/device_common.py restore -s SERIAL --work DIR

zh-CN:

在设备上复现 issue #594: 权限列表不含 FOREGROUND_SERVICE 的打包应用, 开启前台服务时崩溃 (docs/issues/ROADMAP.md P2.1 / P2.5).

步骤: 安装给定的宿主 / 测试 / 模板 APK, 用按需生产者 (Issue594ForegroundServiceProducerDeviceTest, 真实的 APK Builder 模板插件)
打包应用, 核对每个产物清单的权限与构建后磁盘上 project.json 的权限, 然后安装并启动 --run 中的每个应用. 应用脚本像打包应用的
"前台服务" 开关一样调用 ForegroundService.start() 并记录结果. 每项检查输出一行 PASS / FAIL, 只含关键数值.

情形:
- fixed (默认): 每个产物清单都声明 FOREGROUND_SERVICE 与 FOREGROUND_SERVICE_SPECIAL_USE; --run 中的每个应用 start() 返回 true,
  服务在前台运行, 进程存活, 无崩溃; 随后 stop() (关闭开关) 让服务退出而进程存活 (带停止步骤的测试 APK). 在未修复的宿主上报 FAIL, 并给出崩溃行与根因的栈顶帧.
- guarded: 未含打包修复的宿主, 搭配 Runtime Kit 含运行时防御的模板; custom 清单缺这 2 项权限, start() 返回 false, 服务未运行,
  进程存活, 无崩溃.

原包只备份一次到 --work (见 device_common.py), 本脚本不装回, 修复前后的运行共用一份备份. 用上面的 restore 命令装回.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import pathlib
import re
import subprocess
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from device_common import HOST_FILES, adb, backup, enable_template, install, installed, instrument  # noqa: E402

PRODUCER = "org.autojs.autojs.apkbuilder.template.Issue594ForegroundServiceProducerDeviceTest"
APP_PACKAGE = "org.autojs.autojs6.issue594{}"
APPS = ("custom", "default")
FGS = ("android.permission.FOREGROUND_SERVICE", "android.permission.FOREGROUND_SERVICE_SPECIAL_USE")
SERVICE_FRAME = "AppForegroundService.onCreate"
RESULT_TIMEOUT = 40
PROBE_TIMEOUT = 30
STOP_TIMEOUT = 20


def check(failures, ok, label, detail):
    print(f"{'PASS' if ok else 'FAIL'} {label}: {detail}")
    if not ok:
        failures.append(label)


def short(permission):
    return permission.removeprefix("android.permission.")


def produce(serial, apps, work):
    """Builds [apps] on the device and pulls each APK with its summary into [work]."""
    for app in apps:
        adb(serial, "shell", "rm", "-f", f"{HOST_FILES}/issue594-{app}.apk", f"{HOST_FILES}/issue594-{app}.json")
    started = time.monotonic()
    results, out = instrument(serial, PRODUCER, "-e", "autojs.issue594.apps", ",".join(apps))
    if list(results.values()) != ["pass"]:
        stack = out.split("stack=", 1)[-1].strip().splitlines()[:4] if "stack=" in out else out.strip().splitlines()[-4:]
        sys.exit(f"producer: {results or 'no result'}; " + " | ".join(l.strip() for l in stack)[:600])
    print(f"info producer: {', '.join(apps)} built in {time.monotonic() - started:.0f} s")
    summaries = {}
    for app in apps:
        local_json = work / f"issue594-{app}.json"
        adb(serial, "pull", f"{HOST_FILES}/issue594-{app}.json", str(local_json), check=True)
        adb(serial, "pull", f"{HOST_FILES}/issue594-{app}.apk", str(work / f"issue594-{app}.apk"), check=True)
        adb(serial, "shell", "rm", "-f", f"{HOST_FILES}/issue594-{app}.apk", f"{HOST_FILES}/issue594-{app}.json")
        summaries[app] = json.loads(local_json.read_text(encoding="utf-8"))
    return summaries


def expects_guard(app, scenario):
    return scenario == "guarded" and app == "custom"


def find_aapt2():
    """Newest aapt2 of the SDK in ANDROID_HOME / ANDROID_SDK_ROOT, or None."""
    for variable in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        root = os.environ.get(variable)
        if not root or not (pathlib.Path(root) / "build-tools").is_dir():
            continue

        def version(path):
            return tuple(int(part) if part.isdigit() else 0 for part in path.parent.name.replace("-", ".").split("."))

        tools = sorted((pathlib.Path(root) / "build-tools").glob("*/aapt2*"), key=version, reverse=True)
        tools = [tool for tool in tools if tool.stem == "aapt2"]
        if tools:
            return tools[0]
    return None


def declared_permissions(apk):
    """The uses-permission names declared in [apk] with their maxSdkVersion, read by aapt2; None without aapt2.

    The device list of the producer (requestedPermissions) leaves out entries whose maxSdkVersion is below the device
    API (WRITE_EXTERNAL_STORAGE has maxSdkVersion 29 in the template manifest), so the APK itself is compared when it can be.
    zh-CN: 设备上的列表 (requestedPermissions) 不含 maxSdkVersion 低于设备 API 的项 (模板清单里 WRITE_EXTERNAL_STORAGE 的
    maxSdkVersion 为 29), 所以能读 APK 时按 APK 本身声明的权限比对."""
    aapt2 = find_aapt2()
    if aapt2 is None:
        return None
    out = subprocess.run([str(aapt2), "dump", "permissions", str(apk)], capture_output=True, text=True,
                         encoding="utf-8", errors="replace").stdout
    declared = {}
    for match in re.finditer(r"^uses-permission: name='([^']+)'(?: maxSdkVersion='(\d+)')?", out, re.M):
        declared[match.group(1)] = int(match.group(2)) if match.group(2) else None
    return declared


def check_manifest(app, summary, scenario, failures, apk, api):
    declared = declared_permissions(apk)
    if declared is None:
        manifest = summary["manifestPermissions"]
        print(f"note {app}: aapt2 not found (ANDROID_HOME), comparing the device list, which leaves out entries whose "
              f"maxSdkVersion is below API {api}")
    else:
        manifest = sorted(declared)
        inactive = sorted(short(p) for p, max_sdk in declared.items() if max_sdk is not None and max_sdk < api)
        if inactive:
            print(f"info {app}: declared but inactive on API {api} (maxSdkVersion): {', '.join(inactive)}")
    user = summary["userPermissions"]
    digest = hashlib.sha256(",".join(manifest).encode()).hexdigest()[:12]
    print(f"info {app}: manifest {len(manifest)} permissions ({'apk' if declared is not None else 'device'}, "
          f"sorted sha256 {digest}), user {len(user)}, apk {summary['bytes']} bytes")
    extras = sorted(set(manifest) - set(user) - set(FGS))
    if extras:
        print(f"info {app}: manifest permissions beyond the user list and the 2 FGS ones: "
              + ", ".join(short(p) for p in extras))
    present = [p for p in FGS if p in manifest]
    expected = 0 if expects_guard(app, scenario) else len(FGS)
    check(failures, len(present) == expected, f"{app} manifest FGS",
          f"{len(present)}/{len(FGS)} ({', '.join(short(p) for p in present) or 'none'}), expected {expected}")
    missing = [p for p in user if p not in manifest]
    check(failures, not missing, f"{app} manifest keeps user permissions",
          f"{len(user) - len(missing)}/{len(user)}" + (f", missing {', '.join(short(p) for p in missing)}" if missing else ""))
    if declared is not None:
        # The set of the APK equals the user list plus the 2 FGS ones (only the user list in the guarded case).
        # zh-CN: APK 声明的集合等于用户清单加 2 项前台服务权限 (guarded 情形只等于用户清单).
        wanted = set(user) | (set() if expects_guard(app, scenario) else set(FGS))
        check(failures, set(manifest) == wanted, f"{app} manifest set",
              f"{len(manifest)} declared, expected {len(wanted)} (user {len(user)}"
              + ("" if expects_guard(app, scenario) else f" + FGS {len(set(FGS) - set(user))} not in it") + ")")
    disk = summary.get("diskPermissions")
    check(failures, disk == user, f"{app} project.json on disk unchanged",
          f"{'same' if disk == user else 'differs'} ({'null' if disk is None else len(disk)} permissions)")


def crash_summary(text, package):
    """Exception line, last cause and its top frame of the crash of [package] in the crash buffer, or None."""
    lines = [l.split(": ", 1)[1] if ": " in l else l for l in text.splitlines() if "AndroidRuntime" in l]
    marker = f"Process: {package}"
    starts = [i for i, l in enumerate(lines) if l.startswith(marker)]
    if not starts:
        return None
    block = []
    for line in lines[starts[-1] + 1:]:
        if line.startswith("FATAL EXCEPTION"):
            break
        block.append(line.strip())
    exception = block[0] if block else "?"
    causes = [i for i, l in enumerate(block) if l.startswith("Caused by:")]
    cause_index = causes[-1] if causes else 0
    frame = next((l for l in block[cause_index + 1:] if l.startswith("at ")), "?")
    return {
        "exception": exception,
        "cause": block[cause_index] if causes else exception,
        "top": frame,
        "serviceFrame": any(SERVICE_FRAME in l for l in block),
    }


def read_result(serial, result_path, result):
    text = adb(serial, "shell", "cat", result_path).stdout.strip()
    if text.startswith("{"):
        try:
            return json.loads(text)
        except ValueError:
            pass
    return result


def probe_direct_start(serial, app, package, result_path):
    """Reports (info only) what the script's direct start of the service leaves when start() refused: it bypasses the
    permission check of start() and reaches the try / catch around startForeground() in AppForegroundService.onCreate."""
    result = {}
    deadline = time.monotonic() + PROBE_TIMEOUT
    while time.monotonic() < deadline:
        result = read_result(serial, result_path, result)
        if "directRunning" in result or f"Process: {package}" in adb(serial, "logcat", "-b", "crash", "-d").stdout:
            break
        time.sleep(1)
    time.sleep(2)
    result = read_result(serial, result_path, result)
    alive = bool(adb(serial, "shell", "pidof", package).stdout.strip())
    crash = crash_summary(adb(serial, "logcat", "-b", "crash", "-d").stdout, package)
    print(f"info {app} direct start probe: direct {result.get('direct', 'missing')}, "
          f"running {result.get('directRunning', 'missing')}, alive {alive}, crash {'none' if crash is None else 'yes'}")
    if crash is not None:
        print(f"info {app} direct start probe: {crash['exception'][:220]}")
        if crash["cause"] != crash["exception"]:
            print(f"info {app} direct start probe: {crash['cause'][:220]}")
        print(f"info {app} direct start probe: top frame of the cause: {crash['top'][:160]}")


def check_switch_off(serial, app, package, result_path, failures):
    """Asks the app script for stop() (the switch turned off) by creating issue594-stop next to the result, then checks
    that the service has left while the process lives on. Only for a test APK whose script reports stopStep."""
    adb(serial, "shell", "touch", result_path.rsplit("/", 1)[0] + "/issue594-stop")
    result = {}
    deadline = time.monotonic() + STOP_TIMEOUT
    while time.monotonic() < deadline:
        result = read_result(serial, result_path, result)
        if "stopRunning" in result:
            break
        time.sleep(1)
    services = adb(serial, "shell", "dumpsys", "activity", "services", package).stdout
    listed = "AppForegroundService" in services
    alive = bool(adb(serial, "shell", "pidof", package).stdout.strip())
    crash = crash_summary(adb(serial, "logcat", "-b", "crash", "-d").stdout, package)
    stop, stop_running = result.get("stop", "missing"), result.get("stopRunning", "missing")
    ok = stop_running == "false" and not listed and alive and crash is None
    check(failures, ok, f"{app} switch off",
          f"stop {stop}, running {stop_running}, service listed {listed}, alive {alive}, crash {'none' if crash is None else 'yes'}")


def run_app(serial, app, apk, scenario, failures, keep):
    package = APP_PACKAGE.format(app)
    result_path = f"/sdcard/Android/data/{package}/files/issue594-result.json"
    if installed(serial, package):
        adb(serial, "uninstall", package)
    install(serial, apk)
    adb(serial, "logcat", "-c")
    adb(serial, "logcat", "-b", "crash", "-c")
    adb(serial, "shell", "monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1")
    result = {}
    deadline = time.monotonic() + RESULT_TIMEOUT
    while time.monotonic() < deadline:
        text = adb(serial, "shell", "cat", result_path).stdout.strip()
        if text.startswith("{"):
            try:
                result = json.loads(text)
            except ValueError:
                pass
        if "running" in result:
            break
        if f"Process: {package}" in adb(serial, "logcat", "-b", "crash", "-d").stdout:
            time.sleep(2)
            text = adb(serial, "shell", "cat", result_path).stdout.strip()
            if text.startswith("{"):
                try:
                    result = json.loads(text)
                except ValueError:
                    pass
            break
        time.sleep(1)

    alive = bool(adb(serial, "shell", "pidof", package).stdout.strip())
    services = adb(serial, "shell", "dumpsys", "activity", "services", package).stdout
    foreground = "isForeground=true" in services
    crash = crash_summary(adb(serial, "logcat", "-b", "crash", "-d").stdout, package)
    start = result.get("start", "missing")
    running = result.get("running", "missing")
    print(f"info {app}: API {result.get('sdk', '?')}, start {start}, running {running}, "
          f"foreground {foreground}, alive {alive}")

    guard = expects_guard(app, scenario)
    check(failures, start == ("false" if guard else "true"), f"{app} start()", f"{start}, expected {'false' if guard else 'true'}")
    check(failures, running == ("false" if guard else "true"), f"{app} service running",
          f"{running}, expected {'false' if guard else 'true'}")
    check(failures, foreground != guard, f"{app} service in foreground", f"{foreground}, expected {not guard}")
    check(failures, alive, f"{app} process alive", str(alive))
    if crash is None:
        check(failures, True, f"{app} no FATAL", "no crash of the app in the crash buffer")
    else:
        check(failures, False, f"{app} no FATAL", crash["exception"][:220])
        if crash["cause"] != crash["exception"]:
            print(f"info {app}: {crash['cause'][:220]}")
        print(f"info {app}: top frame of the cause: {crash['top'][:160]}; "
              f"{SERVICE_FRAME} in the stack: {crash['serviceFrame']}")
    if start == "false" and crash is None:
        probe_direct_start(serial, app, package, result_path)
    if start == "true" and crash is None:
        if result.get("stopStep") == "waiting":
            check_switch_off(serial, app, package, result_path, failures)
        else:
            print(f"info {app} switch off: not checked, the test APK has no stop step")

    adb(serial, "shell", "am", "force-stop", package)
    if not keep:
        adb(serial, "uninstall", package)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True, help="directory for the backup and the pulled APKs")
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    parser.add_argument("--template-apk")
    parser.add_argument("--apps", default="custom,default", help="apps to build")
    parser.add_argument("--run", default="custom,default", help="built apps to install and launch")
    parser.add_argument("--scenario", choices=["fixed", "guarded"], default="fixed")
    parser.add_argument("--keep-apps", action="store_true", help="keep the packaged apps installed")
    args = parser.parse_args()

    serial = args.serial
    work = pathlib.Path(args.work).resolve()
    work.mkdir(parents=True, exist_ok=True)
    apps = [a for a in args.apps.split(",") if a]
    run = [a for a in args.run.split(",") if a]
    if any(a not in APPS for a in apps) or any(a not in apps for a in run):
        sys.exit(f"--apps must be a subset of {APPS}, --run a subset of --apps")

    model = adb(serial, "shell", "getprop", "ro.product.model").stdout.strip()
    sdk = adb(serial, "shell", "getprop", "ro.build.version.sdk").stdout.strip()
    print(f"device: {model} API {sdk}, scenario {args.scenario}")
    saved = backup(serial, work)
    print("backup: " + ", ".join(f"{p.rsplit('.', 1)[-1]} {e['md5'][:8] if e else '-'}" for p, e in saved.items()))
    for apk in (args.host_apk, args.test_apk, args.template_apk):
        if apk:
            install(serial, apk, "-d")
    enable_template(serial, work)

    failures = []
    summaries = produce(serial, apps, work)
    for app in apps:
        check_manifest(app, summaries[app], args.scenario, failures, work / f"issue594-{app}.apk", int(sdk or 0))
    for app in run:
        run_app(serial, app, work / f"issue594-{app}.apk", args.scenario, failures, args.keep_apps)

    print(f"{'PASS' if not failures else 'FAIL'} issue594 {args.scenario}: "
          + (f"{len(failures)} failed ({', '.join(failures)})" if failures else "all checks passed"))
    print(f"note: originals are not restored; run device_common.py restore -s {serial} --work {work}")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
