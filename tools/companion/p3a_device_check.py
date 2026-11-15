"""Device check for companion P3.4 / P3.5: the permission wizard with an external preselection, and the batch installer
with a local package source (official signer required, T6, D4, R3).

Usage: py -3.12 -I -u tools/companion/p3a_device_check.py -s SERIAL --work DIR COMMAND [options]

  host --apk APK          installs the debug host (keeps data) and prints its versionCode, lastUpdateTime and whether the
                          installed APK is APK, allows all files access on an emulator (scripts are read from shared
                          storage), then brings the host to the front
  wizard [--ids A,B,...] [--grant P,...]
                          grants the given runtime permissions with pm grant (test AVD only), opens the permission wizard
                          from Plugin Center with the ids as the preselection and a test label, then checks every row of a
                          UI dump: preselected requestable rows ticked, preselected granted rows ticked and disabled, other
                          granted rows without a check box, other rows unticked (also the members of a saved custom profile
                          that is made the last profile first), the spinner showing the label, and the last profile and the
                          custom profiles of the wizard unchanged; the saved profile is removed again afterwards
  resign --apk APK --out OUT
                          signs a copy of APK with a throwaway key made in WORK (deleted afterwards) and prints the signer
  local --apk APK --name NAME [--expect installed|refused] [--wait SECONDS]
                          copies APK into the private files of the host and installs it through
                          PluginInstallWizardInstaller.install with a local source (the provider copies the file into the
                          cache), watching the foreground activity meanwhile. refused: the result is FAILED with
                          UnofficialSigner, no installer screen (nor the "install unknown apps" page) was on top at
                          any time, the logcat has no start of either and the package is not installed. installed: waits until the system installer has
                          been confirmed on the device (by a person), then the result is INSTALLED and the package has the
                          version of APK; --wait 0 only starts the run and reports the installer screen on top
  result --name NAME --apk APK
                          waits (up to 60 s) for the result of an earlier "local --wait 0", which is written once the
                          result screen of the system installer is closed, and checks it as "installed"
  cleanup                 removes the device directory and the private test files of the host

Each check prints PASS / FAIL with its key numbers; the exit code is 1 when one failed. The host must be a debuggable
build (run-as). Permission grants and appops changes are made only on emulators (-s emulator-*).
zh-CN: companion P3.4 / P3.5 设备检查: 带外部预选的权限向导, 以及本地来源的批量安装器 (要求官方签名, T6, D4, R3). 系统安装确认由人在设备上点按,
本工具不代点; pm grant 与 appops 只用于模拟器.
"""
import argparse
import hashlib
import importlib.util
import json
import os
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

HERE = pathlib.Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location('p1', HERE.parent / 'feedback-680' / 'p1_device_check.py')
p1 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p1)
p1.DEVICE_DIR = '/sdcard/Download/aj6-companion-p3a'
p1.TMP = '/data/local/tmp/aj6-companion-p3a.tmp'

HOST = p1.HOST
FILES_DIR = 'files/companion-p3a'
LABEL = 'P3.4 preselection'
DEFAULT_IDS = 'post_notifications,usage_stats,display_over_other_apps,write_system_settings,xiaomi_background_popup,no_such_entry'
DEFAULT_GRANTS = 'android.permission.POST_NOTIFICATIONS,android.permission.WRITE_SECURE_SETTINGS'
ID_PREFIX = HOST + ':id/'
# Members of a saved custom profile that the check makes the last profile; none of them is preselected, so they must
# tick nothing, and the profile must stay as it is.
# zh-CN: 检查时设为上次配置的已保存自定义配置的成员; 都不在预选之内, 因此不应勾选任何条目, 且该配置保持不变.
SAVED_MEMBERS = 'notification_access,ignore_battery_optimizations'

