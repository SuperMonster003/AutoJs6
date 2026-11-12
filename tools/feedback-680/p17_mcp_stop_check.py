"""feedback-680 P17 check: what the host shows after the MCP Server plugin is stopped while the switch is on.

Usage:
  py -3.12 -I tools/feedback-680/p17_mcp_stop_check.py SERIAL start
  py -3.12 -I tools/feedback-680/p17_mcp_stop_check.py SERIAL state
  py -3.12 -I tools/feedback-680/p17_mcp_stop_check.py SERIAL stop MODE [--seconds 45] [--swipe X1,Y1,X2,Y2[,MS]] [--tap X,Y]
      [--via-recents [--from-home]]
  py -3.12 -I tools/feedback-680/p17_mcp_stop_check.py SERIAL recents [--shot PNG]
  py -3.12 -I tools/feedback-680/p17_mcp_stop_check.py SERIAL settings [--shot PNG]
  py -3.12 -I tools/feedback-680/p17_mcp_stop_check.py SERIAL off | finish

start    brings the host to the front, starts a helper script in it and turns the MCP Server switch on (the helper
         calls McpServerTool.connect only while the plugin inspects as AVAILABLE; a stopped plugin is woken first
         through its wake activity, as the "Activate" button of the drawer guide does), then waits for RUNNING.
state    prints one line: plugin pid, the plugin package's FLAG_STOPPED, the drawer state (McpServerUiState), the switch
         (McpServerUiPolicy.checked), the drawer subtitle when not running, the last status code, isNormallyClosed, the
         inspected availability and the plugin center enable / suspended state.
stop     stops the plugin one way and prints every state change for SECONDS seconds, then the McpServerSession /
         PluginAutoWake lines of logcat and the ActivityManager lines naming the plugin (force-stop, kill, remove task).
         MODE: force-stop (am force-stop), crash (am crash on the ":mcp_server" process, which holds the session: it dies
         without FLAG_STOPPED, as in a low memory kill), swipe (adb input swipe X1,Y1 -> X2,Y2, e.g. a recents card), tap (adb input tap, e.g. "clear all" in
         recents), none (only observe, after a manual step). When the host process itself is gone at the end
         (a clear-all also ends AutoJs6), the host is opened again and the state after its automatic restore is printed.
         --via-recents: opens recents first (KEYCODE_APP_SWITCH) and then swipes / taps there. ColorOS freezes AutoJs6
         in the background, so the helper cannot answer meanwhile: only process ids are followed, and the host is
         brought to the front afterwards to print the state it shows then. --from-home: goes home before opening
         recents (ColorOS spares the app recents was opened from when "clear all" is tapped).
recents  opens the plugin's settings page from the host, goes home, opens recents and saves a screenshot, to locate
         cards and the "clear all" button. Every activity of the plugin is excludeFromRecents, so it never has a card.

The host is brought to the front through its own launcher activity: a debug host also has the LeakCanary launcher, and
resolving the launcher intent then gives the system chooser.
settings opens the plugin's settings page from the host (as the drawer's "Settings" button does), saves a screenshot
         of it and prints the state afterwards (opening the page starts the plugin process, which clears FLAG_STOPPED).
off      turns the switch off. finish: turns it off, ends the helper and removes its files.

Needs a debuggable host (run-as). Installs nothing. Prints no endpoints or tokens (only their count).
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import devplugin_project_run as dev  # noqa: E402

PKG = dev.PKG
PLUGIN = 'io.github.supermonster003.autojs6.plugin.mcp.server'
DIR = f'/data/user/0/{PKG}/files'
HELPER_SCRIPT = 'files/f680-p17-mcp.js'
CMD_FILE = 'files/f680-p17-cmd.json'
CMD_TMP = 'files/f680-p17-cmd.tmp'
RES_FILE = 'files/f680-p17-res.json'
SAMPLES = (0.5, 1, 1.5, 2, 3, 4, 5, 6, 8, 10, 12, 15, 18, 22, 26, 30, 35, 40, 45, 50, 55, 60, 70, 80, 90)

HELPER = r"""
let ctx = context.getApplicationContext();
let mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
let PLUGIN = '%PLUGIN%';
let DIR = '%DIR%';
let McpServerTool = org.autojs.autojs.app.tool.McpServerTool;
let Inspector = org.autojs.autojs.core.plugin.mcp.McpServerPluginInspector.INSTANCE;
let Store = org.autojs.autojs.core.plugin.center.PluginEnableStore.INSTANCE;
let Wake = org.autojs.autojs.core.plugin.center.PluginWakeManager.INSTANCE;
function onMain(fn) {
    let box = { done: false, value: null, error: null };
    mainHandler.post(new java.lang.Runnable({ run() {
        try { box.value = fn(); } catch (e) { box.error = String(e); }
        box.done = true;
    } }));
    let until = Date.now() + 30000;
    while (!box.done && Date.now() < until) sleep(20);
    return box;
}
let tool = onMain(() => new McpServerTool(ctx)).value;
function inspected() { try { return String(Inspector.inspect(ctx).getState()); } catch (e) { return 'error ' + e; } }
function stoppedFlag() {
    try {
        let info = ctx.getPackageManager().getApplicationInfo(PLUGIN, 0);
        return (info.flags & android.content.pm.ApplicationInfo.FLAG_STOPPED) != 0;
    } catch (e) { return null; }
}
function state() {
    let v = tool.getState().getValue();
    let ui = String(v.getState());
    let st = v.getStatus();
    let sub = McpServerTool.Companion.subtitle(ctx, v);
    return {
        ui: ui, checked: !!tool.isConnected(), status: String(st.getState()),
        code: st.getLastErrorCode() == null ? null : String(st.getLastErrorCode()),
        error: st.getLastError() == null ? null : String(st.getLastError()).substring(0, 120),
        endpoints: st.getEndpoints().size(),
        subtitle: ui == 'RUNNING' || sub == null ? null : String(sub),
        normallyClosed: !!tool.isNormallyClosed(), inspected: inspected(), stopped: stoppedFlag(),
        enabled: !!Store.isEnabled(ctx, PLUGIN, true), suspended: !!Store.isSuspended(ctx, PLUGIN),
    };
}
function waitUi(names, ms) {
    let until = Date.now() + ms;
    let s = state();
    while (names.indexOf(s.ui) < 0 && Date.now() < until) { sleep(300); s = state(); }
    return s;
}
function wake() {
    let intent = Wake.buildWakeIntent(ctx, PLUGIN);
    if (intent == null) return 'no wake activity';
    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
    let r = onMain(() => { ctx.startActivity(intent); return true; });
    sleep(1500);
    return r.error;
}
function on() {
    let before = inspected();
    let woke = null;
    if (before == 'ACTIVATION_REQUIRED') { woke = wake(); }
    let now = inspected();
    if (now != 'AVAILABLE') return { error: 'plugin inspects as ' + now, before: before, woke: woke };
    let r = onMain(() => tool.connect());
    let s = waitUi(['RUNNING', 'FAILED', 'INCOMPATIBLE', 'HOST_UNAVAILABLE'], 40000);
    s.before = before; s.woke = woke; s.connectError = r.error;
    return s;
}
function openSettings() {
    let intent = new android.content.Intent('org.autojs.plugin.mcp.server.action.OPEN_SETTINGS').setPackage(PLUGIN)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
    return { error: onMain(() => { ctx.startActivity(intent); return true; }).error };
}
function handle(cmd) {
    switch (cmd.op) {
        case 'state': return state();
        case 'on': return on();
        case 'off': onMain(() => tool.disconnect()); return waitUi(['STOPPED'], 15000);
        case 'settings': return openSettings();
        case 'quit': return { done: true };
    }
    return { error: 'unknown op ' + cmd.op };
}
let seq = 0;
let idleUntil = Date.now() + 30 * 60000;
while (Date.now() < idleUntil) {
    let file = new java.io.File(DIR + '/f680-p17-cmd.json');
    if (file.exists()) {
        let cmd = null;
        try { cmd = JSON.parse(String(files.read(file.getPath()))); } catch (e) { cmd = null; }
        if (cmd != null && cmd.seq > seq) {
            seq = cmd.seq;
            let result;
            try { result = handle(cmd) || {}; } catch (e) { result = { error: String(e) }; }
            result.seq = seq;
            files.write(DIR + '/f680-p17-res.tmp', JSON.stringify(result));
            new java.io.File(DIR + '/f680-p17-res.tmp').renameTo(new java.io.File(DIR + '/f680-p17-res.json'));
            idleUntil = Date.now() + 30 * 60000;
            if (cmd.op == 'quit') break;
        }
    }
    sleep(120);
}
"""


def run_as(serial, command, stdin=None):
    return dev.adb(serial, 'shell', f'run-as {PKG} sh -c "{command}"', stdin=stdin, check=False)


def send(serial, op, timeout=60):
    seq = int(time.time() * 1000) % 2_000_000_000
    run_as(serial, f'cat > {CMD_TMP} && mv {CMD_TMP} {CMD_FILE}', stdin=json.dumps({'op': op, 'seq': seq}).encode())

    def result():
        text = dev.shell(serial, f'run-as {PKG} cat {RES_FILE} 2>/dev/null').strip()
        try:
            value = json.loads(text) if text.startswith('{') else None
        except ValueError:
            return None
        return value if value and value.get('seq') == seq else None

    return dev.wait_for(result, timeout, 0.2)


def helper_alive(serial):
    return bool(send(serial, 'state', timeout=4))


def bring_host_to_front(serial):
    out = dev.shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN '
                            f'-c android.intent.category.LAUNCHER {PKG}')
    names = [line.strip() for line in out.splitlines() if line.strip().startswith(PKG + '/') and 'leakcanary' not in line]
    dev.shell(serial, f'am start -W -n {names[0]}' if names else f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(2)


def start_helper(serial):
    # A running helper is used as it is: the screen stays where it is (recents opened by the "recents" command).
    if helper_alive(serial):
        return True
    bring_host_to_front(serial)
    run_as(serial, f'mkdir -p files && cat > {HELPER_SCRIPT}', stdin=HELPER.replace('%PLUGIN%', PLUGIN).replace('%DIR%', DIR).encode())
    run_as(serial, f'rm -f {CMD_FILE} {RES_FILE}')
    dev.shell(serial, f'am start -n {dev.RUN_INTENT} -e path /data/user/0/{PKG}/{HELPER_SCRIPT}')
    return bool(dev.wait_for(lambda: helper_alive(serial), 30, 0.5))


def pid(serial, package):
    return dev.shell(serial, f'pidof {package}').strip() or '-'


def plugin_pids(serial):
    """Main process / server process (":mcp_server", which holds the session binder)."""
    return f"{pid(serial, PLUGIN)}/{pid(serial, PLUGIN + ':mcp_server')}"


def describe(s, plugin_pid):
    if not s:
        return 'no answer from the helper'
    if s.get('error') and 'ui' not in s:
        return f"error {s['error']}"
    sub = f" subtitle \"{s['subtitle']}\"" if s.get('subtitle') else ''
    return (f"plugin pids {plugin_pid}, FLAG_STOPPED {s.get('stopped')}, drawer {s.get('ui')} switch "
            f"{'on' if s.get('checked') else 'off'}{sub}, status {s.get('status')} code {s.get('code')}, "
            f"normallyClosed {s.get('normallyClosed')}, inspected {s.get('inspected')}, "
            f"enabled {s.get('enabled')} suspended {s.get('suspended')}, endpoints {s.get('endpoints')}")


def key_of(s, plugin_pid):
    if not s:
        return None
    return (plugin_pid, s.get('stopped'), s.get('ui'), s.get('checked'), s.get('code'), s.get('normallyClosed'),
            s.get('inspected'), s.get('enabled'), s.get('suspended'), s.get('error'))


LOG_PATTERN = re.compile(r'McpServerSession|PluginAutoWake|PluginWake|McpServer(?:Tool|Owner)')


def plugin_log_lines(serial):
    out = dev.adb(serial, 'logcat', '-d', '-b', 'main,system,events', '-v', 'time', check=False, timeout=60)
    lines = []
    for line in out.splitlines():
        if LOG_PATTERN.search(line) or ((PLUGIN in line or PKG in line) and re.search(
                r'Force stopping|Killing|am_kill|am_proc_died|am_force_stop|remove task|removeTask|am_proc_start|'
                r'Start proc|cleanUpRemovedTask|appDiedLocked|ProcessRecord.*died|athena|hans|freeze', line, re.I)):
            lines.append(re.sub(r'\s+', ' ', line)[:230])
    return lines


def observe_pids(serial, seconds, started, host_pid):
    """Follows only process ids (the helper is frozen with the host in the background)."""
    last = None
    for at in SAMPLES:
        if at > seconds:
            break
        delay = started + at - time.monotonic()
        if delay > 0:
            time.sleep(delay)
        now = f'host {pid(serial, PKG)}, plugin {plugin_pids(serial)}'
        if now != last:
            print(f'  t={time.monotonic() - started:5.1f}s {now}')
            last = now
    return pid(serial, PKG) == host_pid


def observe(serial, seconds, started, host_pid):
    last = None
    for at in SAMPLES:
        if at > seconds:
            break
        delay = started + at - time.monotonic()
        if delay > 0:
            time.sleep(delay)
        plugin_pid = plugin_pids(serial)
        now_host = pid(serial, PKG)
        if now_host != host_pid:
            print(f'  t={time.monotonic() - started:5.1f}s host pid {host_pid} -> {now_host}')
            return False
        s = send(serial, 'state', timeout=8)
        k = key_of(s, plugin_pid)
        if k != last:
            print(f'  t={time.monotonic() - started:5.1f}s {describe(s, plugin_pid)}')
            last = k
    return True


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('command', choices=['start', 'state', 'stop', 'recents', 'settings', 'off', 'finish'])
    parser.add_argument('mode', nargs='?', default='force-stop', choices=['force-stop', 'crash', 'swipe', 'tap', 'none'])
    parser.add_argument('--seconds', type=int, default=45)
    parser.add_argument('--swipe', default='')
    parser.add_argument('--tap', default='')
    parser.add_argument('--shot', default='')
    parser.add_argument('--via-recents', action='store_true')
    parser.add_argument('--from-home', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    match = re.search(r'versionCode=(\d+)', dev.shell(serial, f'dumpsys package {PKG}'))
    plugin_match = re.search(r'versionCode=(\d+)', dev.shell(serial, f'dumpsys package {PLUGIN}'))
    print(f"device {serial}: API {dev.shell(serial, 'getprop ro.build.version.sdk').strip()}, host versionCode "
          f"{match.group(1) if match else '?'}, MCP Server versionCode {plugin_match.group(1) if plugin_match else '?'}")

    if args.command == 'finish':
        if helper_alive(serial):
            print(f"off: {describe(send(serial, 'off', 30), plugin_pids(serial))}")
            send(serial, 'quit', 10)
        run_as(serial, f'rm -f {HELPER_SCRIPT} {CMD_FILE} {CMD_TMP} {RES_FILE} files/f680-p17-res.tmp')
        print('finish: helper ended, files removed')
        return 0
    if not start_helper(serial):
        print('helper: FAIL, the helper script did not answer')
        return 1
    if args.command == 'state':
        print(f"state: {describe(send(serial, 'state'), plugin_pids(serial))}")
        return 0
    if args.command == 'start':
        s = send(serial, 'on', 70)
        ok = bool(s) and s.get('ui') == 'RUNNING'
        extra = f" (before: inspected {s.get('before')}, wake {s.get('woke')})" if s else ''
        print(f"start: {'PASS' if ok else 'FAIL'}, {describe(s, plugin_pids(serial))}{extra}")
        return 0 if ok else 1
    if args.command == 'off':
        print(f"off: {describe(send(serial, 'off', 30), plugin_pids(serial))}")
        return 0
    if args.command == 'settings':
        r = send(serial, 'settings')
        time.sleep(3)
        if args.shot:
            with open(args.shot, 'wb') as out:
                out.write(subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)
        focus = re.search(r'mCurrentFocus=\S+ \S+ (\S+)\}', dev.shell(serial, 'dumpsys window | grep mCurrentFocus'))
        print(f"settings: opened (error {r.get('error') if r else 'no answer'}), focus {focus.group(1) if focus else '?'}, "
              f"screenshot {'saved' if args.shot else 'not requested'}")
        dev.shell(serial, 'input keyevent KEYCODE_BACK')
        time.sleep(2)
        print(f"after the settings page: {describe(send(serial, 'state'), plugin_pids(serial))}")
        return 0
    if args.command == 'recents':
        r = send(serial, 'settings')
        time.sleep(2.5)
        dev.shell(serial, 'input keyevent KEYCODE_HOME')
        time.sleep(1.5)
        dev.shell(serial, 'input keyevent KEYCODE_APP_SWITCH')
        time.sleep(2.5)
        if args.shot:
            with open(args.shot, 'wb') as out:
                out.write(subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)
        print(f"recents: settings opened (error {r.get('error') if r else 'no answer'}), plugin pids {plugin_pids(serial)}, "
              f"screenshot {'saved' if args.shot else 'not requested'}")
        return 0

    # stop
    before = send(serial, 'state')
    print(f"before: {describe(before, plugin_pids(serial))}")
    dev.adb(serial, 'logcat', '-c', '-b', 'main,system,events', check=False)
    host_before = pid(serial, PKG)
    if args.via_recents:
        if args.from_home:
            dev.shell(serial, 'input keyevent KEYCODE_HOME')
            time.sleep(1.5)
        dev.shell(serial, 'input keyevent KEYCODE_APP_SWITCH')
        time.sleep(2.5)
    started = time.monotonic()
    if args.mode == 'force-stop':
        dev.shell(serial, f'am force-stop {PLUGIN}')
    elif args.mode == 'crash':
        # The server process holds the session binder; it dies without FLAG_STOPPED, as in a low memory kill.
        dev.shell(serial, f"am crash {pid(serial, PLUGIN + ':mcp_server')}")
    elif args.mode == 'swipe':
        x1, y1, x2, y2, *ms = (int(v) for v in args.swipe.split(','))
        dev.shell(serial, f"input swipe {x1} {y1} {x2} {y2} {ms[0] if ms else 350}")
    elif args.mode == 'tap':
        x, y = (int(v) for v in args.tap.split(','))
        dev.shell(serial, f'input tap {x} {y}')
    print(f'stop: {args.mode}')
    host_survived = (observe_pids if args.via_recents else observe)(serial, args.seconds, started, host_before)
    package = dev.shell(serial, f'dumpsys package {PLUGIN}')
    flag = re.search(r'User 0:.*?\bstopped=(\w+)', package)
    print(f"package manager: stopped={flag.group(1) if flag else '?'}")
    for line in plugin_log_lines(serial)[:24]:
        print(f'  log {line}')
    if not host_survived:
        print('host: the AutoJs6 process ended too; opening it again')
        time.sleep(3)
        if not start_helper(serial):
            print('helper: FAIL after the host restart')
            return 1
        time.sleep(4)
        print(f"after host restart: {describe(send(serial, 'state'), plugin_pids(serial))}")
    elif args.via_recents:
        bring_host_to_front(serial)
        time.sleep(3)
        s = send(serial, 'state', timeout=20)
        print(f"after reopening the host: {describe(s, plugin_pids(serial)) if s else 'no answer from the helper'}")
    return 0


if __name__ == '__main__':
    sys.exit(main())
