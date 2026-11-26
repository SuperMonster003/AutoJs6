"""issues P27.3 (docs/issues/ROADMAP.md): refused bindings of MCP Server on a device that refuses to bind a plugin
whose process is not running (ColorOS), and the second wake of the drawer's "Activate" button (D31).

Usage:
  py -3.12 -I tools/plugin-center/refusal_check.py SERIAL [--cases helped,round,hint,suspended,restored,activation]
      [--reset] [--shots DIR] [--settings-activity TEXT]

Needs no root. ColorOS refuses to bind a plugin whose process is not running (bindService returns false); a wake
starts the process and the binding then works. To make a wake ineffective, as Flyme's "Background management" does, a
device-side loop ends the plugin's process with am kill whenever it is running (am kill keeps the plugin out of the
stopped state that am force-stop would put it in, which would ask to activate instead). The expected texts come from
this repository's string resources for the device locale (tools/plugin-center/suspension_check.py), the UI helpers
from tools/mcp-server-issue3/drawer_hint_check.py. am kill only ends background processes: before the loop counts, the
MCP server (a foreground service) is turned off and, when the process still runs, the host is restarted to drop its
bindings. A plugin left stopped by am force-stop is first activated by the drawer's "Activate" (the host's own dialog;
the plugin's wake activity needs a permission the shell does not hold), as the host would otherwise ask to activate it
instead of binding it.

Cases (each prints one PASS / FAIL line with the key values):
  helped      without the loop: the drawer switch starts the server twice in a row, each tap waking the plugin once
              (a wake that helped never holds back the next one, D32); on a device that does not refuse, no wake.
  round       with the loop: one tap on the drawer switch wakes the plugin for one round (D32: one PluginAutoWake
              "woke" line and one "still refused" line; 6.8.1 builds before D32 woke twice, Q105), then the "blocked by
              the system" dialog (D29); its "Go to settings" button must open an activity containing
              --settings-activity (default "settings"; Flyme's background management page elsewhere, D30 / Q102).
  hint        with the loop, Plugin Center: switching the plugin on fails with "Activate" and the hint that starts with
              activating first (D29); "Activate" either connects (noted) or ends in a dialog without that first line
              whose only action is "Go to settings" (T123), whose page is noted. Wakes of the case are at least about
              5 s apart (D32: the retries after "Activate" do not wake again right after a wake that did not help).
  suspended   the drawer switch fails with the loop; the plugin's APK is installed again on the device (Plugin Center
              loads plugins from its cache and binds only for a changed package, P22) and the next load suspends it with the line
              "connection blocked by the system" (D25 / D29); its details show the bindService exception, the hint
              without the activate-first line and "Go to settings" (D30); the line stays after a restart of the host.
  restored    without the loop: switching the plugin on removes the line, also after a restart; switched off by hand,
              no line after a restart either.
  activation  D31: "Activate" of the drawer for a stopped plugin. Plain, the first wake starts it and there is no second
              wake; then am force-stop is repeated for 0.5 s after the tap (as Flyme blocks the first start), and the
              host wakes the plugin once more about 1 s after the tap (PluginActivationWake "woke ... again") and
              connects. Works on any device or emulator.

The host's data is kept unless --reset is given (pm clear). The three animation scales are set to 0 for the run and
restored at the end; the loop is stopped and its files removed at the end, the host is force-stopped. Display modes of
Plugin Center (narrow cells with the warning icon) need root and are covered by suspension_check.py on an emulator.
Installs nothing; prints no endpoints beyond the local MCP address shown in the drawer.
"""
import argparse
import os
import re
import sys
import time

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
sys.path.insert(0, os.path.join(ROOT, 'tools', 'plugin-center'))
import suspension_check as sc  # noqa: E402

