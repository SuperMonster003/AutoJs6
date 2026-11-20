"""Device check of the spreadsheet previewer of the file manager (3-Tally Sheet roadmap P1.5, D40 / D51).

Usage: py -3.12 -I tools/xlsx/device_explorer_sheet_check.py SERIAL [--package org.autojs.autojs6]
       [--plugin-apk APK] [--values values] [--shots DIR] [--plugin-center [--requires-host 6641]] [--skip-explorer]

Preconditions: a debug build of AutoJs6 (run-as reads the working directory) with all files access granted, the welcome
prompt of a fresh install already closed and no system dialog pending; the 3-Tally Sheet plugin installed (or given with
--plugin-apk) and signed with the official certificate (PluginTrustManager). The plugin must not be turned off in the
plugin center: on a host older than the plugin's requiresHostVersion, opening the plugin center turns it off, and the
state outlives a reinstall (the stored state is printed at the start), so a check with --plugin-center on such a host
is the last run on a device whose data is kept. --values names the resource directory of the app language (default:
values, English; values-zh for Simplified Chinese).

Steps (each prints PASS / FAIL with the key values only):
  1. setup: install --plugin-apk when given (adb install -r), push t01.csv, t02.xlsx, t03.tsv and t04.xlsm to
     <working directory>/p15check and open it;
  2. plugin installed: a tap on each row starts ThreeTallySheetViewerActivity of the plugin (the resumed activity of
     `dumpsys activity activities`) with ACTION_VIEW, a content URI of the host, the MIME type of roadmap 5.5 (xlsm in
     lower case, D51) and read + write grants (D39); the plugin is force-stopped afterwards and the list is resumed
     again;
  3. plugin missing (only with --plugin-apk, which restores it): the plugin is uninstalled, a tap on t01.csv shows the
     guidance dialog titled after the plugin with the "not found in installed apps" content and the buttons Cancel /
     "Open by other apps" / "Plugin center"; Cancel closes it and the list stays; the plugin is installed again;
  4. plugin center (with --plugin-center, run last): on a host older than --requires-host (the plugin's
     requiresHostVersion, 6641 for now) the switch of the plugin row is off, turning it on shows "Failed to enable the
     plugin" with the hint naming the required and the current versionCode, and the switch stays off after Dismiss;
     on a newer host the switch is on.
--skip-explorer skips steps 1 - 3 (for example on a device where only the plugin center is checked).

Only the app's own views are tapped (located with read-only uiautomator dumps); no system dialog is answered. Removed
at the end: p15check and the dump and screenshot files on the device. Exit code 0 when every step passes.

zh-CN: 文件管理器表格预览的设备检查 (3-Tally Sheet 路线图 P1.5, D40 / D51). 前提: 已安装 AutoJs6 debug 构建 (run-as 读取工作目录), 已授全部文件访问,
新装后的欢迎提示已关闭, 无待处理的系统对话框; 3-Tally Sheet 插件已安装 (或经 --plugin-apk 给出), 使用官方证书签名. 插件不能在插件中心处于关闭状态: 宿主
低于插件的 requiresHostVersion 时, 打开插件中心会关闭插件, 且该状态在重装后仍保留 (开头会输出已存的状态), 因此在这类宿主上带 --plugin-center 的检查是保留
数据的设备上的最后一轮. --values 为应用语言对应的资源目录 (默认 values, 英语; 简体中文为 values-zh). 步骤 (每项输出 PASS / FAIL 与关键数值): 1. 准备:
给出 --plugin-apk 时先安装, 推送 t01.csv, t02.xlsx, t03.tsv, t04.xlsm 到 <工作目录>/p15check 并打开; 2. 已安装插件: 点击每一行都拉起插件的
ThreeTallySheetViewerActivity (`dumpsys activity activities` 的前台活动), 意图为 ACTION_VIEW, 宿主的 content URI, 路线图 5.5 节的 MIME (xlsm 小写,
D51), 带读写授权 (D39); 之后强行停止插件并回到列表; 3. 未安装插件 (仅在给出 --plugin-apk 时执行, 用于恢复): 卸载插件后点击 t01.csv, 出现以插件命名的
引导对话框, 内容为 "未在已安装应用中找到", 按钮为取消 / "用其他应用打开" / "插件中心"; 点取消后对话框关闭, 列表仍在; 最后重新安装插件; 4. 插件中心 (带
--plugin-center 时最后执行): 宿主低于 --requires-host (插件的 requiresHostVersion, 目前为 6641) 时插件行的开关为关, 打开开关时提示 "插件启用失败" 并给出
所需与当前的 versionCode, 点 "关闭" 后开关仍为关; 宿主不低于该值时开关为开. --skip-explorer 跳过第 1 - 3 步 (例如只检查插件中心的设备). 只点本应用
自己的视图 (经只读 uiautomator 转储定位), 不应答系统对话框. 结束时删除 p15check 与设备上的转储和截图文件. 全部通过时退出码为 0.
"""

