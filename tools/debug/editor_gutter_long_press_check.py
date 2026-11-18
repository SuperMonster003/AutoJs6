"""3-Probe Debugger P8.6 device check: long presses on line numbers in the native and the Ace editor, driven by the
instrumentation test `EditorGutterLongPressDeviceTest` (the expected Ace behavior follows the installed Ace Editor plugin:
2.51.0 and later open the breakpoint menu, earlier ones keep the former behavior).

Usage:
  py -3.12 -I tools/debug/editor_gutter_long_press_check.py -s SERIAL --work DIR backup
  py -3.12 -I tools/debug/editor_gutter_long_press_check.py -s SERIAL --work DIR install [--host APK --host-test APK] [--plugin APK]
  py -3.12 -I tools/debug/editor_gutter_long_press_check.py -s SERIAL --work DIR run [--shots PREFIX]
  py -3.12 -I tools/debug/editor_gutter_long_press_check.py -s SERIAL --work DIR restore

backup   pulls the installed AutoJs6 and Ace Editor plugin APKs (base and splits) into WORK/backup and records their
         versionCodes, base MD5 and the enabled accessibility services in WORK/backup.json; changes nothing on the device.
install  installs the given APKs with install -r -t -d (default host and host test: the newest arm64-v8a debug APK and
         the newest androidTest APK under app/build/outputs/apk); the plugin only when --plugin is given, and only the
         plugin when it is given alone. Android 14 and later refuse to downgrade a release plugin even with -d: uninstall
         it first (its data is lost); a failed install prints the reason adb gives.
run      starts the launcher activity of AutoJs6 (no force-stop: it would turn off its accessibility service), runs the
         test class and prints PASS / FAIL per test with the case lines of the tag AutoJs6GutterLongPress; --shots saves
         the screenshots of the test, pulls them into WORK/shots and deletes them from the device.
restore  reinstalls the saved APKs (install -r -d, install-multiple for splits), checks versionCode and base MD5, uninstalls
         the instrumentation package, deletes /data/local/tmp/probe-ace-gutter-* and reports whether the enabled
         accessibility services are as before (it does not change them).

For test devices only: the host and the plugin are replaced while the check runs. Never taps dialogs or settings.
zh-CN: 3-Probe Debugger P8.6 的设备检查: 原生与 Ace 编辑器的行号长按, 由仪器测试 EditorGutterLongPressDeviceTest 驱动 (Ace 的预期随已装的
Ace Editor 插件而定: 2.51.0 起打开断点菜单, 更早的保持原有行为). backup 备份现装宿主与插件并记录 versionCode, md5 与已启用的无障碍服务; install
安装 (只给 --plugin 时只装插件; Android 14 起 release 插件不能用 -d 降级, 要先卸载, 其数据随之清空; 失败时打印 adb 给出的原因); run 运行测试并输出 PASS / FAIL (不 force-stop, 以免关掉无障碍服务), 可拉取截图; restore 装回并核对, 卸载测试包, 删除设备上的截图, 只报告无障碍
服务是否与之前相同 (不改设置). 只用于测试设备, 不代点对话框或设置.
"""
import argparse
import hashlib
import json
import pathlib
import subprocess
import sys
import time

ROOT = pathlib.Path(__file__).resolve().parents[2]
HOST = 'org.autojs.autojs6'
PLUGIN = 'io.github.supermonster003.autojs6.plugin.ace.editor'
TEST_PKG = HOST + '.test'
RUNNER = TEST_PKG + '/androidx.test.runner.AndroidJUnitRunner'
TEST_CLASS = 'org.autojs.autojs.ui.edit.editor.engine.EditorGutterLongPressDeviceTest'
TAG = 'AutoJs6GutterLongPress'
REMOTE_PREFIX = '/data/local/tmp/probe-ace-gutter-'


def adb(serial, *args, check=False, timeout=900):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout + result.stderr).decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        sys.exit('adb %s failed: %s' % (args[0], out.strip().splitlines()[-1:]))
    return out


def report(ok, name, detail):
    print('%s %s: %s' % ('PASS' if ok else 'FAIL', name, detail), flush=True)
    return ok


