"""3-Probe P2.3 device check: the drawer switch of the debug service, driven by the instrumentation test
`DebugAdapterToolDeviceTest` (roadmap P2.3, T100 - T103), with the plugin process killed from adb.

Usage:
  py -3.12 -I tools/debug/debug_adapter_switch_check.py SERIAL [--without-plugin]

Needs the debuggable AutoJs6 app build and its instrumentation package (`:app:assembleAppDebug`,
`:app:assembleAppDebugAndroidTest`) installed.

Without `--without-plugin` (3-Probe Debugger installed, a debuggable build):
  1. bring the host to the front and run `theSwitchOpensClosesAndRebindsAKilledPlugin` with `externalKill true`: the
     test activates and enables the plugin, opens the listener through the drawer item and logs the process id of
     `:debug_adapter`;
  2. kill that process with `run-as` from adb (SELinux keeps the instrumentation itself from running `run-as` on some
     images, such as AVD_API_24); where `run-as` may not signal the app either (XQ-AT72, Android 12) and the API level is
     30 or higher, end it with `am crash` instead;
  3. the test waits for the rebind (a new process, the listener running again), closes the switch and puts the enable
     choice and the listener state back.
With `--without-plugin` (3-Probe Debugger not installed): runs `withoutThePluginTheSwitchLeadsToTheInstallWizard`.

Prints PASS / FAIL / INFO per step and key values only.
"""
import argparse
import re
import subprocess
import sys
import time

PKG = 'org.autojs.autojs6'
PLUGIN_PKG = 'io.github.supermonster003.autojs6.plugin.three.probe.debugger'
RUNNER = f'{PKG}.test/androidx.test.runner.AndroidJUnitRunner'
TEST = 'org.autojs.autojs.app.tool.DebugAdapterToolDeviceTest'
TAG = 'DebugAdapterToolDeviceTest'
KILL_REQUEST = re.compile(TAG + r'\s*: kill request (\d+)')
PORTS = re.compile(TAG + r'\s*: (ports .*)')


def adb(serial, *args, check=True, timeout=120):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


def wait_for(predicate, timeout, interval=0.5):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def report(label, ok, detail=''):
    print(f"{label}: {'PASS' if ok else 'FAIL'}" + (f' ({detail})' if detail else ''))
    return 0 if ok else 1


def installed(serial, package):
    # `pm path` now and then answers empty on a busy device; ask a few times. zh-CN: 设备忙时 `pm path` 偶尔返回空, 多问几次.
    return bool(wait_for(lambda: shell(serial, f'pm path {package}').strip().startswith('package:'), 5, 1))


def bring_host_to_front(serial):
    out = shell(serial, f'cmd package resolve-activity --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if '/' in line and ' ' not in line.strip()]
    if lines:
        shell(serial, f'am start -W -n {lines[-1]}')
    else:
        shell(serial, f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(2)


def tag_lines(serial):
    return adb(serial, 'logcat', '-d', '-s', f'{TAG}:I', check=False).splitlines()


def first_match(serial, pattern):
    for line in tag_lines(serial):
        match = pattern.search(line)
        if match:
            return match
    return None


def outcome(output):
    """The verdict of `am instrument -w`: (passed, detail). zh-CN: `am instrument -w` 的结论."""
    if re.search(r'^OK \(1 test\)', output, re.M):
        return True, 'OK (1 test)'
    for line in output.splitlines():
        if 'Error' in line or 'Exception' in line or 'FAILURES' in line or 'Killed' in line:
            return False, line.strip()[:300]
    return False, (output.strip().splitlines() or ['no output'])[-1][:300]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--without-plugin', action='store_true')
    args = parser.parse_args()
    serial = args.serial

    for package in (PKG, f'{PKG}.test'):
        if not installed(serial, package):
            print(f'{package} installed: FAIL')
            return 1
    plugin_present = installed(serial, PLUGIN_PKG)
    if plugin_present == args.without_plugin:
        print(f"3-Probe Debugger {'absent' if args.without_plugin else 'installed'}: FAIL")
        return 1
    bring_host_to_front(serial)
    adb(serial, 'logcat', '-c', check=False)

    if args.without_plugin:
        output = adb(serial, 'shell', f'am instrument -w -e class {TEST}#withoutThePluginTheSwitchLeadsToTheInstallWizard {RUNNER}',
                     check=False, timeout=240)
        ok, detail = outcome(output)
        failures = report('switch without the plugin opens the install wizard', ok, detail)
        print(f"P2.3 drawer switch (without the plugin): {'PASS' if failures == 0 else 'FAIL'}")
        return failures

    if 'DEBUGGABLE' not in shell(serial, f'dumpsys package {PLUGIN_PKG}'):
        print('3-Probe Debugger is a debuggable build: FAIL')
        return 1
    command = ['adb', '-s', serial, 'shell',
               f'am instrument -w -e class {TEST}#theSwitchOpensClosesAndRebindsAKilledPlugin -e externalKill true {RUNNER}']
    process = subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    failures = 0
    try:
        request = wait_for(lambda: first_match(serial, KILL_REQUEST) or (process.poll() is not None and 'gone'), 120)
        if not request or request == 'gone':
            failures += report('switch opens the listener', False, 'no kill request from the test')
        else:
            failures += report('switch opens the listener', True)
            pid = request.group(1)
            def ended():
                return pid not in shell(serial, f'pidof {PLUGIN_PKG}:debug_adapter').split()
            method = 'run-as kill -9'
            shell(serial, f'run-as {PLUGIN_PKG} kill -9 {pid}')
            gone = wait_for(ended, 5)
            if not gone and int(shell(serial, 'getprop ro.build.version.sdk').strip() or 0) >= 30:
                method = 'am crash (run-as may not signal the app)'
                shell(serial, f'am crash {pid}')
                gone = wait_for(ended, 10)
            failures += report('kill :debug_adapter from adb', bool(gone), method)
        output = process.communicate(timeout=240)[0].decode('utf-8', 'replace').replace('\r', '')
    except subprocess.TimeoutExpired:
        process.kill()
        output = 'timed out'
    ok, detail = outcome(output)
    ports = first_match(serial, PORTS)
    if ok and ports:
        print(f'INFO {ports.group(1)}')
    failures += report('rebind after the kill, switch closes again', ok and bool(ports), detail if not ok else '')
    shell(serial, 'input keyevent KEYCODE_HOME')
    print(f"P2.3 drawer switch: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
