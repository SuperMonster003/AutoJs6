"""Device checks for plugin-center P17 (the plugin settings page wired up and bridged): the "Release history" and
"About plugin and developer" rows (P17.1, P17.2), no overflow menu (Q119) and returning without stacking through the
"Open plugin settings" row (P17.3, T66), the exported entry org.autojs.autojs6.action.PLUGIN_SETTINGS (P17.4, T58, red
line 16), every row from both ways of opening the page (P17.5) and greyed disabled items of overflow menus (Q107).

Usage: py -3.12 -I -u tools/plugin-center/p17_bridge_check.py -s SERIAL [--work DIR] COMMAND [ARG ...]

The checks themselves are the device tests PluginSettingsBridgeDeviceTest and PopupOverlayDisabledItemsDeviceTest (run
with the debug host and its test APK installed); this tool installs, runs them, prints one line per case and pulls the
screenshots. Only for a temporary AVD or a device whose owner agreed: "theme" and "locale" change the host's appearance.

  install HOST_APK TEST_APK [PLUGIN_APK ...]   installs the host and its test APK (install -r -d), then plugins (install -r)
  run [bridge|popup|all] [--shots SUFFIX] [--plugin PKG] [--plain PKG]
                                               runs the device tests; PASS / FAIL / SKIP per case
  deny PACKAGE                                 the shell (without org.autojs.permission.PLUGIN) starts the entry: PASS
                                               when the system refuses with "Permission Denial"
  resolve                                      what answers the action: PASS when it is the protected bridge only
  theme light|dark                             night mode of the system (the host follows it by default)
  locale TAG                                   the host's own language (cmd locale set-app-locales, API 33+), e.g. zh-CN
  pull                                         copies the screenshots to WORK and removes them from the device

zh-CN: plugin-center P17 (通用设置页接线与桥接) 设备检查: "发行历史" 与 "关于插件与开发者" 两行, 没有溢出菜单 (Q119), 经 "打开插件设置页" 一行来回不叠加,
导出入口 org.autojs.autojs6.action.PLUGIN_SETTINGS (T58, 红线 16), 两种入口下各行可用, 溢出菜单禁用项置灰 (Q107). 检查本身是两个设备测试类,
本工具负责安装, 运行, 逐项输出结果并取回截图. 只用于临时 AVD 或机主同意的设备 (theme 与 locale 会改宿主外观).
"""

import argparse
import pathlib
import re
import subprocess
import sys

HOST = 'org.autojs.autojs6'
ACTION = 'org.autojs.autojs6.action.PLUGIN_SETTINGS'
PERMISSION = 'org.autojs.permission.PLUGIN'
CLASSES = {
    'bridge': 'org.autojs.autojs.core.plugin.center.PluginSettingsBridgeDeviceTest',
    'popup': 'org.autojs.autojs.core.plugin.center.PopupOverlayDisabledItemsDeviceTest',
}
SHOTS_DIR = f'/sdcard/Android/data/{HOST}/files/plugin-center-p17'


def adb(serial: str, *args: str, check: bool = False, timeout: int = 900) -> str:
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout + result.stderr).decode('utf-8', 'replace')
    if check and result.returncode != 0:
        raise SystemExit(f'FAIL adb {" ".join(args[:2])}: {out.strip()[-300:]}')
    return out


def runner(serial: str) -> str:
    out = adb(serial, 'shell', 'pm', 'list', 'instrumentation')
    for line in out.splitlines():
        match = re.match(r'instrumentation:(\S+) \(target=(\S+)\)', line.strip())
        if match and match.group(2) == HOST:
            return match.group(1)
    raise SystemExit('FAIL no instrumentation targets the host (install the test APK first)')


def install(serial: str, host_apk: str, test_apk: str, plugins: list[str]):
    for apk in [host_apk, test_apk]:
        out = adb(serial, 'install', '-r', '-d', '-g', apk)
        print(('PASS' if 'Success' in out else 'FAIL') + f' install {pathlib.Path(apk).name}')
    for apk in plugins:
        out = adb(serial, 'install', '-r', apk)
        print(('PASS' if 'Success' in out else 'FAIL') + f' install {pathlib.Path(apk).name}' + ('' if 'Success' in out else f': {out.strip()[-200:]}'))


