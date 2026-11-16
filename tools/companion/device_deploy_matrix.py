"""Device matrix of `autojs6-companion deploy` on phones and emulators (docs/companion/ROADMAP.md P8.1 / P8.2; companion-p8-accept).

Usage: py -3.12 -I -u tools/companion/device_deploy_matrix.py --work DIR -s SERIAL [-s SERIAL ...] COMMAND [options]

The command line (D:/idea-projects/AutoJs6-Companion-CLI, `--cli`) deploys; this script prepares the devices, watches
them while it runs, checks them with adb afterwards and puts them back. Phones cannot be wiped, so every change a deploy
makes is recorded first (snapshot) and undone at the end (restore): the host package (pulled, md5), the official
plugins, the permission states the deploy grants (appops, pm, deviceidle, notification listeners, accessibility) and
the test directories. Nothing is ever tapped: system confirmations (USB install of MIUI / HyperOS, the install check
of ColorOS) are answered by a person, and the script counts the windows that came to the front during the deploy.

  snapshot [--label before] [--backup]
            the state of each device -> WORK/state-<serial>-<label>.json; --backup also pulls the host APK to
            WORK/host-backup-<serial>.apk (md5 printed)
  deploy --cli DIR --pack P --label L [--host-apk A] [--password env|tty|none] [--expect-exit N] [-- deploy options]
            runs `node DIR/dist/cli.js deploy P --serial ... --json` on the devices of -s at once; --password env
            passes WORK/password.txt through AUTOJS6_COMPANION_PASSWORD, tty types it into a hidden console window
            (Windows) as a person would at the prompt of --password and checks that the console shows nothing of it.
            The focused window of each device is polled during the run (confirmations: windows of neither the
            launcher nor AutoJs6). WORK/deploy-L.json (the report), WORK/deploy-L.err (progress), WORK/watch-L.json
  check --pack P --label L [--again] [--categories IDS] [--expect SERIAL=STATUS ...]
            per device (P8.1 second-phase list): status; AutoJs6 and plugin versions against the pack and the snapshot
            (installed or skipped, never lower than before, other plugins untouched); each permission grant against the
            device (二期-3: GRANTED must be granted, FAILED must not be) and against the host's own reading; the
            accessibility service again 10 s later (HyperOS takes some back); settings (categories within --categories,
            undo offered); files; both inboxes empty; no dialog left in front
  secrets --label L
            二期-4: the password of WORK/password.txt is in neither the logcat of the devices nor WORK/deploy-L.*
  reject    二期-7: AutoJs6, an ordinary app, calls the entry and gets SecurityException (device/unattended_flow.js)
  states [--expect import|none]
            二期-8: the operation "Undo last import" would undo (IMPORT after a deploy, none after the undo)
  restore [--host-backup] [--pack P]
            back to WORK/state-<serial>-before.json: with --host-backup the pulled host APK is installed again
            (`install -r -d`, data kept) and its md5 compared; plugins of the pack that were not installed before are
            uninstalled; permission states and the accessibility settings written back; test directories removed;
            then the differences that remain are printed
  diff      the differences between WORK/state-<serial>-before.json and the device now

Each check prints PASS / FAIL with key numbers; the exit code is 1 when one failed. No password, setting value or
token is printed (R4); package lists and accessibility lists are reduced to counts and the entries of AutoJs6.
zh-CN: deploy 的设备矩阵 (ROADMAP P8.1 / P8.2). 真机不能清除数据, 所以部署会改动的内容先记录 (snapshot), 测后还原 (restore): 宿主安装包 (拉取并记
md5), 官方插件, 部署会授予的权限状态 (appops, pm, deviceidle, 通知使用权, 无障碍) 与测试目录. 从不代点界面: 系统确认 (MIUI / HyperOS 的 USB 安装,
ColorOS 的安装验证) 由人点按, 脚本统计部署期间来到前台的窗口. 不打印口令, 设置值与令牌 (R4).
"""
import argparse
import hashlib
import json
import os
import pathlib
import re
import subprocess
import sys
import threading
import time

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import device_unattended_check as u  # noqa: E402  (adb helpers, run_js, report)

