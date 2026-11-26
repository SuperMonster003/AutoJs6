"""Device probe of docs/inrt-slim/ROADMAP.md P6.21: what the plugin clients without a packaged channel do in a packaged app.

The probe app is the inrt template APK (`:app:assembleInrtRelease`) turned into a packaged app the way the APK Builder
template plugin does it where it matters here: the template's definition of the signature permission
`org.autojs.permission.PLUGIN` is taken out (the plugin renames it in the string pool to `...PLUGIX`, so neither the
definition nor the use refers to the real permission any more), the project of `project/` goes to `assets/project/`, and
the APK is signed with a throwaway key. A packaged app therefore holds no PLUGIN permission and binds no plugin service
that requires it; the package name stays the template's (`org.autojs.autojs6.inrt`).

Subcommands:
  build   --inrt-apk APK --work DIR                       -> DIR/p621-probe.apk (key DIR/p621.jks, created once)
  run     -s SERIAL --work DIR --label LABEL [--apk APK]  installs the probe, runs it, writes DIR/LABEL.json, prints a line per case
  plugins -s SERIAL APK... | --uninstall PACKAGE...       installs (or uninstalls) plugin APKs
  compare --work DIR LABEL_A LABEL_B                      prints the cases side by side
  clean   -s SERIAL                                       uninstalls the probe app

`run` restarts the app when one case blocks the script thread for --stall seconds (the script records it as `blocked`).
Output is one line per case: kind (return / resolve / throw / reject / pending / blocked) and the key text; then one
`expect` line per case of CONSOLE_EXPECT (P6.23: the console of the packaged app shows the "only available in AutoJs6"
message of P6.10 for the engines only AutoJs6 has), and `run` exits with 1 when one of them fails.

zh-CN:

docs/inrt-slim/ROADMAP.md P6.21 的设备探针: 无打包通道的插件客户端在打包应用里的表现. 探针应用由 inrt 模板 APK 按 APK Builder
模板插件的相关处理改成打包应用: 去掉模板对签名权限 `org.autojs.permission.PLUGIN` 的定义 (在字符串池里改名为 `...PLUGIX`, 定义与
使用都不再指向真实权限), 把 `project/` 的工程放进 `assets/project/`, 用一次性密钥签名. 打包应用因此不持有 PLUGIN 权限, 绑定不了要求
该权限的插件服务; 包名保留模板的 `org.autojs.autojs6.inrt`. `run` 在某个用例阻塞脚本线程 --stall 秒时重启应用 (脚本记为 blocked).
输出每个用例一行: 结果类型与关键文案; 之后 CONSOLE_EXPECT 的每个用例一行 `expect` (P6.23: 只有 AutoJs6 才有的引擎, 打包应用的
控制台显示 P6.10 的 "只在 AutoJs6 中可用" 消息), 其中有失败时 `run` 以 1 退出.
"""
from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import time
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
PROJECT = HERE / "project"
PACKAGE = "org.autojs.autojs6.inrt"
RESULT = "p621-result.json"
PLUGIN = "org.autojs.permission.PLUGIN"
RENAMED = "org.autojs.permission.PLUGIX"
SDK = Path(r"E:/.android/sdk")
JAVA = Path(r"E:/.java/jdk-21.0.1")

# P6.23 (docs/inrt-slim/ROADMAP.md D53): the engines only AutoJs6 has are not in a packaged app, so these cases end with the
# "only available in AutoJs6" message of P6.10 in the console (logcat), in English or in Simplified Chinese by the language
# of the device. The errors are asynchronous (the engine is created on the script thread), so the cases themselves stay
# `pending`.
# zh-CN: P6.23 (D53): 只有 AutoJs6 才有的引擎不在打包应用中, 这些用例在控制台 (logcat) 以 P6.10 的 "只在 AutoJs6 中可用" 消息结束,
# 按设备语言为英文或简体中文. 错误是异步的 (引擎在脚本线程上创建), 用例本身仍记为 pending.
CONSOLE_EXPECT = {
    "lua.execScriptFile": ("Lua scripts: only available in AutoJs6, not in packaged applications.",
                           "Lua 脚本: 只在 AutoJs6 中可用, 打包应用不支持."),
    "quickjs.execScript": ("QuickJS scripts: only available in AutoJs6, not in packaged applications.",
                           "QuickJS 脚本: 只在 AutoJs6 中可用, 打包应用不支持."),
}