WIZARD_JS = p1.OPEN_JS + """
var P = org.autojs.autojs.ui.wizard.permission;
var store = P.PermissionWizardDialog.INSTANCE.getStore();
function probe() {
    var customs = store.getCustomProfiles(ctx);
    var ids = [];
    for (var i = 0; i < customs.size(); i++) ids.push(String(customs.get(i).getId()) + ':' + String(customs.get(i).getMemberIds()));
    return { last: String(store.getLastProfileId(ctx)), customs: ids };
}
var previousLast = store.getLastProfileId(ctx);
var members = new java.util.LinkedHashSet();
'%SAVED%'.split(',').forEach(function (id) { members.add(id); });
var W = org.autojs.autojs.ui.wizard;
var saved = W.WizardProfile.Companion.custom('p3a saved', members, W.WizardProfile.Companion.newCustomId());
store.addCustomProfile(ctx, saved);
store.setLastProfileId(ctx, saved.getId());
var out = { before: probe(), titles: {}, visible: [], grantedIds: [], showDone: store.isShowDone(ctx),
    granted: String(ctx.getString(org.autojs.autojs6.R.string.text_granted)),
    notGranted: String(ctx.getString(org.autojs.autojs6.R.string.text_not_granted)) };
var entries = P.PermissionWizardEntry.values();
for (var i = 0; i < entries.length; i++) {
    var id = String(entries[i].getId());
    out.titles[id] = String(ctx.getString(entries[i].getTitleRes()));
    if (P.PermissionWizardStates.INSTANCE.isVisible(ctx, entries[i])) {
        out.visible.push(id);
        if (P.PermissionWizardStates.INSTANCE.isGranted(ctx, entries[i])) out.grantedIds.push(id);
    }
}
var ids = new java.util.ArrayList();
'%IDS%'.split(',').forEach(function (id) { ids.add(id); });
act.runOnUiThread(new java.lang.Runnable({ run: function () {
    P.PermissionWizardDialog.INSTANCE.show(act, false, ids, '%LABEL%',
        new Packages.kotlin.jvm.functions.Function1({ invoke: function (granted) { return Packages.kotlin.Unit.INSTANCE; } }));
} }));
sleep(3000);
out.after = probe();
store.deleteCustomProfile(ctx, saved.getId());
store.setLastProfileId(ctx, previousLast);
out.restored = probe();
files.write(new java.io.File(ctx.getFilesDir(), '%RESULT%').getPath(), JSON.stringify(out));
"""

LOCAL_JS = p1.OPEN_JS + """
var Wz = org.autojs.autojs.core.plugin.center.wizard;
var dir = new java.io.File(ctx.getFilesDir(), 'companion-p3a');
var src = new java.io.File(dir, '%NAME%.apk');
var resultFile = new java.io.File(dir, 'result-%NAME%.json');
resultFile.delete();
var calls = { provided: 0, progress: 0 };
var provide = new Packages.kotlin.jvm.functions.Function2({ invoke: function (request, cont) {
    calls.provided++;
    var size = java.lang.Long.valueOf(String(src.length()));
    request.getOnProgress().invoke(java.lang.Long.valueOf('0'), size);
    java.nio.file.Files.copy(src.toPath(), request.getTarget().toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    request.getOnProgress().invoke(size, size);
    calls.progress += 2;
    calls.target = String(request.getTarget().getPath());
    return request.getTarget();
} });
var source = new Wz.PluginInstallSource.Local('%SHA%', provide);
var target = new Wz.PluginInstallTarget('%PKG%', '%TITLE%', source, java.lang.Long.valueOf('%SIZE%'), java.lang.Long.valueOf('%VC%'),
    new java.util.HashSet(), true, true, false);
var done = false;
function write(value) {
    var out = { calls: calls, results: [] };
    if (value != null && String(value.getClass().getName()) == 'kotlin.Result$Failure') {
        out.error = String(value.exception);
    } else {
        for (var i = 0; i < value.size(); i++) {
            var r = value.get(i);
            out.results.push({ pkg: String(r.getTarget().getPackageName()), state: String(r.getState().name()),
                detail: r.getDetail() == null ? null : String(r.getDetail()),
                problem: r.getProblem() == null ? null : String(r.getProblem().getClass().getSimpleName()) });
        }
    }
    out.leftover = new java.io.File(ctx.getCacheDir(), 'plugin_install_local').exists()
        ? String(java.util.Arrays.toString(new java.io.File(ctx.getCacheDir(), 'plugin_install_local').list())) : null;
    files.write(resultFile.getPath(), JSON.stringify(out));
}
var cont = new Packages.kotlin.coroutines.Continuation({
    getContext: function () { return Packages.kotlin.coroutines.EmptyCoroutineContext.INSTANCE; },
    resumeWith: function (result) { try { write(result); } finally { done = true; } },
});
var r = Wz.PluginInstallWizardInstaller.INSTANCE.install(act, java.util.Collections.singletonList(target), true, false, cont);
if (r != Packages.kotlin.coroutines.intrinsics.IntrinsicsKt.getCOROUTINE_SUSPENDED()) { write(r); done = true; }
var started = Date.now();
while (!done && Date.now() - started < %WAIT_MS%) sleep(200);
"""

