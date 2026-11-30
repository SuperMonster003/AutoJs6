"""The refusal of Shizuku with its real dialog, on an emulator (docs/multi-column/ROADMAP.md P10.2, P14.1): runs
`ExplorerShizukuAccessDeviceTest.realDialogAllowedAfterTwoRefusals` and
`ShizukuEntriesDeviceTest.realDialogOfTheDrawerAllowedAfterTwoRefusals`, each with a Shizuku that has no answer for AutoJs6
yet.

    py -3.12 -I tools/multi-column/shizuku_refusal_check.py emulator-PORT SHIZUKU_APK [--package org.autojs.autojs6]
        [--entries explorer,drawer] [--screenshots DIR]

  1. setup: installs SHIZUKU_APK (the released APK, with the libraries of the emulator's ABI; it is not part of the
     repository); the host and the test APK are installed before;
  2. test, for each entry: stops AutoJs6 and the Shizuku server, removes the answers Shizuku remembers (/data/local/tmp/shizuku, and the
     permission an allowed app holds), starts the server with the starter in the APK (like its adb start) and runs the
     test with `shizuku.realDialog=true`: denied twice, each time with a message, then allowed;
  3. restore: the server is stopped, its answers are removed and Shizuku is uninstalled.
Emulators only: on a device of a person, the dialog is theirs to answer. Exit code 0 when the tests pass.

zh-CN: 在模拟器上用真实的 Shizuku 弹窗核对拒绝授权 (docs/multi-column/ROADMAP.md P10.2, P14.1): 在 Shizuku 尚未对 AutoJs6 作出答复时运行
`ExplorerShizukuAccessDeviceTest.realDialogAllowedAfterTwoRefusals` 与 `ShizukuEntriesDeviceTest.realDialogOfTheDrawerAllowedAfterTwoRefusals`
(可用 --entries 选择). 安装 SHIZUKU_APK (已发布的 APK, 含模拟器 ABI 的库; 不入库); 每个入口运行前结束 AutoJs6 与 Shizuku 服务, 删除 Shizuku
记住的答复 (/data/local/tmp/shizuku, 以及已允许的应用持有的权限), 用其 starter 启动服务 (与 adb 启动相同), 再以 `shizuku.realDialog=true` 运行测试:
拒绝两次, 每次都有提示, 然后允许; 最后结束服务, 删除答复并卸载 Shizuku. 只用于模拟器: 在真机上, 弹窗由设备的主人操作.
"""

import argparse
import os
import re
import subprocess
import sys
import tempfile
import time
import zipfile

SHIZUKU = "moe.shizuku.privileged.api"
PERMISSION = "moe.shizuku.manager.permission.API_V23"
STARTER = "/data/local/tmp/shizuku_starter"  # The binary tells its role from its name.
ANSWERS = "/data/local/tmp/shizuku"  # The directory of shizuku.json; nothing else lies in it.
ENTRIES = {
    "explorer": "org.autojs.autojs.ui.explorer.ExplorerShizukuAccessDeviceTest#realDialogAllowedAfterTwoRefusals",
    "drawer": "org.autojs.autojs.permission.ShizukuEntriesDeviceTest#realDialogOfTheDrawerAllowedAfterTwoRefusals",
}


def adb(serial, *args, check=True, timeout=600):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    if check and result.returncode != 0:
        raise SystemExit(f"adb {' '.join(args)} failed: {(result.stderr or result.stdout).strip()[-300:]}")
    return result.stdout


def shell(serial, command, check=True):
    return adb(serial, "shell", command, check=check)


def server_pid(serial):
    return shell(serial, "pidof shizuku_server", check=False).strip()


def stop_server(serial):
    pid = server_pid(serial)
    if pid:
        shell(serial, f"kill -9 {pid}", check=False)
        time.sleep(1)
    shell(serial, f"rm -rf {ANSWERS}", check=False)