HOST = u.HOST
PREFIX = u.PREFIX
TEST_DIR = 'aj6-companion-p8'
A11Y_SERVICE = HOST + '/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher'
LISTENER = HOST + '/org.autojs.autojs.core.notification.NotificationListenerService'
APPOPS = {
    'all_files_access': 'MANAGE_EXTERNAL_STORAGE',
    'display_over_other_apps': 'SYSTEM_ALERT_WINDOW',
    'usage_stats': 'GET_USAGE_STATS',
    'write_system_settings': 'WRITE_SETTINGS',
    'project_media': 'PROJECT_MEDIA',
}
PERMISSIONS = {
    'post_notifications': 'android.permission.POST_NOTIFICATIONS',
    'write_secure_settings': 'android.permission.WRITE_SECURE_SETTINGS',
    'read_storage': 'android.permission.READ_EXTERNAL_STORAGE',
    'write_storage': 'android.permission.WRITE_EXTERNAL_STORAGE',
}
HOME_HINTS = ('launcher', 'home', 'Launcher', 'nexuslauncher', 'recents')
failures = u.failures
report = u.report
info_line = u.info_line


def adb(serial, *args, **kw):
    return u.adb(serial, *args, **kw)


def sh(serial, command):
    return u.shell(serial, command)


def state_path(work, serial, label):
    return pathlib.Path(work) / ('state-%s-%s.json' % (serial.replace(':', '_'), label))


# ---- state ----

def appop_mode(serial, op):
    """The package mode of an app op ('default' when the package has none); 'unknown' when appops does not know it."""
    out = sh(serial, 'appops get %s %s' % (HOST, op))
    if re.search(r'Unknown operation|Error', out):
        return 'unknown'
    m = re.search(r'^\s*%s: (\w+)' % op, out, re.M)
    return m.group(1) if m else 'default'


def granted_permissions(serial):
    out = sh(serial, 'dumpsys package %s' % HOST)
    return {key: bool(re.search(re.escape(name) + r': granted=true', out)) for key, name in PERMISSIONS.items()}


def rom_of(serial):
    for prop, name in (('ro.mi.os.version.name', 'HyperOS'), ('ro.miui.ui.version.name', 'MIUI'), ('ro.build.version.oplusrom', 'ColorOS')):
        value = sh(serial, 'getprop ' + prop).strip()
        if value:
            return '%s %s' % (name, value)
    return 'AOSP-like'


def plugin_versions(serial):
    out = sh(serial, 'pm list packages --show-versioncode')
    versions = {}
    for m in re.finditer(r'package:(\S+) versionCode:(\d+)', out):
        if m.group(1).startswith(PREFIX) and not m.group(1).endswith('.test'):
            versions[m.group(1)] = int(m.group(2))
    if 'versionCode:' not in out:  # API 27 and older: pm has no --show-versioncode
        for name in re.findall(r'package:(\S+)', sh(serial, 'pm list packages %s' % PREFIX)):
            if name.startswith(PREFIX) and not name.endswith('.test'):
                versions[name] = u.version_code(serial, name)
    return versions


def host_facts(serial):
    path = sh(serial, 'pm path %s' % HOST).strip().splitlines()
    path = path[0][len('package:'):] if path and path[0].startswith('package:') else None
    md5 = sh(serial, 'md5sum %s' % path).split()[0] if path else None
    return {'versionCode': u.version_code(serial, HOST) if path else None, 'path': path, 'md5': md5}


def test_dirs(serial):
    out = sh(serial, 'find /sdcard/ -maxdepth 4 -type d -name %s 2>/dev/null' % TEST_DIR)
    dirs = [l.strip() for l in out.splitlines() if l.strip()]
    if sh(serial, 'ls -d %s 2>/dev/null' % u.DEVICE_DIR).strip():
        dirs.append(u.DEVICE_DIR)
    return sorted(dirs)


def snapshot(serial):
    sdk = u.sdk_of(serial)
    secure = lambda key: sh(serial, 'settings get secure %s' % key).strip()
    whitelist = sh(serial, 'dumpsys deviceidle whitelist')
    return {
        'serial': serial,
        'time': time.strftime('%Y-%m-%d %H:%M:%S'),
        'model': sh(serial, 'getprop ro.product.model').strip(),
        'sdk': sdk,
        'rom': rom_of(serial),
        'host': host_facts(serial),
        'plugins': plugin_versions(serial),
        'permissions': granted_permissions(serial),
        'appops': {op: appop_mode(serial, op) for op in APPOPS.values()},
        'deviceidle': bool(re.search(r'^user,%s,' % re.escape(HOST), whitelist, re.M)),
        'listeners': secure('enabled_notification_listeners'),
        'a11y': {'services': secure('enabled_accessibility_services'), 'enabled': secure('accessibility_enabled')},
        'testDirs': test_dirs(serial),
    }


