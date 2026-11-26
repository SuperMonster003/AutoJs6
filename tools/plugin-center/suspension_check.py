"""Plugin Center and a plugin the system will not let the host bind (docs/issues/ROADMAP.md P25, D24 / D25 / D30).

Usage:
  py -3.12 -I tools/plugin-center/suspension_check.py SERIAL [--cases hint,suspended,restored]
      [--no-reset] [--shots DIR]

Needs a root adb shell (adb root) on an emulator: an IntentFirewall rule blocks the MCP Server plugin's services, as
association start restrictions do (vivo, ColorOS), so bindService throws a SecurityException. The host and the
official MCP Server plugin must be installed with the same certificate.

A binding the system refuses without an exception (bindService returns false: Flyme, and ColorOS for a plugin that is
not running; D29 / T123) cannot be set up on an emulator: stock Android returns false only for a service it cannot
resolve, and the host resolves the plugin's service right before it binds (AidlPluginHost.probe), so a disabled service
fails as "No plugin service found" first (tried on AVD_API_33 with pm disable after Plugin Center had listed the plugin,
2026-11-26). D29 is covered by PluginBindBlockedHintTest and PluginSuspensionReasonTest, and on a Meizu device by the
check P25.6 of the roadmap. Drives the host's UI with adb input and
uiautomator dumps (no system dialog is touched); the helpers come from tools/mcp-server-issue3/drawer_hint_check.py,
and the expected texts from this repository's string resources for the device locale.

Cases (each prints one PASS / FAIL line with the key values):
  hint       D24: switching the blocked official plugin on in Plugin Center fails with the system's own message and
             the localized hint (not the generic "Please make sure the plugin declares <uses-permission .../>"), and
             "Go to settings" opens the plugin's background settings (D30: the app info page on a system other than
             Flyme). The failed enabling is the user's own off: no suspension line.
  suspended  D25: with the plugin enabled, the drawer's MCP Server switch fails; after a pull on the list (its next
             load) Plugin Center shows the plugin off with the line "Switched off for now: connection blocked by the
             system", a tap on it explains why (system message, hint, "Go to settings"), the line is still there after
             the host was restarted, and the narrow cells of the other display modes show the warning icon instead
             (2 columns in portrait, 4 in landscape) while the wide cells (a stored split mode, laid out as one
             column; 2 columns in landscape) show the line. Screenshots of every mode with --shots.
  restored   D25: after the rule is removed, switching the plugin on succeeds and the line is gone, also after a restart.

Unless --no-reset is given, the host's data is cleared first (pm clear). The rule is always removed, the display
settings, animation scales and rotation are restored, and the host is force-stopped at the end.
"""
import argparse
import base64
import os
import re
import sys
import time
import xml.etree.ElementTree as ET

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
sys.path.insert(0, os.path.join(ROOT, 'tools', 'mcp-server-issue3'))
import drawer_hint_check as base  # noqa: E402

HOST, PLUGIN = base.HOST, base.PLUGIN
TITLE = 'MCP Server'
IFW = '/data/system/ifw/p25-check.xml'
IFW_RULE = base.IFW_RULE
PREFS_DIR, PREFS = base.PREFS_DIR, base.PREFS
ALL_CASES = ['hint', 'suspended', 'restored']
NAMES = ['text_mcp_server', 'text_plugins', 'text_file', 'text_go_to_settings', 'error_failed_to_enable_the_plugin',
         'hint_plugin_bind_blocked_by_system', 'text_plugin_suspended_connection_blocked', 'text_plugin_suspended_unreachable',
         'text_plugin_suspended_title', 'text_plugin_suspended_explanation', 'prompt_mcp_server_bind_blocked']
GENERIC = 'Please make sure the plugin declares'
DISPLAY_MODE, COLUMNS_PORTRAIT, COLUMNS_LANDSCAPE = 'key_$_plugin_center_display_mode', 'key_$_plugin_center_columns_portrait', 'key_$_plugin_center_columns_landscape'
PANES_PORTRAIT, PANE_COLUMNS_PORTRAIT = 'key_$_plugin_center_panes_portrait', 'key_$_plugin_center_pane_columns_portrait'
DISPLAY_KEYS = [DISPLAY_MODE, COLUMNS_PORTRAIT, COLUMNS_LANDSCAPE, PANES_PORTRAIT, PANE_COLUMNS_PORTRAIT,
                'key_$_plugin_center_panes_landscape', 'key_$_plugin_center_pane_columns_landscape']
