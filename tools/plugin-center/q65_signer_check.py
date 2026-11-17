"""Device check for plugin-center Q65: the signing certificates of a package archive on Android 9 and 10, where
getPackageArchiveInfo(GET_SIGNING_CERTIFICATES) may give no signingInfo, and the checks that depend on them.

Usage: py -3.12 -I -u tools/plugin-center/q65_signer_check.py -s SERIAL --work DIR COMMAND [options]

  host --apk APK          installs the debug host (data kept, a lower build allowed), lets it read scripts from shared
                          storage and install packages (temporary AVD only), prints its versionCode and brings it to the front
  resign --apk APK --out OUT
                          a copy of APK signed with a throwaway key (tools/companion/p3a_device_check.py resign)
  probe NAME=APK [NAME=APK ...]
                          copies each APK into the private files of the host and reads it there twice: as the platform gives
                          it (getPackageArchiveInfo with GET_SIGNING_CERTIFICATES: is there a signingInfo, its certificates;
                          with GET_SIGNATURES: the signatures) and as the host does (PluginPackageVerifier.readArchive);
                          one line per APK with SHA-256 prefixes (also the signatures of the first read, which the code
                          before Q65 fell back to), plus the logcat line of the GET_SIGNATURES fallback (Q65)
  match --name NAME --files NAME=APK [...]
                          a package whose certificate the index declares (pc_device_check.py point NAME --apk APK): the
                          installation from the index passes the check and the system installer comes to the front; it is
                          closed with the back key, nothing is confirmed
  mismatch --name NAME --files NAME=APK [...] --installed APK
                          the other certificate check of Plugin Center: APK is installed with adb, the cached index points at
                          /ok/NAME (pc_device_check.py point NAME --apk <the other package>, its own signers declared), and
                          the installation from the index is refused as SignatureMismatch and leaves the package store; the
                          installed APK is uninstalled afterwards
  companion --apk APK --name NAME --expect handed|refused [--wait S]
                          a companion pack installs APK from a local source (PluginInstallSource.Local, the official
                          certificate required, companion T6) through the batch installer. handed: the check passes and the
                          system installer comes to the front (it is then closed with the back key, nothing is confirmed);
                          the result is not UnofficialSigner and the package is not installed. refused: UnofficialSigner,
                          no installer (tools/companion/p3a_device_check.py local --expect refused)
  cleanup                 removes the private test files and the device directories of the three tools

The certificate check of the index (UndeclaredSigner) is pc_device_check.py scenario f after point --fake-signer.
Each check prints PASS / FAIL with its key numbers. The host must be a debuggable build (run-as). Grants, appops and the
back key are used only on temporary AVDs (-s emulator-*); nothing is tapped or confirmed.
zh-CN: plugin-center Q65 设备检查: Android 9 与 10 上 getPackageArchiveInfo(GET_SIGNING_CERTIFICATES) 可能不给 signingInfo, 检查安装包的签名证书
读取 (平台原始结果与宿主 readArchive 的 GET_SIGNATURES 回退) 以及依赖它的检查: 证书相符的包通过检查并交给安装器, 与已安装插件证书不同 (SignatureMismatch),
伴生包本地来源要求官方证书. 索引声明的证书 (UndeclaredSigner) 用 pc_device_check.py 的场景 f. 授权, appops 与返回键只用于临时 AVD, 不代点也不确认任何按钮.
"""
import argparse
import hashlib
import importlib.util
import json
import pathlib
import re
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent


def _load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


pc = _load('pc_device_check', HERE / 'pc_device_check.py')
p3a = _load('p3a_device_check', HERE.parent / 'companion' / 'p3a_device_check.py')
p1 = pc.p1
HOST = p1.HOST
FILES_DIR = 'files/q65'
VERIFIER_TAG = 'PluginPackageVerifier'
failures = []


def top_activity(serial):
    """The resumed activity on top: topResumedActivity from Android 10 on, mResumedActivity on Android 9 and lower.
    zh-CN: 顶部处于 resumed 的活动: Android 10 起为 topResumedActivity, Android 9 及以下为 mResumedActivity."""
    m = re.search(r'(?:topResumedActivity=|mResumedActivity: )ActivityRecord\{\S+ \S+ (\S+)', p1.shell(serial, 'dumpsys activity activities'))
    return m.group(1) if m else '?'


# Both helper modules load their own copy of p1_device_check. zh-CN: 两个辅助模块各自加载了一份 p1_device_check.
pc.p1.top_activity = top_activity
p3a.p1.top_activity = top_activity


