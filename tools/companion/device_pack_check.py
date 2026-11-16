"""Device checks of a companion pack exported and applied on a device (docs/companion/ROADMAP.md P5.1).

Usage: py -3.12 -I -u tools/companion/device_pack_check.py -s SERIAL --work DIR COMMAND [options]

The device side is the instrumentation test CompanionPackDeviceTest (androidTest, ui/companion/apply): its two tests
run only with the arguments this script passes. The pack is exported on the device by the exporter of the wizard,
pulled and checked with pack_inspect.py; on an emulator the host is then cleared (a freshly installed host), the
embedded plugins are installed again by adb from the APKs of the pack itself, and the pack is applied through the page
"Apply companion pack" on the path that needs no system confirmation: nothing to install, the settings imported, the
files written.

  plugins --install NAME@VERSIONCODE,...
                       downloads the universal APK of each official release (release manifest of the local index
                       clone, --index), checks its SHA-256 and installs it with adb (cached in WORK/apks)
  host --root CLONE    installs the debug host and the test APK built in CLONE (data kept); on an emulator grants
                       storage and "install unknown apps"
  seed                 non-default host settings (tools/settings PLAN, upgrade_seed.js) and, with --mcp, a test token
                       and port of MCP Server (tools/settings/device_plugin_transfer_check.py seed --values A)
  export --embed P,P,P --manifest-only P [--plugin-settings P] [--password]
                       exportSample: the pack goes to /sdcard/Download/aj6-companion-p5/p5-sample.aj6pack, is pulled
                       to WORK and checked with pack_inspect.py (structure, 3 embedded + 1 manifest-only, settings,
                       permissions, 4 files); with --password the settings archive gets a password slot whose password
                       the test makes and keeps in its private directory, copied to WORK/password.txt (never printed)
  use --pack FILE      P9.1: a pack made elsewhere (autojs6-companion build) instead of an export: copied to WORK,
                       checked with pack_inspect.py, its facts written to WORK/export.json for fresh / apply / again
                       (its manifest-only plugins must be installed at the same version beforehand; the working
                       directory is taken from the first apply)
  fresh                emulators only: uninstalls the embedded plugins and installs them again by adb from the APKs in
                       the pulled pack (the manifest-only one stays as it is), clears the host (pm clear) and grants
                       storage and the permissions of the pack again
  conflicts --paths P,P
                       puts files of other content at those paths of the pack's files in the working directory
  apply --run NAME [--policy skip|overwrite] [--expect first|again] [--settings all|default]
                       applyWithoutSystemConfirmations (with "all": every category and plugin of the archive ticked,
                       the sealed parts opened by the device slot; "default": the selection the page starts with), then: the plan installs nothing and needs 0 confirmations, every
                       plugin is skipped (installed by adb, same version) and enabled, the permissions are there, the
                       settings are imported and equal to the archive of the pack (digests), each file is written,
                       skipped (old content kept) or overwritten (old content in the trash) as the policy says, or
                       unchanged on a second apply (--expect again)
  cross --to SERIAL     一期-10 between two devices: the pack of WORK (exported here with --password) is applied on
                       SERIAL, first without the password (the sealed parts are skipped and listed), then with it (the
                       credentials and the sealed plugin settings are imported and equal to the pack), and "Undo last
                       import" brings back the settings of before that import; SERIAL needs the plugins of the pack
  again [--run NAME]    a second apply with "overwrite" after "apply" (skip) with conflicts: plugins skipped, settings
                       unchanged and still equal to the pack, the conflicting files overwritten (old content in the
                       trash), the other files unchanged
  all --embed .. --manifest-only .. [--plugin-settings P]
                       export, fresh, conflicts (main.js), apply (skip), again (overwrite) on an emulator
  retired --index DIR  compares CompanionRetiredPackages.REPLACEMENTS with retired-packages.json of the index clone
  cleanup              removes the device directory, the result files and the fixture folder

Output: one PASS / FAIL line per check with key numbers, and INFO lines; never a setting value, token or password
(R4). Exit status 1 when a check failed. Nothing is tapped on the device; pm clear and appops are used on emulators only.
zh-CN: 伴生包在设备上导出与应用的检查 (ROADMAP P5.1). 设备端为仪器测试 CompanionPackDeviceTest. 导出后拉回并用 pack_inspect.py 校验; 模拟器上
清空宿主 (全新安装的宿主), 用包内 APK 经 adb 重装内嵌插件, 再经 "应用伴生包" 走不需要系统确认的路径: 不安装插件, 导入设置, 写入文件. 输出只有
每项的通过 / 失败与关键数值, 不打印设置值, 令牌与口令 (R4). 不代点任何界面; pm clear 与 appops 只用于模拟器.
"""
import argparse
import hashlib
import json
import pathlib
import re
import shutil
import subprocess
import sys
import time
import urllib.request
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
TOOLS = HERE.parent
ROOT = TOOLS.parent
HOST = 'org.autojs.autojs6'
RUNNER = 'org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner'
TEST = 'org.autojs.autojs.ui.companion.apply.CompanionPackDeviceTest'
PREFIX = 'io.github.supermonster003.autojs6.plugin.'
ACCESSIBILITY_SERVICE = 'org.autojs.autojs.core.accessibility.AccessibilityServiceUsher'
NOTIFICATION_LISTENER = 'org.autojs.autojs.core.notification.NotificationListenerService'
DEVICE_DIR = '/sdcard/Download/aj6-companion-p5'
PACK_NAME = 'p5-sample.aj6pack'
OUT_DIR = 'files/companion-p5'
FIXTURE = 'p5-fixture'
DEFAULT_INDEX = ROOT.parent / 'AutoJs6-Official-Plugins-Index'
failures = []


