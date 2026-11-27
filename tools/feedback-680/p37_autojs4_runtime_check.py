"""Device checks for the AutoJs4 Runtime 1.1.2 release (feedback-680 P37.1 / P37.4) on an emulator.

Usage: py -3 -I tools/feedback-680/p37_autojs4_runtime_check.py -s SERIAL COMMAND [options]

  overlay --host HOST.apk --old OLD.apk --new NEW.apk
      P37.1: installs the public 6.8.0 host and the old plugin (both uninstalled first), then installs the new plugin
      over the old one with adb (no system dialog): the update keeps firstInstallTime, versionCode goes old -> new,
      the signer is unchanged, the host's AutoJs4RuntimePluginUi.inspect is READY, and the host runs a script with
      Scripts.runWithAutoJs4 whose receipt (written by the script inside the plugin process) names the new version.
  run-a4 [--label L]
      only the last step of overlay (host already installed, plugin already installed).
  center --host HOST.apk --old OLD.apk --strings-root DIR --work DIR [--shots DIR] [--index-url URL]
      P37.4: Plugin Center of the public 6.8.0 host with the live official index. Old plugin installed: the row offers
      the new version and the row's "Update" button opens the release-notes dialog of the new version (the dialog is
      left with the back key; its "Update" and the system installer are not tapped). The host then downloads the same
      release asset the index points to (x86_64) and checks its sha256; that file is installed with adb. Installed new
      version: the row shows it without the update badge, with the new synopsis of the APK (en-US, zh-CN). Not
      installed (plugin uninstalled): the row shows the index's new synopsis (en-US, zh-CN); fr-FR is printed as an
      observation only. --strings-root is app/src/main/res of the plugin at the release tag.

Each step prints PASS / FAIL with its key numbers; no tokens, no full dumps. Packages are installed with adb only;
the in-app "Update" confirmation and system dialogs are never tapped (a SystemUI "not responding" box of a busy
emulator is closed with the CLOSE_SYSTEM_DIALOGS broadcast).

zh-CN: AutoJs4 Runtime 1.1.2 发布的设备检查 (feedback-680 P37.1 / P37.4). overlay: 先卸载再装公开的 6.8.0 宿主与旧版插件, 用 adb 覆盖安装
新版插件 (不出系统对话框), 核对首次安装时间不变, versionCode 旧 -> 新, 签名不变, 宿主 inspect 为 READY, 宿主经 Scripts.runWithAutoJs4 运行
脚本, 插件进程里写出的回执是新版本. center: 用线上官方索引核对 6.8.0 宿主的插件中心: 装着旧版时行内提供新版, 行的 "更新" 按钮打开新版的发布说明
对话框 (用返回键关闭, 不点对话框里的 "更新" 与系统安装器); 宿主下载索引指向的同一安装包并核对 sha256, 再用 adb 安装; 装上新版后行内显示新版与
APK 里的新简介 (英文, 简体中文); 卸载后显示索引里的新简介 (英文, 简体中文), 法语只作观察输出. 每项只输出通过 / 失败与关键数值, 不点按应用内的
更新确认与系统对话框.
"""
import argparse
import json
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path
import re
import shlex
import subprocess
import sys
import time

HOST = "org.autojs.autojs6"
PLUGIN = "io.github.supermonster003.autojs6.plugin.autojs4.runtime"
RUNNER = f"{HOST}/org.autojs.autojs.external.open.RunIntentActivity"
HOST_FILES = f"/sdcard/Android/data/{HOST}/files"
PLUGIN_FILES = f"/sdcard/Android/data/{PLUGIN}/files"
SHARED_DIR = "/sdcard/Download/p37"

