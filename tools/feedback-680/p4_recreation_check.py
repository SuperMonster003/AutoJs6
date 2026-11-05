"""feedback-680 P4 device checks: the editor and the log page come back intact after the activity is recreated from
saved state, and what a return after a background process death looks like.

Usage:
  py -3.12 -I tools/feedback-680/p4_recreation_check.py SERIAL [--build-root DIR] [--no-install]
      [--backup DIR] [--restore DIR] [--skip-tests]
      [--round-trip] [--background-minutes N] [--kill none|am|signal|pressure] [--dont-keep-activities CODE]
      [--recents-code CODE]
      [--type-edit] [--seed-log N] [--expect-restored] [--file-chars N] [--watch-package PKG ...] [--out DIR]

Steps, in order:
  --backup DIR    pull the installed host APK(s) into DIR and record their md5 before anything is installed.
  install         host APK for the device ABI and the androidTest APK from --build-root (default: this repository).
  tests           EditorRecreationDeviceTest and LogActivityStateRestoreDeviceTest, PASS / FAIL per class and the
                  saved state sizes that EditorRecreationDeviceTest logs (tag P4Recreation).
  --round-trip    open a script in the editor (EditIntentActivity) and the log page, leave through the home screen,
                  stay in the background for N minutes (trim memory every 5 minutes, the screen kept on), then end the host process
                  (--kill am, the default: `am kill`, the background kill the system also uses when memory runs low;
                  signal: kill -9 through run-as, debug host only, not allowed on every device; pressure: fill memory from the shell until
                  the low memory killer ends the host, then free it), return to each task and record: process
                  restarted, activity records kept, saved state size, time until resumed, screen brightness spread
                  (a black page has almost none), crashes / ANRs, and LMK / am_proc_died lines (excerpt in --out).
                  --dont-keep-activities CODE turns on "Don't keep activities" for the round trip through
                  `service call activity CODE` (TRANSACTION_setAlwaysFinish of the device: 36 on API 31 (XQ-AT72) and API 33).
                  Each task comes back the way a tap on its recents card brings it back, through
                  `service call activity_task CODE i32 TASK i32 0` (startActivityFromRecents: 12 on API 31, 14 on API 33;
                  --recents-code for other levels). Screen pinning is not used: leaving it locks a device that asks for
                  its credential before unpinning. A locked device stops the run (the maintainer unlocks it).
                  --seed-log N runs a script that prints N console entries before the log page opens (before P4.4 the
                  console lived in memory only, so this shows what the page keeps after the process dies).
                  --expect-restored (P4.4, with --seed-log): back on the log page, read its visible texts (uiautomator
                  dump, read only) and require seed lines and the "restored" notice; also prints the size of the
                  kept file (cache/console/entries.bin) before the death.
                  --file-chars N makes the opened script at least N chars long (default 200 lines).
  --restore DIR   install the APK(s) backed up in DIR again and check that the installed md5 matches.

Builds are not made here. Screenshots and the complete logcat stay in --out (default build/feedback-680/p4) and are
not meant to be committed. Prints PASS / FAIL and key values only.
"""
import argparse
import hashlib
import html
import json
import re
import statistics
import struct
import subprocess
import sys
import time
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
PKG = 'org.autojs.autojs6'
RUNNER = 'org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner'
TEST_CLASSES = [
    'org.autojs.autojs.ui.edit.editor.EditorRecreationDeviceTest',
    'org.autojs.autojs.ui.log.LogActivityStateRestoreDeviceTest',
]
EDIT_INTENT = f'{PKG}/org.autojs.autojs.external.open.EditIntentActivity'
LOG_ACTIVITY = f'{PKG}/org.autojs.autojs.ui.log.LogActivity'
EDIT_ACTIVITY_NAME = 'org.autojs.autojs.ui.edit.EditActivity'
LOG_ACTIVITY_NAME = 'org.autojs.autojs.ui.log.LogActivity'
ROUND_TRIP_FILE = 'files/p4-round-trip.js'
SEED_LOG_FILE = 'files/p4-seed-log.js'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
# IActivityTaskManager.startActivityFromRecents per API level (read from framework.jar). zh-CN: 各 API 级别的事务码 (取自 framework.jar).
RECENTS_TRANSACTION = {31: 12, 33: 14}
SEED_LINE = re.compile(r'p4 seed log line (\d+)')
RESTORED_NOTICE = re.compile(r'已恢复 AutoJs6 在后台被系统结束前的日志|Restored the logs from before the system stopped AutoJs6 in the background')
LOST_NOTICE = re.compile(r'AutoJs6 在后台被系统结束前的日志已无法查看|Logs from before the system stopped AutoJs6 in the background are no longer available')
DUMP_FILE = '/data/local/tmp/f680-p4-log-page.xml'
LOGCAT_KEYS = re.compile(
    r'am_proc_died|am_kill|am_low_memory|am_proc_start|am_crash|am_anr|am_create_activity|am_restart_activity|'
    r'wm_create_activity|wm_restart_activity|lowmemorykiller|lmkd|FATAL EXCEPTION|TransactionTooLarge|'
    r'Displayed ' + re.escape(PKG) + r'|Skipped \d+ frames|ANR in ' + re.escape(PKG) + r'|has died|Start proc')


