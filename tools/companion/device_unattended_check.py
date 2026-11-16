"""Device checks of the unattended entry of companion packs (docs/companion/ROADMAP.md P6.1 - P6.5; companion-p6-host).

Usage: py -3.12 -I -u tools/companion/device_unattended_check.py -s SERIAL --work DIR COMMAND [options]

Everything goes through adb, as the command line of P7b will: the entry is `adb shell content call --uri
content://org.autojs.autojs6.companion --method info|apply|status|cancel` (docs/dev/companion-unattended-contract-v1.md),
the files reach the inbox with `adb exec-in content write` where the content tool has `write` (Android 11 and later),
else with `adb push` to the inbox `info` names. Nothing is ever tapped on the device. A few states adb cannot see (the
plugin center switches, the first welcome, the operation "Undo last import" undoes) are read by
device/unattended_flow.js, run by AutoJs6 itself (RunIntentActivity).

  source --host-apk APK --plugin-apk APK[,APK...] [--disable PKG[,PKG]]
        an emulator becomes the source device: the host and the plugins are installed, the settings seeded and the
        pack exported with every plugin embedded and the settings of 3-Macaw Speech and MCP Server, sealed with a
        password kept in WORK/password.txt (p3c_device_check.py host / seed / export); --disable switches plugins off in
        the plugin center first (D12). WORK/p3c-sample.aj6pack, WORK/digests-source.json and WORK/source.json (the
        switches of the plugins) follow.
  platform [--fresh-apk APK] [--a11y-restore]
        P6.1: (b) with --fresh-apk (emulators only) the host is uninstalled and installed again, never started; without
        it (a real device) the host is force-stopped. Then `info` must start it and clear the stopped state. (a) the
        caller uid of `info` is 2000, 0 through `su` where there is one; an app (a script AutoJs6 runs) is refused.
        (c) both ways into the inbox (`content write`, `adb push`) where the device offers them: a small pack and a
        password file are written, `apply` reads them and deletes them. --a11y-restore puts the accessibility services
        back after the force-stop (it clears them).
  deploy --host-apk APK [--fresh] [--password | --wrong-password] [--categories IDS] [--plugins NAMES] [--files skip|overwrite]
        P6.3 - P6.5: installs the host and the plugins embedded in WORK/p3c-sample.aj6pack with adb (--fresh: emulators
        only, the host and those plugins are uninstalled first), grants the permissions of the pack as far as adb can,
        writes the slim pack (no APK, T16) and the password file into the inbox, `apply`, polls `status` and checks the
        result. --wrong-password expects PASSWORD_WRONG and no change. --plugins (Q38 B) passes the plugins extra:
        package names (short names get the plugin prefix) separated by commas, or an empty string for no plugin
        settings; `info` must list the feature, and the task must import exactly the requested plugin settings that
        can be ticked, the others ignored or left out.
  verify    the settings against WORK/digests-source.json (p3c_device_check.py compare), the plugin switches against
            WORK/source.json, the first welcome done, an operation for "Undo last import".
  undo      "Undo last import" (tools/settings/device_plugin_transfer_check.py undo), then no operation is left to undo.
  negative  P6.2 / P6.4: the codes of bad calls (BAD_ARGUMENT, NOT_FOUND, PASSWORD_FILE_MISSING, PASSWORD_EMPTY,
            INVALID_PACK before and during the task, NO_TASK, UNKNOWN_METHOD, BUSY, cancel, INTERRUPTED), and the
            plugins extra of Q38 B (not a package name, without the settings section).
  secrets   R4: the password of WORK/password.txt is in none of: logcat since the deploy, the answers kept in WORK, the
            task records of the host.
  cleanup   removes what the checks left on the device (scripts, results, inbox files).

Each check prints PASS / FAIL with key numbers; the exit code is 1 when one failed. No setting value, token or
password is printed (R4). Uninstalling and granting with appops are used on emulators only (-s emulator-*).
zh-CN: 伴生包无人值守入口的设备检查 (ROADMAP P6.1 - P6.5). 全部经 adb 完成, 不代点任何界面; adb 看不到的状态 (插件中心开关, 首次欢迎, 可撤销的操作)
由 AutoJs6 运行 device/unattended_flow.js 读取. 不打印设置值, 令牌与口令 (R4). 卸载与 appops 授权只用于模拟器.
"""
import argparse
import json
import pathlib
import re
import secrets as random_secrets
import subprocess
import sys
import tempfile
import time
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
TOOLS = HERE.parent

HOST = 'org.autojs.autojs6'
AUTHORITY = HOST + '.companion'
URI = 'content://' + AUTHORITY
RUN_ACTIVITY = 'org.autojs.autojs.external.open.RunIntentActivity'
DEVICE_DIR = '/sdcard/Download/aj6-companion-p6'
RESULT_DIR = 'files/companion-p6'
PRIVATE_INBOX = 'no_backup/companion/inbox'
TASK_DIR = 'files/companion/unattended'
PREFIX = 'io.github.supermonster003.autojs6.plugin.'
FULL_PACK = 'p3c-sample.aj6pack'
SLIM_NAME = 'p6-slim.aj6pack'
PASSWORD_NAME = 'p6-password.txt'
SAMPLES = HERE / 'samples'
failures = []


# ---- adb ----

def adb(serial, *args, check=False, timeout=600, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout, stdin=stdin)
    if check and result.returncode != 0:
        text = (result.stderr or result.stdout).decode('utf-8', 'replace').strip().splitlines()[-1:]
        sys.exit('adb %s failed: %s' % (args[0], text))
    return result


def shell(serial, command):
    return adb(serial, 'shell', command).stdout.decode('utf-8', 'replace').replace('\r', '')


def last_line(result):
    lines = (result.stdout + result.stderr).decode('utf-8', 'replace').strip().splitlines()
    return lines[-1][:200] if lines else 'exit %d' % result.returncode


def report(ok, name, detail=''):
    print('%s %s%s' % ('PASS' if ok else 'FAIL', name, (': ' + detail) if detail else ''))
    if not ok:
        failures.append(name)
    return ok


def info_line(name, detail):
    print('INFO %s: %s' % (name, detail))


def is_emulator(serial):
    return serial.startswith('emulator-')


def sdk_of(serial):
    return int(shell(serial, 'getprop ro.build.version.sdk').strip() or 0)