base = sc.base
HOST, PLUGIN, TITLE = sc.HOST, sc.PLUGIN, sc.TITLE
ALL_CASES = ['helped', 'round', 'hint', 'suspended', 'restored', 'activation']
EXTRA_NAMES = ['hint_plugin_bind_refused_activate_first', 'dialog_button_activate', 'prompt_mcp_server_activate',
               'mcp_server_state_bind_blocked']
LOOP = '/data/local/tmp/p27-kill.sh'
FLAG = '/data/local/tmp/p27-kill.on'
SEEN = '/data/local/tmp/p27-kill.pids'
# Both processes of the plugin: the wake activity runs in the main one, the bound service in ":mcp_server".
LOOP_SCRIPT = f"""while [ -f {FLAG} ]; do
  p=$(pidof {PLUGIN} {PLUGIN}:mcp_server)
  if [ -n "$p" ]; then echo $p >> {SEEN}; am kill {PLUGIN}; fi
  sleep 0.1
done
"""
# The pattern does not match the command line of the shell that runs pgrep (adb runs it with sh -c).
LOOP_PATTERN = 'p27-kil[l].sh'
# Repeats am force-stop for 0.5 s (/proc/uptime counts centiseconds): it cancels the start of the first wake and ends
# before the check 1 s after the tap.
UNDO_FIRST_WAKE = ('read u r < /proc/uptime; end=$(( ${u%.*}${u#*.} + 50 )); '
                   'while :; do read u r < /proc/uptime; [ $(( ${u%.*}${u#*.} )) -ge $end ] && break; '
                   f'am force-stop {PLUGIN}; done')
STAYS_STOPPED = 'the plugin stays stopped ("Activate" of the drawer did not start it)'
LOGCAT_TIME = re.compile(r'^\d\d-\d\d (\d\d):(\d\d):(\d\d)\.(\d{3})')


def shell(serial, command, timeout=60):
    return base.shell(serial, command, timeout)


def kill_loop(serial, on):
    """Starts or stops the device-side loop that ends the plugin's process whenever it runs."""
    if on:
        base.adb(serial, 'shell', f'cat > {LOOP}', stdin=LOOP_SCRIPT.encode())
        shell(serial, f'rm -f {SEEN}; touch {FLAG}; (nohup sh {LOOP} </dev/null >/dev/null 2>&1 &)')
        if not base.wait_for(lambda: shell(serial, f"pgrep -f '{LOOP_PATTERN}'").strip(), 5, 0.5):
            raise RuntimeError('the kill loop did not start')
        shell(serial, f'am kill {PLUGIN}')
    else:
        shell(serial, f'rm -f {FLAG}')
        base.wait_for(lambda: not shell(serial, f"pgrep -f '{LOOP_PATTERN}'").strip(), 5, 0.5)


def process_starts(serial):
    """Distinct plugin processes the loop ended since it started (each start of the plugin starts one or two)."""
    return len(set(shell(serial, f'cat {SEEN} 2>/dev/null').split()))


def wake_lines(serial):
    """(seconds of the day, message) of the host's wake log lines about MCP Server since the last logcat -c."""
    out = base.adb(serial, 'logcat', '-d', '-v', 'threadtime', '-s', 'PluginAutoWake:*', 'PluginActivationWake:*', timeout=30)
    lines = []
    for line in out.splitlines():
        m = LOGCAT_TIME.match(line)
        if m and PLUGIN in line:
            h, mi, sec, ms = (int(v) for v in m.groups())
            lines.append((h * 3600 + mi * 60 + sec + ms / 1000, line))
    return lines


def wake_counts(serial):
    lines = wake_lines(serial)
    woke = [t for t, line in lines if 'woke ' in line and 'after a refused binding' in line]
    refused = sum(1 for _, line in lines if 'still refused after the wake' in line)
    again = sum(1 for _, line in lines if f'woke {PLUGIN} again' in line)
    gaps = [round(b - a, 1) for a, b in zip(woke, woke[1:])]
    return {'woke': len(woke), 'refused': refused, 'again': again, 'gaps': gaps}