HOST_SCRIPT = r'''
var out = new java.io.File(context.getExternalFilesDir(null), "p37-host-__LABEL__.json").getAbsolutePath();
var r = {label: "__LABEL__"};
try {
    var pkg = "__PLUGIN__";
    var pm = context.getPackageManager();
    r.pluginVersionName = String(pm.getPackageInfo(pkg, 0).versionName);
    r.hostVersionCode = Number(pm.getPackageInfo(context.getPackageName(), 0).versionCode);
    var store = Packages.org.autojs.autojs.core.plugin.center.PluginEnableStore.INSTANCE;
    r.enabledBefore = Boolean(store.isEnabled(context, pkg, true));
    if (!r.enabledBefore) store.setEnabled(context, pkg, true);
    var ui4 = Packages.org.autojs.autojs.ui.autojs4.AutoJs4RuntimePluginUi.INSTANCE;
    r.availability = String(ui4.inspect(context));
    // The plugin reads the script by path, so it lives in shared storage (pushed with adb), not in the host's own
    // external files directory. zh-CN: 插件按路径读取脚本, 所以脚本放在共享存储 (adb 推送), 不放宿主自己的外部文件目录.
    var a4 = new java.io.File("__A4_PATH__");
    r.a4Readable = Boolean(a4.canRead());
    if (r.availability === "READY") {
        var execution = Packages.org.autojs.autojs.model.script.Scripts.INSTANCE.runWithAutoJs4(context, a4);
        r.executionStarted = execution != null;
    }
} catch (e) {
    r.error = String(e);
}
r.complete = true;
files.write(out, JSON.stringify(r));
'''

A4_SCRIPT = r'''
var r = {label: "__LABEL__", engine: "autojs4"};
try {
    var pkg = context.getPackageName();
    r.packageName = String(pkg);
    var info = context.getPackageManager().getPackageInfo(pkg, 0);
    r.versionName = String(info.versionName);
    r.versionCode = Number(info.versionCode);
    r.processName = String(android.app.Application.getProcessName ? android.app.Application.getProcessName() : "");
    r.sum = [1, 2, 3].reduce(function (a, b) { return a + b; }, 0);
    console.log("p37 autojs4 receipt " + r.versionName);
} catch (e) {
    r.error = String(e);
}
r.complete = true;
files.write(new java.io.File(context.getExternalFilesDir(null), "p37-a4-__LABEL__.json").getAbsolutePath(), JSON.stringify(r));
'''

RESULTS = []


def report(name, ok, detail=""):
    RESULTS.append(ok)
    print(f"{'PASS' if ok else 'FAIL'}  {name}" + (f"  ({detail})" if detail else ""), flush=True)


def adb(serial, *command, check=False, timeout=600, input_text=None):
    result = subprocess.run(["adb", "-s", serial, *command], text=True, encoding="utf-8", errors="replace",
                            capture_output=True, timeout=timeout, input=input_text)
    output = (result.stdout + result.stderr).strip()
    if check and result.returncode:
        raise RuntimeError(f"adb {command[:2]} failed: {output[-400:]}")
    return output


def package_state(serial, package):
    dump = adb(serial, "shell", "dumpsys", "package", package)
    if f"Package [{package}]" not in dump:
        return None
    pick = lambda pattern: (re.search(pattern, dump) or [None, None])[1]
    return {
        "versionCode": int(pick(r"versionCode=(\d+)") or 0),
        "versionName": pick(r"versionName=(\S+)"),
        "firstInstallTime": pick(r"firstInstallTime=([^\r\n]+)"),
        "lastUpdateTime": pick(r"lastUpdateTime=([^\r\n]+)"),
    }


def signer(serial, package):
    path = adb(serial, "shell", "pm", "path", package).splitlines()[0].removeprefix("package:").strip()
    # The certificate digest the package manager recorded (apk signature scheme v2/v3 signer).
    dump = adb(serial, "shell", "dumpsys", "package", package)
    sig = re.search(r"signatures=PackageSignatures\{[^\[]*\[([0-9a-f, ]+)\]", dump)
    return path, sig.group(1) if sig else None


