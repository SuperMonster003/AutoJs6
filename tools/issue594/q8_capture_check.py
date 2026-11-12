"""Checks the screen capture entry of Q8 in packaged apps (docs/issues/ROADMAP.md P7.4 / P7.3): an app whose manifest lacks
FOREGROUND_SERVICE_MEDIA_PROJECTION gets a failure that names it from requestScreenCapture(), before any consent dialog,
and lives on; with the default permissions the capture works as before.

Steps: install the given host / test / template APKs, build the apps with the opt-in producer
(Issue594ScreenCaptureProducerDeviceTest, real APK Builder template plugin), check the permissions of each built APK,
then install and launch each app of --run and compare what happens with the expectation given for it.
Output: one PASS / FAIL line per check with key values only.

    py -3.12 -I tools/issue594/q8_capture_check.py -s SERIAL --work DIR
        [--host-apk APK --test-apk APK --template-apk APK] [--apps capture,capturefull,boot]
        [--run capture=refused,capturefull=granted] [--consent-timeout 1800] [--keep-apps]

Apps: `capture` leaves FOREGROUND_SERVICE_MEDIA_PROJECTION out of the default permissions, `capturefull` keeps the
default permissions, `boot` leaves RECEIVE_BOOT_COMPLETED out and turns on launchConfig.runOnBoot (built, not run).

Expectations of --run:
- refused: no consent dialog, requestScreenCapture() throws naming FOREGROUND_SERVICE_MEDIA_PROJECTION, no screen
  capture service, the process is alive after the start timeout of a foreground service, no crash (the fix, API 34+).
- granted: the consent dialog shows (the maintainer taps it on the device), requestScreenCapture() returns true, one
  screenshot is taken, the process is alive after the start timeout, no crash.
- unfixed: the consent dialog shows (the maintainer taps it), then requestScreenCapture() fails with the system's
  SecurityException for the mediaProjection type, or the app crashes; no screenshot (a Runtime Kit without the fix,
  API 34+; on an API 35 AVD on 2026-11-12 it threw and the process lived on).

The consent dialog is only detected (focused window or top resumed activity); the script never taps it. The template
APK must carry the official signature or the host's own: a debug host refuses other templates (APK Builder trust policy). The originals are backed up into --work once
and not put back by this script; put them back with:

    py -3.12 -I tools/issue594/device_common.py restore -s SERIAL --work DIR

zh-CN:

检查打包应用中 Q8 的截图入口 (docs/issues/ROADMAP.md P7.4 / P7.3): 清单缺少 FOREGROUND_SERVICE_MEDIA_PROJECTION 的应用调用
requestScreenCapture() 时, 在出现任何授权对话框之前得到写明该权限的失败, 进程存活; 保留默认权限时截图照旧可用.

步骤: 安装给定的宿主 / 测试 / 模板 APK, 用按需生产者 (Issue594ScreenCaptureProducerDeviceTest, 真实的 APK Builder 模板插件)
打包应用, 核对每个产物的权限, 然后安装并启动 --run 中的每个应用, 按给定的预期比对结果. 每项检查输出一行 PASS / FAIL, 只含关键数值.

应用: `capture` 从默认权限中去掉 FOREGROUND_SERVICE_MEDIA_PROJECTION, `capturefull` 保留默认权限, `boot` 去掉
RECEIVE_BOOT_COMPLETED 并开启 launchConfig.runOnBoot (只打包, 不运行).

--run 的预期:
- refused: 不出现授权对话框, requestScreenCapture() 抛出写明 FOREGROUND_SERVICE_MEDIA_PROJECTION 的异常, 没有截图服务,
  等过前台服务的启动超时后进程存活, 无崩溃 (修复后, API 34+).
- granted: 出现授权对话框 (由维护者在设备上点按), requestScreenCapture() 返回 true, 截屏一次, 等过启动超时后进程存活, 无崩溃.
- unfixed: 出现授权对话框 (由维护者点按), 随后 requestScreenCapture() 因系统拒绝 mediaProjection 类型的前台服务抛出
  SecurityException, 或应用崩溃; 没有截图 (不含修复的 Runtime Kit, API 34+; 2026-11-12 在 API 35 AVD 上为抛出异常, 进程存活).

授权对话框只做检测 (焦点窗口或栈顶活动), 脚本不会点按. 模板 APK 须为官方签名或与宿主同签名: debug 宿主拒绝其他模板 (APK Builder 信任策略). 原包只备份一次到 --work, 本脚本不装回, 用上面的 restore 命令装回.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from device_common import HOST_FILES, adb, backup, enable_template, install, installed, instrument  # noqa: E402
from issue594_fgs_check import crash_summary, declared_permissions, read_result  # noqa: E402

PRODUCER = "org.autojs.autojs.apkbuilder.template.Issue594ScreenCaptureProducerDeviceTest"
APP_PACKAGE = "org.autojs.autojs6.q8{}"
APPS = ("capture", "capturefull", "boot")
EXPECTATIONS = ("refused", "granted", "unfixed")
MEDIA_PROJECTION = "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"
BOOT = "android.permission.RECEIVE_BOOT_COMPLETED"
CONSENT = "MediaProjectionPermissionActivity"
SERVICE = "ScreenCapturerForegroundService"
FIRST_STEP_TIMEOUT = 60


def check(failures, ok, label, detail):
    print(f"{'PASS' if ok else 'FAIL'} {label}: {detail}", flush=True)
    if not ok:
        failures.append(label)


def short(permission):
    return permission.removeprefix("android.permission.")


def produce(serial, apps, work):
    """Builds [apps] on the device and pulls each APK with its summary into [work]."""
    for app in apps:
        adb(serial, "shell", "rm", "-f", f"{HOST_FILES}/q8-{app}.apk", f"{HOST_FILES}/q8-{app}.json")
    started = time.monotonic()
    results, out = instrument(serial, PRODUCER, "-e", "autojs.issue594.q8apps", ",".join(apps))
    if list(results.values()) != ["pass"]:
        stack = out.split("stack=", 1)[-1].strip().splitlines()[:4] if "stack=" in out else out.strip().splitlines()[-4:]
        sys.exit(f"producer: {results or 'no result'}; " + " | ".join(l.strip() for l in stack)[:600])
    print(f"info producer: {', '.join(apps)} built in {time.monotonic() - started:.0f} s", flush=True)
    summaries = {}
    for app in apps:
        local_json = work / f"q8-{app}.json"
        adb(serial, "pull", f"{HOST_FILES}/q8-{app}.json", str(local_json), check=True)
        adb(serial, "pull", f"{HOST_FILES}/q8-{app}.apk", str(work / f"q8-{app}.apk"), check=True)
        adb(serial, "shell", "rm", "-f", f"{HOST_FILES}/q8-{app}.apk", f"{HOST_FILES}/q8-{app}.json")
        summaries[app] = json.loads(local_json.read_text(encoding="utf-8"))
    return summaries


def check_manifest(app, summary, apk, failures):
    declared = declared_permissions(apk)
    manifest = sorted(declared) if declared is not None else summary["manifestPermissions"]
    source = "apk" if declared is not None else "device"
    print(f"info {app}: manifest {len(manifest)} permissions ({source}), user {len(summary['userPermissions'])}, "
          f"left out {short(summary['leftOut']) or 'none'}, runOnBoot {summary['runOnBoot']}, apk {summary['bytes']} bytes")
    if app == "capture":
        check(failures, MEDIA_PROJECTION not in manifest, f"{app} manifest lacks {short(MEDIA_PROJECTION)}",
              f"{MEDIA_PROJECTION not in manifest}, expected True")
    elif app == "capturefull":
        check(failures, MEDIA_PROJECTION in manifest, f"{app} manifest has {short(MEDIA_PROJECTION)}",
              f"{MEDIA_PROJECTION in manifest}, expected True")
    elif app == "boot":
        # Left out of the user list, kept by the packaging because runOnBoot is on (D12).
        # zh-CN: 用户清单里去掉了, 因为开启了 runOnBoot, 打包时保留 (D12).
        check(failures, BOOT in manifest and BOOT not in summary["userPermissions"], f"{app} manifest keeps {short(BOOT)}",
              f"{BOOT in manifest} with runOnBoot on and {short(BOOT)} not in the user list, expected True")
    missing = [p for p in summary["userPermissions"] if p not in manifest]
    check(failures, not missing, f"{app} manifest keeps user permissions",
          f"{len(summary['userPermissions']) - len(missing)}/{len(summary['userPermissions'])}"
          + (f", missing {', '.join(short(p) for p in missing)}" if missing else ""))


def focus(serial):
    """The focused window and the top resumed activity.

    On API 35 the consent prompt is a dialog window titled "com.android.systemui", so the focused window alone does not
    name MediaProjectionPermissionActivity; the top resumed activity does.
    """
    lines = [l.strip() for l in adb(serial, "shell", "dumpsys", "window").stdout.splitlines() if "mCurrentFocus" in l]
    lines += [l.strip() for l in adb(serial, "shell", "dumpsys activity activities | grep topResumedActivity").stdout.splitlines()]
    return " | ".join(lines)


def crashed(serial, package):
    return f"Process: {package}" in adb(serial, "logcat", "-b", "crash", "-d").stdout


def run_app(serial, app, apk, expect, consent_timeout, failures, keep):
    package = APP_PACKAGE.format(app)
    result_path = f"/sdcard/Android/data/{package}/files/q8-result.json"
    if installed(serial, package):
        adb(serial, "uninstall", package)
    install(serial, apk)
    adb(serial, "logcat", "-c")
    adb(serial, "logcat", "-b", "crash", "-c")
    adb(serial, "shell", "monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1")
    launched = time.monotonic()
    result = {}
    dialog = False
    dialog_seconds = None
    while True:
        result = read_result(serial, result_path, result)
        if result.get("step") == "alive":
            break
        if crashed(serial, package):
            time.sleep(2)
            result = read_result(serial, result_path, result)
            break
        if not dialog and CONSENT in focus(serial):
            dialog = True
            dialog_seconds = time.monotonic() - launched
            print(f"action {app}: the screen capture consent dialog is on the device; waiting up to {consent_timeout} s "
                  f"for the maintainer to choose the entire screen and tap Start", flush=True)
        limit = consent_timeout if dialog else FIRST_STEP_TIMEOUT
        if result.get("step") == "requested":
            limit = max(limit, time.monotonic() - launched + 20)
        if time.monotonic() - launched > limit:
            break
        time.sleep(1)
    time.sleep(1)

    alive = bool(adb(serial, "shell", "pidof", package).stdout.strip())
    services = adb(serial, "shell", "dumpsys", "activity", "services", package).stdout
    service_listed = SERVICE in services
    crash = crash_summary(adb(serial, "logcat", "-b", "crash", "-d").stdout, package)
    request = result.get("request", "missing")
    print(f"info {app}: API {result.get('sdk', '?')}, step {result.get('step', 'missing')}, dialog {dialog}"
          + (f" after {dialog_seconds:.1f} s" if dialog_seconds is not None else "")
          + f", request {request[:200]}, requestMillis {result.get('requestMillis', '-')}, "
          f"capture {result.get('capture', '-')}, alive {alive}, service listed {service_listed}", flush=True)
    if crash is not None:
        print(f"info {app}: crash {crash['exception'][:220]}")
        if crash["cause"] != crash["exception"]:
            print(f"info {app}: cause {crash['cause'][:220]}")
        print(f"info {app}: top frame of the cause: {crash['top'][:160]}", flush=True)

    if expect == "refused":
        check(failures, not dialog, f"{app} no consent dialog", f"{dialog}, expected False")
        check(failures, request.startswith("throws") and short(MEDIA_PROJECTION) in request,
              f"{app} failure names the permission", f"{'yes' if short(MEDIA_PROJECTION) in request else 'no'} ({request[:80]})")
        check(failures, result.get("step") == "alive", f"{app} script alive past the start timeout",
              f"step {result.get('step', 'missing')}, {result.get('aliveMillis', '-')} ms")
        check(failures, not service_listed, f"{app} no screen capture service", f"listed {service_listed}")
    elif expect == "granted":
        check(failures, dialog, f"{app} consent dialog", f"{dialog}, expected True")
        check(failures, request == "true", f"{app} requestScreenCapture()", f"{request[:80]}, expected true")
        check(failures, bool(re.fullmatch(r"\d+x\d+", str(result.get("capture", "")))), f"{app} screenshot",
              str(result.get("capture", "missing")))
        check(failures, result.get("step") == "alive", f"{app} script alive past the start timeout",
              f"step {result.get('step', 'missing')}, {result.get('aliveMillis', '-')} ms")
    else:
        check(failures, dialog, f"{app} consent dialog", f"{dialog}, expected True")
        denied = request.startswith("throws") and "mediaProjection" in request
        check(failures, crash is not None or denied, f"{app} capture fails after the grant",
              f"crash, {crash['cause'][:160]}" if crash is not None
              else ("system SecurityException for the mediaProjection type" if denied else f"no ({request[:80]})"))
        check(failures, not re.fullmatch(r"\d+x\d+", str(result.get("capture", ""))), f"{app} no screenshot",
              str(result.get("capture", "-")))
    if expect != "unfixed":
        check(failures, alive, f"{app} process alive", str(alive))
        check(failures, crash is None, f"{app} no FATAL", "no crash of the app in the crash buffer" if crash is None
              else crash["exception"][:160])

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
    parser.add_argument("--apps", default="capture,capturefull,boot", help="apps to build")
    parser.add_argument("--run", default="capture=refused,capturefull=granted", help="app=expectation pairs to run")
    parser.add_argument("--consent-timeout", type=int, default=1800, help="seconds to wait for the maintainer's tap")
    parser.add_argument("--keep-apps", action="store_true", help="keep the packaged apps installed")
    args = parser.parse_args()

    serial = args.serial
    work = pathlib.Path(args.work).resolve()
    work.mkdir(parents=True, exist_ok=True)
    apps = [a for a in args.apps.split(",") if a]
    run = [tuple(pair.split("=", 1)) for pair in args.run.split(",") if pair]
    if any(a not in APPS for a in apps) or any(len(p) != 2 or p[0] not in apps or p[0] == "boot" or p[1] not in EXPECTATIONS
                                               for p in run):
        sys.exit(f"--apps must be a subset of {APPS}; --run takes app=expectation with a built capture app and one of {EXPECTATIONS}")

    model = adb(serial, "shell", "getprop", "ro.product.model").stdout.strip()
    sdk = adb(serial, "shell", "getprop", "ro.build.version.sdk").stdout.strip()
    print(f"device: {model} API {sdk}", flush=True)
    saved = backup(serial, work)
    print("backup: " + ", ".join(f"{p.rsplit('.', 1)[-1]} {e['md5'][:8] if e else '-'}" for p, e in saved.items()), flush=True)
    for apk in (args.host_apk, args.test_apk, args.template_apk):
        if apk:
            install(serial, apk, "-d")
    enable_template(serial, work)

    failures = []
    summaries = produce(serial, apps, work)
    for app in apps:
        check_manifest(app, summaries[app], work / f"q8-{app}.apk", failures)
    for app, expect in run:
        run_app(serial, app, work / f"q8-{app}.apk", expect, args.consent_timeout, failures, args.keep_apps)

    print(f"{'PASS' if not failures else 'FAIL'} q8 capture: "
          + (f"{len(failures)} failed ({', '.join(failures)})" if failures else "all checks passed"))
    print(f"note: originals are not restored; run device_common.py restore -s {serial} --work {work}")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
