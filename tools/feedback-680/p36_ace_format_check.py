"""feedback-680 P36.3: "Beautify code" with the Ace editor plugin inside a real AutoJs6 host, as a person starts it.

Usage:
  py -3.12 -I -u tools/feedback-680/p36_ace_format_check.py SERIAL --label NAME --host-apk APK --plugin-apk APK
      [--uninstall-first] [--cases refused,python,applied,html,xml,svg] [--trigger menu|longpress] [--samples DIR]
      [--out DIR]

  --host-apk APK      the AutoJs6 APK to test (a 6.8.1 debug build, or the 6.8.0 release).
  --plugin-apk APK    the Ace editor plugin APK (2.51.0 with the P36 checks; html and xml need the P38 commits, svg
                      the P39 ones).
  --uninstall-first   uninstall AutoJs6 and the plugin before installing (emulators only; the data of a newer host
                      must not meet an older one).
  --samples DIR       the plugin's androidTest/assets/beautify-samples (default: the sibling plugin repository).

Cases (one file each, pushed to /sdcard/Scripts/p36-<case>.<ext>):
  refused   p36-03-refused-block-after-call.js: ext/beautify joins ") {" across a line break; the plugin refuses it.
  python    the plugin's ace-language-samples/sample.py: Python is not formatted any more.
  applied   p36-01-operators.js: formatted, "??=" and "|=" stay whole.
  html      p38-h01-page.html (feedback-680 P38): an HTML page is formatted (since P39 the editor highlights it as
            HTML; before, it showed as plain text).
  xml       p38-x01-layout.xml (feedback-680 P38): an Android layout is formatted.
  svg       p39-s01-icon.svg (feedback-680 P39): an SVG icon is formatted as XML (a plugin before P39 refuses it).

For each case the file is opened through EditIntentActivity (ACTION_EDIT), the editor must show the Ace engine
(the view ace_functions), and "Beautify code" is started from the menu (overflow > "Edit" > "Beautify code", English
or Chinese labels), or with --trigger longpress by a long press on that button (the host's
EditorView.beautifyOnLongClick; on a busy emulator the press can come out as a tap, which opens the function panel and
is reported as "the editor moved"). Recorded: the "Failed to format: ..." line of the host's global console in logcat
(GlobalConsole), screenshots before and 1 s / 2 s after (the toast is in one of them), and whether the code changed:
the host's Undo button becoming enabled, and the pixels of the code area (the toast sits over the function keys, below
it). Only the editor's own menu and buttons are pressed; system dialogs are never touched (the one-time "Viewing full
screen" hint is turned off with a setting instead). Emulators only. Output: DIR/<label>/<case>-before.png,
-after-1s.png, -after.png, -logcat.txt and result.txt.

zh-CN: feedback-680 P36.3 设备脚本: 在真实的 AutoJs6 宿主里用 Ace 编辑器插件 "格式化代码" (菜单 > "编辑" > "格式化代码",
或 --trigger longpress 长按函数按钮), 记录日志里的 "格式化失败: ..." 一行, 前后截图 (toast 在后两张之一里), 撤销按钮是否变为可用
与编辑区是否变化. 只按编辑器自己的菜单与按钮, 不点系统对话框; 只用于模拟器.
"""
import argparse
import re
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image, ImageChops

HOST = 'org.autojs.autojs6'
PLUGIN = 'io.github.supermonster003.autojs6.plugin.ace.editor'
EDIT_INTENT = f'{HOST}/org.autojs.autojs.external.open.EditIntentActivity'
HERE = Path(__file__).resolve().parent
DEFAULT_SAMPLES = HERE.parents[2] / 'AutoJs6-Plugin-Ace-Editor' / 'app' / 'src' / 'androidTest' / 'assets'
CASES = {
    'refused': ('beautify-samples/p36-03-refused-block-after-call.js', 'js'),
    'python': ('ace-language-samples/sample.py', 'py'),
    'applied': ('beautify-samples/p36-01-operators.js', 'js'),
    'html': ('beautify-samples/p38-h01-page.html', 'html'),
    'xml': ('beautify-samples/p38-x01-layout.xml', 'xml'),
    'svg': ('beautify-samples/p39-s01-icon.svg', 'svg'),
}


def adb(serial, *args, check=True, timeout=600, binary=False):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    if binary:
        return result.stdout
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def version_code(serial, package):
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {package}'))
    return match.group(1) if match else '-'


