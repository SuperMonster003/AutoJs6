"""feedback-680 P5 device checks: the missing-plugin guide (P5.1), the "Upgrading from 6.7 to 6.8" entries of the
Plugin center and the install wizard (P5.3), and the legacy SDK label (Q14).

Usage:
  py -3.12 -I tools/feedback-680/p5_missing_plugin_guide_check.py SERIAL [--backup DIR] [--install ROOT]
      [--guided] [--restore DIR]

Steps, in order:
  --backup DIR    pull the installed host APK and the OpenCV plugin APK into DIR and record their md5.
  --install ROOT  install the host APK for the device ABI from the build root ROOT (e.g. an isolated clone) and
                  uninstall the OpenCV plugin, which the checks need to be missing.
  --guided        the checks below. Steps marked [maintainer] wait up to 10 minutes for a tap by the maintainer;
                  nothing is tapped here (uiautomator dumps are only read, the HOME key is the only key sent).
                    fg          an uncaught images.findColor without OpenCV shows one guide dialog naming OpenCV
                    wizard      [maintainer] "Install": the install wizard opens with OpenCV selected
                    multi       new process; 3 caught images.findColor and 1 caught mail.connect in one run show
                                one dialog naming OpenCV and 3-Stamp Mail
                    suppress    [maintainer] "Not Again Until Restart"; the same script once more shows no dialog
                    background  new process, the host in the background: an uncaught images.findColor posts the
                                guide notification and shows no dialog
                    consolelink right after background (P5.4, Q26 B): the log page shows the guide line naming
                                OpenCV and ending with the "Install" link; [maintainer] tapping the link opens the
                                install wizard with OpenCV selected
                    docs        [maintainer] the Plugin center menu item and the wizard option open the
                                documentation page (DocumentationActivity) twice
                    legacy      while the Plugin center is shown: the most "[ Legacy SDK Plugin ]" labels seen (info)
  --restore DIR   remove the test files, install the backed up APKs again and check their md5.

Needs a debuggable host (run-as). Builds are not made here. Prints PASS / FAIL and key values only.
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = 'org.autojs.autojs6'
OPENCV = 'io.github.supermonster003.autojs6.plugin.opencv'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
FILES = f'/data/user/0/{PKG}/files'
PREFIX = 'f680-p5-'
DUMP = '/data/local/tmp/f680-p5-ui.xml'
TITLES = ('Plugin Required', '需要安装插件')
LEGACY = ('[ Legacy SDK Plugin ]', '[ 旧 SDK 插件 ]')
NOTIFICATION_CHANNEL = 'missing_plugin_guide'
LOG_ACTIVITY = f'{PKG}/org.autojs.autojs.ui.log.LogActivity'
CONSOLE_LINES = ('The script needs plugins that are not available: ', '脚本需要的插件不可用: ')
CONSOLE_LABELS = ('Install', '去安装')
WAIT_MAINTAINER = 600

# An 8x8 PNG made with Android APIs and decoded by images.fromBytes, which needs no OpenCV.
BITMAP = (
    '(function () {'
    ' var b = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888);'
    ' var o = new java.io.ByteArrayOutputStream();'
    ' b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);'
    ' return images.fromBytes(o.toByteArray());'
    ' })()'
)
SCRIPTS = {
    'fg.js': f"images.findColor({BITMAP}, '#ff0000');\n",
    'multi.js': (
        "let out = [];\n"
        "function attempt(label, fn) {\n"
        "    try { fn(); out.push(label + ':ok'); }\n"
        "    catch (e) { let s = String(e); out.push(label + ':' + (/plugin|插件/i.test(s) ? 'missing' : 'other ' + s.slice(0, 80))); }\n"
        "}\n"
        f"for (let i = 0; i < 3; i++) attempt('opencv', () => images.findColor({BITMAP}, '#ff0000'));\n"
        "attempt('mail', () => mail.connect({ address: 'f680@mail.invalid', imap: { host: 'imap.mail.invalid', port: 993 }, smtp: { host: 'smtp.mail.invalid', port: 465 }, password: 'f680-p5' }));\n"
        f"files.write('{FILES}/{PREFIX}multi.txt', out.join(','));\n"
        "sleep(5000);\n"
    ),
    'background.js': f"sleep(4000);\nimages.findColor({BITMAP}, '#ff0000');\n",
}


def adb(serial, *args, check=True, timeout=300, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


def md5(path):
    return hashlib.md5(Path(path).read_bytes()).hexdigest()


def apk_paths(serial, package):
    return [line.split(':', 1)[1].strip() for line in shell(serial, f'pm path {package}').splitlines()
            if line.startswith('package:')]


def version_code(serial, package):
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {package}'))
    return match.group(1) if match else '?'


def last_update(serial, package):
    match = re.search(r'lastUpdateTime=([^\n]+)', shell(serial, f'dumpsys package {package}'))
    return match.group(1).strip() if match else '?'


def backup(serial, target):
    target = Path(target)
    if (target / 'backup.json').exists():
        print(f'backup: SKIP, {target} already holds a backup')
        return 0
    target.mkdir(parents=True, exist_ok=True)
    meta = {}
    for package in (PKG, OPENCV):
        entries = {}
        for remote in apk_paths(serial, package):
            local = target / f'{package}-{Path(remote).name}'
            adb(serial, 'pull', remote, str(local))
            entries[local.name] = md5(local)
        if entries:
            meta[package] = {'versionCode': version_code(serial, package), 'md5': entries}
    (target / 'backup.json').write_text(json.dumps(meta, indent=2))
    print('backup: PASS ' + '; '.join(f"{p.rsplit('.', 1)[-1]} {m['versionCode']} md5 "
                                      + ', '.join(v[:8] for v in m['md5'].values()) for p, m in meta.items()))
    return 0 if PKG in meta else 1


def install(serial, root):
    app_dir = Path(root) / 'app/build/outputs/apk/app/debug'
    abi = shell(serial, 'getprop ro.product.cpu.abi').strip()
    apks = sorted(app_dir.glob(f'autojs6-v*-{abi}.apk')) or sorted(app_dir.glob('autojs6-v*-universal.apk'))
    if not apks:
        raise SystemExit(f'No host APK in {app_dir}')
    out = adb(serial, 'install', '-r', '-t', '-d', str(apks[-1]), check=False)
    failures = 'Success' not in out
    print(f"install host ({apks[-1].name}, md5 {md5(apks[-1])[:8]}): {'PASS' if not failures else 'FAIL ' + out.strip()[-200:]}"
          f", versionCode {version_code(serial, PKG)}, lastUpdateTime {last_update(serial, PKG)}")
    if apk_paths(serial, OPENCV):
        out = adb(serial, 'uninstall', OPENCV, check=False)
        failures += 'Success' not in out
        print(f"uninstall OpenCV plugin: {'PASS' if 'Success' in out else 'FAIL ' + out.strip()[-200:]}")
    else:
        print('uninstall OpenCV plugin: SKIP, not installed')
    return failures


def restore(serial, source):
    source = Path(source)
    for name in SCRIPTS:
        shell(serial, f'run-as {PKG} rm -f files/{PREFIX}{name}')
    shell(serial, f'run-as {PKG} rm -f files/{PREFIX}multi.txt')
    shell(serial, f'rm -f {DUMP}')
    meta = json.loads((source / 'backup.json').read_text())
    failures = 0
    for package in (OPENCV, PKG):
        if package not in meta:
            continue
        apks = [str(source / name) for name in meta[package]['md5']]
        out = adb(serial, 'install-multiple' if len(apks) > 1 else 'install', '-r', '-d', '-t', *apks, check=False)
        pulled = {}
        for remote in apk_paths(serial, package):
            probe = source / f'restored-{package}-{Path(remote).name}'
            adb(serial, 'pull', remote, str(probe))
            pulled[f'{package}-{Path(remote).name}'] = md5(probe)
            probe.unlink()
        ok = 'Success' in out and pulled == meta[package]['md5']
        failures += not ok
        print(f"restore {package.rsplit('.', 1)[-1]}: {'PASS' if ok else 'FAIL'} versionCode "
              f"{version_code(serial, package)}, md5 " + ', '.join(v[:8] for v in pulled.values()))
    return failures


def focus(serial):
    match = re.search(r'mCurrentFocus=Window\{[^ ]+ [^ ]+ ([^}]+)\}', shell(serial, 'dumpsys window | grep mCurrentFocus'))
    return match.group(1) if match else ''


def ui(serial):
    shell(serial, f'uiautomator dump {DUMP} >/dev/null 2>&1')
    text = shell(serial, f'cat {DUMP}; rm -f {DUMP}')
    start = text.find('<?xml')
    try:
        return ET.fromstring(text[start:]) if start >= 0 else None
    except ET.ParseError:
        return None


def nodes(root):
    return [] if root is None else list(root.iter('node'))


def texts(root):
    return [n.get('text') or '' for n in nodes(root)]


def dialog_state(serial):
    values = texts(ui(serial))
    count = sum(1 for t in values if t in TITLES)
    body = '\n'.join(values)
    return count, body


def wait_for(predicate, timeout, interval=1.0):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def bring_host_to_front(serial):
    # Debug builds have a second launcher (LeakCanary), so resolve-activity answers with the system chooser.
    out = shell(serial, 'cmd package query-activities --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines()
             if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    shell(serial, f'am start -W -n {lines[-1]}' if lines else f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(2.5)


def fresh_host(serial):
    shell(serial, f'am force-stop {PKG}')
    time.sleep(1)
    bring_host_to_front(serial)


def push_scripts(serial):
    for name, source in SCRIPTS.items():
        adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{PREFIX}{name}"',
            stdin=source.encode(), check=False)


def run(serial, name):
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{PREFIX}{name}')


def multi_result(serial):
    out = adb(serial, 'shell', f'run-as {PKG} cat files/{PREFIX}multi.txt', check=False).strip()
    return out if out and 'No such file' not in out else None


def report(name, ok, detail):
    print(f"{name}: {'PASS' if ok else 'FAIL'} {detail}")
    return 0 if ok else 1


def step_fg(serial):
    fresh_host(serial)
    run(serial, 'fg.js')
    state = wait_for(lambda: (lambda s: s if s[0] else None)(dialog_state(serial)), 30)
    count, body = state or (0, '')
    time.sleep(2)
    later, _ = dialog_state(serial)
    return report('fg', count == 1 and later == 1 and 'OpenCV' in body,
                  f'dialogs={count} after_2s={later} names_opencv={"OpenCV" in body}')


def wizard_items(root):
    lists = [n for n in nodes(root) if (n.get('resource-id') or '').endswith('/wizard_list')]
    items = []
    for container in lists:
        for item in list(container):
            values = [n.get('text') or '' for n in item.iter('node')]
            checked = any(n.get('checked') == 'true' for n in item.iter('node'))
            enabled = all(n.get('enabled') != 'false' for n in item.iter('node') if n.get('checkable') == 'true')
            items.append((values, checked, enabled))
    return items


def wizard_opened_with_opencv(serial, name):
    found = wait_for(lambda: next((i for i in wizard_items(ui(serial)) if any('OpenCV' in t for t in i[0])), None),
                     WAIT_MAINTAINER, 2.0)
    if not found:
        return report(name, False, 'no wizard list naming OpenCV within the wait')
    time.sleep(1.5)
    items = wizard_items(ui(serial))
    opencv = next((i for i in items if any('OpenCV' in t for t in i[0])), found)
    selected = sum(1 for _, checked, enabled in items if checked and enabled)
    result = report(name, opencv[1], f'opencv_selected={opencv[1]} selected_visible={selected} '
                                     f'visible_items={len(items)} focus={focus(serial).rsplit(".", 1)[-1]}')
    print(f'{name}: waiting for the maintainer to close the wizard ...', flush=True)
    wait_for(lambda: not wizard_items(ui(serial)), WAIT_MAINTAINER, 2.0)
    return result


def step_wizard(serial):
    print('wizard: waiting for the maintainer to tap "Install" ...', flush=True)
    return wizard_opened_with_opencv(serial, 'wizard')


def step_multi(serial):
    fresh_host(serial)
    shell(serial, f'run-as {PKG} rm -f files/{PREFIX}multi.txt')
    run(serial, 'multi.js')
    result = wait_for(lambda: multi_result(serial), 60)
    state = wait_for(lambda: (lambda s: s if s[0] else None)(dialog_state(serial)), 15)
    count, body = state or (0, '')
    time.sleep(3)
    later, body_later = dialog_state(serial)
    names = 'OpenCV' in body_later and '3-Stamp Mail' in body_later
    expected = 'opencv:missing,opencv:missing,opencv:missing,mail:missing'
    return report('multi', result == expected and count == 1 and later == 1 and names,
                  f'results=[{result}] dialogs={count} after_script={later} names_opencv_and_mail={names}')


def step_suppress(serial):
    print('suppress: waiting for the maintainer to tap "Not Again Until Restart" ...', flush=True)
    gone = wait_for(lambda: dialog_state(serial)[0] == 0, WAIT_MAINTAINER, 2.0)
    if not gone:
        return report('suppress', False, 'the dialog stayed within the wait')
    shell(serial, f'run-as {PKG} rm -f files/{PREFIX}multi.txt')
    run(serial, 'multi.js')
    result = wait_for(lambda: multi_result(serial), 60)
    shown = wait_for(lambda: dialog_state(serial)[0] or None, 10)
    return report('suppress', result is not None and not shown, f'script_ran={result is not None} dialogs={shown or 0}')


def notification_posted(serial):
    out = shell(serial, 'dumpsys notification --noredact')
    return any(PKG in line and NOTIFICATION_CHANNEL in line for line in out.splitlines()) or \
        bool(re.search(rf'pkg={re.escape(PKG)}[^\n]*\n(?:[^\n]*\n){{0,12}}[^\n]*channel={NOTIFICATION_CHANNEL}', out))


def step_background(serial):
    fresh_host(serial)
    run(serial, 'background.js')
    time.sleep(1.5)
    shell(serial, 'input keyevent KEYCODE_HOME')
    posted = wait_for(lambda: notification_posted(serial), 30)
    count, _ = dialog_state(serial)
    return report('background', bool(posted) and count == 0,
                  f'notification={bool(posted)} dialogs={count} focus_package={focus(serial).split("/", 1)[0]}')


def console_guide_line(root):
    return next((t for t in texts(root) if any(line in t for line in CONSOLE_LINES) and 'OpenCV' in t
                 and any(t.rstrip().endswith(label) for label in CONSOLE_LABELS)), None)


def step_consolelink(serial):
    """Needs the background step right before it, in the same host process."""
    shell(serial, f'am start -W -n {LOG_ACTIVITY}')
    line = wait_for(lambda: console_guide_line(ui(serial)), 20, 1.5)
    if not line:
        return report('consolelink.line', False, f'no guide line naming OpenCV on the log page, '
                                                 f'focus={focus(serial).rsplit(".", 1)[-1]}')
    failures = report('consolelink.line', True, f'chars={len(line)} names_opencv=True '
                                                f'ends_with_label=True focus={focus(serial).rsplit(".", 1)[-1]}')
    print('consolelink: waiting for the maintainer to tap the "Install" link at the end of the guide line '
          'on the log page ...', flush=True)
    return failures + wizard_opened_with_opencv(serial, 'consolelink.wizard')


def step_docs(serial):
    """Both docs entries, in either order: an opening counts for the wizard when the wizard list was seen after the
    previous return from the docs, else for the Plugin center menu."""
    legacy = 0
    seen = {'plugin_center': False, 'wizard': False}
    # A docs page already open when the step starts is not counted. zh-CN: 步骤开始时已打开的文档页不计.
    state = {'wizard_seen': False, 'in_docs': focus(serial).endswith('DocumentationActivity')}

    def poll():
        nonlocal legacy
        current = focus(serial)
        if current.endswith('DocumentationActivity'):
            if not state['in_docs']:
                state['in_docs'] = True
                seen['wizard' if state['wizard_seen'] else 'plugin_center'] = True
        else:
            if state['in_docs']:
                state['in_docs'] = False
                state['wizard_seen'] = False
            if current.endswith('PluginCenterActivity'):
                root = ui(serial)
                legacy = max(legacy, sum(1 for t in texts(root) if any(label in t for label in LEGACY)))
                state['wizard_seen'] = state['wizard_seen'] or bool(wizard_items(root))
        return all(seen.values())

    print('docs: waiting for the maintainer to open "Upgrading from 6.7 to 6.8" from the Plugin center menu '
          'and from the install wizard options (either order) ...', flush=True)
    wait_for(poll, WAIT_MAINTAINER * 2, 1.0)
    failures = report('docs', all(seen.values()), f"plugin_center={seen['plugin_center']} wizard={seen['wizard']}")
    print(f'legacy: INFO labels_seen={legacy}')
    return failures


STEPS = {'fg': step_fg, 'wizard': step_wizard, 'multi': step_multi, 'suppress': step_suppress,
         'background': step_background, 'consolelink': step_consolelink, 'docs': step_docs}


def guided(serial, only=None):
    push_scripts(serial)
    failures = 0
    for name, step in STEPS.items():
        if only is None or name in only:
            failures += step(serial)
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--backup')
    parser.add_argument('--install')
    parser.add_argument('--guided', action='store_true')
    parser.add_argument('--only', help='comma separated steps of --guided, e.g. fg,background (no taps needed)')
    parser.add_argument('--restore')
    args = parser.parse_args()
    failures = 0
    if args.backup:
        failures += backup(args.serial, args.backup)
    if args.install:
        failures += install(args.serial, args.install)
    if args.guided:
        failures += guided(args.serial, set(args.only.split(',')) if args.only else None)
    if args.restore:
        failures += restore(args.serial, args.restore)
    print(f"overall: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
