"""Texts of the packaged app's own pages in several app languages (docs/inrt-slim/ROADMAP.md P4.5).

Opens the pages a packaged app shows by itself and checks that their texts are complete in each language:

- settings: the settings page of --app, scrolled to the end;
- log: the log page of --app with its options menu open;
- storage: the shared storage request of --storage-app (a project with launchConfig.requiresSharedStorage, launched
  without the access), the permission request of a packaged app;
- node: the Node.js runtime dialog of --node-app (a project of type node, launched where no Node.js runtime plugin is
  installed), the error dialog of a packaged app.

Each language is set as the app language of the packages (`cmd locale set-app-locales`, Android 13+), so the system
language and the other apps stay as they are; the previous app languages are set back at the end. A page passes in a
language when the app is in front and did not crash, it shows at least one text, no text looks like a resource name
(`text_xxx`, `@string/xxx`), and the texts are in that language: zh-* needs CJK characters, ar needs Arabic letters, other
languages need neither. The texts go into --work/packaged-texts.json; with --baseline FILE (that JSON from an earlier run,
for example with the template before a change) every page must show the same set of texts as there. `--shots` saves a
screenshot of every page into --work. One PASS / FAIL line per page and language, exit code 1 on a FAIL.

Below Android 13 (or with --system-locale) apps have no app language of their own, so each language is set as the system
language instead: SetSystemLocale.java next to this script, compiled with the javac of $JAVA_HOME and the d8 of the SDK
($ANDROID_HOME) and run through app_process as shell, changes it in place the way Settings does (no reboot); the previous
system languages are set back at the end. A bare language gets a region there (en -> en-US, ar -> ar-EG, zh -> zh-CN).

Before every storage page the shared storage access of --storage-app is taken back (MANAGE_EXTERNAL_STORAGE app op from
Android 11, READ / WRITE_EXTERNAL_STORAGE below), with a NOTE line when the app had it (seen once on a ColorOS device,
cause unknown). The storage page fails when the project's script ran instead of the request.

Usage:
  py -3.12 -I tools/inrt-slim/packaged_texts_check.py -s SERIAL --work DIR --app PACKAGE
      [--storage-app PACKAGE] [--node-app PACKAGE] [--locales zh-CN,en,ar] [--baseline JSON] [--shots] [--system-locale]

zh-CN: 打包应用自己的页面在几种应用语言下的文案 (docs/inrt-slim/ROADMAP.md P4.5). 打开打包应用自己显示的页面, 检查每种语言下文案完整:
settings 为 --app 的设置页 (滚动到底), log 为 --app 的日志页 (展开选项菜单), storage 为 --storage-app 的共享存储申请 (launchConfig.requiresSharedStorage
的项目, 在没有该权限时启动, 即打包应用的权限申请), node 为 --node-app 的 Node.js 运行时对话框 (node 类型的项目, 在没装 Node.js 运行时插件的
设备上启动, 即打包应用的错误对话框). 每种语言设为这些包的应用语言 (`cmd locale set-app-locales`, Android 13 起), 系统语言与其他应用不变,
结束时设回原来的应用语言. 某页在某种语言下通过的条件: 应用在前台且没有崩溃, 至少有一条文案, 没有像资源名的文案 (`text_xxx`, `@string/xxx`),
并且文案是该语言: zh-* 要有汉字, ar 要有阿拉伯字母, 其他语言两者都不能有. 文案写入 --work/packaged-texts.json; 带 --baseline 文件 (之前一次
运行的该 JSON, 例如改动前的模板) 时每页的文案集合必须与其相同. `--shots` 把每页截图存到 --work. 每页每种语言输出一行 PASS / FAIL, 有 FAIL 时退出码为 1.

Android 13 以下 (或带 --system-locale 时) 应用没有自己的应用语言, 改为把每种语言设为系统语言: 本脚本旁的 SetSystemLocale.java 用 $JAVA_HOME 的
javac 与 SDK ($ANDROID_HOME) 的 d8 编译, 以 shell 身份经 app_process 运行, 按 "设置" 的方式原地修改 (不重启); 结束时设回原来的系统语言.
只写语言时补上地区 (en -> en-US, ar -> ar-EG, zh -> zh-CN).

每次打开 storage 页之前收回 --storage-app 的共享存储权限 (Android 11 起为 MANAGE_EXTERNAL_STORAGE 应用操作, 以下为 READ / WRITE_EXTERNAL_STORAGE),
原先有该权限时输出 NOTE 行 (在一台 ColorOS 设备上出现过一次, 原因未查明). 项目脚本运行了而没有出现申请时, storage 页判为失败.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ACTIVITY = "org.autojs.autojs.inrt."
DUMP = "/data/local/tmp/packaged-texts.xml"
LOCALE_DEX = "/data/local/tmp/packaged-texts-set-system-locale.dex"
REGIONS = {"en": "en-US", "ar": "ar-EG", "zh": "zh-CN"}
CJK = re.compile("[%s-%s]" % (chr(0x3400), chr(0x9FFF)))
ARABIC = re.compile("[%s-%s]" % (chr(0x0600), chr(0x06FF)))
LATIN = re.compile("[A-Za-z]")
RESOURCE_NAME = re.compile(r"^(@?[a-z]+/)?[a-z][a-z0-9]*(_[a-z0-9]+)+$")


def adb(serial, *args, check=False):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if check and result.returncode:
        raise SystemExit(f"adb {' '.join(args)} failed: {(result.stderr or result.stdout).strip()[:300]}")
    return result.stdout


def sh(serial, command):
    return adb(serial, "shell", command)


def dump(serial):
    """(packages, texts) of the window hierarchy in front; texts in document order, without duplicates."""
    for _ in range(4):
        sh(serial, f"rm -f {DUMP}; uiautomator dump {DUMP} >/dev/null 2>&1")
        text = adb(serial, "exec-out", "cat", DUMP)
        if text.lstrip().startswith("<?xml"):
            break
        time.sleep(1.5)
    else:
        return set(), []
    root = ET.fromstring(text[text.index("<"):])
    packages, texts = set(), []
    for node in root.iter("node"):
        packages.add(node.get("package", ""))
        value = (node.get("text") or "").strip()
        if value and value not in texts:
            texts.append(value)
    return packages, texts


def judge(locale, texts):
    """Problems of the texts of one page in one language (an empty list when the page passes)."""
    problems = []
    if not texts:
        return ["no text"]
    names = [t for t in texts if RESOURCE_NAME.match(t)]
    if names:
        problems.append("texts like resource names: " + ", ".join(names[:3]))
    language = locale.split("-")[0].lower()
    if language == "zh" and not any(CJK.search(t) for t in texts):
        problems.append("no CJK text")
    elif language == "ar" and not any(ARABIC.search(t) for t in texts):
        problems.append("no Arabic text")
    elif language not in ("zh", "ar"):
        foreign = [t for t in texts if CJK.search(t) or ARABIC.search(t)]
        if foreign:
            problems.append("CJK or Arabic text: " + ", ".join(foreign[:3]))
    return problems


def latin_only(locale, texts):
    """Texts with Latin letters and no letters of the language (zh / ar only): untranslated texts, names or brands."""
    language = locale.split("-")[0].lower()
    script = CJK if language == "zh" else ARABIC if language == "ar" else None
    return [t for t in texts if script and LATIN.search(t) and not script.search(t)] if script else []


def revoke_storage(serial, package, sdk):
    """Takes the shared storage access of [package] back; returns what it had (empty when nothing).
    zh-CN: 收回 [package] 的共享存储权限, 返回原先有的 (没有时为空)."""
    had = []
    if sdk >= 30:
        if re.search(r"MANAGE_EXTERNAL_STORAGE: allow", sh(serial, f"appops get {package} MANAGE_EXTERNAL_STORAGE")):
            had.append("MANAGE_EXTERNAL_STORAGE")
        sh(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE ignore")
    granted = sh(serial, f"dumpsys package {package}")
    for name in ("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"):
        if re.search(rf"android\.permission\.{name}: granted=true", granted):
            had.append(name)
            sh(serial, f"pm revoke {package} android.permission.{name}")
    return had


def app_locales(serial, package):
    out = sh(serial, f"cmd locale get-app-locales {package}")
    found = re.search(r"\[([^\]]*)\]", out)
    return found.group(1).strip() if found else ""


def set_app_locales(serial, package, tags):
    sh(serial, f"cmd locale set-app-locales {package} --locales '{tags}'")


def newest(directory, name):
    """The subdirectory of [directory] with [name] in it and the highest version in its own name."""
    def key(path):
        return [int(x) if x.isdigit() else 0 for x in re.split(r"[.-]", path.name.replace("android-", ""))]
    found = sorted((d for d in directory.iterdir() if (d / name).exists()), key=key)
    if not found:
        raise SystemExit(f"no directory with {name} in {directory}")
    return found[-1]


def build_locale_dex(work):
    """Compiles SetSystemLocale.java into a dex jar in [work] (javac of $JAVA_HOME, android.jar and d8 of the SDK)."""
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or "")
    java_home = os.environ.get("JAVA_HOME")
    if not sdk.name or not java_home:
        raise SystemExit("--system-locale needs ANDROID_HOME and JAVA_HOME")
    android_jar = newest(sdk / "platforms", "android.jar") / "android.jar"
    d8 = newest(sdk / "build-tools", "d8.bat" if os.name == "nt" else "d8") / ("d8.bat" if os.name == "nt" else "d8")
    javac = Path(java_home) / "bin" / ("javac.exe" if os.name == "nt" else "javac")
    dex = work / "set-system-locale.dex.jar"
    with tempfile.TemporaryDirectory() as temp:
        out = subprocess.run([str(javac), "-source", "8", "-target", "8", "-Xlint:-options", "-bootclasspath", str(android_jar),
                              "-d", temp, str(HERE / "SetSystemLocale.java")], capture_output=True, text=True)
        if out.returncode:
            raise SystemExit("javac: " + (out.stdout + out.stderr).strip()[-400:])
        classes = Path(temp) / "classes.jar"
        with zipfile.ZipFile(classes, "w") as archive:
            archive.write(Path(temp) / "SetSystemLocale.class", "SetSystemLocale.class")
        out = subprocess.run([str(d8), "--release", "--min-api", "24", "--lib", str(android_jar), "--output", str(dex),
                              str(classes)], capture_output=True, text=True, shell=os.name == "nt")
        if out.returncode:
            raise SystemExit("d8: " + (out.stdout + out.stderr).strip()[-400:])
    return dex


def system_locales(serial, tags=None):
    """Sets the system locales to [tags] when given; returns the system locales afterwards."""
    out = sh(serial, f"CLASSPATH={LOCALE_DEX} app_process /system/bin SetSystemLocale {tags or ''}")
    found = re.search(r"locales=(\S*)", out)
    if not found:
        raise SystemExit(f"SetSystemLocale: {out.strip()[-300:]}")
    return found.group(1)


def wait_framework(serial):
    """Waits until the activity manager answers and a window has the focus again after a configuration change.
    `dumpsys window windows` has no mCurrentFocus line from Android 12, so the whole dump is searched.
    zh-CN: 等配置变化后 activity 服务应答且重新有窗口获得焦点. Android 12 起 `dumpsys window windows` 不含 mCurrentFocus 行, 改查整份输出."""
    for _ in range(40):
        time.sleep(1.5)
        if ": found" in sh(serial, "service check activity") and "mCurrentFocus=Window" in sh(serial, "dumpsys window | grep mCurrentFocus"):
            return
    raise SystemExit("timeout waiting for the framework after a locale change")


def crashed(serial, package):
    return f"Process: {package}" in adb(serial, "logcat", "-b", "crash", "-d")


def screen_size(serial):
    found = re.findall(r"(\d+)x(\d+)", sh(serial, "wm size"))
    return tuple(int(v) for v in found[-1]) if found else (1080, 2400)


def shoot(serial, work, name):
    data = subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], capture_output=True).stdout
    (work / f"{name}.png").write_bytes(data)


def open_page(serial, package, page):
    """Starts a page and returns (in front, texts)."""
    sh(serial, f"am force-stop {package}")
    adb(serial, "logcat", "-b", "crash", "-c")
    if page in ("settings", "log"):
        activity = "SettingsActivity" if page == "settings" else "LogActivity"
        sh(serial, f"am start -W -n {package}/{ACTIVITY}{activity}")
    else:
        sh(serial, f"monkey -p {package} -c android.intent.category.LAUNCHER 1")
    texts, front = [], False
    for _ in range(12):
        time.sleep(1.5)
        packages, texts = dump(serial)
        front = package in packages
        # The two launch pages wait for the dialog (a title or message plus its buttons).
        # zh-CN: 两个启动页等对话框出现 (标题或消息加按钮).
        if front and (page in ("settings", "log") or len(texts) >= 3):
            break
    if front and page == "log":
        # The log page shows only its title; its texts are the items of the options menu.
        # zh-CN: 日志页只显示标题, 文案在选项菜单里.
        sh(serial, "input keyevent KEYCODE_MENU")
        time.sleep(1.5)
        _, more = dump(serial)
        texts += [t for t in more if t not in texts]
    if front and page == "settings":
        width, height = screen_size(serial)
        for _ in range(12):
            sh(serial, f"input swipe {width // 2} {height * 3 // 4} {width // 2} {height // 4} 300")
            time.sleep(1.2)
            _, more = dump(serial)
            new = [t for t in more if t not in texts]
            if not new:
                break
            texts += new
    return front, texts


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n", 1)[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--app", required=True, help="packaged app for the settings and log pages")
    parser.add_argument("--storage-app", help="packaged app with launchConfig.requiresSharedStorage")
    parser.add_argument("--node-app", help="packaged app of type node (no Node.js runtime plugin on the device)")
    parser.add_argument("--locales", default="zh-CN,en,ar")
    parser.add_argument("--baseline")
    parser.add_argument("--shots", action="store_true")
    parser.add_argument("--system-locale", action="store_true", help="set each language as the system language (always below API 33)")
    args = parser.parse_args()
    serial, work = args.serial, Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    pages = [("settings", args.app), ("log", args.app)]
    pages += [("storage", args.storage_app)] if args.storage_app else []
    pages += [("node", args.node_app)] if args.node_app else []
    baseline = json.loads(Path(args.baseline).read_text(encoding="utf-8")) if args.baseline else None
    packages = sorted({package for _, package in pages})
    sdk = int(sh(serial, "getprop ro.build.version.sdk").strip() or 0)
    system = args.system_locale or sdk < 33
    previous_system = None
    if system:
        adb(serial, "push", str(build_locale_dex(work)), LOCALE_DEX, check=True)
        previous_system = system_locales(serial)
    previous = {} if system else {package: app_locales(serial, package) for package in packages}
    sh(serial, "input keyevent KEYCODE_WAKEUP")
    result, failures = {}, 0
    try:
        for locale in args.locales.split(","):
            if system:
                for package in packages:
                    sh(serial, f"am force-stop {package}")
                system_locales(serial, REGIONS.get(locale, locale))
                wait_framework(serial)
                # Below Android 13 BaseActivity stores the system language of each launch as the app language
                # (AppCompat autoStoreLocales, since 6.4.0), so the first page after a change may still show the previous
                # language (timing: seen on G8441 API 28, not on AVD_API_24). One launch per package first; its result is
                # a NOTE line, not a check.
                # zh-CN: Android 13 以下 BaseActivity 把每次启动时的系统语言存为应用语言 (AppCompat autoStoreLocales, 6.4.0 起),
                # 切换后第一次打开的页面可能仍是上一种语言 (取决于时机, G8441 API 28 上出现, AVD_API_24 上没有). 每个包先启动一次, 结果只输出 NOTE 行, 不计入检查.
                for package in packages:
                    page = next(p for p, owner in pages if owner == package)
                    page = "log" if page == "settings" else page
                    _, texts = open_page(serial, package, page)
                    sh(serial, f"am force-stop {package}")
                    stale = judge(locale, texts)
                    print(f"NOTE {locale} {page} first launch after the change: "
                          + ("previous language (" + "; ".join(stale) + ")" if stale else "already in this language"))
            else:
                for package in packages:
                    set_app_locales(serial, package, locale)
            for page, package in pages:
                if page == "storage":
                    sh(serial, f"am force-stop {package}")
                    had = revoke_storage(serial, package, sdk)
                    if had:
                        print(f"NOTE {locale} storage: {package} had {', '.join(had)}, taken back before the page")
                front, texts = open_page(serial, package, page)
                crash = crashed(serial, package)
                if args.shots:
                    shoot(serial, work, f"{serial}-{locale}-{page}")
                sh(serial, f"am force-stop {package}")
                problems = ([] if front else ["app not in front"]) + (["crashed"] if crash else []) + judge(locale, texts)
                if page == "storage" and any("/files/project/" in t for t in texts):
                    # The console lines of the project's script (its path) mean that it ran without the request.
                    # zh-CN: 出现项目脚本的控制台行 (含其路径) 说明脚本没有经过申请就运行了.
                    problems.append("the script ran instead of the shared storage request")
                if baseline is not None:
                    before = set(baseline.get(locale, {}).get(page, []))
                    if not before:
                        problems.append("no baseline for this page")
                    elif before != set(texts):
                        gone, added = sorted(before - set(texts)), sorted(set(texts) - before)
                        problems.append(f"differs from the baseline: gone {gone[:3]}, new {added[:3]}")
                result.setdefault(locale, {})[page] = texts
                latin = latin_only(locale, texts)
                detail = f"{len(texts)} texts" + (f", {len(latin)} Latin only ({', '.join(latin[:4])})" if latin else "")
                detail += ", same as the baseline" if baseline is not None and not problems else ""
                print(f"{'FAIL' if problems else 'PASS'} {locale} {page}: {detail}{'; ' + '; '.join(problems) if problems else ''}")
                failures += bool(problems)
    finally:
        for package, tags in previous.items():
            set_app_locales(serial, package, tags)
        if previous_system:
            print(f"system locales back to {system_locales(serial, previous_system)}")
            wait_framework(serial)
        sh(serial, f"rm -f {DUMP} {LOCALE_DEX}")
    (work / "packaged-texts.json").write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8")
    total = len(result) * len(pages)
    print(f"{'FAIL' if failures else 'PASS'} packaged app texts: {total - failures} / {total} pages and languages")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
