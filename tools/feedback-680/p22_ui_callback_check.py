"""feedback-680 P22 (Q91) device check: an exception thrown by a JS callback on the UI thread ends that script only.

Usage:
  py -3.12 -I tools/feedback-680/p22_ui_callback_check.py SERIAL [--install APK [--fresh]] [--run click,post,two] [--a11y]
      [--expect fixed|old]

A JS function or object given where a Java interface is expected (view.setOnClickListener(function ...), new
java.lang.Runnable({ ... })) becomes an interface proxy. From 6.8.0 to the fix an exception thrown by such a proxy on the
UI thread reached the looper and ended the whole process (6.7.0 ended only the script).

Steps, in order:
  --install APK  install a debuggable host APK with install -r -t -d (--fresh uninstalls the host first, which drops its
                 data; only for emulators, and storage access is granted again as a user does on the first launch).
  --run LIST     each scenario starts a new host process (force-stop, launcher activity), then from RunIntentActivity a
                 heartbeat script (a counter written every 500 ms for 25 s) and the scenario script:
                   click  a "ui" script whose button has a click listener (setOnClickListener with a JS function) that
                          throws; a Runnable posted to the button clicks it (performClick), so nothing is tapped.
                   post   a script posts a JS Runnable that throws to a Handler of the main looper and waits 15 s.
                   two    two "ui" scripts share the main thread: A sets the throwing click listener, then B starts
                          (a counter written every 300 ms), then A clicks its button. The exception goes to A, the
                          script that made the listener: A ends, B goes on (until the fix took the script at the call,
                          the newest UI script, B, was ended).
                 With --expect fixed (default): the scenario script ends ("exit" mark, no "timeout" mark) within 10 s,
                 the host process keeps its pid, no FATAL EXCEPTION in the crash buffer, the heartbeat goes on, and the
                 console (logcat tag GlobalConsole) shows the exception. With --expect old: the process dies and the crash
                 buffer holds the exception.
  --a11y         enable the accessibility service of AutoJs6 before every scenario (force-stop removes it) and check that
                 it is still bound afterwards (the crash handler turns it off when the main thread crashes).
The accessibility settings are put back and the test files removed at the end. Nothing on the device is tapped. Needs a
debuggable host (run-as). Prints PASS / FAIL / INFO and key values only.
"""
import argparse
import hashlib
import subprocess
import sys
import time
from pathlib import Path

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
FILES = f'/data/user/0/{PKG}/files'
PREFIX = 'f680-p22-'
A11Y_SERVICE = f'{PKG}/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher'
SETTINGS_KEYS = ('enabled_accessibility_services', 'accessibility_enabled')
MESSAGE = 'f680-p22 thrown on the UI thread'

COMMON = r"""let dir = String(context.getFilesDir().getAbsolutePath()) + '/%PREFIX%';
let nl = String.fromCharCode(10);
let write = (name, text, append) => {
    let w = new java.io.FileWriter(dir + name, append);
    try { w.write(text); } finally { w.close(); }
};
let mark = text => write('%NAME%-marks.txt', text + nl, true);
"""