def install(serial, apk):
    out = adb(serial, 'install', '-r', '-t', '-d', str(apk), check=False)
    if 'Success' not in out:
        raise SystemExit(f'install {Path(apk).name} failed: {out.strip()[-200:]}')


def bring_host_to_front(serial):
    out = shell(serial, 'cmd package query-activities --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {HOST}')
    lines = [line.strip() for line in out.splitlines() if line.strip().startswith(f'{HOST}/') and 'leakcanary' not in line]
    shell(serial, f'am start -W -n {lines[-1]}' if lines else f'monkey -p {HOST} -c android.intent.category.LAUNCHER 1')
    time.sleep(4)


def focus_of(serial):
    found = re.findall(r'mCurrentFocus=\S+ \S+ (\S+?)\}', shell(serial, 'dumpsys window'))
    return found[-1] if found else '-'


def ui_dump(serial):
    shell(serial, 'uiautomator dump /data/local/tmp/p36-ui.xml')
    return shell(serial, 'cat /data/local/tmp/p36-ui.xml')


def bounds_of(xml, resource_id):
    match = re.search(r'resource-id="' + re.escape(resource_id) + r'"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    return tuple(map(int, match.groups())) if match else None


def enabled_of(xml, resource_id):
    match = re.search(r'resource-id="' + re.escape(resource_id) + r'"[^>]*?enabled="(true|false)"', xml)
    return match.group(1) == 'true' if match else None


def screenshot(serial, path):
    path.write_bytes(adb(serial, 'exec-out', 'screencap', '-p', binary=True))
    return Image.open(path).convert('RGB')


def node_center(xml, attribute, labels):
    for label in labels:
        match = re.search(attribute + r'="' + re.escape(label) + r'"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
        if match:
            left, top, right, bottom = map(int, match.groups())
            return (left + right) // 2, (top + bottom) // 2
    return None


def beautify_from_menu(serial):
    """The overflow menu > "Edit" > "Beautify code" (English or Chinese labels); False when an item was not found."""
    steps = (('content-desc', ('More options', '更多选项')), ('text', ('Edit', '编辑')),
             ('text', ('Beautify code', '格式化代码')))
    for attribute, labels in steps:
        point = None
        for _ in range(5):
            point = node_center(ui_dump(serial), attribute, labels)
            if point:
                break
            time.sleep(1)
        if not point:
            return False
        shell(serial, f'input tap {point[0]} {point[1]}')
        time.sleep(1.5 if labels[0] != 'Beautify code' else 0)
    return True


def long_press(serial, x, y):
    # "input motionevent" (API 30+) holds the finger for sure; "input swipe" in place can come out as a tap on a busy
    # emulator.
    sdk = int(shell(serial, 'getprop ro.build.version.sdk').strip() or 0)
    if sdk >= 30:
        shell(serial, f'input motionevent DOWN {x} {y}; sleep 1.5; input motionevent UP {x} {y}')
    else:
        shell(serial, f'input swipe {x} {y} {x} {y} 1500')


def run_case(serial, name, samples, out_dir, trigger):
    relative, extension = CASES[name]
    remote = f'/sdcard/Scripts/p36-{name}.{extension}'
    adb(serial, 'push', str(samples / relative), remote)
    shell(serial, f'am force-stop {HOST}')
    bring_host_to_front(serial)
    # Started while the launcher page still shows its splash, the editor can stay under the splash window.
    time.sleep(8)
    shell(serial, f'am start -W -a android.intent.action.EDIT -d file://{remote} -t text/plain -n {EDIT_INTENT}')
    # The editor is ready when it has the focus and the function button stays where it is (the window leaves full
    # screen and the toolbar settles in the first seconds).
    deadline = time.time() + 120
    button = previous = xml = None
    while time.time() < deadline:
        time.sleep(3)
        xml = ui_dump(serial)
        current = bounds_of(xml, f'{HOST}:id/ace_functions')
        if current and current[2] > current[0] and current == previous and 'EditActivity' in focus_of(serial):
            button = current
            break
        previous = current
    if not button:
        return {'case': name, 'engine': 'not Ace (no settled ace_functions view)', 'focus': focus_of(serial)}
    # The page highlights the code after its language mode has loaded.
    time.sleep(8)
    xml = ui_dump(serial)
    undo_before = enabled_of(xml, f'{HOST}:id/undo')
    shell(serial, 'logcat -c')
    before = screenshot(serial, out_dir / f'{name}-before.png')
    if trigger == 'menu':
        if not beautify_from_menu(serial):
            return {'case': name, 'engine': 'Ace', 'error': 'no "Edit" > "Beautify code" in the menu'}
    else:
        long_press(serial, (button[0] + button[2]) // 2, (button[1] + button[3]) // 2)
    time.sleep(1.0)
    screenshot(serial, out_dir / f'{name}-after-1s.png')
    time.sleep(1.0)
    after = screenshot(serial, out_dir / f'{name}-after.png')
    time.sleep(1)
    xml = ui_dump(serial)
    undo_after = enabled_of(xml, f'{HOST}:id/undo')
    log = shell(serial, 'logcat -d -v brief')
    (out_dir / f'{name}-logcat.txt').write_text(log, encoding='utf-8')
    if bounds_of(xml, f'{HOST}:id/ace_functions') != button or 'EditActivity' not in focus_of(serial):
        # A long press taken as a tap opens the function panel, which moves the button up.
        return {'case': name, 'engine': 'Ace', 'error': 'the editor moved or lost the focus', 'focus': focus_of(serial)}
    lines = [line for line in log.splitlines() if 'GlobalConsole' in line and ('Failed to format' in line or '格式化失败' in line)]
    # The code: below the toolbar and the file name row, above the function keys (the toast sits over the keys).
    width, height = before.size
    box = (0, int(height * 0.15), width, button[1] - 4)
    diff = ImageChops.difference(before.crop(box), after.crop(box)).getbbox()
    # The blinking cursor alone changes a strip a few pixels wide.
    changed = diff is not None and diff[2] - diff[0] > 8
    return {
        'case': name,
        'engine': 'Ace',
        'console': lines[0].split(':', 1)[1].strip() if lines else '-',
        'detail': [line.split(':', 1)[1].strip() for line in log.splitlines()
                   if 'GlobalConsole' in line and ('Beautify failed' in line or 'the result' in line or 'formatting is' in line)][:3],
        'undo_enabled': f'{undo_before} -> {undo_after}',
        'code_area_changed': changed,
        'code_area_diff': diff,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--label', required=True)
    parser.add_argument('--host-apk', required=True)
    parser.add_argument('--plugin-apk', required=True)
    parser.add_argument('--uninstall-first', action='store_true')
    parser.add_argument('--cases', default='refused,python,applied')
    parser.add_argument('--trigger', choices=('menu', 'longpress'), default='menu')
    parser.add_argument('--samples', default=str(DEFAULT_SAMPLES))
    parser.add_argument('--out', default=str(HERE / 'p36-out'))
    args = parser.parse_args()
    if not args.serial.startswith('emulator-'):
        raise SystemExit('emulators only')
    out_dir = Path(args.out) / args.label
    out_dir.mkdir(parents=True, exist_ok=True)
    if args.uninstall_first:
        for package in (PLUGIN, HOST):
            shell(args.serial, f'pm uninstall {package}')
    install(args.serial, args.host_apk)
    install(args.serial, args.plugin_apk)
    shell(args.serial, f'appops set {HOST} MANAGE_EXTERNAL_STORAGE allow')
    shell(args.serial, f'pm grant {HOST} android.permission.POST_NOTIFICATIONS')
    shell(args.serial, 'mkdir -p /sdcard/Scripts')
    # The editor is full screen; the system's one-time "Viewing full screen" hint would take the first touch.
    shell(args.serial, 'settings put secure immersive_mode_confirmations confirmed')
    # The first start after installing sets things up (and may open more than one page); let it finish once.
    bring_host_to_front(args.serial)
    time.sleep(10)
    header = (f"host {HOST} {version_code(args.serial, HOST)}, plugin {version_code(args.serial, PLUGIN)}, "
              f"sdk {shell(args.serial, 'getprop ro.build.version.sdk').strip()}")
    print(header, flush=True)
    results = [header]
    for name in args.cases.split(','):
        result = run_case(args.serial, name, Path(args.samples), out_dir, args.trigger)
        print(result, flush=True)
        results.append(repr(result))
    shell(args.serial, f'am force-stop {HOST}')
    for name in args.cases.split(','):
        shell(args.serial, f'rm -f /sdcard/Scripts/p36-{name}.*')
    shell(args.serial, 'rm -f /data/local/tmp/p36-ui.xml')
    (out_dir / 'result.txt').write_text('\n'.join(results) + '\n', encoding='utf-8')


if __name__ == '__main__':
    sys.exit(main())