def push_starter(serial, apk):
    """The starter of Shizuku lies in its APK, which is installed without extracting the libraries."""
    abi = shell(serial, "getprop ro.product.cpu.abi").strip()
    with zipfile.ZipFile(apk) as archive, tempfile.TemporaryDirectory() as directory:
        starter = os.path.join(directory, "starter")
        with open(starter, "wb") as output:
            output.write(archive.read(f"lib/{abi}/libshizuku.so"))
        adb(serial, "push", starter, STARTER)
    shell(serial, f"chmod 755 {STARTER}")


def start_server(serial):
    base = re.search(r"package:(\S+)/base\.apk", shell(serial, f"pm path {SHIZUKU}"))
    if not base:
        raise SystemExit("Shizuku is not installed")
    out = shell(serial, f"{STARTER} --apk={base.group(1)}/base.apk", check=False)
    deadline = time.monotonic() + 30
    while not server_pid(serial):
        if time.monotonic() > deadline:
            raise SystemExit(f"Shizuku did not start: {out.strip()[-300:]}")
        time.sleep(0.5)
    time.sleep(2)


def run(serial, package, case, screenshots):
    shell(serial, f"am force-stop {package}")
    shell(serial, f"am force-stop {SHIZUKU}")
    stop_server(serial)
    # An allowed app also holds this permission, which Shizuku reads as an answer.
    shell(serial, f"pm revoke {package} {PERMISSION}", check=False)
    start_server(serial)
    extras = ["-e", "shizuku.realDialog", "true"] + (["-e", "shizuku.screenshots", "true"] if screenshots else [])
    out = adb(serial, "shell", "am", "instrument", "-w", "-r", *extras, "-e", "class", case,
              f"{package}.test/androidx.test.runner.AndroidJUnitRunner", check=False)
    passed = bool(re.search(r"OK \(1 test\)", out)) and "INSTRUMENTATION_STATUS_CODE: 0" in out
    stack = re.search(r"INSTRUMENTATION_STATUS: stack=(.*)", out)
    name = case.rsplit(".", 1)[1]
    print(f"{'PASS' if passed else 'FAIL'} {name}" + ("" if passed else f": {(stack.group(1) if stack else out.strip())[-400:]}"))
    return passed


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("serial")
    parser.add_argument("apk")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--entries", default=",".join(ENTRIES), help=f"of {', '.join(ENTRIES)}")
    parser.add_argument("--screenshots")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    serial, package = args.serial, args.package
    entries = args.entries.split(",")
    if not all(entry in ENTRIES for entry in entries):
        parser.error(f"--entries: of {', '.join(ENTRIES)}")
    if not serial.startswith("emulator-"):
        raise SystemExit("Emulators only: on a device, the dialog of Shizuku is answered by its owner")
    adb(serial, "install", "-r", args.apk)
    push_starter(serial, args.apk)
    version = re.search(r"versionName=(\S+)", shell(serial, f"dumpsys package {SHIZUKU}"))
    print(f"device {serial} API {shell(serial, 'getprop ro.build.version.sdk').strip()}; Shizuku {version.group(1) if version else '-'}")
    failed = []
    try:
        for entry in entries:
            if not run(serial, package, ENTRIES[entry], bool(args.screenshots)):
                failed.append(entry)
        if args.screenshots:
            os.makedirs(args.screenshots, exist_ok=True)
            names = shell(serial, f"run-as {package} ls cache/shizuku-access-screenshots", check=False).split()
            for name in names:
                data = subprocess.run(["adb", "-s", serial, "exec-out", f"run-as {package} cat cache/shizuku-access-screenshots/{name}"], capture_output=True).stdout
                with open(os.path.join(args.screenshots, name), "wb") as output:
                    output.write(data)
            print(f"screenshots: {', '.join(names)}")
            shell(serial, f"run-as {package} rm -rf cache/shizuku-access-screenshots", check=False)
    finally:
        stop_server(serial)
        shell(serial, f"rm -f {STARTER}", check=False)
        adb(serial, "uninstall", SHIZUKU, check=False)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
