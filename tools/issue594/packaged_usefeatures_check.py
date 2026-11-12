"""Checks that a packaged app reads `useFeatures` of its project.json (docs/issues/ROADMAP.md P5, D6).

Steps: install the given host / test / template APKs, run the in-app control (the same project run inside AutoJs6 through
ProjectLauncher), build the packaged app with the opt-in producer (PackagedAppUseFeaturesDeviceTest, real APK Builder
template plugin), check the project.json packed into it, then install and launch the app. The main body of the script
records `continuation.enabled` and awaits `continuation.create()` resumed by a timer.
Output: one PASS / FAIL line per check with key values only.

    py -3.12 -I tools/issue594/packaged_usefeatures_check.py -s SERIAL --work DIR --expect broken|fixed
        [--host-apk APK --test-apk APK --template-apk APK] [--skip-control] [--keep-app]

Expectations of the packaged app:
- fixed: `continuation.enabled` is true and await() returns the value passed to resume().
- broken (a template whose Runtime Kit does not read useFeatures): `continuation.enabled` is false and await() throws;
  the error text is printed.
The control always expects the fixed behaviour; the packed project.json always carries `"useFeatures": ["continuation"]`.

The template APK must carry the official signature (a release build, as in P2): the host does not trust a debug-signed
template, and the producer then fails with status 100 (NOT_AVAILABLE, "signing certificate is not trusted" in logcat).
To test a given Runtime Kit, build only the plugin with it, e.g. `:plugins:apk-builder-template:assembleRelease
-Pautojs.apkBuilder.templatePlugin.runtimeKitDir=<dir>` (the `assets/runtime-kit` directory taken out of another template).
Only a template APK is replaced by uninstalling when its signature differs from the installed one (a release template
over a debug one); the host is never uninstalled. The originals are backed up into --work once (see device_common.py) and
are not put back by this script, so runs before and after a fix share one backup. Put them back with:

    py -3.12 -I tools/issue594/device_common.py restore -s SERIAL --work DIR

zh-CN:

检查打包应用读取 project.json 的 `useFeatures` (docs/issues/ROADMAP.md P5, D6).

步骤: 安装给定的宿主 / 测试 / 模板 APK, 运行应用内对照 (同一项目在 AutoJs6 内经 ProjectLauncher 运行), 用按需生产者
(PackagedAppUseFeaturesDeviceTest, 真实的 APK Builder 模板插件) 打包应用, 核对打包进去的 project.json, 然后安装并启动应用.
脚本主体记录 `continuation.enabled`, 并等待由定时器恢复的 `continuation.create()`. 每项检查输出一行 PASS / FAIL, 只含关键数值.

打包应用的预期:
- fixed: `continuation.enabled` 为 true, await() 返回 resume() 传入的值.
- broken (模板的 Runtime Kit 不读取 useFeatures): `continuation.enabled` 为 false, await() 抛出异常, 输出错误文本.
对照始终按 fixed 判定; 打包进去的 project.json 始终带 `"useFeatures": ["continuation"]`.

模板 APK 须为官方签名 (release 构建, 同 P2): 宿主不信任 debug 签名的模板, 生产者会以状态 100 (NOT_AVAILABLE, logcat 中为
"signing certificate is not trusted") 失败. 要测某个 Runtime Kit 时只构建插件并指定它, 例如 `:plugins:apk-builder-template:assembleRelease
-Pautojs.apkBuilder.templatePlugin.runtimeKitDir=<目录>` (目录为从另一个模板中取出的 `assets/runtime-kit`).
只有模板 APK 在签名与已安装的不同时 (release 模板覆盖 debug 模板) 先卸载再安装; 宿主从不卸载. 原包只备份一次到 --work
(见 device_common.py), 本脚本不装回, 修复前后的运行共用一份备份. 用上面的 restore 命令装回.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from device_common import HOST_FILES, TEMPLATE, adb, backup, enable_template, install, installed, instrument  # noqa: E402

TEST_CLASS = "org.autojs.autojs.apkbuilder.template.PackagedAppUseFeaturesDeviceTest"
PRODUCER = f"{TEST_CLASS}#producesPackagedApp"
CONTROL = f"{TEST_CLASS}#inAppProjectRunEnablesContinuation"
APP_PACKAGE = "org.autojs.autojs6.issuesfeatures"
APP_FILE = "issues-usefeatures"
RESULT = "issues-usefeatures-result.json"
FEATURE = "continuation"
RESUMED = "resumed-42"
RESULT_TIMEOUT = 40


def check(failures, ok, label, detail):
    print(f"{'PASS' if ok else 'FAIL'} {label}: {detail}")
    if not ok:
        failures.append(label)


def first_lines(out, count=4):
    stack = out.split("stack=", 1)[-1].strip().splitlines()[:count] if "stack=" in out else out.strip().splitlines()[-count:]
    return " | ".join(line.strip() for line in stack)[:600]


def install_template(serial, apk):
    """Installs [apk] over the template plugin; uninstalls the template first when the signatures differ."""
    out = adb(serial, "install", "-r", "-t", "-d", str(apk))
    if "Success" in out.stdout:
        return
    if "INSTALL_FAILED_UPDATE_INCOMPATIBLE" not in out.stdout + out.stderr or not installed(serial, TEMPLATE):
        sys.exit(f"install {pathlib.Path(apk).name}: {(out.stdout + out.stderr).strip()[-300:]}")
    adb(serial, "uninstall", TEMPLATE)
    print("note: the template plugin had another signature, uninstalled before the install")
    install(serial, apk, "-d")


def control(serial, failures):
    started = time.monotonic()
    results, out = instrument(serial, CONTROL)
    status = next(iter(results.values()), "missing")
    detail = f"{status} in {time.monotonic() - started:.0f} s"
    if status != "pass":
        detail += f"; {first_lines(out)}"
    check(failures, status == "pass", "control (in-app ProjectLauncher)", detail[:700])


def produce(serial, work):
    """Builds the packaged app on the device and pulls the APK with its summary into [work]."""
    remote = [f"{HOST_FILES}/{APP_FILE}.apk", f"{HOST_FILES}/{APP_FILE}.json"]
    adb(serial, "shell", "rm", "-f", *remote)
    started = time.monotonic()
    results, out = instrument(serial, PRODUCER, "-e", "autojs.issues.usefeatures.produce", "true")
    if list(results.values()) != ["pass"]:
        hint = " (status 100: the host does not trust the template, use an officially signed release template)" \
            if "but was:<100>" in out else ""
        sys.exit(f"producer: {results or 'no result'}; {first_lines(out)}{hint}")
    print(f"info producer: built in {time.monotonic() - started:.0f} s")
    adb(serial, "pull", remote[1], str(work / f"{APP_FILE}.json"), check=True)
    adb(serial, "pull", remote[0], str(work / f"{APP_FILE}.apk"), check=True)
    adb(serial, "shell", "rm", "-f", *remote)
    return json.loads((work / f"{APP_FILE}.json").read_text(encoding="utf-8"))


def run_app(serial, apk, expect, failures, keep):
    result_path = f"/sdcard/Android/data/{APP_PACKAGE}/files/{RESULT}"
    if installed(serial, APP_PACKAGE):
        adb(serial, "uninstall", APP_PACKAGE)
    install(serial, apk)
    adb(serial, "logcat", "-c")
    adb(serial, "logcat", "-b", "crash", "-c")
    adb(serial, "shell", "monkey", "-p", APP_PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
    result = {}
    deadline = time.monotonic() + RESULT_TIMEOUT
    while time.monotonic() < deadline:
        text = adb(serial, "shell", "cat", result_path).stdout.strip()
        if text.startswith("{"):
            try:
                result = json.loads(text)
            except ValueError:
                pass
        if "awaited" in result or f"Process: {APP_PACKAGE}" in adb(serial, "logcat", "-b", "crash", "-d").stdout:
            break
        time.sleep(1)
    alive = bool(adb(serial, "shell", "pidof", APP_PACKAGE).stdout.strip())
    crashed = f"Process: {APP_PACKAGE}" in adb(serial, "logcat", "-b", "crash", "-d").stdout
    enabled = result.get("enabled", "missing")
    awaited = result.get("awaited", "missing")
    print(f"info app: API {result.get('sdk', '?')}, alive {alive}, crash {'yes' if crashed else 'none'}")
    if expect == "fixed":
        check(failures, enabled == "true", "app continuation.enabled", f"{enabled}, expected true")
        check(failures, awaited == RESUMED, "app await()", f"{awaited[:220]}, expected {RESUMED}")
    else:
        check(failures, enabled == "false", "app continuation.enabled", f"{enabled}, expected false (broken)")
        check(failures, awaited.startswith("throws"), "app await()", f"{awaited[:220]}, expected throws (broken)")
    check(failures, not crashed, "app no FATAL", "no crash of the app in the crash buffer" if not crashed else "crashed")
    adb(serial, "shell", "am", "force-stop", APP_PACKAGE)
    if not keep:
        adb(serial, "uninstall", APP_PACKAGE)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True, help="directory for the backup and the pulled APK")
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    parser.add_argument("--template-apk")
    parser.add_argument("--expect", choices=["broken", "fixed"], required=True, help="expected packaged app behaviour")
    parser.add_argument("--skip-control", action="store_true", help="skip the in-app control")
    parser.add_argument("--keep-app", action="store_true", help="keep the packaged app installed")
    args = parser.parse_args()

    serial = args.serial
    work = pathlib.Path(args.work).resolve()
    work.mkdir(parents=True, exist_ok=True)
    model = adb(serial, "shell", "getprop", "ro.product.model").stdout.strip()
    sdk = adb(serial, "shell", "getprop", "ro.build.version.sdk").stdout.strip()
    print(f"device: {model} API {sdk}, expect {args.expect}")
    saved = backup(serial, work)
    print("backup: " + ", ".join(f"{p.rsplit('.', 1)[-1]} {e['md5'][:8] if e else '-'}" for p, e in saved.items()))
    for apk in (args.host_apk, args.test_apk):
        if apk:
            install(serial, apk, "-d")
    if args.template_apk:
        install_template(serial, args.template_apk)
    enable_template(serial, work)

    failures = []
    if not args.skip_control:
        control(serial, failures)
    summary = produce(serial, work)
    check(failures, summary.get("packedProjectJson") is True and summary.get("packedHasUseFeaturesKey") is True
          and summary.get("packedFeatures") == FEATURE, "packed project.json useFeatures",
          f"packed {summary.get('packedProjectJson')}, key {summary.get('packedHasUseFeaturesKey')}, "
          f"features {summary.get('packedFeatures')}, apk {summary.get('bytes')} bytes")
    run_app(serial, work / f"{APP_FILE}.apk", args.expect, failures, args.keep_app)

    print(f"{'PASS' if not failures else 'FAIL'} packaged useFeatures ({args.expect}): "
          + (f"{len(failures)} failed ({', '.join(failures)})" if failures else "all checks passed"))
    print(f"note: originals are not restored; run device_common.py restore -s {serial} --work {work}")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