def build_tool(name):
    versions = sorted((SDK / "build-tools").iterdir(), key=lambda p: [int(x) if x.isdigit() else 0 for x in p.name.split(".")])
    for v in reversed(versions):
        for suffix in (".exe", ".bat", ""):
            if (v / (name + suffix)).exists():
                return str(v / (name + suffix))
    raise SystemExit("%s not found under %s" % (name, SDK / "build-tools"))


def run(*cmd, check=True):
    out = subprocess.run([str(c) for c in cmd], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if check and out.returncode != 0:
        raise SystemExit("%s failed (%d): %s" % (cmd[0], out.returncode, (out.stderr or out.stdout).strip()[-800:]))
    return out


def adb(serial, *args, check=False):
    return run("adb", "-s", serial, *args, check=check)


def patch_manifest(data):
    old = PLUGIN.encode("utf-16-le") + b"\x00\x00"
    new = RENAMED.encode("utf-16-le") + b"\x00\x00"
    count = data.count(old)
    if count == 0:
        old, new = PLUGIN.encode() + b"\x00", RENAMED.encode() + b"\x00"
        count = data.count(old)
    if count != 1:
        raise SystemExit("expected one pool string %s in the manifest, found %d" % (PLUGIN, count))
    return data.replace(old, new)


def build(args):
    work = Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    key = work / "p621.jks"
    if not key.exists():
        run(JAVA / "bin" / "keytool", "-genkeypair", "-keystore", key, "-storepass", "p621pass", "-keypass", "p621pass",
            "-alias", "p621", "-keyalg", "RSA", "-keysize", "2048", "-validity", "3650", "-dname", "CN=inrt-slim p621")
    raw = work / "p621-unsigned.apk"
    with zipfile.ZipFile(args.inrt_apk) as src, zipfile.ZipFile(raw, "w") as dst:
        for info in src.infolist():
            name = info.filename
            if name.startswith("assets/project/") or (name.startswith("META-INF/") and name.rsplit(".", 1)[-1] in ("SF", "RSA", "DSA", "EC", "MF")):
                continue
            data = src.read(name)
            if name == "AndroidManifest.xml":
                data = patch_manifest(data)
            out = zipfile.ZipInfo(name, info.date_time)
            out.compress_type = info.compress_type
            out.external_attr = info.external_attr
            dst.writestr(out, data)
        for f in sorted(PROJECT.rglob("*")):
            if f.is_file():
                dst.write(f, "assets/project/" + f.relative_to(PROJECT).as_posix(), compress_type=zipfile.ZIP_DEFLATED)
    aligned = work / "p621-aligned.apk"
    run(build_tool("zipalign"), "-p", "-f", "4", raw, aligned)
    probe = work / "p621-probe.apk"
    run(build_tool("apksigner"), "sign", "--ks", key, "--ks-pass", "pass:p621pass", "--key-pass", "pass:p621pass",
        "--out", probe, aligned)
    raw.unlink()
    aligned.unlink()
    print("built %s (%d bytes)" % (probe, probe.stat().st_size))


def receipt(serial):
    text = adb(serial, "shell", "cat", "/sdcard/Android/data/%s/files/%s" % (PACKAGE, RESULT)).stdout
    if text.startswith("{"):
        try:
            return json.loads(text)
        except ValueError:
            return None
    return None


def launch(serial):
    adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb(serial, "shell", "monkey", "-p", PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")


def line(case, item):
    detail = item.get("detail")
    if isinstance(detail, dict):
        parts = []
        for k in ("code", "name", "java", "message", "cause"):
            if detail.get(k) and detail.get(k) != "undefined":
                parts.append("%s=%s" % (k, detail[k]))
        detail = " | ".join(parts)
    return "%-34s %-8s %6s ms  %s" % (case, item.get("kind"), item.get("ms", "-"), str(detail).replace("\n", " ")[:260])


def run_probe(args):
    work = Path(args.work)
    apk = Path(args.apk) if args.apk else work / "p621-probe.apk"
    serial = args.serial
    adb(serial, "uninstall", PACKAGE)
    out = adb(serial, "install", "-r", "-g", str(apk))
    if "Success" not in out.stdout:
        raise SystemExit("install failed: %s" % (out.stdout + out.stderr).strip()[-400:])
    perm = adb(serial, "shell", "dumpsys", "package", PACKAGE).stdout
    holds = "%s: granted=true" % PLUGIN in perm
    print("info probe installed; holds %s: %s" % (PLUGIN, holds))
    adb(serial, "logcat", "-c")
    launch(serial)
    last, since, restarts = None, time.monotonic(), 0
    deadline = time.monotonic() + args.timeout
    result = None
    while time.monotonic() < deadline:
        time.sleep(2)
        result = receipt(serial) or result
        if result and result.get("done"):
            break
        key = (result or {}).get("current"), len((result or {}).get("items", {}))
        if key != last:
            last, since = key, time.monotonic()
            continue
        if time.monotonic() - since > args.stall:
            restarts += 1
            print("info stalled on %s for %d s, restarting (%d)" % (key[0], args.stall, restarts))
            adb(serial, "shell", "am", "force-stop", PACKAGE)
            time.sleep(1)
            launch(serial)
            last, since = None, time.monotonic()
    log = adb(serial, "logcat", "-d", "-v", "brief").stdout
    (work / ("%s-logcat.txt" % args.label)).write_text(log, encoding="utf-8")
    if not result:
        raise SystemExit("no receipt")
    result["restarts"] = restarts
    result["holdsPluginPermission"] = holds
    (work / ("%s.json" % args.label)).write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8")
    for case, item in result.get("items", {}).items():
        print(line(case, item))
    print("summary %s: %d cases, done %s, runs %s, restarts %d" % (args.label, len(result.get("items", {})), result.get("done"),
                                                                 result.get("runs"), restarts))
    failed = 0
    for case, texts in CONSOLE_EXPECT.items():
        found = any(t in log for t in texts)
        failed += not found
        print("expect %-27s console %s  %s" % (case, "PASS" if found else "FAIL", texts[0]))
    adb(serial, "shell", "am", "force-stop", PACKAGE)
    return 1 if failed else 0


def plugins(args):
    for item in args.items:
        if args.uninstall:
            out = adb(args.serial, "uninstall", item)
        else:
            out = adb(args.serial, "install", "-r", "-g", item)
        print("%s %s: %s" % ("uninstall" if args.uninstall else "install", Path(item).name, (out.stdout + out.stderr).strip()[-120:]))


def compare(args):
    work = Path(args.work)
    a = json.loads((work / ("%s.json" % args.a)).read_text(encoding="utf-8"))["items"]
    b = json.loads((work / ("%s.json" % args.b)).read_text(encoding="utf-8"))["items"]
    for case in list(dict.fromkeys(list(a) + list(b))):
        for label, items in ((args.a, a), (args.b, b)):
            if case in items:
                print("%-7s %s" % (label[:7], line(case, items[case])))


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
    p.add_argument("--apk")
    p.add_argument("--stall", type=int, default=45)
    p.add_argument("--timeout", type=int, default=1500)
    p = sub.add_parser("plugins")
    p.add_argument("-s", "--serial", required=True)
    p.add_argument("--uninstall", action="store_true")
    p.add_argument("items", nargs="+")
    p = sub.add_parser("compare")
    p.add_argument("--work", required=True)
    p.add_argument("a")
    p.add_argument("b")
    p = sub.add_parser("clean")
    p.add_argument("-s", "--serial", required=True)
    args = ap.parse_args(argv)
    if args.cmd == "build":
        build(args)
    elif args.cmd == "run":
        return run_probe(args)
    elif args.cmd == "plugins":
        plugins(args)
    elif args.cmd == "compare":
        compare(args)
    else:
        print(adb(args.serial, "uninstall", PACKAGE).stdout.strip())


if __name__ == "__main__":
    sys.exit(main())
