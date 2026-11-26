"""feedback-680 P31.5 device runner: which ABI the plugins that load native code into AutoJs6 use, and whether a plugin
with its own process runs from a hand-picked ARM package (p31-abi-check.js, p31-quickjs.js).

Usage:
  py -3.12 -I tools/feedback-680/p31_device_check.py SERIAL [--label NAME] [--out DIR]
      [--host-apk APK [--host-abi ABI]] [--plugin-apk APK ...] [--reinstall] [--scripts abi,quickjs] [--keep]

  --host-apk APK      install this AutoJs6 APK first (adb install -r -d, with --abi ABI when --host-abi is given,
                      e.g. arm64-v8a to install a universal package as the translated ARM variant).
  --plugin-apk APK    install this plugin APK first (repeatable).
  --reinstall         uninstall AutoJs6 and the plugins this script knows before installing (emulators only).
  --scripts LIST      abi (OpenCV, ImageQuant, 3-Block Compose in the AutoJs6 process) and / or quickjs (QuickJS
                      Runtime in its own process); default abi,quickjs.
  --keep              keep the scripts and result files on the device.

The host must be a debuggable build (the scripts go into its files directory by run-as). On emulator-* serials the host
is force-stopped first, so the plugins are loaded in a new process. Prints PASS / FAIL and key values only; the full
results go to DIR as <label>-abi.txt and <label>-quickjs.txt. Fails when a result contains the device serial number or
the Android ID. Nothing on the screen is tapped.

zh-CN: feedback-680 P31.5 设备脚本: 把原生代码加载进 AutoJs6 的插件使用哪个 ABI, 以及有自己进程的插件用手选的 ARM 安装包能否运行.
宿主须为可调试构建 (脚本经 run-as 写入其 files 目录); 在 emulator-* 上先结束宿主, 让插件在新进程中加载. 只打印通过 / 失败与关键数值,
完整结果写到 DIR. 结果含设备序列号或 Android ID 时判为失败. 不点击屏幕.
"""
import argparse
import re
import subprocess
import sys
import time
from pathlib import Path

PKG = 'org.autojs.autojs6'
PLUGINS = {
    'opencv': 'io.github.supermonster003.autojs6.plugin.opencv',
    'imagequant': 'io.github.supermonster003.autojs6.plugin.imagequant',
    'compose': 'io.github.supermonster003.autojs6.plugin.three.block.compose',
    'quickjs': 'io.github.supermonster003.autojs6.plugin.quickjs.runtime',
}
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
HERE = Path(__file__).resolve().parent
SCRIPTS = {
    'abi': ('p31-abi-check.js', 'p31-abi-check-result.txt'),
    'quickjs': ('p31-quickjs.js', 'p31-quickjs-result.txt'),
}
FILES_DIR = f'/data/user/0/{PKG}/files/autojs6-p31'


