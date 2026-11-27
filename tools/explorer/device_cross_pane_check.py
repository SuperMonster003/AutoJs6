"""Device check of "Copy to other pane" and "Move to other pane" (docs/multi-column/ROADMAP.md P6.1 - P6.2, D4, T13).

    py -3.12 -I tools/explorer/device_cross_pane_check.py SERIAL [--size phone|tablet|keep] [--class NAME ...]
        [--install-apk PATH --install-test-apk PATH] [--package org.autojs.autojs6]

Runs the device tests of the cross-pane actions with the preconditions they need and puts everything back:
  1. all files access for the host (`appops set <package> MANAGE_EXTERNAL_STORAGE allow`): the fixture of the tests lies
     in shared storage, where the version history applies; the mode found before is restored at the end (revoking it
     ends the host process, which is why the tests do not do it themselves);
  2. --size: the display as a phone (418 x 975dp: 1096 x 2560 at 420dpi) or a tablet (847 x 1356dp: 1800 x 2880 at
     340dpi, which holds three panes); `keep` leaves it as it is. The size and density found before are restored;
  3. each test class (default: ExplorerCrossPaneTransferDeviceTest, the transfers (P6.1), and
     ExplorerCrossPaneActionsDeviceTest, the toolbar and the menus (P6.2), whose three-pane case runs at the tablet size
     only; --class repeats, a simple name means org.autojs.autojs.ui.explorer.NAME) through `am instrument -w -r`, printing PASS with
     the number of tests, or FAIL with the failed tests and the head of the first stack;
  4. the fixture directory /storage/emulated/0/mc-cross-test is removed (a crashed test skips its own cleanup).

Builds are not made here (`./gradlew :app:assembleAppDebug :app:assembleAppDebugAndroidTest` through the build gate);
--install-apk / --install-test-apk install them first (`install -r -d -g`). Prints PASS / FAIL and key values only.
Exit code 0 when every class passes.

zh-CN: "复制到另一栏" 与 "移动到另一栏" 的设备检查 (docs/multi-column/ROADMAP.md P6.1 - P6.2, D4, T13). 为跨栏动作的设备测试准备前置条件,
逐类运行并在结束时全部还原: 宿主的所有文件访问权限 (测试夹具位于共享存储, 版本历史只作用于此; 结束时恢复原来的模式, 撤销会结束宿主进程,
所以测试自身不做), 屏幕尺寸 (手机 / 平板 / 保持), 各测试类的通过 / 失败 (默认为传输 (P6.1) 与工具栏及菜单入口 (P6.2) 两类, 后者的三栏用例
只在平板尺寸下运行), 以及删除夹具目录. 不在此构建.
"""

import argparse
import re
import subprocess
import sys

TEST_PACKAGE = "org.autojs.autojs.ui.explorer"
DEFAULT_CLASSES = ["ExplorerCrossPaneTransferDeviceTest", "ExplorerCrossPaneActionsDeviceTest"]
SIZES = {"phone": ("1096x2560", "420"), "tablet": ("1800x2880", "340")}
FIXTURE = "/storage/emulated/0/mc-cross-test"


def adb(serial, *args, check=True, timeout=1800):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    if check and result.returncode != 0:
        raise SystemExit(f"adb {' '.join(args)} failed: {(result.stderr or result.stdout).strip()[-300:]}")
    return result.stdout


def shell(serial, command, check=True):
    return adb(serial, "shell", command, check=check)


def appops_mode(serial, package):
    """The mode of MANAGE_EXTERNAL_STORAGE: allow, deny, ignore or default. zh-CN: 所有文件访问权限的模式."""
    match = re.search(r"MANAGE_EXTERNAL_STORAGE: (\w+)", shell(serial, f"appops get {package} MANAGE_EXTERNAL_STORAGE", check=False))
    return match.group(1) if match else "default"


def display(serial):
    """(physical size, override size or None, physical density, override density or None). zh-CN: 屏幕尺寸与密度."""
    size = shell(serial, "wm size")
    density = shell(serial, "wm density")
    def pick(text, label):
        match = re.search(label + r": (\S+)", text)
        return match.group(1) if match else None
    return pick(size, "Physical size"), pick(size, "Override size"), pick(density, "Physical density"), pick(density, "Override density")


