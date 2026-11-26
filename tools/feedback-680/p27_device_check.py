"""feedback-680 P27 device runner: runs p27-diagnose.js (P27.1) and p27-find-image.js (P27.4) on one device and
pulls their result files.

Usage:
  py -3.12 -I tools/feedback-680/p27_device_check.py SERIAL [--label NAME] [--out DIR]
      [--host-apk APK [--host-abi ABI]] [--plugin-apk APK] [--reinstall] [--fresh] [--grant-storage]
      [--scripts diagnose,find,inject] [--keep] [--container]

  --host-apk APK      install this AutoJs6 APK first (adb install -r -d, with --abi ABI when --host-abi is given,
                      e.g. arm64-v8a to install a universal package as the translated ARM variant).
  --plugin-apk APK    install this OpenCV plugin APK first.
  --reinstall         uninstall the host and the OpenCV plugin before installing (own AVD only).
  --fresh             force-stop the host before running, so OpenCV is loaded in a new process. Default on
                      emulator-* serials only (force-stop also drops the accessibility service of the host).
  --grant-storage     allow MANAGE_EXTERNAL_STORAGE for the host so it can read the scripts from /sdcard.
                      Default on emulator-* serials only; on a phone the host must already have that access,
                      or be a debuggable build (the scripts are then pushed into its files directory by run-as).
  --scripts LIST      scripts to run, comma separated (default diagnose,find). inject runs p27-inject.js: the ABI
                      selection of the installed AutoJs6 with injected device ABI orders (needs the OpenCV plugin).
  --keep              keep the scripts and result files on the device.
  --container         the device is a disposable container (redroid, P32.3), treated like an own emulator:
                      --reinstall is allowed, the host is force-stopped and gets MANAGE_EXTERNAL_STORAGE.

The adb binary is $ADB when set (e.g. the platform-tools adb inside WSL), else adb from PATH.

Prints PASS / FAIL and key values only. The full results go to DIR (default: the current directory) as
<label>-diagnose.txt, <label>-find-image.txt and <label>-inject.txt. Fails when a result contains the device serial number or the
Android ID. Nothing on the screen is tapped.
"""
import argparse
import os
import re
import subprocess
import sys
import time
from pathlib import Path

PKG = 'org.autojs.autojs6'
OPENCV = 'io.github.supermonster003.autojs6.plugin.opencv'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
HERE = Path(__file__).resolve().parent
SCRIPTS = {
    'diagnose': ('p27-diagnose.js', 'p27-diagnose-result.txt'),
    'find': ('p27-find-image.js', 'p27-find-image-result.txt'),
    'inject': ('p27-inject.js', 'p27-inject-result.txt'),
}
SDCARD_DIR = '/sdcard/Download/autojs6-p27'
FILES_DIR = f'/data/user/0/{PKG}/files/autojs6-p27'
FALLBACKS = ('/sdcard/Download', f'/sdcard/Android/data/{PKG}/files')
ADB = os.environ.get('ADB') or 'adb'