def dismiss(serial, d):
    if d and d['negative'] is not None:
        base.tap(serial, d['negative'])
    elif d:
        shell(serial, 'input keyevent KEYCODE_BACK')
    time.sleep(1)


def open_page(serial, button):
    """Taps [button], notes the activity it opens and goes back."""
    base.tap(serial, button)
    time.sleep(3)
    act = base.top_activity(serial)
    if not act.startswith(HOST + '/'):
        shell(serial, 'input keyevent KEYCODE_BACK')
        time.sleep(2)
    return act


def back_to_host(serial):
    # BACK first: a system page opened from the host (e.g. by "Go to settings") may sit in the host's task, and
    # launching the host would only bring that task, with the page on top, to the front. A dialog left open on the
    # main page covers the drawer, and the next tap would land on the page behind it: it is dismissed.
    base.back_to_main(serial)
    d = sc.dialog(base.dump(serial))
    if d:
        dismiss(serial, d)


class Drawer(base.Drawer):
    """The drawer helper of drawer_hint_check.py with two changes: open() returns the MCP Server row only once two dumps
    in a row agree on its place (a list that still scrolls or rebinds moves its rows, and a tap on the old place hits
    another row, e.g. "Pointer location" or "Display over other apps", which open system settings on top of the host);
    turn_off() opens the drawer first (the base class only acts on a drawer that is already open)."""

    def open(self):
        last = None
        for _ in range(6):
            r = super().open() if last is None else self.state()
            if r is not None and last is not None and r['switch'].box == last['switch'].box:
                return r
            last = r
            time.sleep(0.7)
        return None

    def turn_off(self):
        if self.open():
            super().turn_off()


def plugin_stopped(serial):
    return 'stopped=true' in shell(serial, f'dumpsys package {PLUGIN} | grep " stopped="')


def unstop(serial, drawer, s, shots=''):
    """Takes the plugin out of the stopped state that am force-stop leaves (the drawer would ask to activate it instead
    of binding it) by the drawer's "Activate", the host's own dialog: the plugin's wake activity needs
    org.autojs.permission.PLUGIN, which the shell does not hold. The server it starts is turned off again."""
    if not plugin_stopped(serial):
        return True
    back_to_host(serial)
    r = drawer.open()
    if not r or not r['switch']:
        return False
    base.tap(serial, r['switch'])
    d = base.wait_for(lambda: sc.dialog(base.dump(serial)), 15, 1)
    if not d or d['positive'] is None or base.norm(d['content']) != base.norm(s['prompt_mcp_server_activate']):
        base.shot(serial, shots, 'unstop-failed')
        dismiss(serial, d)
        return False
    base.tap(serial, d['positive'])
    ok = base.wait_for(lambda: not plugin_stopped(serial), 15, 0.5)
    time.sleep(2)
    back_to_host(serial)
    if drawer.open():
        drawer.wait_running(30)
    drawer.turn_off()
    drawer.close()
    return bool(ok)


def plugin_gone(serial, drawer):
    """With the kill loop on: True once the plugin has no process. am kill only ends background processes, so a running
    MCP server (a foreground service) or a binding of the host keeps the process: the server is turned off first, and
    the host is restarted (dropping its bindings) when the process still runs after that."""
    drawer.turn_off()
    drawer.close()
    if base.wait_for(lambda: not base.plugin_pids(serial), 10, 0.5):
        return True
    sc.restart_host(serial)
    return bool(base.wait_for(lambda: not base.plugin_pids(serial), 15, 0.5))


def activate_first_line(s):
    return s['hint_plugin_bind_refused_activate_first'].split('\n')[0].strip()