failures = []


def report(ok, name, detail):
    p1.report(ok, name, detail)
    if not ok:
        failures.append(name)
    return ok


def sha256_file(path):
    return hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()


def is_emulator(serial):
    return serial.startswith('emulator-')


def package_version(serial, package):
    m = re.search(r'versionCode=(\d+)', p1.shell(serial, 'dumpsys package %s' % package))
    return int(m.group(1)) if m else None


def sdk_dir():
    for key in ('ANDROID_HOME', 'ANDROID_SDK_ROOT'):
        if os.environ.get(key):
            return pathlib.Path(os.environ[key])
    props = (HERE.parent.parent / 'local.properties').read_text(encoding='utf-8')
    # local.properties escapes ':' and '\' (sdk.dir=E\:\\.android\\sdk). zh-CN: local.properties 转义了 ':' 与 '\'.
    value = re.search(r'^sdk\.dir=(.*)$', props, re.M).group(1).strip()
    return pathlib.Path(value.replace(r'\:', ':').replace('\\\\', '\\'))


def build_tool(name):
    return sorted(sdk_dir().glob('build-tools/*/' + name))[-1]


def apk_facts(apk):
    """Package name, versionCode and label with aapt2 of the SDK. zh-CN: 用 SDK 的 aapt2 读包名, versionCode 与名称."""
    aapt2 = build_tool('aapt2.exe')
    dump = subprocess.run([str(aapt2), 'dump', 'badging', str(apk)], capture_output=True, text=True, encoding='utf-8', errors='replace').stdout
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)'", dump)
    label = re.search(r"application-label:'([^']*)'", dump)
    return m.group(1), int(m.group(2)), (label.group(1) if label else m.group(1))


def apksigner():
    return build_tool('apksigner.bat')


def signer_digest(apk):
    out = subprocess.run([str(apksigner()), 'verify', '--print-certs', str(apk)], capture_output=True, text=True).stdout
    m = re.search(r'certificate SHA-256 digest: ([0-9a-f]{64})', out)
    return m.group(1) if m else None


def run_as_cat(serial, rel):
    data = p1.run_as_read(serial, rel)
    return None if data is None else data.decode('utf-8', 'replace')


def wait_for_file(serial, rel, timeout, on_poll=None):
    end = time.time() + timeout
    while time.time() < end:
        if on_poll:
            on_poll()
        text = run_as_cat(serial, rel)
        try:
            json.loads(text or '')
            return text
        except ValueError:
            pass
        time.sleep(0.3)
    return None


# ---- host ----

def cmd_host(args):
    serial = args.serial
    installed = p1.adb(serial, 'install', '-r', '-t', str(args.apk), timeout=600)
    ok = b'Success' in installed.stdout
    report(ok, 'host-install', (installed.stdout or installed.stderr).decode('utf-8', 'replace').strip().splitlines()[-1:])
    path = p1.shell(serial, 'pm path %s' % HOST).strip().splitlines()[0].split(':', 1)[1]
    remote = hashlib.sha256(p1.adb(serial, 'exec-out', 'cat', path, check=True).stdout).hexdigest()
    dump = p1.shell(serial, 'dumpsys package %s' % HOST)
    update = re.search(r'lastUpdateTime=(\S+ \S+)', dump)
    if is_emulator(serial):
        # The host runs scripts from shared storage only with all files access (other device tools do the same).
        # zh-CN: 宿主只有在所有文件访问权限下才运行共享存储中的脚本 (其他设备工具同样处理).
        p1.adb(serial, 'shell', 'appops', 'set', '--uid', HOST, 'MANAGE_EXTERNAL_STORAGE', 'allow')
    report(remote == sha256_file(args.apk), 'host-build', 'versionCode=%s lastUpdateTime=%s same-apk=%s' % (
        package_version(serial, HOST), update.group(1) if update else '?', remote == sha256_file(args.apk)))
    p1.start_host(serial)


