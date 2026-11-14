"""plugin-center P4 device checks: the category chips of Plugin Center (roadmap P4.2).

Usage:
  py -3.12 -I tools/plugin-center/p4_category_check.py SERIAL [--build-root DIR] [--no-install] [--shots DIR]

Steps, in order:
  install   host APK for the device ABI and the androidTest APK from --build-root (default: this repository).
            Use a session's own emulator or a test device whose host may be replaced by a debug build.
  tests     PluginCenterCategoryDeviceTest (chips, counts, search, rotation, re-entry, retained and pinned rows,
            pages without chips) plus the list regressions PluginCenterActionPositionDeviceTest and
            PluginCenterPresentationDeviceTest: PASS / FAIL per class, failed test names and the first stack line.
  --shots   also runs PluginCenterCategoryDeviceTest#captureEvidenceScreenshots against the real official index
            (the device needs network), pulls its PNG files and the chip list into DIR and prints the chips.

Builds are not made here (`:app:assembleAppDebug :app:assembleAppDebugAndroidTest`). Prints PASS / FAIL and key
values only.
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
PKG = 'org.autojs.autojs6'
RUNNER = 'org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner'
CATEGORY_TEST = 'org.autojs.autojs.core.plugin.center.PluginCenterCategoryDeviceTest'
TEST_CLASSES = [
    CATEGORY_TEST,
    'org.autojs.autojs.core.plugin.center.PluginCenterActionPositionDeviceTest',
    'org.autojs.autojs.core.plugin.center.PluginCenterPresentationDeviceTest',
]
DEVICE_SHOTS_NAME = 'pc-p4-shots'
DEVICE_SHOTS = f'/sdcard/Android/data/{PKG}/files/{DEVICE_SHOTS_NAME}'


def adb(serial, *args, check=True, timeout=1200):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


def install(serial, root):
    app_dir = root / 'app/build/outputs/apk/app/debug'
    test_apk = root / 'app/build/outputs/apk/androidTest/app/debug/app-app-debug-androidTest.apk'
    abi = shell(serial, 'getprop ro.product.cpu.abi').strip()
    apks = sorted(app_dir.glob(f'autojs6-v*-{abi}.apk')) or sorted(app_dir.glob('autojs6-v*-universal.apk'))
    if not apks:
        raise SystemExit(f'No host APK in {app_dir}')
    for label, apk in (('host', apks[-1]), ('test', test_apk)):
        out = adb(serial, 'install', '-r', '-t', '-d', str(apk), check=False)
        print(f"install {label} ({apk.name}): {'PASS' if 'Success' in out else 'FAIL ' + out.strip()[-200:]}")


def outcomes(out):
    """{test: (PASS / FAIL / ..., first stack line)} from `am instrument -r` output (status code 1 only marks a start)."""
    results, test, stack = {}, None, ''
    for line in out.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: test='):
            test = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS: stack='):
            stack = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: ') and test:
            code = int(line.split(': ', 1)[1])
            if code != 1:
                results[test] = ({0: 'PASS', -1: 'ERROR', -2: 'FAIL', -3: 'IGNORED', -4: 'SKIPPED'}.get(code, str(code)), stack)
            stack = ''
    return results


def instrument(serial, target, *extra):
    # The host must be in the foreground before its Activities start (API 35 freezes cached apps).
    # zh-CN: 启动宿主的 Activity 之前宿主须处于前台 (API 35 会冻结缓存进程).
    shell(serial, f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    return adb(serial, 'shell', 'am', 'instrument', '-w', '-r', *extra, '-e', 'class', target, RUNNER, check=False)


def run_tests(serial):
    failures = 0
    for cls in TEST_CLASSES:
        name = cls.rsplit('.', 1)[-1]
        out = instrument(serial, cls)
        results = outcomes(out)
        passed = sum(1 for result, _ in results.values() if result == 'PASS')
        skipped = sum(1 for result, _ in results.values() if result in ('IGNORED', 'SKIPPED'))
        failed = {test: stack for test, (result, stack) in results.items() if result not in ('PASS', 'IGNORED', 'SKIPPED')}
        if re.search(r'OK \((\d+) tests?\)', out) and not failed:
            print(f'{name}: PASS {passed} tests' + (f' ({skipped} skipped)' if skipped else ''))
            continue
        failures += 1
        print(f"{name}: FAIL passed={passed} failed={','.join(failed) or '-'} processCrashed={'Process crashed' in out}")
        for test, stack in failed.items():
            print(f'    {test}: {(stack or out.strip())[-300:]}')
    return failures


def capture(serial, target_dir):
    shell(serial, f'rm -rf {DEVICE_SHOTS}')
    out = instrument(serial, f'{CATEGORY_TEST}#captureEvidenceScreenshots', '-e', 'pc_category_shots', DEVICE_SHOTS_NAME)
    result, stack = outcomes(out).get('captureEvidenceScreenshots', ('MISSING', ''))
    if result != 'PASS':
        print(f"shots: FAIL {result} {(stack or out.strip())[-300:]}")
        return 1
    target = Path(target_dir)
    target.mkdir(parents=True, exist_ok=True)
    names = [line.strip() for line in shell(serial, f'ls {DEVICE_SHOTS}').splitlines() if line.strip()]
    for name in names:
        adb(serial, 'pull', f'{DEVICE_SHOTS}/{name}', str(target / name))
    shell(serial, f'rm -rf {DEVICE_SHOTS}')
    print(f"shots: PASS {len([n for n in names if n.endswith('.png')])} PNG -> {target}")
    chips = target / 'p4-official-chips.txt'
    if chips.exists():
        print('    chips (official library, script runtimes chosen): ' + ', '.join(
            f"{category}={count}{'*' if selected == 'true' else ''}"
            for category, count, selected in (line.split('\t') for line in chips.read_text(encoding='utf-8').splitlines() if line)))
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--build-root', default=str(REPO))
    parser.add_argument('--no-install', action='store_true')
    parser.add_argument('--shots')
    args = parser.parse_args()
    if not args.no_install:
        install(args.serial, Path(args.build_root))
    failures = run_tests(args.serial)
    if args.shots:
        failures += capture(args.serial, args.shots)
    print(f"overall: {'PASS' if failures == 0 else 'FAIL'}")
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
