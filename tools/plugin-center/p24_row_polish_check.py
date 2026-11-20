"""Device checks for plugin-center P24 (roadmap section 9: the size of the rings of a row and the plugin lists in columns,
maintainer requests of 2026-11-18): screenshots of the real pages in several languages, themes, column settings and
rotations, and the device test classes of the rows and the columns.

Usage:
  py -3.12 -I -u tools/plugin-center/p24_row_polish_check.py SERIAL [--build-root DIR] [--no-install] COMMAND ...

Commands:
  shots --out DIR [--matrix SPEC] [--pages P] [--columns C] [--rotation port|land] [--kinds K] [--menu] [--label L]
                            PluginCenterRowPolishDeviceTest#captureScreens once per entry of --matrix (comma-separated
                            LOCALE:light|dark, default zh-CN:light,en-US:dark), pulled into DIR as
                            <label>-<lang>-<theme>-<page>.png. --pages: center,official,deferred,tab (default all);
                            --columns auto|1-4 (both orientations); --kinds: the installed kinds of the first rows (U
                            updatable, N new, O off, F enabling failed, P plain; default UNFOU); --restore-locale: put the
                            language back afterwards;
                            --frames N: N shots of each page 150 ms apart (indeterminate rings);
                            --select 1,3,4: also a selection (plugin-center P25: a long press on the cell of the first
                            index, taps on the others), with --select-more: "More" of the selection toolbar open;
                            --menu: also "More" open on the second cell; --no-installed: no row shown as
                            installed (the rows in download states come first). Changes the system language (adb root,
                            restarts the framework), the night mode and the rotation, and puts them back afterwards:
                            only for a session's own emulator.
  tests [CLASS ...]         the device test classes of the rows and the columns (default list below): PASS / FAIL per
                            class with the failed test names and the end of the first stack.
  nightsync [--rounds N]    plugin-center P25.10 (T133): with night mode following the system, switches the system
                            night mode while AutoJs6 is stopped (no, yes, no, ... N rounds, default 5), starts the
                            launcher alias and checks that the stored night flag follows: PASS / FAIL per round. Needs
                            "follow system" on (key_$_auto_night_mode_enabled true); puts the system night mode back.

Builds are not made here (`:app:assembleAppDebug :app:assembleAppDebugAndroidTest`). Prints PASS / FAIL and key values
only.

zh-CN: plugin-center P24 (路线图第 9 节: 行内圆环大小与多列插件列表, 维护者 2026-11-18 的要求) 设备检查: 多种语言, 主题, 列数设置与
旋转方向下的真实页面截图, 以及行与多列的设备测试类. shots 会改系统语言 (adb root, 重启框架), 夜间模式与旋转方向, 结束后改回, 只用于会话自建的模拟器.
nightsync (P25.10, T133): 夜间模式跟随系统时, 在 AutoJs6 停止期间切换系统深浅色后启动, 检查保存的夜间标志是否随之更新.
不在这里构建. 只输出 PASS / FAIL 与关键数值.
"""
import argparse
import importlib.util
import re
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location('p4', HERE / 'p4_category_check.py')
p4 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p4)

REPO = HERE.parents[1]
PKG = p4.PKG
PREFIX = 'org.autojs.autojs.core.plugin.center.'
POLISH_TEST = PREFIX + 'PluginCenterRowPolishDeviceTest'
TEST_CLASSES = [
    POLISH_TEST,
    PREFIX + 'PluginCenterColumnsDeviceTest',
    PREFIX + 'PluginCenterRowStateDeviceTest',
    PREFIX + 'PluginCenterUpdateEntriesDeviceTest',
    PREFIX + 'PluginCenterDeferredPageDeviceTest',
    PREFIX + 'PluginCenterActionPositionDeviceTest',
    PREFIX + 'PluginCenterPresentationDeviceTest',
    PREFIX + 'PluginCenterCategoryDeviceTest',
    PREFIX + 'PluginCenterUpdateAllDeviceTest',
    PREFIX + 'PluginIconGestureDeviceTest',
    PREFIX + 'PluginCenterMultiSelectDeviceTest',
]
EXTERNAL = f'/sdcard/Android/data/{PKG}/files'
DEFAULT_MATRIX = 'zh-CN:light,en-US:dark'


def run_tests(serial, classes):
    failures = 0
    for cls in classes:
        target = cls if '.' in cls else PREFIX + cls
        name = target.rsplit('.', 1)[-1]
        out = p4.instrument(serial, target)
        results = p4.outcomes(out)
        passed = sum(1 for result, _ in results.values() if result == 'PASS')
        skipped = sum(1 for result, _ in results.values() if result in ('IGNORED', 'SKIPPED'))
        failed = {test: stack for test, (result, stack) in results.items() if result not in ('PASS', 'IGNORED', 'SKIPPED')}
        if re.search(r'OK \((\d+) tests?\)', out) and not failed:
            print(f'{name}: PASS {passed} tests' + (f' ({skipped} skipped)' if skipped else ''))
            continue
        failures += 1
        print(f"{name}: FAIL passed={passed} failed={','.join(failed) or '-'} processCrashed={'Process crashed' in out}")
        for test, stack in failed.items():
            print(f'    {test}: {(stack or out.strip())[-400:]}')
    return failures


