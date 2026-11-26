"""MCP Server issue #3 (issues P20): what the home drawer's MCP Server switch shows on an emulator.

Usage:
  py -3.12 -I tools/mcp-server-issue3/drawer_hint_check.py SERIAL [--cases normal,settings,disabled,stopped,blocked]
      [--no-reset] [--shots DIR] [--expect-wake] [--system-blocked [--settings-activity TEXT]]

Drives the host's own UI with adb input and uiautomator dumps (emulators only: no system dialog is touched), so it
works the same on a release host (6.8.0) and a debug build. The expected texts come from this repository's string
resources for the device locale (app/src/main/res and app/src/app/res), so the checks describe the current source.

Cases (each prints one PASS / FAIL / SKIP line with the key values):
  normal    the switch starts the server: switch on, subtitle http://127.0.0.1:<port>/mcp; then turned off.
  settings  long-pressing the MCP Server item opens the plugin's own settings page (an official plugin that was never
            toggled in Plugin Center has no saved record; 6.8.0 opened the generic plugin settings page instead).
  disabled  with the plugin switched off in Plugin Center, the switch asks to enable it; "Enable plugin" starts it.
  stopped   after am force-stop of the plugin, the switch asks to activate it; "Activate" starts it.
  blocked   (needs root) an IntentFirewall rule blocks the plugin's services, as association start restrictions do:
            the switch fails with the "blocked by the system" dialog (naming vivo, ColorOS and Flyme) and its
            "Go to settings" button, the subtitle names the blocked connection, and the button opens the plugin's app
            info page. The rule is removed afterwards and the plugin is enabled and started once more.
            The line also reports how often the host woke the plugin and bound it once more before the dialog (log tag
            PluginAutoWake, from 6.8.1; a SecurityException wakes once per tap, docs/issues/ROADMAP.md D26 / T101);
            with --expect-wake exactly one wake and one refusal are part of the verdict.
            With --system-blocked the device's own settings block the plugin instead (no root and no rule, e.g. Flyme's
            "Phone Manager > Permission management > Background management" at its default "Smart background"; the
            plugin must have been started once): the plugin process is ended with am kill, the button must open an
            activity containing --settings-activity (default "settings", e.g. SmartBGActivity on Flyme), and nothing
            is restored afterwards (allow the plugin in those settings, then turn the switch on yourself).

Unless --no-reset is given, the host's data is cleared first (pm clear), as after a fresh install. The host is
force-stopped at the end. The three animation scales are set to 0 for the run (uiautomator waits for an idle screen)
and restored at the end. With root, the home welcome hint is marked as done before the host starts: 6.8.0 redraws the
home screen continuously while it shows (fixed in 6.8.1), so on a software-rendered emulator the screen never becomes
idle, every dump times out and System UI stops responding. Installs nothing; prints no endpoints beyond the local MCP
address shown in the drawer.
"""
import argparse
import base64
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

HOST = 'org.autojs.autojs6'
PLUGIN = 'io.github.supermonster003.autojs6.plugin.mcp.server'
DUMP = '/data/local/tmp/mcp3-ui.xml'
ANIMATION_SCALES = ('window_animation_scale', 'transition_animation_scale', 'animator_duration_scale')
IFW = '/data/system/ifw/mcp3-check.xml'
IFW_RULE = f"""<rules>
  <service block="true" log="true">
    <component-filter name="{PLUGIN}/.McpServerPluginService" />
    <component-filter name="{PLUGIN}/.McpServerPluginInfoService" />
  </service>
</rules>
"""
PREFS_DIR = f'/data/data/{HOST}/shared_prefs'
PREFS = f'{PREFS_DIR}/{HOST}_preferences.xml'
WELCOME_KEY = 'key_$_setup_wizard_welcome_done'
ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
ALL_CASES = ['normal', 'settings', 'disabled', 'stopped', 'blocked']
NAMES = ['text_mcp_server', 'prompt_mcp_server_enable', 'text_enable_plugin', 'prompt_mcp_server_activate',
         'dialog_button_activate', 'prompt_mcp_server_bind_blocked', 'mcp_server_state_bind_blocked',
         'text_go_to_settings', 'prompt_mcp_server_failed', 'mcp_server_state_failed', 'text_file', 'text_plugins']