def adb(serial, *args, check=False, timeout=900):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    if check and result.returncode != 0:
        tail = (result.stderr or result.stdout).decode('utf-8', 'replace').strip().splitlines()[-1:]
        sys.exit('adb %s failed: %s' % (args[0], tail))
    return result


def shell(serial, command):
    return adb(serial, 'shell', command).stdout.decode('utf-8', 'replace').replace('\r', '')


def report(ok, name, detail=''):
    print('%s %s%s' % ('PASS' if ok else 'FAIL', name, (': ' + detail) if detail else ''), flush=True)
    if not ok:
        failures.append(name)
    return ok


def info(text):
    print('INFO ' + text, flush=True)


def short(pkg):
    return pkg[len(PREFIX):] if pkg.startswith(PREFIX) else pkg


def full(name):
    return name if name.startswith(PREFIX) or name.count('.') > 2 else PREFIX + name


def names(text):
    return [full(n.strip()) for n in (text or '').split(',') if n.strip()]


def is_emulator(serial):
    return serial.startswith('emulator-')


def sdk(serial):
    return int(shell(serial, 'getprop ro.build.version.sdk').strip() or 0)


def version_code(serial, package):
    m = re.search(r'versionCode=(\d+)', shell(serial, 'dumpsys package %s' % package))
    return int(m.group(1)) if m else None


def run_as_read(serial, rel):
    """A private file of the host, None when it is missing (exec-out exits 0 then). zh-CN: 宿主私有文件, 不存在时为 None."""
    result = adb(serial, 'exec-out', "run-as %s sh -c 'cat %s 2>/dev/null'" % (HOST, rel))
    return result.stdout if result.returncode == 0 and result.stdout else None


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def device_sha256(serial, path):
    """SHA-256 of a device file, hashed here (API 24 has no sha256sum). zh-CN: 设备文件的 SHA-256, 在本机计算 (API 24 没有 sha256sum)."""
    if shell(serial, "ls '%s' 2>/dev/null" % path).strip() != path:
        return None
    result = adb(serial, 'exec-out', 'cat', path)
    return sha256_bytes(result.stdout) if result.returncode == 0 else None


# ---- instrumentation ----

def instrument(serial, test, extra, timeout):
    """Runs one test of CompanionPackDeviceTest; returns (status, first stack line). zh-CN: 运行一个测试, 返回状态与首行堆栈."""
    command = ['shell', 'am', 'instrument', '-w', '-r']
    for key, value in extra.items():
        command += ['-e', key, str(value)]
    command += ['-e', 'class', '%s#%s' % (TEST, test), RUNNER]
    out = adb(serial, *command, timeout=timeout).stdout.decode('utf-8', 'replace').replace('\r', '')
    code, stack = None, ''
    for line in out.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: stack='):
            stack = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: '):
            value = int(line.split(': ', 1)[1])
            if value != 1:
                code = value
    status = {0: 'PASS', -1: 'ERROR', -2: 'FAIL', -3: 'IGNORED', -4: 'SKIPPED'}.get(code, 'NO RESULT')
    if status == 'NO RESULT':
        stack = (out.strip().splitlines() or [''])[-1]
    return status, stack


def test_result(serial, name):
    data = run_as_read(serial, '%s/%s.json' % (OUT_DIR, name))
    try:
        return json.loads(data.decode('utf-8')) if data else None
    except ValueError:
        return None


# ---- commands ----

def cmd_plugins(args):
    serial, work = args.serial, pathlib.Path(args.work)
    cache = work / 'apks'
    cache.mkdir(parents=True, exist_ok=True)
    for spec in args.install.split(','):
        name, _, code = spec.strip().partition('@')
        pkg = full(name)
        manifest = json.loads((pathlib.Path(args.index) / 'release-manifests' / pkg / ('%s.json' % code)).read_text(encoding='utf-8'))
        artifact = next((a for a in manifest['artifacts'] if '-universal' in a['name']), manifest['artifacts'][0] if len(manifest['artifacts']) == 1 else None)
        if artifact is None:
            report(False, 'plugin-%s' % short(pkg), 'no universal artifact in %s' % code)
            continue
        local = cache / artifact['name']
        if not local.exists() or sha256_bytes(local.read_bytes()) != artifact['sha256']:
            url = 'https://github.com/%s/%s/releases/download/%s/%s' % (manifest['owner'], manifest['repository'], manifest['releaseTag'], artifact['name'])
            with urllib.request.urlopen(url, timeout=300) as response:
                local.write_bytes(response.read())
        ok = sha256_bytes(local.read_bytes()) == artifact['sha256']
        if report(ok, 'plugin-sha256-%s' % short(pkg), '%s %d bytes' % (manifest['versionName'], local.stat().st_size)):
            r = adb(serial, 'install', '-r', '-d', str(local))
            report(r.returncode == 0 and version_code(serial, pkg) == int(code), 'plugin-installed-%s' % short(pkg), 'versionCode %s' % version_code(serial, pkg))


