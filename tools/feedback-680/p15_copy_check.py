"""feedback-680 P15 check: copy all log entries on the log page after the global console was filled with long entries.

Usage:
  py -3.12 -I tools/feedback-680/p15_copy_check.py SERIAL [--entries 4096] [--chars 1000] [--rounds 5]
      [--via-menu] [--export-check] [--label TEXT] [--shot PNG]

Steps: stop the host, bring it to the front, run a script through RunIntentActivity that clears the global console and
prints ENTRIES entries of about CHARS characters each (ASCII mixed with CJK and an emoji), open the log page, then copy
ROUNDS times. Each round either calls GlobalConsole.copyAll on the main thread from a script (default) or opens the
overflow menu with KEYCODE_MENU and picks the first item ("Copy", --via-menu). A round passes when the host process is
still the same pid and the clipboard holds a non-empty text that is the tail of the joined entries; it prints the
copied length in characters and in UTF-8 bytes, and counts FATAL EXCEPTION / TransactionTooLargeException /
FAILED BINDER TRANSACTION lines in logcat since the round started (the lines themselves are not printed).
Every round first puts a marker on the clipboard, so a copy that did not happen fails instead of reading an older text.

Fixed hosts (P15.1) copy only the newest entries that fit the budget. Script rounds pass the application context, so the
partial copy notice is a toast; --via-menu rounds get the notice dialog of the log page, which Back dismisses after
the round (--shot saves a screenshot of it in round 1).

--export-check: calls ConsoleImpl.export(uri) (what "Export" on the log page runs after the system file picker) with a
file Uri of the app and compares the file with the joined entries (length and hash).

Needs a debuggable host (run-as). Installs nothing; removes its files from the app at the end.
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
LOG_ACTIVITY = f'{PKG}/org.autojs.autojs.ui.log.LogActivity'
DIR = f'/data/user/0/{PKG}/files'
FILL_SCRIPT = 'files/f680-p15-fill.js'
COPY_SCRIPT = 'files/f680-p15-copy.js'
READ_SCRIPT = 'files/f680-p15-read.js'
EXPORT_SCRIPT = 'files/f680-p15-export.js'
FILL_DONE = 'files/f680-p15-fill.txt'
COPY_RESULT = 'files/f680-p15-copy.json'
READ_RESULT = 'files/f680-p15-read.json'
EXPORT_RESULT = 'files/f680-p15-export.json'
EXPORT_FILE = 'files/f680-p15-export.txt'
MARK_SCRIPT = 'files/f680-p15-mark.js'
MARK_RESULT = 'files/f680-p15-mark.json'

COMMON = """
let gc = org.autojs.autojs.AutoJs.Companion.getInstance().getGlobalConsole();
let mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
function onMain(fn) {
    let box = { done: false, value: null, error: null };
    mainHandler.post(new java.lang.Runnable({ run() {
        try { box.value = fn(); } catch (e) { box.error = String(e); }
        box.done = true;
    } }));
    let until = Date.now() + 60000;
    while (!box.done && Date.now() < until) sleep(20);
    return box;
}
// Clipboard reads need the window focus: RunIntentActivity and the clipboard overlay of Android 13+ hold it for a while.
function hasFocus() {
    let ctx = gc.getContext();
    return ctx instanceof android.app.Activity && ctx.hasWindowFocus();
}
function waitFocus(ms) {
    let until = Date.now() + ms;
    while (Date.now() < until) {
        if (onMain(() => hasFocus()).value) break;
        sleep(250);
    }
    sleep(200);
}
// Each round first puts a marker on the clipboard, so a copy that did not happen is not taken for the previous round's text.
let MARKER = 'p15-marker-%MARK%';
function markClip() {
    return onMain(() => org.autojs.autojs.util.ClipboardUtils.setClip(gc.getContext(), MARKER));
}
// A denied read (no window focus: the clipboard overlay of Android 13+, a dialog of another app) returns null; retry.
function readClip() {
    waitFocus(3000);
    let until = Date.now() + 30000;
    let box = null;
    while (Date.now() < until) {
        box = onMain(() => {
            let clip = org.autojs.autojs.util.ClipboardUtils.getClip(gc.getContext());
            return clip == null ? null : String(clip);
        });
        if (box.value != null && box.value !== MARKER) break;
        sleep(500);
    }
    return box;
}
function utf8Length(s) { return new java.lang.String(s).getBytes('UTF-8').length; }
function joined() { return String(gc.joinLogEntries(true)); }
function describe(clip) {
    let all = joined();
    let result = { clipChars: clip == null ? -1 : clip.length, allChars: all.length, isMarker: clip === MARKER };
    if (clip != null && clip !== MARKER) {
        result.clipBytes = utf8Length(clip);
        result.isTail = all.indexOf(clip) >= 0;
        result.lines = clip.length == 0 ? 0 : clip.split('\\n').length;
        // Entries of the filled log in the clip; a clip with none came from elsewhere (an emulator syncs the PC clipboard).
        result.p15Entries = (clip.match(/p15#\\d+ /g) || []).length;
    }
    return result;
}
"""

FILL = COMMON + """
onMain(() => gc.clear());
sleep(300);
let unit = 'p15 long entry abcdefghij 0123456789 中文日志内容测试 \\uD83D\\uDE00 ';
let body = '';
while (body.length < %CHARS%) body += unit;
body = body.substring(0, %CHARS%);
for (let i = 0; i < %ENTRIES%; i++) gc.println(android.util.Log.DEBUG, 'p15#' + i + ' ' + body);
sleep(500);
files.write('%DIR%/f680-p15-fill.txt', JSON.stringify({ count: gc.logEntries.size(), chars: joined().length }));
"""

COPY = COMMON + """
waitFocus(15000);
markClip();
// Fixed hosts take the context to report to: the application context keeps the partial copy notice a toast, so no
// dialog is left on the log page (the --via-menu rounds cover the dialog).
let appContext = gc.getContext().getApplicationContext();
let hasContextOverload = false;
try { gc.getClass().getMethod('copyAll', android.content.Context); hasContextOverload = true; } catch (e) { /* older host */ }
let copied = onMain(() => { if (hasContextOverload) gc.copyAll(appContext); else gc.copyAll(); return true; });
let box = readClip();
files.write('%DIR%/f680-p15-copy.json', JSON.stringify(Object.assign({ error: copied.error || box.error, done: copied.done }, describe(box.value))));
"""

MARK = COMMON + """
let marked = markClip();
files.write('%DIR%/f680-p15-mark.json', JSON.stringify({ error: marked.error, done: marked.done }));
"""

READ = COMMON + """
let box = readClip();
files.write('%DIR%/f680-p15-read.json', JSON.stringify(Object.assign({ error: box.error }, describe(box.value))));
"""

EXPORT = COMMON + """
let all = joined();
let file = new java.io.File('%DIR%/f680-p15-export.txt');
// The log page's "Export" path: ConsoleImpl.export(uri) writes through the content resolver (a file Uri here).
let box = onMain(() => { gc.export(android.net.Uri.fromFile(file)); return true; });
let text = String(files.read(file.getPath()));
files.write('%DIR%/f680-p15-export.json', JSON.stringify({
    error: box.error,
    same: text === all, fileChars: text.length, allChars: all.length,
    fileHash: new java.lang.String(text).hashCode(), allHash: new java.lang.String(all).hashCode(),
}));
"""

# Budget bytes per char as ConsoleClipBudget counts them: max(UTF-8, UTF-16) of each code point.
PROBE = COMMON + """
let unit = 'p15 long entry abcdefghij 0123456789 中文日志内容测试 \\uD83D\\uDE00 ';
function budgetOf(s) {
    let n = 0;
    for (let i = 0; i < s.length; i++) {
        let c = s.charCodeAt(i);
        if (c >= 0xD800 && c <= 0xDBFF) { n += 4; i++; } else if (c < 0x800) n += 2; else n += 3;
    }
    return n;
}
let unitBudget = budgetOf(unit);
let rows = [];
[%SIZES%].forEach(kb => {
    let units = Math.floor(kb * 1024 / unitBudget);
    let parts = [];
    for (let i = 0; i < units; i++) parts.push(unit);
    let text = parts.join('');
    waitFocus(15000);
    let started = Date.now();
    let set = onMain(() => { org.autojs.autojs.util.ClipboardUtils.setClip(gc.getContext(), text); return true; });
    let row = { kb: kb, chars: text.length, utf8: utf8Length(text), setMs: Date.now() - started,
        setError: set.error == null ? null : String(set.error).replace(/:.*$/, '') };
    let box = readClip();
    row.readChars = box.value == null ? -1 : box.value.length;
    row.readError = box.error == null ? null : String(box.error).replace(/:.*$/, '');
    rows.push(row);
    onMain(() => { org.autojs.autojs.util.ClipboardUtils.setClip(gc.getContext(), 'p15'); return true; });
    sleep(1500);
});
files.write('%DIR%/f680-p15-probe.json', JSON.stringify({ unitBudget: unitBudget, rows: rows }));
"""
PROBE_SCRIPT = 'files/f680-p15-probe.js'
PROBE_RESULT = 'files/f680-p15-probe.json'


def put(serial, path, text):
    dev.adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {path}"', stdin=text.encode(), check=False)


def run_script(serial, path):
    dev.shell(serial, f'am start -n {dev.RUN_INTENT} -e path /data/user/0/{PKG}/{path}')


def read_json(serial, path):
    text = dev.shell(serial, f'run-as {PKG} cat {path} 2>/dev/null').strip()
    try:
        return json.loads(text) if text.startswith('{') else None
    except ValueError:
        return None


def host_pid(serial):
    return dev.shell(serial, f'pidof {PKG}').strip()


def logcat_counts(serial):
    out = dev.shell(serial, 'logcat -d -b main,system,crash')
    return {
        'fatal': len(re.findall(r'FATAL EXCEPTION', out)),
        'ttle': len(re.findall(r'TransactionTooLargeException', out)),
        'binder': len(re.findall(r'FAILED BINDER TRANSACTION', out)),
    }


def first_crash_lines(serial, limit=12):
    out = dev.shell(serial, 'logcat -d -b crash')
    lines = [line for line in out.splitlines() if 'AndroidRuntime' in line or 'at ' in line or 'Exception' in line]
    return [re.sub(r'^.*?(AndroidRuntime|System.err)\s*:\s*', '', line) for line in lines[:limit]]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--entries', type=int, default=4096)
    parser.add_argument('--chars', type=int, default=1000)
    parser.add_argument('--rounds', type=int, default=5)
    parser.add_argument('--via-menu', action='store_true')
    parser.add_argument('--export-check', action='store_true')
    parser.add_argument('--label', default='')
    parser.add_argument('--shot', default='', help='--via-menu: save a screenshot after the copy of round 1')
    parser.add_argument('--probe', default='', help='comma separated budget sizes in KB: set the clipboard directly')
    args = parser.parse_args()
    serial = args.serial
    match = re.search(r'versionCode=(\d+)', dev.shell(serial, f'dumpsys package {PKG}'))
    print(f"device {serial}: API {dev.shell(serial, 'getprop ro.build.version.sdk').strip()}, "
          f"host versionCode {match.group(1) if match else '?'} {args.label}".rstrip())
    sub = {'%ENTRIES%': str(args.entries), '%CHARS%': str(args.chars), '%DIR%': DIR, '%SIZES%': args.probe,
           '%MARK%': str(int(time.time()))}
    if args.probe:
        script = PROBE
        for key, value in sub.items():
            script = script.replace(key, value)
        put(serial, PROBE_SCRIPT, script)
        try:
            dev.shell(serial, f'run-as {PKG} rm -f {PROBE_RESULT}')
            dev.bring_host_to_front(serial)
            dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
            time.sleep(2)
            pid = host_pid(serial)
            dev.shell(serial, 'logcat -c -b main,system,crash')
            run_script(serial, PROBE_SCRIPT)
            result = dev.wait_for(lambda: read_json(serial, PROBE_RESULT), 120 + 60 * len(args.probe.split(',')), 1)
            alive = host_pid(serial)
            print(f'probe: host pid {pid} -> {alive or "none"}; logcat {logcat_counts(serial)}')
            if not result:
                print('probe: FAIL, no result')
                return 1
            print(f"probe: budget bytes per unit {result['unitBudget']}")
            for row in result['rows']:
                print(f"  {row['kb']:>5} KB budget: {row['chars']} chars / {row['utf8']} UTF-8 bytes; "
                      f"set {'OK' if not row['setError'] else row['setError']} in {row['setMs']} ms; "
                      f"read back {row['readChars']} chars{'' if not row['readError'] else ' ' + row['readError']}")
            return 0
        finally:
            dev.shell(serial, f'run-as {PKG} rm -f {PROBE_SCRIPT} {PROBE_RESULT}')

    def fill(template):
        for key, value in sub.items():
            template = template.replace(key, value)
        return template

    put(serial, FILL_SCRIPT, fill(FILL))
    put(serial, COPY_SCRIPT, fill(COPY))
    put(serial, READ_SCRIPT, fill(READ))
    put(serial, EXPORT_SCRIPT, fill(EXPORT))
    put(serial, MARK_SCRIPT, fill(MARK))
    failures = 0
    try:
        dev.shell(serial, f'am force-stop {PKG}')
        dev.bring_host_to_front(serial)
        time.sleep(2)
        dev.shell(serial, f'run-as {PKG} rm -f {FILL_DONE}')
        run_script(serial, FILL_SCRIPT)
        filled = dev.wait_for(lambda: read_json(serial, FILL_DONE), 300, 1)
        if not filled:
            print('fill: FAIL, no result')
            return 1
        print(f"fill: {filled['count']} entries, joined {filled['chars']} chars")
        dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
        time.sleep(3)
        pid = host_pid(serial)
        for round_no in range(1, args.rounds + 1):
            dev.shell(serial, 'logcat -c -b main,system,crash')
            dev.shell(serial, f'run-as {PKG} rm -f {COPY_RESULT} {READ_RESULT}')
            dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
            time.sleep(1)
            if args.via_menu:
                dev.shell(serial, f'run-as {PKG} rm -f {MARK_RESULT}')
                run_script(serial, MARK_SCRIPT)
                marked = dev.wait_for(lambda: read_json(serial, MARK_RESULT), 60, 0.5)
                dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
                time.sleep(1.5)
                # A blind ENTER after MENU copies nothing when the menu did not open, so wait for the popup window first.
                for _ in range(4):
                    dev.shell(serial, 'input keyevent KEYCODE_MENU')
                    time.sleep(1.2)
                    if 'PopupWindow' in (dev.shell(serial, 'dumpsys window | grep mCurrentFocus') or ''):
                        break
                    dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
                    time.sleep(1.5)
                else:
                    print(f'round {round_no}: overflow menu did not open')
                dev.shell(serial, 'input keyevent KEYCODE_ENTER')
                time.sleep(5)
                if args.shot and round_no == 1:
                    with open(args.shot, 'wb') as out:
                        out.write(subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'],
                                                 capture_output=True, timeout=60).stdout)
                    print(f'round 1: screenshot saved ({os.path.getsize(args.shot)} bytes)')
                # A fixed host shows the partial copy notice; Back dismisses it (or leaves the log page, reopened below).
                dev.shell(serial, 'input keyevent KEYCODE_BACK')
                time.sleep(1)
                copy = {'error': None if marked and not marked.get('error') else 'marker not set', 'done': True}
            else:
                run_script(serial, COPY_SCRIPT)
                copy = dev.wait_for(lambda: read_json(serial, COPY_RESULT), 90, 0.5)
            time.sleep(1.5)
            counts = logcat_counts(serial)
            alive = host_pid(serial)
            if not alive or alive != pid:
                failures += 1
                print(f'round {round_no}: FAIL, host process gone (pid {pid} -> {alive or "none"}); logcat {counts}')
                for line in first_crash_lines(serial):
                    print(f'    {line}')
                return 1
            if args.via_menu:
                # The clipboard overlay of Android 13+ takes the focus for a few seconds and reads are denied without it.
                read = None
                for _ in range(6):
                    dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
                    time.sleep(1)
                    dev.shell(serial, f'run-as {PKG} rm -f {READ_RESULT}')
                    run_script(serial, READ_SCRIPT)
                    read = dev.wait_for(lambda: read_json(serial, READ_RESULT), 60, 0.5)
                    if read and read.get('clipChars', -1) >= 0:
                        break
                    time.sleep(3)
            else:
                read = copy
            ok = (bool(copy) and not copy.get('error') and bool(read) and not read.get('isMarker')
                  and read.get('clipChars', -1) > 0 and read.get('isTail'))
            failures += 0 if ok else 1
            detail = ('clipboard still holds the marker (nothing copied)' if read and read.get('isMarker') else
                      f"clip {read.get('clipChars')} chars / {read.get('clipBytes')} UTF-8 bytes / {read.get('lines')} lines "
                      f"({read.get('p15Entries')} filled entries) of {read.get('allChars')} chars" if read else 'no read result')
            print(f"round {round_no}: {'PASS' if ok else 'FAIL'}, {detail}; copy error {copy.get('error') if copy else 'no result'}; "
                  f"logcat {counts}")
            time.sleep(1)
        if args.export_check:
            dev.shell(serial, f'run-as {PKG} rm -f {EXPORT_RESULT} {EXPORT_FILE}')
            run_script(serial, EXPORT_SCRIPT)
            exported = dev.wait_for(lambda: read_json(serial, EXPORT_RESULT), 120, 0.5)
            ok = bool(exported) and exported.get('same') and not exported.get('error')
            failures += 0 if ok else 1
            print(f"export: {'PASS' if ok else 'FAIL'}, " + (
                f"file {exported.get('fileChars')} chars, log {exported.get('allChars')} chars, "
                f"hash {'equal' if exported.get('fileHash') == exported.get('allHash') else 'different'}, "
                f"error {exported.get('error')}" if exported else 'no result'))
        print(f"summary: {'PASS' if failures == 0 else 'FAIL'} ({failures} failed)")
    finally:
        dev.shell(serial, f'run-as {PKG} rm -f {FILL_SCRIPT} {COPY_SCRIPT} {READ_SCRIPT} {EXPORT_SCRIPT} '
                          f'{FILL_DONE} {COPY_RESULT} {READ_RESULT} {EXPORT_RESULT} {EXPORT_FILE} {MARK_SCRIPT} {MARK_RESULT}')
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