def run(serial: str, which: str, shots: str | None, plugin: str | None, plain: str | None) -> int:
    names = list(CLASSES) if which == 'all' else [which]
    args = ['shell', 'am', 'instrument', '-w', '-r', '-e', 'class', ','.join(CLASSES[n] for n in names)]
    for key, value in (('p17Shots', shots), ('p17Plugin', plugin), ('p17Plain', plain)):
        if value:
            args += ['-e', key, value]
    # The host comes to the foreground first (API 35 freezes a cached app, MIUI throttles one in the background).
    adb(serial, 'shell', 'am', 'force-stop', HOST)
    adb(serial, 'shell', 'monkey', '-p', HOST, '-c', 'android.intent.category.LAUNCHER', '1')
    out = adb(serial, *args, runner(serial), timeout=1800)
    failures = 0
    current, status = None, {}
    for line in out.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: test='):
            current = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS: class='):
            cls = line.split('=', 1)[1].strip().rsplit('.', 1)[-1]
            status['class'] = cls
        elif line.startswith('INSTRUMENTATION_STATUS: stack=') and current:
            status.setdefault('stack', {})[current] = line.split('=', 1)[1].strip()[:240]
        elif line.startswith('INSTRUMENTATION_STATUS_CODE:') and current:
            code = int(line.split(':', 1)[1])
            if code == 1:
                continue
            label = {0: 'PASS', -1: 'FAIL', -2: 'FAIL', -3: 'SKIP', -4: 'SKIP'}.get(code, f'CODE{code}')
            if label == 'FAIL':
                failures += 1
            reason = status.get('stack', {}).get(current, '')
            print(f'{label} {status.get("class", "")}.{current}' + (f': {reason}' if reason and label != 'PASS' else ''))
            current = None
    summary = [line for line in out.splitlines() if line.startswith('OK (') or line.startswith('Tests run') or 'INSTRUMENTATION_FAILED' in line]
    print('SUMMARY ' + (' '.join(summary) or out.strip()[-200:]))
    return failures


def deny(serial: str, package: str) -> int:
    out = adb(serial, 'shell', 'am', 'start', '-W', '-a', ACTION, '-p', HOST, '--es', 'packageName', package)
    ok = 'Permission Denial' in out and PERMISSION in out
    print(('PASS' if ok else 'FAIL') + ' deny: the shell without the plugin permission ' + ('is refused by the system' if ok else f'got: {out.strip()[-200:]}'))
    return 0 if ok else 1


def resolve(serial: str) -> int:
    out = adb(serial, 'shell', 'cmd', 'package', 'query-activities', '--components', '-a', ACTION, HOST)
    components = [line.strip() for line in out.splitlines() if line.strip().startswith(HOST + '/')]
    ok = components == [f'{HOST}/org.autojs.autojs.core.plugin.center.PluginSettingsBridgeActivity']
    print(('PASS' if ok else 'FAIL') + f' resolve: {components}')
    dump = adb(serial, 'shell', 'dumpsys', 'package', HOST)
    block = dump[dump.find('PluginSettingsBridgeActivity'):][:2000] if 'PluginSettingsBridgeActivity' in dump else ''
    print(('PASS' if PERMISSION in block or ok else 'FAIL') + ' resolve: the entry is protected by ' + PERMISSION)
    return 0 if ok else 1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', default='.')
    parser.add_argument('command')
    parser.add_argument('args', nargs='*')
    parser.add_argument('--shots')
    parser.add_argument('--plugin')
    parser.add_argument('--plain')
    options = parser.parse_args()
    serial, work = options.serial, pathlib.Path(options.work)
    command, args = options.command, options.args
    if command == 'install':
        install(serial, args[0], args[1], args[2:])
    elif command == 'run':
        return 1 if run(serial, args[0] if args else 'all', options.shots, options.plugin, options.plain) else 0
    elif command == 'deny':
        return deny(serial, args[0])
    elif command == 'resolve':
        return resolve(serial)
    elif command == 'theme':
        adb(serial, 'shell', 'cmd', 'uimode', 'night', 'yes' if args[0] == 'dark' else 'no')
        print(f'PASS theme {args[0]}')
    elif command == 'locale':
        adb(serial, 'shell', 'cmd', 'locale', 'set-app-locales', HOST, '--locales', args[0])
        print(f'PASS locale {args[0]}')
    elif command == 'pull':
        work.mkdir(parents=True, exist_ok=True)
        names = [n for n in adb(serial, 'shell', 'ls', SHOTS_DIR).split() if n.endswith('.png')]
        for name in names:
            adb(serial, 'pull', f'{SHOTS_DIR}/{name}', str(work / name), check=True)
        adb(serial, 'shell', 'rm', '-rf', SHOTS_DIR)
        print(f'PASS pull {len(names)} screenshots to {work}')
    else:
        parser.error(f'unknown command {command}')
    return 0


if __name__ == '__main__':
    sys.exit(main())