def case_helped(serial, drawer, center, s, shots):
    if not unstop(serial, drawer, s, shots):
        return 'FAIL', STAYS_STOPPED
    back_to_host(serial)
    drawer.turn_off()
    base.adb(serial, 'logcat', '-c', timeout=30)
    times, gone = [], 0
    for _ in range(2):
        drawer.close()
        shell(serial, f'am kill {PLUGIN}')
        # A binding of the host may keep the process (am kill ends background processes only): no wake is due then.
        gone += bool(base.wait_for(lambda: not base.plugin_pids(serial), 5, 0.5))
        r = drawer.open()
        if not r or not r['switch']:
            return 'FAIL', 'MCP Server item not found in the drawer'
        t0 = time.time()
        base.tap(serial, r['switch'])
        running = drawer.wait_running(30)
        times.append(round(time.time() - t0, 1) if running else None)
        d = sc.dialog(base.dump(serial))
        if d:
            dismiss(serial, d)
            return 'FAIL', f"dialog \"{base.short(d['content'])}\" after a tap without the loop"
        drawer.turn_off()
    w = wake_counts(serial)
    ok = all(times) and w['refused'] == 0 and w['woke'] in (0, gone)
    return ('PASS' if ok else 'FAIL'), (f"running after the taps: {times} s, woke {w['woke']} ({gone} = refused and woken "
                                        f"each time the process was gone before the tap, 0 = this device does not "
                                        f"refuse), still refused {w['refused']}")


def case_round(serial, drawer, center, s, shots, settings_activity='settings'):
    if not unstop(serial, drawer, s, shots):
        return 'FAIL', STAYS_STOPPED
    back_to_host(serial)
    kill_loop(serial, True)
    try:
        if not plugin_gone(serial, drawer):
            return 'FAIL', f'the plugin process keeps running with the kill loop (pids {base.plugin_pids(serial)})'
        verdict, detail = base.case_blocked(serial, drawer, s, shots, expect_wake=True, system_blocked=True,
                                            settings_activity=settings_activity)
    finally:
        kill_loop(serial, False)
    return verdict, f"{detail}, plugin process starts {process_starts(serial)}"


def case_hint(serial, drawer, center, s, shots, settings_activity='settings'):
    if not center.open():
        return 'FAIL', 'Plugins tab not found'
    r = center.row()
    if r is None:
        return 'FAIL', 'MCP Server row not found in Plugin Center'
    kill_loop(serial, True)
    try:
        r = center.row() or r
        if r['checked']:
            base.tap(serial, r['switch'])
            center.wait(lambda x: not x['checked'], 20)
        base.adb(serial, 'logcat', '-c', timeout=30)
        center.switch_to(True)
        d = base.wait_for(lambda: sc.dialog(base.dump(serial)), 40, 1)
        base.shot(serial, shots, 'hint-dialog')
        if not d:
            now = center.row() or {}
            return 'FAIL', f"no dialog after switching the plugin on (switch {now.get('checked')}, starts {process_starts(serial)})"
        hint = sc.fmt(s['hint_plugin_bind_blocked_by_system'], TITLE, TITLE)
        first = sc.fmt(s['hint_plugin_bind_refused_activate_first'], hint)
        checks = {
            'title': base.norm(d['title']) == base.norm(s['error_failed_to_enable_the_plugin']),
            'activate-first hint': sc.contains(d['content'], first),
            'bindService exception': 'bindService' in d['content'],
            'no generic text': sc.GENERIC not in d['content'],
            'activate button': d['positive'] is not None and base.norm(d['positive'].text) == base.norm(s['dialog_button_activate']),
        }
        after, page = '-', '-'
        if checks['activate button']:
            base.tap(serial, d['positive'])

            def outcome():
                if not base.top_activity(serial).startswith(HOST + '/'):
                    return None
                nodes = base.dump(serial)
                again = sc.dialog(nodes)
                if again:
                    return 'dialog', again
                row = center.row(nodes, scroll=False)
                return ('switched on', None) if row and row['checked'] else None

            got = base.wait_for(outcome, 45, 1)
            base.shot(serial, shots, 'hint-after-activate')
            if got is None:
                checks['outcome after "Activate"'] = False
            elif got[0] == 'switched on':
                after = 'switched on (the activation helped)'
            else:
                d2 = got[1]
                after = f"dialog \"{base.short(d2['content'], 90)}\""
                checks['second dialog: hint'] = sc.contains(d2['content'], hint)
                checks['second dialog: no activate-first line'] = not sc.contains(d2['content'], activate_first_line(s))
                checks['second dialog: go to settings'] = d2['positive'] is not None and base.norm(d2['positive'].text) == base.norm(s['text_go_to_settings'])
                if checks['second dialog: go to settings']:
                    page = open_page(serial, d2['positive'])
                    checks['settings page'] = settings_activity.lower() in page.lower()
                else:
                    dismiss(serial, d2)
        w = wake_counts(serial)
        checks['wakes about 5 s apart'] = all(g >= 4.5 for g in w['gaps'])
    finally:
        kill_loop(serial, False)
        back_to_host(serial)
    bad = [k for k, v in checks.items() if not v]
    return ('PASS' if not bad else 'FAIL'), (f"dialog \"{base.short(d['content'], 90)}\", after \"Activate\": {after}, "
                                             f"go to settings -> {page}, woke {w['woke']} (gaps {w['gaps']} s), still "
                                             f"refused {w['refused']}, plugin process starts {process_starts(serial)}"
                                             + (f"; failed: {bad}" if bad else ''))