def adb(serial, *args, check=False, timeout=60, stdin=None):
    r = subprocess.run(['adb', '-s', serial, *args], input=stdin, capture_output=True, timeout=timeout)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {r.stderr.decode('utf-8', 'replace').strip()}")
    return r.stdout.decode('utf-8', 'replace')


def shell(serial, command, timeout=60):
    return adb(serial, 'shell', command, timeout=timeout)


def wait_for(fn, timeout, interval=0.5):
    until = time.monotonic() + timeout
    while True:
        value = fn()
        if value or time.monotonic() >= until:
            return value
        time.sleep(interval)


# ---- strings ----

def unescape(text):
    text = text.strip()
    if len(text) >= 2 and text[0] == '"' and text[-1] == '"':
        text = text[1:-1]
    out, i = [], 0
    while i < len(text):
        c = text[i]
        if c == '\\' and i + 1 < len(text):
            n = text[i + 1]
            out.append({'n': '\n', 't': '\t'}.get(n, n))
            i += 2
            continue
        out.append(c)
        i += 1
    return ''.join(out)


def locale_dirs(locale):
    lang, _, region = locale.replace('_', '-').partition('-')
    region = region.split('-')[-1] if region else ''
    dirs = []
    if lang == 'zh':
        dirs.append({'HK': 'values-zh-rHK', 'MO': 'values-zh-rHK', 'TW': 'values-zh-rTW'}.get(region.upper(), 'values-zh'))
    elif lang and lang != 'en':
        dirs.append(f'values-{lang}')
    elif lang == 'en':
        dirs.append('values-en')
    dirs.append('values')
    return dirs


def load_strings(locale):
    found = {}
    for d in reversed(locale_dirs(locale)):
        for source in ('app/src/main/res', 'app/src/app/res'):
            base = os.path.join(ROOT, source, d)
            if not os.path.isdir(base):
                continue
            for name in sorted(os.listdir(base)):
                if not (name.startswith('strings') and name.endswith('.xml')):
                    continue
                for node in ET.parse(os.path.join(base, name)).getroot().iter('string'):
                    if node.get('name') in NAMES:
                        found[node.get('name')] = unescape(''.join(node.itertext()))
    return found


def norm(text):
    return re.sub(r'\s+', ' ', text or '').strip().casefold()


# ---- UI ----

class Node:
    def __init__(self, e):
        self.text = e.get('text') or ''
        self.desc = e.get('content-desc') or ''
        self.rid = (e.get('resource-id') or '').split('/')[-1]
        self.cls = e.get('class') or ''
        self.pkg = e.get('package') or ''
        self.checked = e.get('checked') == 'true'
        x1, y1, x2, y2 = (int(v) for v in re.findall(r'\d+', e.get('bounds') or '[0,0][0,0]'))
        self.box = (x1, y1, x2, y2)

    @property
    def center(self):
        x1, y1, x2, y2 = self.box
        return (x1 + x2) // 2, (y1 + y2) // 2


def walk(e, in_menu, out):
    """The nodes in document order; in_menu marks the drawer list and everything in it."""
    for c in e.findall('node'):
        n = Node(c)
        n.in_menu = in_menu or (n.rid == 'drawer_menu' and n.pkg == HOST)
        out.append(n)
        walk(c, n.in_menu, out)
    return out


def dump(serial):
    for _ in range(6):
        try:
            out = shell(serial, f'uiautomator dump {DUMP}', timeout=40)
        except subprocess.TimeoutExpired:  # no idle state yet (e.g. a list still loading with a progress bar)
            try:  # the device side keeps waiting and would hold up the next dump
                shell(serial, 'pkill -f "uiautomator dump"', timeout=20)
            except subprocess.TimeoutExpired:
                pass
            continue
        if 'dumped to' in out:
            xml = adb(serial, 'exec-out', 'cat', DUMP)
            try:
                nodes = walk(ET.fromstring(xml), False, [])
            except ET.ParseError:
                nodes = None
            if nodes is not None:
                # A freshly booted emulator (software rendering) often shows "System UI isn't responding": wait.
                anr = next((n for n in nodes if n.rid == 'aerr_wait'), None)
                if anr is None:
                    return nodes
                tap(serial, anr)
        time.sleep(1)
    return []


def tap(serial, node):
    x, y = node.center
    shell(serial, f'input tap {x} {y}')


def long_press(serial, node):
    x, y = node.center
    shell(serial, f'input swipe {x} {y} {x} {y} 1200')