def adb(serial, *args, check=True, timeout=900, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command, check=False):
    return adb(serial, 'shell', command, check=check)


def md5(path):
    return hashlib.md5(Path(path).read_bytes()).hexdigest()


def installed_apks(serial):
    return [line.split(':', 1)[1].strip() for line in shell(serial, f'pm path {PKG}').splitlines() if line.startswith('package:')]


def version_code(serial):
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {PKG}'))
    return match.group(1) if match else '?'


def backup(serial, target):
    target = Path(target)
    if (target / 'backup.json').exists():
        print(f'backup: SKIP, {target} already holds a backup (md5 {json.loads((target / "backup.json").read_text())["md5"]})')
        return
    target.mkdir(parents=True, exist_ok=True)
    entries = {}
    for remote in installed_apks(serial):
        local = target / Path(remote).name
        adb(serial, 'pull', remote, str(local))
        entries[local.name] = md5(local)
    (target / 'backup.json').write_text(json.dumps({'versionCode': version_code(serial), 'md5': entries}, indent=2))
    print(f'backup: PASS versionCode {version_code(serial)}, ' + ', '.join(f'{k} md5 {v[:8]}' for k, v in entries.items()))


def restore(serial, source):
    source = Path(source)
    meta = json.loads((source / 'backup.json').read_text())
    apks = [str(source / name) for name in meta['md5']]
    out = adb(serial, 'install-multiple' if len(apks) > 1 else 'install', '-r', '-d', *apks, check=False)
    pulled = {}
    for remote in installed_apks(serial):
        probe = source / f'restored-{Path(remote).name}'
        adb(serial, 'pull', remote, str(probe))
        pulled[Path(remote).name] = md5(probe)
        probe.unlink()
    same = pulled == meta['md5']
    print(f"restore: {'PASS' if 'Success' in out and same else 'FAIL'} versionCode {version_code(serial)}, "
          + ', '.join(f'{k} md5 {v[:8]}' for k, v in pulled.items()))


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


def test_outcomes(out):
    """{test: PASS / FAIL / ERROR / ...} from `am instrument -r` output (status code 1 only marks a start)."""
    results, test = {}, None
    for line in out.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: test='):
            test = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: ') and test:
            code = int(line.split(': ', 1)[1])
            if code != 1:
                results[test] = {0: 'PASS', -1: 'ERROR', -2: 'FAIL', -3: 'IGNORED', -4: 'SKIPPED'}.get(code, str(code))
    return results