def adb(serial, *args, check=True, timeout=300, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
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


def run_as(serial, command, stdin=None):
    return adb(serial, 'shell', f'run-as {PKG} sh -c "{command}"', stdin=stdin, check=False)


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
    print(f'{name} privacy: {"PASS" if ok else "FAIL"} '
          f'{"no serial / Android ID in output" if ok else "found " + str(found + imei_like[:2])}')
    return ok


def sections(text):
    result, current = {}, ''
    for line in text.splitlines():
        if line.startswith('[') and line.endswith(']'):
            current = line[1:-1]
        elif ': ' in line and not line.startswith(' '):
            key, value = line.split(': ', 1)
            result[f'{current}.{key}'] = value
    return result


def first_error(text, section):
    body = text.split(f'[{section}]', 1)[-1].split('\n[', 1)[0]
    return next((line.strip() for line in body.splitlines() if line.startswith('    ')), '')


def summarize_abi(text):
    keys = sections(text)
    for label, key in [
        ('host', 'autojs6.version'), ('isa', 'autojs6.VMRuntime instruction set'),
        ('64-bit ABIs', 'autojs6.Build.SUPPORTED_64_BIT_ABIS'), ('process ABIs', 'autojs6.process ABIs'),
        ('imagequant abi', 'imagequant.abi'), ('imagequant lib', 'imagequant.native library'),
        ('compose native path', 'compose.native path'),
    ]:
        if key in keys:
            print(f'  {label}: {keys[key][:200]}')
    checks = [
        ('opencv', keys.get('opencv.find-image', '').startswith('ok'), 'opencv'),
        ('imagequant', keys.get('imagequant.quantize', '').startswith('ok'), 'imagequant'),
        ('compose', keys.get('compose.native library load', '').startswith('ok'), 'compose'),
    ]
    failures = 0
    for name, ok, section in checks:
        print(f'  {name}: {"PASS" if ok else "FAIL"}' + ('' if ok else f' {first_error(text, section)[:300]}'))
        failures += 0 if ok else 1
    return failures


def quickjs_process(serial):
    out = shell(serial, 'ps -A -o PID,NAME')
    pids = [line.split()[0] for line in out.splitlines() if PLUGINS['quickjs'] in line]
    if not pids:
        return 'no process'
    maps = shell(serial, f"su 0 sh -c 'grep -c -E \"ndk_translation|houdini|libnb\\.so\" /proc/{pids[0]}/maps'").strip()
    return f'process running, native bridge mappings: {maps if maps.isdigit() else "unknown (no su)"}'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--label', default='p31')
    parser.add_argument('--out', default='.')
    parser.add_argument('--host-apk')
    parser.add_argument('--host-abi')
    parser.add_argument('--plugin-apk', action='append', default=[])
    parser.add_argument('--reinstall', action='store_true')
    parser.add_argument('--scripts', default='abi,quickjs')
    parser.add_argument('--keep', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    emulator = serial.startswith('emulator-')
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    names = [name.strip() for name in args.scripts.split(',') if name.strip()]
    unknown = [name for name in names if name not in SCRIPTS]
    if unknown:
        raise SystemExit(f"unknown script(s): {', '.join(unknown)} (choose from {', '.join(SCRIPTS)})")

    if args.reinstall:
        if not emulator:
            raise SystemExit('--reinstall is only allowed on an emulator')
        for package in (PKG, *PLUGINS.values()):
            if installed(serial, package):
                shell(serial, f'pm uninstall {package}')
    if args.host_apk:
        install(serial, args.host_apk, args.host_abi)
    for apk in args.plugin_apk:
        install(serial, apk)
    if not installed(serial, PKG):
        raise SystemExit('AutoJs6 is not installed')
    if not run_as(serial, 'id').startswith('uid='):
        raise SystemExit('AutoJs6 is not debuggable (run-as failed)')

    print(f"host: {package_field(serial, PKG, 'versionName')} ({package_field(serial, PKG, 'versionCode')}), "
          f"primaryCpuAbi {package_field(serial, PKG, 'primaryCpuAbi')}")
    for name, package in PLUGINS.items():
        if installed(serial, package):
            print(f"{name}: {package_field(serial, package, 'versionName')}, "
                  f"primaryCpuAbi {package_field(serial, package, 'primaryCpuAbi')}")
        else:
            print(f'{name}: not installed')
    ids = identifiers(serial)

    if emulator:
        # Running a script by path needs the storage permission even for the files directory; on a fresh install of
        # an emulator nobody has granted it yet.
        # zh-CN: 按路径运行脚本即使在 files 目录下也需要存储权限; 模拟器上新装的宿主还没有授予.
        shell(serial, f'appops set {PKG} MANAGE_EXTERNAL_STORAGE allow')
        shell(serial, f'am force-stop {PKG}')
        time.sleep(1)
    bring_host_to_front(serial)

    failures = 0
    relative_dir = FILES_DIR.replace(f'/data/user/0/{PKG}/', '')
    for name in names:
        script, result = SCRIPTS[name]
        run_as(serial, f'rm -f {relative_dir}/{result}')
        run_as(serial, f'mkdir -p {relative_dir} && cat > {relative_dir}/{script}', stdin=(HERE / script).read_bytes())
        since = shell(serial, "date '+%m-%d %H:%M:%S.000'").strip()
        shell(serial, f'am start -n {RUN_INTENT} -e path {FILES_DIR}/{script}')
        text = None
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline and text is None:
            time.sleep(3)
            out = run_as(serial, f'cat {relative_dir}/{result}')
            if out.strip() and 'No such file' not in out:
                text = out
        if text is None:
            print(f'{name}: FAIL no result file within 180 s')
            failures += 1
            continue
        if name == 'quickjs':
            log = adb(serial, 'logcat', '-d', '-v', 'brief', '-T', since, 'GlobalConsole:D', '*:S', check=False)
            token = text.split('started: ', 1)[-1].strip()
            hits = [line for line in log.splitlines() if token and token in line]
            text += 'logcat: ' + (hits[-1].split(token, 1)[-1].strip() if hits else '(no line)') + '\n'
            text += 'plugin: ' + quickjs_process(serial) + '\n'
        local = out_dir / f'{args.label}-{name}.txt'
        local.write_text(text, encoding='utf-8')
        print(f'{name}: result -> {local}')
        if not privacy_check(name, text, ids):
            failures += 1
        if name == 'abi':
            failures += summarize_abi(text)
        else:
            ok = 'logcat: 42 object' in text
            print(f'  quickjs: {"PASS" if ok else "FAIL"}')
            for line in text.splitlines():
                print(f'  {line[:200]}')
            failures += 0 if ok else 1
        if not args.keep:
            run_as(serial, f'rm -f {relative_dir}/{result} {relative_dir}/{script}')
    if not args.keep:
        run_as(serial, f'rmdir {relative_dir}')
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
