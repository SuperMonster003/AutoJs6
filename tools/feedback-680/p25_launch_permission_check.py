"""feedback-680 P25.5: does a packed app name the missing permission when `app.launch` runs from the background (F32)?

Usage:
  py -3.12 -I -X utf8 tools/feedback-680/p25_launch_permission_check.py SERIAL [--label not-granted|granted]
      [--rebuild] [--grace 12] [--target com.android.settings] [--open-app-info] [--uninstall]

The host on the device packs a small project (permissions WAKE_LOCK + SYSTEM_ALERT_WINDOW, QUERY_ALL_PACKAGES so the
target is visible) through its build page (BuildActivity.buildApk, nothing on the screen is tapped), the APK is
installed with `adb install -r` and started. Its script logs READY; the HOME key then sends it to the background, it
waits until its own importance is no longer foreground / visible plus --grace seconds (past the system's grace period
for apps that just left the screen) and calls `app.launch(target)`.

One line per run: SYSTEM_ALERT_WINDOW and MIUI op 10021 ("background pop-up") as the system reports them, the
packed app's own view at launch time (importance, Settings.canDrawOverlays), whether the target became the top resumed
activity, the AppUtils warning (MAYBE_BLOCKED_IN_BACKGROUND with the permissions it names) and system lines about the
blocked start. PASS when the permissions are missing and the warning names them, or when they are granted and the
target comes up without a warning. Granting is done by hand on the phone between two runs (--open-app-info opens the
app's info page for that); the APK is built once and reused unless --rebuild.
"""
import argparse
import re
import subprocess
import sys
import tempfile
import time
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import p25_sign_timing as base  # noqa: E402

PROJECT = f'{base.SDCARD_DIR}/f680p25l'
PACKAGE = 'org.autojs.f680p25.launch'
APP_TAG = 'F680P25L'
SIGN_DELAY_PROP = 'debug.autojs6.apkbuilder.sign_delay_ms'

MAIN_JS = r'''
var Log = android.util.Log, T = '__APP_TAG__', SC = android.os.SystemClock, ctx = context.getApplicationContext();
function importance() {
    var info = new android.app.ActivityManager.RunningAppProcessInfo();
    android.app.ActivityManager.getMyMemoryState(info);
    return info.importance;
}
function shown(i) { return i == 100 || i == 200; }
Log.i(T, 'READY ' + SC.elapsedRealtime() + ' importance=' + importance());
var end = SC.elapsedRealtime() + 30000;
while (shown(importance()) && SC.elapsedRealtime() < end) sleep(200);
var backgroundAt = SC.elapsedRealtime();
sleep(__GRACE_MS__);
Log.i(T, 'LAUNCH ' + SC.elapsedRealtime() + ' importance=' + importance() + ' overlay='
    + android.provider.Settings.canDrawOverlays(ctx) + ' background_ms=' + (SC.elapsedRealtime() - backgroundAt));
var ret = app.launch('__TARGET__');
Log.i(T, 'LAUNCHED ' + SC.elapsedRealtime() + ' ret=' + ret);
sleep(8000);
Log.i(T, 'END');
'''


def project_json():
    permissions = ['android.permission.WAKE_LOCK', 'android.permission.SYSTEM_ALERT_WINDOW',
                   'android.permission.QUERY_ALL_PACKAGES']
    perms = ','.join(f'"{p}"' for p in permissions)
    return ('{"name":"F680P25L","packageName":"' + PACKAGE + '","versionName":"1.0.0","versionCode":1,'
            '"main":"main.js","abis":["arm64-v8a"],"libs":[],"signatureScheme":"V1 + V2",'
            f'"permissions":[{perms}]}}')


