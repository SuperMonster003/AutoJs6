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

Usage:
  py -3.12 -I tools/inrt-slim/packaged_texts_check.py -s SERIAL --work DIR --app PACKAGE
      [--storage-app PACKAGE] [--node-app PACKAGE] [--locales zh-CN,en,ar] [--baseline JSON] [--shots]

zh-CN: 打包应用自己的页面在几种应用语言下的文案 (docs/inrt-slim/ROADMAP.md P4.5). 打开打包应用自己显示的页面, 检查每种语言下文案完整:
settings 为 --app 的设置页 (滚动到底), log 为 --app 的日志页 (展开选项菜单), storage 为 --storage-app 的共享存储申请 (launchConfig.requiresSharedStorage
的项目, 在没有该权限时启动, 即打包应用的权限申请), node 为 --node-app 的 Node.js 运行时对话框 (node 类型的项目, 在没装 Node.js 运行时插件的
设备上启动, 即打包应用的错误对话框). 每种语言设为这些包的应用语言 (`cmd locale set-app-locales`, Android 13 起), 系统语言与其他应用不变,
结束时设回原来的应用语言. 某页在某种语言下通过的条件: 应用在前台且没有崩溃, 至少有一条文案, 没有像资源名的文案 (`text_xxx`, `@string/xxx`),
并且文案是该语言: zh-* 要有汉字, ar 要有阿拉伯字母, 其他语言两者都不能有. 文案写入 --work/packaged-texts.json; 带 --baseline 文件 (之前一次
运行的该 JSON, 例如改动前的模板) 时每页的文案集合必须与其相同. `--shots` 把每页截图存到 --work. 每页每种语言输出一行 PASS / FAIL, 有 FAIL 时退出码为 1.
"""
from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ACTIVITY = "org.autojs.autojs.inrt."
DUMP = "/data/local/tmp/packaged-texts.xml"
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


def app_locales(serial, package):
    out = sh(serial, f"cmd locale get-app-locales {package}")
    found = re.search(r"\[([^\]]*)\]", out)
    return found.group(1).strip() if found else ""


def set_app_locales(serial, package, tags):
    sh(serial, f"cmd locale set-app-locales {package} --locales '{tags}'")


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
    args = parser.parse_args()
    serial, work = args.serial, Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    pages = [("settings", args.app), ("log", args.app)]
    pages += [("storage", args.storage_app)] if args.storage_app else []
    pages += [("node", args.node_app)] if args.node_app else []
    baseline = json.loads(Path(args.baseline).read_text(encoding="utf-8")) if args.baseline else None
    packages = sorted({package for _, package in pages})
    previous = {package: app_locales(serial, package) for package in packages}
    sh(serial, "input keyevent KEYCODE_WAKEUP")
    result, failures = {}, 0
    try:
        for locale in args.locales.split(","):
            for package in packages:
                set_app_locales(serial, package, locale)
            for page, package in pages:
                front, texts = open_page(serial, package, page)
                crash = crashed(serial, package)
                if args.shots:
                    shoot(serial, work, f"{serial}-{locale}-{page}")
                sh(serial, f"am force-stop {package}")
                problems = ([] if front else ["app not in front"]) + (["crashed"] if crash else []) + judge(locale, texts)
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
        sh(serial, f"rm -f {DUMP}")
    (work / "packaged-texts.json").write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8")
    total = len(result) * len(pages)
    print(f"{'FAIL' if failures else 'PASS'} packaged app texts: {total - failures} / {total} pages and languages")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
