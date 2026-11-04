#!/usr/bin/env python3
"""Run the events dispatch device tests (issue #590) on one device and report each test.

Runs `EventsDispatchDeviceTest` (or the methods given with `--method`) through `am instrument -r` and prints one line
per test: PASS / FAIL / SKIP with its time, and for a failure the first lines of its stack. `--install` installs the
host debug APK of the device's ABI and the androidTest APK from app/build/outputs first. The tests need the host's
accessibility service; `--enable-accessibility` adds it to the enabled services through `settings put secure`, meant
for emulators, and binds it again once `am instrument` has restarted the host (the restart leaves it crashed). On a
phone, enable it on the device instead.

Usage:
  python .python/events_dispatch_device_tests.py --serial emulator-5604 [--install] [--enable-accessibility] [--method name ...]

Exit code: 0 when no test failed.
"""
from __future__ import annotations

import argparse
import pathlib
import subprocess
import sys
import threading
import time

ROOT = pathlib.Path(__file__).resolve().parent.parent
RUNNER = "org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner"
TEST = "org.autojs.autojs.runtime.api.EventsDispatchDeviceTest"
PACKAGE = "org.autojs.autojs6"
SERVICE = PACKAGE + "/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher"
# am instrument status codes: 1 start, 0 ok, -1 error, -2 failure, -3 ignored, -4 assumption failure.
RESULTS = {"0": "PASS", "-1": "FAIL", "-2": "FAIL", "-3": "SKIP", "-4": "SKIP"}


def adb(serial: str, *args: str, timeout: float | None = None) -> str:
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, check=False, timeout=timeout).stdout.decode("utf-8", "replace")


def install(serial: str) -> None:
    abi = adb(serial, "shell", "getprop", "ro.product.cpu.abi").strip()
    outputs = ROOT / "app" / "build" / "outputs" / "apk"
    apks = sorted((outputs / "app" / "debug").glob(f"autojs6-v*-{abi}.apk")) or sorted((outputs / "app" / "debug").glob("autojs6-v*-universal.apk"))
    if not apks:
        sys.exit(f"no host debug APK for {abi}; build :app:assembleAppDebug first")
    for apk, flags in ((apks[-1], ["-r", "-d", "-t"]), (outputs / "androidTest" / "app" / "debug" / "app-app-debug-androidTest.apk", ["-r", "-t"])):
        lines = adb(serial, "install", *flags, str(apk)).strip().splitlines()
        print(f"install {apk.name}: {lines[-1] if lines else '?'}")


def host_service_bound(serial: str) -> bool:
    for line in adb(serial, "shell", "dumpsys", "accessibility").splitlines():
        if line.strip().startswith("Bound services:"):
            return "label=AutoJs6" in line
    return False


def enable_accessibility(serial: str, rebind: bool = False) -> None:
    def put(services: list[str]) -> None:
        adb(serial, "shell", "settings", "put", "secure", "enabled_accessibility_services", ":".join(services) or '""')

    # Enabled right after installing, before the host first ran, the binding can stay pending, and the restart by
    # am instrument leaves the service crashed: writing the list again binds it.
    # zh-CN: 安装后宿主尚未运行时启用, 绑定可能一直挂起; am instrument 重启宿主后服务处于 crashed 状态: 重新写入列表即可绑定.
    def write_again() -> None:
        put([s for s in services if s != SERVICE])
        time.sleep(2)
        put(services)

    current = adb(serial, "shell", "settings", "get", "secure", "enabled_accessibility_services").strip()
    services = [s for s in current.split(":") if s and s != "null"]
    if SERVICE not in services:
        services.append(SERVICE)
        put(services)
    adb(serial, "shell", "settings", "put", "secure", "accessibility_enabled", "1")
    if rebind:
        write_again()
    for attempt in range(2):
        deadline = time.monotonic() + 10
        while time.monotonic() < deadline:
            if host_service_bound(serial):
                print("accessibility service: bound")
                return
            time.sleep(1)
        if attempt == 0:
            write_again()
    print("accessibility service: not bound after 20 s")


def rebind_after_restart(serial: str, previous_pid: str) -> None:
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        pid = adb(serial, "shell", "pidof", PACKAGE).strip()
        if pid and pid != previous_pid:
            enable_accessibility(serial, rebind=True)
            return
        time.sleep(0.5)
    print("host did not restart for the instrumentation")


def run(serial: str, methods: list[str], rebind: bool) -> int:
    target = ",".join(f"{TEST}#{m}" for m in methods) if methods else TEST
    api = adb(serial, "shell", "getprop", "ro.build.version.sdk").strip()
    print(f"device {serial} API {api}: {target.replace(TEST, 'EventsDispatchDeviceTest')}")
    previous_pid = adb(serial, "shell", "pidof", PACKAGE).strip()
    process = subprocess.Popen(
        ["adb", "-s", serial, "shell", "am", "instrument", "-w", "-r", "-e", "class", target, RUNNER],
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
    )
    if rebind:
        threading.Thread(target=rebind_after_restart, args=(serial, previous_pid), daemon=True).start()
    status: dict[str, str] = {}
    stack: list[str] = []
    in_stack = False
    started = time.monotonic()
    counts = {"PASS": 0, "FAIL": 0, "SKIP": 0}
    tail: list[str] = []
    assert process.stdout is not None
    for raw in process.stdout:
        line = raw.decode("utf-8", "replace").rstrip("\r\n")
        tail = (tail + [line])[-5:]
        if line.startswith("INSTRUMENTATION_STATUS: "):
            in_stack = False
            key, _, value = line[len("INSTRUMENTATION_STATUS: "):].partition("=")
            status[key] = value
            if key == "stack":
                stack = [value]
                in_stack = True
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            in_stack = False
            code = line.split(": ", 1)[1].strip()
            if code == "1":
                started = time.monotonic()
            elif code in RESULTS:
                result = RESULTS[code]
                counts[result] += 1
                print(f"{result} {status.get('test', '?')} ({time.monotonic() - started:.1f} s)")
                if result == "FAIL":
                    lines = [s for s in stack if s.strip()]
                    causes = [s for s in lines[6:] if s.strip().startswith("Caused by")]
                    for text in lines[:6] + causes[-1:]:
                        print("    " + text.strip()[:240])
            status = {}
            stack = []
        elif in_stack:
            stack.append(line)
    process.wait()
    print(f"total: {counts['PASS']} passed, {counts['FAIL']} failed, {counts['SKIP']} skipped")
    if not any(counts.values()):
        print("no test ran:", *tail, sep="\n    ")
        return 1
    return 1 if counts["FAIL"] else 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--install", action="store_true")
    parser.add_argument("--enable-accessibility", action="store_true")
    parser.add_argument("--method", nargs="*", default=[])
    args = parser.parse_args()
    if args.install:
        install(args.serial)
    if args.enable_accessibility:
        enable_accessibility(args.serial)
    return run(args.serial, args.method, rebind=args.enable_accessibility)


if __name__ == "__main__":
    sys.exit(main())