def md5(path):
    return hashlib.md5(pathlib.Path(path).read_bytes()).hexdigest()


def newest(pattern):
    found = sorted(ROOT.glob(pattern), key=lambda p: p.stat().st_mtime)
    return found[-1] if found else None


def installed(serial, package):
    paths = [line.split(':', 1)[1].strip() for line in adb(serial, 'shell', 'pm', 'path', package).splitlines()
             if line.startswith('package:')]
    version = None
    for line in adb(serial, 'shell', 'dumpsys', 'package', package).splitlines():
        line = line.strip()
        if line.startswith('versionCode='):
            version = int(line.split('=', 1)[1].split()[0])
            break
    return version, paths


def remote_md5(serial, path):
    out = adb(serial, 'shell', 'md5sum', path).strip().split()
    return out[0] if out else ''


def accessibility(serial):
    return adb(serial, 'shell', 'settings', 'get', 'secure', 'enabled_accessibility_services').strip()


def cmd_backup(args):
    saved, ok = {'packages': {}, 'accessibility': accessibility(args.serial)}, True
    for package in (HOST, PLUGIN):
        version, paths = installed(args.serial, package)
        if not paths:
            print('%s is not installed' % package, flush=True)
            continue
        folder = args.work / 'backup' / package
        folder.mkdir(parents=True, exist_ok=True)
        files = []
        for path in paths:
            target = folder / pathlib.PurePosixPath(path).name
            adb(args.serial, 'pull', path, str(target), check=True)
            files.append({'device': path, 'local': str(target), 'md5': md5(target)})
        saved['packages'][package] = {'versionCode': version, 'files': files}
        ok &= report(files[0]['md5'] == remote_md5(args.serial, files[0]['device']), 'backup %s' % package,
                     'versionCode %s, %d file(s), base md5 %s' % (version, len(files), files[0]['md5'][:8]))
    (args.work / 'backup.json').write_text(json.dumps(saved, indent=1), encoding='utf-8')
    return 0 if ok else 1


def cmd_install(args):
    if args.plugin and not args.host and not args.host_test:
        # Only the plugin (each install asks for a confirmation on some devices). zh-CN: 只装插件 (有的设备每次安装都要确认).
        apks = [('plugin', args.plugin)]
    else:
        host = args.host or newest('app/build/outputs/apk/app/debug/*arm64-v8a*.apk')
        host_test = args.host_test or newest('app/build/outputs/apk/androidTest/app/debug/*.apk')
        apks = [('host', host), ('host test', host_test)] + ([('plugin', args.plugin)] if args.plugin else [])
    ok = True
    for label, path in apks:
        if path is None:
            sys.exit('No %s APK; build :app:assembleAppDebug :app:assembleAppDebugAndroidTest first' % label)
        out = adb(args.serial, 'install', '-r', '-t', '-d', str(path))
        detail = '%s, md5 %s' % (pathlib.Path(path).name, md5(path)[:8])
        if 'Success' not in out:
            detail += ' (%s)' % (out.strip().splitlines()[-1] if out.strip() else 'no output')
        ok &= report('Success' in out, 'install %s' % label, detail)
    for package in (HOST, PLUGIN):
        print('%s versionCode %s' % (package, installed(args.serial, package)[0]), flush=True)
    return 0 if ok else 1


def outcomes(out):
    results, test = {}, None
    for line in out.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: test='):
            test = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: ') and test:
            code = int(line.split(': ', 1)[1])
            if code != 1:
                results[test] = {0: 'PASS', -1: 'ERROR', -2: 'FAIL', -3: 'IGNORED', -4: 'SKIPPED'}.get(code, str(code))
    return results