def top_activity(serial):
    # API 29+ prints topResumedActivity=, API 28 and earlier mResumedActivity: (Flyme 8 on a Meizu Note9).
    m = re.search(r'(?:topResumedActivity=|mResumedActivity: )ActivityRecord\{\S+ \S+ ([^\s}]+)',
                  shell(serial, 'dumpsys activity activities'))
    return m.group(1) if m else '?'


def dialog(nodes):
    by = {n.rid: n for n in nodes if n.rid.startswith('md_')}
    if 'md_content' not in by:
        return None
    return {
        'content': by['md_content'].text,
        'positive': by.get('md_buttonDefaultPositive'),
        'negative': by.get('md_buttonDefaultNegative'),
        'neutral': by.get('md_buttonDefaultNeutral'),
    }


class Drawer:
    def __init__(self, serial, strings):
        self.serial = serial
        self.title_text = strings['text_mcp_server']

    @staticmethod
    def menu(nodes):
        """The drawer list while the drawer is open (a closed drawer is not on screen)."""
        return next((n for n in nodes if n.rid == 'drawer_menu' and n.pkg == HOST and n.box[0] >= 0 and n.box[2] - n.box[0] > 100), None)

    def row(self, nodes):
        menu = self.menu(nodes)
        if menu is None:
            return None
        mx1, my1, mx2, my2 = menu.box

        def inside(n):
            return n.in_menu and n.box[0] >= mx1 and n.box[2] <= mx2 and n.box[1] >= my1 and n.box[3] <= my2

        # Only rows of the drawer list: the "Plugins" tab lists a row with the same title behind it, and on a
        # landscape tablet (OnePlus OPD2413) the drawer is wider than that row, so the bounds alone do not tell.
        t = next((n for n in nodes if n.rid == 'title' and n.text == self.title_text and inside(n)), None)
        if t is None:
            return None
        x1, y1, x2, y2 = t.box
        sub = next((n for n in nodes if n.rid == 'subtitle' and inside(n) and y2 - 5 <= n.box[1] <= y2 + 40), None)
        bottom = sub.box[3] if sub else y2
        # The switch of this row, not of the rows above or below (Server mode sits right above MCP Server).
        sw = next((n for n in nodes if n.rid == 'sw' and inside(n) and y1 - 20 <= n.center[1] <= bottom + 20), None)
        if sw is None:
            return None  # the row is cut off at the edge of the list
        return {'title': t, 'subtitle': sub.text if sub else '', 'switch': sw, 'checked': sw.checked}

    def open(self):
        for attempt in range(3):
            nodes = dump(self.serial)
            if not nodes:  # no dump (busy emulator): do not tap or swipe blindly
                continue
            r = self.row(nodes)
            if r:
                return r
            if self.menu(nodes) is None:
                nav = [n for n in nodes if n.cls == 'android.widget.ImageButton' and n.box[2] < 260 and n.box[3] < 330 and n.pkg == HOST]
                if nav:
                    tap(self.serial, nav[0])
                else:
                    shell(self.serial, 'input swipe 3 1100 700 1100 250')
                time.sleep(1.5)
            # The row may be above or below the visible part of the list: look upwards first, then downwards.
            for swipe in ('380 700 380 1600', '380 1600 380 700'):
                for _ in range(5):
                    nodes = dump(self.serial)
                    if not nodes:
                        continue
                    r = self.row(nodes)
                    if r:
                        return r
                    if self.menu(nodes) is None:
                        break
                    shell(self.serial, f'input swipe {swipe} 400')
                    time.sleep(1)
        return None

    def close(self):
        if self.menu(dump(self.serial)) is not None:  # BACK on the bare home page would leave AutoJs6
            shell(self.serial, 'input keyevent KEYCODE_BACK')
            time.sleep(1)

    def state(self):
        return self.row(dump(self.serial))

    def wait_running(self, timeout=40):
        return wait_for(lambda: (lambda r: r if r and r['checked'] and r['subtitle'].startswith('http') else None)(self.state()), timeout, 1)

    def turn_off(self):
        r = self.state()
        if r and r['checked'] and r['switch']:
            tap(self.serial, r['switch'])
            wait_for(lambda: (lambda s: s if s and not s['checked'] else None)(self.state()), 20, 1)