def run_a4(serial, label, timeout=120):
    for name in (f"{HOST_FILES}/p37-host-{label}.json",):
        adb(serial, "shell", "rm", "-f", name)
    adb(serial, "shell", "rm", "-f", f"{PLUGIN_FILES}/p37-a4-{label}.json")
    adb(serial, "logcat", "-c")
    adb(serial, "shell", "monkey", "-p", HOST, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(4)
    a4_path = f"{SHARED_DIR}/p37-a4-{label}.js"
    adb(serial, "shell", "mkdir", "-p", SHARED_DIR)
    adb(serial, "shell", f"cat > {a4_path}", input_text=A4_SCRIPT.replace("__LABEL__", label))
    # The host reads shared storage through "All files access" (appop, set with adb, no dialog).
    # zh-CN: 宿主经 "所有文件访问权限" (appop, 用 adb 设置, 不出对话框) 读取共享存储.
    adb(serial, "shell", "appops", "set", "--uid", HOST, "MANAGE_EXTERNAL_STORAGE", "allow")
    script = (HOST_SCRIPT.replace("__LABEL__", label).replace("__PLUGIN__", PLUGIN)
              .replace("__A4_PATH__", a4_path))
    adb(serial, "shell", shlex.join(["am", "start", "-n", RUNNER, "--es", "script", script]))
    host = a4r = None
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline and not (host and a4r):
        time.sleep(3)
        if not host:
            try:
                host = json.loads(adb(serial, "shell", "cat", f"{HOST_FILES}/p37-host-{label}.json"))
            except json.JSONDecodeError:
                host = None
            if host and host.get("availability") != "READY":
                break
        if host and not a4r:
            try:
                a4r = json.loads(adb(serial, "shell", "cat", f"{PLUGIN_FILES}/p37-a4-{label}.json"))
            except json.JSONDecodeError:
                a4r = None
    crashes = adb(serial, "logcat", "-d", "-s", "AndroidRuntime:E", "*:S")
    fatal = [line for line in crashes.splitlines() if "FATAL EXCEPTION" in line or "Process:" in line]
    return host, a4r, fatal


def grant_storage(serial):
    # AutoJs4 (targetSdk 28) refuses to run a script until it has the storage permission and opens its settings
    # page; grant it with adb as the scripted precondition (no system dialog is tapped).
    # zh-CN: AutoJs4 (targetSdk 28) 没有存储权限时拒绝运行并打开设置页; 这里用 adb 授予, 作为脚本化的前置条件, 不点按系统对话框.
    for name in ("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"):
        adb(serial, "shell", "pm", "grant", PLUGIN, f"android.permission.{name}")
    dump = adb(serial, "shell", "dumpsys", "package", PLUGIN)
    return "android.permission.WRITE_EXTERNAL_STORAGE: granted=true" in dump


def cmd_run_a4(args):
    report("plugin storage permission granted with adb", grant_storage(args.serial))
    adb(args.serial, "shell", "am", "force-stop", PLUGIN)
    host, a4r, fatal = run_a4(args.serial, args.label)
    host = host or {}
    report("host inspect = READY", host.get("availability") == "READY",
           f"availability={host.get('availability')}, enabledBefore={host.get('enabledBefore')}, error={host.get('error')}")
    report("host started the AutoJs4 execution", bool(host.get("executionStarted")), f"a4Readable={host.get('a4Readable')}")
    a4r = a4r or {}
    ok = a4r.get("packageName") == PLUGIN and a4r.get("sum") == 6 and not a4r.get("error")
    report("script ran inside the plugin", ok,
           f"versionName={a4r.get('versionName')}, versionCode={a4r.get('versionCode')}, process={a4r.get('processName')}")
    if args.expect_version:
        report("receipt names the expected version", a4r.get("versionName") == args.expect_version,
               f"expected {args.expect_version}")
    report("no fatal exception in logcat", not fatal, "; ".join(fatal)[:300])
    return a4r


def cmd_overlay(args):
    s = args.serial
    for package in (PLUGIN, HOST):
        adb(s, "uninstall", package)
    out = adb(s, "install", "-r", "-g", args.host)
    host = package_state(s, HOST)
    report("install public 6.8.0 host", "Success" in out and host is not None,
           f"versionCode={host and host['versionCode']}, versionName={host and host['versionName']}")
    out = adb(s, "install", args.old)
    old = package_state(s, PLUGIN)
    report("install old plugin", "Success" in out and old is not None,
           f"versionCode={old and old['versionCode']}, versionName={old and old['versionName']}")
    old_path, old_sig = signer(s, PLUGIN)
    time.sleep(1.5)
    out = adb(s, "install", "-r", args.new)
    new = package_state(s, PLUGIN)
    new_path, new_sig = signer(s, PLUGIN)
    report("adb install -r new over old", "Success" in out and new is not None, out.splitlines()[-1][:120])
    if old and new:
        report("versionCode increased", new["versionCode"] > old["versionCode"],
               f"{old['versionCode']} -> {new['versionCode']}, {old['versionName']} -> {new['versionName']}")
        report("update, not a reinstall (firstInstallTime kept)", new["firstInstallTime"] == old["firstInstallTime"]
               and new["lastUpdateTime"] != old["lastUpdateTime"], f"firstInstallTime={new['firstInstallTime']}")
        report("signer unchanged", bool(old_sig) and old_sig == new_sig, f"{(new_sig or '')[:12]}...")
    args.expect_version = new and new["versionName"]
    cmd_run_a4(args)


DOWNLOAD_SCRIPT = r"""
var out = new java.io.File(context.getExternalFilesDir(null), "p37-dl.json").getAbsolutePath();
var r = {};
try {
    var apk = new java.io.File(context.getExternalFilesDir(null), "p37-dl.apk");
    var conn = new java.net.URL("__URL__").openConnection();
    conn.setConnectTimeout(15000);
    conn.setReadTimeout(60000);
    r.code = Number(conn.getResponseCode());
    var input = conn.getInputStream();
    var md = java.security.MessageDigest.getInstance("SHA-256");
    var output = new java.io.FileOutputStream(apk);
    var buffer = java.lang.reflect.Array.newInstance(java.lang.Byte.TYPE, 65536);
    var total = 0, n;
    while ((n = input.read(buffer)) > 0) { md.update(buffer, 0, n); output.write(buffer, 0, n); total += n; }
    output.close();
    input.close();
    var hex = "";
    var digest = md.digest();
    for (var i = 0; i < digest.length; i++) hex += ("0" + (digest[i] & 0xff).toString(16)).slice(-2);
    r.size = total;
    r.sha256 = hex;
} catch (e) {
    r.error = String(e);
}
r.complete = true;
files.write(out, JSON.stringify(r));
"""

BACKSLASH = chr(92)


def android_string(root, values_dir, name):
    """A <string> of strings.xml with the Android escapes of quotes removed (what the device shows)."""
    text = (Path(root) / values_dir / "strings.xml").read_text(encoding="utf-8")
    for node in ET.fromstring(text).iter("string"):
        if node.get("name") == name:
            value = "".join(node.itertext()).strip()
            for ch in ("'", '"', "@", "?"):
                value = value.replace(BACKSLASH + ch, ch)
            return value
    return None


def dump_ui(serial, tries=6):
    for _ in range(tries):
        adb(serial, "shell", "rm", "-f", "/sdcard/Download/p37ui.xml")
        adb(serial, "shell", "uiautomator", "dump", "/sdcard/Download/p37ui.xml")
        raw = adb(serial, "shell", "cat", "/sdcard/Download/p37ui.xml")
        start = raw.find("<?xml")
        if start < 0:
            time.sleep(3)
            continue
        nodes = []
        for n in ET.fromstring(raw[start:raw.rfind(">") + 1]).iter("node"):
            nodes.append({"id": n.get("resource-id", "").split("/")[-1], "text": n.get("text", ""),
                          "bounds": n.get("bounds", "")})
        if any(n["id"] in ("aerr_wait", "aerr_close") for n in nodes):
            # SystemUI "not responding" on a busy emulator: close it, it is not a confirmation.
            # zh-CN: 繁忙模拟器上的 SystemUI 无响应框: 关掉, 它不是确认对话框.
            adb(serial, "shell", "am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS")
            time.sleep(3)
            continue
        return nodes
    return []


def by_id(nodes, rid):
    return next((n for n in nodes if n["id"] == rid), None)


def row_text(nodes, rid):
    node = by_id(nodes, rid)
    return node["text"] if node else None


def center_of(bounds):
    x1, y1, x2, y2 = map(int, re.findall("[0-9]+", bounds))
    return (x1 + x2) // 2, (y1 + y2) // 2


def open_center(serial, locale, wait_for, timeout=150):
    adb(serial, "shell", "am", "force-stop", HOST)
    adb(serial, "shell", "cmd", "locale", "set-app-locales", HOST, "--user", "0", "--locales", locale)
    adb(serial, "shell", "monkey", "-p", HOST, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(5)
    script = "Packages.org.autojs.autojs.ui.autojs4.AutoJs4RuntimePluginUi.INSTANCE.openPluginCenter(context);"
    adb(serial, "shell", shlex.join(["am", "start", "-n", RUNNER, "--es", "script", script]))
    deadline = time.monotonic() + timeout
    resend = time.monotonic() + 40
    nodes = []
    while time.monotonic() < deadline:
        time.sleep(4)
        nodes = dump_ui(serial)
        if row_text(nodes, "title") == "AutoJs4 Runtime" and wait_for(nodes):
            return nodes
        if row_text(nodes, "title") is None and time.monotonic() > resend:
            # The locale switch can recreate the launcher activity before the script runs: send it again.
            # zh-CN: 切换语言可能在脚本运行前重建启动器活动: 再发一次.
            adb(serial, "shell", shlex.join(["am", "start", "-n", RUNNER, "--es", "script", script]))
            resend = time.monotonic() + 40
    return nodes


def shot(serial, shots, name):
    if not shots:
        return
    Path(shots).mkdir(parents=True, exist_ok=True)
    data = subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout
    (Path(shots) / name).write_bytes(data)


def cmd_center(args):
    s = args.serial
    index = json.loads(urllib.request.urlopen(args.index_url, timeout=60).read().decode("utf-8"))
    item = next(i for i in index["items"] if i["packageName"] == PLUGIN)
    release = item["releases"][0]
    new_label = f"{release['versionName']} ({release['versionCode']})"
    asset = next(a for a in release["assets"] if "-x86_64-" in a["name"])
    report("live index lists the new release", True,
           f"{new_label} {release['versionDate']}, {len(release['assets'])} assets")

    for package in (PLUGIN, HOST):
        adb(s, "uninstall", package)
    out_host = adb(s, "install", "-r", "-g", args.host)
    out_old = adb(s, "install", args.old)
    old = package_state(s, PLUGIN)
    report("6.8.0 host and old plugin installed", "Success" in out_host and "Success" in out_old and old is not None,
           f"old={old and old['versionName']} ({old and old['versionCode']})")
    old_label = f"{old['versionName']} ({old['versionCode']})"

    # 1. Old plugin installed: the row offers the new version. zh-CN: 装着旧版: 行内提供新版.
    nodes = open_center(s, "en-US", lambda n: by_id(n, "version_info_for_update") is not None)
    report("row offers the update (en-US)", (row_text(nodes, "version_info") or "").startswith(old_label)
           and (row_text(nodes, "version_info_for_update") or "").startswith(new_label)
           and by_id(nodes, "updatable_badge") is not None,
           f"installed '{row_text(nodes, 'version_info')}', offered '{row_text(nodes, 'version_info_for_update')}'")
    button = by_id(nodes, "btn_update")
    dialog_ok = False
    if button:
        adb(s, "shell", "input", "tap", *map(str, center_of(button["bounds"])))
        deadline = time.monotonic() + 60
        while time.monotonic() < deadline and not dialog_ok:
            time.sleep(3)
            dialog = dump_ui(s)
            title, content = by_id(dialog, "md_title"), by_id(dialog, "md_content")
            dialog_ok = bool(title and title["text"].startswith(new_label) and content
                             and f"AutoJs4 Runtime {release['versionName']}" in content["text"]
                             and by_id(dialog, "md_buttonDefaultPositive") is not None)
        shot(s, args.shots, "center-en-update-dialog.png")
        # Leave the dialog with the back key; its "Update" is not tapped. zh-CN: 用返回键关闭, 不点 "更新".
        adb(s, "shell", "input", "keyevent", "KEYCODE_BACK")
    report("row's Update button opens the release notes of the new version (left with back)", dialog_ok)

    # 2. The host downloads the asset the index points to. zh-CN: 宿主下载索引指向的安装包.
    adb(s, "shell", "rm", "-f", f"{HOST_FILES}/p37-dl.json", f"{HOST_FILES}/p37-dl.apk")
    adb(s, "shell", shlex.join(["am", "start", "-n", RUNNER, "--es", "script",
                                DOWNLOAD_SCRIPT.replace("__URL__", asset["browser_download_url"])]))
    dl = {}
    deadline = time.monotonic() + 300
    while time.monotonic() < deadline and not dl.get("complete"):
        time.sleep(5)
        try:
            dl = json.loads(adb(s, "shell", "cat", f"{HOST_FILES}/p37-dl.json"))
        except json.JSONDecodeError:
            dl = {}
    report("host downloads the indexed asset, sha256 matches the index",
           dl.get("sha256") == asset["sha256"] and dl.get("size") == asset["size"],
           f"{asset['name']}, HTTP {dl.get('code')}, {dl.get('size')} bytes, error={dl.get('error')}")
    local = Path(args.work) / "p37-dl.apk"
    local.parent.mkdir(parents=True, exist_ok=True)
    adb(s, "pull", f"{HOST_FILES}/p37-dl.apk", str(local))
    out = adb(s, "install", "-r", str(local))
    new = package_state(s, PLUGIN)
    report("downloaded asset installed over the old plugin with adb", "Success" in out and bool(new)
           and new["versionCode"] == release["versionCode"] and new["firstInstallTime"] == old["firstInstallTime"],
           f"{old_label} -> {new and new['versionName']} ({new and new['versionCode']})")
    adb(s, "shell", "rm", "-f", f"{HOST_FILES}/p37-dl.apk", f"{HOST_FILES}/p37-dl.json")
    local.unlink(missing_ok=True)

    # 3. New version installed: row and synopsis from the APK. zh-CN: 装着新版: 行与 APK 里的简介.
    for locale, values_dir, name in (("en-US", "values-en", "center-en-installed.png"),
                                     ("zh-CN", "values-zh", "center-zh-installed.png")):
        expected = android_string(args.strings_root, values_dir, "plugin_description")
        nodes = open_center(s, locale, lambda n: by_id(n, "description") is not None)
        report(f"installed {new_label} shown without update ({locale})",
               (row_text(nodes, "version_info") or "").startswith(new_label)
               and by_id(nodes, "version_info_for_update") is None and by_id(nodes, "updatable_badge") is None,
               f"'{row_text(nodes, 'version_info')}'")
        report(f"installed row shows the new synopsis ({locale})", row_text(nodes, "description") == expected,
               (row_text(nodes, "description") or "")[:48])
        shot(s, args.shots, name)

    # 4. Not installed: synopsis from the index. zh-CN: 未安装: 索引里的简介.
    adb(s, "uninstall", PLUGIN)
    for locale, key in (("en-US", "values-en"), ("zh-CN", "values-zh")):
        expected = item["localizedDescriptions"][key]
        nodes = open_center(s, locale, lambda n: by_id(n, "description") is not None)
        report(f"not installed: index synopsis and version ({locale})", row_text(nodes, "description") == expected
               and new_label in " ".join(n["text"] for n in nodes), (row_text(nodes, "description") or "")[:48])
        if locale == "zh-CN":
            shot(s, args.shots, "center-zh-not-installed.png")
    nodes = open_center(s, "fr-FR", lambda n: by_id(n, "description") is not None)
    text = row_text(nodes, "description") or ""
    # Observation for Q215: the index keeps the Android escape of "d'anciens" (2026-11-28: shown with the backslash).
    # zh-CN: Q215 的观察: 索引保留了 "d'anciens" 的 Android 转义 (2026-11-28: 显示出反斜杠).
    print(f"INFO  fr-FR not installed: backslash in synopsis = {BACKSLASH in text} ({text[:40]})", flush=True)
    shot(s, args.shots, "center-fr-not-installed.png")
    adb(s, "shell", "cmd", "locale", "set-app-locales", HOST, "--user", "0", "--locales", "en-US")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    sub = parser.add_subparsers(dest="command", required=True)
    p = sub.add_parser("overlay")
    p.add_argument("--host", required=True)
    p.add_argument("--old", required=True)
    p.add_argument("--new", required=True)
    p.add_argument("--label", default="overlay")
    p = sub.add_parser("center")
    p.add_argument("--host", required=True)
    p.add_argument("--old", required=True)
    p.add_argument("--index-url", default="https://raw.githubusercontent.com/SuperMonster003/"
                   "AutoJs6-Official-Plugins-Index/main/plugins.official.generated.json")
    p.add_argument("--strings-root", required=True)
    p.add_argument("--work", required=True)
    p.add_argument("--shots", default=None)
    p = sub.add_parser("run-a4")
    p.add_argument("--label", default="run")
    p.add_argument("--expect-version", default=None)
    args = parser.parse_args()
    if not args.serial.startswith("emulator-"):
        sys.exit("only for emulators (packages are uninstalled first)")
    {"overlay": cmd_overlay, "run-a4": cmd_run_a4, "center": cmd_center}[args.command](args)
    passed = sum(RESULTS)
    print(f"{passed} / {len(RESULTS)} passed", flush=True)
    sys.exit(0 if passed == len(RESULTS) else 1)


if __name__ == "__main__":
    main()
