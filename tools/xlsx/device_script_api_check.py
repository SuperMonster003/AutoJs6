"""Runs the 3-Tally Sheet host checks on a device (3-Tally Sheet roadmap P1.2, P1.3).

Usage: py -3.12 -I tools/xlsx/device_script_api_check.py -s SERIAL [--host-apk APK] [--test-apk APK]
       [--plugin-apk APK] [--uninstall]

1. install: the given APKs are installed first (adb install -r -t); the host must carry the plugin's signing certificate
   (the plugin's caller guard), so a debug host built without sign.properties / app/sm003.jks cannot bind it.
2. probe (P1.2): XlsxPluginProbeDeviceTest binds the plugin and reads getInfo; the XLSX_PROBE line gives the version,
   contract, required host version, formats and features.
3. script API (P1.3): XlsxScriptApiTest runs a Rhino script through the xlsx module (convenience layer, object layer,
   eachRow, Async forms with cancel, error codes, write against FORMATS_WRITE); the XLSX_SCRIPT line gives the write
   formats and the write outcome.

A class whose plugin is not installed is skipped by the test itself (reported as SKIP). Nothing answers a dialog.
--uninstall removes the test package and the plugin afterwards (the host stays). Output: PASS / FAIL / SKIP per step
with the key values only.

zh-CN: 在设备上运行 3-Tally Sheet 的宿主检查 (3-Tally Sheet 路线图 P1.2, P1.3). 1. 安装: 先安装给出的 APK (adb install -r -t); 宿主须带插件的签名
证书 (插件的调用方守卫), 没有 sign.properties / app/sm003.jks 构建的 debug 宿主无法绑定插件. 2. 探针 (P1.2): XlsxPluginProbeDeviceTest 绑定插件并读取
getInfo; XLSX_PROBE 行给出版本, 契约, 最低宿主版本, 格式与特性. 3. 脚本 API (P1.3): XlsxScriptApiTest 经 xlsx 模块运行 Rhino 脚本 (便捷层, 对象层,
eachRow, 带取消的 Async 形态, 错误码, 按 FORMATS_WRITE 检查写入); XLSX_SCRIPT 行给出可写格式与写入结果. 插件未安装时测试自行跳过 (记为 SKIP).
不应答任何对话框. --uninstall 结束后卸载测试包与插件 (宿主保留). 输出: 每步 PASS / FAIL / SKIP 与关键数值.
"""
import argparse
import re
import subprocess
import sys

TEST_PACKAGE = "org.autojs.autojs6.test"
PLUGIN = "io.github.supermonster003.autojs6.plugin.three.tally.sheet"
RUNNER = TEST_PACKAGE + "/androidx.test.runner.AndroidJUnitRunner"
CLASSES = (
    ("probe", "org.autojs.autojs.core.plugin.xlsx.XlsxPluginProbeDeviceTest", "XlsxPluginProbe", "XLSX_PROBE PASS"),
    ("script", "org.autojs.autojs.core.plugin.xlsx.XlsxScriptApiTest", "XlsxScriptApi", "XLSX_SCRIPT PASS"),
)


def adb(serial, *args, timeout=600):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    return result.returncode, result.stdout + result.stderr


def install(serial, label, apk):
    code, out = adb(serial, "install", "-r", "-t", apk)
    ok = code == 0 and "Success" in out
    print(f"{'PASS' if ok else 'FAIL'} install {label}" + ("" if ok else f": {out.strip().splitlines()[-1] if out.strip() else code}"))
    return ok


def run_class(serial, step, name, tag, marker):
    adb(serial, "logcat", "-c")
    code, out = adb(serial, "shell", "am", "instrument", "-w", "-r", "-e", "class", name, RUNNER, timeout=900)
    _, log = adb(serial, "logcat", "-d", "-s", f"{tag}:I")
    line = next((l for l in log.splitlines() if marker in l), None)
    key = line[line.index(marker) + len(marker):].strip() if line else ""
    if "INSTRUMENTATION_STATUS: stack=" in out and "AssumptionViolatedException" in out:
        print(f"SKIP {step}: the plugin is not installed")
        return True
    passed = re.search(r"OK \((\d+) tests?\)", out)
    if passed and line:
        print(f"PASS {step}: {key}")
        return True
    failure = re.search(r"INSTRUMENTATION_STATUS: stack=([^\n]*)", out)
    detail = failure.group(1).strip()[:300] if failure else (out.strip().splitlines()[-1] if out.strip() else f"exit {code}")
    print(f"FAIL {step}: {detail}")
    return False


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    parser.add_argument("--plugin-apk")
    parser.add_argument("--uninstall", action="store_true")
    args = parser.parse_args()
    ok = True
    for label, apk in (("host", args.host_apk), ("test", args.test_apk), ("plugin", args.plugin_apk)):
        if apk:
            ok = install(args.serial, label, apk) and ok
    if ok:
        for step, name, tag, marker in CLASSES:
            ok = run_class(args.serial, step, name, tag, marker) and ok
    if args.uninstall:
        for package in (TEST_PACKAGE, PLUGIN):
            adb(args.serial, "uninstall", package)
        print("INFO uninstalled the test package and the plugin")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
