"""Device cases of the class file converters in the inrt debug APK (docs/inrt-slim/ROADMAP.md P2.2 / P2.3).

Since P2.3 the inrt flavor has no D8, the state of a packaged app that did not select "Runtime DEX compilation". This runs
ClassFileDexerDeviceTest (or the classes given with --class) from the inrt test APK: the `withoutD8...` cases meet the real
state there (a jar of classes*.dex loads as it is, a jar of class files and an AAR of class jars are refused with the hint,
generated classes go through legacy dx), the cases that need D8 are skipped. One line per test, then a summary. The header
line gives the number of R8 library classes the APK defines (0 since P2.3; the few desugaring helpers that D8 synthesizes
under com.android.tools.r8 into every app it builds are counted apart).

Build first (an isolated clone keeps the shared workspace free):
  gradlew :app:assembleInrtDebug :app:assembleInrtDebugAndroidTest

Usage:
  py -3.12 -I tools/inrt-slim/runtime-dex/inrt_runtime_dex_check.py -s SERIAL [-s SERIAL ...] [--root DIR] [--class NAME ...]

The inrt app (org.autojs.autojs6.inrt) and its test package are installed for the run. Whatever was installed under these
two names before is pulled into a temporary directory first and installed back afterwards (md5 compared); a package that
was not installed is uninstalled again. The host (org.autojs.autojs6) is not touched.

zh-CN: inrt debug APK 中类文件转换器的设备用例 (docs/inrt-slim/ROADMAP.md P2.2 / P2.3). P2.3 起 inrt 风味不带 D8, 即未勾选 "运行时 DEX 编译"
的打包应用的状态. 本脚本从 inrt 测试包运行 ClassFileDexerDeviceTest (或 --class 指定的类): `withoutD8...` 用例在那里面对真实状态
(含 classes*.dex 的 jar 直接加载, 含 class 文件的 jar 与含 class jar 的 AAR 以提示拒绝, 生成类走旧版 dx), 需要 D8 的用例跳过.
每个测试一行, 最后一行是总结, 表头一行给出 APK 定义的 R8 库类数 (P2.3 起为 0; D8 为每个应用合成在 com.android.tools.r8 下的少量脱糖辅助类另计). 运行前后备份并装回同名的原有包 (核对 md5), 原本没有的包卸载; 不动宿主.
"""
from __future__ import annotations

import argparse
import hashlib
import re
import struct
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
INRT = "org.autojs.autojs6.inrt"
INRT_TEST = INRT + ".test"
RUNNER = f"{INRT_TEST}/androidx.test.runner.AndroidJUnitRunner"
DEFAULT_CLASSES = ["org.autojs.autojs.rhino.ClassFileDexerDeviceTest"]
STATUS = {0: "PASS", -2: "FAIL", -1: "ERROR", -3: "SKIP", -4: "SKIP"}


def adb(serial, *args, check=True, timeout=900):
    done = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace",
                          timeout=timeout)
    if check and done.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args[:3])} failed: {(done.stderr or done.stdout).strip()[:300]}")
    return done.stdout


def apk_paths(serial, package):
    out = adb(serial, "shell", "pm", "path", package, check=False)
    return [line.split(":", 1)[1].strip() for line in out.splitlines() if line.startswith("package:")]


def md5(path):
    return hashlib.md5(Path(path).read_bytes()).hexdigest()[:8]


def remote_md5(serial, package):
    paths = apk_paths(serial, package)
    base = next((p for p in paths if p.endswith("base.apk")), None)
    if base is None:
        return None
    out = adb(serial, "shell", "md5sum", base, check=False).split()
    return out[0][:8] if out else "unknown"


def backup(serial, package, work):
    """Pulls the APKs of [package] into [work]; returns their local paths (empty when it is not installed)."""
    pulled = []
    for index, remote in enumerate(apk_paths(serial, package)):
        local = work / f"{package}-{index}.apk"
        adb(serial, "pull", remote, str(local))
        pulled.append(local)
    return pulled


def install(serial, apks):
    args = ["install-multiple" if len(apks) > 1 else "install", "-r", "-t", "-d", *map(str, apks)]
    out = adb(serial, *args, check=False)
    if "Success" not in out:
        raise RuntimeError(f"install {Path(apks[0]).name}: {out.strip()[-300:]}")


def defined_classes(dex):
    """The type descriptors of the classes [dex] defines (class_defs), not the ones it only refers to."""
    def u32(offset):
        return struct.unpack_from("<I", dex, offset)[0]

    def string(index):
        offset = u32(u32(0x3C) + 4 * index)
        while dex[offset] & 0x80:  # skip the uleb128 length
            offset += 1
        end = dex.index(b"\0", offset + 1)
        return dex[offset + 1:end].decode("utf-8", "replace")

    type_ids, class_defs = u32(0x44), u32(0x64)
    return [string(u32(type_ids + 4 * u32(class_defs + 32 * i))) for i in range(u32(0x60))]