def adb(serial, *args, check=True, timeout=300, stdin=None):
    result = subprocess.run([ADB, '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def package_field(serial, package, field):
    match = re.search(rf'{field}=(\S+)', shell(serial, f'dumpsys package {package}'))
    return match.group(1) if match else '-'


def installed(serial, package):
    return f'package:{package}' in shell(serial, f'pm list packages {package}').split()


def install(serial, apk, abi=None):
    args = ['install', '-r', '-d'] + (['--abi', abi] if abi else []) + [str(apk)]
    out = adb(serial, *args, check=False, timeout=600)
    ok = 'Success' in out
    print(f"install {Path(apk).name}{' --abi ' + abi if abi else ''}: {'PASS' if ok else 'FAIL'} {out.strip()[-160:]}")
    if not ok:
        raise SystemExit(1)


def bring_host_to_front(serial):
    out = shell(serial, 'cmd package query-activities --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines()
             if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    shell(serial, f'am start -W -n {lines[-1]}' if lines else f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(3)


def can_run_as(serial):
    return shell(serial, f'run-as {PKG} id').startswith('uid=')


def write_remote(serial, use_run_as, path, data):
    if use_run_as:
        relative = path.replace(f'/data/user/0/{PKG}/', '')
        adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p {relative.rsplit("/", 1)[0]} && cat > {relative}"',
            stdin=data, check=False)
    else:
        shell(serial, f'mkdir -p {path.rsplit("/", 1)[0]}')
        adb(serial, 'shell', f'cat > {path}', stdin=data, check=False)


def read_remote(serial, use_run_as, path):
    if use_run_as and path.startswith('/data/user/0/'):
        relative = path.replace(f'/data/user/0/{PKG}/', '')
        out = adb(serial, 'shell', f'run-as {PKG} cat {relative}', check=False)
    else:
        out = adb(serial, 'shell', f'cat {path}', check=False)
    if not out.strip() or 'No such file' in out or 'Permission denied' in out:
        return None
    return out


def remove_remote(serial, use_run_as, path):
    if use_run_as and path.startswith('/data/user/0/'):
        shell(serial, f'run-as {PKG} rm -f {path.replace(f"/data/user/0/{PKG}/", "")}')
    else:
        shell(serial, f'rm -f {path}')


def identifiers(serial):
    values = {
        'ro.serialno': shell(serial, 'getprop ro.serialno').strip(),
        'ro.boot.serialno': shell(serial, 'getprop ro.boot.serialno').strip(),
        'android_id': shell(serial, 'settings get secure android_id').strip(),
    }
    if not serial.startswith('emulator-') and ':' not in serial:
        values['adb serial'] = serial
    return {k: v for k, v in values.items() if len(v) >= 6 and v != 'null'}


def privacy_check(name, text, ids):
    found = [key for key, value in ids.items() if value.lower() in text.lower()]
    imei_like = re.findall(r'(?<![\d.])\d{14,16}(?![\d.])', text)
    ok = not found and not imei_like
    detail = 'no serial / Android ID in output' if ok else f'found {found + imei_like[:2]}'
    print(f'{name} privacy: {"PASS" if ok else "FAIL"} {detail}')
    return ok


def summarize_diagnose(text):
    keys = {}
    current = ''
    for line in text.splitlines():
        if line.startswith('[') and line.endswith(']'):
            current = line[1:-1]
            continue
        if ': ' in line and not line.startswith(' '):
            key, value = line.split(': ', 1)
            keys[f'{current}.{key}'] = value
    picks = [
        ('host', '.autojs6'), ('abis', 'abi.Build.SUPPORTED_ABIS'), ('bridge', 'abi.ro.dalvik.vm.native.bridge'),
        ('uname', 'abi.Os.uname().machine'), ('is64', 'abi.Process.is64Bit()'),
        ('host isa', 'autojs6.nativeLibraryDir instruction set'), ('host apk', 'autojs6.apk lib ABIs'),
        ('plugin', 'opencv-plugin.version'), ('plugin apk', 'opencv-plugin.apk lib ABIs'),
    ]
    for label, key in picks:
        if key in keys:
            print(f'  {label}: {keys[key]}')
    init = keys.get('init.images.initOpenCvIfNeeded()', '(missing)')
    init_section = re.split(r'^\[', text.split('[init]', 1)[-1], maxsplit=1, flags=re.M)[0]
    first_error = '' if init.startswith('ok') else next(
        (line.strip() for line in init_section.splitlines() if line.startswith('  ') and not line.strip().startswith('at ')), '')
    return init, first_error


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--label', default='p27')
    parser.add_argument('--out', default='.')
    parser.add_argument('--host-apk')
    parser.add_argument('--host-abi')
    parser.add_argument('--plugin-apk')
    parser.add_argument('--reinstall', action='store_true')
    parser.add_argument('--fresh', action='store_true')
    parser.add_argument('--grant-storage', action='store_true')
    parser.add_argument('--scripts', default='diagnose,find')
    parser.add_argument('--keep', action='store_true')
    parser.add_argument('--container', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    emulator = serial.startswith('emulator-') or args.container
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    if args.reinstall:
        if not emulator:
            raise SystemExit('--reinstall is only allowed on an emulator or with --container')
        for package in (PKG, OPENCV):
            if installed(serial, package):
                shell(serial, f'pm uninstall {package}')
    if args.host_apk:
        install(serial, args.host_apk, args.host_abi)
    if args.plugin_apk:
        install(serial, args.plugin_apk)
    if not installed(serial, PKG):
        raise SystemExit('AutoJs6 is not installed')

    print(f"host: {package_field(serial, PKG, 'versionName')} ({package_field(serial, PKG, 'versionCode')}), "
          f"primaryCpuAbi {package_field(serial, PKG, 'primaryCpuAbi')}")
    if installed(serial, OPENCV):
        print(f"opencv plugin: {package_field(serial, OPENCV, 'versionName')} "
              f"({package_field(serial, OPENCV, 'versionCode')}), "
              f"primaryCpuAbi {package_field(serial, OPENCV, 'primaryCpuAbi')}")
    else:
        print('opencv plugin: not installed')

    use_run_as = can_run_as(serial)
    if not use_run_as and (args.grant_storage or emulator):
        shell(serial, f'appops set {PKG} MANAGE_EXTERNAL_STORAGE allow')
    remote_dir = FILES_DIR if use_run_as else SDCARD_DIR
    names = [name.strip() for name in args.scripts.split(',') if name.strip()]
    unknown = [name for name in names if name not in SCRIPTS]
    if unknown:
        raise SystemExit(f"unknown script(s): {', '.join(unknown)} (choose from {', '.join(SCRIPTS)})")
    ids = identifiers(serial)

    if args.fresh or emulator:
        shell(serial, f'am force-stop {PKG}')
        time.sleep(1)
    bring_host_to_front(serial)

    failures = 0
    for name in names:
        script, result = SCRIPTS[name]
        candidates = [f'{remote_dir}/{result}'] + [f'{d}/{result}' for d in FALLBACKS]
        for path in candidates:
            remove_remote(serial, use_run_as, path)
        write_remote(serial, use_run_as, f'{remote_dir}/{script}', (HERE / script).read_bytes())
        shell(serial, f'am start -n {RUN_INTENT} -e path {remote_dir}/{script}')
        text, where = None, None
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline and text is None:
            time.sleep(3)
            for path in candidates:
                text = read_remote(serial, use_run_as, path)
                if text is not None:
                    where = path
                    break
        if text is None:
            print(f'{name}: FAIL no result file within 180 s ({", ".join(candidates)})')
            failures += 1
            continue
        local = out_dir / f'{args.label}-{"find-image" if name == "find" else name}.txt'
        local.write_text(text, encoding='utf-8')
        print(f'{name}: result {where} -> {local}')
        if not privacy_check(name, text, ids):
            failures += 1
        if name == 'diagnose':
            init, first_error = summarize_diagnose(text)
            print(f'  init: {init}')
            if first_error:
                print(f'  error: {first_error[:300]}')
        else:
            for line in text.splitlines():
                print(f'  {line[:300]}')
        if not args.keep:
            for path in candidates + [f'{remote_dir}/{script}']:
                remove_remote(serial, use_run_as, path)
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