def package_state(serial):
    """stopped / notLaunched of the host for user 0, None when it is not installed."""
    out = shell(serial, 'dumpsys package %s' % HOST)
    m = re.search(r'User 0:.*?stopped=(\w+).*?notLaunched=(\w+)', out)
    return (m.group(1) == 'true', m.group(2) == 'true') if m else None


def version_code(serial, package):
    m = re.search(r'versionCode=(\d+)', shell(serial, 'dumpsys package %s' % package))
    return int(m.group(1)) if m else None


def run_as(serial, *command):
    return adb(serial, 'exec-out', 'run-as', HOST, *command)


def call(serial, method, arg=None, extras=()):
    """`content call` of the entry: the answer (dict), or {'exception': text} when the provider threw (T26)."""
    command = ['shell', 'content', 'call', '--uri', URI, '--method', method]
    if arg is not None:
        command += ['--arg', arg]
    for key, kind, value in extras:
        command += ['--extra', '%s:%s:%s' % (key, kind, value)]
    out = adb(serial, *command, timeout=120).stdout.decode('utf-8', 'replace').strip()
    start = out.find('{json=')
    if not out.startswith('Result: Bundle[') or start < 0 or not out.endswith('}]'):
        return {'exception': out.splitlines()[-1][:200] if out else 'no output'}
    return json.loads(out[start + len('{json='):-2])


def info_call(serial, attempts=3):
    """`info`, called again when it failed: the first start of a fresh install can outlast the time the system gives a
    provider to be published (`timeout publishing content providers`, contract section 1). zh-CN: 失败时重试的 info."""
    answer = call(serial, 'info')
    for _ in range(attempts - 1):
        if 'exception' not in answer:
            break
        time.sleep(2)
        answer = call(serial, 'info')
    return answer


def has_content_write(serial):
    return 'content write' in shell(serial, 'content 2>&1')