def actual_grant(state, gid):
    """Whether the permission [gid] of the permission wizard is in force in [state]; None without an adb reading."""
    sdk = state['sdk']
    if gid == 'post_notifications':
        return state['permissions']['post_notifications'] if sdk >= 33 else None
    if gid == 'all_files_access':
        return state['appops']['MANAGE_EXTERNAL_STORAGE'] == 'allow' if sdk >= 30 else state['permissions']['write_storage']
    if gid in APPOPS:
        return state['appops'][APPOPS[gid]] == 'allow'
    if gid == 'ignore_battery_optimizations':
        return state['deviceidle']
    if gid == 'write_secure_settings':
        return state['permissions']['write_secure_settings']
    if gid == 'notification_access':
        return LISTENER in state['listeners']
    if gid == 'accessibility_service':
        return A11Y_SERVICE in state['a11y']['services'].split(':') and state['a11y']['enabled'] == '1'
    return None


def describe(state):
    a11y = [s for s in state['a11y']['services'].split(':') if s and s != 'null']
    return 'API %d %s, AutoJs6 %s (md5 %s), %d plugins, a11y %d services (AutoJs6 %s), appops %s, pm %s, deviceidle %s, listener %s, test dirs %s' % (
        state['sdk'], state['rom'], state['host']['versionCode'], (state['host']['md5'] or '-')[:8], len(state['plugins']), len(a11y),
        A11Y_SERVICE in a11y, ','.join('%s=%s' % (k, v) for k, v in state['appops'].items()),
        ','.join(k for k, v in state['permissions'].items() if v) or 'none', state['deviceidle'], LISTENER in state['listeners'],
        state['testDirs'] or 'none')


def differences(before, now):
    lines = []
    for key in ('host',):
        if before[key]['versionCode'] != now[key]['versionCode'] or before[key]['md5'] != now[key]['md5']:
            lines.append('AutoJs6 %s (md5 %s) -> %s (md5 %s)' % (before[key]['versionCode'], (before[key]['md5'] or '-')[:8],
                                                               now[key]['versionCode'], (now[key]['md5'] or '-')[:8]))
    for pkg in sorted(set(before['plugins']) | set(now['plugins'])):
        a, b = before['plugins'].get(pkg), now['plugins'].get(pkg)
        if a != b:
            lines.append('plugin %s %s -> %s' % (pkg[len(PREFIX):], a, b))
    for group in ('permissions', 'appops'):
        for k in before[group]:
            if before[group][k] != now[group].get(k):
                lines.append('%s %s %s -> %s' % (group, k, before[group][k], now[group].get(k)))
    if before['deviceidle'] != now['deviceidle']:
        lines.append('deviceidle whitelist %s -> %s' % (before['deviceidle'], now['deviceidle']))
    if before['listeners'] != now['listeners']:
        lines.append('notification listeners changed (AutoJs6 %s -> %s)' % (LISTENER in before['listeners'], LISTENER in now['listeners']))
    for k in ('services', 'enabled'):
        if before['a11y'][k] != now['a11y'][k]:
            lines.append('accessibility %s changed (AutoJs6 %s -> %s)' % (k, A11Y_SERVICE in before['a11y']['services'], A11Y_SERVICE in now['a11y']['services']))
    if before['testDirs'] != now['testDirs']:
        lines.append('test dirs %s -> %s' % (before['testDirs'] or 'none', now['testDirs'] or 'none'))
    return lines


def md5_of(path):
    h = hashlib.md5()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def cmd_snapshot(args):
    for serial in args.serial:
        state = snapshot(serial)
        state_path(args.work, serial, args.label).write_text(json.dumps(state, indent=1), encoding='utf-8')
        info_line('%s %s' % (serial, args.label), describe(state))
        if args.backup:
            local = pathlib.Path(args.work) / ('host-backup-%s.apk' % serial)
            r = adb(serial, 'pull', state['host']['path'], str(local))
            ok = r.returncode == 0 and md5_of(local) == state['host']['md5']
            report(ok, '%s host-backup' % serial, 'md5 %s, %d bytes' % (state['host']['md5'][:8], local.stat().st_size if local.exists() else 0))


# ---- deploy ----