def grant(serial, level):
    if not is_emulator(serial):
        return
    if level >= 30:
        adb(serial, 'shell', 'appops', 'set', HOST, 'MANAGE_EXTERNAL_STORAGE', 'allow')
    else:
        for permission in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
            adb(serial, 'shell', 'pm', 'grant', HOST, 'android.permission.' + permission)
    if level >= 26:
        adb(serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')


def cmd_host(args):
    serial = args.serial
    root = pathlib.Path(args.root)
    abi = shell(serial, 'getprop ro.product.cpu.abi').strip()
    app_dir = root / 'app/build/outputs/apk/app/debug'
    apks = sorted(app_dir.glob('autojs6-v*-%s.apk' % abi)) or sorted(app_dir.glob('autojs6-v*-universal.apk'))
    test_apk = root / 'app/build/outputs/apk/androidTest/app/debug/app-app-debug-androidTest.apk'
    for label, apk in (('host', apks[-1] if apks else None), ('test', test_apk)):
        if apk is None or not apk.exists():
            report(False, 'install-' + label, 'no APK built')
            continue
        r = adb(serial, 'install', '-r', '-t', '-d', str(apk))
        report(r.returncode == 0, 'install-' + label, apk.name)
    grant(serial, sdk(serial))
    out = shell(serial, 'dumpsys package %s' % HOST)
    info('host versionCode=%s lastUpdateTime=%s' % (re.search(r'versionCode=(\d+)', out).group(1), re.search(r'lastUpdateTime=([^\n]+)', out).group(1).strip()))


def cmd_seed(args):
    sys.path.insert(0, str(TOOLS / 'settings'))
    import device_store_check as base
    import device_upgrade_check as upgrade
    adb(args.serial, 'shell', 'monkey', '-p', HOST, '-c', 'android.intent.category.LAUNCHER', '1')
    time.sleep(3)
    script = (TOOLS / 'settings' / 'device' / 'upgrade_seed.js').read_text(encoding='utf-8')
    lines = base.run_script(args.serial, 'var AJ6_PLAN = %s;\n' % json.dumps(upgrade.PLAN) + script, 90)
    seeded = [l for l in lines if l.startswith(('PASS seed', 'FAIL seed'))]
    report(bool(seeded) and seeded[0].startswith('PASS'), 'seed-host', seeded[0][5:] if seeded else 'no result')
    if args.mcp:
        r = subprocess.run([sys.executable, '-I', str(TOOLS / 'settings' / 'device_plugin_transfer_check.py'), '-s', args.serial, 'seed', '--values', 'A',
                            '--plugins', 'mcp', '--mcp-token'], capture_output=True, text=True, encoding='utf-8', errors='replace')
        lines = [l for l in r.stdout.splitlines() if l.startswith(('PASS', 'FAIL'))]
        report(r.returncode == 0 and bool(lines) and all(l.startswith('PASS') for l in lines), 'seed-mcp', '%d checks' % len(lines))


def cmd_export(args):
    serial, work = args.serial, pathlib.Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    remote = '%s/%s' % (DEVICE_DIR, PACK_NAME)
    adb(serial, 'shell', 'mkdir', '-p', DEVICE_DIR)
    adb(serial, 'shell', 'run-as', HOST, 'rm', '-f', '%s/export.json' % OUT_DIR)
    extra = {'companion_export': remote, 'companion_embed': ','.join(names(args.embed)), 'companion_manifest_only': ','.join(names(args.manifest_only))}
    if args.plugin_settings:
        extra['companion_plugin_settings'] = ','.join(names(args.plugin_settings))
    if args.password:
        extra['companion_password'] = 'generate'
    status, stack = instrument(serial, 'exportSample', extra, 900)
    if args.password:
        secret = run_as_read(serial, '%s/password.txt' % OUT_DIR)
        adb(serial, 'shell', 'run-as', HOST, 'rm', '-f', '%s/password.txt' % OUT_DIR)
        if secret:
            (work / 'password.txt').write_bytes(secret)
        report(bool(secret), 'password-kept', 'in WORK/password.txt, removed from the device' if secret else 'no password file')
    res = test_result(serial, 'export')
    report(status == 'PASS', 'export-test', status if status == 'PASS' else '%s %s' % (status, stack[:200]))
    if not res or 'bytes' not in res:
        report(False, 'export-result', json.dumps(res)[:300] if res else 'no result file')
        return None
    (work / 'export.json').write_text(json.dumps(res), encoding='utf-8')
    local = work / PACK_NAME
    adb(serial, 'pull', remote, str(local), check=True)
    report(local.stat().st_size == res['bytes'], 'pack-pulled', '%d bytes in %d ms' % (local.stat().st_size, res['millis']))
    r = subprocess.run([sys.executable, '-I', str(HERE / 'pack_inspect.py'), str(local)], capture_output=True, text=True, encoding='utf-8', errors='replace')
    lines = r.stdout.splitlines()
    for line in lines:
        if line.startswith(('FAIL', 'WARN', 'plugins:', 'settings:', 'permissions:', 'files:')):
            info('  ' + line if not line.startswith(('FAIL', 'WARN')) else line)
    report(r.returncode == 0 and lines and lines[-1].startswith('structure: PASS'), 'pack-inspect', lines[-1] if lines else 'no output')
    report(res['embedded'] == len(names(args.embed)) and res['manifestOnly'] == len(names(args.manifest_only)), 'pack-plugins',
           '%d embedded, %d manifest-only' % (res['embedded'], res['manifestOnly']))
    report(res['categories'] > 0 and res['pluginSettings'] == len(names(args.plugin_settings)), 'pack-settings',
           '%d categories, %d plugin settings, sealed %s, password slot %s' % (res['categories'], res['pluginSettings'], res['sealed'], res['passwordSlot']))
    report(len(res['files']) == 4, 'pack-files', '%d files' % len(res['files']))
    info('permissions in the pack: %d (%s)' % (len(res['permissions']), ', '.join(res['permissions'])))
    return res


def cmd_use(args):
    """P9.1: the facts of a pack autojs6-companion build made, as export would give them. zh-CN: build 做出的包, 写成 export 的结果."""
    serial, work = args.serial, pathlib.Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    local = work / PACK_NAME
    shutil.copyfile(args.pack, local)
    # A pack of an earlier run must not be applied instead (apply pushes only when the device has none).
    adb(serial, 'shell', 'rm', '-f', '%s/%s' % (DEVICE_DIR, PACK_NAME))
    r = subprocess.run([sys.executable, '-I', str(HERE / 'pack_inspect.py'), str(local)], capture_output=True, text=True, encoding='utf-8', errors='replace')
    lines = r.stdout.splitlines()
    report(r.returncode == 0 and lines and lines[-1].startswith('structure: PASS'), 'pack-inspect', lines[-1] if lines else 'no output')
    with zipfile.ZipFile(local) as z:
        m = json.loads(z.read('pack.json'))
    plugins = m.get('plugins') or []
    settings = m.get('settings') or {}
    res = {
        'bytes': local.stat().st_size, 'millis': 0, 'source': 'use', 'workingDirectory': None,
        'embedded': sum(1 for p in plugins if p.get('apk')), 'manifestOnly': sum(1 for p in plugins if not p.get('apk')),
        'plugins': [{'pkg': p['packageName'], 'versionCode': p['versionCode'], 'embedded': bool(p.get('apk'))} for p in plugins],
        'categories': settings.get('categories', 0), 'pluginSettings': settings.get('plugins', 0),
        'sealed': settings.get('sealed', False), 'passwordSlot': settings.get('passwordSlot', False),
        'permissions': (m.get('permissions') or {}).get('entries', []),
        'files': [{'path': f['path'], 'sha256': f['sha256'], 'size': f['sizeBytes']} for f in (m.get('files') or {}).get('entries', [])],
    }
    (work / 'export.json').write_text(json.dumps(res), encoding='utf-8')
    info('pack %s: %d bytes, made by %s for %s; %d embedded, %d manifest-only, settings %s categories / %s plugins (sealed %s, password slot %s), %d permissions, %d files' % (
        pathlib.Path(args.pack).name, res['bytes'], m['device']['model'], ', '.join(m['device']['abis']), res['embedded'], res['manifestOnly'],
        res['categories'], res['pluginSettings'], res['sealed'], res['passwordSlot'], len(res['permissions']), len(res['files'])))
    for p in res['plugins']:
        if not p['embedded']:
            v = version_code(serial, p['pkg'])
            report(v == p['versionCode'], 'manifest-only-installed-%s' % short(p['pkg']), 'versionCode %s on the device, %s in the pack' % (v, p['versionCode']))


def exported(args):
    path = pathlib.Path(args.work) / 'export.json'
    if not path.exists():
        sys.exit('no export in WORK: run export first')
    return json.loads(path.read_text(encoding='utf-8'))


def cmd_fresh(args):
    serial, work = args.serial, pathlib.Path(args.work)
    if not is_emulator(serial):
        sys.exit('fresh clears the data of the host: emulators only')
    res = exported(args)
    with zipfile.ZipFile(work / PACK_NAME) as z:
        manifest = json.loads(z.read('pack.json'))
        for plugin in manifest['plugins']:
            if not plugin.get('apk'):
                info('manifest-only %s stays installed (versionCode %s)' % (short(plugin['packageName']), version_code(serial, plugin['packageName'])))
                continue
            local = work / ('pack-%s.apk' % short(plugin['packageName']))
            local.write_bytes(z.read(plugin['apk']['file']))
            adb(serial, 'uninstall', plugin['packageName'])
            r = adb(serial, 'install', str(local))
            local.unlink()
            report(r.returncode == 0 and version_code(serial, plugin['packageName']) == plugin['versionCode'], 'adb-installed-%s' % short(plugin['packageName']),
                   'versionCode %s from the pack' % plugin['versionCode'])
    r = adb(serial, 'shell', 'pm', 'clear', HOST)
    report(r.returncode == 0 and b'Success' in r.stdout, 'host-cleared')
    level = sdk(serial)
    grant(serial, level)
    # The other permissions of the pack, so the permission step asks for nothing (no system page; P3.4 has the wizard).
    # zh-CN: 包内的其他权限照原样授予, 权限步骤不弹系统页面 (带预选的向导见 P3.4).
    # Every entry adb can grant (the table of P8.2, as `autojs6-companion deploy` grants them; P10.1 packs carry nine).
    # zh-CN: adb 能授予的条目都授予 (P8.2 的表, 与 autojs6-companion deploy 相同; P10.1 的包有九项).
    ops = {'usage_stats': 'GET_USAGE_STATS', 'display_over_other_apps': 'SYSTEM_ALERT_WINDOW',
           'write_system_settings': 'WRITE_SETTINGS', 'project_media': 'PROJECT_MEDIA'}
    for pid in res['permissions']:
        if pid in ops:
            adb(serial, 'shell', 'appops', 'set', HOST, ops[pid], 'allow')
        elif pid == 'post_notifications' and level >= 33:
            adb(serial, 'shell', 'pm', 'grant', HOST, 'android.permission.POST_NOTIFICATIONS')
        elif pid == 'ignore_battery_optimizations':
            adb(serial, 'shell', 'dumpsys', 'deviceidle', 'whitelist', '+' + HOST)
        elif pid == 'notification_access' and level >= 27:
            adb(serial, 'shell', 'cmd', 'notification', 'allow_listener', HOST + '/' + NOTIFICATION_LISTENER)
    adb(serial, 'shell', 'pm', 'grant', HOST, 'android.permission.WRITE_SECURE_SETTINGS')
    with zipfile.ZipFile(work / PACK_NAME) as z:
        wants_a11y = bool((json.loads(z.read('pack.json')).get('permissions') or {}).get('accessibilityService'))
    if wants_a11y:
        current = shell(serial, 'settings get secure enabled_accessibility_services').strip()
        service = HOST + '/' + ACCESSIBILITY_SERVICE
        if service not in current.split(':'):
            value = service if current in ('', 'null') else current + ':' + service
            adb(serial, 'shell', 'settings', 'put', 'secure', 'enabled_accessibility_services', value)
        adb(serial, 'shell', 'settings', 'put', 'secure', 'accessibility_enabled', '1')
    if res.get('workingDirectory'):
        adb(serial, 'shell', 'rm', '-rf', '%s/%s' % (res['workingDirectory'], FIXTURE))


def cmd_conflicts(args):
    serial, work = args.serial, pathlib.Path(args.work)
    res = exported(args)
    made = {}
    # A path of the pack as it is (a pack of `use` has its own folders, P10.1); else one inside the export fixture.
    # zh-CN: 包内已有的路径原样使用 (use 的包有自己的目录, P10.1); 否则视为导出夹具目录下的路径.
    pack_paths = {f['path'] for f in res.get('files') or []}
    for path in args.paths.split(','):
        text = 'p5 old content of %s %d\n' % (path, time.time_ns())
        local = work / 'conflict.tmp'
        local.write_bytes(text.encode('utf-8'))
        inside = path in pack_paths or path.startswith(FIXTURE + '/')
        target = '%s/%s' % (res['workingDirectory'], path) if inside else '%s/%s/%s' % (res['workingDirectory'], FIXTURE, path)
        adb(serial, 'shell', 'mkdir', '-p', target.rsplit('/', 1)[0])
        adb(serial, 'push', str(local), target, check=True)
        local.unlink()
        made[target[len(res['workingDirectory']) + 1:]] = sha256_bytes(text.encode('utf-8'))
    (work / 'conflicts.json').write_text(json.dumps(made), encoding='utf-8')
    report(len(made) == len(args.paths.split(',')), 'conflicts-made', ', '.join(made))


def cmd_apply(args):
    serial, work = args.serial, pathlib.Path(args.work)
    res = exported(args)
    remote = '%s/%s' % (DEVICE_DIR, PACK_NAME)
    # Pushed again when the size differs too: an emulator killed right after the export can come back with that file
    # empty, and the removal in `use` finds no storage yet right after the boot (P10.1). zh-CN: 大小不同时也重新推送:
    # 导出后立即被强关的模拟器重启后该文件可能为空, 刚开机时 use 的删除也可能因外部存储未就绪而落空 (P10.1).
    if shell(serial, 'stat -c %%s %s 2>/dev/null' % remote).strip() != str((work / PACK_NAME).stat().st_size):
        adb(serial, 'shell', 'mkdir', '-p', DEVICE_DIR)
        adb(serial, 'push', str(work / PACK_NAME), remote, check=True)
    conflicts_file = work / 'conflicts.json'
    conflicts = json.loads(conflicts_file.read_text(encoding='utf-8')) if conflicts_file.exists() and args.expect == 'first' else {}
    versions_before = {p['pkg']: version_code(serial, p['pkg']) for p in res['plugins']}
    started = time.time()
    status, stack = instrument(serial, 'applyWithoutSystemConfirmations', {'companion_pack': remote, 'companion_policy': args.policy, 'companion_run': args.run, 'companion_settings': args.settings}, 900)
    elapsed = time.time() - started
    out = test_result(serial, args.run)
    report(status == 'PASS', 'apply-test-%s' % args.run, status if status == 'PASS' else '%s %s' % (status, stack[:200]))
    if not out or 'plan' not in out:
        report(False, 'apply-result', json.dumps(out)[:300] if out else 'no result file')
        return
    plan, result = out['plan'], out.get('result')
    if not res.get('workingDirectory') and out.get('workingDirectory'):
        # A pack of `use`: the working directory of the host, for cleanup. zh-CN: use 的包: 记下宿主的工作目录, 供 cleanup 使用.
        res['workingDirectory'] = out['workingDirectory']
        (work / 'export.json').write_text(json.dumps(res), encoding='utf-8')
    info('integrity check %.1f s, apply %.1f s, instrumentation %.1f s; settings ticked: %d categories, %d plugins' % (
        out['checkMillis'] / 1000, out.get('millis', 0) / 1000, elapsed, out['selected']['categories'], out['selected']['plugins']))
    info('plan: %s; installs %d, confirmations %d, settings %s, permissions %d, files %s' % (
        ', '.join('%s %s/%s' % (short(p['pkg']), p['action'], p['reason']) for p in plan['plugins']), plan['installs'], plan['confirmations'],
        plan['settings'], plan['permissions'], ', '.join('%s %s' % (f['path'], f['action']) for f in plan['files'])))
    report(plan['installs'] == 0 and plan['confirmations'] == 0, 'plan-no-confirmation', 'installs %d, system confirmations %d' % (plan['installs'], plan['confirmations']))
    report(all(p['action'] == 'SKIP' and p['reason'] == 'INSTALLED_SAME' for p in plan['plugins']), 'plan-plugins-skipped',
           '%d plugins INSTALLED_SAME' % sum(p['reason'] == 'INSTALLED_SAME' for p in plan['plugins']))
    if not result:
        report(False, 'apply-finished', 'no result')
        return
    report(not result['cancelled'] and result['clean'], 'apply-clean', 'cancelled %s, clean %s, retryable %s' % (result['cancelled'], result['clean'], result['retryable']))
    for p in result['plugins']:
        report(p['outcome'] == 'SKIPPED' and p['enabled'] is not False, 'plugin-%s' % short(p['pkg']), '%s, enabled %s' % (p['outcome'], p['enabled']))
    changed = [p for p, v in versions_before.items() if version_code(serial, p) != v]
    report(not changed, 'plugins-untouched', '%d versionCodes unchanged' % (len(versions_before) - len(changed)))
    perms = result['permissions']
    report(perms['state'] in ('DONE', 'SKIPPED', 'NOT_IN_PACK') and not perms['missing'], 'permissions', '%s, missing %s, accessibility %s' % (perms['state'], perms['missing'], perms['accessibility']))
    s = result['settings']
    report(s['state'] == 'DONE', 'settings-imported', '%s, categories %s, written %s, changed %s, failed effects %s, undoable %s' % (
        s['state'], s['categories'], s['written'], s['changed'], s['failedEffects'], s['undoable']))
    if args.expect == 'again':
        report(s['changed'] == 0, 'settings-again-unchanged', 'changed %s' % s['changed'])
    cmp_ = out.get('settingsCompare')
    if cmp_:
        report(cmp_['valuesSame'] == cmp_['values'] and cmp_['lockedBefore'] == 0, 'settings-same-as-pack',
               '%d / %d values in %d categories, locked %d' % (cmp_['valuesSame'], cmp_['values'], cmp_['categories'], cmp_['lockedBefore']))
        for d in cmp_['differ']:
            print('  differs: %s' % d)
        if cmp_['sealed']:
            report(cmp_['sealedSame'] == cmp_['sealed'], 'sealed-categories-same', '%d / %d (%s), opened by the device slot after pm clear' % (
                cmp_['sealedSame'], cmp_['sealed'], ', '.join(cmp_['sealedIds'])))
        for p in cmp_['plugins']:
            report(p['same'] == p['leaves'], 'plugin-settings-same-%s' % short(p['pkg']), '%d / %d leaves (exportedAt aside)%s' % (
                p['same'], p['leaves'], (', differ: ' + ', '.join(p['differ'])) if p['differ'] else ''))
    else:
        report(False, 'settings-same-as-pack', 'no comparison')
    expected = {f['path']: f for f in res['files']}
    for f in result['files']:
        path = f['path']
        on_device = device_sha256(serial, '%s/%s' % (out['workingDirectory'], path))
        pack_digest = expected.get(path, {}).get('sha256')
        if args.expect == 'again':
            report(f['outcome'] == 'UNCHANGED' and on_device == pack_digest, 'file-unchanged-%s' % path, '%s, same as the pack %s' % (f['outcome'], on_device == pack_digest))
        elif path in conflicts and args.policy == 'skip':
            report(f['outcome'] == 'SKIPPED' and on_device == conflicts[path], 'file-skipped-%s' % path, '%s, old content kept %s' % (f['outcome'], on_device == conflicts[path]))
        elif path in conflicts:
            report(f['outcome'] == 'OVERWRITTEN' and on_device == pack_digest and f['trashDigest'] == conflicts[path], 'file-overwritten-%s' % path,
                   '%s, old content in the trash %s' % (f['outcome'], f['trashDigest'] == conflicts[path]))
        else:
            ok = f['outcome'] in ('WRITTEN', 'UNCHANGED') and on_device == pack_digest
            report(ok, 'file-written-%s' % path, '%s, same as the pack %s' % (f['outcome'], on_device == pack_digest))
    report(len(result['files']) == len(expected), 'files-all-reported', '%d / %d' % (len(result['files']), len(expected)))


def cmd_all(args):
    if not is_emulator(args.serial):
        sys.exit('all clears the data of the host: emulators only')
    if cmd_export(args) is None:
        return
    cmd_fresh(args)
    args.paths = 'main.js'
    cmd_conflicts(args)
    args.run, args.policy, args.expect = 'apply-first', 'skip', 'first'
    cmd_apply(args)
    # Second apply with "overwrite": the file the first apply kept goes to the trash, the rest is unchanged.
    # zh-CN: 第二次以 "覆盖" 应用: 第一次保留的冲突文件进回收站, 其余未改变.
    args.run = 'apply-again'
    cmd_again(args)


def cmd_again(args):
    """A second apply with "overwrite" after "apply" with "skip" and conflicts. zh-CN: 在 "跳过" 且有冲突的应用之后, 以 "覆盖" 再次应用."""
    serial, work = args.serial, pathlib.Path(args.work)
    res = exported(args)
    conflicts_file = work / 'conflicts.json'
    conflicts = json.loads(conflicts_file.read_text(encoding='utf-8')) if conflicts_file.exists() else {}
    remote = '%s/%s' % (DEVICE_DIR, PACK_NAME)
    status, stack = instrument(serial, 'applyWithoutSystemConfirmations', {'companion_pack': remote, 'companion_policy': 'overwrite', 'companion_run': args.run, 'companion_settings': args.settings}, 900)
    out = test_result(serial, args.run)
    report(status == 'PASS', 'apply-test-%s' % args.run, status if status == 'PASS' else '%s %s' % (status, stack[:200]))
    if not out or not out.get('result'):
        report(False, 'apply-result', 'no result')
        return
    plan, result = out['plan'], out['result']
    info('integrity check %.1f s, apply %.1f s' % (out['checkMillis'] / 1000, out.get('millis', 0) / 1000))
    report(plan['installs'] == 0 and plan['confirmations'] == 0, 'again-plan-no-confirmation', 'installs %d, confirmations %d' % (plan['installs'], plan['confirmations']))
    report(all(p['outcome'] == 'SKIPPED' for p in result['plugins']), 'again-plugins-skipped', ', '.join('%s %s' % (short(p['pkg']), p['outcome']) for p in result['plugins']))
    s = result['settings']
    report(s['state'] == 'DONE' and s['changed'] == 0, 'again-settings-unchanged', '%s, written %s, changed %s' % (s['state'], s['written'], s['changed']))
    cmp_ = out.get('settingsCompare') or {}
    report(cmp_.get('valuesSame') == cmp_.get('values') and cmp_.get('sealedSame') == cmp_.get('sealed'), 'again-settings-same-as-pack',
           '%s / %s values, sealed %s / %s' % (cmp_.get('valuesSame'), cmp_.get('values'), cmp_.get('sealedSame'), cmp_.get('sealed')))
    expected = {f['path']: f for f in res['files']}
    for f in result['files']:
        path = f['path']
        on_device = device_sha256(serial, '%s/%s' % (out['workingDirectory'], path))
        pack_digest = expected.get(path, {}).get('sha256')
        if path in conflicts:
            report(f['outcome'] == 'OVERWRITTEN' and on_device == pack_digest and f['trashDigest'] == conflicts[path], 'again-file-overwritten-%s' % path,
                   '%s, old content in the trash %s' % (f['outcome'], f['trashDigest'] == conflicts[path]))
        else:
            report(f['outcome'] == 'UNCHANGED' and on_device == pack_digest, 'again-file-unchanged-%s' % path, f['outcome'])


def push_password(serial, work):
    """Puts WORK/password.txt into the private directory of the host (never on shared storage, never in an argument)."""
    data = (pathlib.Path(work) / 'password.txt').read_bytes()
    # Through the stdin of "adb shell" (exec-in writes an empty file on API 24). zh-CN: 经 adb shell 的标准输入 (API 24 上 exec-in 写出空文件).
    result = subprocess.run(['adb', '-s', serial, 'shell', "run-as %s sh -c 'mkdir -p %s && cat > %s/password.txt'" % (HOST, OUT_DIR, OUT_DIR)],
                            input=data, capture_output=True, timeout=60)
    return result.returncode == 0 and run_as_read(serial, '%s/password.txt' % OUT_DIR) == data


def cross_run(args, target, run, password):
    extra = {'companion_pack': '%s/%s' % (DEVICE_DIR, PACK_NAME), 'companion_policy': 'skip', 'companion_run': run, 'companion_settings': 'all', 'companion_undo': 'true'}
    if password:
        if not report(push_password(target, args.work), 'password-pushed-%s' % run, 'into the private directory of the host'):
            return None
        extra['companion_password_file'] = 'password.txt'
    status, stack = instrument(target, 'applyWithoutSystemConfirmations', extra, 900)
    if password:
        left = run_as_read(target, '%s/password.txt' % OUT_DIR)
        report(not left, 'password-deleted-%s' % run, 'the test deleted it after reading' if not left else 'still there')
        adb(target, 'shell', 'run-as', HOST, 'rm', '-f', '%s/password.txt' % OUT_DIR)
    out = test_result(target, run)
    report(status == 'PASS', 'apply-test-%s' % run, status if status == 'PASS' else '%s %s' % (status, stack[:200]))
    return out


def cmd_cross(args):
    serial, target, work = args.serial, args.to, pathlib.Path(args.work)
    res = exported(args)
    if not (work / 'password.txt').exists():
        sys.exit('no password in WORK: export with --password first')
    adb(target, 'shell', 'mkdir', '-p', DEVICE_DIR)
    adb(target, 'push', str(work / PACK_NAME), '%s/%s' % (DEVICE_DIR, PACK_NAME), check=True)
    report(shell(serial, 'settings get secure android_id').strip() != shell(target, 'settings get secure android_id').strip(), 'other-device', '%s -> %s, ANDROID_ID differs' % (serial, target))

    out = cross_run(args, target, 'cross-no-password', False)
    if out and out.get('result'):
        i, s = out['inspection'], out['result']['settings']
        report(i['password'] + i['passwordPlugins'] > 0, 'sealed-parts-need-password', '%d categories, %d plugin settings need the password' % (i['password'], i['passwordPlugins']))
        locked_plugins = [p for p in s['plugins'] if p['written'] == 0]
        report(s['state'] == 'DONE' and s['credentialsLocked'] is True, 'no-password-skips-sealed', 'settings %s, credentials locked %s, plugin settings %s' % (
            s['state'], s['credentialsLocked'], ', '.join('%s written %s failure %s' % (short(p['pkg']), p['written'], p['failure']) for p in s['plugins']) or 'none written'))
        c = out.get('settingsCompare') or {}
        report(c.get('valuesSame') == c.get('values'), 'no-password-plain-imported', '%s / %s values in %s categories' % (c.get('valuesSame'), c.get('values'), c.get('categories')))
        info('without the password: written %s, changed %s, skips %s' % (s['written'], s['changed'], s['skips']))
    out = cross_run(args, target, 'cross-password', True)
    if out and out.get('result'):
        u, s, c = out['unlocked'], out['result']['settings'], out.get('settingsCompare') or {}
        report(u['password'] + u['passwordPlugins'] == 0 and u['locked'] + u['lockedPlugins'] == 0, 'password-opens', 'still sealed %d, locked %d' % (u['password'] + u['passwordPlugins'], u['locked'] + u['lockedPlugins']))
        report(s['state'] == 'DONE' and not s['credentialsLocked'], 'password-imports-sealed', 'written %s, changed %s, credentials locked %s' % (s['written'], s['changed'], s['credentialsLocked']))
        report(c.get('valuesSame') == c.get('values'), 'settings-same-as-pack', '%s / %s values in %s categories' % (c.get('valuesSame'), c.get('values'), c.get('categories')))
        report(c.get('sealed', 0) > 0 and c.get('sealedSame') == c.get('sealed'), 'sealed-categories-same', '%s / %s (%s), opened by the password on another device' % (
            c.get('sealedSame'), c.get('sealed'), ', '.join(c.get('sealedIds', []))))
        for p in c.get('plugins', []):
            report(p['same'] == p['leaves'], 'plugin-settings-same-%s' % short(p['pkg']), '%d / %d leaves (exportedAt aside)' % (p['same'], p['leaves']))
        report(out.get('undoOffered') is True, 'undo-offered', 'result undoable %s' % s['undoable'])
        undo = out.get('undo') or {}
        cb = undo.get('compareWithBefore') or {}
        report(cb.get('valuesSame') == cb.get('values') and cb.get('sealedSame') == cb.get('sealed'), 'undo-restores-before',
               'undo wrote %s, changed %s; %s / %s values and %s / %s sealed as before the import' % (undo.get('written'), undo.get('changed'), cb.get('valuesSame'), cb.get('values'), cb.get('sealedSame'), cb.get('sealed')))
        for p in cb.get('plugins', []):
            report(p['same'] == p['leaves'], 'undo-plugin-settings-%s' % short(p['pkg']), '%d / %d leaves as before' % (p['same'], p['leaves']))


def cmd_retired(args):
    text = (ROOT / 'app/src/main/java/org/autojs/autojs/core/companion/CompanionRetiredPackages.kt').read_text(encoding='utf-8')
    snapshot = {PREFIX + a: PREFIX + b for a, b in re.findall(r'"([a-z0-9.]+)"\s+to\s+"([a-z0-9.]+)"', text)}
    index = json.loads((pathlib.Path(args.index) / 'retired-packages.json').read_text(encoding='utf-8'))['replacements']
    only_snapshot = sorted(set(snapshot) - set(index))
    only_index = sorted(set(index) - set(snapshot))
    differ = sorted(k for k in set(snapshot) & set(index) if snapshot[k] != index[k])
    head = subprocess.run(['git', '-C', str(args.index), 'log', '-1', '--format=%h %cs', '--', 'retired-packages.json'], capture_output=True, text=True).stdout.strip()
    report(not (only_snapshot or only_index or differ), 'retired-packages-snapshot', '%d in the snapshot, %d in the index (retired-packages.json %s); only snapshot %s, only index %s, differ %s' % (
        len(snapshot), len(index), head, only_snapshot, only_index, differ))


def cmd_cleanup(args):
    serial = args.serial
    adb(serial, 'shell', 'rm', '-rf', DEVICE_DIR)
    (pathlib.Path(args.work) / 'password.txt').unlink(missing_ok=True)
    adb(serial, 'shell', 'run-as', HOST, 'rm', '-rf', OUT_DIR)
    work = pathlib.Path(args.work)
    if (work / 'export.json').exists() and exported(args).get('workingDirectory'):
        adb(serial, 'shell', 'rm', '-rf', '%s/%s' % (exported(args)['workingDirectory'], FIXTURE))
    info('device directory, results and fixture removed')


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', required=True)
    parser.add_argument('command', choices=['plugins', 'host', 'seed', 'export', 'use', 'fresh', 'conflicts', 'apply', 'again', 'all', 'cross', 'retired', 'cleanup'])
    parser.add_argument('--install')
    parser.add_argument('--index', default=str(DEFAULT_INDEX))
    parser.add_argument('--root', default=str(ROOT))
    parser.add_argument('--mcp', action='store_true')
    parser.add_argument('--embed')
    parser.add_argument('--manifest-only')
    parser.add_argument('--plugin-settings')
    parser.add_argument('--paths')
    parser.add_argument('--run', default='apply')
    parser.add_argument('--policy', choices=['skip', 'overwrite'], default='skip')
    parser.add_argument('--expect', choices=['first', 'again'], default='first')
    parser.add_argument('--settings', choices=['all', 'default'], default='all')
    parser.add_argument('--password', action='store_true')
    parser.add_argument('--to')
    parser.add_argument('--pack')
    args = parser.parse_args()
    {'plugins': cmd_plugins, 'host': cmd_host, 'seed': cmd_seed, 'export': cmd_export, 'use': cmd_use, 'fresh': cmd_fresh, 'conflicts': cmd_conflicts,
     'apply': cmd_apply, 'again': cmd_again, 'all': cmd_all, 'cross': cmd_cross, 'retired': cmd_retired, 'cleanup': cmd_cleanup}[args.command](args)
    print('%s: %s' % (args.command, 'PASS' if not failures else 'FAIL (%d)' % len(failures)))
    sys.exit(1 if failures else 0)


if __name__ == '__main__':
    main()
