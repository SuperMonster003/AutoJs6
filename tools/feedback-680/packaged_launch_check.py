"""feedback-680 P16 (F32): app launch functions and auto() in packaged apps.

Usage:
  py -3.12 -I -X utf8 tools/feedback-680/packaged_launch_check.py SERIAL [--host-apk APK] [--plugin-apk APK]
      [--variants peer,probe,auto,waitfor,ui,uithread,probeq] [--out DIR] [--reuse] [--cleanup]

The host (org.autojs.autojs6) packages a few small projects through its build page with the default permissions
(the APK Builder plugin must be installed and paired with the host version), installs each packaged app and runs it.
The packaged scripts write their results to logcat (tag F680P16); this script only reads logcat and
`dumpsys activity activities` and presses HOME. Nothing on the screen is tapped.

Variants (package org.autojs.f680p16.<variant>):
  peer      a trivial app with a launcher icon, used as a third-party launch target (install it first).
  probe     isInstalled / getAppName / getPackageName / getLaunchIntentForPackage for five targets (system app,
            third-party app, the host, the APK Builder plugin (no launcher activity), a package that is not installed),
            then app.launch / launchPackage / launchApp in the foreground (the app is brought back after each launch),
            then app.launch from the background (after HOME), first without and then with the overlay permission.
  probeq    the same as probe, packaged with QUERY_ALL_PACKAGES checked as well (the 6.8.0 workaround).
  auto      `auto(); app.launch(host)`: run with the accessibility service off, then on.
  waitfor   `auto.waitFor(); app.launch(host)`: run with the service off, then the service is turned on.
  ui        "ui" script with auto() in the first line, before ui.layout.
  uithread  "ui" script: ui.layout first, auto.waitFor() in a thread; the service is turned on after a while.

--reuse installs an APK already in --out instead of packaging again. --cleanup uninstalls the packaged apps, removes
the pushed projects, turns the accessibility services of the packaged apps off and resets their overlay app op.
Prints key values only.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import apk_build_stall_check as base  # noqa: E402

adb, shell, install, version_code, apk_paths, sdk = (base.adb, base.shell, base.install, base.version_code,
                                                    base.apk_paths, base.sdk)
HOST = base.HOST
PLUGIN = base.PLUGIN
SDCARD_DIR = base.SDCARD_DIR
TAG = 'F680P16'
PREFIX = 'org.autojs.f680p16.'
A11Y_SERVICE = 'org.autojs.autojs.core.accessibility.AccessibilityServiceUsher'
DEFAULT_PERMISSIONS = [
    'android.permission.' + name for name in (
        'WAKE_LOCK', 'INTERNET', 'READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE', 'MANAGE_EXTERNAL_STORAGE',
        'POST_NOTIFICATIONS', 'FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_MEDIA_PLAYBACK',
        'FOREGROUND_SERVICE_MEDIA_PROJECTION', 'FOREGROUND_SERVICE_SPECIAL_USE', 'RECEIVE_BOOT_COMPLETED',
        'REQUEST_IGNORE_BATTERY_OPTIMIZATIONS', 'SYSTEM_ALERT_WINDOW')]

JS_HEAD = r'''
var TAG = 'F680P16', Log = android.util.Log;
function out(key, value) { Log.i(TAG, 'R ' + key + ' = ' + value); }
function mark(text) { Log.i(TAG, 'M ' + text); }
'''

PROBE_JS = JS_HEAD + r'''
var PEER = 'org.autojs.f680p16.peer', HOST = 'org.autojs.autojs6';
function call(key, fn) {
    var v;
    try { v = fn(); } catch (e) { v = 'THROW ' + String(e).slice(0, 160); }
    out(key, v);
    return v;
}
function importance() {
    var info = new android.app.ActivityManager.RunningAppProcessInfo();
    android.app.ActivityManager.getMyMemoryState(info);
    return info.importance;
}
// A state counts once it holds for a second: bringing the app back starts its launcher activity on top of the log
// page for a moment, and HOME takes a while to reach the process.
function waitFor(pred, ms) {
    var end = Date.now() + ms, since = 0;
    while (Date.now() < end) {
        if (pred(importance())) {
            if (!since) since = Date.now();
            if (Date.now() - since >= 1000) return true;
        } else {
            since = 0;
        }
        sleep(200);
    }
    return false;
}
function fg(i) { return i <= 100; }
function bg(i) { return i >= 300; }
var pm = context.getPackageManager();
out('sdk', android.os.Build.VERSION.SDK_INT);
out('targetSdk', context.getApplicationInfo().targetSdkVersion);
out('queryAllPackages', context.checkSelfPermission('android.permission.QUERY_ALL_PACKAGES') == 0);
out('overlay', android.provider.Settings.canDrawOverlays(context));
var targets = [['settings', 'com.android.settings'], ['peer', PEER], ['host', HOST],
    ['nolauncher', 'org.autojs.plugin.apkbuilder.template'], ['missing', 'org.telegram.messenger.web']];
targets.forEach(function (t) {
    call('isInstalled.' + t[0], function () { return app.isInstalled(t[1]); });
    call('getAppName.' + t[0], function () { return app.getAppName(t[1]); });
    call('launchIntent.' + t[0], function () { return pm.getLaunchIntentForPackage(t[1]) != null; });
});
[['Settings', 'settings'], ['F680P16Peer', 'peer'], ['AutoJs6', 'host'], ['Telegram', 'missing']].forEach(function (l) {
    call('getPackageName.' + l[1], function () { return app.getPackageName(l[0]); });
});
var steps = [
    ['launch.missing', function () { return app.launch('org.telegram.messenger.web'); }],
    ['launch.nolauncher', function () { return app.launch('org.autojs.plugin.apkbuilder.template'); }],
    ['launch.settings', function () { return app.launch('com.android.settings'); }],
    ['launch.peer', function () { return app.launch(PEER); }],
    ['launch.host', function () { return app.launch(HOST); }],
    ['launchPackage.peer', function () { return app.launchPackage(PEER); }],
    ['launchApp.settings', function () { return app.launchApp('Settings'); }],
    ['launchApp.peer', function () { return app.launchApp('F680P16Peer'); }],
    ['launchApp.host', function () { return app.launchApp('AutoJs6'); }]
];
// Each step: wait until this app is in front, launch, then report whether something covered this app (importance
// above 100) and hand over to the harness, which looks at the screen and brings this app back.
steps.forEach(function (s) {
    var front = waitFor(fg, 30000);
    mark('STEP ' + s[0] + ' fg=' + front);
    call(s[0], s[1]);
    sleep(2500);
    out(s[0] + '.importanceAfter', importance());
    mark('WAIT ' + s[0]);
    sleep(3000);
});
// Background: the harness presses HOME after READY (for BG2 it grants the overlay permission first).
['BG1', 'BG2'].forEach(function (name) {
    waitFor(fg, 30000);
    mark(name + ' READY');
    var back = waitFor(bg, 30000);
    sleep(2000);
    out(name + '.importance', importance() + (back ? '' : ' (not in background)'));
    out(name + '.overlay', android.provider.Settings.canDrawOverlays(context));
    call(name + '.launch.host', function () { return app.launch(HOST); });
    sleep(2500);
    mark('WAIT ' + name + '.launch.host');
    sleep(3000);
});
mark('END');
'''

PEER_JS = JS_HEAD + "mark('PEER running');\n"

AUTO_JS = JS_HEAD + r'''
mark('A1 before auto');
auto();
mark('A2 after auto');
out('auto.launch.host', app.launch('org.autojs.autojs6'));
mark('END');
'''

WAITFOR_JS = JS_HEAD + r'''
mark('W1 before auto.waitFor');
auto.waitFor();
mark('W2 after auto.waitFor');
out('waitfor.launch.host', app.launch('org.autojs.autojs6'));
mark('END');
'''

UI_JS = '"ui";\n' + JS_HEAD + r'''
mark('U1 before auto');
auto();
mark('U2 after auto');
ui.layout('<vertical><text text="F680P16 UI"/></vertical>');
mark('U3 layout set');
'''

UITHREAD_JS = '"ui";\n' + JS_HEAD + r'''
ui.layout('<vertical><text text="F680P16 UI"/></vertical>');
mark('U3 layout set');
threads.start(function () {
    mark('T1 before auto.waitFor');
    auto.waitFor();
    mark('T2 after auto.waitFor');
    out('uithread.launch.host', app.launch('org.autojs.autojs6'));
    mark('END');
});
'''

VARIANTS = {
    'peer': ('F680P16Peer', PEER_JS, False),
    'probe': ('F680P16Probe', PROBE_JS, False),
    'probeq': ('F680P16ProbeQ', PROBE_JS, True),
    'auto': ('F680P16Auto', AUTO_JS, False),
    'waitfor': ('F680P16WaitFor', WAITFOR_JS, False),
    'ui': ('F680P16Ui', UI_JS, False),
    'uithread': ('F680P16UiThread', UITHREAD_JS, False),
}
LOG_LINE = re.compile(r'^\S+ \S+\s+(\d+)\s+\d+ (\w) (\S+?)\s*: (.*)$')


def project_dir(variant):
    return f'{SDCARD_DIR}/f680p16-{variant}'


def package_of(variant):
    return PREFIX + variant


def build(serial, variant, out_dir):
    name, script, query_all = VARIANTS[variant]
    config = {'name': name, 'packageName': package_of(variant), 'versionName': '1.0.0', 'versionCode': 1,
              'main': 'main.js'}
    if query_all:
        config['permissions'] = DEFAULT_PERMISSIONS + ['android.permission.QUERY_ALL_PACKAGES']
    target = project_dir(variant)
    from tempfile import TemporaryDirectory
    with TemporaryDirectory() as tmp:
        (Path(tmp) / 'project.json').write_text(json.dumps(config), encoding='utf-8')
        (Path(tmp) / 'main.js').write_text(script, encoding='utf-8')
        shell(serial, f"rm -rf '{target}'; mkdir -p '{target}'")
        adb(serial, 'push', str(Path(tmp) / 'project.json'), str(Path(tmp) / 'main.js'), target + '/')
    shell(serial, f'am force-stop {HOST}')
    shell(serial, f'am force-stop {PLUGIN}')
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -W -n {HOST}/{base.LOG_ACTIVITY}')
    time.sleep(2)
    started = time.monotonic()
    base.trigger(serial, target)
    result = None
    while time.monotonic() - started < 240:
        log = adb(serial, 'logcat', '-d', '-v', 'threadtime', '-s', 'F680P10:*', 'RemoteApkBuildClient:*', check=False)
        if 'TRIGGER FAIL' in log:
            print(f'  build {variant}: NOT_STARTED ' + [x for x in log.splitlines() if 'TRIGGER FAIL' in x][-1][-120:])
            return None
        result = base.RESULT_LINE.search(log)
        if result:
            break
        time.sleep(2)
    if not result or result.group(1) != 'SUCCEEDED':
        print(f"  build {variant}: FAIL {result.groups() if result else 'no result line in 240 s'}")
        return None
    # The result line can come before the temporary file is renamed to the final APK.
    # zh-CN: 结果行可能早于临时文件改名为最终 APK, 等待片刻再判断.
    apks = []
    for _ in range(15):
        apks = [x for x in shell(serial, f"ls '{target}/build/'").split() if x.endswith('.apk')]
        if apks:
            break
        time.sleep(1)
    if not apks:
        print(f'  build {variant}: FAIL no APK in {target}/build')
        return None
    local = Path(out_dir) / f'{variant}.apk'
    adb(serial, 'pull', f'{target}/build/{apks[0]}', str(local))
    print(f'  build {variant}: PASS {result.group(3)} ms, {local.stat().st_size} bytes')
    return local


def install_packaged(serial, variant, apk):
    package = package_of(variant)
    if apk_paths(serial, package):
        adb(serial, 'uninstall', package, check=False)
    install(serial, apk)
    if sdk(serial) >= 33:
        # The packaged app would ask for it on its first start; the dialog would cover the log page.
        shell(serial, f'pm grant {package} android.permission.POST_NOTIFICATIONS')


def top_activity(serial):
    dump = shell(serial, 'dumpsys activity activities')
    match = re.search(r'(?:topResumedActivity|mResumedActivity|ResumedActivity)[:=]\s*ActivityRecord\{\S+ \S+ '
                      r'([\w.]+)/([\w.$]+)', dump)
    if not match:
        return '-'
    package, activity = match.groups()
    return f"{package}/{activity.rsplit('.', 1)[-1]}"


def top_package(serial):
    return top_activity(serial).split('/', 1)[0]


def bring_front(serial, package):
    shell(serial, f'monkey -p {package} -c android.intent.category.LAUNCHER 1')


def start_app(serial, package):
    shell(serial, f'am force-stop {package}')
    adb(serial, 'logcat', '-c', check=False)
    bring_front(serial, package)


def read_log(serial):
    return adb(serial, 'logcat', '-d', '-v', 'threadtime', check=False).splitlines()


def tagged(lines):
    found = []
    for line in lines:
        match = LOG_LINE.match(line)
        if match and match.group(3) == TAG:
            found.append(match.group(4))
    return found


def a11y_setting(serial):
    value = shell(serial, 'settings get secure enabled_accessibility_services').strip()
    return '' if value in ('null', '') else value


def set_a11y(serial, package, enabled):
    component = f'{package}/{A11Y_SERVICE}'
    services = [s for s in a11y_setting(serial).split(':') if s and not s.startswith(PREFIX)]
    if enabled:
        services.append(component)
    shell(serial, f"settings put secure enabled_accessibility_services '{':'.join(services)}'" if services
          else 'settings delete secure enabled_accessibility_services')
    if enabled:
        shell(serial, 'settings put secure accessibility_enabled 1')


def a11y_bound(serial, package):
    # Bound services are listed by label (the app name), not by package.
    # zh-CN: Bound services 按标签 (应用名) 列出, 不含包名.
    dump = shell(serial, 'dumpsys accessibility')
    bound = re.search(r'Bound services:\{(.*?)\}', dump, re.S)
    label = next((v[0] for k, v in VARIANTS.items() if package_of(k) == package), None)
    return bool(bound and (package in bound.group(1) or (label and f'label={label}' in bound.group(1))))


def app_errors(lines, package_pid):
    picked = []
    for line in lines:
        match = LOG_LINE.match(line)
        if not match or match.group(1) != package_pid or match.group(2) not in 'WEF':
            continue
        text = match.group(4)
        if re.search(r'Exception|accessib|无障碍|Error', text, re.I) and not text.startswith('\tat '):
            picked.append(f'{match.group(3)}: {text[:200]}')
    return picked[:3]


def pid_from(lines):
    for line in lines:
        match = LOG_LINE.match(line)
        if match and match.group(3) == TAG:
            return match.group(1)
    return ''


def system_launch_lines(lines, targets):
    picked = []
    for line in lines:
        if 'Background activity start' in line or 'Abort background activity' in line:
            picked.append('BAL ' + line.split(': ', 1)[-1][:220])
        elif 'START u0' in line and any(t in line for t in targets):
            picked.append('START ' + re.sub(r'.*cmp=(\S+).*', r'\1', line)[:120])
    return picked


def wait_tagged(serial, pattern, timeout):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        lines = read_log(serial)
        if any(re.search(pattern, t) for t in tagged(lines)):
            return lines
        time.sleep(0.7)
    return read_log(serial)


def run_probe(serial, variant):
    package = package_of(variant)
    shell(serial, f'appops set {package} SYSTEM_ALERT_WINDOW default')
    start_app(serial, package)
    handled, observations, started = set(), {}, time.monotonic()
    # Some devices (e.g. MIUI) keep a small log buffer that wraps within one probe run, so keep every polled line.
    # zh-CN: 部分设备 (例如 MIUI) 的日志缓冲区很小, 一次 probe 内就会回绕, 因此累积每次读到的行.
    seen = {}
    while time.monotonic() - started < 240:
        seen.update(dict.fromkeys(read_log(serial)))
        lines = list(seen)
        marks = tagged(lines)
        if 'M END' in marks:
            break
        for text in marks:
            if text in handled:
                continue
            if text.startswith('M WAIT '):
                # The script holds until this app is in front again, so the screen still shows what the launch did.
                handled.add(text)
                step = text[len('M WAIT '):]
                top = top_activity(serial)
                observations[step] = top
                if not top.startswith(package):
                    bring_front(serial, package)
            elif text in ('M BG1 READY', 'M BG2 READY'):
                handled.add(text)
                if text == 'M BG2 READY':
                    shell(serial, f'appops set {package} SYSTEM_ALERT_WINDOW allow')
                shell(serial, 'input keyevent KEYCODE_HOME')
        time.sleep(0.7)
    seen.update(dict.fromkeys(read_log(serial)))
    lines = list(seen)
    marks = tagged(lines)
    print(f"  {variant}: {'END' if 'M END' in marks else 'TIMEOUT'} in {time.monotonic() - started:.0f} s")
    results = [t[2:] for t in marks if t.startswith('R ')]
    for text in results:
        key = text.split(' = ', 1)[0]
        extra = f'  [top after: {observations[key]}]' if key in observations else ''
        print(f'    {text}{extra}')
    # Failure reasons that the runtime logs for the launch family (6.8.1 and later templates).
    # zh-CN: 运行时为 launch 系列记录的失败原因 (6.8.1 及之后的模板).
    for line in lines:
        match = LOG_LINE.match(line)
        if match and match.group(3) == 'AppUtils' and match.group(2) == 'W':
            reason, _, text = match.group(4).partition(': ')
            target = re.search(r'([a-z]\w*(?:\.\w+)+)', text)
            print(f"    diag: {reason} ({target.group(1) if target else '-'})")
    # System lines between the step marker and the next one tell a silent background block from a real start.
    segments, current = {}, None
    for line in lines:
        match = LOG_LINE.match(line)
        if match and match.group(3) == TAG and match.group(4).startswith(('M STEP ', 'M BG1 READY', 'M BG2 READY')):
            current = match.group(4)[2:].split(' fg=')[0]
        elif current:
            segments.setdefault(current, []).append(line)
    for name, segment in segments.items():
        picked = system_launch_lines(segment, ('org.autojs', 'com.android.settings', 'telegram'))
        if picked:
            print(f'    sys[{name}]: ' + ' | '.join(dict.fromkeys(picked)))
    shell(serial, f'appops set {package} SYSTEM_ALERT_WINDOW default')
    shell(serial, f'am force-stop {package}')
    shell(serial, 'input keyevent KEYCODE_HOME')
    return 'M END' in marks


def report_marks(serial, variant, lines, label):
    marks = tagged(lines)
    pid = pid_from(lines)
    shown = [t for t in marks if t.startswith(('M ', 'R '))]
    print(f"  {variant} [{label}]: marks: {' | '.join(shown) or '-'}; top: {top_activity(serial)}")
    for error in app_errors(lines, pid):
        print(f'    log: {error}')
    return marks


def run_auto(serial, variant, enabled, wait_marks=r'^M END$|^R '):
    package = package_of(variant)
    # force-stop drops the package from enabled_accessibility_services, so stop first and enable afterwards.
    # zh-CN: force-stop 会把包从 enabled_accessibility_services 里去掉, 所以先停止再开启.
    shell(serial, f'am force-stop {package}')
    adb(serial, 'logcat', '-c', check=False)
    set_a11y(serial, package, enabled)
    if enabled:
        # The system binds the service (and starts the process) as soon as it is listed.
        end = time.monotonic() + 20
        while time.monotonic() < end and not a11y_bound(serial, package):
            time.sleep(1)
        print(f'    a11y bound before start: {a11y_bound(serial, package)}')
    bring_front(serial, package)
    wait_tagged(serial, wait_marks, 20)
    time.sleep(3)
    lines = read_log(serial)
    marks = report_marks(serial, variant, lines, 'a11y on' if enabled else 'a11y off')
    set_a11y(serial, package, False)
    shell(serial, f'am force-stop {package}')
    shell(serial, 'input keyevent KEYCODE_HOME')
    return marks


def run_waitfor(serial, variant, first_mark, second_mark, wait_before=12):
    package = package_of(variant)
    set_a11y(serial, package, False)
    start_app(serial, package)
    time.sleep(wait_before)
    lines = read_log(serial)
    report_marks(serial, variant, lines, f'a11y off, after {wait_before} s')
    enabled_at = time.monotonic()
    set_a11y(serial, package, True)
    lines = wait_tagged(serial, r'^M END$', 30)
    marks = tagged(lines)
    after = next((t for t in marks if t.startswith(second_mark)), None)
    print(f"    service turned on: {second_mark} {'seen' if after else 'not seen'} "
          f"({time.monotonic() - enabled_at:.0f} s), bound={a11y_bound(serial, package)}")
    time.sleep(2.5)
    report_marks(serial, variant, read_log(serial), 'a11y on')
    set_a11y(serial, package, False)
    shell(serial, f'am force-stop {package}')
    shell(serial, 'input keyevent KEYCODE_HOME')
    return marks


def cleanup(serial):
    failures = 0
    for variant in VARIANTS:
        package = package_of(variant)
        if apk_paths(serial, package):
            out = adb(serial, 'uninstall', package, check=False)
            failures += 'Success' not in out
    services = [s for s in a11y_setting(serial).split(':') if s and not s.startswith(PREFIX)]
    shell(serial, f"settings put secure enabled_accessibility_services '{':'.join(services)}'" if services
          else 'settings delete secure enabled_accessibility_services')
    shell(serial, f"rm -rf {' '.join(repr(project_dir(v)) for v in VARIANTS)}")
    left = shell(serial, f"ls -d '{SDCARD_DIR}'/f680p16-* 2>/dev/null").strip()
    remaining = [p for p in shell(serial, 'pm list packages').split() if PREFIX in p]
    ok = not left and not remaining and not failures
    print(f"cleanup: {'PASS' if ok else 'FAIL'} (packaged apps left: {len(remaining)}, projects left: {bool(left)})")
    return 0 if ok else 1


def main():
    sys.stdout.reconfigure(line_buffering=True)
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--host-apk')
    parser.add_argument('--plugin-apk')
    # Without --variants, --cleanup alone only cleans up; otherwise all variants run.
    # zh-CN: 未给 --variants 时, 单独的 --cleanup 只做清理; 否则运行全部变体.
    parser.add_argument('--variants')
    parser.add_argument('--out', default='.')
    parser.add_argument('--reuse', action='store_true')
    parser.add_argument('--cleanup', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    if args.host_apk:
        install(serial, args.host_apk)
    if args.plugin_apk:
        install(serial, args.plugin_apk)
    level = sdk(serial)
    print(f'device: {serial} API {level}; host {version_code(serial, HOST)}, plugin {version_code(serial, PLUGIN)}; '
          f"a11y services before: {len([s for s in a11y_setting(serial).split(':') if s])}")
    if args.variants is None:
        args.variants = '' if args.cleanup else 'peer,probe,auto,waitfor,ui,uithread,probeq'
    variants = [v.strip() for v in args.variants.split(',') if v.strip()]
    if variants:
        base.apply_grants(serial, ['storage', 'notifications'])
    failures = 0
    for variant in variants:
        apk = out_dir / f'{variant}.apk'
        if not (args.reuse and apk.exists()):
            apk = build(serial, variant, out_dir)
            if not apk:
                failures += 1
                continue
        install_packaged(serial, variant, apk)
        if variant == 'peer':
            continue
        if variant in ('probe', 'probeq'):
            failures += not run_probe(serial, variant)
        elif variant == 'auto':
            run_auto(serial, variant, False)
            run_auto(serial, variant, True)
        elif variant == 'waitfor':
            run_waitfor(serial, variant, 'M W1', 'M W2')
        elif variant == 'ui':
            run_auto(serial, variant, False, wait_marks=r'^M U3')
            run_auto(serial, variant, True, wait_marks=r'^M U3')
        elif variant == 'uithread':
            run_waitfor(serial, variant, 'M T1', 'M T2', wait_before=10)
    if args.cleanup:
        failures += cleanup(serial)
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