class Watcher(threading.Thread):
    """Polls the focused window of a device until stopped; keeps the windows that came to the front, in order."""

    def __init__(self, serial):
        super().__init__(daemon=True)
        self.serial = serial
        self.windows = []
        self.stopped = threading.Event()

    def focus(self):
        out = sh(self.serial, 'dumpsys window | grep -E "mCurrentFocus"')
        m = re.search(r'mCurrentFocus=Window\{\S+ \S+ ([^}\s]+)\}', out)
        return m.group(1) if m else (out.strip().splitlines() or ['none'])[0].strip()[:120]

    def run(self):
        start = time.time()
        while not self.stopped.is_set():
            window = self.focus()
            if not self.windows or self.windows[-1][1] != window:
                self.windows.append((round(time.time() - start, 1), window))
            self.stopped.wait(0.7)

    def confirmations(self):
        """Windows that came to the front and belong to neither the launcher nor AutoJs6 (each needed a person)."""
        first = self.windows[0][1] if self.windows else ''
        return [(t, w) for t, w in self.windows if w != first and not w.startswith(HOST) and not any(h in w for h in HOME_HINTS)
                and 'StatusBar' not in w and 'NotificationShade' not in w]


def typed_password_run(command, password, out_path, err_path, env, timeout):
    """Runs [command] with stdout / stderr to files in a new hidden console and types [password] + Enter into that
    console once the prompt appeared, as a person would. Returns (exit code, whether the console shows the password).
    zh-CN: 在新的隐藏控制台中运行命令, 提示出现后像人一样键入口令与回车; 返回退出码, 以及控制台上是否显示了口令."""
    import ctypes
    from ctypes import wintypes
    k32 = ctypes.WinDLL('kernel32', use_last_error=True)
    u32 = ctypes.WinDLL('user32')
    line = '%s > "%s" 2> "%s"' % (subprocess.list2cmdline(command), out_path, err_path)
    si = subprocess.STARTUPINFO()
    si.dwFlags |= subprocess.STARTF_USESHOWWINDOW
    si.wShowWindow = 0
    proc = subprocess.Popen('cmd.exe /d /s /c "%s"' % line, creationflags=subprocess.CREATE_NEW_CONSOLE, startupinfo=si, env=env)
    deadline = time.time() + 120
    while time.time() < deadline and proc.poll() is None:
        if pathlib.Path(err_path).exists() and 'Password of the pack' in pathlib.Path(err_path).read_text(encoding='utf-8', errors='replace'):
            break
        time.sleep(0.3)
    time.sleep(1.0)
    echoed = None
    if proc.poll() is None:

        class KEY(ctypes.Structure):
            _fields_ = [('bKeyDown', wintypes.BOOL), ('wRepeatCount', wintypes.WORD), ('wVirtualKeyCode', wintypes.WORD),
                        ('wVirtualScanCode', wintypes.WORD), ('uChar', wintypes.WCHAR), ('dwControlKeyState', wintypes.DWORD)]

        class RECORD(ctypes.Structure):
            _fields_ = [('EventType', wintypes.WORD), ('KeyEvent', KEY)]

        k32.CreateFileW.restype = wintypes.HANDLE
        k32.FreeConsole()
        if not k32.AttachConsole(proc.pid):
            raise OSError('AttachConsole failed: %d' % ctypes.get_last_error())
        try:
            conin = k32.CreateFileW('CONIN$', 0xC0000000, 3, None, 3, 0, None)
            records = (RECORD * (2 * (len(password) + 1)))()
            for i, c in enumerate(password + '\r'):
                vk = 0x0D if c == '\r' else (u32.VkKeyScanW(ord(c)) & 0xFF)
                for j, down in enumerate((True, False)):
                    r = records[2 * i + j]
                    r.EventType = 1
                    r.KeyEvent.bKeyDown = down
                    r.KeyEvent.wRepeatCount = 1
                    r.KeyEvent.wVirtualKeyCode = vk
                    r.KeyEvent.uChar = c
            written = wintypes.DWORD()
            if not k32.WriteConsoleInputW(conin, records, len(records), ctypes.byref(written)) or written.value != len(records):
                raise OSError('WriteConsoleInputW failed: %d' % ctypes.get_last_error())
            for r in records:  # the typed characters are not kept
                r.KeyEvent.uChar = '\0'
            k32.CloseHandle(conin)
            time.sleep(1.5)
            conout = k32.CreateFileW('CONOUT$', 0xC0000000, 3, None, 3, 0, None)

            class INFO(ctypes.Structure):
                _fields_ = [('dwSize', wintypes._COORD), ('dwCursorPosition', wintypes._COORD), ('srWindow', wintypes.SMALL_RECT),
                            ('wAttributes', wintypes.WORD), ('dwMaximumWindowSize', wintypes._COORD)]

            info = INFO()
            k32.GetConsoleScreenBufferInfo(conout, ctypes.byref(info))
            cells = info.dwSize.X * info.dwSize.Y
            buffer = ctypes.create_unicode_buffer(cells)
            read = wintypes.DWORD()
            k32.ReadConsoleOutputCharacterW(conout, buffer, cells, wintypes._COORD(0, 0), ctypes.byref(read))
            echoed = password in buffer.value[:read.value]
            ctypes.memset(buffer, 0, ctypes.sizeof(buffer))
            k32.CloseHandle(conout)
        finally:
            k32.FreeConsole()
    try:
        proc.wait(timeout=timeout)
    except subprocess.TimeoutExpired:
        proc.kill()
    return proc.returncode, echoed


