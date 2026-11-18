"""Device checks for plugin-center P23 (the "Deferred plugins" page, roadmap section 8): the menu item, the page, the
details, the empty state and an older cache (PluginCenterDeferredPageDeviceTest), the list regressions of the classes
the page touches, and screenshots in several languages, themes and screen sizes.

Usage:
  py -3.12 -I -u tools/plugin-center/pc_deferred_check.py SERIAL [--build-root DIR] [--no-install] [--no-tests]
      [--shots DIR [--matrix SPEC]]

Steps, in order:
  install   host APK for the device ABI and the androidTest APK from --build-root (default: this repository).
  tests     PluginCenterDeferredPageDeviceTest, then the regressions of the rows, the list page, the icon gestures and
            the information dialog: PASS / FAIL per class, failed test names and the first stack line.
  --shots   runs PluginCenterDeferredPageDeviceTest#captureEvidenceScreenshots once per entry of --matrix and pulls the
            PNG files into DIR as <locale>-<theme>-<form>-<shot>.png (menu, page, page-installed, details, menu-empty,
            page-empty). SPEC is a comma-separated list of LOCALE:light|dark:phone|tablet, default
            zh-CN:light:phone,zh-CN:dark:phone,zh-CN:light:tablet,en-US:light:phone,en-US:dark:phone,en-US:dark:tablet.
            Changes the system language (adb root, restarts the framework), the night mode and the size of the screen
            (tablet: wm size 1800x2880, density 320), and puts them back afterwards: only for a session's own emulator.

The index of the tests is the asset pc-deferred/index.json of the androidTest APK; the tests write it as the cache of
the host and put the cache found before back. Builds are not made here (`:app:assembleAppDebug
:app:assembleAppDebugAndroidTest`). Prints PASS / FAIL and key values only.

zh-CN: plugin-center P23 ("暂缓的插件" 页面, 路线图第 8 节) 设备检查: 菜单项, 页面, 详情, 空状态与旧缓存 (PluginCenterDeferredPageDeviceTest),
页面涉及的类的列表回归, 以及多种语言, 主题与屏幕尺寸的截图. --shots 会改系统语言 (adb root, 重启框架), 夜间模式与屏幕尺寸, 结束后改回, 只用于
会话自建的模拟器. 测试用的索引是 androidTest APK 的资源 pc-deferred/index.json, 测试把它写为宿主的缓存, 结束后放回原有缓存. 不在这里构建. 只输出
PASS / FAIL 与关键数值.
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
DEFERRED_TEST = PREFIX + 'PluginCenterDeferredPageDeviceTest'
TEST_CLASSES = [
    DEFERRED_TEST,
    PREFIX + 'PluginCenterActionPositionDeviceTest',
    PREFIX + 'PluginCenterPresentationDeviceTest',
    PREFIX + 'PluginCenterRowStateDeviceTest',
    PREFIX + 'PluginCenterCategoryDeviceTest',
    PREFIX + 'PluginIconGestureDeviceTest',
    PREFIX + 'PluginInfoDialogIconDeviceTest',
]
DEFAULT_MATRIX = 'zh-CN:light:phone,zh-CN:dark:phone,zh-CN:light:tablet,en-US:light:phone,en-US:dark:phone,en-US:dark:tablet'
TABLET = ('1800x2880', '320')
DEVICE_SHOTS_NAME = 'pc-deferred-shots'
DEVICE_SHOTS = f'/sdcard/Android/data/{PKG}/files/{DEVICE_SHOTS_NAME}'


def run_tests(serial):
    failures = 0
    for cls in TEST_CLASSES:
        name = cls.rsplit('.', 1)[-1]
        out = p4.instrument(serial, cls)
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
            print(f'    {test}: {(stack or out.strip())[-300:]}')
    return failures


def set_locale(serial, tag):
    if p4.shell(serial, 'getprop persist.sys.locale').strip() == tag:
        return
    p4.adb(serial, 'root', check=False)
    time.sleep(2)
    p4.adb(serial, 'wait-for-device')
    p4.shell(serial, f'setprop persist.sys.locale {tag}')
    p4.shell(serial, 'setprop ctl.restart zygote')
    time.sleep(8)
    deadline = time.time() + 180
    while time.time() < deadline and p4.shell(serial, 'getprop sys.boot_completed').strip() != '1':
        time.sleep(2)
    time.sleep(8)


def set_size(serial, form):
    if form == 'tablet':
        p4.shell(serial, f'wm size {TABLET[0]}')
        p4.shell(serial, f'wm density {TABLET[1]}')
    else:
        p4.shell(serial, 'wm size reset')
        p4.shell(serial, 'wm density reset')
    time.sleep(2)


def capture(serial, target_dir, matrix):
    target = Path(target_dir)
    target.mkdir(parents=True, exist_ok=True)
    original_locale = p4.shell(serial, 'getprop persist.sys.locale').strip()
    original_night = p4.shell(serial, 'cmd uimode night').strip()
    failures = 0
    try:
        for spec in matrix:
            locale, theme, form = spec.split(':')
            tag = f"{locale.split('-')[0]}-{theme}-{form}"
            set_locale(serial, locale)
            p4.shell(serial, f"cmd uimode night {'yes' if theme == 'dark' else 'no'}")
            set_size(serial, form)
            p4.shell(serial, f'rm -rf {DEVICE_SHOTS}')
            out = p4.instrument(serial, f'{DEFERRED_TEST}#captureEvidenceScreenshots',
                                '-e', 'pc_deferred_shots', DEVICE_SHOTS_NAME, '-e', 'pc_deferred_tag', tag)
            result, stack = p4.outcomes(out).get('captureEvidenceScreenshots', ('MISSING', ''))
            names = [line.strip() for line in p4.shell(serial, f'ls {DEVICE_SHOTS}').splitlines() if line.strip().endswith('.png')]
            for name in names:
                p4.adb(serial, 'pull', f'{DEVICE_SHOTS}/{name}', str(target / name))
            p4.shell(serial, f'rm -rf {DEVICE_SHOTS}')
            if result != 'PASS':
                failures += 1
                print(f"shots {tag}: FAIL {result} {(stack or out.strip())[-300:]}")
            else:
                print(f'shots {tag}: PASS {len(names)} PNG')
    finally:
        set_size(serial, 'phone')
        p4.shell(serial, f"cmd uimode night {'yes' if original_night.endswith('yes') else 'no'}")
        if original_locale:
            set_locale(serial, original_locale)
    print(f'shots: {len(list(target.glob("*.png")))} PNG in {target}')
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--build-root', default=str(REPO))
    parser.add_argument('--no-install', action='store_true')
    parser.add_argument('--no-tests', action='store_true')
    parser.add_argument('--shots')
    parser.add_argument('--matrix', default=DEFAULT_MATRIX)
    args = parser.parse_args()
    if not args.no_install:
        p4.install(args.serial, Path(args.build_root))
    failures = 0 if args.no_tests else run_tests(args.serial)
    if args.shots:
        failures += capture(args.serial, args.shots, [spec.strip() for spec in args.matrix.split(',') if spec.strip()])
    print(f"overall: {'PASS' if failures == 0 else 'FAIL'}")
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
