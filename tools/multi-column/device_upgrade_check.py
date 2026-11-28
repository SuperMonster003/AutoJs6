"""Fresh install and upgrade of the multi-column display (docs/multi-column/ROADMAP.md P8.1, T3): the column settings of a
version before the multi-column display read back unchanged after an upgrade, and a fresh install stores nothing of it.

    py -3.12 -I tools/multi-column/device_upgrade_check.py SERIAL --old-apk PATH --new-apk PATH --test-apk PATH
        [--mode fresh|upgrade|both] [--allow-device] [--package org.autojs.autojs6]

Uninstalls the host, so it runs on emulators only (a serial starting with emulator-) unless --allow-device is given; use
read-only AVDs (avd.sh ... -read-only), which drop every change when they close. The old version is a debug build of
07465950a, the commit before P1.1 (built in a clone through the build gate); both builds must have the same signature.
  fresh:   uninstall, install the version under test and the test APK, run MultiColumnUpgradeDeviceTest with
           `-e upgrade.phase fresh` (nothing stored, everything reads as the defaults), and check the preferences file
           holds none of the four column keys;
  upgrade: uninstall, install the old version, start it once from the launcher and stop it, store the column settings of
           the file list (portrait 3, landscape auto) and of the plugin lists (portrait 1, landscape 4) in its preferences
           file (pushed to /data/local/tmp and copied with run-as), start and stop the old version again (it keeps
           them), install the version under test over it (`install -r`), run MultiColumnUpgradeDeviceTest with
           `-e upgrade.phase upgrade -e upgrade.explorer 3,0 -e upgrade.pluginCenter 1,4`, then start the new version from
           the launcher and check that the four keys still hold the same strings.
Prints PASS / FAIL with the key values only. Exit code 0 when every step passes.

zh-CN: 多栏显示的全新安装与升级检查 (docs/multi-column/ROADMAP.md P8.1, T3): 多栏显示之前的版本保存的列数设置在升级后原样读回, 全新安装
不存储任何多栏显示的设置. 会卸载宿主, 所以只在模拟器上运行 (除非给出 --allow-device), 请用只读 AVD. 旧版本是 07465950a (P1.1 之前的提交)
的 debug 构建, 两个构建的签名必须相同. fresh: 卸载后安装被测版本与测试 APK, 以 `-e upgrade.phase fresh` 运行 MultiColumnUpgradeDeviceTest,
并核对偏好文件中没有四个列数键; upgrade: 卸载后安装旧版本, 从桌面启动一次再停止, 在其偏好文件中写入文件列表 (竖屏 3, 横屏自动) 与插件列表
(竖屏 1, 横屏 4) 的列数设置, 再启动并停止一次旧版本, 覆盖安装被测版本, 带期望值运行 MultiColumnUpgradeDeviceTest, 再从桌面启动新版本并核对
四个键仍是相同的字符串.
"""

import argparse
import pathlib
import re
import subprocess
import sys
import tempfile
import time

TEST_CLASS = "org.autojs.autojs.ui.widget.MultiColumnUpgradeDeviceTest"
TEMP = "/data/local/tmp/mc-upgrade-prefs.xml"
COLUMN = "key_$_explorer_columns_"
# The column settings stored by the old version: (key, value, expected argument). zh-CN: 旧版本写入的列数设置.
STORED = {
    "key_$_explorer_columns_portrait": COLUMN + "3",
    "key_$_explorer_columns_landscape": COLUMN + "auto",
    "key_$_plugin_center_columns_portrait": COLUMN + "1",
    "key_$_plugin_center_columns_landscape": COLUMN + "4",
}
EXPECTED = {"upgrade.explorer": "3,0", "upgrade.pluginCenter": "1,4"}
EMPTY_PREFS = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n</map>\n"

results = []


def report(name, passed, detail=""):
    results.append(passed)
    print(f"{'PASS' if passed else 'FAIL'} {name}" + (f" ({detail})" if detail else ""), flush=True)
    return passed


def adb(serial, *args, timeout=600, data=None):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, input=data, timeout=timeout)


def shell(serial, command, timeout=120):
    return adb(serial, "shell", command, timeout=timeout).stdout.decode("utf-8", "replace").strip()


def install(serial, apk, replace):
    out = adb(serial, "install", *(["-r"] if replace else []), "-d", "-g", apk, timeout=900)
    text = (out.stdout + out.stderr).decode("utf-8", "replace").strip()
    return "Success" in text, text.splitlines()[-1] if text else ""


def uninstall(serial, package):
    shell(serial, f"pm uninstall {package}")
    shell(serial, f"pm uninstall {package}.test")


def launch_and_stop(serial, package, seconds=12):
    component = shell(serial, f"cmd package resolve-activity --brief {package} | tail -n 1")
    shell(serial, f"am start -n {component}" if "/" in component else f"monkey -p {package} -c android.intent.category.LAUNCHER 1")
    time.sleep(seconds)
    shell(serial, f"am force-stop {package}")
    time.sleep(1)


def prefs_path(package):
    return f"shared_prefs/{package}_preferences.xml"


def read_prefs(serial, package):
    out = adb(serial, "exec-out", "run-as", package, "cat", prefs_path(package))
    text = out.stdout.decode("utf-8", "replace")
    return text if "<map" in text else ""