def cmd_deploy(args):
    work = pathlib.Path(args.work)
    command = ['node', str(pathlib.Path(args.cli) / 'dist' / 'cli.js'), 'deploy', str(args.pack), '--json']
    for serial in args.serial:
        command += ['--serial', serial]
    if args.host_apk:
        command += ['--host-apk', str(args.host_apk)]
    command += args.extra
    env = dict(os.environ)
    env.pop('AUTOJS6_COMPANION_PASSWORD', None)
    password = u.password(work) if args.password != 'none' else None
    if args.password == 'env':
        env['AUTOJS6_COMPANION_PASSWORD'] = password
    out_path, err_path = work / ('deploy-%s.json' % args.label), work / ('deploy-%s.err' % args.label)
    watchers = [Watcher(s) for s in args.serial]
    for w in watchers:
        w.start()
    start = time.time()
    echoed = None
    if args.password == 'tty':
        code, echoed = typed_password_run(command + ['--password'], password, out_path, err_path, env, args.timeout)
    else:
        with open(out_path, 'wb') as out, open(err_path, 'wb') as err:
            code = subprocess.run(command, stdout=out, stderr=err, env=env, timeout=args.timeout).returncode
    seconds = round(time.time() - start)
    for w in watchers:
        w.stopped.set()
    for w in watchers:
        w.join(timeout=10)
    watch = {w.serial: {'windows': w.windows, 'confirmations': w.confirmations()} for w in watchers}
    (work / ('watch-%s.json' % args.label)).write_text(json.dumps(watch, indent=1), encoding='utf-8')
    try:
        data = json.loads(out_path.read_text(encoding='utf-8'))
    except ValueError:
        data = None
    expected = args.expect_exit
    report(data is not None and (expected is None or code == expected), 'deploy-%s' % args.label,
           'exit %s%s in %d s, %s' % (code, '' if expected is None else ' (expected %d)' % expected, seconds, json.dumps(data['summary']) if data else 'no JSON'))
    if echoed is not None:
        report(echoed is False, 'deploy-%s password-not-echoed' % args.label, 'typed at the hidden prompt; console screen buffer searched')
    if not data:
        return
    for d in data['devices']:
        c = watch[d['serial']]['confirmations']
        plugins = ', '.join('%s %s%s' % (p['packageName'][len(PREFIX):] if p['packageName'].startswith(PREFIX) else p['packageName'], p['outcome'],
                                          '/%s' % p['target']['abi'] if p.get('target') and p['target'].get('abi') and p['outcome'] == 'INSTALLED' else '')
                            for p in d['plugins'])
        grants = ', '.join('%s:%s' % (g['id'], g['outcome']) for g in d.get('grants') or [])
        info_line('%s %s' % (d['serial'], args.label), '%s in %d s; AutoJs6 %s %s; plugins %s; grants %s; task %s; %d window(s) came to the front: %s%s' % (
            d['status'], round(d['durationMs'] / 1000), (d.get('host') or {}).get('outcome'), (d.get('host') or {}).get('message') or '',
            plugins, grants or '-', (d.get('task') or {}).get('code'), len(c), ', '.join('%s@%ss' % (w, t) for t, w in c) or 'none',
            '; error %s: %s' % (d['error']['step'], d['error']['message'][:160]) if d.get('error') else ''))


# ---- check ----

def pack_manifest(pack):
    return u.pack_manifest(pack)