def cmd_run(args):
    adb(args.serial, 'shell', 'monkey', '-p', HOST, '-c', 'android.intent.category.LAUNCHER', '1')
    time.sleep(3)
    adb(args.serial, 'logcat', '-c')
    command = ['shell', 'am', 'instrument', '-w', '-r']
    if args.shots:
        command += ['-e', 'gutterShots', args.shots]
    out = adb(args.serial, *command, '-e', 'class', TEST_CLASS, RUNNER, timeout=1800)
    (args.work / 'instrument.txt').write_text(out, encoding='utf-8')
    results = outcomes(out)
    ok = bool(results)
    for test, outcome in sorted(results.items()):
        ok &= report(outcome == 'PASS', test, outcome)
    for line in adb(args.serial, 'logcat', '-d', '-s', TAG + ':I').splitlines():
        if TAG in line and (' PASS ' in line or ' FAIL ' in line):
            print('  ' + line.split(TAG, 1)[-1].lstrip(': ').strip(), flush=True)
    if not results:
        print(out.strip().splitlines()[-3:], flush=True)
    if args.shots:
        shots = args.work / 'shots'
        shots.mkdir(parents=True, exist_ok=True)
        remote = adb(args.serial, 'shell', 'ls', REMOTE_PREFIX + args.shots + '-*.png').split()
        for path in [p for p in remote if p.endswith('.png')]:
            adb(args.serial, 'pull', path, str(shots / pathlib.PurePosixPath(path).name))
            adb(args.serial, 'shell', 'rm', '-f', path)
        print('screenshots: %d in %s' % (len([p for p in remote if p.endswith('.png')]), shots), flush=True)
    return 0 if ok else 1


def cmd_restore(args):
    saved = json.loads((args.work / 'backup.json').read_text(encoding='utf-8'))
    ok = True
    for package, entry in saved['packages'].items():
        version, paths = installed(args.serial, package)
        if version == entry['versionCode'] and paths and remote_md5(args.serial, paths[0]) == entry['files'][0]['md5']:
            # Already the saved APK (an install would only ask for one more confirmation on some devices).
            ok &= report(True, 'installed again %s' % package, 'versionCode %s, already the saved APK' % version)
            continue
        files = [item['local'] for item in entry['files']]
        command = ['install', '-r', '-d'] + files if len(files) == 1 else ['install-multiple', '-r', '-d'] + files
        out = adb(args.serial, *command)
        detail = 'versionCode %s' % entry['versionCode']
        if 'Success' not in out:
            detail += ' (%s)' % (out.strip().splitlines()[-1] if out.strip() else 'no output')
        ok &= report('Success' in out, 'reinstall %s' % package, detail)
        version, paths = installed(args.serial, package)
        base = remote_md5(args.serial, paths[0]) if paths else ''
        ok &= report(version == entry['versionCode'] and base == entry['files'][0]['md5'], 'installed again %s' % package,
                     'versionCode %s, base md5 %s' % (version, base[:8]))
    out = adb(args.serial, 'uninstall', TEST_PKG)
    ok &= report('Success' in out or 'Unknown package' in out or 'not installed' in out.lower(), 'uninstall test package',
                 out.strip().splitlines()[-1] if out.strip() else '')
    adb(args.serial, 'shell', 'rm -f %s*' % REMOTE_PREFIX)
    left = [p for p in adb(args.serial, 'shell', 'ls %s* 2>/dev/null' % REMOTE_PREFIX).split() if p.startswith(REMOTE_PREFIX)]
    ok &= report(not left, 'device files', '%d left' % len(left))
    same = accessibility(args.serial) == saved.get('accessibility')
    ok &= report(same, 'accessibility services', 'as before' if same else 'changed, needs the maintainer')
    return 0 if ok else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    sub = parser.add_subparsers(dest='command', required=True)
    sub.add_parser('backup')
    p = sub.add_parser('install')
    p.add_argument('--host', type=pathlib.Path)
    p.add_argument('--host-test', type=pathlib.Path)
    p.add_argument('--plugin', type=pathlib.Path)
    p = sub.add_parser('run')
    p.add_argument('--shots')
    sub.add_parser('restore')
    args = parser.parse_args()
    if getattr(args, 'shots', None) and not all(c.isalnum() or c in '._-' for c in args.shots):
        sys.exit('--shots takes letters, digits, ".", "_" and "-" only')
    args.work.mkdir(parents=True, exist_ok=True)
    return globals()['cmd_' + args.command](args)


if __name__ == '__main__':
    sys.exit(main())