# ---- P3.4 ----

def ui_dump(serial, work):
    for _ in range(5):
        p1.adb(serial, 'shell', 'uiautomator', 'dump', '/sdcard/aj6-companion-p3a-ui.xml')
        data = p1.adb(serial, 'exec-out', 'cat', '/sdcard/aj6-companion-p3a-ui.xml').stdout
        if data.startswith(b'<?xml'):
            p1.adb(serial, 'shell', 'rm', '-f', '/sdcard/aj6-companion-p3a-ui.xml')
            return ET.fromstring(data.decode('utf-8'))
        time.sleep(1)
    sys.exit('uiautomator dump failed')


def wizard_rows(root):
    """Rows are the direct children of the wizard list. zh-CN: 行即向导列表的直接子节点."""
    rows = {}
    listing = next((n for n in root.iter('node') if n.get('resource-id') == ID_PREFIX + 'wizard_list'), None)
    for row in (list(listing) if listing is not None else []):
        facts = {'title': None, 'subtitle': None, 'checkbox': None}
        for child in row.iter('node'):
            rid = child.get('resource-id')
            if rid == ID_PREFIX + 'permission_wizard_item_title':
                facts['title'] = child.get('text')
            elif rid == ID_PREFIX + 'permission_wizard_item_subtitle':
                facts['subtitle'] = child.get('text')
            elif rid == ID_PREFIX + 'permission_wizard_item_checkbox':
                facts['checkbox'] = {'checked': child.get('checked') == 'true', 'enabled': child.get('enabled') == 'true'}
        if facts['title'] is not None:
            rows[facts['title']] = facts
    spinner = next((n for n in root.iter('node') if n.get('resource-id') == ID_PREFIX + 'wizard_profile_spinner'), None)
    spinner_text = None
    if spinner is not None:
        spinner_text = next((c.get('text') for c in spinner.iter('node') if c.get('text')), None)
    return rows, spinner_text


def cmd_wizard(args):
    serial = args.serial
    work = pathlib.Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    if args.grant:
        if not is_emulator(serial):
            sys.exit('--grant is only for emulators')
        for permission in args.grant.split(','):
            p1.adb(serial, 'shell', 'pm', 'grant', HOST, permission)
    ids = [i for i in args.ids.split(',') if i]
    result_rel = 'files/companion-p3a-wizard.json'
    p1.adb(serial, 'shell', 'run-as', HOST, 'rm', '-f', result_rel)
    p1.start_host(serial)
    source = WIZARD_JS.replace('%SAVED%', SAVED_MEMBERS).replace('%IDS%', ','.join(ids)).replace('%LABEL%', LABEL).replace('%RESULT%', 'companion-p3a-wizard.json')
    p1.run_js(serial, work, 'p3a-wizard.js', source)
    text = wait_for_file(serial, result_rel, 40)
    if not text:
        sys.exit('the wizard script wrote no result')
    facts = json.loads(text)
    root = ui_dump(serial, work)
    rows, spinner = wizard_rows(root)
    by_title = {title: i for i, title in facts['titles'].items()}
    checked = []
    for title, row in rows.items():
        entry = by_title.get(title)
        if entry is None:
            report(False, 'wizard-row', 'unknown row %r' % title)
            continue
        member = entry in ids
        granted = row['subtitle'] == facts['granted']
        requestable = not granted and row['subtitle'] == facts['notGranted']
        box = row['checkbox']
        if granted:
            expected = {'checked': True, 'enabled': False} if member else None
            kind = 'granted, preselected' if member else 'granted'
        elif requestable:
            expected = {'checked': member, 'enabled': True}
            kind = 'requestable, preselected' if member else 'requestable'
        else:
            expected = {'checked': False, 'enabled': False}
            kind = 'unavailable, preselected' if member else 'unavailable'
        ok = box == expected
        checked.append(entry)
        report(ok, 'wizard-row %s' % entry, '%s: check box %s' % (kind, 'none' if box is None else
                                                                    ('ticked' if box['checked'] else 'unticked') + (', enabled' if box['enabled'] else ', disabled')))
    # Granted rows are hidden while "show granted" is off. zh-CN: "显示已授予" 关闭时已授予的行隐藏.
    expected_rows = [i for i in facts['visible'] if facts['showDone'] or i not in facts['grantedIds']]
    missing = [i for i in expected_rows if i not in checked]
    report(not missing and len(checked) == len(expected_rows), 'wizard-rows', 'rows=%d expected=%d granted=%s missing=%s' % (
        len(checked), len(expected_rows), ','.join(facts['grantedIds']) or '-', missing or '-'))
    report(spinner == LABEL, 'wizard-spinner', repr(spinner))
    saved_last = facts['before']['last'].startswith('custom-') and any(c.startswith(facts['before']['last']) for c in facts['before']['customs'])
    report(saved_last and facts['before'] == facts['after'], 'wizard-store', 'last profile = saved custom profile (%s): %s, %d custom profile(s), unchanged=%s' % (
        SAVED_MEMBERS, saved_last, len(facts['before']['customs']), facts['before'] == facts['after']))
    print('restored the store: last profile %s, %d custom profile(s)' % (facts['restored']['last'], len(facts['restored']['customs'])))
    p1.shot(serial, work, 'p3a-wizard')
    p1.stop_host(serial)