def cmd_check(args):
    work = pathlib.Path(args.work)
    data = json.loads((work / ('deploy-%s.json' % args.label)).read_text(encoding='utf-8'))
    manifest = pack_manifest(args.pack)
    expect = dict(e.split('=', 1) for e in args.expect or [])
    for serial in args.serial:
        tag = '%s %s' % (serial, args.label)
        dev = next((d for d in data['devices'] if d['serial'] == serial), None)
        if not report(dev is not None, tag + ' in-report'):
            continue
        before = json.loads(state_path(work, serial, 'before').read_text(encoding='utf-8'))
        now = snapshot(serial)
        state_path(work, serial, 'after-' + args.label).write_text(json.dumps(now, indent=1), encoding='utf-8')
        want = expect.get(serial, 'done')
        report(dev['status'] == want, tag + ' status', '%s (expected %s)%s%s' % (dev['status'], want, '; not done: ' + '; '.join(dev['undone']) if dev['undone'] else '',
                                                                                  '; error %s: %s' % (dev['error']['step'], dev['error']['message'][:160]) if dev.get('error') else ''))
        if dev['status'] == 'failed':
            report(not [l for l in differences(json.loads(state_path(work, serial, args.baseline).read_text(encoding='utf-8')) if args.baseline else before, now)
                        if not l.startswith('test dirs')], tag + ' failed-without-change', 'device state as before the deploy')
            continue
        host = dev.get('host') or {}
        hv = now['host']['versionCode']
        report(hv is not None and (before['host']['versionCode'] is None or hv >= before['host']['versionCode']) and
               (hv == host.get('versionCode') if host.get('outcome') == 'INSTALLED' else True) and (host.get('outcome') in ('SKIPPED', 'KEPT') if args.again else True),
               tag + ' host', '%s, %s -> %s %s' % (host.get('outcome'), before['host']['versionCode'], hv, host.get('message') or ''))
        for p in manifest['plugins']:
            plan = next((x for x in dev['plugins'] if x['packageName'] == p['packageName']), None)
            v, was = now['plugins'].get(p['packageName']), before['plugins'].get(p['packageName'])
            ok = plan is not None and v is not None and v >= p['versionCode'] and (was is None or v >= was) and \
                (plan['outcome'] == 'SKIPPED' if args.again else plan['outcome'] in ('INSTALLED', 'SKIPPED'))
            if plan is not None and was is not None and was > p['versionCode']:
                ok = ok and v == was and plan['outcome'] == 'SKIPPED'  # never downgraded
            report(ok, '%s plugin-%s' % (tag, p['packageName'][len(PREFIX):]), '%s/%s%s, pack %d, before %s, now %s%s' % (
                plan and plan['reason'], plan and plan['outcome'], ' ' + plan['target']['abi'] if plan and plan.get('target') and plan['target'].get('abi') else '',
                p['versionCode'], was, v, ', ' + plan['target']['source'] if plan and plan.get('target') and plan['outcome'] == 'INSTALLED' else ''))
        others = [l for l in differences(before, now) if l.startswith('plugin ') and l.split()[1] not in {x['packageName'][len(PREFIX):] for x in manifest['plugins']}]
        report(not others, tag + ' other-plugins-untouched', '; '.join(others) or 'none changed')
        # 二期-3: each grant against the device and against the host's own reading.
        host_view = {e['id']: e for e in ((dev.get('result') or {}).get('permissions') or {}).get('entries') or []}
        rows = []
        consistent = True
        for g in dev.get('grants') or []:
            actual = actual_grant(now, g['id'])
            if g['outcome'] == 'GRANTED' and actual is False or g['outcome'] == 'FAILED' and actual is True:
                consistent = False
            hv_entry = host_view.get(g['id'])
            rows.append('%s %s/%s%s' % (g['id'], g['outcome'], {True: 'on', False: 'off', None: '-'}[actual],
                                        '/host %s' % hv_entry.get('after') if hv_entry else ''))
        report(consistent, tag + ' grants-match-device', '; '.join(rows) or 'no grants')
        a11y = next((g for g in dev.get('grants') or [] if g['id'] == 'accessibility_service'), None)
        if a11y and a11y['outcome'] == 'GRANTED':
            time.sleep(10)
            later = sh(serial, 'settings get secure enabled_accessibility_services').strip()
            info_line(tag + ' accessibility-10s-later', 'AutoJs6 service %s; host result %s' % (
                'still on' if A11Y_SERVICE in later.split(':') else 'taken back', ((dev.get('result') or {}).get('permissions') or {}).get('accessibility')))
        perms = (dev.get('result') or {}).get('permissions') or {}
        info_line(tag + ' host-permissions', 'state %s, missing %s, unsupported %s, accessibility %s' % (
            perms.get('state'), perms.get('missing'), perms.get('unsupported'), perms.get('accessibility')))
        s = (dev.get('result') or {}).get('settings') or {}
        wanted = set(args.categories.split(',')) if args.categories else None
        if 'settings' not in ((dev.get('apply') or {}).get('sections') or []):
            report(s.get('state') == 'EXCLUDED', tag + ' settings', 'state %s (not chosen: --no-settings)' % s.get('state'))
        else:
            report(s.get('state') == 'DONE' and s.get('undoAvailable') is True and (wanted is None or set(s.get('categories') or []) <= wanted),
                   tag + ' settings', '%d categories %s, %d plugins, left out %d, locked %s, password %s, undo %s' % (
                       len(s.get('categories') or []), s.get('categories') if wanted else '', len(s.get('plugins') or []), len(s.get('leftOut') or []),
                       s.get('locked'), s.get('password'), s.get('undoAvailable')))
        files = (dev.get('result') or {}).get('files') or []
        outcomes = {}
        for f in files:
            outcomes[f['outcome']] = outcomes.get(f['outcome'], 0) + 1
        allowed = ('UNCHANGED', 'SKIPPED') if args.again else ('WRITTEN', 'UNCHANGED', 'SKIPPED')
        dirs = [d for d in now['testDirs'] if d.endswith(TEST_DIR)]
        on_device = int(sh(serial, 'find %s -type f | wc -l' % dirs[0]).strip() or 0) if dirs else 0
        expected_files = len((manifest.get('files') or {}).get('entries') or [])
        report(len(files) == expected_files and all(f['outcome'] in allowed for f in files) and (not dirs or on_device == expected_files) if TEST_DIR in json.dumps(manifest.get('files') or {}) else
               len(files) == expected_files and all(f['outcome'] in allowed for f in files),
               tag + ' files', '%s; %s' % (json.dumps(outcomes), '%d files in %s' % (on_device, dirs[0]) if dirs else 'working directory of the pack'))
        external = sh(serial, 'ls /sdcard/Android/data/%s/files/companion/inbox 2>/dev/null' % HOST).strip()
        private = u.run_as(serial, 'ls', u.PRIVATE_INBOX).stdout.decode('utf-8', 'replace').strip()
        if 'not debuggable' in private or 'unknown package' in private or 'No such file' in private:
            private = ''
        report(external == '' and private == '', tag + ' inbox-empty', 'route %s, slim pack %s bytes; left %s' % (
            (dev.get('inbox') or {}).get('route'), (dev.get('inbox') or {}).get('bytes'), ' '.join(x for x in (external, private) if x) or 'none'))
        window = Watcher(serial).focus()
        report(not re.search(r'packageinstaller|permissioncontroller|Dialog|Alert|AdbInstall|securitycenter', window, re.I), tag + ' no-dialog', 'focus ' + window)