SCRIPTS = {
    'heartbeat': r"""'use strict';
%COMMON%
let n = 0;
events.on('exit', () => mark('exit ' + n));
let id = setInterval(() => { n++; write('heartbeat.txt', String(n), false); }, 500);
setTimeout(() => clearInterval(id), 25000);
""",
    'click': r""""ui";
%COMMON%
events.on('exit', () => mark('exit'));
ui.layout('<vertical><button id="b" text="f680-p22"/></vertical>');
ui.b.setOnClickListener(function (view) {
    mark('thrown');
    throw new java.lang.IllegalStateException('%MESSAGE% (click listener)');
});
mark('start');
ui.b.post(new java.lang.Runnable({
    run: function () {
        ui.b.performClick();
        mark('after-click');
    },
}));
setTimeout(() => mark('timeout'), 15000);
""",
    'post': r"""'use strict';
%COMMON%
events.on('exit', () => mark('exit'));
mark('start');
new android.os.Handler(android.os.Looper.getMainLooper()).post(new java.lang.Runnable({
    run: function () {
        mark('thrown');
        throw new java.lang.IllegalStateException('%MESSAGE% (Runnable)');
    },
}));
setTimeout(() => mark('timeout'), 15000);
""",
    'two-a': r""""ui";
%COMMON%
events.on('exit', () => mark('exit'));
ui.layout('<vertical><button id="b" text="f680-p22 A"/></vertical>');
ui.b.setOnClickListener(function (view) {
    mark('thrown');
    throw new java.lang.IllegalStateException('%MESSAGE% (click listener of A)');
});
mark('start');
let go = setInterval(() => {
    if (!new java.io.File(dir + 'two-go').exists()) return;
    clearInterval(go);
    ui.b.post(new java.lang.Runnable({ run: () => ui.b.performClick() }));
}, 200);
setTimeout(() => mark('timeout'), 20000);
""",
    'two-b': r""""ui";
%COMMON%
events.on('exit', () => mark('exit'));
ui.layout('<vertical><text text="f680-p22 B"/></vertical>');
let n = 0;
let id = setInterval(() => { n++; write('two-b-beat.txt', String(n), false); }, 300);
setTimeout(() => { clearInterval(id); mark('done'); }, 20000);
mark('start');
""",
}


