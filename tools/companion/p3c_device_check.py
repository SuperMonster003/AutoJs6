"""Device checks of applying a companion pack (docs/companion/ROADMAP.md P3.2, P3.3, P3.6 - P3.8; companion-p3c-apply).

Usage: py -3.12 -I -u tools/companion/p3c_device_check.py -s SERIAL --work DIR COMMAND [options]

The sample pack is made on the device itself, from plugins installed there (official signer): the device is then turned
into a freshly installed host and the pack applied to it, so the settings after the apply can be compared with the
settings of the export.

  host --apk APK        installs the debug host (adb install -r, data kept), prints versionCode and lastUpdateTime; on an
                        emulator allows all files access and "install unknown apps" (appops), since the pack and the
                        scripts are read from shared storage
  seed                  non-default host settings (the PLAN of tools/settings/device_upgrade_check.py, written by
                        tools/settings/device/upgrade_seed.js) and the test values of 3-Macaw Speech and MCP Server, with an
                        MCP token (tools/settings/device_plugin_transfer_check.py seed --values A --mcp-token)
  export --embed P,P,P --plugins P,P [--categories IDS]
                        writes the sample pack (the embedded plugins, every settings category but the data ones and "other" (internal
                        state), the plugin
                        settings of --plugins, sealed with a password made here and kept in WORK/password.txt, never
                        printed; the permissions the export preselects; a project folder) to the device and pulls it to
                        WORK/p3c-sample.aj6pack; then the digests of its settings archive, read with the password, go to
                        WORK/digests-source.json
  fresh --uninstall P,P,P
                        uninstalls those plugins and clears the data of the host (pm clear), then grants storage again on
                        an emulator, with the other permissions of the sample pack granted as before the export: a freshly
                        installed host that already has the sample pack in shared storage
  open                  pushes WORK/p3c-sample.aj6pack, opens it on the page "Apply companion pack" (in the task of the host),
                        waits for the integrity check and continues to the selection page
  select [--exclude P] [--policy skip|overwrite]
                        P3.2: "Use the latest versions" on changes the plan (only to LATEST downloads) and off restores it,
                        or without the index stays off; a left-out plugin becomes EXCLUDED; the file policy is taken
  restore               P3.2: the page is sent to the background, its process killed (run-as kill) and the host started from
                        the launcher: the page comes back to the same step with the same choices (instance state)
  password              opens the sealed parts with the password of WORK/password.txt (as the category step does after its
                        password dialog) and ticks every category and plugin of the archive
  confirm --expect none|installer|privileged
                        P3.3: the confirmation page says what the install capability of the device makes of the plan (no
                        3-Setup Installer / installer without privilege / silent), the two suggestions of D10 without
                        privilege, the cache needed; "Apply" is enabled only with enough cache. The expectation must also
                        fit what adb tells about the device (installer installed, Shizuku server running)
  authorize [--authorizer shizuku|root|dhizuku] [--timeout S]
                        P3.3: "Authorize with ..." of the confirmation page (asks 3-Setup Installer for that authorizer); a
                        person answers the grant dialog on the device; then the page must count as privileged
  texts                 prints the texts of the page as it is now (no setting value is ever on the page)
  apply [--cancel-after N] [--stop-installer-after N] [--timeout S] [--files-policy skip|overwrite]
                        P3.6 / P3.8: from the selection page again (so the plan sees files made since), with --files-policy
                        taken as the file policy, applies the plan; with --cancel-after, "Stop" of the page once the
                        progress shows N plugins installed; with --stop-installer-after, "Cancel remaining" of the
                        installer's progress dialog once N plugins are installed (found by its text among the windows of
                        the host, as a person stopping the installation would). Prints the result per part; the plugins are checked with pm, the settings with the
                        digests (WORK/digests-source.json against a fresh export of the same parts: plain categories per
                        key, sealed categories whole, plugin documents per JSON leaf apart from "exportedAt", the export
                        time of the document), files and the trash with --files-policy
  again                 P3.8: "Apply again" after a stopped or partly failed apply: done items are skipped, the rest done
  files-setup --conflicts PATH,PATH
                        P3.7: puts files of other content at those paths of the working directory (relative paths of the
                        pack's files)
  source-digests        the digests of the settings in WORK/p3c-sample.aj6pack again, read with the password
  compare               compares the settings of the device with WORK/digests-source.json (as apply does)
  cleanup               removes the device directory and the private test files of the host

Each check prints PASS / FAIL with key numbers; the exit code is 1 when one failed. Nothing is tapped: the system install
confirmations, permission requests and the Shizuku grant are left to a person (the commands wait for them). No setting
value, token or password is printed (R4). appops and pm clear are used on emulators only (-s emulator-*).
zh-CN: 应用伴生包的设备检查 (ROADMAP P3.2, P3.3, P3.6 - P3.8). 样本包在设备本机由已装插件导出, 然后把设备变成 "全新安装的宿主" 再应用, 以便与导出时的设置比较.
不代点任何界面; 系统安装确认, 权限申请与 Shizuku 授权由人操作. 不打印设置值, 令牌与口令 (R4). appops 与 pm clear 只用于模拟器.
"""
import argparse
import hashlib
import json
import pathlib
import re
import secrets
import subprocess
import sys
import time
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
TOOLS = HERE.parent
sys.path.insert(0, str(TOOLS / 'settings'))

