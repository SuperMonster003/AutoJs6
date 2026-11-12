"""feedback-680 P16.7 (Q103) device check: auto(mode) makes sure the accessibility service runs, like auto().

Usage:
  py -3.12 -I tools/feedback-680/p16_7_auto_mode_check.py SERIAL [--install APK [--fresh]] [--run off,on] [--expect fixed|old]

Steps, in order:
  --install APK  install a debuggable host APK with install -r -t -d (--fresh uninstalls the host first, which drops its
                 data; only for emulators, and storage access is granted again as a user does on the first launch).
  --run LIST     off  the accessibility service of AutoJs6 is off (force-stop, the service removed from the enabled list).
                      Three scripts, each run from RunIntentActivity with the host in the foreground:
                        mode-plain  auto("fast") without try / catch
                        mode        auto("fast") in try / catch that records the error and throws it again
                        auto        auto() the same way
                      Every script writes "before", then "after <mode>" when the call returned, and "exit" from
                      events.on("exit"). With --expect fixed (default): auto("fast") and auto() stop the script at that
                      line (no "after", an "exit"), with the same message, the accessibility settings in the foreground and
                      the service still off. With --expect old: auto("fast") returns ("after FAST") and auto() stops.
                 on   the service is enabled first (settings put, waiting for the bind); auto("fast") returns with the mode
                      FAST and auto() returns.
The enabled accessibility services and accessibility_enabled are put back at the end, and the test files removed. Nothing
on the device is tapped (only HOME between runs). Needs a debuggable host (run-as). Prints PASS / FAIL / INFO and key
values only.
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
PREFIX = 'f680-p167-'
A11Y_SERVICE = f'{PKG}/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher'
SETTINGS_KEYS = ('enabled_accessibility_services', 'accessibility_enabled')

# %CALL% is the call under test, %CATCH% "1" to record the error before it is thrown again.
SCRIPT = r"""'use strict';
let dir = String(context.getFilesDir().getAbsolutePath()) + '/%PREFIX%';
let nl = String.fromCharCode(10);
let write = (name, text, append) => {
    let w = new java.io.FileWriter(dir + name, append);
    try { w.write(text); } finally { w.close(); }
};
let mark = text => write('marks.txt', text + nl, true);
let mode = () => String(runtime.accessibilityBridge.getWindowRootPolicy().getMode());
events.on('exit', () => mark('exit'));
mark('before ' + mode());
if ('%CATCH%' === '1') {
    try {
        %CALL%;
    } catch (e) {
        write('error.txt', String(e && e.message !== undefined ? e.message : e), false);
        mark('stopped');
        throw e;
    }
} else {
    %CALL%;
}
mark('after ' + mode());
"""

VARIANTS = {
    'mode-plain': ('auto("fast")', '0'),
    'mode': ('auto("fast")', '1'),
    'auto': ('auto()', '1'),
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


def service_off(serial, original):
    shell(serial, f'am force-stop {PKG}')
    others = [s for s in original['enabled_accessibility_services'].split(':') if s and s != 'null' and s != A11Y_SERVICE]
    put_settings(serial, {'enabled_accessibility_services': ':'.join(others) or 'null'})
    return wait_for(lambda: not bound(serial), 10, 0.5) is not None or not bound(serial)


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


def resumed(serial):
    for line in shell(serial, 'dumpsys activity activities').splitlines():
        if 'topResumedActivity' in line or 'mResumedActivity' in line:
            parts = [p for p in line.split() if '/' in p]
            return parts[0].rstrip('}') if parts else line.strip()
    return '?'


def push_scripts(serial):
    for name, (call, catch) in VARIANTS.items():
        body = SCRIPT.replace('%PREFIX%', PREFIX).replace('%CALL%', call).replace('%CATCH%', catch)
        adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{PREFIX}{name}.js"', data=body.encode('utf-8'))


def run_variant(serial, name):
    run_as(serial, f'rm -f files/{PREFIX}marks.txt files/{PREFIX}error.txt')
    shell(serial, f'am start -W -f 0x10008000 -n {launcher_activity(serial)}')
    time.sleep(2)
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{PREFIX}{name}.js')
    marks = wait_for(lambda: (lambda t: t if 'exit' in t.split() else None)(run_as(serial, f'cat files/{PREFIX}marks.txt 2>/dev/null')), 30)
    time.sleep(1)
    rows = [line.strip() for line in run_as(serial, f'cat files/{PREFIX}marks.txt 2>/dev/null').splitlines() if line.strip()]
    error = run_as(serial, f'cat files/{PREFIX}error.txt 2>/dev/null').strip()
    top = resumed(serial)
    return {'marks': rows, 'error': error, 'top': top, 'finished': marks is not None}


def check(label, ok, detail):
    print(f"{label}: {'PASS' if ok else 'FAIL'} {detail}")
    return 0 if ok else 1


def run_off(serial, original, expect):
    failures = 0
    results = {}
    for name in VARIANTS:
        if not service_off(serial, original):
            print(f'off/{name}: FAIL the service is still bound')
            failures += 1
            continue
        r = run_variant(serial, name)
        results[name] = r
        still_off = not bound(serial) and A11Y_SERVICE not in shell(serial, 'settings get secure enabled_accessibility_services')
        returned = any(m.startswith('after') for m in r['marks'])
        stopped = r['finished'] and not returned
        settings_top = 'com.android.settings' in r['top']
        if expect == 'old' and name.startswith('mode'):
            failures += check(f'off/{name} (old build)', r['finished'] and returned, f"marks {r['marks']}, top {r['top']}")
        else:
            failures += check(f'off/{name} stops at the call', stopped, f"marks {r['marks']}")
            failures += check(f'off/{name} accessibility settings in front', settings_top, r['top'])
        failures += check(f'off/{name} service still off (not enabled automatically)', still_off, '')
        if r['error']:
            print(f"off/{name}: INFO message {r['error'][:200]}")
        shell(serial, 'input keyevent KEYCODE_HOME')
        time.sleep(1)
    if expect != 'old' and 'mode' in results and 'auto' in results:
        a, b = results['mode']['error'], results['auto']['error']
        failures += check('off: auto("fast") and auto() give the same message', bool(a) and a == b, '')
    return failures


def run_on(serial):
    failures = 0
    shell(serial, f'am force-stop {PKG}')
    if not service_on(serial):
        return check('on: service bound', False, '')
    print('on: PASS service bound')
    for name in ('mode', 'auto'):
        r = run_variant(serial, name)
        expected = 'after FAST' if name == 'mode' else 'after '
        returned = any(m.startswith(expected) for m in r['marks'])
        failures += check(f'on/{name} returns and the script continues', r['finished'] and returned and not r['error'],
                          f"marks {r['marks']}")
        shell(serial, 'input keyevent KEYCODE_HOME')
        time.sleep(1)
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--install')
    parser.add_argument('--fresh', action='store_true')
    parser.add_argument('--run', default='')
    parser.add_argument('--expect', choices=('fixed', 'old'), default='fixed')
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    failures = 0
    if args.install:
        failures += install(args.serial, args.install, args.fresh)
    scenarios = [s.strip() for s in args.run.split(',') if s.strip()]
    if scenarios:
        print(f'host versionCode {version_code(args.serial)}, sdk {shell(args.serial, "getprop ro.build.version.sdk").strip()}')
        original = a11y_settings(args.serial)
        try:
            shell(args.serial, 'input keyevent KEYCODE_WAKEUP')
            shell(args.serial, 'wm dismiss-keyguard')
            push_scripts(args.serial)
            for scenario in scenarios:
                failures += run_off(args.serial, original, args.expect) if scenario == 'off' else run_on(args.serial)
        finally:
            shell(args.serial, f'am force-stop {PKG}')
            put_settings(args.serial, original)
            run_as(args.serial, f'rm -f files/{PREFIX}*')
            left = run_as(args.serial, f'ls files | grep {PREFIX}').strip()
            same = a11y_settings(args.serial) == original
            failures += check('restore: accessibility settings put back, test files removed', same and not left, '')
    raise SystemExit(1 if failures else 0)


if __name__ == '__main__':
    main()