def build(serial, args, local_apk):
    base.shell(serial, f'setprop {SIGN_DELAY_PROP} 0')
    with tempfile.TemporaryDirectory() as tmp:
        (Path(tmp) / 'project.json').write_text(project_json(), encoding='utf-8')
        main = MAIN_JS.replace('__APP_TAG__', APP_TAG).replace('__GRACE_MS__', str(int(args.grace * 1000))) \
            .replace('__TARGET__', args.target)
        (Path(tmp) / 'main.js').write_text(main, encoding='utf-8')
        base.shell(serial, f"rm -rf '{PROJECT}'; mkdir -p '{PROJECT}'")
        base.adb(serial, 'push', str(Path(tmp) / 'project.json'), str(Path(tmp) / 'main.js'), PROJECT + '/')
    base.shell(serial, f'rm -f {base.STOP_FILE}')
    base.adb(serial, 'logcat', '-c', check=False)
    base.trigger(serial, PROJECT, '', False, 400)
    end, status = time.monotonic() + 420, None
    while time.monotonic() < end:
        log = base.adb(serial, 'logcat', '-d', '-v', 'threadtime', '-s', f'{base.TAG}:*', 'RemoteApkBuildClient:*',
                       check=False)
        if 'TRIGGER FAIL' in log:
            raise SystemExit('build not started: ' + [l for l in log.splitlines() if 'TRIGGER FAIL' in l][-1]
                             .split(': ', 1)[-1])
        match = base.RESULT_LINE.search(log)
        if match:
            status = match.group(1)
        if status and re.search(rf'{base.TAG}\s*: DUR ', log):
            break
        time.sleep(1)
    base.shell(serial, f'touch {base.STOP_FILE}')
    if status != 'SUCCEEDED':
        raise SystemExit(f'build {status or "timed out"}')
    remote = base.shell(serial, f"ls '{PROJECT}/build/'*.apk").strip().splitlines()
    if not remote:
        raise SystemExit('build output missing')
    base.adb(serial, 'pull', remote[0], str(local_apk))
    base.shell(serial, f"rm -rf '{PROJECT}/build'; rm -f {base.STOP_FILE}")
    with zipfile.ZipFile(local_apk) as apk:
        arsc = apk.read('resources.arsc')
        manifest = apk.read('AndroidManifest.xml')
    has_hint = b'text_app_launch_missing_miui_background_popup' in arsc
    declares = 'SYSTEM_ALERT_WINDOW'.encode('utf-16-le') in manifest or b'SYSTEM_ALERT_WINDOW' in manifest
    print(f'built {Path(remote[0]).name}: {local_apk.stat().st_size / 1048576:.1f} MB, runtime has the P25.5 strings: '
          f"{'yes' if has_hint else 'NO'}, declares SYSTEM_ALERT_WINDOW: {'yes' if declares else 'NO'}")
    if not has_hint or not declares:
        raise SystemExit('the packed app is not the one this check needs')


def installed(serial):
    return f'package:{PACKAGE}' in base.shell(serial, f'pm list packages {PACKAGE}')


def op_state(serial, op):
    out = base.shell(serial, f'appops get {PACKAGE} {op}').strip()
    if out.startswith('No operations'):
        return 'default'
    match = re.search(r':\s*(\w+)', out)
    return match.group(1) if match else (out.splitlines()[0][:40] if out else '-')


def top_resumed(serial):
    dump = base.shell(serial, 'dumpsys activity activities')
    match = re.search(r'topResumedActivity=ActivityRecord\{\S+ \S+ (\S+)', dump) \
        or re.search(r'mResumedActivity: ActivityRecord\{\S+ \S+ (\S+)', dump)
    return match.group(1) if match else '-'