HOST = 'org.autojs.autojs6'
RUN_ACTIVITY = 'org.autojs.autojs.external.open.RunIntentActivity'
DEVICE_DIR = '/sdcard/Download/aj6-companion-p3c'
PACK_NAME = 'p3c-sample.aj6pack'
RESULT_DIR = 'files/companion-p3c'
PREFIX = 'io.github.supermonster003.autojs6.plugin.'
INSTALLER = PREFIX + 'three.setup.installer'
FIXTURE = 'p3c-fixture'
FIXTURE_FILES = {
    'main.js': 'console.log("p3c main");\n',
    'project.json': '{"name": "p3c-fixture", "main": "main.js"}\n',
    'lib/util.js': 'module.exports = { twice: function (x) { return x * 2; } };\n',
    'res/notes.txt': 'p3c fixture notes\n',
}
failures = []


def adb(serial, *args, check=False, timeout=600):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    if check and result.returncode != 0:
        text = (result.stderr or result.stdout).decode('utf-8', 'replace').strip().splitlines()[-1:]
        sys.exit('adb %s failed: %s' % (args[0], text))
    return result


def shell(serial, command):
    return adb(serial, 'shell', command).stdout.decode('utf-8', 'replace').replace('\r', '')


def report(ok, name, detail=''):
    print('%s %s%s' % ('PASS' if ok else 'FAIL', name, (': ' + detail) if detail else ''))
    if not ok:
        failures.append(name)
    return ok


def is_emulator(serial):
    return serial.startswith('emulator-')


def run_as_read(serial, rel):
    result = adb(serial, 'exec-out', 'run-as', HOST, 'cat', rel)
    return result.stdout if result.returncode == 0 else None


def package_version(serial, package):
    m = re.search(r'versionCode=(\d+)', shell(serial, 'dumpsys package %s' % package))
    return int(m.group(1)) if m else None