def launch_host(serial):
    out = shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {HOST}')
    names = [line.strip() for line in out.splitlines() if line.strip().startswith(HOST + '/') and 'leakcanary' not in line]
    shell(serial, f'am start -W -n {names[0]}' if names else f'monkey -p {HOST} -c android.intent.category.LAUNCHER 1')
    time.sleep(4)


def back_to_main(serial):
    """Presses BACK until the host's main page is on top again (a settings page may need more than one)."""
    for _ in range(4):
        dump(serial)  # Dismisses a "System UI isn't responding" dialog, which would swallow BACK.
        act = top_activity(serial)
        if act.startswith(HOST + '/') and act.endswith('MainActivity'):
            return
        shell(serial, 'input keyevent KEYCODE_BACK')
        time.sleep(1.5)
    launch_host(serial)


def plugin_pids(serial):
    return [p for p in shell(serial, f'pidof {PLUGIN}; pidof {PLUGIN}:mcp_server').split() if p.isdigit()]


def is_root(serial):
    return shell(serial, 'id -u').strip() == '0'


def skip_welcome(serial):
    """Marks the home welcome hint as done in the host's preferences (needs root; the host must be stopped)."""
    if not is_root(serial):
        return 'kept (no root)'
    data = f'/data/data/{HOST}'
    owner, label = shell(serial, f'stat -c %u:%g {data}').strip(), shell(serial, f'stat -c %C {data}').strip()
    xml = shell(serial, f'cat {PREFS} 2>/dev/null')
    entry = f'    <boolean name="{WELCOME_KEY}" value="true" />'
    lines = [line for line in xml.splitlines() if WELCOME_KEY not in line]
    if '<map />' in xml:
        lines = [line for line in lines if '<map />' not in line] + ['<map>', '</map>']
    if not any(line.strip() == '<map>' for line in lines):
        lines = ["<?xml version='1.0' encoding='utf-8' standalone='yes' ?>", '<map>', '</map>']
    at = next(i for i, line in enumerate(lines) if line.strip() == '<map>')
    lines.insert(at + 1, entry)
    b64 = base64.b64encode(''.join(line + chr(10) for line in lines).encode('utf-8')).decode('ascii')
    shell(serial, f'mkdir -p {PREFS_DIR} && echo {b64} | base64 -d > {PREFS} && chown -R {owner} {PREFS_DIR} '
                  f'&& chmod 771 {PREFS_DIR} && chmod 660 {PREFS} && chcon -R {label} {PREFS_DIR}')
    return 'done' if entry.strip() in shell(serial, f'cat {PREFS} 2>/dev/null') else 'FAILED'


def shot(serial, shots, name):
    if shots:
        with open(os.path.join(shots, f'{name}.png'), 'wb') as f:
            f.write(subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)


def short(text, n=70):
    text = re.sub(r'\s+', ' ', text or '')
    return text if len(text) <= n else text[:n] + '...'


# ---- cases ----

def case_normal(serial, drawer, s, shots):
    r = drawer.open()
    if not r or not r['switch']:
        return 'FAIL', 'MCP Server item not found in the drawer'
    note = ''
    if not r['checked']:
        tap(serial, r['switch'])
        # Right after installation Android keeps the plugin "stopped": the switch asks to activate it once.
        d = wait_for(lambda: dialog(dump(serial)), 6, 1)
        if d and d['positive'] is not None and norm(d['positive'].text) == norm(s['dialog_button_activate']):
            tap(serial, d['positive'])
            note = ' (fresh install: activated once first)'
            time.sleep(3)
            if not top_activity(serial).startswith(HOST + '/'):
                launch_host(serial)
            drawer.open()
    running = drawer.wait_running()
    shot(serial, shots, 'normal-running')
    if not running:
        st = drawer.state() or {}
        d = dialog(dump(serial))
        return 'FAIL', f"not running: switch {st.get('checked')}, subtitle \"{short(st.get('subtitle'))}\", dialog \"{short(d['content']) if d else ''}\""
    drawer.turn_off()
    return 'PASS', f"switch on, subtitle {running['subtitle']}; turned off again{note}"


def case_settings(serial, drawer, s, shots):
    r = drawer.open()
    if not r:
        return 'FAIL', 'MCP Server item not found in the drawer'
    long_press(serial, r['title'])
    time.sleep(3)
    act = top_activity(serial)
    shot(serial, shots, 'settings-entry')
    back_to_main(serial)
    if act.startswith(PLUGIN + '/'):
        return 'PASS', f'opens {act}'
    return 'FAIL', f'opens {act} (expected the plugin\'s own settings page)'


