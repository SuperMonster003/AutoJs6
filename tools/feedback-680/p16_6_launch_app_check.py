"""feedback-680 P16.6 (Q102): app.launchApp with several apps of the same label prefers one with a launcher entry.

Usage: py -3.12 -I -u tools/feedback-680/p16_6_launch_app_check.py SERIAL [--label NAME] [--expect old|new]
       [--app-locale TAG] [--backup DIR] [--install APK] [--restore DIR] [--cleanup]

MIUI has two apps labeled "Settings": com.xiaomi.misettings without a launcher entry and com.android.settings with one.
Before the fix app.launchApp("Settings") took the first match and returned false. The check runs a small script in the
host installed on the device (started through RunIntentActivity with the host in the foreground) that calls
app.getPackageName(NAME) and app.launchApp(NAME), then reads the resumed activity. Output: one PASS / FAIL line per item
with the key values.

--backup DIR pulls the installed host APK (and records its md5) before anything is installed; --install APK installs a
host build over it (install -r -d keeps the data); --restore DIR installs the backup again and compares the md5.
--cleanup removes the pushed script directory. Steps run in the order backup, install, check, restore, cleanup; the check
runs unless only --backup / --restore / --cleanup are given.

Labels follow the app language of the host: with zh-Hans the two apps are "设置" and "小米设置" and do not share a label.
--app-locale TAG sets the app language of the host (cmd locale set-app-locales) for the check and sets the previous one
back afterwards (the host is started once more so that its language setting follows).

zh-CN: feedback-680 P16.6 (Q102): 同名应用中 app.launchApp 优先选有启动入口的应用. MIUI 上有两个名为 "Settings" 的应用:
没有启动入口的 com.xiaomi.misettings 与有入口的 com.android.settings, 修复前 app.launchApp("Settings") 取第一个匹配并返回 false.
本脚本在设备上已安装的宿主里 (宿主在前台, 经 RunIntentActivity) 运行一个小脚本, 调用 app.getPackageName / app.launchApp,
然后读取前台活动; 每项输出一行 PASS / FAIL 与关键数值. --backup / --install / --restore 分别备份, 覆盖安装与装回宿主.
"""
import argparse
import hashlib
import json
import pathlib
import subprocess
import sys
import time

PACKAGE = "org.autojs.autojs6"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
DEVICE_DIR = "/sdcard/Download/aj6-f680-p22"
CANDIDATES = ["com.xiaomi.misettings", "com.android.settings"]


def adb(serial, *args, check=False):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=check)


def report(ok, item, detail):
    print(f"{'PASS' if ok else 'FAIL'} {item}: {detail}")
    return ok


def host_paths(serial):
    out = adb(serial, "shell", "pm", "path", PACKAGE).stdout
    return [line.split(":", 1)[1].strip() for line in out.splitlines() if line.startswith("package:")]


def device_md5(serial, path):
    out = adb(serial, "shell", "md5sum", path).stdout.split()
    return out[0] if out else "?"


def host_version(serial):
    out = adb(serial, "shell", "dumpsys", "package", PACKAGE).stdout
    keys = ("versionCode=", "lastUpdateTime=")
    found = {}
    for line in out.splitlines():
        for part in line.strip().split():
            for key in keys:
                if part.startswith(key) and key not in found:
                    found[key] = part[len(key):]
    line_update = next((l.strip() for l in out.splitlines() if "lastUpdateTime=" in l), "")
    return found.get("versionCode=", "?"), line_update.replace("lastUpdateTime=", "")


def backup(serial, directory):
    directory.mkdir(parents=True, exist_ok=True)
    paths = host_paths(serial)
    if len(paths) != 1:
        return report(False, "backup", f"expected one APK, got {paths}")
    local = directory / "host-base.apk"
    adb(serial, "pull", paths[0], str(local), check=True)
    md5 = hashlib.md5(local.read_bytes()).hexdigest()
    (directory / "host-base.md5").write_text(md5 + "\n", encoding="utf-8")
    version, updated = host_version(serial)
    return report(md5 == device_md5(serial, paths[0]), "backup", f"md5 {md5[:8]}, versionCode {version}, updated {updated}")


def install(serial, apk):
    result = adb(serial, "install", "-r", "-d", str(apk))
    paths = host_paths(serial)
    md5 = device_md5(serial, paths[0]) if paths else "?"
    version, updated = host_version(serial)
    return report("Success" in result.stdout, "install", f"{apk.name}, md5 {md5[:8]}, versionCode {version}, updated {updated}")


def restore(serial, directory):
    local = directory / "host-base.apk"
    expected = (directory / "host-base.md5").read_text(encoding="utf-8").strip()
    result = adb(serial, "install", "-r", "-d", str(local))
    paths = host_paths(serial)
    md5 = device_md5(serial, paths[0]) if paths else "?"
    return report("Success" in result.stdout and md5 == expected, "restore", f"md5 {md5[:8]} (backup {expected[:8]})")