# Classes D8 itself synthesizes into every app it desugars (VarHandle / MethodHandles.Lookup / record support, the lambda
# marker), under com.android.tools.r8 but not part of the R8 library.
D8_HELPERS = re.compile(r"Lcom/android/tools/r8/(DesugarVarHandle(\$\d+)?|DesugarMethodHandlesLookup|RecordTag|"
                        r"annotations/(LambdaMethod|SynthesizedClass|SynthesizedClassV2));")


def r8_class_count(apk):
    """(R8 library classes, D8 desugaring helpers) the classes*.dex of [apk] define under com.android.tools.r8
    (D8Compiler only refers to the library)."""
    library = helpers = 0
    with zipfile.ZipFile(apk) as archive:
        for name in archive.namelist():
            if not re.fullmatch(r"classes\d*\.dex", name):
                continue
            for descriptor in defined_classes(archive.read(name)):
                if descriptor.startswith("Lcom/android/tools/r8/"):
                    if D8_HELPERS.fullmatch(descriptor):
                        helpers += 1
                    else:
                        library += 1
    return library, helpers


def pick_apk(directory, serial):
    abi = adb(serial, "shell", "getprop", "ro.product.cpu.abi").strip()
    candidates = sorted(directory.glob(f"*-{abi}.apk")) or sorted(directory.glob("*-universal.apk")) or sorted(directory.glob("*.apk"))
    if not candidates:
        raise RuntimeError(f"no inrt APK for {abi} in {directory}")
    return candidates[0]


def instrument(serial, classes):
    out = adb(serial, "shell", "am", "instrument", "-w", "-r", "-e", "class", ",".join(classes), RUNNER, timeout=3600)
    results, current = [], {}
    for line in out.splitlines():
        if m := re.match(r"INSTRUMENTATION_STATUS: (class|test|stack)=(.*)", line):
            current[m.group(1)] = m.group(2)
        elif m := re.match(r"INSTRUMENTATION_STATUS_CODE: (-?\d+)", line):
            code = int(m.group(1))
            if code != 1:
                name = f"{current.get('class', '?').rsplit('.', 1)[-1]}#{current.get('test', '?')}"
                results.append((name, STATUS.get(code, f"CODE {code}"), current.get("stack", "")))
            current = {}
    crashed = "INSTRUMENTATION_RESULT: shortMsg" in out or "Process crashed" in out
    return results, crashed, out


def check_device(serial, root, classes):
    apk = pick_apk(root / "app/build/outputs/apk/inrt/debug", serial)
    test_apk = root / "app/build/outputs/apk/androidTest/inrt/debug/app-inrt-debug-androidTest.apk"
    if not test_apk.is_file():
        raise RuntimeError(f"no inrt test APK: {test_apk}")
    sdk = adb(serial, "shell", "getprop", "ro.build.version.sdk").strip()
    library, helpers = r8_class_count(apk)
    print(f"== {serial} (API {sdk}) {apk.name} md5 {md5(apk)}, R8 library classes in the APK: {library} "
          f"(+{helpers} D8 desugaring helpers); "
          f"host md5 {remote_md5(serial, 'org.autojs.autojs6') or 'not installed'}")
    failed = 0
    with tempfile.TemporaryDirectory() as temp:
        work = Path(temp)
        saved = {package: backup(serial, package, work) for package in (INRT, INRT_TEST)}
        before = {package: remote_md5(serial, package) for package in saved}
        print("backup: " + ", ".join(f"{p.rsplit('.', 1)[-1]} {before[p] or '-'}" for p in saved))
        try:
            for package in (INRT_TEST, INRT):
                if saved[package]:
                    adb(serial, "uninstall", package, check=False)
            install(serial, [apk])
            install(serial, [test_apk])
            results, crashed, raw = instrument(serial, classes)
            for name, status, trace in results:
                first = trace.strip().splitlines()[0][:200] if trace.strip() else ""
                print(f"{status:5} {name}" + (f"  {first}" if status in ("FAIL", "ERROR") else ""))
            counts = {s: sum(1 for _, st, _ in results if st == s) for s in ("PASS", "FAIL", "ERROR", "SKIP")}
            print(f"summary {serial}: " + ", ".join(f"{k.lower()} {v}" for k, v in counts.items())
                  + (", instrumentation crashed" if crashed else ""))
            if not results:
                print(raw.strip()[-600:])
            failed = counts["FAIL"] + counts["ERROR"] + (1 if crashed or not results else 0)
        finally:
            adb(serial, "shell", "am", "force-stop", INRT, check=False)
            for package in (INRT_TEST, INRT):
                adb(serial, "uninstall", package, check=False)
            restored = []
            for package, apks in saved.items():
                if apks:
                    install(serial, apks)
                after = remote_md5(serial, package)
                ok = after == before[package]
                failed += not ok
                restored.append(f"{package.rsplit('.', 1)[-1]} {after or '-'}{'' if ok else ' (differs!)'}")
            print("restored: " + ", ".join(restored))
    return failed


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", action="append", required=True)
    parser.add_argument("--root", type=Path, default=ROOT, help="the host checkout that holds the build outputs")
    parser.add_argument("--class", dest="classes", action="append", help="test class or Class#method")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    failed = sum(check_device(serial, args.root, args.classes or DEFAULT_CLASSES) for serial in args.serial)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