def start_host(serial):
    listing = shell(serial, 'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER %s' % HOST)
    activity = next(l.strip() for l in listing.splitlines() if l.strip().startswith(HOST + '/') and 'leakcanary' not in l)
    adb(serial, 'shell', 'am', 'start', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.LAUNCHER', '-f', '0x10200000', '-n', activity, check=True)


def run_js(args, phase, wait=120, **params):
    """Runs device/p3c_flow.js for [phase] and returns its result (dict). zh-CN: 运行设备脚本的一个阶段并返回结果."""
    serial = args.serial
    work = pathlib.Path(args.work)
    params['phase'] = phase
    source = 'var AJ6 = %s;\n' % json.dumps(params) + (HERE / 'device' / 'p3c_flow.js').read_text(encoding='utf-8')
    local = work / ('p3c-%s.js' % phase)
    local.write_text(source, encoding='utf-8')
    remote = '%s/p3c-%s.js' % (DEVICE_DIR, phase)
    rel = '%s/result-%s.json' % (RESULT_DIR, phase)
    adb(serial, 'shell', 'mkdir', '-p', DEVICE_DIR, check=True)
    adb(serial, 'shell', 'run-as', HOST, 'rm', '-f', rel)
    adb(serial, 'push', str(local), remote, check=True)
    local.unlink()
    adb(serial, 'shell', 'am', 'start', '-n', '%s/%s' % (HOST, RUN_ACTIVITY), '-e', 'path', remote, check=True)
    deadline = time.time() + wait
    result = None
    try:
        while time.time() < deadline and result is None:
            time.sleep(1)
            data = run_as_read(serial, rel)
            if data:
                try:
                    result = json.loads(data.decode('utf-8'))
                except ValueError:
                    pass  # still being written. zh-CN: 仍在写入.
    finally:
        # The script may hold a password: it never stays on the device. zh-CN: 脚本可能含口令, 不留在设备上.
        adb(serial, 'shell', 'rm', '-f', remote)
    if result is None:
        report(False, 'phase-' + phase, 'no result within %d s' % wait)
        return None
    for c in result['checks']:
        report(c['ok'], c['name'], c['detail'])
    return result


def password(args):
    path = pathlib.Path(args.work) / 'password.txt'
    if not path.exists():
        path.write_text(secrets.token_urlsafe(18), encoding='utf-8')
    return path.read_text(encoding='utf-8').strip()


def short(pkg):
    return pkg[len(PREFIX):] if pkg.startswith(PREFIX) else pkg


def full(name):
    return name if '.' in name and name.count('.') > 2 else PREFIX + name


def plan_line(summary):
    return ', '.join('%s %s/%s%s' % (short(p['pkg']), p['action'], p['reason'], (' ' + p['target']) if p['target'] else '') for p in summary['plugins'])


# ---- commands ----

def cmd_host(args):
    serial = args.serial
    r = adb(serial, 'install', '-r', args.apk)
    report(r.returncode == 0, 'host-install', (r.stdout + r.stderr).decode('utf-8', 'replace').strip().splitlines()[-1])
    if is_emulator(serial):
        grant_storage(serial)
    out = shell(serial, 'dumpsys package %s' % HOST)
    print('INFO host versionCode=%s lastUpdateTime=%s' % (re.search(r'versionCode=(\d+)', out).group(1), re.search(r'lastUpdateTime=([^\n]+)', out).group(1)))
    start_host(serial)


def grant_storage(serial):
    adb(serial, 'shell', 'appops', 'set', HOST, 'MANAGE_EXTERNAL_STORAGE', 'allow')
    adb(serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')


def cmd_seed(args):
    import device_store_check as base
    import device_upgrade_check as upgrade
    script = (TOOLS / 'settings' / 'device' / 'upgrade_seed.js').read_text(encoding='utf-8')
    lines = base.run_script(args.serial, 'var AJ6_PLAN = %s;\n' % json.dumps(upgrade.PLAN) + script, 60)
    seeded = [l for l in lines if l.startswith('PASS seed') or l.startswith('FAIL seed')]
    report(bool(seeded) and seeded[0].startswith('PASS'), 'seed-host', seeded[0][5:] if seeded else 'no result')
    r = subprocess.run([sys.executable, '-I', str(TOOLS / 'settings' / 'device_plugin_transfer_check.py'), '-s', args.serial, 'seed', '--values', 'A',
                        '--plugins', 'macaw,mcp', '--mcp-token'], capture_output=True, text=True, encoding='utf-8', errors='replace')
    lines = [l for l in r.stdout.splitlines() if l.startswith(('PASS', 'FAIL'))]
    report(r.returncode == 0 and lines and all(l.startswith('PASS') for l in lines), 'seed-plugins', '%d checks' % len(lines))
    for l in lines:
        if l.startswith('FAIL'):
            print('  ' + l)


def cmd_export(args):
    serial = args.serial
    work = pathlib.Path(args.work)
    embed = [full(n) for n in args.embed.split(',')]
    plugins = [full(n) for n in args.plugins.split(',')] if args.plugins else []
    remote = '%s/%s' % (DEVICE_DIR, PACK_NAME)
    r = run_js(args, 'export', 300, embed=embed, plugins=plugins, categories=categories_of(args), password=password(args), pack=remote,
               fixture=FIXTURE, fixtureFiles=FIXTURE_FILES)
    if not r or not all(c['ok'] for c in r['checks']):
        return
    local = work / PACK_NAME
    adb(serial, 'pull', remote, str(local), check=True)
    with zipfile.ZipFile(local) as z:
        manifest = json.loads(z.read('pack.json'))
        names = z.namelist()
    report(len([n for n in names if n.startswith('plugins/') and n.endswith('.apk')]) == len(embed) and 'settings/archive.zip' in names, 'pack-pulled',
           '%d bytes, %d plugins embedded, %d files' % (local.stat().st_size, len(embed), len([n for n in names if n.startswith('files/')])))
    source_digests(args, plugins)


def cmd_compare(args):
    compare_digests(args)


def cmd_source_digests(args):
    """The digests of the settings in WORK's pack again (for example after the digest format changed). zh-CN: 重新计算 WORK 中样本包的设置摘要."""
    old = pathlib.Path(args.work) / 'digests-source.json'
    plugins = json.loads(old.read_text(encoding='utf-8'))['plugins'] if old.exists() else []
    source_digests(args, plugins)


def source_digests(args, plugins):
    """The digests of the settings in the pack, read on the device with the password. zh-CN: 包内设置的摘要, 在设备上用口令读取."""
    serial, work = args.serial, pathlib.Path(args.work)
    local = work / PACK_NAME
    archive = work / 'source-archive.zip'
    with zipfile.ZipFile(local) as z:
        archive.write_bytes(z.read('settings/archive.zip'))
    remote_archive = '%s/source-archive.zip' % DEVICE_DIR
    adb(serial, 'push', str(archive), remote_archive, check=True)
    archive.unlink()
    d = run_js(args, 'digest', 120, archive=remote_archive, password=password(args))
    adb(serial, 'shell', 'rm', '-f', remote_archive)
    if d:
        (work / 'digests-source.json').write_text(json.dumps({'digests': d['data']['digests'], 'categories': categories_of(args), 'plugins': plugins}), encoding='utf-8')
        report(True, 'digests-source', 'kept in WORK/digests-source.json')


def categories_of(args):
    """Every category id but the data ones and "other" (from SettingCategory.kt). zh-CN: 除数据分类与 "other" 外的全部分类 id."""
    if getattr(args, 'categories', None):
        return args.categories.split(',')
    text = (TOOLS.parent / 'app/src/main/java/org/autojs/autojs/core/pref/SettingCategory.kt').read_text(encoding='utf-8')
    ids = re.findall(r'SettingCategory\(\s*"([a-z0-9_]+)"', text)
    return [i for i in ids if not i.startswith('data_') and i != 'other']


def cmd_fresh(args):
    serial = args.serial
    if not is_emulator(serial):
        sys.exit('fresh clears the data of the host: emulators only')
    for name in args.uninstall.split(','):
        r = adb(serial, 'uninstall', full(name))
        print('INFO uninstall %s: %s' % (short(full(name)), r.stdout.decode().strip() or r.stderr.decode().strip()))
    r = adb(serial, 'shell', 'pm', 'clear', HOST)
    report(r.returncode == 0 and b'Success' in r.stdout, 'host-cleared')
    grant_storage(serial)
    # The other permissions of the sample pack, as granted before the export, so the permission step has nothing to ask
    # (the wizard with a preselection is P3.4's evidence) and the notification prompt does not cover the page.
    # zh-CN: 样本包的其他权限照导出前授予, 权限步骤无需询问 (带预选的向导见 P3.4 的证据), 通知权限提示也不会盖住页面.
    for op in ('GET_USAGE_STATS', 'SYSTEM_ALERT_WINDOW'):
        adb(serial, 'shell', 'appops', 'set', HOST, op, 'allow')
    for permission in ('android.permission.WRITE_SECURE_SETTINGS', 'android.permission.POST_NOTIFICATIONS'):
        adb(serial, 'shell', 'pm', 'grant', HOST, permission)
    start_host(serial)
    time.sleep(5)


def cmd_open(args):
    serial = args.serial
    local = pathlib.Path(args.work) / PACK_NAME
    remote = '%s/%s' % (DEVICE_DIR, PACK_NAME)
    adb(serial, 'shell', 'mkdir', '-p', DEVICE_DIR, check=True)
    adb(serial, 'push', str(local), remote, check=True)
    start_host(serial)
    time.sleep(3)
    r = run_js(args, 'open', 180, pack=remote, restart=True)
    if r and 'select' in r['data']:
        s = r['data']['select']
        print('INFO plan: %s; installs %d, confirmations %d, settings %s, permissions %d, files %d, cache %d / %d' % (
            plan_line(s), s['installs'], s['confirmations'], s['settings'], len(s['permissions']['preselect']), len(s['files']), s['cacheNeeded'], s['cacheFree']))


def cmd_select(args):
    r = run_js(args, 'select', 120, exclude=full(args.exclude) if args.exclude else None, policy=args.policy)
    if r:
        (pathlib.Path(args.work) / 'choices.json').write_text(json.dumps(r['data']['choices']), encoding='utf-8')
        if 'latest' in r['data']:
            print('INFO latest on: %s' % plan_line(r['data']['latest']))


def cmd_restore(args):
    serial = args.serial
    expected = json.loads((pathlib.Path(args.work) / 'choices.json').read_text(encoding='utf-8'))
    adb(serial, 'shell', 'input', 'keyevent', 'KEYCODE_HOME')
    time.sleep(3)
    pid = shell(serial, 'pidof %s' % HOST).strip().split()
    if pid:
        adb(serial, 'shell', 'run-as', HOST, 'kill', '-9', pid[0])
    time.sleep(2)
    after = shell(serial, 'pidof %s' % HOST).strip()
    report(bool(pid) and after != pid[0], 'process-killed', 'pid %s -> %s' % (pid[0] if pid else '-', after or 'none'))
    start_host(serial)
    time.sleep(3)
    top = re.search(r'topResumedActivity=ActivityRecord\{\S+ \S+ (\S+)', shell(serial, 'dumpsys activity activities'))
    report(top is not None and top.group(1).endswith('CompanionPackApplyActivity'), 'page-back-on-top', top.group(1) if top else '?')
    run_js(args, 'restore', 180, expectChoices=expected)


def cmd_password(args):
    r = run_js(args, 'password', 90, password=password(args))
    if r and 'settings' in r['data']:
        print('INFO settings: %s' % json.dumps(r['data']['settings']))


def device_capability(serial):
    """What adb tells: 3-Setup Installer installed and a Shizuku server running (Shizuku keeps its grants to itself).
    zh-CN: adb 能看到的安装能力: 是否装有 3-Setup Installer, Shizuku 服务是否在运行 (Shizuku 的授权只有它自己知道)."""
    installed = package_version(serial, INSTALLER) is not None
    running = 'shizuku_server' in shell(serial, 'ps -A -o NAME')
    return installed, running


def cmd_confirm(args):
    installed, running = device_capability(args.serial)
    possible = {'none': not installed, 'installer': installed, 'privileged': installed and running}[args.expect]
    report(possible, 'device-state-%s' % args.expect, 'adb: installer %s, Shizuku server %s' % (installed, running))
    r = run_js(args, 'confirm', 90, expect=args.expect)
    if r and 'confirm' in r['data']:
        s = r['data']['confirm']
        print('INFO confirm: installs %d, confirmations %d, cache %d / %d, installer %s' % (s['installs'], s['confirmations'], s['cacheNeeded'], s['cacheFree'], json.dumps(s['installer'])))


def check_result(args, r, label):
    serial = args.serial
    res = r['data']['result']
    print('INFO %s: %d s, cancelled %s, clean %s, retryable %s' % (label, r['data'].get('seconds', 0), res['cancelled'], res['clean'], res['retryable']))
    for p in res['plugins']:
        print('INFO   plugin %s: %s%s ready %s enabled %s' % (short(p['pkg']), p['outcome'], (' (' + p['detail'] + ')') if p['detail'] else '', p['ready'], p['enabled']))
    print('INFO   permissions %s, missing %s, accessibility %s' % (res['permissions']['state'], res['permissions']['missing'], res['permissions']['a11y']))
    s = res['settings']
    print('INFO   settings %s, categories %s, written %s, changed %s, plugins %s, failed effects %s%s' % (
        s['state'], s['categories'], s['written'], s['changed'], s['plugins'], s['failedEffects'], (' (' + s['detail'] + ')') if s['detail'] else ''))
    counts = {}
    for f in res['files']:
        counts[f['outcome']] = counts.get(f['outcome'], 0) + 1
    print('INFO   files %s, updates %s' % (json.dumps(counts), [short(u) for u in res['updates']]))
    for p in res['plugins']:
        if p['outcome'] in ('INSTALLED', 'UPDATED', 'SKIPPED'):
            report(package_version(serial, p['pkg']) is not None, 'installed-%s' % short(p['pkg']), p['outcome'])
    return res


def compare_digests(args):
    work = pathlib.Path(args.work)
    source = json.loads((work / 'digests-source.json').read_text(encoding='utf-8'))
    r = run_js(args, 'digest', 120, categories=source['categories'], plugins=source['plugins'], password=password(args))
    if not r:
        return
    a, b = source['digests'], r['data']['digests']
    keys_total = keys_same = 0
    differing = []
    for cid, keys in a['categories'].items():
        other = b['categories'].get(cid, {})
        for k, v in keys.items():
            keys_total += 1
            if other.get(k) == v:
                keys_same += 1
            else:
                differing.append('%s/%s' % (cid, k))
        for k in other:
            if k not in keys:
                keys_total += 1
                differing.append('%s/%s (only after)' % (cid, k))
    report(keys_same == keys_total and set(a['categories']) == set(b['categories']), 'settings-same-as-export',
           '%d / %d values in %d categories' % (keys_same, keys_total, len(a['categories'])))
    for d in differing[:20]:
        print('  differs: %s' % d)
    sealed_same = [cid for cid in a['sealed'] if b['sealed'].get(cid) == a['sealed'][cid]]
    report(len(sealed_same) == len(a['sealed']) and a['sealed'], 'sealed-categories-same', '%d / %d (%s)' % (len(sealed_same), len(a['sealed']), ', '.join(a['sealed'])))
    for pkg, entry in a['plugins'].items():
        other = b['plugins'].get(pkg) or {}
        same = other.get('digest') == entry['digest']
        detail = 'sealed' if entry['sensitive'] else 'plain'
        pa, pb = entry.get('paths'), other.get('paths')
        if not same and pa is not None and pb is not None:
            # "exportedAt" is when the document was exported (plugin-settings-transfer-protocol-v1.md), not a setting.
            # Only the names of the differing leaves are shown, never values (R4).
            # zh-CN: "exportedAt" 是文档的导出时间 (插件设置传输协议 v1), 不是设置. 只显示不同叶子的名称, 不显示值 (R4).
            leaves = set(pa) | set(pb)
            changed = sorted(p for p in leaves if pa.get(p) != pb.get(p) and p != '/exportedAt')
            same = not changed
            detail += ', %d / %d leaves the same (exportedAt aside)' % (len(leaves) - 1 - len(changed), len(leaves) - 1)
            if changed:
                detail += ', differ: ' + ', '.join(p + ('' if p in pa and p in pb else ' (only before)' if p in pa else ' (only after)') for p in changed[:20])
        report(same, 'plugin-settings-same-%s' % short(pkg), detail)


def check_files(args, res):
    work = pathlib.Path(args.work)
    made_path = work / 'conflicts.json'
    made = json.loads(made_path.read_text(encoding='utf-8')) if made_path.exists() else {}
    entries = {('%s/%s' % (FIXTURE, k)): hashlib.sha256(v.encode('utf-8')).hexdigest() for k, v in FIXTURE_FILES.items()}
    by_path = {f['path']: f for f in res['files']}
    query = {p: {'trashId': by_path.get(p, {}).get('trashId')} for p in entries}
    r = run_js(args, 'files-check', 60, files=query)
    if not r:
        return
    seen = r['data']['files']
    policy = args.files_policy
    for path, digest in entries.items():
        f = by_path.get(path)
        now = seen[path]
        if path in made:
            if policy == 'overwrite':
                ok = f and f['outcome'] == 'OVERWRITTEN' and now['digest'] == digest and now.get('trashDigest') == made[path] and (now.get('trashPath') or '').endswith(path)
                report(ok, 'file-overwritten-%s' % path, '%s, old content in the trash %s' % (f and f['outcome'], now.get('trashDigest') == made[path]))
            else:
                ok = f and f['outcome'] == 'SKIPPED' and now['digest'] == made[path]
                report(ok, 'file-skipped-%s' % path, '%s, old content kept %s' % (f and f['outcome'], now['digest'] == made[path]))
        else:
            ok = f and f['outcome'] in ('WRITTEN', 'UNCHANGED') and now['digest'] == digest
            report(ok, 'file-written-%s' % path, f and f['outcome'])


def cmd_apply(args):
    r = run_js(args, 'apply', args.timeout + 60, cancelAfterPlugins=args.cancel_after, timeout=args.timeout, policy=args.files_policy,
               stopInstallerAfter=args.stop_installer_after)
    if not r or 'result' not in r['data']:
        return
    res = check_result(args, r, 'apply')
    (pathlib.Path(args.work) / 'result-apply.json').write_text(json.dumps(r['data']), encoding='utf-8')
    if args.cancel_after is not None:
        report(res['cancelled'] and res['retryable'], 'stopped-midway', json.dumps(r['data'].get('cancelledAt')))
        return
    if args.stop_installer_after is not None:
        stop = r['data'].get('stoppedInInstaller') or {}
        outcomes = [p['outcome'] for p in res['plugins']]
        report(stop.get('pressed') and outcomes.count('INSTALLED') >= args.stop_installer_after and 'CANCELLED' in outcomes and res['retryable'],
               'stopped-in-installer', '%s; plugins %s' % (json.dumps(stop), ', '.join(outcomes)))
        return
    if res['settings']['state'] == 'DONE' and (pathlib.Path(args.work) / 'digests-source.json').exists():
        compare_digests(args)
    if args.files_policy:
        check_files(args, res)


def cmd_again(args):
    before = json.loads((pathlib.Path(args.work) / 'result-apply.json').read_text(encoding='utf-8'))['result']
    r = run_js(args, 'again', args.timeout + 60, timeout=args.timeout)
    if not r or 'result' not in r['data']:
        return
    plan = r['data']['plan']
    print('INFO plan again: %s; settings %s' % (plan_line(plan), plan['settings']))
    done_before = [p['pkg'] for p in before['plugins'] if p['outcome'] in ('INSTALLED', 'UPDATED')]
    skipped = [p for p in plan['plugins'] if p['pkg'] in done_before]
    report(all(p['action'] == 'SKIP' for p in skipped), 'again-skips-installed', '%d installed before, plan %s' % (len(done_before), [p['reason'] for p in skipped]))
    res = check_result(args, r, 'again')
    report(not res['cancelled'] and all(p['outcome'] in ('SKIPPED', 'INSTALLED', 'UPDATED') for p in res['plugins']), 'again-completes',
           ', '.join('%s %s' % (short(p['pkg']), p['outcome']) for p in res['plugins']))
    report(all(f['outcome'] in ('WRITTEN', 'UNCHANGED', 'OVERWRITTEN', 'SKIPPED') for f in res['files']), 'again-files',
           json.dumps({o: sum(1 for f in res['files'] if f['outcome'] == o) for o in set(f['outcome'] for f in res['files'])}))
    (pathlib.Path(args.work) / 'result-again.json').write_text(json.dumps(r['data']), encoding='utf-8')
    if res['settings']['state'] == 'DONE' and (pathlib.Path(args.work) / 'digests-source.json').exists():
        compare_digests(args)


def cmd_files_setup(args):
    paths = ['%s/%s' % (FIXTURE, p) for p in args.conflicts.split(',')]
    r = run_js(args, 'files-setup', 60, conflicts=paths)
    if r:
        (pathlib.Path(args.work) / 'conflicts.json').write_text(json.dumps(r['data']['made']), encoding='utf-8')


def cmd_authorize(args):
    print('INFO asking 3-Setup Installer for %s; the grant dialog on the device is for a person to answer (waiting up to %d s)' % (args.authorizer, args.timeout))
    run_js(args, 'authorize', args.timeout + 60, authorizer=args.authorizer, timeout=args.timeout)


def cmd_texts(args):
    r = run_js(args, 'texts', 60)
    if r:
        print('INFO state %s, settings %s' % (r['data'].get('state'), json.dumps(r['data'].get('settings'))))
        for t in r['data'].get('texts', []):
            print('  | ' + t.replace(chr(10), ' / ')[:160])


def cmd_cleanup(args):
    serial = args.serial
    adb(serial, 'shell', 'rm', '-rf', DEVICE_DIR)
    adb(serial, 'shell', 'run-as', HOST, 'rm', '-rf', RESULT_DIR)
    report(True, 'cleanup', DEVICE_DIR + ', ' + RESULT_DIR)


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', required=True)
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('host')
    p.add_argument('--apk', required=True)
    sub.add_parser('seed')
    p = sub.add_parser('export')
    p.add_argument('--embed', required=True)
    p.add_argument('--plugins', default='')
    p.add_argument('--categories')
    p = sub.add_parser('fresh')
    p.add_argument('--uninstall', required=True)
    sub.add_parser('open')
    p = sub.add_parser('select')
    p.add_argument('--exclude')
    p.add_argument('--policy', choices=('skip', 'overwrite'))
    sub.add_parser('restore')
    sub.add_parser('password')
    p = sub.add_parser('confirm')
    p.add_argument('--expect', required=True, choices=('none', 'installer', 'privileged'))
    for name in ('apply', 'again'):
        p = sub.add_parser(name)
        p.add_argument('--timeout', type=int, default=600)
        p.add_argument('--files-policy', choices=('skip', 'overwrite'))
        if name == 'apply':
            p.add_argument('--cancel-after', type=int)
            p.add_argument('--stop-installer-after', type=int)
    p = sub.add_parser('files-setup')
    p.add_argument('--conflicts', required=True)
    sub.add_parser('cleanup')
    sub.add_parser('source-digests')
    sub.add_parser('compare')
    sub.add_parser('texts')
    p = sub.add_parser('authorize')
    p.add_argument('--authorizer', default='shizuku', choices=('shizuku', 'root', 'dhizuku'))
    p.add_argument('--timeout', type=int, default=300)
    args = parser.parse_args()
    pathlib.Path(args.work).mkdir(parents=True, exist_ok=True)
    {'host': cmd_host, 'seed': cmd_seed, 'export': cmd_export, 'fresh': cmd_fresh, 'open': cmd_open, 'select': cmd_select, 'restore': cmd_restore,
     'password': cmd_password, 'confirm': cmd_confirm, 'apply': cmd_apply, 'again': cmd_again, 'files-setup': cmd_files_setup, 'cleanup': cmd_cleanup, 'texts': cmd_texts, 'authorize': cmd_authorize,
     'source-digests': cmd_source_digests, 'compare': cmd_compare}[args.command](args)
    sys.exit(1 if failures else 0)


if __name__ == '__main__':
    main()