REINSTALL_APK = '/data/local/tmp/p27-plugin.apk'


def reinstall_plugin(serial):
    """Installs the plugin's own APK again on the device (pm install -r). Plugin Center loads plugins from its cache and
    binds only when the package changed (P22 on Flyme, the same on ColorOS), so a pull alone never suspends it."""
    path = next((x.split(':', 1)[1].strip() for x in shell(serial, f'pm path {PLUGIN}').splitlines() if x.startswith('package:')), None)
    if not path:
        return False
    try:
        out = shell(serial, f'cp {path} {REINSTALL_APK} && pm install -r {REINSTALL_APK}', timeout=180)
    finally:
        shell(serial, f'rm -f {REINSTALL_APK}')
    return 'Success' in out


def case_suspended(serial, drawer, center, s, shots, settings_activity='settings'):
    kill_loop(serial, False)
    if not unstop(serial, drawer, s, shots):
        return 'FAIL', STAYS_STOPPED
    if not center.open():
        return 'FAIL', 'Plugins tab not found'
    if center.switch_to(True) is None or not center.wait(lambda r: r['checked'], 40):
        return 'FAIL', 'MCP Server could not be switched on without the loop'
    base.open_tab(serial, s['text_file'])
    kill_loop(serial, True)
    try:
        if not plugin_gone(serial, drawer):
            return 'FAIL', f'the plugin process keeps running with the kill loop (pids {base.plugin_pids(serial)})'
        dr = drawer.open()
        if not dr or not dr['switch']:
            return 'FAIL', 'MCP Server item not found in the drawer'
        base.tap(serial, dr['switch'])
        d = base.wait_for(lambda: sc.dialog(base.dump(serial)), 40, 1)
        drawer_text = base.short(d['content'], 60) if d else '-'
        dismiss(serial, d)
        drawer.close()
        center.open()
        before = center.row() or {}
        if not reinstall_plugin(serial):
            return 'FAIL', f'drawer dialog "{drawer_text}", the plugin could not be installed again (pm install -r)'
        r = center.refresh_until(lambda x: sc.suspension_line_ok(s, x), 90)
        base.shot(serial, shots, 'suspended-line')
        checks = {'line': bool(r)}
        now = r or center.row(scroll=False) or {}
        detail = (f"drawer dialog \"{drawer_text}\", switch before the pull {before.get('checked')}, line "
                  f"\"{now['line'].text if now.get('line') is not None else ''}\"")
        page = '-'
        if r:
            base.tap(serial, r['line'])
            sd = base.wait_for(lambda: sc.dialog(base.dump(serial)), 10, 1)
            base.shot(serial, shots, 'suspended-dialog')
            if sd:
                hint = sc.fmt(s['hint_plugin_bind_blocked_by_system'], TITLE, TITLE)
                checks['dialog title'] = base.norm(sd['title']) == base.norm(s['text_plugin_suspended_title'])
                checks['explanation'] = sc.contains(sd['content'], sc.fmt(s['text_plugin_suspended_explanation'], TITLE))
                checks['bindService exception'] = 'bindService' in sd['content']
                checks['hint'] = sc.contains(sd['content'], hint)
                checks['no activate-first line'] = not sc.contains(sd['content'], activate_first_line(s))
                checks['go to settings'] = sd['positive'] is not None and base.norm(sd['positive'].text) == base.norm(s['text_go_to_settings'])
                if checks['go to settings']:
                    page = open_page(serial, sd['positive'])
                    checks['settings page'] = settings_activity.lower() in page.lower()
                    back_to_host(serial)
                    dismiss(serial, sc.dialog(base.dump(serial)))
                else:
                    dismiss(serial, sd)
            else:
                checks['dialog'] = False
        sc.restart_host(serial)
        center.open()
        checks['after restart'] = bool(center.wait(lambda x: sc.suspension_line_ok(s, x), 40))
        base.shot(serial, shots, 'suspended-after-restart')
    finally:
        kill_loop(serial, False)
    bad = [k for k, v in checks.items() if not v]
    return ('PASS' if not bad else 'FAIL'), detail + f", go to settings -> {page}" + (f"; failed: {bad}" if bad else f"; {len(checks)} checks")


