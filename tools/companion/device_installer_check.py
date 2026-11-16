"""Device check of the system installer path of AutoJs6 (docs/companion/ROADMAP.md appendix C Q22 A, companion-host-fixes).

Usage: py -3.12 -I -u tools/companion/device_installer_check.py -s SERIAL COMMAND [options]

  candidates            the apps that take the APK intent of the host (ACTION_VIEW, content://, the APK type) with their
                        system flag and INSTALL_PACKAGES; PASS when exactly one system installer is picked the way
                        PackageInstallRouter.SystemInstaller.pick does
  watch --count N [--timeout S] [--label TEXT]
                        follows the activity starts of the device from now and reports every APK intent the host sends:
                        PASS when it names the package of the system installer and starts it, FAIL when the system
                        chooser (ResolverActivity / ChooserActivity) comes up instead; ends after N such starts or the
                        timeout. A person installs on the device meanwhile (plugin install wizard, Plugin Center
                        "Install from local file", applying a companion pack) and taps the system confirmations

Output: one PASS / FAIL line per check with key values, INFO lines; the exit code is 1 when a check failed. Nothing is
tapped and the log buffer of the device is not cleared (logcat -T from the time of the device).
zh-CN: 宿主系统安装器路径的设备检查 (ROADMAP 附录 C Q22 A). candidates 列出能处理宿主 APK 意图的应用并按 SystemInstaller.pick 的规则选出系统安装器;
watch 从此刻起跟踪活动启动, 宿主发出的每个 APK 意图: 指定了系统安装器的包名并启动它为 PASS, 弹出系统选择 (ResolverActivity / ChooserActivity) 为 FAIL.
期间由人在设备上安装并点按系统确认. 不代点界面, 不清空设备日志.
"""
import argparse
import re
import subprocess
import sys
import time

HOST = 'org.autojs.autojs6'
APK_TYPE = 'application/vnd.android.package-archive'
CHOOSERS = ('ResolverActivity', 'ChooserActivity')
failed = False


def adb(serial, *args):
    return subprocess.run(['adb', '-s', serial, *args], capture_output=True, text=True, encoding='utf-8', errors='replace')


def shell(serial, command):
    return adb(serial, 'shell', command).stdout.replace('\r', '')


def report(ok, name, detail=''):
    global failed
    failed |= not ok
    print('%s %s%s' % ('PASS' if ok else 'FAIL', name, (': ' + detail) if detail else ''))


def candidates(serial):
    """[(package, system, installs)] of the activities that take the intent. zh-CN: 能处理该意图的活动所属应用."""
    listing = shell(serial, 'cmd package query-activities --brief -a android.intent.action.VIEW -c android.intent.category.DEFAULT '
                            '-d content://%s.fileprovider/x/a.apk -t %s' % (HOST, APK_TYPE))
    packages = []
    for line in listing.splitlines():
        m = re.match(r'\s*([A-Za-z0-9_.]+)/', line)
        if m and m.group(1) not in packages:
            packages.append(m.group(1))
    system = set(l.split(':', 1)[1].strip() for l in shell(serial, 'pm list packages -s').splitlines() if l.startswith('package:'))
    result = []
    for p in packages:
        is_system = p in system
        installs = is_system and 'android.permission.INSTALL_PACKAGES: granted=true' in shell(serial, 'dumpsys package %s' % p)
        result.append((p, is_system, installs))
    return result


def pick(found):
    system = [c for c in found if c[1]]
    if len(system) == 1:
        return system[0][0]
    installers = [c for c in system if c[2]]
    return installers[0][0] if len(installers) == 1 else None


def cmd_candidates(args):
    found = candidates(args.serial)
    for p, is_system, installs in found:
        print('INFO candidate %s system=%s installPackages=%s' % (p, is_system, installs))
    chosen = pick(found)
    report(chosen is not None, 'system-installer', '%s of %d candidates' % (chosen, len(found)))
    return chosen


def host_uid(serial):
    m = re.search(r'userId=(\d+)', shell(serial, 'dumpsys package %s' % HOST))
    return m.group(1) if m else None


START = re.compile(r'START u\d+ \{(.*?)\}.*?from uid (\d+)')


def cmd_watch(args):
    serial = args.serial
    chosen = pick(candidates(serial))
    uid = host_uid(serial)
    if not uid:
        report(False, 'host', 'not installed')
        return
    since = shell(serial, "date '+%m-%d %H:%M:%S.000'").strip()
    print('INFO watching from %s (host uid %s, system installer %s)%s; install %d package(s) on the device now'
          % (since, uid, chosen, (' [' + args.label + ']') if args.label else '', args.count))
    seen = []
    deadline = time.time() + args.timeout
    while time.time() < deadline and len(seen) < args.count:
        time.sleep(2)
        log = adb(serial, 'logcat', '-d', '-v', 'brief', '-T', since, '-s', 'ActivityTaskManager:I').stdout
        starts = [m for m in START.finditer(log) if m.group(2) == uid and ('typ=' + APK_TYPE) in m.group(1)]
        for m in starts[len(seen):]:
            seen.append(m.group(1))
            body = m.group(1)
            cmp = re.search(r'cmp=(\S+)', body)
            pkg = re.search(r'pkg=(\S+)', body)
            component = cmp.group(1) if cmp else '?'
            if any(c in component for c in CHOOSERS):
                report(False, 'install-%d' % len(seen), 'system chooser %s' % component)
            else:
                ok = pkg is not None and chosen is not None and pkg.group(1) == chosen and component.startswith(chosen + '/')
                report(ok, 'install-%d' % len(seen), 'pkg=%s cmp=%s' % (pkg.group(1) if pkg else None, component))
    report(len(seen) >= args.count, 'starts', '%d of %d within %d s' % (len(seen), args.count, args.timeout))


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    sub = parser.add_subparsers(dest='command', required=True)
    sub.add_parser('candidates')
    p = sub.add_parser('watch')
    p.add_argument('--count', type=int, required=True)
    p.add_argument('--timeout', type=int, default=600)
    p.add_argument('--label')
    args = parser.parse_args()
    {'candidates': cmd_candidates, 'watch': cmd_watch}[args.command](args)
    sys.exit(1 if failed else 0)


if __name__ == '__main__':
    main()
