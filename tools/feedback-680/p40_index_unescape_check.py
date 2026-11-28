"""Device checks for the official index text fix (feedback-680 P40.3): the public 6.8.0 host on an emulator.

Usage: py -3 -I tools/feedback-680/p40_index_unescape_check.py -s SERIAL --host HOST.apk [--expect FILE]
       [--index-url URL] [--shots DIR]

  1. Live index (PC side): equal to --expect (the generated file pushed in P40.2) when given, and no backslash in any
     description or instruction of items / deferredItems.
  2. Fresh install of the 6.8.0 host, so it has no index cache; the plugins checked here are not installed.
  3. fr-FR: the Plugin Center rows of AutoJs4 Runtime and 3-Color Picker (not installed) show the French synopsis of
     the index: no backslash, the apostrophe is there.
  4. zh-CN / en-US: Bun Runtime (not installed). The host's own index cache, written by the Plugin Center in that
     locale, holds the instruction with "bun" in double quotes and no backslash; the host's instruction page opened
     with that value shows it the same way. 6.8.0 offers the instruction page only from the settings page of an
     installed plugin (the row's settings button is disabled otherwise), and for an installed official plugin the page
     reads the APK's own raw resource, so the page is opened directly with the host's cached value.

Each step prints PASS / FAIL with its key numbers. Packages are installed and removed with adb only; no confirmation
or system dialog is tapped (a SystemUI "not responding" box of a busy emulator is closed with the CLOSE_SYSTEM_DIALOGS
broadcast). The index is fetched by the host itself when the Plugin Center opens (raw.githubusercontent.com, whose
CDN keeps a file for up to 5 minutes); the fresh install guarantees there is no older local cache.

zh-CN: 官方索引文字修正 (feedback-680 P40.3) 的设备检查, 公开的 6.8.0 宿主 + 模拟器. 1 线上索引 (电脑端): 给了 --expect 时与 P40.2 推送的
生成文件相同, items / deferredItems 的简介与说明里没有反斜杠. 2 重新安装 6.8.0 宿主 (没有索引缓存), 被检查的插件都未安装. 3 fr-FR: AutoJs4 Runtime
与 3-Color Picker (未安装) 的插件中心行显示索引里的法语简介, 没有反斜杠, 单引号在. 4 zh-CN / en-US: Bun Runtime (未安装): 插件中心在该语言下写入的
宿主索引缓存里, 使用说明的 bun 两侧是双引号, 没有反斜杠; 用这个值打开宿主的使用说明页, 显示相同. 6.8.0 只在已安装插件的设置页提供使用说明页 (未安装时
行的设置按钮不可用), 已安装的官方插件读的是 APK 自己的 raw 资源, 所以这里用宿主缓存的值直接打开该页. 每项只输出通过 / 失败与关键数值; 只用 adb 安装与卸载,
不点按确认框与系统对话框. 索引由宿主在打开插件中心时自己获取 (raw.githubusercontent.com, CDN 最多缓存 5 分钟); 重新安装保证没有旧的本地缓存.
"""
import argparse
import json
import re
import shlex
import subprocess
import sys
import time
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

HOST = "org.autojs.autojs6"
RUNNER = f"{HOST}/org.autojs.autojs.external.open.RunIntentActivity"
HOST_FILES = f"/sdcard/Android/data/{HOST}/files"
AUTOJS4 = "io.github.supermonster003.autojs6.plugin.autojs4.runtime"
COLOR_PICKER = "io.github.supermonster003.autojs6.plugin.three.color.picker"
BUN = "io.github.supermonster003.autojs6.plugin.bun.runtime"
CENTER = "org.autojs.autojs.core.plugin.center"
BACKSLASH = chr(92)
BIDI_CONTROLS = dict.fromkeys(map(ord, chr(0x2066) + chr(0x2067) + chr(0x2068) + chr(0x2069)))
UI_DUMP = "/sdcard/Download/p40ui.xml"

OPEN_CENTER_SCRIPT = (f"Packages.{CENTER}.PluginCenterActivity.Companion.launch(context, "
                      f"Packages.{CENTER}.PluginIndexSource.OFFICIAL, \"__PKG__\");")

# Reads the host's own index cache and opens the host's instruction page with the cached instruction.
# zh-CN: 读宿主自己的索引缓存, 并用缓存里的使用说明打开宿主的使用说明页.
CACHE_SCRIPT = r'''
var out = new java.io.File(context.getExternalFilesDir(null), "p40-cache-__LABEL__.json").getAbsolutePath();
var r = {label: "__LABEL__"};
try {
    var f = new java.io.File(context.getFilesDir(), "plugin_center/autojs6_plugin_index_v11.json");
    r.exists = Boolean(f.exists());
    if (r.exists) {
        r.ageMs = Number(java.lang.System.currentTimeMillis() - f.lastModified());
        var data = JSON.parse(String(files.read(f.getAbsolutePath())));
        var items = data.items || [];
        r.items = items.length;
        for (var i = 0; i < items.length; i++) {
            if (items[i].packageName === "__PKG__") {
                r.title = items[i].title || null;
                r.instruction = items[i].instructionHardCoded || null;
                r.description = items[i].description || null;
            }
        }
        if (r.instruction && __OPEN__) {
            Packages.org.autojs.autojs.core.plugin.center.PluginInstructionActivity.Companion.launch(context, "__PKG__",
                String(r.title), Packages.org.autojs.autojs.core.plugin.center.PluginIndexSource.OFFICIAL,
                String(r.instruction), null);
            r.opened = true;
        }
    }
} catch (e) {
    r.error = String(e);
}
r.complete = true;
files.write(out, JSON.stringify(r));
'''