def plugin_center_switch(serial, title):
    """The MCP Server row of the "Plugins" tab (Plugin Center), scrolled into view."""
    # The list loads asynchronously the first time ("Retrieving plugin list data...").
    wait_for(lambda: any(n.rid == 'title' and n.pkg == HOST for n in dump(serial)), 90, 2)
    for _ in range(10):
        nodes = dump(serial)
        if not nodes:  # no dump (busy emulator): swiping blindly would scroll past the row
            continue
        t = next((n for n in nodes if n.rid == 'title' and n.text == title and n.box[0] > 150), None)
        if t:
            sw = next((n for n in nodes if n.rid == 'sw' and t.box[1] - 20 <= n.box[1] <= t.box[3] + 200 and n.box[0] > t.box[0]), None)
            if sw:
                return sw
        shell(serial, 'input swipe 540 1900 540 1100 500')
        time.sleep(1.2)
    return None


def open_tab(serial, label):
    """Taps the home page tab whose title is [label] (case-insensitive, tabs are shown in upper case)."""
    nodes = dump(serial)
    if Drawer.menu(nodes) is not None:  # the open drawer covers the tabs: a tap would hit a drawer row
        shell(serial, 'input keyevent KEYCODE_BACK')
        time.sleep(1)
        nodes = dump(serial)
    tab = next((n for n in nodes if n.pkg == HOST and n.text and norm(n.text) == norm(label) and n.center[1] < 450), None)
    if tab is None:
        return False
    tap(serial, tab)
    time.sleep(3)
    return True


def case_disabled(serial, drawer, s, shots):
    drawer.turn_off()
    drawer.close()
    back_to_main(serial)
    if not open_tab(serial, s['text_plugins']):
        shot(serial, shots, 'disabled-no-tab')
        return 'FAIL', 'Plugins tab not found'
    sw = plugin_center_switch(serial, 'MCP Server')
    if not sw:
        return 'FAIL', 'MCP Server not found in Plugin Center'
    if sw.checked:
        tap(serial, sw)
        time.sleep(2)
    open_tab(serial, s['text_file'])
    r = drawer.open()
    if not r or not r['switch']:
        return 'FAIL', 'MCP Server item not found in the drawer'
    tap(serial, r['switch'])
    d = wait_for(lambda: dialog(dump(serial)), 15, 1)
    shot(serial, shots, 'disabled-dialog')
    if not d:
        return 'FAIL', 'no dialog after turning the switch on'
    text_ok = norm(d['content']) == norm(s['prompt_mcp_server_enable'])
    button_ok = d['positive'] is not None and norm(d['positive'].text) == norm(s['text_enable_plugin'])
    if d['positive'] is not None:
        tap(serial, d['positive'])
    running = drawer.wait_running()
    if not running:
        shot(serial, shots, 'disabled-not-running')
    drawer.turn_off()
    ok = text_ok and button_ok and bool(running)
    return ('PASS' if ok else 'FAIL'), (f"dialog \"{short(d['content'])}\" (text {'ok' if text_ok else 'differs'}, button "
                                        f"{'ok' if button_ok else 'differs'}), running after enabling: {bool(running)}")


def case_stopped(serial, drawer, s, shots):
    drawer.turn_off()
    drawer.close()
    shell(serial, f'am force-stop {PLUGIN}')
    time.sleep(1.5)
    r = drawer.open()
    if not r or not r['switch']:
        return 'FAIL', 'MCP Server item not found in the drawer'
    subtitle = r['subtitle']
    tap(serial, r['switch'])
    d = wait_for(lambda: dialog(dump(serial)), 15, 1)
    shot(serial, shots, 'stopped-dialog')
    if not d:
        return 'FAIL', f'no dialog after turning the switch on (subtitle "{short(subtitle)}")'
    text_ok = norm(d['content']) == norm(s['prompt_mcp_server_activate'])
    button_ok = d['positive'] is not None and norm(d['positive'].text) == norm(s['dialog_button_activate'])
    if d['positive'] is not None:
        tap(serial, d['positive'])
    time.sleep(3)
    if not top_activity(serial).startswith(HOST + '/'):
        launch_host(serial)
        drawer.open()
    running = drawer.wait_running()
    drawer.turn_off()
    ok = text_ok and button_ok and bool(running)
    return ('PASS' if ok else 'FAIL'), (f"subtitle before \"{short(subtitle)}\", dialog \"{short(d['content'])}\" (text "
                                        f"{'ok' if text_ok else 'differs'}, button {'ok' if button_ok else 'differs'}), "
                                        f"running after activating: {bool(running)}")