def case_restored(serial, drawer, center, s, shots):
    kill_loop(serial, False)
    if not center.open():
        return 'FAIL', 'Plugins tab not found'
    if center.switch_to(True) is None:
        return 'FAIL', 'MCP Server row not found in Plugin Center'

    def clean(r):
        return r['line'] is None or not r['line'].text

    on = center.wait(lambda r: r['checked'] and clean(r), 40)
    base.shot(serial, shots, 'restored')
    sc.restart_host(serial)
    center.open()
    again = center.wait(lambda r: r['checked'] and clean(r) and r['icon'] is None, 40)
    d = sc.dialog(base.dump(serial))
    # Switched off by hand: not a suspension, no line after a restart either.
    center.switch_to(False)
    center.wait(lambda r: not r['checked'], 20)
    sc.restart_host(serial)
    center.open()
    off = center.wait(lambda r: not r['checked'] and clean(r), 40)
    # Leave it enabled, as before the run.
    center.switch_to(True)
    center.wait(lambda r: r['checked'], 40)
    ok = bool(on) and bool(again) and bool(off) and d is None
    return ('PASS' if ok else 'FAIL'), (f"switched on without the line: {bool(on)}, after restart: {bool(again)}, switched "
                                        f"off by hand and restarted without the line: {bool(off)}"
                                        + (f", dialog \"{base.short(d['content'])}\"" if d else ''))


def activate_from_drawer(serial, drawer, s, undo):
    """Drawer switch on for a stopped plugin, then "Activate" ([undo]: with am force-stop during the first 0.7 s)."""
    back_to_host(serial)
    drawer.turn_off()
    drawer.close()
    shell(serial, f'am force-stop {PLUGIN}')
    time.sleep(1.5)
    r = drawer.open()
    if not r or not r['switch']:
        return None, 'MCP Server item not found in the drawer'
    base.tap(serial, r['switch'])
    d = base.wait_for(lambda: sc.dialog(base.dump(serial)), 15, 1)
    if not d:
        return None, 'no dialog after turning the switch on'
    if base.norm(d['content']) != base.norm(s['prompt_mcp_server_activate']) or d['positive'] is None:
        dismiss(serial, d)
        return None, f"dialog \"{base.short(d['content'])}\" instead of the activation prompt"
    base.adb(serial, 'logcat', '-c', timeout=30)
    x, y = d['positive'].center
    shell(serial, f'input tap {x} {y}' + (f'; {UNDO_FIRST_WAKE}' if undo else ''), timeout=30)
    time.sleep(3)
    back_to_host(serial)
    if drawer.state() is None:
        drawer.open()
    running = drawer.wait_running(40)
    w = wake_counts(serial)
    drawer.turn_off()
    return {'running': bool(running), 'again': w['again']}, ''