def launcher_entry(serial, package):
    out = adb(serial, "shell", "cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN",
              "-c", "android.intent.category.LAUNCHER", package).stdout.strip().splitlines()
    return out[-1].strip() if out and "/" in out[-1] else None


def installed(serial, package):
    return bool(adb(serial, "shell", "pm", "path", package).stdout.strip())


def resumed_package(serial):
    out = adb(serial, "shell", "dumpsys", "activity", "activities").stdout
    for line in out.splitlines():
        if "topResumedActivity=" in line or "mResumedActivity:" in line:
            for part in line.split():
                if "/" in part and "." in part:
                    return part.split("/")[0]
    return "?"


def app_locales(serial):
    out = adb(serial, "shell", "cmd", "locale", "get-app-locales", PACKAGE).stdout.strip()
    return out.rsplit("[", 1)[-1].rstrip("]") if "[" in out else ""


def set_app_locales(serial, tag):
    adb(serial, "shell", "cmd", "locale", "set-app-locales", PACKAGE, "--locales", tag)
    adb(serial, "shell", "am", "force-stop", PACKAGE)
    adb(serial, "shell", "monkey", "-p", PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(4)
    return app_locales(serial)


def check(serial, label, expect):
    results = []
    for package in CANDIDATES:
        print(f"INFO {package}: installed {installed(serial, package)}, launcher entry {launcher_entry(serial, package)}")
    version, updated = host_version(serial)
    print(f"INFO host: versionCode {version}, updated {updated}")
    adb(serial, "shell", "mkdir", "-p", DEVICE_DIR)
    out = f"{DEVICE_DIR}/p16_6.out"
    remote = f"{DEVICE_DIR}/p16_6.js"
    script = pathlib.Path(__file__).with_name("p16_6_launch_app_check.js.tmp")
    script.write_text(
        "var r = {};\n"
        f"try {{ r.packageName = String(app.getPackageName({json.dumps(label)})); }} catch (e) {{ r.packageName = 'throws ' + e; }}\n"
        f"try {{ r.launched = app.launchApp({json.dumps(label)}); }} catch (e) {{ r.launched = 'throws ' + e; }}\n"
        f"files.write({json.dumps(out)}, JSON.stringify(r));\n",
        encoding="utf-8")
    try:
        adb(serial, "push", str(script), remote, check=True)
    finally:
        script.unlink()
    adb(serial, "shell", "rm", "-f", out)
    for package in CANDIDATES:
        adb(serial, "shell", "am", "force-stop", package)
    adb(serial, "shell", "monkey", "-p", PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(3)
    adb(serial, "shell", "am", "start", "-n", f"{PACKAGE}/{RUN_ACTIVITY}", "-e", "path", remote, check=True)
    text = ""
    deadline = time.time() + 30
    while time.time() < deadline and not text:
        time.sleep(1)
        text = adb(serial, "shell", "cat", out).stdout.strip()
        if "No such file" in text:
            text = ""
    if not text:
        return report(False, "script", "no result within 30 s")
    time.sleep(3)
    result = json.loads(text)
    top = resumed_package(serial)
    print(f"INFO {label}: getPackageName {result['packageName']}, launchApp {result['launched']}, resumed {top}")
    if expect == "new":
        results.append(report(result["launched"] is True, "launchApp", f"{result['launched']} (expected true)"))
        results.append(report(top == "com.android.settings", "resumed", f"{top} (expected com.android.settings)"))
    elif expect == "old":
        results.append(report(result["launched"] is False, "launchApp", f"{result['launched']} (expected false before the fix)"))
        results.append(report(top == PACKAGE, "resumed", f"{top} (expected the host)"))
    results.append(report(result["packageName"] in CANDIDATES, "getPackageName",
                          f"{result['packageName']} (unchanged: the first app of the label)"))
    return all(results)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--label", default="Settings")
    parser.add_argument("--expect", choices=["old", "new"])
    parser.add_argument("--app-locale")
    parser.add_argument("--backup", type=pathlib.Path)
    parser.add_argument("--install", type=pathlib.Path)
    parser.add_argument("--restore", type=pathlib.Path)
    parser.add_argument("--cleanup", action="store_true")
    args = parser.parse_args()
    ok = True
    if args.backup:
        ok &= backup(args.serial, args.backup)
    if args.install:
        ok &= install(args.serial, args.install)
    if args.expect or not (args.backup or args.restore or args.cleanup):
        previous = app_locales(args.serial)
        if args.app_locale:
            print(f"INFO app locale: {previous} -> {set_app_locales(args.serial, args.app_locale)}")
        try:
            ok &= check(args.serial, args.label, args.expect)
        finally:
            if args.app_locale:
                now = set_app_locales(args.serial, previous) if previous else set_app_locales(args.serial, '""')
                ok &= report(now == previous, "app locale restored", f"{now} (was {previous})")
    if args.restore:
        ok &= restore(args.serial, args.restore)
    if args.cleanup:
        adb(args.serial, "shell", "rm", "-rf", DEVICE_DIR)
        print(f"INFO cleanup: removed {DEVICE_DIR}")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