def cmd_secrets(args):
    work = pathlib.Path(args.work)
    password = u.password(work)
    for name in ('deploy-%s.json' % args.label, 'deploy-%s.err' % args.label):
        path = work / name
        report(path.exists() and password not in path.read_text(encoding='utf-8', errors='replace'), 'secrets %s' % name)
    for serial in args.serial:
        log = adb(serial, 'logcat', '-d', '-b', 'all', timeout=300).stdout.decode('utf-8', 'replace')
        report(password not in log, '%s logcat-has-no-password' % serial, '%d characters searched' % len(log))


def cmd_reject(args):
    for serial in args.serial:
        result = u.run_js(serial, args.work, 'reject')
        if result:
            info_line('%s reject' % serial, 'uid %s: %s' % (result['data'].get('uid'), result['data'].get('outcome')))


def cmd_states(args):
    for serial in args.serial:
        result = u.run_js(serial, args.work, 'states', packages=[])
        if result:
            op = result['data']['lastOperation']
            got = 'none' if op is None else op['operation'].lower()
            report(args.expect is None or got == args.expect, '%s undo-offered' % serial, '%s%s, welcome done %s' % (
                got, ', %d categories' % op['categories'] if op else '', result['data']['welcomeDone']))


def restore_permissions(serial, before, now):
    for key, name in PERMISSIONS.items():
        if now['permissions'][key] and not before['permissions'][key]:
            adb(serial, 'shell', 'pm', 'revoke', HOST, name)
        elif before['permissions'][key] and not now['permissions'][key]:
            adb(serial, 'shell', 'pm', 'grant', HOST, name)
    for op, mode in before['appops'].items():
        if mode != now['appops'].get(op) and mode != 'unknown':
            adb(serial, 'shell', 'appops', 'set', HOST, op, mode)
    if before['deviceidle'] != now['deviceidle']:
        adb(serial, 'shell', 'dumpsys', 'deviceidle', 'whitelist', ('+' if before['deviceidle'] else '-') + HOST)
    for key, value in (('enabled_notification_listeners', before['listeners']), ('enabled_accessibility_services', before['a11y']['services']),
                       ('accessibility_enabled', before['a11y']['enabled'])):
        current = sh(serial, 'settings get secure %s' % key).strip()
        if current != value:
            if value in ('null', ''):
                adb(serial, 'shell', 'settings', 'delete', 'secure', key)
            else:
                adb(serial, 'shell', 'settings', 'put', 'secure', key, value)


