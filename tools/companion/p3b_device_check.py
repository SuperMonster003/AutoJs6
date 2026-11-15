"""Device check of opening companion packs (docs/companion/ROADMAP.md P3.1, P4.1; companion-p3b-open).

Usage:
  py -3.12 -I tools/companion/p3b_device_check.py -s SERIAL [--package org.autojs.autojs6] [--keep]
      [--only resolve|samples]

Checks, one line each (PASS / FAIL and the key values only):
  resolve  the "Open with" filters of CompanionPackOpenActivity (T11): content and file Uris of an .aj6pack with the
           types a file manager sends (application/octet-stream, application/zip, none, an unknown one) and a plain zip
           list AutoJs6; an image does not.
  samples  the samples of tools/companion/samples (pushed to /sdcard/Download/companion-p3b/) opened through the
           entry with a file Uri: the valid ones reach the overview and pass the integrity check (the newer format with
           its warning), the malformed ones the failure page with their reason, a pack that is no pack and a plain zip
           the note "Not a companion pack". Texts come from values/strings_companion_pack_apply.xml (English: run it
           with the device language set to English). Storage access is granted first (appops / pm grant), because a
           file Uri needs it.
           After closing the note or the page with the back key, no activity of the entry or of the page is left
           (no task residue, P4.1).

The first launch of P4.2 (T12, T28) is checked in two steps around what the maintainer does on the device, and only
with --only (neither runs by default):
  first-launch-prepare  (needs --allow-clear; emulators only unless --allow-real-device) clears the data of the host,
           takes storage access back, pushes valid-full.aj6pack as /sdcard/Download/companion-p3b-first.aj6pack and
           starts the host. The maintainer then taps "Start wizard", runs the permission wizard, grants all files
           access, sees "Companion pack found" and closes it.
  first-launch-verify   the settings layer holds a dismissed key for that file (yes / no, no value is printed), the host
           started again shows nothing of companion packs, and the pushed file is removed unless --keep.

The host must be a build with the companion entry (the check fails at once otherwise). Screen texts are read from
`uiautomator dump` to check them, never to tap anything; pages are closed with the back key. Nothing of the samples is
printed but file names and reason codes. Pushed files are removed at the end unless --keep.
"""
import argparse
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
HOST_ROOT = HERE.parents[1]
SAMPLES = HERE / 'samples'
STRINGS = HOST_ROOT / 'app/src/main/res/values/strings_companion_pack_apply.xml'
REMOTE_DIR = '/sdcard/Download/companion-p3b'
OPEN_ACTIVITY = 'org.autojs.autojs.ui.companion.apply.CompanionPackOpenActivity'
APPLY_ACTIVITY = 'org.autojs.autojs.ui.companion.apply.CompanionPackApplyActivity'

# (sample, expectation): "overview", "newer" (overview with the warning), "not-a-pack", or the failure string name.
CASES = [
    ('valid-full.aj6pack', 'overview'),
    ('valid-minimal.aj6pack', 'overview'),
    ('valid-newer-format.aj6pack', 'newer'),
    ('bad-manifest-not-first.aj6pack', 'not-a-pack'),
    ('bad-not-a-zip.aj6pack', 'not-a-pack'),
    ('bad-truncated.aj6pack', 'companion_pack_failure_incomplete'),
    ('bad-apk-hash.aj6pack', 'companion_pack_failure_damaged'),
    ('bad-invalid-manifest.aj6pack', 'companion_pack_failure_invalid_manifest'),
    ('bad-settings-archive.aj6pack', 'companion_pack_failure_invalid_settings'),
]


class Device:
    def __init__(self, serial):
        self.serial = serial

    def run(self, *args, check=True, timeout=60):
        r = subprocess.run(['adb', '-s', self.serial, *args], capture_output=True, timeout=timeout)
        out = r.stdout.decode('utf-8', 'replace')
        if check and r.returncode != 0:
            raise RuntimeError(f'adb {" ".join(args[:3])} failed: {r.stderr.decode("utf-8", "replace").strip()[:200]}')
        return out

    def shell(self, command, check=True, timeout=60):
        return self.run('shell', command, check=check, timeout=timeout)


def strings():
    root = ET.parse(STRINGS).getroot()
    return {e.get('name'): (e.text or '').replace("\\'", "'").replace('\\"', '"') for e in root.iter('string')}


