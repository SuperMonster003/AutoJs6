"""feedback-680 P28.2 device check (F46, T9): currentPackage / currentActivity / currentComponent in the automatic mode
fall through a Shizuku user service that has just died, and the explicit mode 'shizuku' still throws.

Usage:
  py -3.12 -I tools/feedback-680/p28_current_package_fallback_check.py SERIAL [--backup DIR] [--install APK]
      [--run] [--rounds N] [--expect fixed|old] [--restore DIR]

Steps, in order:
  --backup DIR   pull the installed host APK into DIR and record its versionCode and md5.
  --install APK  install a (debuggable) host APK with install -r -d, which keeps the data and the Shizuku grant.
  --run          the accessibility service of AutoJs6 is turned on (the former settings are restored at the end),
                 Settings is brought to the front, and each round runs two scripts, mode auto (currentPackage(),
                 currentActivity() and currentComponent() without a mode) and mode shizuku (the same functions with
                 'shizuku'). A script waits for the user service, reads the accessibility values, blocks the main
                 thread for BLOCK_MS (Shizuku posts onServiceDisconnected() to the main looper, so until then
                 WrappedShizuku still holds the binder of the dead service, the window of F46), and calls the three
                 functions in a loop. Meanwhile this script kills the user service process
                 (org.autojs.autojs6:shizuku-service-for-autojs6, uid shell) and marks the time on the device.
                 The calls are counted in three phases: before (the kill not marked yet), dead (killed, main thread
                 still blocked) and after (main thread free again, the service is rebound in the background).
  --restore DIR  remove the test files and install the backed up APK again if it differs, checking its md5.

Pass (--expect fixed, the default): mode auto throws nothing in any phase, in the dead phase every value equals the
accessibility value of its function, and in the first round the log of the host has a ComponentFetchFallback line for
the shizuku source with DeadObjectException (logged once a minute per process); mode shizuku throws DeadObjectException in the dead phase. --expect old (a host before P28.1)
passes when mode auto throws DeadObjectException in the dead phase, which shows that the check reproduces F46.
Nothing on the device is tapped. Needs a debuggable host (run-as) with Shizuku running and granted.
Prints PASS / FAIL and key values only.
zh-CN: 主线程被阻塞期间 onServiceDisconnected() 无法执行, WrappedShizuku 仍持有已死亡用户服务的 binder, 正是 F46 的窗口. 自动模式在该窗口内不抛异常且取到
无障碍来源的值, 显式模式 'shizuku' 仍抛 DeadObjectException.
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
import time
from pathlib import Path

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
FILES = f'/data/user/0/{PKG}/files'
PREFIX = 'f680-p28-'
SERVICE_PROCESS = f'{PKG}:shizuku-service-for-autojs6'
A11Y_SERVICE = f'{PKG}/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher'
SETTINGS_KEYS = ('enabled_accessibility_services', 'accessibility_enabled')
SETTINGS_ACTIVITY = 'com.android.settings/.Settings'
BLOCK_MS = 5000
AFTER_MS = 3000
MARK = 'F680P28'

SCRIPT = r"""'use strict';
(function () {
    let dir = String(context.getFilesDir().getAbsolutePath()) + '/%PREFIX%';
    let mode = '%MODE%';
    let arg = mode === 'auto' ? undefined : mode;
    let fns = { pkg: currentPackage, act: currentActivity, cmp: currentComponent };
    let keys = Object.keys(fns);
    let res = { mode: mode, phases: {} };
    let deadline = Date.now() + 15000;
    while (!shizuku.state.hasService && Date.now() < deadline) sleep(200);
    res.hasService = !!shizuku.state.hasService;
    // RunIntentActivity was in front for a moment: let Settings be the latest window again.
    sleep(2000);
    res.acc = {};
    keys.forEach(k => { res.acc[k] = String(fns[k]('accessibility')); });
    res.ready = {};
    keys.forEach(k => {
        try { res.ready[k] = String(fns[k](arg)); } catch (e) { res.ready[k] = 'THROWN ' + String(e).slice(0, 80); }
    });
    let freeAt = new java.util.concurrent.atomic.AtomicLong(0);
    let blocked = new java.util.concurrent.CountDownLatch(1);
    let handler = new android.os.Handler(android.os.Looper.getMainLooper());
    handler.post(new java.lang.Runnable({ run: function () { blocked.countDown(); android.os.SystemClock.sleep(%BLOCK%); } }));
    handler.post(new java.lang.Runnable({ run: function () { freeAt.set(java.lang.System.currentTimeMillis()); } }));
    res.blocked = blocked.await(5, java.util.concurrent.TimeUnit.SECONDS);
    files.write(dir + 'ready', String(Date.now()));
    let killed = false;
    let phase = () => {
        if (freeAt.get() > 0) return 'after';
        if (!killed && files.exists(dir + 'killed')) killed = true;
        return killed ? 'dead' : 'before';
    };
    let stop = 0;
    while (stop === 0 || Date.now() < stop) {
        if (stop === 0 && freeAt.get() > 0) stop = Date.now() + %AFTER%;
        let p = phase();
        let bucket = res.phases[p] || (res.phases[p] = { calls: 0, thrown: 0, errors: {}, matches: {}, values: {} });
        keys.forEach(k => {
            bucket.calls++;
            try {
                let v = String(fns[k](arg));
                if (v === res.acc[k]) bucket.matches[k] = (bucket.matches[k] || 0) + 1;
                let short = v.length > 60 ? v.slice(0, 60) : v;
                let kv = bucket.values[k] || (bucket.values[k] = {});
                kv[short] = (kv[short] || 0) + 1;
            } catch (e) {
                bucket.thrown++;
                let j = e && e.javaException ? e.javaException : null;
                let name = j ? String(j.getClass().getSimpleName()) : String(e).slice(0, 60);
                if (!j && /DeadObjectException/.test(String(e))) name = 'DeadObjectException';
                bucket.errors[name] = (bucket.errors[name] || 0) + 1;
            }
        });
    }
    res.serviceAfter = !!shizuku.state.hasService;
    console.log('%MARK% RESULT ' + JSON.stringify(res));
    files.write(dir + 'result-' + mode + '.json', JSON.stringify(res));
})();
"""


def adb(serial, *args, check=True, timeout=600, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout, input=stdin)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


def run_as(serial, command):
    return shell(serial, f'run-as {PKG} sh -c "{command}"')


def md5(path):
    return hashlib.md5(Path(path).read_bytes()).hexdigest()


def apk_paths(serial):
    return [line.split(':', 1)[1].strip() for line in shell(serial, f'pm path {PKG}').splitlines()
            if line.startswith('package:')]


def version_code(serial):
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {PKG}'))
    return match.group(1) if match else '?'


def installed_md5(serial, probe_dir):
    sums = []
    for remote in apk_paths(serial):
        probe = Path(probe_dir) / f'probe-{Path(remote).name}'
        adb(serial, 'pull', remote, str(probe))
        sums.append(md5(probe))
        probe.unlink()
    return sums


def wait_for(predicate, timeout, interval=0.5):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def backup(serial, target):
    target = Path(target)
    if (target / 'backup.json').exists():
        print(f'backup: SKIP, {target} already holds a backup')
        return 0
    target.mkdir(parents=True, exist_ok=True)
    entries = {}
    for remote in apk_paths(serial):
        local = target / f'{PKG}-{Path(remote).name}'
        adb(serial, 'pull', remote, str(local))
        entries[local.name] = md5(local)
    meta = {'versionCode': version_code(serial), 'md5': entries}
    (target / 'backup.json').write_text(json.dumps(meta, indent=2))
    print(f"backup: {'PASS' if entries else 'FAIL'} versionCode {meta['versionCode']}, md5 "
          + ', '.join(v[:8] for v in entries.values()))
    return 0 if entries else 1


def install(serial, apk):
    out = adb(serial, 'install', '-r', '-t', '-d', str(apk), check=False)
    ok = 'Success' in out
    print(f"install {Path(apk).name} (md5 {md5(apk)[:8]}): {'PASS' if ok else 'FAIL ' + out.strip()[-200:]}, "
          f"versionCode {version_code(serial)}")
    return 0 if ok else 1


def a11y_settings(serial):
    return {name: shell(serial, f'settings get secure {name}').strip() for name in SETTINGS_KEYS}


def put_settings(serial, values):
    for name, value in values.items():
        shell(serial, f'settings put secure {name} {value}' if value and value != 'null' else f'settings delete secure {name}')


def bound(serial):
    # The bound services are listed one per line (MIUI), and the label of a plugin service may start with AutoJs6 too.
    return 'label=AutoJs6,' in shell(serial, 'dumpsys accessibility | grep "label=AutoJs6,"')


def a11y_on(serial, original):
    if bound(serial):
        return True
    others = [s for s in original['enabled_accessibility_services'].split(':') if s and s != 'null' and s != A11Y_SERVICE]
    shell(serial, f"settings put secure enabled_accessibility_services {':'.join([*others, A11Y_SERVICE])}")
    shell(serial, 'settings put secure accessibility_enabled 1')
    return bool(wait_for(lambda: bound(serial), 20, 1.0))


def launcher_activity(serial):
    out = shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    return lines[0] if lines else f'{PKG}/org.autojs.autojs.ui.main.MainActivity'


def service_pid(serial):
    return shell(serial, f'pidof {SERVICE_PROCESS}').strip().split(' ')[0]


def ready(serial):
    return run_as(serial, f'test -f files/{PREFIX}ready && echo yes').strip() == 'yes'


def result(serial, mode):
    out = run_as(serial, f'cat files/{PREFIX}result-{mode}.json 2>/dev/null').strip()
    try:
        return json.loads(out) if out else None
    except json.JSONDecodeError:
        return None


def fallback_logs(serial):
    """ComponentFetchFallback lines of the shizuku source and whether a DeadObjectException trace follows one."""
    out = adb(serial, 'logcat', '-d', '-v', 'brief', 'ComponentFetchFallback:D', '*:S', check=False)
    lines = [line for line in out.splitlines() if 'ComponentFetchFallback' in line or 'Exception' in line]
    failed = [line for line in lines if 'the shizuku source failed' in line]
    dead = any('DeadObjectException' in line for line in lines)
    return len(failed), dead


def run_mode(serial, mode):
    run_as(serial, f'rm -f files/{PREFIX}ready files/{PREFIX}killed files/{PREFIX}result-{mode}.json')
    body = SCRIPT.replace('%PREFIX%', PREFIX).replace('%MODE%', mode).replace('%BLOCK%', str(BLOCK_MS)) \
        .replace('%AFTER%', str(AFTER_MS)).replace('%MARK%', MARK)
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{PREFIX}{mode}.js"', stdin=body.encode('utf-8'), check=False)
    shell(serial, f'am start -W -n {SETTINGS_ACTIVITY}')
    time.sleep(1.5)
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{PREFIX}{mode}.js')
    if not wait_for(lambda: ready(serial), 40, 0.1):
        return None, 'the script did not block the main thread (no ready file)'
    pid = service_pid(serial)
    if not pid:
        return None, 'no user service process to kill'
    shell(serial, f'kill {pid}')
    gone = wait_for(lambda: service_pid(serial) != pid, 3, 0.05)
    run_as(serial, f'echo 1 > files/{PREFIX}killed')
    if not gone:
        return None, f'user service {pid} still alive after kill'
    res = wait_for(lambda: result(serial, mode), BLOCK_MS / 1000 + AFTER_MS / 1000 + 20, 0.5)
    return res, None if res else 'no result'


def phase(res, name):
    return res['phases'].get(name) or {'calls': 0, 'thrown': 0, 'errors': {}, 'matches': {}, 'values': {}}


def brief(bucket):
    errors = ', '.join(f'{k} x{v}' for k, v in bucket['errors'].items()) or '-'
    return f"calls {bucket['calls']}, thrown {bucket['thrown']} ({errors})"


def check_round(serial, index, expect):
    failures = 0
    for mode in ('auto', 'shizuku'):
        res, error = run_mode(serial, mode)
        label = f'round {index} {mode}'
        if not res:
            print(f'{label}: FAIL {error}')
            failures += 1
            continue
        before, dead, after = phase(res, 'before'), phase(res, 'dead'), phase(res, 'after')
        acc = res['acc']
        print(f"{label}: service {res['hasService']}, blocked {res['blocked']}, accessibility pkg {acc['pkg'] or '-'}, "
              f"ready pkg {res['ready']['pkg'] or '-'}")
        print(f'  before {brief(before)}; dead {brief(dead)}; after {brief(after)}; service after {res["serviceAfter"]}')
        if dead['calls'] == 0:
            print(f'{label}: FAIL no call in the dead phase (the kill came after the main thread was free)')
            failures += 1
            continue
        dead_calls = dead['calls'] // 3
        if mode == 'auto':
            if expect == 'fixed':
                matches = {k: dead['matches'].get(k, 0) for k in ('pkg', 'act', 'cmp')}
                count, traced = fallback_logs(serial)
                # A failing source is logged once a minute per host process, so only the first round must have the line.
                logged = (count > 0 and traced) or index > 1
                ok = before['thrown'] + dead['thrown'] + after['thrown'] == 0 and all(v == dead_calls for v in matches.values()) \
                    and bool(acc['pkg']) and logged
                print(f"{label}: {'PASS' if ok else 'FAIL'} no throw in any phase, dead-phase values equal the accessibility "
                      f"values (pkg {matches['pkg']} / act {matches['act']} / cmp {matches['cmp']} of {dead_calls}), "
                      f"fallback log lines {count}, DeadObjectException traced {traced}")
            else:
                ok = dead['errors'].get('DeadObjectException', 0) > 0
                print(f"{label}: {'PASS' if ok else 'FAIL'} (old build) automatic mode throws DeadObjectException in the dead "
                      f"phase: {dead['errors'].get('DeadObjectException', 0)}")
        else:
            ok = dead['errors'].get('DeadObjectException', 0) > 0
            print(f"{label}: {'PASS' if ok else 'FAIL'} explicit mode 'shizuku' throws DeadObjectException in the dead phase: "
                  f"{dead['errors'].get('DeadObjectException', 0)} of {dead['calls']}")
        failures += not ok
        # Let the user service come back before the next mode or round.
        wait_for(lambda: service_pid(serial), 15, 0.5)
    return failures


def run(serial, rounds, expect):
    failures = 0
    original = a11y_settings(serial)
    try:
        shell(serial, f'am start -W -n {launcher_activity(serial)}')
        time.sleep(3)
        ok = a11y_on(serial, original)
        print(f"accessibility service: {'PASS bound' if ok else 'FAIL not bound'}")
        if not ok:
            return 1
        for index in range(1, rounds + 1):
            failures += check_round(serial, index, expect)
    finally:
        if a11y_settings(serial) != original:
            # The settings can change again right after the write (2026-11-26 on bek749scrwv4wo8h the list was empty a
            # moment later), so the restore waits and writes once more if needed.
            # zh-CN: 写入后设置可能随即又被改动 (2026-11-26 在 bek749scrwv4wo8h 上片刻后列表变空), 所以还原时等待, 必要时再写一次.
            restored = False
            for _ in range(2):
                put_settings(serial, original)
                restored = bool(wait_for(lambda: a11y_settings(serial) == original, 10, 1.0))
                if restored:
                    break
            failures += not restored
            print(f"accessibility settings: {'PASS restored' if restored else 'FAIL not restored'}")
        shell(serial, 'input keyevent KEYCODE_HOME')
    return failures


def restore(serial, source):
    failures = 0
    run_as(serial, f'rm -f files/{PREFIX}*')
    left = run_as(serial, f'ls files | grep {PREFIX}').strip()
    print(f"test files: {'PASS removed' if not left else 'FAIL left ' + left}")
    failures += bool(left)
    if source:
        source = Path(source)
        meta = json.loads((source / 'backup.json').read_text())
        expected = list(meta['md5'].values())
        if installed_md5(serial, source) != expected:
            apks = [str(source / name) for name in meta['md5']]
            adb(serial, 'install-multiple' if len(apks) > 1 else 'install', '-r', '-d', '-t', *apks, check=False)
        now = installed_md5(serial, source)
        ok = now == expected
        failures += not ok
        print(f"restore host: {'PASS' if ok else 'FAIL'} versionCode {version_code(serial)}, md5 "
              + ', '.join(v[:8] for v in now))
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--backup')
    parser.add_argument('--install')
    parser.add_argument('--run', action='store_true')
    parser.add_argument('--rounds', type=int, default=3)
    parser.add_argument('--expect', choices=('fixed', 'old'), default='fixed')
    parser.add_argument('--restore')
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    failures = 0
    if args.backup:
        failures += backup(args.serial, args.backup)
    if args.install and not failures:
        failures += install(args.serial, args.install)
    if args.run and not failures:
        failures += run(args.serial, args.rounds, args.expect)
    if args.restore:
        failures += restore(args.serial, args.restore)
    print(f"RESULT: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
