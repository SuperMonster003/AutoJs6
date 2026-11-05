"""feedback-680 P2 device checks: P2.1 / P2.3 / P2.5 instrumentation tests, a Node project whose source is saved while
it runs (P2.3, real Node.js Runtime plugin), and the unreclaimed-runtime warning of a script that keeps a reference to
its runtime (P2.5).

Usage:
  py -3.12 -I tools/feedback-680/p2_device_check.py SERIAL [--backup DIR] [--build-root DIR] [--no-install]
      [--skip-tests] [--node-real] [--memory-warning] [--restore DIR]

Steps, in order:
  --backup DIR      pull the installed host APK and, when present, the androidTest APK (org.autojs.autojs6.test) into
                    DIR and record their md5 before anything is installed.
  install           host APK for the device ABI and the androidTest APK from --build-root (default: this repository).
  tests             ProjectLauncherInstrumentationTest, NodeWorkspaceWriteBackInstrumentationTest,
                    ConsoleViewMemoryDiagnosticsLinkDeviceTest: PASS / FAIL per class.
  --node-real       a "nodejs" script in its own directory writes out.txt and waits 8 s; main.js is saved from outside
                    while it runs; afterwards main.js keeps the saved content and out.txt is written back.
  --memory-warning  a script parks a function in the system properties (it keeps the runtime reachable), ends, and
                    the warning must appear within 40 s naming the script and the Memory diagnostics entry path;
                    the reference is dropped again afterwards.
  --restore DIR     install the APKs backed up in DIR again and check the installed md5.

Needs a debuggable host (run-as). Builds are not made here. Prints PASS / FAIL and key values only.
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
import time
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
PKG = 'org.autojs.autojs6'
TEST_PKG = 'org.autojs.autojs6.test'
RUNNER = f'{TEST_PKG}/androidx.test.runner.AndroidJUnitRunner'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
TEST_CLASSES = [
    'org.autojs.autojs.project.ProjectLauncherInstrumentationTest',
    'org.autojs.autojs.engine.NodeWorkspaceWriteBackInstrumentationTest',
    'org.autojs.autojs.core.console.ConsoleViewMemoryDiagnosticsLinkDeviceTest',
]
NODE_DIR = 'files/f680-node'
RETAIN_SCRIPT = 'files/f680-retain.js'
RELEASE_SCRIPT = 'files/f680-release.js'
RETAIN_KEY = 'aj6.feedback680.p25'
ENTRY_PATHS = ['设置 > 开发者 > 开发者选项 > 内存诊断', 'Settings > Developer > Developer options > Memory diagnostics']


def adb(serial, *args, check=True, timeout=900, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


def md5(path):
    return hashlib.md5(Path(path).read_bytes()).hexdigest()


def wait_for(predicate, timeout, interval=0.5):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def apk_paths(serial, package):
    return [line.split(':', 1)[1].strip() for line in shell(serial, f'pm path {package}').splitlines()
            if line.startswith('package:')]


def version_code(serial, package=PKG):
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {package}'))
    return match.group(1) if match else '?'


def backup(serial, target):
    target = Path(target)
    if (target / 'backup.json').exists():
        print(f'backup: SKIP, {target} already holds a backup')
        return
    target.mkdir(parents=True, exist_ok=True)
    meta = {}
    for package in (PKG, TEST_PKG):
        entries = {}
        for remote in apk_paths(serial, package):
            local = target / f'{package}-{Path(remote).name}'
            adb(serial, 'pull', remote, str(local))
            entries[local.name] = md5(local)
        if entries:
            meta[package] = {'versionCode': version_code(serial, package), 'md5': entries}
    (target / 'backup.json').write_text(json.dumps(meta, indent=2))
    print('backup: PASS ' + '; '.join(f"{p} {m['versionCode']} md5 " + ', '.join(v[:8] for v in m['md5'].values())
                                      for p, m in meta.items()))


def restore(serial, source):
    source = Path(source)
    meta = json.loads((source / 'backup.json').read_text())
    failures = 0
    for package in (TEST_PKG, PKG):
        if package not in meta:
            if package == TEST_PKG and apk_paths(serial, TEST_PKG):
                out = adb(serial, 'uninstall', TEST_PKG, check=False)
                print(f"uninstall {TEST_PKG} (not there before): {'PASS' if 'Success' in out else 'FAIL'}")
                failures += 'Success' not in out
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
        print(f"restore {package}: {'PASS' if ok else 'FAIL'} versionCode {version_code(serial, package)}, md5 "
              + ', '.join(v[:8] for v in pulled.values()))
    return failures


def install(serial, root):
    app_dir = root / 'app/build/outputs/apk/app/debug'
    test_apk = root / 'app/build/outputs/apk/androidTest/app/debug/app-app-debug-androidTest.apk'
    abi = shell(serial, 'getprop ro.product.cpu.abi').strip()
    apks = sorted(app_dir.glob(f'autojs6-v*-{abi}.apk')) or sorted(app_dir.glob('autojs6-v*-universal.apk'))
    if not apks:
        raise SystemExit(f'No host APK in {app_dir}')
    failures = 0
    for label, apk in (('host', apks[-1]), ('test', test_apk)):
        out = adb(serial, 'install', '-r', '-t', '-d', str(apk), check=False)
        failures += 'Success' not in out
        print(f"install {label} ({apk.name}): {'PASS' if 'Success' in out else 'FAIL ' + out.strip()[-200:]}")
    return failures


def run_tests(serial):
    failures = 0
    for cls in TEST_CLASSES:
        name = cls.rsplit('.', 1)[-1]
        out = adb(serial, 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', cls, RUNNER, check=False)
        ok = re.search(r'OK \((\d+) tests?\)', out)
        if ok:
            print(f'{name}: PASS {ok.group(1)} tests')
        else:
            failures += 1
            stack = re.findall(r'INSTRUMENTATION_STATUS: stack=([^\n]+)', out)
            print(f"{name}: FAIL {(stack[0] if stack else out.strip())[-300:]}")
    return failures


def bring_host_to_front(serial):
    out = shell(serial, f'cmd package resolve-activity --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if '/' in line]
    shell(serial, f'am start -W -n {lines[-1]}' if lines else f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(2)


def write_private(serial, path, text):
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p $(dirname {path}) && cat > {path}"', stdin=text.encode(), check=False)


def read_private(serial, path):
    return adb(serial, 'shell', f'run-as {PKG} cat {path}', check=False)


def run_private(serial, path):
    shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{path}')


def console_has(serial, text):
    return next((line for line in adb(serial, 'logcat', '-d', check=False).splitlines() if text in line), None)


def node_real(serial):
    old_main = ('"nodejs";\n'
                "const fs = require('fs');\n"
                "const path = require('path');\n"
                "fs.writeFileSync(path.join(__dirname, 'out.txt'), 'written by the script');\n"
                "console.log('AJ6F1B started');\n"
                "setTimeout(() => console.log('AJ6F1B done'), 8000);\n")
    new_main = old_main.replace("'AJ6F1B done'", "'AJ6F1B done (saved during the run)'")
    shell(serial, f'run-as {PKG} rm -rf {NODE_DIR}')
    write_private(serial, f'{NODE_DIR}/main.js', old_main)
    shell(serial, f'run-as {PKG} touch -d "2020-01-01 00:00:00" {NODE_DIR}/main.js')
    shell(serial, f'am force-stop {PKG}')
    bring_host_to_front(serial)
    adb(serial, 'logcat', '-c', check=False)
    run_private(serial, f'{NODE_DIR}/main.js')
    started = wait_for(lambda: console_has(serial, 'AJ6F1B started'), 60)
    print(f"node run started: {'PASS' if started else 'FAIL'}")
    if not started:
        return 1
    time.sleep(1)
    write_private(serial, f'{NODE_DIR}/main.js', new_main)
    done = wait_for(lambda: console_has(serial, 'AJ6F1B done'), 30)
    time.sleep(3)
    main_after = read_private(serial, f'{NODE_DIR}/main.js')
    out_after = read_private(serial, f'{NODE_DIR}/out.txt').strip()
    kept = main_after == new_main
    written = out_after == 'written by the script'
    print(f"node run finished: {'PASS' if done else 'FAIL'}")
    print(f"source saved during the run kept: {'PASS' if kept else 'FAIL (rolled back to the content handed over)'}")
    print(f"file written by the script synchronized back: {'PASS' if written else 'FAIL'}")
    shell(serial, f'run-as {PKG} rm -rf {NODE_DIR}')
    return (not done) + (not kept) + (not written)


def memory_warning(serial):
    retain = ("java.lang.System.getProperties().put('" + RETAIN_KEY + "', function () { return 1; });\n"
              "console.log('AJ6F25 retained');\n")
    release = ("java.lang.System.getProperties().remove('" + RETAIN_KEY + "');\n"
               "java.lang.System.gc();\n"
               "console.log('AJ6F25 released');\n")
    write_private(serial, RETAIN_SCRIPT, retain)
    write_private(serial, RELEASE_SCRIPT, release)
    shell(serial, f'am force-stop {PKG}')
    bring_host_to_front(serial)
    adb(serial, 'logcat', '-c', check=False)
    run_private(serial, RETAIN_SCRIPT)
    warning = wait_for(lambda: next((line for line in adb(serial, 'logcat', '-d', '-s', 'MemoryDiagnostics:W',
                                                              check=False).splitlines()
                                     if 'f680-retain' in line), None), 40, 1)
    failures = 0
    if warning:
        cites = next((p for p in ENTRY_PATHS if p in warning), None)
        text = warning.split(': ', 1)[-1]
        print(f"unreclaimed warning: PASS ({text[:160]})")
        print(f"warning cites the entry path: {'PASS' if cites else 'FAIL'}")
        failures += not cites
    else:
        print('unreclaimed warning: FAIL (no warning within 40 s)')
        failures += 1
    run_private(serial, RELEASE_SCRIPT)
    released = wait_for(lambda: console_has(serial, 'AJ6F25 released'), 20)
    print(f"reference dropped again: {'PASS' if released else 'FAIL'}")
    shell(serial, f'run-as {PKG} rm -f {RETAIN_SCRIPT} {RELEASE_SCRIPT}')
    return failures + (not released)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--backup')
    parser.add_argument('--build-root', default=str(REPO))
    parser.add_argument('--no-install', action='store_true')
    parser.add_argument('--skip-tests', action='store_true')
    parser.add_argument('--node-real', action='store_true')
    parser.add_argument('--memory-warning', action='store_true')
    parser.add_argument('--restore')
    args = parser.parse_args()
    serial = args.serial
    failures = 0
    print(f"device {serial}: API {shell(serial, 'getprop ro.build.version.sdk').strip()}, "
          f"host versionCode {version_code(serial)}")
    if args.backup:
        backup(serial, args.backup)
    if not args.no_install and not args.restore:
        failures += install(serial, Path(args.build_root))
    if not args.skip_tests and not args.restore:
        failures += run_tests(serial)
    if args.node_real:
        failures += node_real(serial)
    if args.memory_warning:
        failures += memory_warning(serial)
    if args.restore:
        failures += restore(serial, args.restore)
    print(f"P2 device check: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