import argparse
import pathlib
import re
import subprocess
import sys
import tempfile
import time
import zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "explorer"))

import device_path_menu_check as base  # noqa: E402
import device_plugin_menu_check as plugin_menu  # noqa: E402
import device_wide_layout_check as wide  # noqa: E402

PLUGIN = "io.github.supermonster003.autojs6.plugin.three.tally.sheet"
VIEWER = PLUGIN + "/.viewer.ThreeTallySheetViewerActivity"
VIEWER_FULL = PLUGIN + "/" + PLUGIN + ".viewer.ThreeTallySheetViewerActivity"
RES = base.REPO / "app" / "src" / "main" / "res"
APP_RES = base.REPO / "app" / "src" / "app" / "res"
CHECK_DIR = "p15check"

# Row -> the MIME type the host starts the viewer with (roadmap 5.5; xlsm in lower case, D51).
ROWS = {
    "t01.csv": "text/csv",
    "t02.xlsx": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "t03.tsv": "text/tab-separated-values",
    "t04.xlsm": "application/vnd.ms-excel.sheet.macroenabled.12",
}

FLAG_GRANT_READ = 0x1
FLAG_GRANT_WRITE = 0x2


def text(values, name):
    """The string [name] of the resource directory [values], looked up in every XML file of it (the plugin name lives
    in strings_runtime_xlsx.xml)."""
    for path in sorted((RES / values).glob("*.xml")) + sorted((APP_RES / values).glob("*.xml")):
        xml = path.read_text(encoding="utf-8")
        match = re.search(r'<string name="' + re.escape(name) + r'"[^>]*>(.*?)</string>', xml, re.S)
        if match:
            return match.group(1).replace(chr(92) + "'", "'").replace(chr(92) + '"', '"').replace("&amp;", "&")
    raise SystemExit(f"string {name} not found in {values}")


def workbook(path, content_type):
    """A minimal valid workbook (one sheet, two rows) of the given main content type."""
    sheet = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
             '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>'
             '<row r="1"><c r="A1" t="inlineStr"><is><t>name</t></is></c><c r="B1" t="inlineStr"><is><t>value</t></is></c></row>'
             '<row r="2"><c r="A2" t="inlineStr"><is><t>p15</t></is></c><c r="B2"><v>15</v></c></row>'
             '</sheetData></worksheet>')
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as book:
        book.writestr("[Content_Types].xml",
                      '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                      '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
                      '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
                      '<Default Extension="xml" ContentType="application/xml"/>'
                      f'<Override PartName="/xl/workbook.xml" ContentType="{content_type}"/>'
                      '<Override PartName="/xl/worksheets/sheet1.xml" '
                      'ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>'
                      '</Types>')
        book.writestr("_rels/.rels",
                      '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                      '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/'
                      'officeDocument" Target="xl/workbook.xml"/></Relationships>')
        book.writestr("xl/workbook.xml",
                      '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                      '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
                      'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
                      '<sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>')
        book.writestr("xl/_rels/workbook.xml.rels",
                      '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                      '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/'
                      'worksheet" Target="worksheets/sheet1.xml"/></Relationships>')
        book.writestr("xl/worksheets/sheet1.xml", sheet)


def write_samples(folder):
    folder = pathlib.Path(folder)
    (folder / "t01.csv").write_text("name,value\np15,15\n", encoding="utf-8")
    (folder / "t03.tsv").write_text("name\tvalue\np15\t15\n", encoding="utf-8")
    workbook(folder / "t02.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml")
    workbook(folder / "t04.xlsm", "application/vnd.ms-excel.sheet.macroEnabled.main+xml")