def run_tests(serial, always_finish_code):
    failures = 0
    before = shell(serial, 'settings get global always_finish_activities').strip()
    for cls in TEST_CLASSES:
        name = cls.rsplit('.', 1)[-1]
        adb(serial, 'logcat', '-c', check=False)
        out = adb(serial, 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', cls, RUNNER, check=False)
        ok = re.search(r'OK \((\d+) tests?\)', out)
        if ok:
            print(f'{name}: PASS {ok.group(1)} tests')
        else:
            failures += 1
            outcomes = test_outcomes(out)
            passed = sum(1 for result in outcomes.values() if result == 'PASS')
            failed = [test for test, result in outcomes.items() if result != 'PASS']
            crashed = 'Process crashed' in out
            stack = re.findall(r'INSTRUMENTATION_STATUS: stack=([^\n]+)', out)
            print(f"{name}: FAIL passed={passed} failed={','.join(failed) or '-'} processCrashed={crashed} "
                  f"{(stack[0] if stack else out.strip())[-300:]}")
        for line in adb(serial, 'logcat', '-d', '-s', 'P4Recreation:I', check=False).splitlines():
            match = re.search(r'path=.*', line)
            if match:
                print('    ' + match.group(0))
        # A crash skips the tests' own cleanup, which would leave "Don't keep activities" on for the next class.
        # zh-CN: 崩溃会跳过用例自身的清理, "不保留活动" 会一直开着影响下一个类.
        now = shell(serial, 'settings get global always_finish_activities').strip()
        if now != before:
            shell(serial, f"service call activity {always_finish_code} i32 {1 if before == '1' else 0}")
            print(f'    always_finish_activities reset after {name} ({now} -> {before})')
    after = shell(serial, 'settings get global always_finish_activities').strip()
    print(f"always_finish_activities kept ({before} -> {after}): {'PASS' if before == after or {before, after} <= {'0', 'null', ''} else 'FAIL'}")
    return failures


def records(serial):
    """Activity records of the host: name -> dict(task, haveState, icicleBytes, state). zh-CN: 宿主的活动记录."""
    found = {}
    current = None
    for line in shell(serial, 'dumpsys activity activities').splitlines():
        head = re.search(r'\* Hist\s+#\d+: ActivityRecord\{\S+ \S+ ' + re.escape(PKG) + r'/([^\s}]+)\}? t(\d+)', line)
        if head:
            current = found.setdefault(head.group(1), {'task': int(head.group(2))})
            continue
        if line.lstrip().startswith('* ') or line.lstrip().startswith('* Hist'):
            current = None
        if current is None:
            continue
        state = re.search(r'mHaveState=(\w+) mIcicle=(?:Bundle\[mParcelledData\.dataSize=(\d+)\]|(\S+))', line)
        if state:
            current['haveState'] = state.group(1) == 'true'
            current['icicleBytes'] = int(state.group(2)) if state.group(2) else (0 if state.group(3) == 'null' else -1)
        activity_state = re.search(r'\bstate=(\w+)', line)
        if activity_state and 'state' not in current:
            current['state'] = activity_state.group(1)
    return found


def pid_of(serial, package=PKG):
    return shell(serial, f'pidof {package}').strip().split(' ')[0] or None


def resumed(serial):
    match = re.search(r'[Rr]esumedActivity[:=] ?ActivityRecord\{\S+ \S+ ([^\s}]+)', shell(serial, 'dumpsys activity activities'))
    return match.group(1) if match else None


def screen_stats(serial):
    raw = subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap'], capture_output=True, timeout=60).stdout
    width, height, _ = struct.unpack('<III', raw[:12])
    pixels = raw[len(raw) - width * height * 4:]
    lumas = []
    for y in range(int(height * 0.12), int(height * 0.9), 12):
        row = y * width * 4
        for x in range(0, width, 12):
            i = row + x * 4
            lumas.append((299 * pixels[i] + 587 * pixels[i + 1] + 114 * pixels[i + 2]) // 1000)
    dark = sum(1 for value in lumas if value < 16) / len(lumas)
    return {'mean': round(statistics.fmean(lumas), 1), 'stdev': round(statistics.pstdev(lumas), 1), 'dark': round(dark, 3)}


def looks_black(stats):
    return stats['dark'] > 0.97 and stats['stdev'] < 4


def save_screenshot(serial, out, name):
    png = subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout
    (out / f'{name}.png').write_bytes(png)


def wait_for(predicate, timeout, interval=0.25):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def visible_texts(serial):
    """The texts on the screen (uiautomator dump, read only; no element is clicked). zh-CN: 屏幕上的文本 (只读, 不点击任何元素)."""
    for _ in range(3):
        shell(serial, f'uiautomator dump {DUMP_FILE}')
        xml = shell(serial, f'cat {DUMP_FILE}')
        shell(serial, f'rm -f {DUMP_FILE}')
        if '<hierarchy' in xml:
            return [html.unescape(text) for text in re.findall(r' text="([^"]*)"', xml)]
        time.sleep(2)
    return None


def kept_file_bytes(serial):
    match = re.search(r'\s(\d+)\s+\d{4}-\d\d-\d\d', shell(serial, f'run-as {PKG} ls -l cache/console/entries.bin'))
    return int(match.group(1)) if match else None


def check_restored_log_page(serial):
    """P4.4: the log page shows entries printed before the process died, under the "restored" notice.
    zh-CN: P4.4: 日志页显示进程死亡前打印的条目, 上方为 "已恢复" 说明."""
    texts = visible_texts(serial)
    if texts is None:
        print('log page shows the entries from before the death: FAIL, no uiautomator dump')
        return 1
    seeds = sorted(int(match.group(1)) for text in texts for match in [SEED_LINE.search(text)] if match)
    restored = any(RESTORED_NOTICE.search(text) for text in texts)
    lost = any(LOST_NOTICE.search(text) for text in texts)
    ok = bool(seeds) and restored and not lost
    shown = f'{seeds[0]}..{seeds[-1]} ({len(seeds)} visible)' if seeds else 'none'
    print(f"log page shows the entries from before the death: {'PASS' if ok else 'FAIL'} seed lines {shown}, "
          f"notice {'restored' if restored else 'lost' if lost else 'none'}")
    return 0 if ok else 1


def apply_pressure(serial, pid, timeout=180):
    """Fill memory from the shell until the host process is gone, then free it. zh-CN: 从 shell 占用内存直到宿主进程消失, 然后释放."""
    hogs = []
    started = time.monotonic()
    try:
        while time.monotonic() - started < timeout and pid_of(serial) == pid:
            # Random bytes as one base64 line: zero pages cost almost nothing in zram, and tail keeps only the last lines
            # of input that has line breaks. zh-CN: 用不换行的 base64 随机字节: 全零页在 zram 中几乎不占空间, 而输入有换行时
            # tail 只保留最后几行.
            hogs.append(subprocess.Popen(['adb', '-s', serial, 'shell', 'head -c 700m /dev/urandom | base64 -w 0 | tail > /dev/null'],
                                         stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL))
            shell(serial, 'input keyevent KEYCODE_SHIFT_LEFT')
            wait_for(lambda: pid_of(serial) != pid, 8)
        return pid_of(serial) != pid, len(hogs)
    finally:
        shell(serial, "pkill -f 'head -c 700m' ; pkill -x base64 ; pkill -x tail")
        for hog in hogs:
            hog.kill()


def round_trip(serial, args, out):
    report = {}
    failures = 0
    if 'mWakefulness=Awake' not in shell(serial, 'dumpsys power'):
        shell(serial, 'input keyevent KEYCODE_WAKEUP')
    if 'isKeyguardShowing=true' in shell(serial, 'dumpsys window'):
        print('round trip: STOP, the device is locked; ask the maintainer to unlock it and run again')
        return 1
    api = int(shell(serial, 'getprop ro.build.version.sdk').strip())
    recents_code = args.recents_code or RECENTS_TRANSACTION.get(api)
    if recents_code is None:
        print(f'round trip: STOP, no startActivityFromRecents transaction code known for API {api}; pass --recents-code')
        return 1
    # An editor left over from an earlier run would be brought back for the same file instead of loading it again.
    # zh-CN: 上一轮留下的编辑器会被同一文件直接复用而不重新加载, 因此先结束宿主.
    shell(serial, f'am force-stop {PKG}')
    time.sleep(1)
    watch = {package: pid_of(serial, package) for package in args.watch_package}
    logcat_file = (out / 'logcat.txt').open('wb')
    adb(serial, 'logcat', '-c', '-b', 'all', check=False)
    logcat = subprocess.Popen(['adb', '-s', serial, 'logcat', '-v', 'threadtime', '-b', 'main,system,crash,events'],
                              stdout=logcat_file, stderr=subprocess.DEVNULL)
    always_finish_before = shell(serial, 'settings get global always_finish_activities').strip()
    try:
        if args.dont_keep_activities:
            shell(serial, f'service call activity {args.dont_keep_activities} i32 1')
        adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {ROUND_TRIP_FILE}"',
            stdin=''.join(f'log("p4 round trip line {i:04d}");\n' for i in range(max(200, -(-args.file_chars // 32)))).encode(), check=False)
        shell(serial, f'am start -W -a android.intent.action.VIEW -t application/x-javascript '
                      f'-d file:///data/user/0/{PKG}/{ROUND_TRIP_FILE} -n {EDIT_INTENT}')
        editor_open = wait_for(lambda: resumed(serial) == f'{PKG}/{EDIT_ACTIVITY_NAME}', 20)
        print(f"open editor: {'PASS' if editor_open else 'FAIL'}")
        time.sleep(2 if args.file_chars < 32 * 1024 else 8)
        if args.type_edit:
            shell(serial, 'input text p4_unsaved_edit_')
        if args.seed_log:
            # The console lives in memory only: entries printed now show what the log page keeps after the process dies.
            # zh-CN: 控制台只在内存中: 此时打印的条目用于观察进程死亡后日志页还剩什么.
            adb(serial, 'shell', f'run-as {PKG} sh -c "cat > {SEED_LOG_FILE}"',
                stdin=(f'for (let i = 0; i < {args.seed_log}; i++) log("p4 seed log line " + i);' + chr(10)).encode(), check=False)
            shell(serial, f'am start -a android.intent.action.VIEW -t application/x-javascript '
                          f'-d file:///data/user/0/{PKG}/{SEED_LOG_FILE} -n {RUN_INTENT}')
            time.sleep(4)
            print(f'seed log: {args.seed_log} entries requested')
        shell(serial, f'am start -W -n {LOG_ACTIVITY}')
        log_open = wait_for(lambda: resumed(serial) == f'{PKG}/{LOG_ACTIVITY_NAME}', 20)
        print(f"open log page: {'PASS' if log_open else 'FAIL'}")
        time.sleep(2)
        shell(serial, 'input keyevent KEYCODE_HOME')
        stopped = wait_for(lambda: all(records(serial).get(name, {}).get('haveState') for name in (EDIT_ACTIVITY_NAME, LOG_ACTIVITY_NAME)), 15)
        saved = records(serial)
        report['savedStateBytes'] = {name.rsplit('.', 1)[-1]: saved.get(name, {}).get('icicleBytes') for name in (EDIT_ACTIVITY_NAME, LOG_ACTIVITY_NAME)}
        print(f"saved state in the background: {'PASS' if stopped else 'FAIL'} {report['savedStateBytes']}")
        shell(serial, 'input keyevent KEYCODE_APP_SWITCH')
        time.sleep(2)
        save_screenshot(serial, out, 'recents-before-death')
        shell(serial, 'input keyevent KEYCODE_HOME')

        pid = pid_of(serial)
        if args.expect_restored:
            print(f'kept file before the death: {kept_file_bytes(serial)} bytes')
        started = time.monotonic()
        next_trim = started
        while time.monotonic() - started < args.background_minutes * 60 and pid_of(serial) == pid:
            if time.monotonic() >= next_trim:
                shell(serial, f'am send-trim-memory {PKG} RUNNING_CRITICAL')
                next_trim += 300
            # A key the home screen ignores counts as user activity, so a secure lock screen never comes up meanwhile.
            # zh-CN: 主屏忽略的按键也算用户活动, 因此等待期间不会出现需要凭据的锁屏.
            shell(serial, 'input keyevent KEYCODE_SHIFT_LEFT')
            wait_for(lambda: pid_of(serial) != pid, max(1, min(60, args.background_minutes * 60 - (time.monotonic() - started))), interval=5)
        died_alone = pid_of(serial) != pid
        report['backgroundMinutes'] = round((time.monotonic() - started) / 60, 1)
        oom = re.search(r'oom: max=\d+ curRaw=(-?\d+)', shell(serial, f'dumpsys activity processes {PKG}'))
        print(f"host process ended on its own: {died_alone} after {report['backgroundMinutes']} min"
              f"{'' if died_alone or not oom else f', oom adj {oom.group(1)}'}")
        if not died_alone and args.kill == 'am':
            shell(serial, f'am kill {PKG}')
            wait_for(lambda: pid_of(serial) != pid, 10)
        elif not died_alone and args.kill == 'signal':
            shell(serial, f'run-as {PKG} kill -9 {pid}')
            wait_for(lambda: pid_of(serial) != pid, 10)
        elif not died_alone and args.kill == 'pressure':
            ended, hogs = apply_pressure(serial, pid)
            print(f"memory pressure ended the host: {'PASS' if ended else 'FAIL'} ({hogs} x 700 MB)")
        dead = pid_of(serial) != pid
        kept = records(serial)
        kept_ok = all(name in kept for name in (EDIT_ACTIVITY_NAME, LOG_ACTIVITY_NAME))
        if args.kill != 'none' or died_alone:
            print(f"host process gone: {'PASS' if dead else 'FAIL'}; activity records kept: {'PASS' if kept_ok else 'FAIL'}")
        for package, before in watch.items():
            print(f"{package}: pid {before} -> {pid_of(serial, package)}")
        shell(serial, 'input keyevent KEYCODE_APP_SWITCH')
        time.sleep(2)
        save_screenshot(serial, out, 'recents-after-death')
        shell(serial, 'input keyevent KEYCODE_HOME')
        time.sleep(1)

        for name in (LOG_ACTIVITY_NAME, EDIT_ACTIVITY_NAME):
            short = name.rsplit('.', 1)[-1]
            task = kept.get(name, {}).get('task')
            if task is None:
                print(f'return to {short}: FAIL, no task')
                failures += 1
                continue
            if 'isKeyguardShowing=true' in shell(serial, 'dumpsys window'):
                print(f'return to {short}: STOP, the device is locked; ask the maintainer to unlock it')
                failures += 1
                break
            began = time.monotonic()
            # What a tap on the recents card does. No `am task lock`: leaving screen pinning locks a device that asks
            # for its credential before unpinning. zh-CN: 与点击最近任务卡片相同. 不用 `am task lock`: 设备若设了取消固定前
            # 要求凭据, 退出屏幕固定会锁屏.
            started_from_recents = shell(serial, f'service call activity_task {recents_code} i32 {task} i32 0')
            back = wait_for(lambda: resumed(serial) == f'{PKG}/{name}', 30)
            elapsed = round(time.monotonic() - began, 2)
            if not back:
                print(f'    startActivityFromRecents: {started_from_recents.strip()[:120]}')
            early = screen_stats(serial)
            time.sleep(3)
            late = screen_stats(serial)
            save_screenshot(serial, out, f'return-{short}')
            black = looks_black(late)
            failures += 0 if back and not black else 1
            print(f"return to {short}: {'PASS' if back and not black else 'FAIL'} resumed after {elapsed} s, "
                  f"screen at once {early}, after 3 s {late}{' (looks black)' if black else ''}")
            if args.expect_restored and name == LOG_ACTIVITY_NAME and back:
                failures += check_restored_log_page(serial)
            shell(serial, 'input keyevent KEYCODE_HOME')
            time.sleep(1)
        print(f'host pid {pid} -> {pid_of(serial)}')
    finally:
        if args.dont_keep_activities:
            shell(serial, f"service call activity {args.dont_keep_activities} i32 {1 if always_finish_before == '1' else 0}")
            if always_finish_before in ('null', ''):
                shell(serial, 'settings delete global always_finish_activities')
        shell(serial, f'run-as {PKG} rm -f {ROUND_TRIP_FILE} {SEED_LOG_FILE}')
        time.sleep(2)
        logcat.terminate()
        logcat_file.close()
    lines = [line for line in (out / 'logcat.txt').read_text('utf-8', 'replace').splitlines()
             if LOGCAT_KEYS.search(line) and (PKG in line or 'lowmemorykiller' in line or 'lmkd' in line or 'am_low_memory' in line)]
    (out / 'logcat-excerpt.txt').write_text('\n'.join(lines) + '\n', 'utf-8')
    crashes = sum(1 for line in lines if 'FATAL EXCEPTION' in line or 'am_crash' in line or 'ANR in' in line or 'am_anr' in line)
    print(f"crash / ANR lines: {'PASS' if crashes == 0 else 'FAIL'} {crashes}; excerpt {len(lines)} lines in {out / 'logcat-excerpt.txt'}")
    return failures + (1 if crashes else 0)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--build-root', type=Path, default=REPO)
    parser.add_argument('--no-install', action='store_true')
    parser.add_argument('--skip-tests', action='store_true')
    parser.add_argument('--backup')
    parser.add_argument('--restore')
    parser.add_argument('--round-trip', action='store_true')
    parser.add_argument('--background-minutes', type=float, default=0)
    parser.add_argument('--kill', choices=['none', 'am', 'signal', 'pressure'], default='am')
    parser.add_argument('--dont-keep-activities', type=int, metavar='CODE')
    parser.add_argument('--recents-code', type=int, metavar='CODE')
    parser.add_argument('--type-edit', action='store_true')
    parser.add_argument('--seed-log', type=int, default=0, metavar='N')
    parser.add_argument('--expect-restored', action='store_true')
    parser.add_argument('--file-chars', type=int, default=0, metavar='N')
    parser.add_argument('--watch-package', action='append', default=[])
    parser.add_argument('--out', type=Path, default=REPO / 'build/feedback-680/p4')
    args = parser.parse_args()
    serial = args.serial
    args.out.mkdir(parents=True, exist_ok=True)
    print(f"device {serial}: API {shell(serial, 'getprop ro.build.version.sdk').strip()}, "
          f"host versionCode {version_code(serial)}")

    failures = 0
    if args.backup:
        backup(serial, args.backup)
    if not args.no_install:
        install(serial, args.build_root)
    if not args.skip_tests:
        failures += run_tests(serial, args.dont_keep_activities or 36)
    if args.round_trip:
        failures += round_trip(serial, args, args.out)
    if args.restore:
        restore(serial, args.restore)
    sys.exit(1 if failures else 0)


if __name__ == '__main__':
    main()