def wake_log(serial):
    """The host's PluginAutoWake lines since the last logcat -c: wakes after a binding that threw a SecurityException
    (D26, one wake per tap since T101) and after a refused one (bindService returned false, e.g. Flyme; a tap that binds
    twice still wakes twice there, Q105), then the bindings still refused after them."""
    out = adb(serial, 'logcat', '-d', '-s', 'PluginAutoWake:*', timeout=30)
    lines = [line for line in out.splitlines() if PLUGIN in line]
    woke = sum(1 for line in lines if 'woke ' in line and 'after a refused binding' in line)
    refused = sum(1 for line in lines if 'still refused after the wake' in line)
    return woke, refused


def case_blocked(serial, drawer, s, shots, expect_wake=False, system_blocked=False, settings_activity='settings'):
    if not system_blocked and not is_root(serial):
        return 'SKIP', 'needs a root adb shell (adb root) for the IntentFirewall rule, or --system-blocked'
    drawer.turn_off()
    if not system_blocked:
        adb(serial, 'shell', f'cat > {IFW}', stdin=IFW_RULE.encode())
        shell(serial, f'chown system:system {IFW}; chmod 600 {IFW}')
        time.sleep(2)
    try:
        if system_blocked:
            # am kill ends the process without the stopped state of am force-stop, which would ask to activate.
            shell(serial, f'am kill {PLUGIN}')
        for p in plugin_pids(serial) if not system_blocked else []:
            shell(serial, f'kill {p}')
        time.sleep(2)
        r = drawer.open()
        if not r or not r['switch']:
            return 'FAIL', 'MCP Server item not found in the drawer'
        adb(serial, 'logcat', '-c', timeout=30)
        tap(serial, r['switch'])
        d = wait_for(lambda: dialog(dump(serial)), 25, 1)
        shot(serial, shots, 'blocked-dialog')
        woke, refused = wake_log(serial)
        wake_ok = woke == 1 and refused == 1
        if not d:
            st = drawer.state() or {}
            return 'FAIL', f"no dialog after turning the switch on (subtitle \"{short(st.get('subtitle'))}\")"
        text_ok = norm(d['content']) == norm(s['prompt_mcp_server_bind_blocked'])
        flyme = 'Flyme' in d['content']
        neutral_ok = d['neutral'] is not None and norm(d['neutral'].text) == norm(s['text_go_to_settings'])
        info = '-'
        if d['neutral'] is not None:
            tap(serial, d['neutral'])
            time.sleep(3)
            info = top_activity(serial)
            shell(serial, 'input keyevent KEYCODE_BACK')
            time.sleep(2)
        elif d['negative'] is not None:
            tap(serial, d['negative'])
            time.sleep(1)
        st = drawer.open() or {}
        shot(serial, shots, 'blocked-subtitle')
        sub_ok = norm(st.get('subtitle')) == norm(s['mcp_server_state_bind_blocked'])
        info_ok = settings_activity.lower() in info.lower()
        ok = text_ok and flyme and neutral_ok and sub_ok and info_ok and (wake_ok or not expect_wake)
        return ('PASS' if ok else 'FAIL'), (
            f"dialog \"{short(d['content'])}\" (text {'ok' if text_ok else 'differs'}, Flyme {flyme}), neutral button "
            f"{'ok' if neutral_ok else 'missing'} -> {info}, subtitle \"{short(st.get('subtitle'))}\" "
            f"({'ok' if sub_ok else 'differs'}), wake before the dialog: woke {woke}, still refused {refused}"
            f"{'' if not expect_wake else (' (ok)' if wake_ok else ' (expected 1 / 1)')}")
    finally:
        if not system_blocked:
            shell(serial, f'rm -f {IFW}')
            time.sleep(2)


