"""Checks the 3-Paper PDF registration of the host and the binding to the plugin on a device (3-Paper PDF roadmap P1.2,
P1.6).

Usage: py -3.12 -I tools/paper-pdf/device_check.py -s SERIAL [--host-apk APK --test-apk APK] [--plugin-apk APK]
       [--keep-plugin] [--screenshot DIR]

1. --host-apk / --test-apk install the host debug build and its androidTest APK first (adb install -r -t). The host
   must be signed with the plugin's certificate, and a local debug host needs VERSION_BUILD 6641 for the binding (the
   host refuses plugins below its floor of 6641, the plugin requires 6641).
2. Without the plugin (skipped as INFO when the plugin is already installed and no --plugin-apk was given to install
   afterwards): ExplorerPdfPreviewerInstrumentationTest (a tap on a .pdf launches the plugin's open action; without the
   plugin the guidance dialog names 3-Paper PDF, offers other apps and opens the Plugin Center at the plugin),
   PluginWizardPdfDeviceTest (the wizard row under the file manager category once the index lists the plugin) and
   PdfPluginBindingDeviceTest#withoutThePluginIsAvailableAnswersFalse.
3. With --plugin-apk the plugin is installed (adb install -r -t) and PdfPluginBindingDeviceTest#getInfo... binds it
   over the real Binder: pdf.isAvailable() is true and getInfo answers the page count of a 3-page fixture. The plugin is
   uninstalled again afterwards unless --keep-plugin is given or it was installed before.

The guidance dialog test saves pdf-guidance.png in the host's cache; --screenshot DIR copies it out (run-as, debug
builds only; not committed). No dialog is answered from the shell: the dialog test clicks its own dialog through the
instrumentation. Output: PASS / FAIL / INFO per test with the key values.

zh-CN: 在设备上检查宿主对 3-Paper PDF 的注册以及与插件的绑定 (3-Paper PDF 路线图 P1.2, P1.6). 1. --host-apk / --test-apk 先安装宿主 debug 包与
androidTest 包 (adb install -r -t). 宿主须与插件使用相同证书签名, 本地 debug 宿主要把 VERSION_BUILD 设为 6641 才能绑定 (宿主拒绝低于自身下限 6641
的插件, 插件也要求 6641). 2. 未安装插件时 (插件已装且未给出 --plugin-apk 时记为 INFO 跳过): ExplorerPdfPreviewerInstrumentationTest (点按 .pdf
启动插件的打开动作; 未装插件时引导对话框写明 3-Paper PDF, 提供其他应用, 并打开插件中心中的该插件), PluginWizardPdfDeviceTest (索引收录插件后向导在
文件管理器分类下的行) 与 PdfPluginBindingDeviceTest#withoutThePluginIsAvailableAnswersFalse. 3. 给出 --plugin-apk 时安装插件 (adb install -r -t),
PdfPluginBindingDeviceTest#getInfo... 经真实 Binder 绑定: pdf.isAvailable() 为 true, getInfo 返回 3 页样例的页数. 结束后卸载插件, 除非给出
--keep-plugin 或插件原本已安装. 引导对话框测试把 pdf-guidance.png 存在宿主缓存目录, --screenshot DIR 把它复制出来 (run-as, 仅 debug 包; 不入库).
不从 shell 应答任何对话框: 对话框测试经 instrumentation 点按自己弹出的对话框. 输出: 每个测试的 PASS / FAIL / INFO 与关键值.
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

HOST = "org.autojs.autojs6"
RUNNER = f"{HOST}.test/androidx.test.runner.AndroidJUnitRunner"
PLUGIN = "io.github.supermonster003.autojs6.plugin.three.paper.pdf"
TAG = "PaperPdfBinding"
WITHOUT_PLUGIN = (
    "org.autojs.autojs.ui.explorer.ExplorerPdfPreviewerInstrumentationTest",
    "org.autojs.autojs.core.plugin.center.PluginWizardPdfDeviceTest",
    "org.autojs.autojs.core.plugin.pdf.PdfPluginBindingDeviceTest#withoutThePluginIsAvailableAnswersFalse",
)
WITH_PLUGIN = (
    "org.autojs.autojs.core.plugin.pdf.PdfPluginBindingDeviceTest#getInfoAnswersThePageCountOverTheRealBinder",
    "org.autojs.autojs.ui.explorer.ExplorerPdfPreviewerInstrumentationTest#theOpenActionOfThePluginOpensAPdf",
)
CODES = {0: "PASS", -1: "FAIL", -2: "FAIL", -3: "INFO", -4: "INFO"}


def adb(serial, *args, check=True, timeout=600):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=check, timeout=timeout).stdout.strip()


def installed_version(serial, package):
    match = re.search(r"versionCode=(\d+)", adb(serial, "shell", "dumpsys", "package", package, check=False))
    return int(match.group(1)) if match else None


def install(serial, apk):
    out = subprocess.run(["adb", "-s", serial, "install", "-r", "-t", str(apk)], capture_output=True, text=True,
                         timeout=600)
    detail = (out.stdout + out.stderr).strip().splitlines() or ["no output"]
    return out.returncode == 0 and "Success" in out.stdout, detail[-1]


def instrument(serial, target):
    """Runs one class or method; returns [(test, verdict, detail)]."""
    raw = adb(serial, "shell", "am", "instrument", "-w", "-r", "-e", "class", target, RUNNER, check=False, timeout=900)
    results, current = [], {}
    for line in raw.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: "):
            key, _, value = line[len("INSTRUMENTATION_STATUS: "):].partition("=")
            current[key] = value
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            code = int(line.split(": ", 1)[1])
            if code != 1:
                detail = current.get("stack", "").strip().splitlines()[:1]
                results.append((f"{current.get('class', '?').rsplit('.', 1)[-1]}#{current.get('test', '?')}",
                                CODES.get(code, f"CODE {code}"), detail[0] if detail else ""))
            current = {}
    if not results:
        tail = [line for line in raw.splitlines() if line.strip()][-3:]
        results.append((target.rsplit(".", 1)[-1], "FAIL", " | ".join(tail) or "no instrumentation output"))
    return results


def report(results):
    for test, verdict, detail in results:
        print(f"{verdict} {test}" + (f": {detail}" if detail else ""))
    return all(verdict != "FAIL" for _, verdict, _ in results)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--host-apk", type=Path)
    parser.add_argument("--test-apk", type=Path)
    parser.add_argument("--plugin-apk", type=Path)
    parser.add_argument("--keep-plugin", action="store_true")
    parser.add_argument("--screenshot", type=Path)
    args = parser.parse_args()
    serial, ok = args.serial, True

    for apk in (args.host_apk, args.test_apk):
        if apk:
            done, detail = install(serial, apk)
            print(f"{'PASS' if done else 'FAIL'} install {apk.name}: {detail}")
            ok &= done
    if not ok:
        return 1
    print(f"INFO host versionCode={installed_version(serial, HOST)} sdk={adb(serial, 'shell', 'getprop', 'ro.build.version.sdk')}")

    preinstalled = installed_version(serial, PLUGIN)
    if preinstalled is None:
        for target in WITHOUT_PLUGIN:
            ok &= report(instrument(serial, target))
        if args.screenshot:
            args.screenshot.mkdir(parents=True, exist_ok=True)
            shot = args.screenshot / "pdf-guidance.png"
            with open(shot, "wb") as stream:
                subprocess.run(["adb", "-s", serial, "exec-out", "run-as", HOST, "cat", "cache/pdf-guidance.png"],
                               stdout=stream, timeout=60)
            print(f"INFO screenshot {shot} ({shot.stat().st_size} B)")
    else:
        print(f"INFO plugin {preinstalled} already installed: the tests without the plugin are skipped")

    if args.plugin_apk:
        done, detail = install(serial, args.plugin_apk)
        print(f"{'PASS' if done else 'FAIL'} install {args.plugin_apk.name}: {detail}")
        ok &= done
    if installed_version(serial, PLUGIN) is not None:
        print(f"INFO plugin versionCode={installed_version(serial, PLUGIN)}")
        adb(serial, "logcat", "-c", check=False)
        for target in WITH_PLUGIN:
            ok &= report(instrument(serial, target))
        for line in adb(serial, "logcat", "-d", "-s", f"{TAG}:I", check=False).splitlines():
            if "RESULT" in line:
                print("INFO " + line[line.index("RESULT"):])
        if args.plugin_apk and preinstalled is None and not args.keep_plugin:
            print(f"INFO uninstall plugin: {adb(serial, 'uninstall', PLUGIN, check=False)}")
    else:
        print("INFO plugin not installed: the binding test is skipped (give --plugin-apk)")

    print("RESULT " + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