RESULTS = []


def report(name, ok, detail=""):
    RESULTS.append(bool(ok))
    print(f"{'PASS' if ok else 'FAIL'}  {name}" + (f"  ({detail})" if detail else ""), flush=True)


def adb(serial, *command, timeout=600, input_text=None):
    result = subprocess.run(["adb", "-s", serial, *command], text=True, encoding="utf-8", errors="replace",
                            capture_output=True, timeout=timeout, input=input_text)
    return (result.stdout + result.stderr).strip()


def run_script(serial, script):
    adb(serial, "shell", shlex.join(["am", "start", "-n", RUNNER, "--es", "script", script]))


def dump_ui(serial, tries=6):
    for _ in range(tries):
        adb(serial, "shell", "rm", "-f", UI_DUMP)
        adb(serial, "shell", "uiautomator", "dump", UI_DUMP)
        raw = adb(serial, "shell", "cat", UI_DUMP)
        start = raw.find("<?xml")
        if start < 0:
            time.sleep(3)
            continue
        nodes = [{"id": n.get("resource-id", "").split("/")[-1], "text": n.get("text", ""),
                  "desc": n.get("content-desc", "")}
                 for n in ET.fromstring(raw[start:raw.rfind(">") + 1]).iter("node")]
        if any(n["id"] in ("aerr_wait", "aerr_close") for n in nodes):
            # SystemUI "not responding" on a busy emulator: close it, it is not a confirmation.
            # zh-CN: 繁忙模拟器上的 SystemUI 无响应框: 关掉, 它不是确认对话框.
            adb(serial, "shell", "am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS")
            time.sleep(3)
            continue
        return nodes
    return []


def text_of(nodes, rid):
    node = next((n for n in nodes if n["id"] == rid), None)
    return node["text"] if node else None


def plain(text):
    return (text or "").translate(BIDI_CONTROLS)