def cmd_restore(args):
    work = pathlib.Path(args.work)
    pack_plugins = [p['packageName'] for p in pack_manifest(args.pack)['plugins']] if args.pack else []
    for serial in args.serial:
        before = json.loads(state_path(work, serial, 'before').read_text(encoding='utf-8'))
        if args.host_backup:
            local = work / ('host-backup-%s.apk' % serial)
            r = adb(serial, 'install', '-r', '-d', str(local), timeout=900)
            report(r.returncode == 0, '%s host-reinstalled' % serial, u.last_line(r))
        now = snapshot(serial)
        for pkg in pack_plugins:
            if pkg in now['plugins'] and pkg not in before['plugins']:
                r = adb(serial, 'uninstall', pkg)
                info_line('%s uninstall' % serial, '%s: %s' % (pkg[len(PREFIX):], u.last_line(r)))
        for d in now['testDirs']:
            if d not in before['testDirs']:
                adb(serial, 'shell', 'rm', '-rf', d)
        u.run_as(serial, 'rm', '-rf', u.RESULT_DIR)
        restore_permissions(serial, before, snapshot(serial))
        after = snapshot(serial)
        state_path(work, serial, 'restored').write_text(json.dumps(after, indent=1), encoding='utf-8')
        left = differences(before, after)
        report(not left, '%s restored' % serial, '; '.join(left) or 'same as before: ' + describe(after))


def cmd_diff(args):
    work = pathlib.Path(args.work)
    for serial in args.serial:
        before = json.loads(state_path(work, serial, 'before').read_text(encoding='utf-8'))
        left = differences(before, snapshot(serial))
        info_line('%s diff' % serial, '; '.join(left) or 'same as before')


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('-s', '--serial', action='append', required=True)
    p.add_argument('--work', required=True)
    p.add_argument('--test-dir', default=TEST_DIR,
                   help='name of the folder the files of the pack are written to (default %s; P10.1 uses p5-fixture, the folder of an export by CompanionPackDeviceTest)' % TEST_DIR)
    sub = p.add_subparsers(dest='command', required=True)
    s = sub.add_parser('snapshot')
    s.add_argument('--label', default='before')
    s.add_argument('--backup', action='store_true')
    s = sub.add_parser('deploy')
    s.add_argument('--cli', required=True)
    s.add_argument('--pack', required=True)
    s.add_argument('--label', required=True)
    s.add_argument('--host-apk')
    s.add_argument('--password', choices=['env', 'tty', 'none'], default='none')
    s.add_argument('--expect-exit', type=int)
    s.add_argument('--timeout', type=int, default=3600)
    s.add_argument('extra', nargs=argparse.REMAINDER)
    s = sub.add_parser('check')
    s.add_argument('--pack', required=True)
    s.add_argument('--label', required=True)
    s.add_argument('--again', action='store_true')
    s.add_argument('--categories')
    s.add_argument('--expect', action='append')
    s.add_argument('--baseline', help='snapshot label a failed device is compared with (default before)')
    s = sub.add_parser('secrets')
    s.add_argument('--label', required=True)
    sub.add_parser('reject')
    s = sub.add_parser('states')
    s.add_argument('--expect', choices=['import', 'none'])
    s = sub.add_parser('restore')
    s.add_argument('--host-backup', action='store_true')
    s.add_argument('--pack')
    sub.add_parser('diff')
    args = p.parse_args()
    if getattr(args, 'extra', None) and args.extra[0] == '--':
        args.extra = args.extra[1:]
    globals()['TEST_DIR'] = args.test_dir
    pathlib.Path(args.work).mkdir(parents=True, exist_ok=True)
    {'snapshot': cmd_snapshot, 'deploy': cmd_deploy, 'check': cmd_check, 'secrets': cmd_secrets, 'reject': cmd_reject,
     'states': cmd_states, 'restore': cmd_restore, 'diff': cmd_diff}[args.command](args)
    print('%s: %s (%d failed)' % (args.command, 'FAIL' if failures else 'PASS', len(failures)))
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