def report(ok, name, detail):
    p1.report(ok, name, detail)
    if not ok:
        failures.append(name)
    return ok


def is_emulator(serial):
    return serial.startswith('emulator-')


def sdk_int(serial):
    return int(p1.shell(serial, 'getprop ro.build.version.sdk').strip() or 0)


def fallback_lines(serial):
    out = p1.adb(serial, 'logcat', '-d', '-s', '%s:I' % VERIFIER_TAG).stdout.decode('utf-8', 'replace')
    return [l.split(': ', 1)[-1].strip() for l in out.splitlines() if 'GET_SIGNATURES' in l]


# ---- host ----

def cmd_host(args):
    serial = args.serial
    installed = p1.adb(serial, 'install', '-r', '-t', '-d', str(args.apk), timeout=600)
    report(b'Success' in installed.stdout, 'host-install', (installed.stdout or installed.stderr).decode('utf-8', 'replace').strip().splitlines()[-1:])
    path = p1.shell(serial, 'pm path %s' % HOST).strip().splitlines()[0].split(':', 1)[1]
    same = hashlib.sha256(p1.adb(serial, 'exec-out', 'cat', path, check=True).stdout).hexdigest() == pc.sha256_file(args.apk)
    sdk = sdk_int(serial)
    if is_emulator(serial):
        # Scripts are read from shared storage; packages are installed without the "install unknown apps" page first.
        # zh-CN: 脚本从共享存储读取; 安装前不再弹 "安装未知应用" 页.
        if sdk >= 30:
            p1.adb(serial, 'shell', 'appops', 'set', '--uid', HOST, 'MANAGE_EXTERNAL_STORAGE', 'allow')
        else:
            for permission in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
                p1.adb(serial, 'shell', 'pm', 'grant', HOST, 'android.permission.' + permission)
        p1.adb(serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')
        if sdk >= 33:
            # Otherwise the notification permission dialog of the first start covers the installer and the host.
            # zh-CN: 否则首次启动时的通知权限对话框会盖住安装器与宿主.
            p1.adb(serial, 'shell', 'pm', 'grant', HOST, 'android.permission.POST_NOTIFICATIONS')
    report(same, 'host-build', 'API %d, versionCode=%s, same APK: %s' % (sdk, p3a.package_version(serial, HOST), same))
    p1.start_host(serial)


def cmd_resign(args):
    p3a.cmd_resign(args)
    failures.extend(p3a.failures)


# ---- probe ----

PROBE_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var pm = ctx.getPackageManager();
var dir = new java.io.File(ctx.getFilesDir(), 'q65');
var sdk = android.os.Build.VERSION.SDK_INT;
function hex(bytes) {
    var d = java.security.MessageDigest.getInstance('SHA-256').digest(bytes);
    var s = '';
    for (var i = 0; i < d.length; i++) { var b = (d[i] & 0xff).toString(16); s += (b.length < 2 ? '0' : '') + b; }
    return s;
}
function list(signatures) {
    var out = [];
    if (signatures != null) for (var i = 0; i < signatures.length; i++) out.push(hex(signatures[i].toByteArray()));
    return out;
}
var out = { sdk: sdk, release: String(android.os.Build.VERSION.RELEASE), fingerprint: String(android.os.Build.FINGERPRINT), items: [] };
var names = %NAMES%;
for (var n = 0; n < names.length; n++) {
    var file = new java.io.File(dir, names[n] + '.apk');
    var item = { name: names[n] };
    try {
        if (sdk >= 28) {
            var a = pm.getPackageArchiveInfo(file.getPath(), 0x08000000);
            item.parsed = a != null;
            item.signingInfo = a != null && a.signingInfo != null;
            item.firstReadSignatures = a == null ? null : list(a.signatures);
            if (item.signingInfo) {
                var info = a.signingInfo;
                item.signingCertificates = list(info.hasMultipleSigners() ? info.getApkContentsSigners() : info.getSigningCertificateHistory());
            }
        }
        var b = pm.getPackageArchiveInfo(file.getPath(), 0x40);
        item.signatures = b == null ? null : list(b.signatures);
        var facts = org.autojs.autojs.core.plugin.center.PluginPackageVerifier.INSTANCE.readArchive(ctx, file);
        item.packageName = facts.getPackageName() == null ? null : String(facts.getPackageName());
        var signers = facts.getSignerSha256().toArray();
        item.readArchive = [];
        for (var i = 0; i < signers.length; i++) item.readArchive.push(String(signers[i]));
    } catch (e) {
        item.error = String(e);
    }
    out.items.push(item);
}
files.write(new java.io.File(dir, 'probe.json').getPath(), JSON.stringify(out));
"""


def short(values):
    return None if values is None else [v[:12] for v in values]


def cmd_probe(args):
    serial = args.serial
    work = args.work
    names = []
    p1.adb(serial, 'shell', 'run-as', HOST, 'mkdir', '-p', FILES_DIR)
    p1.adb(serial, 'shell', 'run-as', HOST, 'rm', '-f', FILES_DIR + '/probe.json')
    for spec in args.files:
        name, path = spec.split('=', 1)
        p1.run_as_write(serial, '%s/%s.apk' % (FILES_DIR, name), pathlib.Path(path).read_bytes(), work)
        names.append(name)
    p1.adb(serial, 'logcat', '-c')
    p1.run_js(serial, work, 'q65-probe.js', PROBE_JS.replace('%NAMES%', json.dumps(names)))
    text = p3a.wait_for_file(serial, FILES_DIR + '/probe.json', 60)
    if not text:
        report(False, 'probe', 'no result')
        return
    out = json.loads(text)
    (work / ('probe-api%d.json' % out['sdk'])).write_text(json.dumps(out, indent=1), encoding='utf-8')
    print('INFO API %d (Android %s) %s' % (out['sdk'], out['release'], out['fingerprint']))
    for item in out['items']:
        expected = set(pc.signers_of(dict(s.split('=', 1) for s in args.files)[item['name']]))
        read = set(item.get('readArchive') or [])
        ok = not item.get('error') and bool(read) and read & expected == read
        report(ok, 'probe-%s' % item['name'], 'package %s; platform: signingInfo %s %s (signatures of that read %s), GET_SIGNATURES %s; readArchive %s (apksigner %s)%s' % (
            item.get('packageName'), item.get('signingInfo'), short(item.get('signingCertificates')), short(item.get('firstReadSignatures')), short(item.get('signatures')),
            short(item.get('readArchive')), short(sorted(expected)), '; error ' + item['error'] if item.get('error') else ''))
    for line in fallback_lines(serial):
        print('INFO logcat %s: %s' % (VERIFIER_TAG, line))


# ---- match ----

def cmd_match(args):
    serial = args.serial
    name = args.name[0]
    apk = pc.files_of(args)[name]
    sha = pc.sha256_file(apk)
    if not pc.pointed(args, name, apk):
        report(False, 'Q65 match', 'the index cache does not point at /ok/%s: run pc_device_check.py point %s --apk <APK> first' % (name, name))
        return
    p1.adb(serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (pc.STORE, sha))
    p1.start_host(serial)
    p1.adb(serial, 'logcat', '-c')
    url = 'http://127.0.0.1:%d/ok/%s' % (args.port, name)
    p1.run_js(serial, args.work, 'q65-match.js', pc.INSTALL_JS.replace('%URL%', url).replace('%SHA%', "'%s'" % sha))
    found = pc.wait_log(serial, r'Plugin package of ([\w.]+) goes to the installer \(%s\)|check failed: key=%s, problem=(\w+)' % (sha[:12], sha[:12]), 180)
    def installer_top():
        top = top_activity(serial)
        return top if any(package in top for package in pc.INSTALLER_PACKAGES) else None

    installer = pc.wait_for(installer_top, 20)
    p1.shot(serial, args.work, 'q65-match-installer')
    p1.adb(serial, 'shell', 'input', 'keyevent', 'KEYCODE_BACK')
    closed = pc.wait_for(lambda: not pc.installer_on_top(serial), 15)
    passed = bool(found) and found.group(1) is not None
    report(passed and bool(installer), 'Q65 match',
           'check: %s; installer on top: %s (%s), closed with the back key: %s; fallback: %s' % (
               'passed, goes to the installer' if passed else 'refused %s' % (found.group(2) if found else None),
               bool(installer), installer or '-', bool(closed), fallback_lines(serial) or '-'))


# ---- mismatch ----

def cmd_mismatch(args):
    serial = args.serial
    name = args.name[0]
    apk = pc.files_of(args)[name]
    sha = pc.sha256_file(apk)
    package = pc.package_of(apk)
    if not pc.pointed(args, name, apk):
        report(False, 'Q65 mismatch', 'the index cache does not point at /ok/%s: run pc_device_check.py point %s --apk <APK> first' % (name, name))
        return
    installed = p1.adb(serial, 'install', '-r', '-d', str(args.installed), timeout=300)
    installed_signer = pc.signers_of(args.installed)
    report(b'Success' in installed.stdout, 'Q65 mismatch-install', '%s by adb, signer %s; the index declares %s' % (
        package, short(installed_signer), short(pc.signers_of(apk))))
    p1.adb(serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (pc.STORE, sha))
    p1.start_host(serial)
    found = pc.install(args, 'ok', name, sha, r'check failed: key=%s, problem=(\w+)' % sha[:12])
    left = p1.adb(serial, 'shell', 'run-as', HOST, 'ls', '%s/%s/package.apk' % (pc.STORE, sha)).returncode == 0
    still = pc.installed_version(serial, package)
    report(bool(found) and found.group(1) == 'SignatureMismatch' and not left, 'Q65 mismatch',
           'problem %s, package left in the store: %s, installed versionCode %s; fallback: %s' % (
               found.group(1) if found else None, left, still, fallback_lines(serial) or '-'))
    p1.adb(serial, 'uninstall', package)


# ---- companion ----

def cmd_companion(args):
    serial = args.serial
    package, version, _ = p3a.apk_facts(args.apk)
    if args.expect == 'refused':
        p3a.cmd_local(argparse.Namespace(serial=serial, work=str(args.work), apk=str(args.apk), name=args.name, expect='refused', wait=args.wait))
        failures.extend(p3a.failures)
        print('INFO fallback: %s' % (fallback_lines(serial) or '-'))
        return
    before = p3a.package_version(serial, package)
    # Starts the run and reports the installer on top (wait 0), as p3a does before a person confirms.
    # zh-CN: 启动安装并报告安装器到达前台 (wait 0), 与 p3a 在人工确认之前的做法相同.
    p3a.cmd_local(argparse.Namespace(serial=serial, work=str(args.work), apk=str(args.apk), name=args.name, expect='installed', wait=0))
    started = not p3a.failures
    fallback = fallback_lines(serial)
    p1.shot(serial, args.work, 'q65-companion-%s-installer' % args.name)
    p1.adb(serial, 'shell', 'input', 'keyevent', 'KEYCODE_BACK')
    text = p3a.wait_for_file(serial, '%s/result-%s.json' % (p3a.FILES_DIR, args.name), args.wait)
    result = ((json.loads(text).get('results') or [{}])[0]) if text else {}
    after = p3a.package_version(serial, package)
    report(started and result.get('problem') != 'UnofficialSigner' and bool(text), 'Q65 companion-%s' % args.name,
           'installer reached: %s; result after the back key: %s %s (%s); versionCode before=%s after=%s (package %d); fallback: %s' % (
               started, result.get('state'), result.get('problem'), result.get('detail'), before, after, version, fallback or '-'))


def cmd_cleanup(args):
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', FILES_DIR)
    p3a.cmd_cleanup(args)
    pc.cmd_cleanup(args)
    p1.adb(args.serial, 'shell', 'rm', '-rf', '/sdcard/Download/aj6-pc-p1', '/sdcard/Download/aj6-companion-p3a', '/sdcard/Download/aj6-f680-p1')


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8766)
    parser.add_argument('--dialog-wait', type=float, default=4.0)
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('host')
    p.add_argument('--apk', type=pathlib.Path, required=True)
    p = sub.add_parser('resign')
    p.add_argument('--apk', required=True)
    p.add_argument('--out', required=True)
    p = sub.add_parser('probe')
    p.add_argument('files', nargs='+', metavar='NAME=APK')
    p = sub.add_parser('match')
    p.add_argument('--name', action='append', required=True)
    p.add_argument('--files', nargs='+', required=True, metavar='NAME=APK')
    p = sub.add_parser('mismatch')
    p.add_argument('--name', action='append', required=True)
    p.add_argument('--files', nargs='+', required=True, metavar='NAME=APK')
    p.add_argument('--installed', type=pathlib.Path, required=True)
    p = sub.add_parser('companion')
    p.add_argument('--apk', type=pathlib.Path, required=True)
    p.add_argument('--name', required=True)
    p.add_argument('--expect', choices=['handed', 'refused'], required=True)
    p.add_argument('--wait', type=int, default=360, help='seconds to wait for the result of the batch installer')
    sub.add_parser('cleanup')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    globals()['cmd_' + args.command](args)
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