TILED, SPLIT = 'key_$_explorer_display_mode_tiled', 'key_$_explorer_display_mode_split'


def columns(n):
    return 'string', f'key_$_explorer_columns_{n}'


def load_strings(locale):
    found = {}
    for d in reversed(base.locale_dirs(locale)):
        for source in ('app/src/main/res', 'app/src/app/res'):
            folder = os.path.join(ROOT, source, d)
            if not os.path.isdir(folder):
                continue
            for name in sorted(os.listdir(folder)):
                if name.startswith('strings') and name.endswith('.xml'):
                    for node in ET.parse(os.path.join(folder, name)).getroot().iter('string'):
                        if node.get('name') in NAMES:
                            found[node.get('name')] = base.unescape(''.join(node.itertext()))
    return found


def fmt(text, *args):
    return re.sub(r'%(\d)\$s', lambda m: args[int(m.group(1)) - 1], text)


def contains(haystack, needle):
    return base.norm(needle) in base.norm(haystack)


def shell(serial, command, timeout=60):
    return base.shell(serial, command, timeout)


def dump(serial):
    return base.dump(serial)


def dialog(nodes):
    d = base.dialog(nodes)
    if d is not None:
        d['title'] = next((n.text for n in nodes if n.rid == 'md_title'), '')
    return d


def set_prefs(serial, values):
    """Writes [values] (name -> (type, value), None removes) into the host's default preferences (root, host stopped)."""
    data = f'/data/data/{HOST}'
    owner, label = shell(serial, f'stat -c %u:%g {data}').strip(), shell(serial, f'stat -c %C {data}').strip()
    xml = shell(serial, f'cat {PREFS} 2>/dev/null')
    lines = [line for line in xml.splitlines() if not any(f'name="{k}"' in line for k in values)]
    if '<map />' in xml:
        lines = [line for line in lines if '<map />' not in line] + ['<map>', '</map>']
    if not any(line.strip() == '<map>' for line in lines):
        lines = ["<?xml version='1.0' encoding='utf-8' standalone='yes' ?>", '<map>', '</map>']
    at = next(i for i, line in enumerate(lines) if line.strip() == '<map>')
    for k, v in values.items():
        if v is None:
            continue
        kind, value = v
        lines.insert(at + 1, f'    <string name="{k}">{value}</string>' if kind == 'string' else f'    <{kind} name="{k}" value="{value}" />')
    b64 = base64.b64encode(''.join(line + chr(10) for line in lines).encode('utf-8')).decode('ascii')
    shell(serial, f'mkdir -p {PREFS_DIR} && echo {b64} | base64 -d > {PREFS} && chown -R {owner} {PREFS_DIR} '
                  f'&& chmod 771 {PREFS_DIR} && chmod 660 {PREFS} && chcon -R {label} {PREFS_DIR}')


def block(serial, on):
    if on:
        base.adb(serial, 'shell', f'cat > {IFW}', stdin=IFW_RULE.encode())
        shell(serial, f'chown system:system {IFW}; chmod 600 {IFW}')
        time.sleep(2)
        for p in base.plugin_pids(serial):
            shell(serial, f'kill {p}')
    else:
        shell(serial, f'rm -f {IFW}')
    time.sleep(2)


def restart_host(serial):
    shell(serial, f'am force-stop {HOST}')
    time.sleep(1)
    base.launch_host(serial)