def resumed(serial):
    """The component of the resumed activity (the ResumedActivity lines of `dumpsys activity activities`)."""
    for line in base.shell(serial, "dumpsys activity activities", timeout=60).splitlines():
        if "ResumedActivity" in line:
            match = re.search(r"ActivityRecord\{\S+ \S+ ([^\s}]+)", line)
            if match:
                return match.group(1)
    return ""


def is_viewer(component):
    return component in (VIEWER, VIEWER_FULL)


def wait_resumed(serial, predicate, timeout=20):
    deadline = time.monotonic() + timeout
    component = ""
    while time.monotonic() < deadline:
        component = resumed(serial)
        if predicate(component):
            return component, True
        time.sleep(1)
    return component, False


def viewer_intent(serial):
    """act / typ / flg / dat of the Intent line of the viewer's activity record, and the package it was started from."""
    lines = base.shell(serial, "dumpsys activity activities", timeout=60).splitlines()
    for index, line in enumerate(lines):
        if "ActivityRecord{" not in line or "ThreeTallySheetViewerActivity" not in line or "Hist" not in line:
            continue
        found = {}
        for detail in lines[index + 1:index + 40]:
            if "ActivityRecord{" in detail and "Hist" in detail:
                break
            if "launchedFromPackage=" in detail and "from" not in found:
                match = re.search(r"launchedFromPackage=(\S+)", detail)
                found["from"] = match.group(1) if match else ""
            if detail.strip().startswith("Intent {") and "intent" not in found:
                found["intent"] = detail.strip()
        intent = found.get("intent", "")
        fields = {key: (re.search(key + r"=(\S+)", intent) or [None, ""])[1] for key in ("act", "typ", "flg", "dat")}
        fields["from"] = found.get("from", "")
        return fields
    return {}


def host_resumed(serial, package):
    return wait_resumed(serial, lambda c: c.startswith(package + "/"), timeout=15)[1]


def back_to_list(serial, package):
    base.shell(serial, f"am force-stop {PLUGIN}")
    time.sleep(1.5)
    if not host_resumed(serial, package):
        base.key(serial, "KEYCODE_BACK")
    return host_resumed(serial, package) and base.wait_node(serial, timeout=10, rid="explorer_item_list") is not None


def screenshot(serial, folder, name):
    """A screenshot as evidence only: on a busy host screencap can time out, which skips the picture, not the check."""
    try:
        base.screenshot(serial, folder, name)
    except subprocess.TimeoutExpired:
        print(f"     screenshot {name} skipped (screencap timed out)")


def no_system_dialog(serial, timeout=90):
    """Waits until no "not responding" dialog of the system is shown (a busy host can leave one after a cold boot);
    the check never answers it. Returns the windows still shown after [timeout]."""
    deadline = time.monotonic() + timeout
    shown = []
    while time.monotonic() < deadline:
        out = base.shell(serial, "dumpsys window windows | grep 'Window #'", timeout=60)
        shown = sorted({m for m in re.findall(r"Application (?:Not Responding|Error): (\S+)\}", out)})
        if not shown:
            return []
        time.sleep(3)
    return shown


def open_check_dir(serial, package):
    """Opens p15check; the welcome prompt of a fresh install can interrupt the first attempt (it is closed by the
    dump of [base]), so a second attempt follows."""
    return plugin_menu.to_check_dir(serial, package, CHECK_DIR) or plugin_menu.to_check_dir(serial, package, CHECK_DIR)


def tap_row(serial, row):
    node = base.reveal(serial, text=row, rid="name", area=base.LIST)
    if node is None:
        return False
    base.tap(serial, node)
    return True


def check_installed(serial, package, shots):
    for row, mime in ROWS.items():
        if not tap_row(serial, row):
            base.report(f"{row}: viewer", False, "row not found")
            continue
        component, started = wait_resumed(serial, is_viewer)
        intent = viewer_intent(serial) if started else {}
        # The activity is resumed before its enter animation ends; the screenshot waits for it.
        time.sleep(1.5)
        screenshot(serial, shots, f"p15-{row.replace('.', '-')}-viewer.png")
        flags = int(intent.get("flg", "0") or "0", 16)
        grants = ("r" if flags & FLAG_GRANT_READ else "-") + ("w" if flags & FLAG_GRANT_WRITE else "-")
        base.report(f"{row}: viewer started", started, component or "nothing resumed")
        if started:
            base.report(f"{row}: intent", intent.get("act") == "android.intent.action.VIEW" and intent.get("typ") == mime
                        and intent.get("dat", "").startswith("content://") and grants == "rw" and intent.get("from") == package,
                        f"act={intent.get('act')} typ={intent.get('typ')} grants={grants} "
                        f"dat={intent.get('dat', '').split('/')[2] if intent.get('dat', '').count('/') >= 2 else intent.get('dat')} "
                        f"from={intent.get('from')}")
        base.report(f"{row}: back to the list", back_to_list(serial, package))