LAUNCHER_ALIAS = 'org.autojs.autojs.launcher.AdaptiveIconAlias'
PREFS_FILE = f'shared_prefs/{PKG}_preferences.xml'


def stored_bool(serial, key):
    xml = p4.shell(serial, f'run-as {PKG} cat {PREFS_FILE}')
    match = re.search(r'name="' + re.escape(key) + r'" value="(true|false)"', xml)
    return match.group(1) if match else None


def cmd_nightsync(args):
    # An explicit component: a debug build has a second launcher activity (LeakCanary), which "monkey -c LAUNCHER"
    # may pick instead of AutoJs6 (plugin-center P25.10).
    # zh-CN: 显式指定组件: debug 包还有第二个启动器活动 (LeakCanary), "monkey -c LAUNCHER" 可能选中它 (plugin-center P25.10).
    serial = args.serial
    auto = stored_bool(serial, 'key_$_auto_night_mode_enabled')
    original = p4.shell(serial, 'cmd uimode night').strip()
    print(f'nightsync: follow system={auto} system night before: {original}')
    if auto != 'true':
        print('nightsync: FAIL night mode does not follow the system')
        return 1
    failures = 0
    try:
        for index in range(args.rounds):
            mode = 'yes' if index % 2 else 'no'
            p4.shell(serial, f'am force-stop {PKG}')
            p4.shell(serial, f'cmd uimode night {mode}')
            time.sleep(3)
            p4.shell(serial, f'am start -W -n {PKG}/{LAUNCHER_ALIAS}')
            time.sleep(8)
            want = 'true' if mode == 'yes' else 'false'
            got = stored_bool(serial, 'key_$_night_mode_enabled')
            verdict = 'PASS' if got == want else 'FAIL'
            failures += verdict == 'FAIL'
            print(f'nightsync: round {index + 1} system night {mode} -> stored {got} (want {want}): {verdict}')
    finally:
        p4.shell(serial, f'am force-stop {PKG}')
        p4.shell(serial, f"cmd uimode night {'yes' if original.endswith('yes') else 'no'}")
    return failures


def set_locale(serial, tag):
    if p4.shell(serial, 'getprop persist.sys.locale').strip() == tag:
        return
    p4.adb(serial, 'root', check=False)
    time.sleep(2)
    p4.adb(serial, 'wait-for-device')
    p4.shell(serial, f'setprop persist.sys.locale {tag}')
    # sys.boot_completed survives a zygote restart: clear it first, so the wait below sees the new framework.
    # zh-CN: sys.boot_completed 在 zygote 重启后仍为 1: 先清除, 下面的等待才能等到新的框架.
    p4.shell(serial, 'setprop sys.boot_completed 0')
    p4.shell(serial, 'setprop ctl.restart zygote')
    time.sleep(8)
    wait_framework(serial)
    time.sleep(10)


def wait_framework(serial, timeout=180):
    deadline = time.time() + timeout
    while time.time() < deadline:
        if p4.shell(serial, 'getprop sys.boot_completed').strip() == '1' and 'package:' in p4.shell(serial, 'pm path android'):
            return
        time.sleep(2)


def set_rotation(serial, which):
    # Rotation settings do not turn every emulator; a display wider than high does (landscape configuration).
    # zh-CN: 旋转设置并不能转动每个模拟器; 把显示尺寸改为宽大于高可以 (横屏配置).
    p4.shell(serial, 'settings put system accelerometer_rotation 0')
    p4.shell(serial, 'settings put system user_rotation 0')
    if which == 'land':
        size = re.search(r'Physical size: (\d+)x(\d+)', p4.shell(serial, 'wm size'))
        if size:
            width, height = sorted(map(int, size.groups()))
            p4.shell(serial, f'wm size {height}x{width}')
    else:
        p4.shell(serial, 'wm size reset')
    time.sleep(3)


def pull_dir(serial, device_dir, target):
    target.mkdir(parents=True, exist_ok=True)
    names = [line.strip() for line in p4.shell(serial, f'ls {device_dir}').splitlines() if line.strip().endswith(('.png', '.txt'))]
    for name in names:
        p4.adb(serial, 'pull', f'{device_dir}/{name}', str(target / name))
    return names