def upload(serial, local, name, answer, route=None):
    """Writes [local] into the inbox as [name]: `content write` where the tool has it, else `adb push` (T13, P6.1)."""
    route = route or ('write' if has_content_write(serial) else 'push')
    if route == 'write':
        # `adb exec-in` ends the connection once the bytes left the PC, and adbd then ends the remote command, often
        # before `content write` opened the file (P6.5). So the remote side reads exactly the size with `head -c` and
        # the connection stays open until `info` lists the file whole (the host renames it only when the writer closed
        # it); `adb shell ... <` is no way out: Windows adb reads that stdin as text (stops at 0x1A).
        # zh-CN: adb exec-in 在数据发完后即断开, adbd 随之结束远端命令, 常常在 content write 打开文件之前 (P6.5). 因此远端用 head -c 读取确切
        # 字节数, 连接保持到 info 列出完整的文件为止 (宿主在写入方关闭后才改名); adb shell ... < 不可行: Windows 的 adb 按文本读取该标准输入.
        size = pathlib.Path(local).stat().st_size
        writer = subprocess.Popen(['adb', '-s', serial, 'exec-in', 'head -c %d | content write --uri %s%s' % (size, answer['inboxUri'], name)],
                                  stdin=subprocess.PIPE, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
        try:
            with open(local, 'rb') as stream:
                while True:
                    chunk = stream.read(1 << 20)
                    if not chunk:
                        break
                    writer.stdin.write(chunk)
            writer.stdin.flush()
            deadline = time.time() + 30 + size / 1e6
            while time.time() < deadline:
                listed = {(f['name'], f['route']): f['size'] for f in call(serial, 'info').get('inboxFiles') or []}
                if listed.get((name, 'write')) == size:
                    return route, True, []
                if writer.poll() not in (None, 0):
                    break
                time.sleep(0.3)
            return route, False, ['not listed by info with %d bytes (writer %s)' % (size, writer.poll())]
        except OSError as e:
            return route, False, [type(e).__name__]
        finally:
            try:
                writer.stdin.close()
            except OSError:
                pass
            try:
                writer.wait(timeout=30)
            except subprocess.TimeoutExpired:
                writer.kill()
    r = adb(serial, 'push', str(local), answer['inbox'] + '/' + name)
    return route, r.returncode == 0, (r.stderr or r.stdout).decode('utf-8', 'replace').strip().splitlines()[-1:] if r.returncode else []


def inbox_names(serial, answer):
    """The files left in both inboxes (the private one through run-as: a debug host). zh-CN: 两个 inbox 中剩下的文件."""
    names = run_as(serial, 'ls', PRIVATE_INBOX).stdout.decode('utf-8', 'replace').split()
    listing = adb(serial, 'shell', 'ls', answer['inbox']) if answer.get('inbox') else None
    if listing is not None and listing.returncode == 0:
        names += listing.stdout.decode('utf-8', 'replace').split()
    return names


def wait_task(serial, task_id, timeout=300):
    """Polls `status` with long polling until the task ends; the last answer. zh-CN: 长轮询 status 直到任务结束."""
    deadline = time.time() + timeout
    answer = None
    while time.time() < deadline:
        answer = call(serial, 'status', task_id, [('wait', 'i', 10000)])
        task = answer.get('task') or {}
        if task.get('state') in ('done', 'failed', 'cancelled'):
            return answer
        if 'exception' in answer or not answer.get('ok'):
            return answer
    return answer


def start_host(serial):
    listing = shell(serial, 'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER %s' % HOST)
    activity = next(l.strip() for l in listing.splitlines() if l.strip().startswith(HOST + '/') and 'leakcanary' not in l)
    adb(serial, 'shell', 'am', 'start', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.LAUNCHER', '-f', '0x10200000', '-n', activity, check=True)


def grant_storage(serial):
    if sdk_of(serial) >= 30:
        adb(serial, 'shell', 'appops', 'set', HOST, 'MANAGE_EXTERNAL_STORAGE', 'allow')
    else:
        for p in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
            adb(serial, 'shell', 'pm', 'grant', HOST, 'android.permission.' + p)


def run_js(serial, work, phase, wait=180, **params):
    """Runs device/unattended_flow.js for [phase] in AutoJs6 (in front first); its result (dict) or None."""
    params['phase'] = phase
    source = 'var AJ6 = %s;\n' % json.dumps(params) + (HERE / 'device' / 'unattended_flow.js').read_text(encoding='utf-8')
    local = pathlib.Path(work) / ('p6-%s-%s.js' % (phase, serial.replace(':', '_')))  # one per device: runs may overlap
    local.write_text(source, encoding='utf-8')
    remote = '%s/p6-%s.js' % (DEVICE_DIR, phase)
    rel = '%s/result-%s.json' % (RESULT_DIR, phase)
    adb(serial, 'shell', 'mkdir', '-p', DEVICE_DIR, check=True)
    run_as(serial, 'rm', '-f', rel)
    adb(serial, 'push', str(local), remote, check=True)
    local.unlink()
    start_host(serial)
    time.sleep(2)
    adb(serial, 'shell', 'am', 'start', '-n', '%s/%s' % (HOST, RUN_ACTIVITY), '-e', 'path', remote, check=True)
    deadline = time.time() + wait
    result = None
    try:
        while time.time() < deadline and result is None:
            time.sleep(1)
            data = run_as(serial, 'cat', rel)
            if data.returncode == 0 and data.stdout:
                try:
                    result = json.loads(data.stdout.decode('utf-8'))
                except ValueError:
                    pass
    finally:
        adb(serial, 'shell', 'rm', '-f', remote)
    if result is None:
        report(False, 'js-' + phase, 'no result within %d s' % wait)
        return None
    for c in result['checks']:
        report(c['ok'], c['name'], c['detail'])
    return result


def p3c(serial, work, *args, check=True, exempt=None):
    """Runs tools/companion/p3c_device_check.py; its PASS / FAIL lines count here, but a FAIL line whose differences are
    all accepted by [exempt] (a function of the "differs" lines). zh-CN: 运行 p3c 脚本; 差异全被 [exempt] 接受的 FAIL 行不计."""
    r = subprocess.run([sys.executable, '-I', '-u', str(HERE / 'p3c_device_check.py'), '-s', serial, '--work', str(work), *args],
                       capture_output=True, text=True, encoding='utf-8', errors='replace')
    lines = r.stdout.splitlines()
    for i, line in enumerate(lines):
        if line.startswith(('PASS', 'FAIL', 'INFO', '  differs:')):
            print('  [p3c %s] %s' % (args[0], line.strip()))
            if line.startswith('FAIL'):
                differs = []
                for following in lines[i + 1:]:
                    if not following.startswith('  differs:'):
                        break
                    differs.append(following.strip()[len('differs: '):])
                note = exempt(differs) if exempt and differs else None
                if note:
                    print('  [p3c %s] INFO accepted: %s' % (args[0], note))
                else:
                    failures.append('p3c-' + args[0])
    if r.returncode != 0 and check and not any(l.startswith('FAIL') for l in r.stdout.splitlines()):
        report(False, 'p3c-' + args[0], (r.stderr.strip().splitlines() or ['exit %d' % r.returncode])[-1][:200])
    return r.returncode == 0


# ---- packs ----

def pack_manifest(path):
    with zipfile.ZipFile(path) as z:
        return json.loads(z.read('pack.json'))


def slim_pack(full, out):
    """The slim pack of T16: pack.json without the packages (the plugin list stays), the settings archive and the files."""
    with zipfile.ZipFile(full) as z:
        manifest = json.loads(z.read('pack.json'))
        if manifest.get('host'):
            manifest['host']['apk'] = None
        for plugin in manifest.get('plugins', []):
            plugin['apk'] = None
        with zipfile.ZipFile(out, 'w') as o:
            o.writestr(zipfile.ZipInfo('pack.json', (2026, 1, 1, 0, 0, 0)), json.dumps(manifest, ensure_ascii=False, indent=2).encode('utf-8'),
                       compress_type=zipfile.ZIP_DEFLATED)
            for info in z.infolist():
                name = info.filename
                if name == 'settings/archive.zip' or name.startswith('files/'):
                    entry = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
                    o.writestr(entry, z.read(name), compress_type=zipfile.ZIP_STORED if name == 'settings/archive.zip' else zipfile.ZIP_DEFLATED)
    return manifest


def embedded_apks(full, directory):
    """The plugin packages embedded in [full], extracted to [directory]: (package name, path, versionCode)."""
    out = []
    with zipfile.ZipFile(full) as z:
        manifest = json.loads(z.read('pack.json'))
        for plugin in manifest.get('plugins', []):
            if plugin.get('apk'):
                path = pathlib.Path(directory) / (plugin['packageName'] + '.apk')
                path.write_bytes(z.read(plugin['apk']['file']))
                out.append((plugin['packageName'], path, plugin['versionCode']))
    return out


def password(work):
    return (pathlib.Path(work) / 'password.txt').read_text(encoding='utf-8').strip()


# Appendix G (T17), as far as adb goes; P8.2 settles the table. zh-CN: 附录 G 的预授命令 (尽力而为), P8.2 定稿.
GRANTS = {
    'post_notifications': lambda sdk: [['pm', 'grant', HOST, 'android.permission.POST_NOTIFICATIONS']] if sdk >= 33 else [],
    'all_files_access': lambda sdk: [['appops', 'set', HOST, 'MANAGE_EXTERNAL_STORAGE', 'allow']] if sdk >= 30 else
    [['pm', 'grant', HOST, 'android.permission.READ_EXTERNAL_STORAGE'], ['pm', 'grant', HOST, 'android.permission.WRITE_EXTERNAL_STORAGE']],
    'ignore_battery_optimizations': lambda sdk: [['dumpsys', 'deviceidle', 'whitelist', '+' + HOST]],
    'display_over_other_apps': lambda sdk: [['appops', 'set', HOST, 'SYSTEM_ALERT_WINDOW', 'allow']],
    'usage_stats': lambda sdk: [['appops', 'set', HOST, 'GET_USAGE_STATS', 'allow']],
    'write_system_settings': lambda sdk: [['appops', 'set', HOST, 'WRITE_SETTINGS', 'allow']],
    'write_secure_settings': lambda sdk: [['pm', 'grant', HOST, 'android.permission.WRITE_SECURE_SETTINGS']],
    'project_media': lambda sdk: [['appops', 'set', HOST, 'PROJECT_MEDIA', 'allow']],
}


def grant_profile(serial, manifest):
    sdk = sdk_of(serial)
    ids = list((manifest.get('permissions') or {}).get('entries', []))
    if manifest.get('files') and 'all_files_access' not in ids:
        ids.append('all_files_access')
    done, skipped = [], []
    for pid in ids:
        commands = GRANTS.get(pid, lambda s: None)(sdk)
        if commands is None:
            skipped.append(pid)
            continue
        ok = all(adb(serial, 'shell', *c).returncode == 0 for c in commands)
        (done if ok else skipped).append(pid)
    info_line('grants', 'adb %s; left %s' % (done, skipped))


# ---- commands ----

def cmd_source(args):
    serial, work = args.serial, pathlib.Path(args.work)
    if not is_emulator(serial):
        sys.exit('source seeds and exports on an emulator only')
    if not p3c(serial, work, 'host', '--apk', args.host_apk):
        return
    for apk in args.plugin_apk.split(','):
        r = adb(serial, 'install', '-r', apk)
        report(r.returncode == 0, 'plugin-install', '%s: %s' % (pathlib.Path(apk).name, last_line(r)))
    p3c(serial, work, 'seed')
    names = [PREFIX + n if n.count('.') < 3 else n for n in args.plugins.split(',')]
    if args.disable:
        disabled = [PREFIX + n if n.count('.') < 3 else n for n in args.disable.split(',')]
        run_js(serial, work, 'enable', packages=disabled, enabled=False)
    embed = ','.join(n[len(PREFIX):] for n in names)
    p3c(serial, work, 'export', '--embed', embed, '--plugins', 'mcp.server,three.macaw.speech')
    states = run_js(serial, work, 'states', packages=names)
    if states:
        (work / 'source.json').write_text(json.dumps({'enabled': states['data']['enabled']}), encoding='utf-8')
        info_line('source-switches', ', '.join('%s=%s' % (k[len(PREFIX):], v) for k, v in states['data']['enabled'].items()))
    pack = work / FULL_PACK
    if pack.exists():
        manifest = pack_manifest(pack)
        info_line('source-pack', '%d bytes, %d plugins, settings %s categories (sealed %s, password slot %s), %d permissions, %d files' % (
            pack.stat().st_size, len(manifest['plugins']), manifest['settings']['categories'], manifest['settings']['sealed'],
            manifest['settings']['passwordSlot'], len((manifest.get('permissions') or {}).get('entries', [])),
            len((manifest.get('files') or {}).get('entries', []))))


def accessibility_services(serial):
    return shell(serial, 'settings get secure enabled_accessibility_services').strip()


def cmd_platform(args):
    serial, work = args.serial, pathlib.Path(args.work)
    sdk = sdk_of(serial)
    info_line('device', '%s, API %d' % (shell(serial, 'getprop ro.product.model').strip(), sdk))
    # (b) A host that never ran, or was stopped, is started by the call. zh-CN: 未运行或已停止的宿主被调用拉起.
    a11y = accessibility_services(serial)
    if args.fresh_apk:
        if not is_emulator(serial):
            sys.exit('--fresh-apk uninstalls the host: emulators only')
        adb(serial, 'uninstall', HOST)
        r = adb(serial, 'install', args.fresh_apk)
        report(r.returncode == 0, 'fresh-install', last_line(r))
    else:
        adb(serial, 'shell', 'am', 'force-stop', HOST)
    state = package_state(serial)
    report(state is not None and state[0], 'b-stopped-before', 'stopped=%s notLaunched=%s' % state if state else 'not installed')
    pid_before = shell(serial, 'pidof %s' % HOST).strip()
    started = time.time()
    answer = call(serial, 'info')
    millis = int((time.time() - started) * 1000)
    first = ''
    if 'exception' in answer:
        # A first start of a fresh install can outlast the time the system gives a provider to be published (a busy
        # emulator); a client calls again. zh-CN: 全新安装的首次启动可能超过系统等待 provider 发布的时限 (繁忙的模拟器); 客户端再调用一次.
        first = ', first call failed after %d ms (%s), again' % (millis, answer['exception'][:120])
        answer = call(serial, 'info')
    state = package_state(serial)
    pid = shell(serial, 'pidof %s' % HOST).strip()
    report(answer.get('ok') is True and answer.get('contract') == 1, 'b-info-answers',
           'contract %s, host %s, %d ms%s' % (answer.get('contract'), (answer.get('host') or {}).get('versionCode'), millis, first))
    report(state is not None and not state[0] and bool(pid) and not pid_before, 'b-started', 'stopped=%s, process %s' % (state[0] if state else None, 'running' if pid else 'none'))
    if args.a11y_restore and a11y and a11y != 'null' and accessibility_services(serial) != a11y:
        adb(serial, 'shell', 'settings', 'put', 'secure', 'enabled_accessibility_services', a11y)
        adb(serial, 'shell', 'settings', 'put', 'secure', 'accessibility_enabled', '1')
        info_line('a11y-restored', 'the force-stop cleared the accessibility services; put back')
    # (a) The caller uid. zh-CN: 调用方 uid.
    report((answer.get('caller') or {}).get('uid') == 2000, 'a-shell-uid', str((answer.get('caller') or {}).get('uid')))
    su = adb(serial, 'shell', 'su', '0', 'id', '-u')
    if su.returncode == 0 and su.stdout.decode().strip() == '0':
        out = adb(serial, 'shell', 'su', '0', 'content', 'call', '--uri', URI, '--method', 'info').stdout.decode('utf-8', 'replace')
        m = re.search(r'"caller":\{"uid":(\d+)\}', out)
        report(m is not None and m.group(1) == '0', 'a-root-uid', m.group(1) if m else out.strip()[:120])
    elif is_emulator(serial) and adb(serial, 'root').returncode == 0:
        # adbd as root (emulator images without Play): the shell itself becomes uid 0. zh-CN: adbd 以 root 运行.
        adb(serial, 'wait-for-device', timeout=60)
        time.sleep(2)
        if shell(serial, 'id -u').strip() == '0':
            uid = (call(serial, 'info').get('caller') or {}).get('uid')
            report(uid == 0, 'a-root-uid', '%s (adb root)' % uid)
        else:
            info_line('a-root-uid', 'adbd cannot run as root here')
        adb(serial, 'unroot')
        adb(serial, 'wait-for-device', timeout=60)
        time.sleep(2)
    else:
        info_line('a-root-uid', 'no su on this device')
    if is_emulator(serial):
        grant_storage(serial)  # the scripts of run_js are read from shared storage. zh-CN: run_js 的脚本放在共享存储.
    run_js(serial, work, 'reject')
    # (c) The ways into the inbox. zh-CN: 写入 inbox 的途径.
    answer = call(serial, 'info')
    info_line('c-inbox', 'ready %s, content write %s' % (answer.get('inboxReady'), has_content_write(serial)))
    routes = (['write'] if has_content_write(serial) else []) + ['push']
    reached = []
    with tempfile.TemporaryDirectory(dir=work) as tmp:
        pw = pathlib.Path(tmp) / 'pw.txt'
        pw.write_text(random_secrets.token_urlsafe(12) + '\n', encoding='utf-8')
        for route in routes:
            pack_name, pw_name = 'p6-probe-%s.aj6pack' % route, 'p6-probe-%s.txt' % route
            r1 = upload(serial, SAMPLES / 'valid-minimal.aj6pack', pack_name, answer, route)
            r2 = upload(serial, pw, pw_name, answer, route)
            if not (r1[1] and r2[1]):
                # adb push may be shut out of Android/data (Android 11: the shell is not in ext_data_rw); then
                # content write must be the way in. zh-CN: adb push 可能进不了 Android/data (Android 11), 此时必须有 content write.
                refused = str(r1[2] or r2[2])[:160]
                if route == 'push' and 'write' in routes and reached:
                    info_line('c-push-written', 'refused (%s); content write is the way in here' % refused)
                else:
                    report(False, 'c-%s-written' % route, 'refused: %s' % refused)
                continue
            reached.append(route)
            report(True, 'c-%s-written' % route)
            a = call(serial, 'apply', pack_name, [('passwordFile', 's', pw_name)])
            report(a.get('code') == 'STARTED' and a.get('passwordFileDeleted') is True, 'c-%s-apply' % route, '%s, password file deleted %s' % (a.get('code'), a.get('passwordFileDeleted')))
            if a.get('code') == 'STARTED':
                s = wait_task(serial, a['taskId'])
                task = s.get('task') or {}
                report(task.get('state') == 'done' and task.get('code') == 'OK', 'c-%s-read' % route, '%s %s' % (task.get('state'), task.get('code')))
            left = [n for n in inbox_names(serial, answer) if n in (pack_name, pw_name)]
            report(not left, 'c-%s-deleted' % route, 'left %s' % left if left else 'pack and password file gone')


def cmd_deploy(args):
    serial, work = args.serial, pathlib.Path(args.work)
    full = work / FULL_PACK
    manifest = pack_manifest(full)
    plugins = [p['packageName'] for p in manifest['plugins']]
    if args.fresh:
        if not is_emulator(serial):
            sys.exit('--fresh uninstalls: emulators only')
        for name in [HOST] + plugins:
            adb(serial, 'uninstall', name)
    started = time.time()
    r = adb(serial, 'install', '-r', args.host_apk)
    report(r.returncode == 0, 'host-install', 'versionCode %s' % version_code(serial, HOST) if r.returncode == 0 else last_line(r))
    with tempfile.TemporaryDirectory(dir=work) as tmp:
        for name, path, code in embedded_apks(full, tmp):
            installed = version_code(serial, name)
            if installed is not None and installed >= code:
                info_line('plugin-present', '%s %s' % (name[len(PREFIX):], installed))
                continue
            r = adb(serial, 'install', '-r', str(path))
            report(r.returncode == 0, 'plugin-install', '%s %s' % (name[len(PREFIX):], last_line(r)))
        grant_profile(serial, manifest)
        state = package_state(serial)
        answer = info_call(serial)
        report(answer.get('ok') is True, 'info', 'stopped before %s, inbox ready %s' % (state[0] if state else None, answer.get('inboxReady')))
        slim = pathlib.Path(tmp) / SLIM_NAME
        slim_pack(full, slim)
        route, ok, detail = upload(serial, slim, SLIM_NAME, answer)
        report(ok, 'slim-pack-written', '%s, %d bytes (full %d)' % (route, slim.stat().st_size, full.stat().st_size) if ok else str(detail))
        extras = []
        if args.password or args.wrong_password:
            pw = pathlib.Path(tmp) / 'pw.txt'
            pw.write_text((password(work) if args.password else random_secrets.token_urlsafe(18)) + '\n', encoding='utf-8')
            route, ok, detail = upload(serial, pw, PASSWORD_NAME, answer)
            report(ok, 'password-file-written', route)
            extras.append(('passwordFile', 's', PASSWORD_NAME))
        if args.categories:
            extras.append(('categories', 's', args.categories))
        requested = None
        if args.plugins is not None:
            # Q38 B: the host must say it takes the extra (T44) before a client asks for it.
            report('plugins' in (answer.get('features') or []), 'info-features', 'features %s' % answer.get('features'))
            requested = [PREFIX + n if n.count('.') < 3 else n for n in args.plugins.split(',') if n]
            extras.append(('plugins', 's', ','.join(requested)))
        if args.files:
            extras.append(('filePolicy', 's', args.files))
    before = run_js(serial, work, 'states', packages=plugins) if args.wrong_password else None
    a = call(serial, 'apply', SLIM_NAME, extras)
    report(a.get('code') == 'STARTED', 'apply', '%s%s' % (a.get('code'), ', password file deleted %s' % a.get('passwordFileDeleted') if extras else ''))
    if a.get('code') != 'STARTED':
        return
    s = wait_task(serial, a['taskId'])
    task = s.get('task') or {}
    (work / ('result-%s.json' % serial.replace(':', '_'))).write_text(json.dumps(s), encoding='utf-8')
    info_line('task', '%s %s in %d s (deploy %d s), phases %s' % (task.get('state'), task.get('code'), (task.get('updatedAt', 0) - task.get('createdAt', 0)) // 1000,
                                                                  time.time() - started, {k: v['phase'] for k, v in (task.get('progress') or {}).items()}))
    left = [n for n in inbox_names(serial, answer) if n in (SLIM_NAME, PASSWORD_NAME)]
    report(not left, 'inbox-emptied', 'left %s' % left if left else 'slim pack and password file deleted')
    if args.wrong_password:
        report(task.get('state') == 'failed' and task.get('code') == 'PASSWORD_WRONG', 'wrong-password', '%s %s' % (task.get('state'), task.get('code')))
        after = run_js(serial, work, 'states', packages=plugins)
        if before and after:
            report(before['data']['lastOperation'] == after['data']['lastOperation'], 'wrong-password-changes-nothing', 'last operation unchanged')
        return
    report(task.get('state') == 'done' and task.get('code') == 'OK', 'task-done', '%s %s' % (task.get('state'), task.get('code')))
    result = task.get('result') or {}
    source = json.loads((work / 'source.json').read_text(encoding='utf-8'))['enabled'] if (work / 'source.json').exists() else {}
    for p in result.get('plugins', []):
        name = p['packageName']
        expect = source.get(name)
        ok = p['outcome'] == 'SKIPPED' and (expect is None or p['enabled'] == expect)
        report(ok, 'plugin-%s' % name[len(PREFIX):], '%s/%s %s, enabled %s (source %s)' % (p['action'], p['reason'], p['outcome'], p['enabled'], expect))
    perms = result.get('permissions') or {}
    info_line('permissions', '%s, missing %s, unsupported %s, accessibility %s' % (perms.get('state'), perms.get('missing'), perms.get('unsupported'), perms.get('accessibility')))
    st = result.get('settings') or {}
    imported = st.get('imported') or {}
    # 'unused' when the key of this device opens the sealed parts (the pack was made here). zh-CN: 本机导出的包由设备密钥打开, 为 unused.
    expect_password = ('used', 'unused') if args.password else ('none',)
    report(st.get('state') == 'DONE' and st.get('password') in expect_password, 'settings-imported',
           '%d categories, %d plugins, password %s, locked %s / %s, written %s, changed %s, skips %s, deployments %s, plugin documents %s' % (
               len(st.get('categories') or []), len(st.get('plugins') or []), st.get('password'), st.get('locked'), st.get('lockedPlugins'),
               imported.get('written'), imported.get('changed'), imported.get('skips'), imported.get('deployments'),
               [(x['packageName'][len(PREFIX):], x['written'], x['failed']) for x in imported.get('plugins') or []]))
    digests = json.loads((work / 'digests-source.json').read_text(encoding='utf-8'))['digests']
    sealed = 'credentials' in digests['sealed']
    if args.categories:
        requested = args.categories.split(',')
        known = set(digests['categories']) | set(digests['sealed'])
        report(set(st.get('categories') or []) == {c for c in requested if c in known} and st.get('ignoredCategories') == [c for c in requested if c not in known],
               'categories-as-requested', 'imported %s, ignored %s' % (st.get('categories'), st.get('ignoredCategories')))
    if args.categories:
        pass
    elif args.password:
        report(not sealed or 'credentials' in (st.get('categories') or []), 'sealed-imported', 'the password file brings the sealed parts in')
    else:
        report(not sealed or 'credentials' in (st.get('locked') or []) + (st.get('leftOut') or []), 'sealed-left-out',
               'without a password the sealed parts are not imported: locked %s, left out %s (D9)' % (st.get('locked'), st.get('leftOut')))
    if requested is not None:
        got = st.get('plugins') or []
        selectable = set(got) | set(st.get('leftOutPlugins') or [])
        written = [x['packageName'] for x in imported.get('plugins') or []]
        shown = lambda names: [n[len(PREFIX):] if n.startswith(PREFIX) else n for n in names]
        report(set(got) == set(requested) & selectable and set(st.get('ignoredPlugins') or []) == set(requested) - set(got) and set(written) <= set(got),
               'plugin-settings-as-requested', 'requested %d, imported %s, ignored %s, left out %d, plugin documents %d' % (
                   len(requested), shown(got), shown(st.get('ignoredPlugins') or []),
                   len(st.get('leftOutPlugins') or []), len(written)))
    info_line('left-out', 'categories %s, plugins %s' % (st.get('leftOut'), [n[len(PREFIX):] for n in st.get('leftOutPlugins') or []]))
    report(st.get('undoAvailable') is True, 'undo-available')
    files = result.get('files') or []
    outcomes = {}
    for f in files:
        outcomes[f['outcome']] = outcomes.get(f['outcome'], 0) + 1
    report(files and all(f['outcome'] in ('WRITTEN', 'OVERWRITTEN', 'UNCHANGED', 'SKIPPED') for f in files), 'files', json.dumps(outcomes))
    report(result.get('welcomeMarked') is True, 'welcome-marked')
    info_line('clean', '%s (retryable %s)' % (result.get('clean'), result.get('retryable')))


def app_language_default(serial, differs):
    """Android 13 and later: after an import that applies the app language, AutoJs6 stores the language key with its
    default `auto` although the source (Android 12 or earlier) never stored it; the same setting, not a difference.
    zh-CN: Android 13 起, 应用语言的导入生效后宿主会写入默认值 auto, 源设备 (Android 12 及更早) 从未写入该键; 设置相同, 不算差异."""
    key = 'appearance/default:key_$_app_language (only after)'
    if differs != [key]:
        return None
    stored = run_as(serial, 'sh', '-c', 'grep -h app_language shared_prefs/*.xml').stdout.decode('utf-8', 'replace').splitlines()
    value = [line for line in stored if 'name="key_$_app_language"' in line]
    return 'the only difference is the app language key stored with its default (auto)' if value and '>key_$_app_language_auto<' in value[0] else None


def cmd_verify(args):
    serial, work = args.serial, pathlib.Path(args.work)
    # The settings of the source, as far as the apply imported them: the categories and plugins it chose (the default
    # ticks leave out "developer", "other" and, without a password file, the sealed parts; T34).
    # zh-CN: 只比较本次应用导入的分类与插件 (默认勾选不含 developer, other, 没有口令文件时也不含加密部分; T34).
    result = json.loads((work / ('result-%s.json' % serial.replace(':', '_'))).read_text(encoding='utf-8'))
    settings = result['task']['result']['settings']
    source = json.loads((work / 'digests-source.json').read_text(encoding='utf-8'))
    digests = source['digests']
    left = sorted(set(digests['categories']) - set(settings['categories']))
    info_line('compared', '%d categories and %d plugins the apply imported; left out %s, plugins %s' % (
        len(settings['categories']), len(settings['plugins']), left, [n[len(PREFIX):] for n in settings['leftOutPlugins'] + settings['lockedPlugins']]))
    digests['categories'] = {k: v for k, v in digests['categories'].items() if k in settings['categories']}
    digests['sealed'] = {k: v for k, v in digests['sealed'].items() if k in settings['categories']}
    digests['plugins'] = {k: v for k, v in digests['plugins'].items() if k in settings['plugins']}
    with tempfile.TemporaryDirectory(dir=work) as tmp:
        sub = pathlib.Path(tmp)
        (sub / 'digests-source.json').write_text(json.dumps({'digests': digests, 'categories': settings['categories'], 'plugins': settings['plugins']}), encoding='utf-8')
        (sub / 'password.txt').write_text(password(work), encoding='utf-8')
        # p3c runs its script without bringing AutoJs6 to the front first; a host left in the background after the apply
        # is frozen on Android 14 and later. zh-CN: p3c 运行脚本前不会把 AutoJs6 切到前台; 应用之后留在后台的宿主在 Android 14 起会被冻结.
        start_host(serial)
        time.sleep(2)
        p3c(serial, sub, 'compare', exempt=lambda differs: app_language_default(serial, differs))
    source = json.loads((work / 'source.json').read_text(encoding='utf-8'))['enabled']
    states = run_js(serial, work, 'states', packages=list(source))
    if not states:
        return
    for name, expect in source.items():
        got = states['data']['enabled'].get(name)
        report(got == expect, 'switch-%s' % name[len(PREFIX):], 'enabled %s (source %s)' % (got, expect))
    report(states['data']['welcomeDone'] is True, 'welcome-done')
    op = states['data']['lastOperation']
    report(op is not None and op['operation'] == 'IMPORT', 'undo-offered', '%s, %s categories' % (op['operation'], op['categories']) if op else 'none')


def cmd_undo(args):
    serial, work = args.serial, pathlib.Path(args.work)
    start_host(serial)  # the script of the settings tool runs in AutoJs6: in front first (see cmd_verify)
    time.sleep(2)
    r = subprocess.run([sys.executable, '-I', '-u', str(TOOLS / 'settings' / 'device_plugin_transfer_check.py'), '-s', serial, 'undo'],
                       capture_output=True, text=True, encoding='utf-8', errors='replace')
    lines = [l for l in r.stdout.splitlines() if l.startswith(('PASS', 'FAIL', 'INFO', 'undo:'))]
    for l in lines:
        print('  [settings undo] ' + l)
    report(r.returncode == 0, 'undo-ran')
    states = run_js(serial, work, 'states', packages=[])
    if states:
        report(states['data']['lastOperation'] is None, 'undo-done', 'no operation left to undo')


def cmd_negative(args):
    serial, work = args.serial, pathlib.Path(args.work)
    answer = info_call(serial)

    def expect(name, got, code, field=None, value=None):
        ok = got.get('code') == code and (field is None or got.get(field) == value)
        report(ok, name, '%s%s' % (got.get('code') or got.get('exception'), ' (%s)' % got.get('detail') if got.get('detail') else ''))

    expect('apply-no-arg', call(serial, 'apply'), 'BAD_ARGUMENT')
    expect('apply-bad-name', call(serial, 'apply', '..%2Fx'), 'BAD_ARGUMENT')
    expect('apply-unknown-extra', call(serial, 'apply', 'x.aj6pack', [('section', 's', 'files')]), 'BAD_ARGUMENT')
    expect('apply-bad-policy', call(serial, 'apply', 'x.aj6pack', [('filePolicy', 's', 'replace')]), 'BAD_ARGUMENT')
    expect('apply-int-extra', call(serial, 'apply', 'x.aj6pack', [('sections', 'i', '1')]), 'BAD_ARGUMENT')
    expect('apply-bad-plugins', call(serial, 'apply', 'x.aj6pack', [('plugins', 's', 'pinyin4j')]), 'BAD_ARGUMENT')
    expect('apply-plugins-without-settings', call(serial, 'apply', 'x.aj6pack', [('sections', 's', 'files'), ('plugins', 's', '')]), 'BAD_ARGUMENT')
    expect('apply-missing-pack', call(serial, 'apply', 'p6-absent.aj6pack'), 'NOT_FOUND')
    expect('apply-missing-password-file', call(serial, 'apply', 'p6-absent.aj6pack', [('passwordFile', 's', 'p6-absent.txt')]), 'PASSWORD_FILE_MISSING')
    expect('unknown-method', call(serial, 'delete'), 'UNKNOWN_METHOD')
    expect('status-unknown-task', call(serial, 'status', '00000000-0000-0000-0000-000000000000'), 'NO_TASK')
    expect('status-bad-id', call(serial, 'status', 'Bad_Id'), 'BAD_ARGUMENT')
    expect('status-bad-wait', call(serial, 'status', None, [('wait', 's', 'soon')]), 'BAD_ARGUMENT')
    expect('cancel-no-id', call(serial, 'cancel'), 'BAD_ARGUMENT')
    with tempfile.TemporaryDirectory(dir=work) as tmp:
        empty = pathlib.Path(tmp) / 'empty.txt'
        empty.write_text('\n', encoding='utf-8')
        upload(serial, SAMPLES / 'valid-minimal.aj6pack', 'p6-neg.aj6pack', answer)
        upload(serial, empty, 'p6-empty.txt', answer)
        got = call(serial, 'apply', 'p6-neg.aj6pack', [('passwordFile', 's', 'p6-empty.txt')])
        expect('apply-empty-password', got, 'PASSWORD_EMPTY', 'passwordFileDeleted', True)
        upload(serial, SAMPLES / 'bad-manifest-not-first.aj6pack', 'p6-bad1.aj6pack', answer)
        expect('apply-invalid-pack', call(serial, 'apply', 'p6-bad1.aj6pack'), 'INVALID_PACK')
        upload(serial, SAMPLES / 'bad-file-hash.aj6pack', 'p6-bad2.aj6pack', answer)
        got = call(serial, 'apply', 'p6-bad2.aj6pack')
        if got.get('code') == 'STARTED':
            task = (wait_task(serial, got['taskId']).get('task') or {})
            report(task.get('state') == 'failed' and task.get('code') == 'INVALID_PACK', 'task-invalid-pack', '%s %s (%s)' % (task.get('state'), task.get('code'), task.get('detail')))
        else:
            report(False, 'task-invalid-pack', str(got.get('code')))
        # BUSY, cancel and INTERRUPTED need a task that runs a while: the slim pack with the password, on a device
        # the pack was not made on, opens the sealed parts with the password (a key derivation of seconds) and waits for
        # the plugins (20 - 80 s on the emulators). zh-CN: BUSY, 取消与中断需要运行一段时间的任务: 在非导出设备上带口令应用瘦身包,
        # 要用口令派生密钥 (数秒) 并等待插件 (模拟器上 20 - 80 s).
        full = work / FULL_PACK
        if full.exists():
            slim = pathlib.Path(tmp) / SLIM_NAME
            slim_pack(full, slim)
            pw = pathlib.Path(tmp) / 'pw.txt'

            def start(pack_name):
                pw.write_text(password(work) + chr(10), encoding='utf-8')
                upload(serial, slim, pack_name, answer)
                upload(serial, pw, 'p6-pw.txt', answer)
                return call(serial, 'apply', pack_name, [('passwordFile', 's', 'p6-pw.txt')])

            upload(serial, SAMPLES / 'valid-minimal.aj6pack', 'p6-busy-2.aj6pack', answer)
            first = start('p6-busy-1.aj6pack')
            second = call(serial, 'apply', 'p6-busy-2.aj6pack')
            report(first.get('code') == 'STARTED' and second.get('code') == 'BUSY' and second.get('taskId') == first.get('taskId'), 'busy',
                   '%s then %s' % (first.get('code'), second.get('code')))
            info = call(serial, 'info')
            report((info.get('task') or {}).get('id') == first.get('taskId'), 'info-shows-task', 'phase %s' % (info.get('task') or {}).get('phase'))
            c = call(serial, 'cancel', first.get('taskId'))
            task = (wait_task(serial, first['taskId']).get('task') or {}) if first.get('taskId') else {}
            report(c.get('code') == 'OK' and c.get('cancelRequested') is True and task.get('state') == 'cancelled' and task.get('code') == 'CANCELLED', 'cancel',
                   'requested %s, ended %s %s in %s' % (c.get('cancelRequested'), task.get('state'), task.get('code'), task.get('detail') or task.get('phase')))
            got = call(serial, 'cancel', first.get('taskId'))
            report(got.get('code') == 'OK' and got.get('cancelRequested') is False, 'cancel-finished', 'state %s' % got.get('state'))
            # INTERRUPTED: the process ends while a task runs. zh-CN: 任务运行中进程结束.
            started = start('p6-kill.aj6pack')
            if started.get('code') == 'STARTED':
                time.sleep(1)
                adb(serial, 'shell', 'am', 'force-stop', HOST)
                task = call(serial, 'status', started['taskId']).get('task') or {}
                report(task.get('state') == 'failed' and task.get('code') == 'INTERRUPTED', 'interrupted', '%s %s (phase %s)' % (task.get('state'), task.get('code'), task.get('detail')))
            else:
                report(False, 'interrupted', str(started.get('code')))
    leftovers = [n for n in inbox_names(serial, call(serial, 'info')) if n.startswith('p6-')]
    info_line('inbox-left', '%s (packs never applied stay until the prune of info, an hour later)' % leftovers)


def cmd_secrets(args):
    serial, work = args.serial, pathlib.Path(args.work)
    secret = password(work)
    log = adb(serial, 'logcat', '-d', '-b', 'all').stdout
    report(secret.encode('utf-8') not in log, 'logcat-has-no-password', '%d bytes of logcat searched' % len(log))
    kept = [p for p in work.glob('result-*.json')]
    report(all(secret not in p.read_text(encoding='utf-8') for p in kept), 'answers-have-no-password', '%d answers' % len(kept))
    names = run_as(serial, 'ls', TASK_DIR).stdout.decode('utf-8', 'replace').split()
    records = b''.join(run_as(serial, 'cat', '%s/%s' % (TASK_DIR, n)).stdout for n in names)
    report(names and secret.encode('utf-8') not in records, 'task-records-have-no-password', '%d records' % len(names))
    leftovers = run_as(serial, 'ls', PRIVATE_INBOX).stdout.decode('utf-8', 'replace').split()
    report(not any(n.endswith('.txt') for n in leftovers), 'no-password-file-left', 'private inbox: %d files' % len(leftovers))


def cmd_cleanup(args):
    serial = args.serial
    adb(serial, 'shell', 'rm', '-rf', DEVICE_DIR)
    run_as(serial, 'rm', '-rf', RESULT_DIR, PRIVATE_INBOX)
    answer = call(serial, 'info')
    if answer.get('inbox'):
        adb(serial, 'shell', 'rm', '-rf', answer['inbox'])
    report(True, 'cleanup')


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('-s', '--serial', required=True)
    p.add_argument('--work', required=True)
    sub = p.add_subparsers(dest='command', required=True)
    s = sub.add_parser('source')
    s.add_argument('--host-apk', required=True)
    s.add_argument('--plugin-apk', required=True)
    s.add_argument('--plugins', default='pinyin4j,mcp.server,three.macaw.speech')
    s.add_argument('--disable')
    s = sub.add_parser('platform')
    s.add_argument('--fresh-apk')
    s.add_argument('--a11y-restore', action='store_true')
    s = sub.add_parser('deploy')
    s.add_argument('--host-apk', required=True)
    s.add_argument('--fresh', action='store_true')
    g = s.add_mutually_exclusive_group()
    g.add_argument('--password', action='store_true')
    g.add_argument('--wrong-password', action='store_true')
    s.add_argument('--categories')
    s.add_argument('--plugins')
    s.add_argument('--files', choices=['skip', 'overwrite'])
    for name in ('verify', 'undo', 'negative', 'secrets', 'cleanup'):
        sub.add_parser(name)
    args = p.parse_args()
    pathlib.Path(args.work).mkdir(parents=True, exist_ok=True)
    {'source': cmd_source, 'platform': cmd_platform, 'deploy': cmd_deploy, 'verify': cmd_verify, 'undo': cmd_undo,
     'negative': cmd_negative, 'secrets': cmd_secrets, 'cleanup': cmd_cleanup}[args.command](args)
    print('%s: %s (%d failed)' % (args.command, 'FAIL' if failures else 'PASS', len(failures)))
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