def screen_texts(dev):
    dev.shell('uiautomator dump /sdcard/companion-p3b-ui.xml', check=False, timeout=30)
    with tempfile.TemporaryDirectory() as tmp:
        local = Path(tmp) / 'ui.xml'
        dev.run('pull', '/sdcard/companion-p3b-ui.xml', str(local), check=False)
        if not local.exists():
            return []
        try:
            root = ET.parse(local).getroot()
        except ET.ParseError:
            return []
        return [n.get('text') for n in root.iter('node') if n.get('text')]


def wait_texts(dev, wanted, seconds=12):
    """The screen texts once one of [wanted] shows (substring), or the last texts after [seconds]."""
    deadline = time.time() + seconds
    texts = []
    while time.time() < deadline:
        texts = screen_texts(dev)
        if any(w in t for w in wanted for t in texts):
            return texts
        time.sleep(1)
    return texts


def tasks_with(dev, package):
    # Only activities still in a task ("Hist #" / "Run #" lines), not the "last paused" or "last no history" records
    # that name a finished entry.
    out = dev.shell('dumpsys activity activities', check=False)
    lines = (line for line in out.splitlines() if re.search(r'\b(?:Hist|Run) #\d+', line))
    return sorted({m for line in lines for m in re.findall(r'(CompanionPack(?:Open|Apply)Activity)', line)})


def check_resolve(dev, package):
    sdk = int(dev.shell('getprop ro.build.version.sdk').strip())
    doc = 'content://com.android.externalstorage.documents/document/primary%3ADownload%2F'
    cases = [
        ('content .aj6pack application/octet-stream', doc + 'my.aj6pack', 'application/octet-stream', True),
        ('content .aj6pack application/zip', doc + 'my.aj6pack', 'application/zip', True),
        ('content .aj6pack without a type', doc + 'my.aj6pack', None, True),
        ('content .aj6pack application/x-unknown', doc + 'my.aj6pack', 'application/x-unknown', True),
        ('content name.with.dots.aj6pack application/x-unknown', doc + 'a.b.c.my.aj6pack', 'application/x-unknown', True),
        ('content plain zip application/zip', doc + 'archive.zip', 'application/zip', True),
        ('file .aj6pack application/octet-stream', 'file:///sdcard/Download/my.aj6pack', 'application/octet-stream', True),
        ('content image image/jpeg', doc + 'photo.jpg', 'image/jpeg', False),
    ]
    ok = True
    for label, uri, mime, expected in cases:
        args = f'-a android.intent.action.VIEW -d "{uri}"' + (f' -t {mime}' if mime else '')
        if sdk < 26 and expected:
            # `cmd package query-activities` of Android 7 misses filters that match by type alone, and `am start -W`
            # waits forever for an entry that ends before it draws: start it and read the resolved component from the
            # START line of ActivityManager (the entry cannot read the made-up document and ends with a toast).
            dev.run('logcat', '-c', check=False)
            dev.shell(f'am start {args}', check=False)
            time.sleep(2)
            out = dev.run('logcat', '-d', '-s', 'ActivityManager:I', check=False)
            out = ' '.join(line for line in out.splitlines() if 'START u0' in line and 'act=android.intent.action.VIEW' in line)
            dev.shell(f'am force-stop {package}', check=False)
        else:
            out = dev.shell(f'cmd package query-activities --brief {args}', check=False)
        listed = OPEN_ACTIVITY in out
        passed = listed == expected
        ok &= passed
        print(f'{"PASS" if passed else "FAIL"} resolve: {label}: AutoJs6 {"listed" if listed else "not listed"}')
    return ok


def grant_storage(dev, package):
    sdk = int(dev.shell('getprop ro.build.version.sdk').strip())
    if sdk >= 30:
        dev.shell(f'appops set {package} MANAGE_EXTERNAL_STORAGE allow', check=False)
    else:
        dev.shell(f'pm grant {package} android.permission.READ_EXTERNAL_STORAGE', check=False)
        dev.shell(f'pm grant {package} android.permission.WRITE_EXTERNAL_STORAGE', check=False)


