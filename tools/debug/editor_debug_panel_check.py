"""3-Probe Debugger P8 device check: the debug panel of the editor, driven by the instrumentation tests in
`EditorDebugPanelDeviceTest` (P8.1 - P8.4, and the data breakpoints of P10.2e), `EditorDebugUiDeviceTest` (the P1.9
flow on the panel) and `EditorE4FixesDeviceTest` (the fixes after the look of the maintainer, P8.5 E4: breakpoints follow
their lines, the unsaved text is debugged, the panel and its dialogs look like the editor; the Ace cases skip without the
Ace Editor plugin).

Usage:
  py -3.12 -I tools/debug/editor_debug_panel_check.py SERIAL [--tests panel,ui,e4] [--case [CLASS#]NAME] [--shots PREFIX] [--out DIR]

Needs the debuggable AutoJs6 app build and its instrumentation package (`:app:assembleAppDebug`,
`:app:assembleAppDebugAndroidTest`) installed on the device. The host is brought to the front first (a frozen or
throttled background process makes the editor tests flaky, see the notes of the host on device tests).

--tests  which classes run: panel (EditorDebugPanelDeviceTest), ui (EditorDebugUiDeviceTest), e4 (EditorE4FixesDeviceTest);
         default panel and ui.
--case   one test method only, of EditorDebugPanelDeviceTest unless a class key comes first (for example
         variablesExpandAndChange, dataBreakpointConditionDisableAndGone for P10.2e, or e4#nativeDebugsUnsavedText).
--shots  also runs `screenshotsLightAndDark` and the screenshots of the other tests, saved by the test as
         /data/local/tmp/probe-p8-panel-PREFIX-*.png; they are pulled into --out (default: the current directory) and
         deleted from the device.

Prints PASS / FAIL per test with the first line of a failure, and the counts. Never prints scripts or evaluated values.
"""
import argparse
import os
import re
import subprocess
import sys
import time

PKG = 'org.autojs.autojs6'
RUNNER = f'{PKG}.test/androidx.test.runner.AndroidJUnitRunner'
CLASSES = {
    'panel': 'org.autojs.autojs.ui.edit.debug.EditorDebugPanelDeviceTest',
    'ui': 'org.autojs.autojs.ui.edit.debug.EditorDebugUiDeviceTest',
    'e4': 'org.autojs.autojs.ui.edit.debug.EditorE4FixesDeviceTest',
}
REMOTE_PREFIX = '/data/local/tmp/probe-p8-panel-'


def adb(serial, *args, check=True, timeout=120):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def installed(serial, package):
    return f'package:{package}' in shell(serial, f'pm list packages {package}').split()


def bring_host_to_front(serial):
    shell(serial, f'am force-stop {PKG}')
    shell(serial, f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(3)


def parse(output):
    """Results of `am instrument -r`: [(test, passed, first line of the failure)], the final code line.
    zh-CN: `am instrument -r` 的结果: [(用例, 是否通过, 失败的第一行)], 以及最终状态行."""
    results = []
    current = {}
    stack = []
    for line in output.split('\n'):
        if line.startswith('INSTRUMENTATION_STATUS: test='):
            current['test'] = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS: stack='):
            stack = [line.split('=', 1)[1].strip()]
        elif line.startswith('INSTRUMENTATION_STATUS_CODE:'):
            code = int(line.split(':', 1)[1].strip())
            test = current.get('test')
            if code in (0, -2, -3, -4) and test:
                detail = stack[0] if stack else ''
                if code == -3:
                    results.append((test, None, 'ignored'))
                elif code == -4:
                    results.append((test, None, 'assumption failed: ' + detail[:160]))
                else:
                    results.append((test, code == 0, detail[:240]))
                stack = []
            current = {} if code != 1 else current
    final = next((line for line in output.split('\n') if line.startswith('INSTRUMENTATION_CODE') or line.startswith('INSTRUMENTATION_FAILED')), '')
    return results, final


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--tests', default='panel,ui')
    parser.add_argument('--case')
    parser.add_argument('--shots')
    parser.add_argument('--out', default='.')
    args = parser.parse_args()
    serial = args.serial
    if args.shots and not re.fullmatch(r'[A-Za-z0-9._-]+', args.shots):
        raise SystemExit('--shots: letters, digits, dot, underscore and hyphen only')
    for package in (PKG, PKG + '.test'):
        if not installed(serial, package):
            print(f'{package} installed: FAIL')
            return 1
    classes = [CLASSES[name.strip()] for name in args.tests.split(',') if name.strip()]
    if args.case:
        key, name = args.case.split('#', 1) if '#' in args.case else ('panel', args.case)
        classes = [CLASSES[key] + '#' + name]
    extra = f'-e p8Shots {args.shots} ' if args.shots else ''
    shell(serial, f'rm -f {REMOTE_PREFIX}*.png')
    bring_host_to_front(serial)
    started = time.time()
    output = adb(serial, 'shell', f"am instrument -w -r -e class {','.join(classes)} {extra}{RUNNER}", check=False, timeout=1800)
    results, final = parse(output)
    passed = failed = skipped = 0
    for test, ok, detail in results:
        if ok is None:
            skipped += 1
            print(f'SKIP {test}: {detail}')
        elif ok:
            passed += 1
            print(f'PASS {test}')
        else:
            failed += 1
            print(f'FAIL {test}: {detail}')
    print(f'INFO tests: {passed} passed, {failed} failed, {skipped} skipped, {time.time() - started:.0f} s')
    if not results:
        print('FAIL no test result: ' + (final or output.strip()[-300:]))
        failed += 1
    if args.shots:
        remote = [line.strip() for line in shell(serial, f'ls {REMOTE_PREFIX}{args.shots}-*.png').split('\n') if line.strip().endswith('.png')]
        os.makedirs(args.out, exist_ok=True)
        pulled = 0
        for path in remote:
            if subprocess.run(['adb', '-s', serial, 'pull', path, os.path.join(args.out, os.path.basename(path))], capture_output=True).returncode == 0:
                pulled += 1
            shell(serial, f'rm -f {path}')
        print(f'INFO screenshots pulled: {pulled} of {len(remote)}')
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