def restore_after_blocked(serial, drawer, s):
    """Plugin Center suspended the unreachable plugin: enable and start it once, then turn it off."""
    r = drawer.open()
    if not r or not r['switch']:
        return 'drawer item not found'
    if not r['checked']:
        tap(serial, r['switch'])
    d = wait_for(lambda: dialog(dump(serial)), 8, 1)
    if d and d['positive'] is not None:
        tap(serial, d['positive'])
    running = drawer.wait_running()
    drawer.turn_off()
    return f"running again after removing the rule: {bool(running)}" + (f" (dialog \"{short(d['content'])}\")" if d else '')


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--cases', default=','.join(ALL_CASES))
    parser.add_argument('--no-reset', action='store_true')
    parser.add_argument('--shots', default='')
    parser.add_argument('--expect-wake', action='store_true',
                        help='blocked: require the D26 wake (one wake, then still refused) before the dialog')
    parser.add_argument('--system-blocked', action='store_true',
                        help="blocked: the device's own settings block the plugin (no root, no IntentFirewall rule)")
    parser.add_argument('--settings-activity', default='settings',
                        help='blocked: text the activity opened by the "Go to settings" button must contain')
    args = parser.parse_args()
    serial = args.serial
    cases = [c for c in args.cases.split(',') if c]
    unknown = [c for c in cases if c not in ALL_CASES]
    if unknown:
        parser.error(f'unknown cases: {unknown}')
    if args.shots:
        os.makedirs(args.shots, exist_ok=True)

    def version(pkg):
        out = shell(serial, f'dumpsys package {pkg}')
        code, name = re.search(r'versionCode=(\d+)', out), re.search(r'versionName=(\S+)', out)
        return f"{name.group(1) if name else '?'} ({code.group(1) if code else '?'})"

    locale = shell(serial, 'getprop persist.sys.locale').strip() or shell(serial, 'getprop ro.product.locale').strip() or 'en-US'
    strings = load_strings(locale)
    missing = [n for n in NAMES if n not in strings]
    print(f"device {serial}: API {shell(serial, 'getprop ro.build.version.sdk').strip()}, locale {locale}, host "
          f"{version(HOST)}, MCP Server {version(PLUGIN)}, root {is_root(serial)}")
    if missing:
        print(f'strings: FAIL, missing in the repository resources: {missing}')
        return 2

    # uiautomator dumps only an idle screen; the Plugin Center list keeps animating (switches, state labels) and made
    # every dump time out. Animations are turned off for the run and restored afterwards.
    scales = {k: shell(serial, f'settings get global {k}').strip() for k in ANIMATION_SCALES}
    for k in ANIMATION_SCALES:
        shell(serial, f'settings put global {k} 0')
    shell(serial, f'rm -f {IFW}')
    shell(serial, f'am force-stop {HOST}')
    if not args.no_reset:
        shell(serial, f'pm clear {HOST}')
        shell(serial, f'pm grant {HOST} android.permission.POST_NOTIFICATIONS')
    print(f'welcome hint: {skip_welcome(serial)}')
    launch_host(serial)
    drawer = Drawer(serial, strings)
    results = []
    try:
        for name in cases:
            try:
                extra = {'expect_wake': args.expect_wake, 'system_blocked': args.system_blocked,
                         'settings_activity': args.settings_activity} if name == 'blocked' else {}
                verdict, detail = globals()[f'case_{name}'](serial, drawer, strings, args.shots, **extra)
            except Exception as e:  # noqa: BLE001 - one broken case must not hide the others
                verdict, detail = 'FAIL', f'error {type(e).__name__}: {e}'
            results.append(verdict)
            print(f'{name}: {verdict}, {detail}')
            if name == 'blocked' and verdict != 'SKIP':
                print('blocked restore: skipped (--system-blocked)' if args.system_blocked
                      else f'blocked restore: {restore_after_blocked(serial, drawer, strings)}')
            if not top_activity(serial).startswith(HOST + '/'):
                launch_host(serial)
    finally:
        shell(serial, f'rm -f {IFW} {DUMP}')
        shell(serial, f'am force-stop {HOST}')
        for k, v in scales.items():
            shell(serial, f'settings delete global {k}' if v in ('', 'null') else f'settings put global {k} {v}')
    print(f"summary: {results.count('PASS')} PASS, {results.count('FAIL')} FAIL, {results.count('SKIP')} SKIP")
    return 0 if 'FAIL' not in results else 1


if __name__ == '__main__':
    sys.exit(main())