def write_prefs(serial, package, xml):
    """Pushes [xml] and copies it over the preferences file with run-as, the app stopped; true when it reads back."""
    shell(serial, f"am force-stop {package}")
    with tempfile.NamedTemporaryFile("w", encoding="utf-8", newline="\n", suffix=".xml", delete=False) as handle:
        handle.write(xml)
    local = pathlib.Path(handle.name)
    try:
        adb(serial, "push", str(local), TEMP)
    finally:
        local.unlink(missing_ok=True)
    shell(serial, f"chmod 644 {TEMP}")
    shell(serial, f"run-as {package} sh -c 'mkdir -p shared_prefs && cp {TEMP} {prefs_path(package)}'")
    shell(serial, f"rm -f {TEMP}")
    return read_prefs(serial, package) == xml


def stored_values(xml):
    """The four column keys found in [xml]: {key: string}."""
    values = {}
    for key in STORED:
        match = re.search(r'<string name="' + re.escape(key) + r'">(.*?)</string>', xml)
        if match:
            values[key] = match.group(1)
    return values


def with_columns(xml):
    xml = xml or EMPTY_PREFS
    for key, value in STORED.items():
        xml = re.sub(r'\s*<string name="' + re.escape(key) + r'">.*?</string>', "", xml)
        xml = xml.replace("</map>", f'    <string name="{key}">{value}</string>\n</map>')
    return xml


def run_test(serial, package, phase, extras=()):
    command = ["am", "instrument", "-w", "-r", "-e", "upgrade.phase", phase]
    for name, value in extras:
        command += ["-e", name, value]
    command += ["-e", "class", TEST_CLASS, f"{package}.test/androidx.test.runner.AndroidJUnitRunner"]
    out = adb(serial, "shell", *command, timeout=900).stdout.decode("utf-8", "replace")
    ok = re.search(r"OK \((\d+) tests?\)", out)
    passed = out.count("INSTRUMENTATION_STATUS_CODE: 0")
    skipped = out.count("INSTRUMENTATION_STATUS_CODE: -3") + out.count("INSTRUMENTATION_STATUS_CODE: -4")
    if ok and passed == 1:
        return True, f"1 passed, {skipped} skipped"
    stack = re.search(r"INSTRUMENTATION_STATUS: stack=(.*)", out)
    return False, (stack.group(1)[:400] if stack else out.strip()[-400:])


def fresh(serial, package, args):
    uninstall(serial, package)
    ok, line = install(serial, args.new_apk, replace=False)
    ok_test, line_test = install(serial, args.test_apk, replace=False)
    report("fresh: install the version under test and the test APK", ok and ok_test, f"{line}; {line_test}")
    passed, detail = run_test(serial, package, "fresh")
    report("fresh: nothing stored, everything reads as the defaults", passed, detail)
    launch_and_stop(serial, package)
    values = stored_values(read_prefs(serial, package))
    report("fresh: no column key in the preferences file after a start", not values, f"{values or 'none'}")


def upgrade(serial, package, args):
    uninstall(serial, package)
    ok, line = install(serial, args.old_apk, replace=False)
    report("upgrade: install the old version (07465950a)", ok, line)
    launch_and_stop(serial, package)
    written = write_prefs(serial, package, with_columns(read_prefs(serial, package)))
    launch_and_stop(serial, package)
    kept = stored_values(read_prefs(serial, package))
    report("upgrade: the old version stores and keeps the column settings", written and kept == STORED,
           f"explorer {kept.get('key_$_explorer_columns_portrait')} / {kept.get('key_$_explorer_columns_landscape')}, "
           f"plugin center {kept.get('key_$_plugin_center_columns_portrait')} / {kept.get('key_$_plugin_center_columns_landscape')}")
    ok, line = install(serial, args.new_apk, replace=True)
    ok_test, line_test = install(serial, args.test_apk, replace=False)
    report("upgrade: install the version under test over it", ok and ok_test, f"{line}; {line_test}")
    passed, detail = run_test(serial, package, "upgrade", EXPECTED.items())
    report("upgrade: the old columns read unchanged, the new settings as their defaults", passed,
           f"explorer {EXPECTED['upgrade.explorer']}, plugin center {EXPECTED['upgrade.pluginCenter']}: {detail}")
    launch_and_stop(serial, package)
    after = stored_values(read_prefs(serial, package))
    report("upgrade: the four keys hold the same strings after the new version started", after == STORED,
           f"{len([k for k in STORED if after.get(k) == STORED[k]])} / {len(STORED)} unchanged")


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--old-apk", required=True)
    parser.add_argument("--new-apk", required=True)
    parser.add_argument("--test-apk", required=True)
    parser.add_argument("--mode", choices=["fresh", "upgrade", "both"], default="both")
    parser.add_argument("--allow-device", action="store_true")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    serial, package = args.serial, args.package
    if not serial.startswith("emulator-") and not args.allow_device:
        raise SystemExit("the host is uninstalled here: emulators only (or --allow-device)")
    api = shell(serial, "getprop ro.build.version.sdk")
    abi = shell(serial, "getprop ro.product.cpu.abi")
    print(f"device {serial} API {api} {abi}; old {pathlib.Path(args.old_apk).name}, new {pathlib.Path(args.new_apk).name}")
    if args.mode in ("fresh", "both"):
        fresh(serial, package, args)
    if args.mode in ("upgrade", "both"):
        upgrade(serial, package, args)
    passed = all(results)
    print(f"overall: {'PASS' if passed else 'FAIL'} ({sum(results)} / {len(results)})")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