class Center:
    """The MCP Server row of the "Plugins" tab (Plugin Center)."""

    def __init__(self, serial, s):
        self.serial, self.s = serial, s

    def open(self):
        base.back_to_main(self.serial)
        if not base.open_tab(self.serial, self.s['text_plugins']):
            return False
        return bool(base.wait_for(lambda: any(n.rid == 'title' and n.pkg == HOST for n in dump(self.serial)), 90, 2))

    def row(self, nodes=None, scroll=True):
        """Title, switch, reason line and warning icon of the row; scrolls it into view."""
        for _ in range(10 if scroll else 1):
            nodes = nodes or dump(self.serial)
            if nodes:
                titles = [n for n in nodes if n.rid == 'title' and n.text == TITLE and n.pkg == HOST and n.box[0] > 20]
                if titles:
                    t = titles[0]
                    cell = self._cell(nodes, t)
                    inside = [n for n in nodes if cell[0] <= n.center[0] <= cell[2] and cell[1] <= n.center[1] <= cell[3]]
                    sw = next((n for n in inside if n.rid == 'sw'), None)
                    line = next((n for n in inside if n.rid == 'download_status_text'), None)
                    icon = next((n for n in inside if n.desc.startswith(TITLE + ':')), None)
                    # A narrow cell (below 260dp) has no switch (its action is in "More"); a wide cell low on the screen
                    # may not show its switch yet.
                    if sw is not None or icon is not None or t.box[3] < max(n.box[3] for n in nodes) * 3 // 5:
                        return {'title': t, 'switch': sw, 'checked': sw.checked if sw is not None else None, 'line': line, 'icon': icon}
            if not scroll:
                return None
            if nodes:
                w, h = max(n.box[2] for n in nodes), max(n.box[3] for n in nodes)
                shell(self.serial, f'input swipe {w // 2} {h * 3 // 4} {w // 2} {h * 9 // 20} 500')
                time.sleep(1.2)
            nodes = None
        return None

    def lift(self, r):
        """Drags the list up, without a fling (a pause before lifting), until the row's title is in the upper third:
        a wide cell low on the screen shows its switch with the reason line below it cut off (a cell with an update
        line, in landscape)."""
        nodes = dump(self.serial)
        if not nodes or r is None:
            return r
        w, h = max(n.box[2] for n in nodes), max(n.box[3] for n in nodes)
        d = r['title'].box[1] - h // 3
        if d < 40:
            return r
        x, y = w // 2, h * 4 // 5
        moves = '; '.join(f'input motionevent MOVE {x} {y - d * i // 5}' for i in range(1, 6))
        shell(self.serial, f'input motionevent DOWN {x} {y}; {moves}; sleep 0.5; input motionevent UP {x} {y - d}')
        time.sleep(1)
        return self.row(scroll=False) or r

    @staticmethod
    def _cell(nodes, title):
        """The part of the list cell holding [title] right of the plugin icon: from the title's left edge to the next title
        of the same grid row, and from the title's top down to the next title of the same column (the switch, the reason
        line and the state icon are all there; the switch of the cell on the left is not)."""
        x1, y1, x2, y2 = title.box
        below = [n.box[1] for n in nodes if n.rid == 'title' and n is not title and abs(n.box[0] - x1) < 40 and n.box[1] > y2]
        bottom = min(below) - 10 if below else 10 ** 5
        right = min([n.box[0] for n in nodes if n.rid == 'title' and n.box[0] > x2 and abs(n.box[1] - y1) < 80] or [10 ** 5]) - 10
        return x1 - 20, y1 - 60, right, bottom

    def refresh_until(self, pred, timeout=60):
        """Pulls the list down to load it again until [pred] holds for the row (the list binds to the plugins only when
        it loads: a failure elsewhere, such as the drawer's, suspends the plugin at the next load). One pull at a time:
        a pull during the reload may land as a tap on an item, whose details dialog is closed before the next pull."""
        deadline = time.time() + timeout
        while time.time() < deadline:
            nodes = dump(self.serial)
            if nodes and dialog(nodes) is not None:
                shell(self.serial, 'input keyevent KEYCODE_BACK')
                time.sleep(1)
                nodes = dump(self.serial)
            if nodes:
                w, h = max(n.box[2] for n in nodes), max(n.box[3] for n in nodes)
                shell(self.serial, f'input swipe {w // 2} {h * 2 // 5} {w // 2} {h * 4 // 5} 400')
            r = self.wait(pred, max(1, min(15, int(deadline - time.time()))))
            if r:
                return r
        return None

    def wait(self, pred, timeout=30):
        return base.wait_for(lambda: (lambda r: r if r and pred(r) else None)(self.row(scroll=False) or self.row()), timeout, 1)

    def switch_to(self, on):
        r = self.row()
        if r is None:
            return None
        if r['checked'] != on:
            base.tap(self.serial, r['switch'])
        return r