def cmd_shots(args):
    target = Path(args.out)
    target.mkdir(parents=True, exist_ok=True)
    original_locale = p4.shell(args.serial, 'getprop persist.sys.locale').strip()
    original_night = p4.shell(args.serial, 'cmd uimode night').strip()
    failures = 0
    name = 'rp-shots'
    device_dir = f'{EXTERNAL}/{name}'
    try:
        set_rotation(args.serial, args.rotation)
        for spec in args.matrix.split(','):
            locale, theme = spec.split(':')
            tag = f"{args.label}-{locale.split('-')[0]}-{theme}"
            set_locale(args.serial, locale)
            p4.shell(args.serial, f"cmd uimode night {'yes' if theme == 'dark' else 'no'}")
            set_rotation(args.serial, args.rotation)
            # A screen left off after the framework restarted gives no screenshot. zh-CN: 框架重启后屏幕未点亮时截图为空.
            p4.shell(args.serial, 'input keyevent KEYCODE_WAKEUP')
            p4.shell(args.serial, 'wm dismiss-keyguard')
            time.sleep(2)
            extra = ['-e', 'rpShots', name, '-e', 'rpTag', tag, '-e', 'rpPages', args.pages, '-e', 'rpColumns', args.columns]
            if args.menu:
                extra += ['-e', 'rpMenu', '1']
            if args.no_installed:
                extra += ['-e', 'rpInstalled', '0']
            if args.kinds:
                extra += ['-e', 'rpKinds', args.kinds]
            if args.frames > 1:
                extra += ['-e', 'rpFrames', str(args.frames)]
            if args.select:
                extra += ['-e', 'rpSelect', args.select]
                if args.select_more:
                    extra += ['-e', 'rpSelMore', '1']
            p4.shell(args.serial, f'rm -rf {device_dir}')
            out = p4.instrument(args.serial, f'{POLISH_TEST}#captureScreens', *extra)
            result, stack = p4.outcomes(out).get('captureScreens', ('MISSING', ''))
            if result == 'MISSING' and 'commandError' in out:
                # The framework was not fully up yet (a loaded machine): wait and try once more.
                # zh-CN: 框架尚未完全启动 (机器负载高时): 等待后再试一次.
                time.sleep(20)
                wait_framework(args.serial)
                p4.shell(args.serial, f'rm -rf {device_dir}')
                out = p4.instrument(args.serial, f'{POLISH_TEST}#captureScreens', *extra)
                result, stack = p4.outcomes(out).get('captureScreens', ('MISSING', ''))
            names = pull_dir(args.serial, device_dir, target)
            p4.shell(args.serial, f'rm -rf {device_dir}')
            if result != 'PASS':
                failures += 1
                print(f"shots {tag}: FAIL {result} {(stack or out.strip())[-400:]}")
            else:
                print(f"shots {tag}: PASS {len([n for n in names if n.endswith('.png')])} PNG")
    finally:
        set_rotation(args.serial, 'port')
        p4.shell(args.serial, f"cmd uimode night {'yes' if original_night.endswith('yes') else 'no'}")
        if original_locale and args.restore_locale:
            set_locale(args.serial, original_locale)
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--build-root', default=str(REPO))
    parser.add_argument('--no-install', action='store_true')
    sub = parser.add_subparsers(dest='command', required=True)
    shots = sub.add_parser('shots')
    shots.add_argument('--out', required=True)
    shots.add_argument('--matrix', default=DEFAULT_MATRIX)
    shots.add_argument('--pages', default='center,official,deferred,tab')
    shots.add_argument('--columns', default='auto')
    shots.add_argument('--rotation', default='port', choices=['port', 'land'])
    shots.add_argument('--menu', action='store_true')
    shots.add_argument('--no-installed', action='store_true')
    shots.add_argument('--restore-locale', action='store_true')
    shots.add_argument('--frames', type=int, default=1)
    shots.add_argument('--kinds', help='installed kinds of the first rows: U updatable, N new, O off, F enabling failed, P plain')
    shots.add_argument('--label', default='rp')
    shots.add_argument('--select', help='cells of a selection: the first is long-pressed, the others tapped (plugin-center P25)')
    shots.add_argument('--select-more', action='store_true')
    tests = sub.add_parser('tests')
    tests.add_argument('classes', nargs='*')
    nightsync = sub.add_parser('nightsync')
    nightsync.add_argument('--rounds', type=int, default=5)
    args = parser.parse_args()
    if not args.no_install:
        p4.install(args.serial, Path(args.build_root))
    if args.command == 'shots':
        return 1 if cmd_shots(args) else 0
    if args.command == 'nightsync':
        return 1 if cmd_nightsync(args) else 0
    return 1 if run_tests(args.serial, args.classes or TEST_CLASSES) else 0


if __name__ == '__main__':
    sys.exit(main())