# ---- P3.5 ----

def cmd_resign(args):
    work = pathlib.Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    keystore = work / 'throwaway.jks'
    keystore.unlink(missing_ok=True)
    password = hashlib.sha256(str(time.time()).encode()).hexdigest()[:20]
    subprocess.run(['keytool', '-genkeypair', '-keystore', str(keystore), '-storepass', password, '-keypass', password,
                    '-alias', 'throwaway', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '2',
                    '-dname', 'CN=companion-p3a-throwaway'], check=True, capture_output=True)
    try:
        subprocess.run([str(apksigner()), 'sign', '--ks', str(keystore), '--ks-pass', 'pass:' + password,
                        '--out', str(args.out), str(args.apk)], check=True, capture_output=True)
    finally:
        keystore.unlink(missing_ok=True)
    pathlib.Path(str(args.out) + '.idsig').unlink(missing_ok=True)
    original, resigned = signer_digest(args.apk), signer_digest(args.out)
    package, version, _ = apk_facts(args.out)
    report(resigned is not None and resigned != original, 'resign', '%s %d signer %s... (original %s...)' % (
        package, version, (resigned or '?')[:12], (original or '?')[:12]))


def installer_activity(activity):
    """An installer screen, or the "install unknown apps" page of the settings. zh-CN: 安装器界面或设置中的 "安装未知应用" 页."""
    lower = activity.lower()
    return 'packageinstaller' in lower or 'externalsources' in lower or 'installer' in lower.split('/')[0]