def check_hint_text(s, content):
    hint = fmt(s['hint_plugin_bind_blocked_by_system'], TITLE, TITLE)
    return {
        'system message': 'java.lang.SecurityException' in content,
        'hint': contains(content, hint),
        'no generic text': GENERIC not in content,
    }


def open_settings_button(serial, button):
    base.tap(serial, button)
    time.sleep(3)
    act = base.top_activity(serial)
    shell(serial, 'input keyevent KEYCODE_BACK')
    time.sleep(2)
    return act


def case_hint(serial, center, s, shots):
    if not center.open():
        return 'FAIL', 'Plugins tab not found'
    # Enabled and reachable first.
    if center.switch_to(True) is None:
        return 'FAIL', 'MCP Server row not found in Plugin Center'
    if not center.wait(lambda r: r['checked']):
        return 'FAIL', 'MCP Server could not be switched on without the rule'
    block(serial, True)
    r = center.wait(lambda r: True)
    if r['checked']:
        base.tap(serial, r['switch'])
        center.wait(lambda r: not r['checked'], 20)
    center.switch_to(True)
    d = base.wait_for(lambda: dialog(dump(serial)), 30, 1)
    base.shot(serial, shots, 'hint-dialog')
    if not d:
        return 'FAIL', 'no dialog after switching the blocked plugin on'
    checks = check_hint_text(s, d['content'])
    checks['title'] = base.norm(d['title']) == base.norm(s['error_failed_to_enable_the_plugin'])
    checks['go to settings'] = d['positive'] is not None and base.norm(d['positive'].text) == base.norm(s['text_go_to_settings'])
    act = open_settings_button(serial, d['positive']) if checks['go to settings'] else '-'
    checks['app info page'] = 'settings' in act.lower()
    after = center.row() or {}
    checks['no suspension line'] = after.get('line') is None or not after['line'].text
    bad = [k for k, v in checks.items() if not v]
    return ('PASS' if not bad else 'FAIL'), (f"dialog \"{base.short(d['content'], 110)}\", go to settings -> {act}, switch after "
                                             f"{after.get('checked')}" + (f"; failed: {bad}" if bad else ''))


def suspension_line_ok(s, r):
    return r is not None and not r['checked'] and r['line'] is not None and base.norm(r['line'].text) == base.norm(s['text_plugin_suspended_connection_blocked'])


def suspension_icon_ok(s, r):
    return (r is not None and not r['checked'] and r['icon'] is not None
            and base.norm(r['icon'].desc) == base.norm(f"{TITLE}: {s['text_plugin_suspended_connection_blocked']}"))


def show_mode(serial, center, s, shots, name, values, landscape=False):
    """Restarts the host with only [values] of the display settings set and returns the MCP Server row."""
    shell(serial, f'am force-stop {HOST}')
    set_prefs(serial, {k: values.get(k) for k in DISPLAY_KEYS})
    if landscape:
        shell(serial, 'settings put system accelerometer_rotation 0; settings put system user_rotation 1')
    base.launch_host(serial)
    center.open()
    r = center.row()
    if landscape and r is not None and r['line'] is None and r['icon'] is None:
        r = center.lift(r)
    base.shot(serial, shots, f'suspended-{name}')
    if landscape:
        shell(serial, 'settings put system user_rotation 0')
        time.sleep(2)
    return r