def adb(serial, *args, check=True, timeout=600, data=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout, input=data)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace(chr(13), '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def run_as(serial, command):
    return shell(serial, f'run-as {PKG} sh -c "{command}"')


def version_code(serial):
    for line in shell(serial, f'dumpsys package {PKG}').splitlines():
        line = line.strip()
        if line.startswith('versionCode='):
            return line.split()[0].split('=', 1)[1]
    return '?'


def install(serial, apk, fresh):
    if fresh:
        shell(serial, f'pm uninstall {PKG}')
    out = adb(serial, 'install', '-r', '-t', '-d', str(apk), check=False)
    ok = 'Success' in out
    if ok and fresh:
        sdk = int(shell(serial, 'getprop ro.build.version.sdk').strip() or 0)
        if sdk >= 30:
            shell(serial, f'appops set --uid {PKG} MANAGE_EXTERNAL_STORAGE allow')
        else:
            for name in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
                shell(serial, f'pm grant {PKG} android.permission.{name}')
        if sdk >= 33:
            shell(serial, f'pm grant {PKG} android.permission.POST_NOTIFICATIONS')
    md5 = hashlib.md5(Path(apk).read_bytes()).hexdigest()[:8]
    print(f"install {Path(apk).name} (md5 {md5}{', fresh, storage access granted' if fresh else ''}): "
          f"{'PASS' if ok else 'FAIL ' + out.strip()[-200:]}, versionCode {version_code(serial)}")
    return 0 if ok else 1


def wait_for(predicate, timeout, interval=0.5):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def a11y_settings(serial):
    return {name: shell(serial, f'settings get secure {name}').strip() for name in SETTINGS_KEYS}


def put_settings(serial, values):
    for name, value in values.items():
        shell(serial, f'settings put secure {name} {value}' if value and value != 'null' else f'settings delete secure {name}')


def bound(serial):
    return 'label=AutoJs6' in shell(serial, 'dumpsys accessibility | grep -i "Bound services"')


def service_on(serial):
    shell(serial, f'settings put secure enabled_accessibility_services {A11Y_SERVICE}')
    shell(serial, 'settings put secure accessibility_enabled 1')
    if wait_for(lambda: bound(serial), 20, 1.0):
        return True
    shell(serial, 'settings put secure enabled_accessibility_services null')
    time.sleep(1)
    shell(serial, f'settings put secure enabled_accessibility_services {A11Y_SERVICE}')
    return bool(wait_for(lambda: bound(serial), 20, 1.0))


def launcher_activity(serial):
    out = shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    return lines[0] if lines else f'{PKG}/org.autojs.autojs.ui.main.MainActivity'


def pid(serial):
    return shell(serial, f'pidof {PKG}').strip()


def push_scripts(serial):
    for name, body in SCRIPTS.items():
        text = body.replace('%COMMON%', COMMON).replace('%PREFIX%', PREFIX).replace('%NAME%', name).replace('%MESSAGE%', MESSAGE)
        adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{PREFIX}{name}.js"', data=text.encode('utf-8'))


def marks(serial, name):
    return [line.strip() for line in run_as(serial, f'cat files/{PREFIX}{name}-marks.txt 2>/dev/null').splitlines() if line.strip()]


def heartbeat(serial):
    text = run_as(serial, f'cat files/{PREFIX}heartbeat.txt 2>/dev/null').strip()
    return int(text) if text.isdigit() else 0


def counter(serial, name):
    text = run_as(serial, f'cat files/{PREFIX}{name} 2>/dev/null').strip()
    return int(text) if text.isdigit() else 0


def run_script(serial, name):
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{PREFIX}{name}.js')


def check(label, ok, detail):
    print(f"{label}: {'PASS' if ok else 'FAIL'} {detail}")
    return 0 if ok else 1


def run_scenario(serial, name, a11y, expect):
    failures = 0
    shell(serial, f'am force-stop {PKG}')
    run_as(serial, f'rm -f files/{PREFIX}*-marks.txt files/{PREFIX}heartbeat.txt files/{PREFIX}two-go files/{PREFIX}two-b-beat.txt')
    if a11y and not service_on(serial):
        print(f'{name}: FAIL the accessibility service could not be enabled')
        return 1
    shell(serial, f'am start -W -f 0x10008000 -n {launcher_activity(serial)}')
    time.sleep(3)
    before = pid(serial)
    shell(serial, 'logcat -b crash -c')
    shell(serial, 'logcat -b main -c')
    run_script(serial, 'heartbeat')
    if not wait_for(lambda: heartbeat(serial) >= 2, 15):
        print(f'{name}: FAIL the heartbeat script did not start')
        return 1
    if name == 'two':
        return failures + run_two(serial, before, a11y, expect)
    run_script(serial, name)
    thrown = wait_for(lambda: 'thrown' in marks(serial, name), 15)
    start = time.time()
    if expect == 'fixed':
        ended = wait_for(lambda: 'exit' in marks(serial, name), 10)
        took = time.time() - start
        beat = heartbeat(serial)
        time.sleep(3)
        beat_after = heartbeat(serial)
        after = pid(serial)
        rows = marks(serial, name)
        crash = shell(serial, 'logcat -b crash -d')
        console = shell(serial, 'logcat -b main -d -s GlobalConsole')
        failures += check(f'{name}: thrown and the script ended', bool(thrown) and ended is not None and 'timeout' not in rows,
                          f"marks {','.join(rows)}, exit {took:.1f} s after the throw" if ended else f"marks {','.join(rows)}")
        failures += check(f'{name}: process alive', bool(before) and after == before, f'pid {before} -> {after or "none"}')
        failures += check(f'{name}: no crash', 'FATAL EXCEPTION' not in crash, 'crash buffer empty' if not crash.strip() else 'crash buffer has entries')
        failures += check(f'{name}: other script goes on', beat_after > beat, f'heartbeat {beat} -> {beat_after}')
        failures += check(f'{name}: console shows the exception', MESSAGE in console, 'GlobalConsole has the message' if MESSAGE in console else 'message not found')
        if a11y:
            failures += check(f'{name}: accessibility service still bound', bound(serial), '')
    else:
        died = wait_for(lambda: pid(serial) != before, 15)
        rows = marks(serial, name)
        crash = shell(serial, 'logcat -b crash -d')
        failures += check(f'{name}: thrown', bool(thrown), f"marks {','.join(rows)}")
        failures += check(f'{name}: process died (old behavior)', died is not None, f'pid {before} -> {pid(serial) or "none"}')
        failures += check(f'{name}: crash buffer has the exception', MESSAGE in crash, 'FATAL EXCEPTION with the message' if MESSAGE in crash else 'not found')
        if a11y:
            print(f'{name}: INFO accessibility service bound after the crash: {bound(serial)}')
    wait_for(lambda: not pid(serial) or any(r.startswith('exit') for r in marks(serial, 'heartbeat')), 30, 1.0)
    return failures


def run_two(serial, before, a11y, expect):
    failures = 0
    run_script(serial, 'two-a')
    if not wait_for(lambda: 'start' in marks(serial, 'two-a'), 15):
        print('two: FAIL script A did not start')
        return 1
    run_script(serial, 'two-b')
    if not wait_for(lambda: counter(serial, 'two-b-beat.txt') >= 3, 15):
        print('two: FAIL script B did not start')
        return 1
    run_as(serial, f'touch files/{PREFIX}two-go')
    thrown = wait_for(lambda: 'thrown' in marks(serial, 'two-a'), 15)
    start = time.time()
    if expect == 'old':
        died = wait_for(lambda: pid(serial) != before, 15)
        crash = shell(serial, 'logcat -b crash -d')
        failures += check('two: thrown', bool(thrown), f"marks A {','.join(marks(serial, 'two-a'))}")
        failures += check('two: process died (old behavior)', died is not None, f'pid {before} -> {pid(serial) or "none"}')
        failures += check('two: crash buffer has the exception', MESSAGE in crash, 'FATAL EXCEPTION with the message' if MESSAGE in crash else 'not found')
        return failures
    wait_for(lambda: 'exit' in marks(serial, 'two-a') or 'exit' in marks(serial, 'two-b'), 10)
    took = time.time() - start
    beat_b = counter(serial, 'two-b-beat.txt')
    beat = heartbeat(serial)
    time.sleep(3)
    beat_b_after = counter(serial, 'two-b-beat.txt')
    beat_after = heartbeat(serial)
    rows_a, rows_b = marks(serial, 'two-a'), marks(serial, 'two-b')
    after = pid(serial)
    crash = shell(serial, 'logcat -b crash -d')
    console = shell(serial, 'logcat -b main -d -s GlobalConsole')
    failures += check('two: thrown and script A (the creator) ended', bool(thrown) and 'exit' in rows_a and 'timeout' not in rows_a,
                      f"marks A {','.join(rows_a)}, {took:.1f} s after the throw")
    failures += check('two: script B (newer UI script) goes on', 'exit' not in rows_b and beat_b_after > beat_b,
                      f"marks B {','.join(rows_b)}, counter {beat_b} -> {beat_b_after}")
    failures += check('two: process alive', bool(before) and after == before, f'pid {before} -> {after or "none"}')
    failures += check('two: no crash', 'FATAL EXCEPTION' not in crash, 'crash buffer empty' if not crash.strip() else 'crash buffer has entries')
    failures += check('two: other script goes on', beat_after > beat, f'heartbeat {beat} -> {beat_after}')
    failures += check('two: console shows the exception', MESSAGE in console, 'GlobalConsole has the message' if MESSAGE in console else 'message not found')
    if a11y:
        failures += check('two: accessibility service still bound', bound(serial), '')
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--install')
    parser.add_argument('--fresh', action='store_true')
    parser.add_argument('--run', default='click,post')
    parser.add_argument('--a11y', action='store_true')
    parser.add_argument('--expect', choices=('fixed', 'old'), default='fixed')
    args = parser.parse_args()
    serial = args.serial
    failures = 0
    if args.install:
        failures += install(serial, args.install, args.fresh)
        if failures:
            return failures
    original = a11y_settings(serial)
    print(f'host versionCode {version_code(serial)}, expect {args.expect}, a11y {args.a11y}')
    try:
        push_scripts(serial)
        for name in [n.strip() for n in args.run.split(',') if n.strip()]:
            if name not in ('click', 'post', 'two'):
                print(f'{name}: FAIL unknown scenario')
                failures += 1
                continue
            failures += run_scenario(serial, name, args.a11y, args.expect)
    finally:
        shell(serial, 'input keyevent KEYCODE_HOME')
        shell(serial, f'am force-stop {PKG}')
        put_settings(serial, original)
        restored = a11y_settings(serial) == original
        run_as(serial, f'rm -f files/{PREFIX}*')
        left = run_as(serial, f'ls files | grep {PREFIX}').strip()
        failures += check('restore', restored and not left, f"accessibility settings {'restored' if restored else 'differ'}, "
                                                          f"test files {'removed' if not left else 'left'}")
    print(f"result: {'PASS' if not failures else f'FAIL ({failures})'}")
    return failures


if __name__ == '__main__':
    sys.exit(1 if main() else 0)
