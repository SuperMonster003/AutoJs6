"""3-Probe Q148 A device check: the warning of 3-Probe Debugger and the force-stop guide on the debug service entry of
the home drawer, driven by the instrumentation tests in `DebugAdapterToolDeviceTest`.

Usage:
  py -3.12 -I tools/debug/debug_adapter_guide_check.py SERIAL --case warning [--inject] [--out DIR]
  py -3.12 -I tools/debug/debug_adapter_guide_check.py SERIAL --case lift [--out DIR]
  py -3.12 -I tools/debug/debug_adapter_guide_check.py SERIAL --case stopped [--out DIR]

Needs the debuggable AutoJs6 app build and its instrumentation package (`:app:assembleAppDebug`,
`:app:assembleAppDebugAndroidTest`) and 3-Probe Debugger installed.

--case warning runs `aWarningOfThePluginShowsOnTheDrawerItem`: the switch opens the listener, the background restriction
  warning of the plugin shows in the subtitle and the description dialog of the item with one toast, "Go to Settings"
  opens the app info of the plugin, and a restart shows the warning again without a second toast. On a system that
  restricts a newly installed plugin (HyperOS) the warning is the plugin's own: the test first waits up to 150 s for the
  restriction (`RUN_ANY_IN_BACKGROUND`), which HyperOS lifts while the plugin is on screen and restores about a minute
  after it left; elsewhere pass --inject, and the test feeds the same text of the plugin to the owner.
--case lift runs `aLiftedRestrictionClearsTheWarning` and needs someone at the device: with the warning shown the test
  opens the app info of the plugin, the person sets its battery use to "No restrictions" and goes back to AutoJs6, and
  the warning leaves the drawer item without a toast (up to 3 minutes). Uninstalling the plugin afterwards resets it.
--case stopped runs `aPluginForceStoppedWhileOnIsRecoveredThenExplained`: the plugin is force-stopped while the switch is
  on and comes back by itself, a second force-stop within the backoff shows "Force-stopped, activation required" with the
  switch intent kept, and the guide of the switch opens the app info of the plugin with "Go to Settings".

The screenshots the test takes (/data/local/tmp/probe-host-guide-*.png) are pulled into --out (default: the current
directory) and deleted from the device. Prints PASS / FAIL / INFO per step and key values only.
"""
import argparse
import os
import re
import subprocess
import sys
import time

PKG = 'org.autojs.autojs6'
PLUGIN_PKG = 'io.github.supermonster003.autojs6.plugin.three.probe.debugger'
RUNNER = f'{PKG}.test/androidx.test.runner.AndroidJUnitRunner'
TEST = 'org.autojs.autojs.app.tool.DebugAdapterToolDeviceTest'
TAG = 'DebugAdapterToolDeviceTest'
CASES = {
    'warning': 'aWarningOfThePluginShowsOnTheDrawerItem',
    'lift': 'aLiftedRestrictionClearsTheWarning',
    'stopped': 'aPluginForceStoppedWhileOnIsRecoveredThenExplained',
}
INFO = re.compile(TAG + r'\s*: ((?:warning|recovered|restricted|lifted|waiting) .*)')
SHOT = re.compile(TAG + r'\s*: screenshot (\S+)')
REMOTE = '/data/local/tmp/probe-host-guide-{}.png'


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


def outcome(output):
    """The verdict of `am instrument -w`: (passed, detail). zh-CN: `am instrument -w` 的结论."""
    if re.search(r'^OK \(1 test\)', output, re.M):
        return True, 'OK (1 test)'
    if re.search(r'^OK \(0 tests\)', output, re.M) or 'AssumptionViolated' in output:
        return False, 'skipped (assumption not met)'
    for line in output.splitlines():
        if 'Error' in line or 'Exception' in line or 'FAILURES' in line or 'Killed' in line:
            return False, line.strip()[:300]
    return False, (output.strip().splitlines() or ['no output'])[-1][:300]


def background_mode(serial):
    out = shell(serial, f'cmd appops get {PLUGIN_PKG} RUN_ANY_IN_BACKGROUND').strip()
    match = re.search(r'RUN_ANY_IN_BACKGROUND: (\w+)', out)
    return match.group(1) if match else 'default'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--case', choices=sorted(CASES), required=True)
    parser.add_argument('--inject', action='store_true', help='feed the warning text to the owner (warning case)')
    parser.add_argument('--out', default='.')
    args = parser.parse_args()
    serial = args.serial

    for package in (PKG, f'{PKG}.test', PLUGIN_PKG):
        if not installed(serial, package):
            print(f'{package} installed: FAIL')
            return 1
    if args.case in ('warning', 'lift'):
        print(f'INFO RUN_ANY_IN_BACKGROUND of the plugin before the run: {background_mode(serial)}')
    if args.case == 'lift':
        print('INFO when the app info of 3-Probe Debugger opens: set its battery use to "No restrictions", then go back to AutoJs6')
    # A listener left over from an earlier run would be adopted without reporting its warnings again; the test activates
    # the plugin, so its listener starts anew. zh-CN: 先前运行留下的监听会被接管而不再报告警告; 测试会激活插件, 使其监听重新启动.
    shell(serial, f'am force-stop {PLUGIN_PKG}')
    bring_host_to_front(serial)
    adb(serial, 'logcat', '-c', check=False)

    extra = '-e warning inject ' if args.inject else '-e lift wait ' if args.case == 'lift' else ''
    output = adb(serial, 'shell', f'am instrument -w -e class {TEST}#{CASES[args.case]} {extra}{RUNNER}', check=False, timeout=600)
    ok, detail = outcome(output)
    lines = adb(serial, 'logcat', '-d', '-s', f'{TAG}:I', check=False).splitlines()
    for line in lines:
        match = INFO.search(line)
        if match:
            print(f'INFO {match.group(1)}')
    shots = [m.group(1) for m in (SHOT.search(line) for line in lines) if m]
    failures = report(f'{args.case} ({"injected" if args.inject else "real"})' if args.case == 'warning' else args.case, ok, detail)

    os.makedirs(args.out, exist_ok=True)
    pulled = 0
    for name in dict.fromkeys(shots):
        remote = REMOTE.format(name)
        local = os.path.join(args.out, f'probe-host-guide-{name}.png')
        if subprocess.run(['adb', '-s', serial, 'pull', remote, local], capture_output=True).returncode == 0:
            pulled += 1
        shell(serial, f'rm -f {remote}')
    print(f'INFO screenshots pulled: {pulled} of {len(shots)}')
    shell(serial, 'input keyevent KEYCODE_HOME')
    print(f"Q148 A {args.case}: {'PASS' if failures == 0 else 'FAIL'}")
    return failures


if __name__ == '__main__':
    sys.exit(main())