def case_suspended(serial, center, s, shots):
    block(serial, False)
    if not center.open():
        return 'FAIL', 'Plugins tab not found'
    if center.switch_to(True) is None or not center.wait(lambda r: r['checked']):
        return 'FAIL', 'MCP Server could not be switched on without the rule'
    block(serial, True)
    # The drawer's switch fails with the system's block.
    base.open_tab(serial, s['text_file'])
    drawer = base.Drawer(serial, {'text_mcp_server': s['text_mcp_server']})
    dr = drawer.open()
    if not dr or not dr['switch']:
        return 'FAIL', 'MCP Server item not found in the drawer'
    if not dr['checked']:
        base.tap(serial, dr['switch'])
    d = base.wait_for(lambda: dialog(dump(serial)), 30, 1)
    drawer_text = base.short(d['content'], 60) if d else '-'
    if d and d['negative'] is not None:
        base.tap(serial, d['negative'])
    elif d:
        shell(serial, 'input keyevent KEYCODE_BACK')
    time.sleep(1)
    drawer.close()
    center.open()
    # The switch stays on until the list loads again (pull down, or the next start of the host).
    before = center.row() or {}
    r = center.refresh_until(lambda r: suspension_line_ok(s, r), 60)
    base.shot(serial, shots, 'suspended-single')
    checks = {'line': bool(r)}
    # Read from the row found: another look may scroll the list under the line about to be tapped.
    now = r or center.row(scroll=False) or {}
    detail = f"drawer dialog \"{drawer_text}\", switch before the pull {before.get('checked')}, line \"{now['line'].text if now.get('line') is not None else ''}\""
    if r:
        base.tap(serial, r['line'])
        sd = base.wait_for(lambda: dialog(dump(serial)), 10, 1)
        base.shot(serial, shots, 'suspended-dialog')
        if sd:
            checks.update(check_hint_text(s, sd['content']))
            checks['dialog title'] = base.norm(sd['title']) == base.norm(s['text_plugin_suspended_title'])
            checks['explanation'] = contains(sd['content'], fmt(s['text_plugin_suspended_explanation'], TITLE))
            checks['go to settings'] = sd['positive'] is not None and base.norm(sd['positive'].text) == base.norm(s['text_go_to_settings'])
            if sd['negative'] is not None:
                base.tap(serial, sd['negative'])
                time.sleep(1)
        else:
            checks['dialog'] = False
    restart_host(serial)
    center.open()
    checks['after restart'] = bool(center.wait(lambda r: suspension_line_ok(s, r), 40))
    # The other display modes. A fixed count keeps 180dp per column (a phone in portrait: at most 2, narrow cells below
    # 260dp show the icon); the plugin lists show no panes yet, a stored split mode is laid out tiled (docs/multi-column
    # T18), here with the automatic single column.
    mode = ('string', TILED)
    tiled2 = show_mode(serial, center, s, shots, 'tiled-2-portrait', {DISPLAY_MODE: mode, COLUMNS_PORTRAIT: columns(2)})
    checks['portrait 2 columns: icon'] = suspension_icon_ok(s, tiled2)
    split2 = show_mode(serial, center, s, shots, 'split-2-portrait', {
        DISPLAY_MODE: ('string', SPLIT), PANES_PORTRAIT: ('int', 2), PANE_COLUMNS_PORTRAIT: columns(1)})
    checks['stored split mode: line'] = suspension_line_ok(s, split2)
    wide2 = show_mode(serial, center, s, shots, 'tiled-2-landscape', {DISPLAY_MODE: mode, COLUMNS_LANDSCAPE: columns(2)}, landscape=True)
    checks['landscape 2 columns: line'] = suspension_line_ok(s, wide2)
    narrow4 = show_mode(serial, center, s, shots, 'tiled-4-landscape', {DISPLAY_MODE: mode, COLUMNS_LANDSCAPE: columns(4)}, landscape=True)
    checks['landscape 4 columns: icon'] = suspension_icon_ok(s, narrow4)
    shell(serial, f'am force-stop {HOST}')
    set_prefs(serial, {k: None for k in DISPLAY_KEYS})
    base.launch_host(serial)
    bad = [k for k, v in checks.items() if not v]
    return ('PASS' if not bad else 'FAIL'), detail + (f"; failed: {bad}" if bad else f"; {len(checks)} checks")