def check_samples(dev, package, s, residue):
    dev.shell(f'mkdir -p {REMOTE_DIR}')
    for name, _ in CASES:
        dev.run('push', str(SAMPLES / name), f'{REMOTE_DIR}/{name}')
    plain = Path(tempfile.gettempdir()) / 'companion-p3b-plain.zip'
    import zipfile
    with zipfile.ZipFile(plain, 'w') as z:
        z.writestr('readme.txt', 'a plain zip, not a companion pack')
    dev.run('push', str(plain), f'{REMOTE_DIR}/plain.zip')
    plain.unlink(missing_ok=True)
    grant_storage(dev, package)

    passed_all = True
    cases = CASES + [('plain.zip', 'not-a-pack')]
    for name, expect in cases:
        dev.shell(f'am force-stop {package}', check=False)
        mime = 'application/zip' if name.endswith('.zip') else 'application/octet-stream'
        dev.shell(f'am start -W -a android.intent.action.VIEW -d file://{REMOTE_DIR}/{name} -t {mime} -n {package}/{OPEN_ACTIVITY}', check=False)
        if expect in ('overview', 'newer'):
            texts = wait_texts(dev, [s['companion_pack_check_passed']] + [t for t in [s['companion_pack_failure_title']]], seconds=20)
            ok = any(s['companion_pack_check_passed'] in t for t in texts)
            if expect == 'newer':
                newer = s['companion_pack_warning_newer_format'].split('%1$d')[0]
                ok &= any(newer in t for t in texts)
            if name == 'valid-minimal.aj6pack':
                ok &= any(s['companion_pack_empty'] in t for t in texts)
            detail = 'overview checked' if ok else 'texts: ' + ' | '.join(texts[:6])
        elif expect == 'not-a-pack':
            texts = wait_texts(dev, [s['companion_pack_not_a_pack_title']])
            ok = any(s['companion_pack_not_a_pack_title'] in t for t in texts) and not any(s['companion_pack_check_running'].split('...')[0] in t for t in texts)
            detail = 'note "Not a companion pack"' if ok else 'texts: ' + ' | '.join(texts[:6])
        else:
            texts = wait_texts(dev, [s['companion_pack_failure_title']], seconds=20)
            ok = any(s['companion_pack_failure_title'] in t for t in texts) and any(s[expect] in t for t in texts)
            detail = f'failure page, {expect.removeprefix("companion_pack_failure_")}' if ok else 'texts: ' + ' | '.join(texts[:6])
        dev.shell('input keyevent KEYCODE_BACK', check=False)
        time.sleep(1.5)
        left = tasks_with(dev, package) if residue else []
        if residue and left:
            dev.shell('input keyevent KEYCODE_BACK', check=False)
            time.sleep(1.5)
            left = tasks_with(dev, package)
        ok &= not left
        if left:
            detail += f'; left after back: {", ".join(left)}'
        passed_all &= ok
        print(f'{"PASS" if ok else "FAIL"} open {name}: {detail}')
    return passed_all


FIRST_LAUNCH_FILE = '/sdcard/Download/companion-p3b-first.aj6pack'
DISMISSED_KEY = 'key_$_companion_pack_dismissed'