def run(serial, args):
    base.shell(serial, f'am force-stop {PACKAGE}')
    base.shell(serial, 'input keyevent KEYCODE_HOME')
    base.shell(serial, f'am force-stop {args.target}')
    time.sleep(1)
    overlay_op, popup_op = op_state(serial, 'SYSTEM_ALERT_WINDOW'), op_state(serial, '10021')
    component = base.shell(serial, f'cmd package resolve-activity --brief -c android.intent.category.LAUNCHER '
                                   f'{PACKAGE}').strip().splitlines()[-1].strip()
    base.adb(serial, 'logcat', '-c', check=False)
    base.shell(serial, f'am start -n {component}')
    end, log = time.monotonic() + 60, ''
    while time.monotonic() < end and f'{APP_TAG}' not in log:
        log = base.adb(serial, 'logcat', '-d', '-s', f'{APP_TAG}:*', check=False)
        time.sleep(0.5)
    if 'READY' not in log:
        raise SystemExit('packed app did not start its script within 60 s')
    base.shell(serial, 'input keyevent KEYCODE_HOME')
    end = time.monotonic() + 30 + args.grace + 15
    while time.monotonic() < end and 'LAUNCHED' not in log:
        log = base.adb(serial, 'logcat', '-d', '-s', f'{APP_TAG}:*', check=False)
        time.sleep(0.5)
    if 'LAUNCHED' not in log:
        raise SystemExit('packed app did not reach app.launch')
    time.sleep(3)
    top = top_resumed(serial)
    full = base.adb(serial, 'logcat', '-d', '-v', 'brief', check=False)
    launch = re.search(rf'{APP_TAG}\s*\(\s*\d+\): LAUNCH \d+ (.*)$', full, re.M)
    warnings = [l.split(': ', 1)[-1] for l in full.splitlines() if re.match(r'W/AppUtils\s*\(', l)]
    blocked = [w for w in warnings if w.startswith('MAYBE_BLOCKED_IN_BACKGROUND')]
    system = [l.strip()[:200] for l in full.splitlines()
              if PACKAGE in l and re.search(r'Background activity (launch|start)|Abort background|BAL_BLOCK|'
                                            r'Permission Denied|MIUILOG', l)]
    came_up = top.startswith(args.target + '/')
    granted = overlay_op == 'allow' and popup_op in ('allow', 'default') and launch and 'overlay=true' in launch.group(1)
    names = len(blocked[0].split('; ')) if blocked else 0
    verdict = ('PASS' if (blocked and not granted) or (granted and came_up and not blocked) else 'FAIL')
    print(f"[{args.label}] SYSTEM_ALERT_WINDOW={overlay_op}, op 10021={popup_op}; "
          f"at launch: {launch.group(1) if launch else '-'}; top resumed: {top} ({'came up' if came_up else 'did not come up'}); "
          f"warning: {'named ' + str(names) + ' permission(s)' if blocked else 'none'} -> {verdict}")
    for warning in blocked or warnings[:2]:
        print('  AppUtils: ' + warning)
    for line in system[:3]:
        print('  system: ' + line)
    base.shell(serial, f'am force-stop {PACKAGE}')
    base.shell(serial, 'input keyevent KEYCODE_HOME')
    return verdict == 'PASS'


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('serial')
    parser.add_argument('--label', default='run')
    parser.add_argument('--rebuild', action='store_true')
    parser.add_argument('--grace', type=float, default=12)
    parser.add_argument('--target', default='com.android.settings')
    parser.add_argument('--open-app-info', action='store_true')
    parser.add_argument('--uninstall', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    print(f'device: {base.device_info(serial).split(";")[0]}; host {base.package_version(serial, base.HOST)}, '
          f'template {base.package_version(serial, base.PLUGIN)}')
    if args.uninstall and not args.label or args.label == 'cleanup':
        base.adb(serial, 'uninstall', PACKAGE, check=False)
        base.shell(serial, f"rm -rf '{PROJECT}'")
        print('removed the packed app and its project')
        return 0
    if args.rebuild or not installed(serial):
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp) / 'f680p25l.apk'
            build(serial, args, apk)
            print('install: ' + base.adb(serial, 'install', '-r', str(apk)).strip().splitlines()[-1])
    ok = run(serial, args)
    if args.open_app_info:
        base.shell(serial, f'am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:{PACKAGE}')
    if args.uninstall:
        base.adb(serial, 'uninstall', PACKAGE, check=False)
        base.shell(serial, f"rm -rf '{PROJECT}'")
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