def case_restored(serial, center, s, shots):
    block(serial, False)
    if not center.open():
        return 'FAIL', 'Plugins tab not found'
    if center.switch_to(True) is None:
        return 'FAIL', 'MCP Server row not found in Plugin Center'
    r = center.wait(lambda r: r['checked'] and (r['line'] is None or not r['line'].text), 40)
    base.shot(serial, shots, 'restored')
    restart_host(serial)
    center.open()
    again = center.wait(lambda r: r['checked'] and (r['line'] is None or not r['line'].text) and r['icon'] is None, 40)
    d = dialog(dump(serial))
    ok = bool(r) and bool(again) and d is None
    return ('PASS' if ok else 'FAIL'), f"switched on without the line: {bool(r)}, after restart: {bool(again)}" + (f", dialog \"{base.short(d['content'])}\"" if d else '')


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--cases', default=','.join(ALL_CASES))
    parser.add_argument('--no-reset', action='store_true')
    parser.add_argument('--shots', default='')
    args = parser.parse_args()
    serial = args.serial
    cases = [c for c in args.cases.split(',') if c]
    unknown = [c for c in cases if c not in ALL_CASES]
    if unknown:
        parser.error(f'unknown cases: {unknown}')
    if args.shots:
        os.makedirs(args.shots, exist_ok=True)
    if not base.is_root(serial):
        print('root: FAIL, needs a root adb shell (adb root) for the IntentFirewall rule')
        return 2

    def version(pkg):
        out = shell(serial, f'dumpsys package {pkg}')
        code, name = re.search(r'versionCode=(\d+)', out), re.search(r'versionName=(\S+)', out)
        return f"{name.group(1) if name else '?'} ({code.group(1) if code else '?'})"

    locale = shell(serial, 'getprop persist.sys.locale').strip() or shell(serial, 'getprop ro.product.locale').strip() or 'en-US'
    strings = load_strings(locale)
    missing = [n for n in NAMES if n not in strings]
    print(f"device {serial}: API {shell(serial, 'getprop ro.build.version.sdk').strip()}, locale {locale}, host "
          f"{version(HOST)}, MCP Server {version(PLUGIN)}")
    if missing:
        print(f'strings: FAIL, missing in the repository resources: {missing}')
        return 2

    scales = {k: shell(serial, f'settings get global {k}').strip() for k in base.ANIMATION_SCALES}
    rotation = {k: shell(serial, f'settings get system {k}').strip() for k in ('accelerometer_rotation', 'user_rotation')}
    for k in base.ANIMATION_SCALES:
        shell(serial, f'settings put global {k} 0')
    shell(serial, f'rm -f {IFW}')
    shell(serial, f'am force-stop {HOST}')
    if not args.no_reset:
        shell(serial, f'pm clear {HOST}')
        shell(serial, f'pm grant {HOST} android.permission.POST_NOTIFICATIONS')
    print(f'welcome hint: {base.skip_welcome(serial)}')
    base.launch_host(serial)
    center = Center(serial, strings)
    results = []
    try:
        for name in cases:
            try:
                verdict, detail = globals()[f'case_{name}'](serial, center, strings, args.shots)
            except Exception as e:  # noqa: BLE001 - one broken case must not hide the others
                verdict, detail = 'FAIL', f'error {type(e).__name__}: {e}'
            results.append(verdict)
            print(f'{name}: {verdict}, {detail}')
            if not base.top_activity(serial).startswith(HOST + '/'):
                base.launch_host(serial)
    finally:
        shell(serial, f'rm -f {IFW} {base.DUMP}')
        shell(serial, f'am force-stop {HOST}')
        set_prefs(serial, {k: None for k in DISPLAY_KEYS})
        for k, v in scales.items():
            shell(serial, f'settings delete global {k}' if v in ('', 'null') else f'settings put global {k} {v}')
        for k, v in rotation.items():
            if v not in ('', 'null'):
                shell(serial, f'settings put system {k} {v}')
    print(f"summary: {results.count('PASS')} PASS, {results.count('FAIL')} FAIL")
    return 0 if 'FAIL' not in results else 1


if __name__ == '__main__':
    sys.exit(main())
