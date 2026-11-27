"""Device probe of docs/inrt-slim/ROADMAP.md P6.25: the host-only script modules in a packaged app (Rhino, Node.js, Bun).

A packaged app has no camera, gallery, terminal, yolo, installer or plugins.tools client since P6.25. Rhino scripts get the
placeholders of ScriptModulePlaceholders (P6.24); Node.js and Bun scripts reach the host bridge, which answers every call of
these modules with PACKAGED_APP_UNAVAILABLE (D65), and their facade maps the status queries to the placeholder values. The
outcome must not depend on whether the plugins of the modules are installed (run once without them and once with them).

The probe apps are made from the inrt template APK (`:app:assembleInrtRelease`) the way plugin-clients/plugin_clients_check.py
makes the P6.21 probe (the template's definition of `org.autojs.permission.PLUGIN` renamed, the project in `assets/project/`,
a throwaway key); one APK per project of this directory (rhino/, node/, bun/). Every case prints one logcat line
`P625 {"id", "kind", "detail"}` and the run ends with `P625 DONE`. The Node.js and Bun projects need the runtime plugin
installed before the probe app (the template uses the plugins' packaged runtime permissions).

Subcommands:
  build   --inrt-apk APK --work DIR                                 -> DIR/p625-<kind>.apk for rhino, node and bun
  run     -s SERIAL --work DIR --label LABEL [--kinds rhino,node,bun]  installs and runs each probe, writes
                                                                       DIR/LABEL-<kind>.json and -logcat.txt, prints a
                                                                       PASS / FAIL line per case; exits 1 on a FAIL
  plugins -s SERIAL APK... | --uninstall PACKAGE...                 installs (or uninstalls) plugin APKs
  clean   -s SERIAL                                                 uninstalls the probe app
  instrument -s SERIAL --apk APK --test-apk APK [--class NAME ...] [--runner R] [-e KEY=VALUE ...]
                                                                       installs the app debug APK and its androidTest APK and
                                                                       runs the host's device tests of the six modules
                                                                       (or the classes given); one PASS / FAIL / SKIP line
                                                                       per test, then a summary; exits 1 on a FAIL

zh-CN:

docs/inrt-slim/ROADMAP.md P6.25 的设备探针: 打包应用里的宿主专用脚本模块 (Rhino, Node.js, Bun). P6.25 起打包应用不含 camera,
gallery, terminal, yolo, installer 与 plugins.tools 的客户端. Rhino 脚本得到 ScriptModulePlaceholders 的占位 (P6.24); Node.js
与 Bun 脚本走到宿主桥, 宿主桥对这些模块的每个调用都以 PACKAGED_APP_UNAVAILABLE 应答 (D65), 门面把状态查询映射成占位的返回值.
结果不应取决于设备上是否装了这些模块的插件 (不装与装各跑一轮). 探针应用按 plugin-clients/plugin_clients_check.py 制作 P6.21 探针的
方式由 inrt 模板 APK 生成 (改名模板对 `org.autojs.permission.PLUGIN` 的定义, 工程放进 `assets/project/`, 一次性密钥签名), 本目录的
每个工程 (rhino/, node/, bun/) 一个 APK. 每个用例输出一行 logcat `P625 {"id", "kind", "detail"}`, 以 `P625 DONE` 结束.
Node.js 与 Bun 工程要求先装运行时插件再装探针应用 (模板使用插件的打包运行时权限). instrument 子命令安装 app debug 包与其
androidTest 包, 运行六个模块在宿主里已有的设备测试 (或 --class 指定的类), 每个测试一行 PASS / FAIL / SKIP, 最后一行是总结.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import time
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "plugin-clients"))
import plugin_clients_check as p621  # noqa: E402

PACKAGE = p621.PACKAGE
KINDS = ("rhino", "node", "bun")
KEY_PASS = "p625pass"
LINE = re.compile(r"P625 (\{.*\})\s*$")
CODE = re.compile(r"(^|_)PACKAGED_APP_UNAVAILABLE$")
MESSAGES = ("only available in AutoJs6", "只在 AutoJs6 中可用")

# The status queries keep answering (Rhino's placeholder values, the Node.js / Bun facade); every other case fails.
# zh-CN: 状态查询照常应答 (Rhino 占位的返回值, Node.js / Bun 的门面); 其余用例都失败.
VALUES = {
    "camera.isAvailable": False,
    "gallery.isAvailable": False,
    "gallery.isAvailableAsync": False,
    "terminal.isAvailable": False,
    "terminal.isAvailableAsync": False,
    "terminal.state": "unavailable",
    "installer.isAvailable": False,
    "installer.status": "status",
    "installer.authorizer.available": [],
    "plugins.tools.list": [],
    "plugins.tools.providers": [],
}


def has_message(text):
    return any(m in str(text) for m in MESSAGES)


def judge(case, item):
    """Returns (ok, reason). zh-CN: 返回 (是否通过, 原因)."""
    if item is None:
        return False, "no line"
    kind, detail = item.get("kind"), item.get("detail")
    if case in VALUES:
        if kind not in ("return", "resolve"):
            return False, "expected a value, got %s" % kind
        try:
            value = json.loads(detail)
        except (TypeError, ValueError):
            return False, "not JSON: %r" % detail
        expected = VALUES[case]
        if expected == "status":
            ok = isinstance(value, dict) and value.get("available") is False and has_message(value.get("reason"))
            return ok, "" if ok else "expected {available: false, reason}"
        return value == expected, "" if value == expected else "expected %s" % json.dumps(expected)
    if kind not in ("throw", "reject"):
        return False, "expected a failure, got %s" % kind
    detail = detail if isinstance(detail, dict) else {}
    code = detail.get("code") or ""
    message = detail.get("message") or ""
    if not (CODE.search(code) or message.startswith("PACKAGED_APP_UNAVAILABLE:")):
        return False, "no PACKAGED_APP_UNAVAILABLE code"
    if not has_message(message):
        return False, "no 'only available in AutoJs6' message"
    if "isClass" in detail and detail["isClass"] is not True:
        return False, "not an instance of the module's error class (%s)" % detail["isClass"]
    return True, ""


def cases_of(kind):
    source = (HERE / kind / {"rhino": "main.js", "node": "main.cjs", "bun": "main.bun.js"}[kind]).read_text(encoding="utf-8")
    return re.findall(r"^\s*\['([a-zA-Z.]+)',", source, re.M)


def build(args):
    work = Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    key = work / "p625.jks"
    if not key.exists():
        p621.run(p621.JAVA / "bin" / "keytool", "-genkeypair", "-keystore", key, "-storepass", KEY_PASS, "-keypass", KEY_PASS,
                 "-alias", "p625", "-keyalg", "RSA", "-keysize", "2048", "-validity", "3650", "-dname", "CN=inrt-slim p625")
    for kind in KINDS:
        project = HERE / kind
        raw = work / ("p625-%s-unsigned.apk" % kind)
        with zipfile.ZipFile(args.inrt_apk) as src, zipfile.ZipFile(raw, "w") as dst:
            for info in src.infolist():
                name = info.filename
                if name.startswith("assets/project/") or (name.startswith("META-INF/") and name.rsplit(".", 1)[-1] in ("SF", "RSA", "DSA", "EC", "MF")):
                    continue
                data = src.read(name)
                if name == "AndroidManifest.xml":
                    data = p621.patch_manifest(data)
                out = zipfile.ZipInfo(name, info.date_time)
                out.compress_type = info.compress_type
                out.external_attr = info.external_attr
                dst.writestr(out, data)
            for f in sorted(project.rglob("*")):
                if f.is_file():
                    dst.write(f, "assets/project/" + f.relative_to(project).as_posix(), compress_type=zipfile.ZIP_DEFLATED)
        aligned = work / ("p625-%s-aligned.apk" % kind)
        p621.run(p621.build_tool("zipalign"), "-p", "-f", "4", raw, aligned)
        probe = work / ("p625-%s.apk" % kind)
        p621.run(p621.build_tool("apksigner"), "sign", "--ks", key, "--ks-pass", "pass:" + KEY_PASS, "--key-pass", "pass:" + KEY_PASS,
                 "--out", probe, aligned)
        raw.unlink()
        aligned.unlink()
        print("built %s (%d bytes)" % (probe, probe.stat().st_size))


def lines_of(log):
    items = {}
    for row in log.splitlines():
        m = LINE.search(row)
        if not m:
            continue
        try:
            item = json.loads(m.group(1))
        except ValueError:
            continue
        items.setdefault(item.get("id"), item)
    return items


def run_kind(args, kind):
    work = Path(args.work)
    serial = args.serial
    apk = work / ("p625-%s.apk" % kind)
    p621.adb(serial, "uninstall", PACKAGE)
    out = p621.adb(serial, "install", "-r", "-g", str(apk))
    if "Success" not in out.stdout:
        raise SystemExit("install failed: %s" % (out.stdout + out.stderr).strip()[-400:])
    p621.adb(serial, "logcat", "-c")
    p621.launch(serial)
    deadline = time.monotonic() + args.timeout
    log = ""
    while time.monotonic() < deadline:
        time.sleep(3)
        log = p621.adb(serial, "logcat", "-d", "-v", "brief").stdout
        if "P625 DONE" in log or "P625 ABORT" in log:
            time.sleep(2)
            log = p621.adb(serial, "logcat", "-d", "-v", "brief").stdout
            break
    (work / ("%s-%s-logcat.txt" % (args.label, kind))).write_text(log, encoding="utf-8")
    items = lines_of(log)
    (work / ("%s-%s.json" % (args.label, kind))).write_text(json.dumps(items, ensure_ascii=False, indent=1), encoding="utf-8")
    p621.adb(serial, "shell", "am", "force-stop", PACKAGE)
    failed = 0
    for case in cases_of(kind):
        item = items.get(case)
        ok, reason = judge(case, item)
        failed += not ok
        detail = "" if item is None else p621.line(case, item)
        print("%-5s %-6s %s%s" % ("PASS" if ok else "FAIL", kind, detail or case, "" if ok else "  <- " + reason))
    for row in log.splitlines():
        if "P625 ABORT" in row:
            print("info %s aborted: %s" % (kind, row[-400:]))
            failed += 1
    done = "P625 DONE" in log
    if not done:
        failed += 1
    print("summary %s %s: %d cases, %d failed, done %s" % (args.label, kind, len(cases_of(kind)), failed, done))
    return failed


def run_probe(args):
    failed = 0
    for kind in args.kinds.split(","):
        failed += run_kind(args, kind)
    return 1 if failed else 0


# The host's device tests of the six modules (androidTestApp); the ones that need a plugin skip without it.
# zh-CN: 六个模块在宿主里已有的设备测试 (androidTestApp); 需要插件的用例在没装插件时跳过.
HOST_TESTS = [
    "org.autojs.autojs.core.plugin.camera." + n for n in (
        "CameraFrameCopyDeviceTest", "CameraFrameTransportInstrumentedTest", "CameraPluginSessionDeviceTest",
        "CameraRequestBundleDeviceTest")
] + ["org.autojs.autojs.core.plugin.gallery.GalleryScriptApiTest"] + [
    "org.autojs.autojs.core.plugin.installer." + n for n in (
        "InstallerHostEntryDeviceTest", "InstallerSessionHandleDeviceTest", "InstallerSourceDeviceTest")
] + ["org.autojs.autojs.runtime.api.modules.installer.InstallerScriptSmokeDeviceTest"] + [
    "org.autojs.autojs.runtime.api.modules.terminal." + n for n in (
        "TerminalReleaseMatrixDeviceTest", "TerminalSamplesDeviceTest", "TerminalSamplesMissingPluginDeviceTest",
        "TerminalScriptSmokeDeviceTest")
] + [
    "org.autojs.autojs.core.plugin.yolo." + n for n in (
        "YoloProviderR5ConformanceAndroidTest", "YoloRealProviderR2AndroidTest", "YoloRealProviderR5DescriptorAndroidTest",
        "YoloRealProviderR5ResourceAndroidTest", "YoloRealProviderR6RecoveryAndroidTest")
] + ["org.autojs.autojs.runtime.api.modules.yolo." + n for n in ("YoloRhinoR3AndroidTest", "YoloRhinoR4AndroidTest")] + [
    "org.autojs.autojs.core.plugin.tool." + n for n in (
        "PluginToolRegistryAndroidTest", "PluginToolsScriptApiTest", "ArchivePluginToolRoundTripTest",
        "ImageQuantPluginToolRoundTripTest", "OpenccPluginToolRoundTripTest", "YoloPluginToolRoundTripTest")
] + ["org.autojs.autojs.engine.NodeBridgePluginToolsBridgeAndroidTest"]
STATUS = {0: "PASS", -2: "FAIL", -1: "ERROR", -3: "SKIP", -4: "SKIP"}


def instrument(args):
    serial = args.serial
    for apk in (args.apk, args.test_apk):
        out = p621.adb(serial, "install", "-r", "-t", "-g", apk)
        if "Success" not in out.stdout:
            raise SystemExit("install failed: %s" % (out.stdout + out.stderr).strip()[-400:])
    extras = [x for pair in args.extra or () for x in ("-e", *pair.split("=", 1))]
    out = p621.adb(serial, "shell", "am", "instrument", "-w", "-r", *extras, "-e", "class", ",".join(args.classes or HOST_TESTS),
                   args.runner).stdout
    if args.log:
        Path(args.log).write_text(out, encoding="utf-8")
    results, current = [], {}
    for row in out.splitlines():
        m = re.match(r"INSTRUMENTATION_STATUS: (class|test|stack)=(.*)", row)
        if m:
            current[m.group(1)] = m.group(2)
            continue
        m = re.match(r"INSTRUMENTATION_STATUS_CODE: (-?\d+)", row)
        if m:
            code = int(m.group(1))
            if code != 1:
                name = "%s#%s" % (current.get("class", "?").rsplit(".", 1)[-1], current.get("test", "?"))
                results.append((name, STATUS.get(code, "CODE %d" % code), current.get("stack", "")))
            current = {}
    for name, status, stack in results:
        first = stack.strip().splitlines()[0][:200] if stack.strip() else ""
        print("%-5s %s%s" % (status, name, "  " + first if status in ("FAIL", "ERROR", "SKIP") and first else ""))
    counts = {s: sum(1 for r in results if r[1] == s) for s in ("PASS", "FAIL", "ERROR", "SKIP")}
    crashed = "INSTRUMENTATION_RESULT: shortMsg" in out or "Process crashed" in out
    classes = sorted({r[0].split("#")[0] for r in results})
    print("summary instrument: %d classes, %s%s" % (len(classes), ", ".join("%s %d" % (k.lower(), v) for k, v in counts.items()),
                                                     ", instrumentation crashed" if crashed else ""))
    if not results:
        print(out.strip()[-600:])
    return 1 if counts["FAIL"] or counts["ERROR"] or crashed or not results else 0


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("build")
    p.add_argument("--inrt-apk", required=True)
    p.add_argument("--work", required=True)
    p = sub.add_parser("run")
    p.add_argument("-s", "--serial", required=True)
    p.add_argument("--work", required=True)
    p.add_argument("--label", required=True)
    p.add_argument("--kinds", default=",".join(KINDS))
    p.add_argument("--timeout", type=int, default=600)
    p = sub.add_parser("plugins")
    p.add_argument("-s", "--serial", required=True)
    p.add_argument("--uninstall", action="store_true")
    p.add_argument("items", nargs="+")
    p = sub.add_parser("clean")
    p.add_argument("-s", "--serial", required=True)
    p = sub.add_parser("instrument")
    p.add_argument("-s", "--serial", required=True)
    p.add_argument("--apk", required=True)
    p.add_argument("--test-apk", required=True)
    p.add_argument("--runner", default="org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner")
    p.add_argument("--class", dest="classes", action="append")
    p.add_argument("-e", "--extra", action="append", metavar="KEY=VALUE", help="runner argument (repeatable)")
    p.add_argument("--log")
    args = ap.parse_args(argv)
    if args.cmd == "build":
        build(args)
    elif args.cmd == "run":
        return run_probe(args)
    elif args.cmd == "instrument":
        return instrument(args)
    elif args.cmd == "plugins":
        p621.plugins(args)
    else:
        print(p621.adb(args.serial, "uninstall", PACKAGE).stdout.strip())
    return 0


if __name__ == "__main__":
    sys.exit(main())