def case_activation(serial, drawer, center, s, shots):
    plain, why = activate_from_drawer(serial, drawer, s, undo=False)
    if plain is None:
        return 'FAIL', f'plain activation: {why}'
    undone, why = activate_from_drawer(serial, drawer, s, undo=True)
    if undone is None:
        return 'FAIL', f'activation with the first wake undone: {why}'
    ok = plain['running'] and plain['again'] == 0 and undone['running'] and undone['again'] == 1
    return ('PASS' if ok else 'FAIL'), (f"plain: running {plain['running']}, second wakes {plain['again']}; first wake "
                                        f"undone: running {undone['running']}, second wakes {undone['again']} (expected "
                                        f"running, 0 and running, 1)")


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--cases', default=','.join(ALL_CASES))
    parser.add_argument('--reset', action='store_true', help="clear the host's data first (pm clear)")
    parser.add_argument('--shots', default='')
    parser.add_argument('--settings-activity', default='settings',
                        help='round / hint / suspended: text the activity opened by "Go to settings" must contain')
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
    sc.NAMES = sorted(set(sc.NAMES) | set(base.NAMES) | set(EXTRA_NAMES))
    strings = sc.load_strings(locale)
    missing = [n for n in sc.NAMES if n not in strings]
    print(f"device {serial}: {shell(serial, 'getprop ro.product.model').strip()}, API "
          f"{shell(serial, 'getprop ro.build.version.sdk').strip()}, locale {locale}, host {version(HOST)}, MCP Server "
          f"{version(PLUGIN)}")
    if missing:
        print(f'strings: FAIL, missing in the repository resources: {missing}')
        return 2

    scales = {k: shell(serial, f'settings get global {k}').strip() for k in base.ANIMATION_SCALES}
    for k in base.ANIMATION_SCALES:
        shell(serial, f'settings put global {k} 0')
    shell(serial, f'am force-stop {HOST}')
    if args.reset:
        shell(serial, f'pm clear {HOST}')
        shell(serial, f'pm grant {HOST} android.permission.POST_NOTIFICATIONS')
    base.launch_host(serial)
    drawer = Drawer(serial, strings)
    center = sc.Center(serial, strings)
    results = []
    try:
        # Enabled in Plugin Center first: the drawer asks to enable a disabled plugin instead of binding it.
        if not center.open() or center.switch_to(True) is None or not center.wait(lambda r: r['checked'], 40):
            print('prepare: FAIL, MCP Server could not be switched on in Plugin Center')
            return 2
        base.back_to_main(serial)
        for name in cases:
            try:
                extra = {'settings_activity': args.settings_activity} if name in ('round', 'hint', 'suspended') else {}
                verdict, detail = globals()[f'case_{name}'](serial, drawer, center, strings, args.shots, **extra)
            except Exception as e:  # noqa: BLE001 - one broken case must not hide the others
                verdict, detail = 'FAIL', f'error {type(e).__name__}: {e}'
            results.append(verdict)
            print(f'{name}: {verdict}, {detail}')
            back_to_host(serial)
    finally:
        kill_loop(serial, False)
        shell(serial, f'rm -f {LOOP} {FLAG} {SEEN} {base.DUMP}')
        shell(serial, f'am force-stop {HOST}')
        for k, v in scales.items():
            shell(serial, f'settings delete global {k}' if v in ('', 'null') else f'settings put global {k} {v}')
    print(f"summary: {results.count('PASS')} PASS, {results.count('FAIL')} FAIL")
    return 0 if 'FAIL' not in results else 1


if __name__ == '__main__':
    sys.exit(main())