def outcomes(out):
    """({test: PASS / FAIL / ...}, {test: first line of its stack}) from `am instrument -r` (status code 1 only marks a
    start). zh-CN: 各用例结果, 以及失败用例堆栈的第一行."""
    results, stacks, test = {}, {}, None
    for line in out.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: test="):
            test = line.split("=", 1)[1].strip()
        elif line.startswith("INSTRUMENTATION_STATUS: stack=") and test:
            stacks[test] = line.split("=", 1)[1].strip()
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: ") and test:
            code = int(line.split(": ", 1)[1])
            if code != 1:
                results[test] = {0: "PASS", -1: "ERROR", -2: "FAIL", -3: "IGNORED", -4: "SKIPPED"}.get(code, str(code))
    return results, stacks


def run_class(serial, package, cls):
    runner = f"{package}.test/androidx.test.runner.AndroidJUnitRunner"
    name = cls.rsplit(".", 1)[-1]
    out = adb(serial, "shell", "am", "instrument", "-w", "-r", "-e", "class", cls, runner, check=False)
    results, stacks = outcomes(out)
    skipped = [test for test, result in results.items() if result in ("SKIPPED", "IGNORED")]
    ok = re.search(r"OK \((\d+) tests?\)", out)
    if ok:
        print(f"{name}: PASS {ok.group(1)} tests" + (f" (skipped: {','.join(skipped)})" if skipped else ""))
        return True
    failed = [test for test, result in results.items() if result not in ("PASS", "SKIPPED", "IGNORED")]
    passed = sum(1 for result in results.values() if result == "PASS")
    print(f"{name}: FAIL passed={passed} failed={len(failed)} processCrashed={'Process crashed' in out}"
          + ("" if failed else f" {out.strip()[-400:]}"))
    for test in failed:
        print(f"  {test}: {stacks.get(test, '-')[:400]}")
    return False


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--size", choices=["phone", "tablet", "keep"], default="keep")
    parser.add_argument("--class", dest="classes", action="append")
    parser.add_argument("--install-apk")
    parser.add_argument("--install-test-apk")
    args = parser.parse_args()
    serial, package = args.serial, args.package
    classes = [c if "." in c else f"{TEST_PACKAGE}.{c}" for c in (args.classes or DEFAULT_CLASSES)]

    for apk in (args.install_apk, args.install_test_apk):
        if apk:
            adb(serial, "install", "-r", "-d", "-g", apk)
            print(f"installed: {apk.replace(chr(92), '/').rsplit('/', 1)[-1]}")

    mode = appops_mode(serial, package)
    physical_size, override_size, physical_density, override_density = display(serial)
    print(f"setup: all files access {mode} -> allow; display {override_size or physical_size} @ {override_density or physical_density}"
          + (f" -> {SIZES[args.size][0]} @ {SIZES[args.size][1]} ({args.size})" if args.size in SIZES else ""))
    passed = True
    try:
        shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE allow")
        if args.size in SIZES:
            size, density = SIZES[args.size]
            shell(serial, f"wm size {size}")
            shell(serial, f"wm density {density}")
        for cls in classes:
            passed = run_class(serial, package, cls) and passed
    finally:
        shell(serial, f"rm -rf {FIXTURE}", check=False)
        if args.size in SIZES:
            shell(serial, f"wm size {override_size or 'reset'}", check=False)
            shell(serial, f"wm density {override_density or 'reset'}", check=False)
        if mode != "allow":
            shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE {mode}", check=False)
        restored = (appops_mode(serial, package), display(serial))
        print(f"restored: all files access {restored[0]}, display {restored[1][1] or restored[1][0]} @ {restored[1][3] or restored[1][2]}, "
              f"fixture removed: {'PASS' if not shell(serial, f'ls {FIXTURE} 2>/dev/null', check=False).strip() else 'FAIL'}")
    print(f"overall: {'PASS' if passed else 'FAIL'}")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