def check_missing(serial, package, values, shots, plugin_apk):
    removed = base.adb(serial, "uninstall", PLUGIN, timeout=120).returncode == 0
    base.report("missing: plugin uninstalled", removed and PLUGIN not in base.shell(serial, f"pm list packages {PLUGIN}"))
    try:
        title = text(values, "plugin_three_tally_sheet_name")
        content = text(values, "error_plugin_not_found_in_installed_apps").replace("%1$s", title)
        buttons = [text(values, n) for n in ("dialog_button_cancel", "text_open_by_other_apps", "text_plugin_center")]
        tap_row(serial, "t01.csv")
        shown = base.wait_for(serial, lambda n: n.text == title, timeout=15) is not None
        nodes = base.dump(serial)
        screenshot(serial, shots, "p15-t01-csv-guidance.png")
        labels = [n.text for n in nodes if n.text]
        has_content = content in labels
        has_buttons = all(any(b.lower() == label.lower() for label in labels) for b in buttons)
        component = resumed(serial)
        base.report("missing: guidance dialog", shown and has_content and has_buttons and component.startswith(package + "/"),
                    f"title={shown} content={has_content} buttons={has_buttons} resumed={component.split('/')[0]}")
        cancel = next((n for n in nodes if n.text.lower() == buttons[0].lower()), None)
        if cancel is not None:
            base.tap(serial, cancel)
        else:
            base.key(serial, "KEYCODE_BACK")
        after = base.dump(serial)
        base.report("missing: Cancel closes the dialog", base.find(after, text=title) is None
                    and base.find(after, rid="explorer_item_list") is not None)
    finally:
        restored = base.adb(serial, "install", "-r", "-t", plugin_apk, timeout=300).returncode == 0
        base.report("missing: plugin installed again", restored)


def version_code(serial, package):
    match = re.search(r"versionCode=(\d+)", base.shell(serial, f"dumpsys package {package} | grep versionCode"))
    return int(match.group(1)) if match else None


