"""Device helpers shared by tools/issue594/issue594_fgs_check.py and tools/issue594/issue596_roundtrip_check.py.

The originals of the packages a check replaces are pulled once into `<work>/backup.json` (with their md5) and installed
back by `restore`, so several runs (before and after a fix) can share one backup:

    py -3.12 -I tools/issue594/device_common.py restore -s SERIAL --work DIR

`instrument` runs test classes on the installed host / test APKs (regression runs) with one PASS / FAIL line per class:

    py -3.12 -I tools/issue594/device_common.py instrument -s SERIAL --work DIR --classes CLASS[,CLASS...]

zh-CN: tools/issue594/issue594_fgs_check.py 与 tools/issue594/issue596_roundtrip_check.py 共用的设备辅助函数. 检查替换的包的原版只备份一次
(`<work>/backup.json`, 带 md5), 由 `restore` 装回, 修复前后的多次运行共用同一份备份.
`instrument` 在已安装的宿主 / 测试 APK 上运行测试类 (回归), 每个类输出一行 PASS / FAIL.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import pathlib
import subprocess
import sys

HOST = "org.autojs.autojs6"
TEST = f"{HOST}.test"
TEMPLATE = "org.autojs.plugin.apkbuilder.template"
RUNNER = f"{TEST}/androidx.test.runner.AndroidJUnitRunner"
HOST_FILES = f"/sdcard/Android/data/{HOST}/files"

# The Plugin Center switches of the host; the producer needs the template plugin switched on.
# zh-CN: 宿主的插件中心开关; 生产者需要模板插件处于开启状态.
ENABLE_STATE = "shared_prefs/plugin_center_enable_state.xml"
TEMPLATE_OFF = f'<boolean name="key_$_enabled_plugin_$_{TEMPLATE}" value="false" />'.encode()
TEMPLATE_ON = f'<boolean name="key_$_enabled_plugin_$_{TEMPLATE}" value="true" />'.encode()


def adb(serial, *args, check=False):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=check)


def installed(serial, package):
    return f"package:{package}" in adb(serial, "shell", "pm", "list", "packages", package).stdout.split()


def code_paths(serial, package):
    return [l.removeprefix("package:").strip() for l in adb(serial, "shell", "pm", "path", package).stdout.splitlines()
            if l.startswith("package:")]


def device_md5(serial, package):
    return sorted(adb(serial, "shell", "md5sum", p).stdout.split()[0] for p in code_paths(serial, package))


def install(serial, apk, *flags):
    out = adb(serial, "install", "-r", "-t", *flags, str(apk))
    if "Success" not in out.stdout:
        sys.exit(f"install {pathlib.Path(apk).name}: {(out.stdout + out.stderr).strip()[-300:]}")


def backup(serial, work, packages=(HOST, TEST, TEMPLATE)):
    """Pulls the installed [packages] into [work] once; later calls keep the first backup."""
    record = work / "backup.json"
    saved = json.loads(record.read_text(encoding="utf-8")) if record.exists() else {}
    for package in packages:
        if package in saved:
            continue
        if not installed(serial, package):
            saved[package] = None
            continue
        paths = code_paths(serial, package)
        if len(paths) != 1:
            sys.exit(f"{package}: split APKs are not handled ({len(paths)})")
        local = work / f"original-{package}.apk"
        if adb(serial, "pull", paths[0], str(local)).returncode:
            # The sync service of older adbd (API 24) cannot pull from /data/app; the APK itself is readable, so cat it.
            # zh-CN: 旧版 adbd (API 24) 的同步服务无法从 /data/app 拉取, 但 APK 本身可读, 改用 cat 读出.
            local.write_bytes(subprocess.run(["adb", "-s", serial, "exec-out", "cat", paths[0]], capture_output=True,
                                             check=True).stdout)
        md5 = hashlib.md5(local.read_bytes()).hexdigest()
        if [md5] != device_md5(serial, package):
            sys.exit(f"{package}: the pulled APK differs from the installed one")
        saved[package] = {"apk": str(local), "md5": md5}
    record.write_text(json.dumps(saved, indent=2), encoding="utf-8")
    return saved


def read_host_file(serial, path):
    """Bytes of [path] in the data directory of the debuggable host, or None when it is missing."""
    if adb(serial, "shell", f"run-as {HOST} test -f {path} && echo found").stdout.strip() != "found":
        return None
    return subprocess.run(["adb", "-s", serial, "exec-out", "run-as", HOST, "cat", path], capture_output=True,
                          check=True).stdout


def write_host_file(serial, path, data, work):
    """Replaces [path] in the data directory of the debuggable host (stopped first) with [data] and checks the bytes."""
    local = work / "host-file.tmp"
    remote = "/data/local/tmp/issue594-host-file.tmp"
    local.write_bytes(data)
    try:
        adb(serial, "push", str(local), remote, check=True)
        adb(serial, "shell", "chmod", "644", remote)
        adb(serial, "shell", "am", "force-stop", HOST)
        adb(serial, "shell", "run-as", HOST, "cp", remote, path)
    finally:
        adb(serial, "shell", "rm", "-f", remote)
        local.unlink(missing_ok=True)
    if read_host_file(serial, path) != data:
        raise RuntimeError(f"{path}: the bytes on the device differ after the write")


def enable_template(serial, work):
    """Switches the template plugin on in Plugin Center when it is off; the original bytes are kept for `restore`."""
    original = work / "enable-state.orig"
    state = read_host_file(serial, ENABLE_STATE)
    if state is not None and TEMPLATE_OFF in state:
        if not original.exists():
            original.write_bytes(state)
        write_host_file(serial, ENABLE_STATE, state.replace(TEMPLATE_OFF, TEMPLATE_ON), work)
        print("note: the template plugin is switched off in Plugin Center, switched on for the check")


def instrument(serial, test_class, *extras):
    """Runs [test_class] and returns {test name: "pass" | "fail" | "skip"} with the raw output."""
    out = adb(serial, "shell", "am", "instrument", "-w", "-r", "-e", "class", test_class, *extras, RUNNER).stdout
    results = {}
    current = {}
    for line in out.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: "):
            key, _, value = line.removeprefix("INSTRUMENTATION_STATUS: ").partition("=")
            current[key] = value
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            code = int(line.removeprefix("INSTRUMENTATION_STATUS_CODE: "))
            name = f"{current.get('class', '?').rsplit('.', 1)[-1]}#{current.get('test', '?')}"
            if code == 0:
                results[name] = "pass"
            elif code in (-1, -2):
                results[name] = "fail"
            elif code in (-3, -4):
                results[name] = "skip"
            current = {}
    return results, out


def restore(serial, work):
    """Puts the Plugin Center state back, installs the originals back (or uninstalls what was not there), checks md5."""
    messages = []
    failures = []
    original_state = work / "enable-state.orig"
    if original_state.exists():
        try:
            write_host_file(serial, ENABLE_STATE, original_state.read_bytes(), work)
            original_state.unlink()
            messages.append("enable state restored")
        except (OSError, RuntimeError, subprocess.CalledProcessError) as e:
            failures.append(f"restore {ENABLE_STATE}: {e}")
    record = work / "backup.json"
    saved = json.loads(record.read_text(encoding="utf-8")) if record.exists() else {}
    for package, entry in saved.items():
        name = package.rsplit(".", 1)[-1]
        if entry is None:
            if installed(serial, package):
                adb(serial, "uninstall", package)
            messages.append(f"{name} removed")
            continue
        install(serial, entry["apk"], "-d")
        same = device_md5(serial, package) == [entry["md5"]]
        messages.append(f"{name} {'md5 ok' if same else 'MD5 DIFFERS'} ({entry['md5'][:8]})")
        if not same:
            failures.append(f"restore {package}: md5 differs")
    if not failures:
        record.unlink(missing_ok=True)
    print("restore: " + (", ".join(messages) or "nothing to restore"))
    for failure in failures:
        print(f"  FAIL {failure}")
    return failures


def run_classes(serial, work, classes):
    """Runs each test class on the installed host / test APKs and prints one PASS / FAIL line per class with counts
    and the names of failed tests. Returns the number of classes that failed or ran no test."""
    work.mkdir(parents=True, exist_ok=True)
    enable_template(serial, work)
    failed = 0
    for test_class in classes:
        results, out = instrument(serial, test_class)
        counts = {status: sum(1 for value in results.values() if value == status) for status in ("pass", "fail", "skip")}
        bad = sorted(name for name, status in results.items() if status == "fail")
        ok = results and not bad and "FAILURES!!!" not in out and "INSTRUMENTATION_FAILED" not in out
        label = test_class.rsplit(".", 1)[-1]
        print(f"{'PASS' if ok else 'FAIL'} {label}: {counts['pass']} passed, {counts['fail']} failed, {counts['skip']} skipped")
        for name in bad[:10]:
            print(f"  failed: {name}")
        if not ok:
            failed += 1
            (work / f"{label}.instrument.txt").write_text(out, encoding="utf-8")
    return failed


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("command", choices=["restore", "instrument"])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--classes", default="", help="instrument: comma separated fully qualified test classes")
    args = parser.parse_args()
    if args.command == "instrument":
        classes = [name for name in args.classes.split(",") if name]
        if not classes:
            parser.error("instrument needs --classes")
        sys.exit(1 if run_classes(args.serial, pathlib.Path(args.work), classes) else 0)
    sys.exit(1 if restore(args.serial, pathlib.Path(args.work)) else 0)


if __name__ == "__main__":
    main()