def launch(dev, package):
    # Debug builds list a second launcher activity (the Leaks app of LeakCanary): take the one of AutoJs6.
    out = dev.shell(f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {package}', check=False)
    components = [line.strip() for line in out.splitlines() if line.strip().startswith(package + '/')]
    component = next((c for c in components if '/leakcanary.' not in c), None)
    if component is None:
        raise RuntimeError('no launcher activity of the host')
    dev.shell(f'am start -n {component}', check=False)


def prepare_first_launch(dev, package, serial, allow_clear, allow_real_device):
    if not allow_clear:
        print('FAIL first-launch-prepare: clearing the data of the host needs --allow-clear')
        return False
    if not serial.startswith('emulator-') and not allow_real_device:
        print('FAIL first-launch-prepare: not an emulator (ask the maintainer, then pass --allow-real-device)')
        return False
    dev.shell(f'am force-stop {package}', check=False)
    cleared = 'Success' in dev.shell(f'pm clear {package}', check=False)
    sdk = int(dev.shell('getprop ro.build.version.sdk').strip())
    if sdk >= 30:
        dev.shell(f'appops set {package} MANAGE_EXTERNAL_STORAGE default', check=False)
        storage = dev.shell(f'appops get {package} MANAGE_EXTERNAL_STORAGE', check=False)
        revoked = 'allow' not in storage
    else:
        for permission in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
            dev.shell(f'pm revoke {package} android.permission.{permission}', check=False)
        revoked = 'WRITE_EXTERNAL_STORAGE: granted=true' not in dev.shell(f'dumpsys package {package}', check=False)
    dev.run('push', str(SAMPLES / 'valid-full.aj6pack'), FIRST_LAUNCH_FILE)
    pushed = FIRST_LAUNCH_FILE.rsplit('/', 1)[1] in dev.shell('ls /sdcard/Download', check=False)
    launch(dev, package)
    ok = cleared and revoked and pushed
    print(f'{"PASS" if ok else "FAIL"} first-launch-prepare: data cleared {cleared}, storage access taken back {revoked}, sample in Download {pushed}; host started')
    return ok


def default_preferences(dev, package):
    names = dev.shell(f'run-as {package} ls shared_prefs', check=False).split()
    name = f'{package}_preferences.xml'
    return dev.shell(f'run-as {package} cat shared_prefs/{name}', check=False) if name in names else ''


def verify_first_launch(dev, package, s, keep):
    prefs = default_preferences(dev, package)
    entry = re.search(r'<string name="' + re.escape(DISMISSED_KEY) + r'">(.*?)</string>', prefs, re.S)
    marker = '/Download/' + FIRST_LAUNCH_FILE.rsplit('/', 1)[1] + '|'
    dismissed = entry is not None and marker in entry.group(1)
    print(f'{"PASS" if dismissed else "FAIL"} first-launch-verify: dismissed key {"holds" if dismissed else "does not hold"} the sample')

    dev.shell(f'am force-stop {package}', check=False)
    launch(dev, package)
    time.sleep(8)
    texts = screen_texts(dev)
    names = ['companion_pack_found_title', 'companion_pack_apply_title']
    welcome = s['companion_pack_found_welcome'].split('%1$s')[0].strip()
    shown = [n for n in names if any(s[n] in t for t in texts)] + (['companion_pack_found_welcome'] if welcome and any(welcome in t for t in texts) else [])
    quiet = bool(texts) and not shown
    detail = 'no companion pack prompt' if quiet else ('no screen texts' if not texts else 'shown: ' + ', '.join(shown))
    print(f'{"PASS" if quiet else "FAIL"} first-launch-verify: host started again: {detail}')
    if not keep:
        dev.shell(f'rm -f {FIRST_LAUNCH_FILE} /sdcard/companion-p3b-ui.xml', check=False)
    return dismissed and quiet


def main():
    p = argparse.ArgumentParser()
    p.add_argument('-s', '--serial', required=True)
    p.add_argument('--package', default='org.autojs.autojs6')
    p.add_argument('--only', choices=['resolve', 'samples', 'first-launch-prepare', 'first-launch-verify'])
    p.add_argument('--keep', action='store_true')
    p.add_argument('--allow-clear', action='store_true', help='first-launch-prepare: clear the data of the host')
    p.add_argument('--allow-real-device', action='store_true', help='first-launch-prepare: allow a device that is not an emulator')
    args = p.parse_args()
    dev = Device(args.serial)
    sdk = dev.shell('getprop ro.build.version.sdk').strip()
    version = re.search(r'versionCode=(\d+)', dev.shell(f'dumpsys package {args.package}', check=False))
    updated = re.search(r'lastUpdateTime=([0-9-]+ [0-9:]+)', dev.shell(f'dumpsys package {args.package}', check=False))
    print(f'device {args.serial}: API {sdk}; {args.package} versionCode {version.group(1) if version else "-"}, updated {updated.group(1) if updated else "-"}')
    if OPEN_ACTIVITY not in dev.shell(f'dumpsys package {args.package}', check=False):
        print('FAIL host: the installed AutoJs6 has no companion entry (install the build under test first)')
        return 1
    s = strings()
    if args.only == 'first-launch-prepare':
        ok = prepare_first_launch(dev, args.package, args.serial, args.allow_clear, args.allow_real_device)
        print(f'p3b first launch prepare: {"PASS" if ok else "FAIL"}')
        return 0 if ok else 1
    if args.only == 'first-launch-verify':
        ok = verify_first_launch(dev, args.package, s, args.keep)
        print(f'p3b first launch verify: {"PASS" if ok else "FAIL"}')
        return 0 if ok else 1
    ok = True
    try:
        if args.only in (None, 'resolve'):
            ok &= check_resolve(dev, args.package)
        if args.only in (None, 'samples'):
            ok &= check_samples(dev, args.package, s, residue=True)
    finally:
        if not args.keep:
            dev.shell(f'rm -rf {REMOTE_DIR} /sdcard/companion-p3b-ui.xml', check=False)
    print(f'p3b device check: {"PASS" if ok else "FAIL"}')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