def check_plugin_center(serial, package, values, shots, requires):
    """The plugin row of the plugin center: on a host older than [requires] the switch stays off and turning it on
    fails with the "requires a higher version" hint naming both versionCodes; on a newer host the switch is on."""
    host = version_code(serial, package)
    plugins_tab = text(values, "text_plugins").upper()
    base.shell(serial, f"am force-stop {package}")
    base.launch(serial, package)
    time.sleep(4)
    tab = base.wait_for(serial, lambda n: n.text.upper() == plugins_tab, timeout=20)
    if tab is not None:
        base.tap(serial, tab)
        time.sleep(4)
    title = text(values, "plugin_three_tally_sheet_name")
    # The list fills in after the plugin discovery; the rows are waited for before scrolling.
    loaded = base.wait_for(serial, lambda n: n.id == "title" and bool(n.text), timeout=40) is not None
    row = base.reveal(serial, text=title, rid="title", attempts=8)
    nodes = base.dump(serial)
    if row is not None and nodes:
        # The floating action button covers the lower right corner of the list, where the switch of a row near the
        # bottom sits; the row is moved to the upper third first (a slow swipe, no fling).
        row = base.find(nodes, text=title, rid="title") or row
        target = nodes[0].bounds[3] // 3
        if row.center[1] > target + 100:
            base.shell(serial, f"input swipe {row.center[0]} {row.center[1]} {row.center[0]} {target} 1500")
            time.sleep(1.5)
            nodes = base.dump(serial)
    switch = None
    if row is not None:
        row = base.find(nodes, text=title, rid="title") or row
        switch = next((n for n in nodes if n.id == "sw" and row.bounds[1] - 10 <= n.bounds[1] <= row.bounds[3] + 150), None)
    if switch is None:
        return base.report("plugin center: plugin row", False,
                           f"tab={tab is not None} loaded={loaded} row={row is not None} host={host} requires={requires}")
    compatible = host is not None and host >= requires
    if compatible:
        return base.report("plugin center: enabled on a compatible host", switch.checked, f"host={host} requires={requires}")
    base.report("plugin center: off on an older host", not switch.checked, f"host={host} requires={requires}")
    base.tap(serial, switch)
    time.sleep(2)
    hint = text(values, "hint_plugin_requires_higher_host_version_with_required_and_current")
    hint = hint.replace("%1$d", str(requires)).replace("%2$d", str(host))
    failure = text(values, "error_failed_to_enable_the_plugin")
    dialog = base.dump(serial)
    screenshot(serial, shots, "p15-plugin-center-incompatible.png")
    shown = base.find(dialog, text=failure) is not None and any(hint in n.text for n in dialog)
    base.report("plugin center: incompatible hint", shown, f"required {requires}, current {host}")
    dismiss = text(values, "dialog_button_dismiss").lower()
    button = next((n for n in dialog if n.text.lower() == dismiss), None)
    if button is not None:
        base.tap(serial, button)
    else:
        base.key(serial, "KEYCODE_BACK")
    after = base.dump(serial)
    switch = next((n for n in after if n.id == "sw" and abs(n.center[1] - switch.center[1]) < 20), None)
    return base.report("plugin center: still off after the hint", switch is not None and not switch.checked)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--plugin-apk")
    parser.add_argument("--values", default="values")
    parser.add_argument("--shots")
    parser.add_argument("--plugin-center", action="store_true")
    parser.add_argument("--requires-host", type=int, default=6641)
    parser.add_argument("--skip-explorer", action="store_true")
    args = parser.parse_args()
    serial, package, shots = args.serial, args.package, args.shots
    if shots:
        pathlib.Path(shots).mkdir(parents=True, exist_ok=True)

    if args.plugin_apk:
        base.report("setup: install plugin", base.adb(serial, "install", "-r", "-t", args.plugin_apk, timeout=300).returncode == 0)
    installed = PLUGIN in base.shell(serial, f"pm list packages {PLUGIN}")
    base.report("setup: plugin present", installed, f"versionCode {version_code(serial, PLUGIN)}, host {version_code(serial, package)}")
    # The plugin center turns the plugin off on a host older than its requiresHostVersion, and the state outlives a
    # reinstall; the file manager then shows the "not enabled" guidance instead of starting the viewer.
    prefs = base.shell(serial, f"run-as {package} sh -c 'cat shared_prefs/plugin_center_enable_state.xml'")
    stored = re.search(r'name="key_\$_enabled_plugin_\$_' + re.escape(PLUGIN) + r'" value="(\w+)"', prefs)
    print(f"     stored enable state {stored.group(1) if stored else 'none (default on)'}")

    root = wide.working_directory(serial, package)
    check_dir = f"{root}/{CHECK_DIR}"
    pending = no_system_dialog(serial)
    if not base.report("setup: no system dialog pending", not pending, ", ".join(pending) or "none"):
        print(f"{len(base.results) - 1} / {len(base.results)} PASS")
        return 1
    try:
        if not args.skip_explorer:
            print(f"     working directory {root}")
            with tempfile.TemporaryDirectory() as temp:
                local = pathlib.Path(temp) / CHECK_DIR
                local.mkdir()
                write_samples(local)
                # adb push turns a missing target into the folder itself, so the working directory (absent on a
                # fresh install) is created first to get <working directory>/p15check.
                base.shell(serial, f"rm -rf '{check_dir}'; mkdir -p '{root}'")
                pushed = base.adb(serial, "push", str(local), root, timeout=120).returncode == 0
            base.report("setup: push samples", pushed, f"{check_dir}: {', '.join(ROWS)}")
            base.report("setup: open p15check", open_check_dir(serial, package))
            if installed:
                check_installed(serial, package, shots)
            if args.plugin_apk:
                check_missing(serial, package, args.values, shots, args.plugin_apk)
            else:
                print("     missing: skipped (needs --plugin-apk to install the plugin again)")
        if args.plugin_center and installed:
            check_plugin_center(serial, package, args.values, shots, args.requires_host)
    finally:
        base.shell(serial, f"am force-stop {PLUGIN}")
        base.shell(serial, f"am force-stop {package}")
        base.shell(serial, f"rm -rf '{check_dir}' {base.DUMP} {base.SHOT}")

    failed = sum(1 for passed in base.results if not passed)
    print(f"{len(base.results) - failed} / {len(base.results)} PASS")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