def cmd_local(args):
    serial = args.serial
    work = pathlib.Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    package, version, title = apk_facts(args.apk)
    data = pathlib.Path(args.apk).read_bytes()
    before = package_version(serial, package)
    if args.expect == 'installed' and is_emulator(serial):
        # The system installer path asks for "install unknown apps" once; on a test AVD it is allowed up front.
        # zh-CN: 系统安装器路径会先要求 "安装未知应用"; 在测试 AVD 上预先允许.
        p1.adb(serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')
    p1.adb(serial, 'shell', 'run-as', HOST, 'mkdir', '-p', FILES_DIR)
    p1.run_as_write(serial, '%s/%s.apk' % (FILES_DIR, args.name), data, work)
    p1.start_host(serial)
    p1.adb(serial, 'logcat', '-c')
    # The script stays alive until the installer resumes it; a person may take a while to confirm.
    # zh-CN: 脚本存活到安装器恢复它为止; 人工确认可能需要一些时间.
    wait_ms = (600 if args.expect == 'installed' else max(args.wait, 30)) * 1000
    source = (LOCAL_JS.replace('%NAME%', args.name).replace('%SHA%', hashlib.sha256(data).hexdigest()).replace('%PKG%', package)
              .replace('%TITLE%', title).replace('%SIZE%', str(len(data))).replace('%VC%', str(version)).replace('%WAIT_MS%', str(wait_ms)))
    p1.run_js(serial, work, 'p3a-local-%s.js' % args.name, source)
    tops = []

    def poll():
        top = p1.top_activity(serial)
        if not tops or tops[-1] != top:
            tops.append(top)

    result_rel = '%s/result-%s.json' % (FILES_DIR, args.name)
    if args.expect == 'installed' and args.wait == 0:
        end = time.time() + 30
        while time.time() < end and not any(installer_activity(t) for t in tops):
            poll()
            time.sleep(0.3)
        report(any(installer_activity(t) for t in tops), 'local-started', 'foreground: %s' % ' -> '.join(tops))
        print('waiting for the confirmation on the device; then run: result --name %s --apk APK' % args.name)
        return
    text = wait_for_file(serial, result_rel, args.wait or 60, poll)
    poll()
    check_result(serial, args.name, text, args.expect, package, version, before, tops, work)


def check_result(serial, name, text, expect, package, version, before, tops, work):
    if not text:
        report(False, 'local-%s' % name, 'no result')
        return
    out = json.loads(text)
    result = (out.get('results') or [{}])[0]
    starts = [l for l in p1.adb(serial, 'logcat', '-d', '-s', 'ActivityTaskManager:I').stdout.decode('utf-8', 'replace').splitlines()
              if 'START' in l and ('install' in l.lower() or 'unknown_app' in l.lower())]
    after = package_version(serial, package)
    report(out['calls']['provided'] == 1 and out.get('leftover') in (None, '[]'), 'local-%s-provider' % name,
           'provided=%d, local cache left: %s' % (out['calls']['provided'], out.get('leftover')))
    if expect == 'refused':
        report(result.get('state') == 'FAILED' and result.get('problem') == 'UnofficialSigner', 'local-%s-result' % name,
               '%s %s: %s' % (result.get('state'), result.get('problem'), result.get('detail')))
        report(not any(installer_activity(t) for t in tops) and not starts, 'local-%s-no-installer' % name,
               'foreground: %s; installer starts in logcat: %d' % (' -> '.join(tops) or '-', len(starts)))
        report(after == before, 'local-%s-not-installed' % name, 'versionCode before=%s after=%s' % (before, after))
    else:
        report(result.get('state') == 'INSTALLED', 'local-%s-result' % name, '%s %s' % (result.get('state'), result.get('detail') or ''))
        report(after == version, 'local-%s-installed' % name, 'versionCode before=%s after=%s (package %d)' % (before, after, version))
    p1.shot(serial, work, 'p3a-local-%s' % name)


def cmd_result(args):
    package, version, _ = apk_facts(args.apk)
    # The run ends once the result screen of the system installer is closed. zh-CN: 系统安装器的结果页关闭后运行才结束.
    text = wait_for_file(args.serial, '%s/result-%s.json' % (FILES_DIR, args.name), 60)
    check_result(args.serial, args.name, text, 'installed', package, version, None, [], pathlib.Path(args.work))


def cmd_cleanup(args):
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', FILES_DIR, 'files/companion-p3a-wizard.json')
    p1.adb(args.serial, 'shell', 'rm', '-rf', p1.DEVICE_DIR, p1.TMP)
    print('cleanup done')


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', required=True)
    sub = parser.add_subparsers(dest='command', required=True)
    host = sub.add_parser('host')
    host.add_argument('--apk', required=True)
    wizard = sub.add_parser('wizard')
    wizard.add_argument('--ids', default=DEFAULT_IDS)
    wizard.add_argument('--grant', default=DEFAULT_GRANTS)
    resign = sub.add_parser('resign')
    resign.add_argument('--apk', required=True)
    resign.add_argument('--out', required=True)
    local = sub.add_parser('local')
    local.add_argument('--apk', required=True)
    local.add_argument('--name', required=True)
    local.add_argument('--expect', choices=['installed', 'refused'], default='refused')
    local.add_argument('--wait', type=int, default=60)
    result = sub.add_parser('result')
    result.add_argument('--name', required=True)
    result.add_argument('--apk', required=True)
    sub.add_parser('cleanup')
    args = parser.parse_args()
    {'host': cmd_host, 'wizard': cmd_wizard, 'resign': cmd_resign, 'local': cmd_local, 'result': cmd_result,
     'cleanup': cmd_cleanup}[args.command](args)
    sys.exit(1 if failures else 0)


if __name__ == '__main__':
    main()