def start_host(serial, locale):
    adb(serial, "shell", "am", "force-stop", HOST)
    adb(serial, "shell", "cmd", "locale", "set-app-locales", HOST, "--user", "0", "--locales", locale)
    adb(serial, "shell", "monkey", "-p", HOST, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(5)


def open_center(serial, locale, package, title, expected=None, timeout=150):
    """Opens the Plugin Center filtered to the package; returns the UI nodes once its row shows a description (the
    expected one when given, so a row first drawn from an older state can refresh)."""
    start_host(serial, locale)
    script = OPEN_CENTER_SCRIPT.replace("__PKG__", package)
    run_script(serial, script)
    deadline = time.monotonic() + timeout
    resend = time.monotonic() + 40
    nodes = []
    while time.monotonic() < deadline:
        time.sleep(4)
        nodes = dump_ui(serial)
        description = text_of(nodes, "description")
        if plain(text_of(nodes, "title")) == title and description and expected in (None, description):
            return nodes
        if text_of(nodes, "title") is None and time.monotonic() > resend:
            # The locale switch can recreate the launcher activity before the script runs: send it again.
            # zh-CN: 切换语言可能在脚本运行前重建启动器活动: 再发一次.
            run_script(serial, script)
            resend = time.monotonic() + 40
    return nodes


def read_cache(serial, label, package, open_page):
    name = f"{HOST_FILES}/p40-cache-{label}.json"
    adb(serial, "shell", "rm", "-f", name)
    run_script(serial, CACHE_SCRIPT.replace("__LABEL__", label).replace("__PKG__", package)
               .replace("__OPEN__", "true" if open_page else "false"))
    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        time.sleep(3)
        try:
            data = json.loads(adb(serial, "shell", "cat", name))
        except json.JSONDecodeError:
            continue
        if data.get("complete"):
            adb(serial, "shell", "rm", "-f", name)
            return data
    return {}


def shot(serial, shots, name):
    if not shots:
        return
    Path(shots).mkdir(parents=True, exist_ok=True)
    data = subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout
    (Path(shots) / name).write_bytes(data)


def escaped_fields(index):
    found = []
    for key in ("items", "deferredItems"):
        for item in index.get(key, []):
            values = {"description": item.get("description"), "instructionHardCoded": item.get("instructionHardCoded")}
            for field in ("localizedDescriptions", "localizedInstructionHardCoded"):
                for directory, value in (item.get(field) or {}).items():
                    values[f"{field}.{directory}"] = value
            for field, value in values.items():
                if value and BACKSLASH in value:
                    found.append(f"{item['packageName'].rsplit('.', 2)[-2]}.{field}")
    return found


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--host", required=True, help="the public 6.8.0 host APK (x86_64 for the emulator)")
    parser.add_argument("--expect", default=None, help="plugins.official.generated.json pushed in P40.2")
    parser.add_argument("--index-url", default="https://raw.githubusercontent.com/SuperMonster003/"
                        "AutoJs6-Official-Plugins-Index/refs/heads/main/plugins.official.generated.json")
    parser.add_argument("--shots", default=None)
    args = parser.parse_args()
    if not args.serial.startswith("emulator-"):
        sys.exit("only for emulators (packages are uninstalled first)")
    s = args.serial

    # 1. Live index. zh-CN: 线上索引.
    live_text = urllib.request.urlopen(args.index_url, timeout=60).read().decode("utf-8")
    live = json.loads(live_text)
    if args.expect:
        expected = json.loads(Path(args.expect).read_text(encoding="utf-8"))
        report("live index equals the pushed file", live == expected,
               f"{len(live['items'])} items, {len(live.get('deferredItems', []))} deferred")
    left = escaped_fields(live)
    report("live index: no backslash in descriptions or instructions", not left, ", ".join(left[:6]))
    by_package = {item["packageName"]: item for key in ("items", "deferredItems") for item in live.get(key, [])}

    # 2. Fresh 6.8.0 host, plugins not installed. zh-CN: 重新安装 6.8.0 宿主, 插件都未安装.
    for package in (AUTOJS4, COLOR_PICKER, BUN, HOST):
        adb(s, "uninstall", package)
    out = adb(s, "install", "-r", "-g", args.host)
    version = re.search(r"versionName=(\S+)", adb(s, "shell", "dumpsys", "package", HOST))
    missing = [p for p in (AUTOJS4, COLOR_PICKER, BUN) if f"Package [{p}]" in adb(s, "shell", "dumpsys", "package", p)]
    report("fresh 6.8.0 host, checked plugins not installed", "Success" in out and not missing,
           f"host {version and version.group(1)}, installed plugins: {missing or 'none'}")
    # Warm-up: the first launch after the install, with a per-app locale set before it, drew the rows in English once
    # (2026-11-28; a user's device has its system locale from the start). zh-CN: 预热: 安装后第一次启动 (启动前设了应用语言)
    # 时行曾以英文显示一次 (2026-11-28; 用户设备一开始就是系统语言).
    open_center(s, "en-US", AUTOJS4, by_package[AUTOJS4]["title"])

    # 3. fr-FR synopsis of two plugins. zh-CN: 两个插件的法语简介.
    for package, shot_name in ((AUTOJS4, "p40-fr-autojs4.png"), (COLOR_PICKER, None)):
        item = by_package[package]
        expected = item["localizedDescriptions"]["values-fr"]
        nodes = open_center(s, "fr-FR", package, item["title"], expected=expected)
        shown = text_of(nodes, "description") or ""
        report(f"fr-FR not installed: {item['title']} synopsis from the index, no backslash",
               shown == expected and BACKSLASH not in shown and "'" in shown, shown[:60])
        if shot_name:
            shot(s, args.shots, shot_name)

    # 4. Bun Runtime instruction in zh-CN and en-US. zh-CN: Bun Runtime 的使用说明 (简体中文与英文).
    bun = by_package[BUN]
    for locale, directory in (("zh-CN", "values-zh"), ("en-US", "values-en")):
        expected = bun["localizedInstructionHardCoded"][directory]
        nodes = open_center(s, locale, BUN, bun["title"])
        report(f"{locale} Plugin Center row of {bun['title']} loaded", plain(text_of(nodes, "title")) == bun["title"],
               (text_of(nodes, "description") or "")[:40])
        cache = read_cache(s, locale, BUN, open_page=True)
        instruction = cache.get("instruction") or ""
        report(f"{locale} host index cache: instruction has \"bun\" in quotes, no backslash",
               instruction == expected and '"bun"' in instruction and BACKSLASH not in instruction,
               f"cache age {cache.get('ageMs')} ms, {cache.get('items')} items, error={cache.get('error')}, "
               f"{instruction[:48]}")
        page = []
        deadline = time.monotonic() + 60
        while time.monotonic() < deadline:
            time.sleep(4)
            page = [n["text"] or n["desc"] for n in dump_ui(s) if "bun" in (n["text"] or n["desc"])]
            if any('"bun"' in text for text in page):
                break
        report(f"{locale} instruction page shows \"bun\" in quotes, no backslash",
               any('"bun"' in text for text in page) and not any(BACKSLASH in text for text in page),
               (page[0] if page else "no WebView text in the UI dump")[:60])
        if locale == "zh-CN":
            shot(s, args.shots, "p40-zh-bun-instruction.png")
        adb(s, "shell", "input", "keyevent", "KEYCODE_BACK")

    adb(s, "shell", "cmd", "locale", "set-app-locales", HOST, "--user", "0", "--locales", "en-US")
    adb(s, "shell", "rm", "-f", UI_DUMP)
    passed = sum(RESULTS)
    print(f"{passed} / {len(RESULTS)} passed", flush=True)
    sys.exit(0 if passed == len(RESULTS) else 1)


if __name__ == "__main__":
    main()
