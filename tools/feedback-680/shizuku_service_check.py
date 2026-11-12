"""feedback-680 P11 device checks: when the Shizuku binder, the permission and the user service of AutoJs6 become
available after the host process starts (F28), and the error of a command run before the binder is received.

Usage:
  py -3.12 -I tools/feedback-680/shizuku_service_check.py SERIAL [--backup DIR] [--install APK] [--run a,b,c,d]
      [--rounds N] [--restore DIR]

Steps, in order:
  --backup DIR   pull the installed host APK into DIR and record its versionCode and md5.
  --install APK  install a (debuggable) host APK with install -r -d, which keeps the data and the Shizuku grant.
  --run LIST     the scenarios below, each --rounds times (default 1); every scenario starts a new host process:
                   a  autojs.exit() (what the drawer "Exit" item runs, without stopping the accessibility and
                      foreground services), the launcher intent starts the host again, and a script run at once
                      samples shizuku.state every 200 ms for 15 s.
                   b  the same restart; the sampling script is a "Run on AutoJs6 startup" intent task.
                   c  am force-stop, then the host process is started in the background without an Activity (a call
                      to its Shizuku provider; broadcasts and alarms do not reach a force-stopped package), and the
                      startup task samples as in b.
                      Without samples (the system kills the empty background process first, as MIUI does) it prints
                      SKIP with the times the binder was sent / received and the process was killed.
                   d  the binder is not received: the Shizuku server is stopped, the host restarts as in b and the
                      startup task runs shizuku('id') at once, printing its error with the four booleans of
                      shizuku.state; then the server is started again in its former mode, so the binder arrives
                      late, and the samples show whether hasService follows it: as shell with its start.sh 8 s after
                      the launcher intent, as root with su and its starter 8 s after the new host process appears
                      (timed on the device by a detached root shell, f680-p11-late-server.sh in /data/local/tmp).
  --restore DIR  remove the startup task and the test files, install the backed up APK again if it differs and
                 check its md5.

Times are milliseconds since the host process started: binder = the "Binder received" log of WrappedShizuku, bind on
read = its "bindUserServiceInBackground" log (P11.2), granted / operational / service = the first sample with
hasPermission / isOperational / hasService. A scenario passes when reading the state starts the bind within 1000 ms of
the first operational sample and the service is connected within 5000 ms of it (the user service process takes about
2 s to start), and d passes when the command fails with "not running
or not connected yet" (6.8.0 / 6.8.1 before P11.2 report the missing permission instead).
Nothing on the device is tapped. Needs a debuggable host (run-as). Prints PASS / FAIL and key values only.
A device attached to another computer's adb server works with ADB_SERVER_SOCKET=tcp:HOST:5037 in the environment.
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
PREFIX = 'f680-p11-'
MODE_FILE = f'{PREFIX}mode.txt'
STARTUP_ACTION = 'org.autojs.autojs.action.startup'
PROVIDER = f'content://{PKG}.shizuku'
SHIZUKU_START = '/sdcard/Android/data/moe.shizuku.privileged.api/start.sh'
SAMPLES, INTERVAL_MS = 75, 200
LATE_SERVER_SECONDS = 8
CONVERGE_MS = 1000
SERVICE_START_MS = 5000
NOT_CONNECTED = ('not running or not connected yet', '未运行或尚未连接')
FLAGS = ('isRunning', 'hasPermission', 'hasService', 'isOperational')

# One template for both sampling scripts: MODE is a literal ('a') or the content of the one-shot mode file.
SAMPLER = r"""'use strict';
(function () {
    let dir = String(context.getFilesDir().getAbsolutePath());
    let mode = %MODE%;
    if (!mode) return;
    let Clock = android.os.SystemClock, Proc = android.os.Process;
    let since = () => Clock.elapsedRealtime() - Proc.getStartElapsedRealtime();
    let importance = () => {
        let list = context.getSystemService(android.content.Context.ACTIVITY_SERVICE).getRunningAppProcesses();
        for (let i = 0; list && i < list.size(); i++) if (list.get(i).pid === Proc.myPid()) return list.get(i).importance;
        return -1;
    };
    let names = ['isRunning', 'hasPermission', 'hasService', 'isOperational'];
    let flags = s => names.map(n => (s[n] ? 1 : 0)).join('');
    let res = {
        mode: mode, pid: Proc.myPid(), begin: since(), importanceBegin: importance(),
        startEpoch: java.lang.System.currentTimeMillis() - since(),
    };
    let first = {}, last = '';
    let sample = () => {
        let s = shizuku.state, t = since(), f = flags(s);
        names.forEach(n => { if (s[n] && first[n] === undefined) first[n] = t; });
        if (f !== last) { console.log('F680P11 t=' + t + ' state=' + f); last = f; }
        return f;
    };
    res.initial = sample();
    if (mode === 'd') {
        let t0 = since();
        try {
            let r = shizuku('id');
            res.exec = { ms: since() - t0, code: r.code, error: String(r.error || ''), result: String(r.result || '').slice(0, 40) };
        } catch (e) {
            res.exec = { ms: since() - t0, thrown: String(e.message || e) };
        }
        res.exec.state = sample();
    }
    for (let i = 0; i < %SAMPLES%; i++) { sleep(%INTERVAL%); sample(); }
    res.first = first;
    res.importanceEnd = importance();
    res.end = since();
    console.log('F680P11 RESULT ' + JSON.stringify(res));
})();
"""

READ_MODE = (
    "(function () { let f = dir + '/" + MODE_FILE + "'; if (!files.exists(f)) return '';"
    " let m = String(files.read(f)).trim(); files.remove(f); return /^[bcd]$/.test(m) ? m : ''; })()"
)

SAMPLER = SAMPLER.replace('%SAMPLES%', str(SAMPLES)).replace('%INTERVAL%', str(INTERVAL_MS))

SCRIPTS = {
    'sample-a.js': SAMPLER.replace('%MODE%', "'a'"),
    'startup.js': SAMPLER.replace('%MODE%', READ_MODE),
    'setup.js': (
        f"let path = String(context.getFilesDir().getAbsolutePath()) + '/{PREFIX}startup.js';\n"
        f"if (tasks.queryIntentTasks({{ path: path, action: '{STARTUP_ACTION}' }}).length === 0) {{\n"
        f"    tasks.addIntentTask({{ path: path, action: '{STARTUP_ACTION}' }});\n"
        "}\n"
        f"console.log('F680P11 SETUP ' + tasks.queryIntentTasks({{ path: path }}).length);\n"
    ),
    'teardown.js': (
        f"let path = String(context.getFilesDir().getAbsolutePath()) + '/{PREFIX}startup.js';\n"
        "tasks.queryIntentTasks({ path: path }).forEach(t => tasks.removeIntentTask(t.id));\n"
        "console.log('F680P11 TEARDOWN ' + tasks.queryIntentTasks({ path: path }).length);\n"
    ),
    'exit.js': "autojs.exit();\n",
}


def adb(serial, *args, check=True, timeout=1800):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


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


def host_pid(serial):
    return shell(serial, f'pidof {PKG}').strip().split(' ')[0]


def device_epoch(serial):
    return float(shell(serial, 'date +%s.%N').strip()[:14])


def push_scripts(serial):
    for name, body in SCRIPTS.items():
        subprocess.run(['adb', '-s', serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{PREFIX}{name}"'],
                       input=body.encode('utf-8'), capture_output=True, check=True)


def run_script(serial, name):
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{PREFIX}{name}')


def write_mode(serial, mode):
    # No mode removes a stale file, which would make the startup task sample (and run a command) in scenario a.
    if mode:
        shell(serial, f'run-as {PKG} sh -c "echo {mode} > files/{MODE_FILE}"')
    else:
        shell(serial, f'run-as {PKG} rm -f files/{MODE_FILE}')


def launcher_activity(serial):
    # The enabled launcher alias of AutoJs6; debug builds also list the LeakCanary launcher, so resolve-activity gives the
    # system chooser.
    out = shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    return lines[0] if lines else f'{PKG}/org.autojs.autojs.ui.main.MainActivity'


def logs(serial, since, pid=None):
    out = adb(serial, 'logcat', '-d', '-v', 'epoch', '-T', f'{since:.3f}', check=False)
    rows = []
    for line in out.splitlines():
        match = re.match(r'\s*(\d+\.\d+)\s+(?:\d+\s+)?(\d+)\s+(\d+)\s+[VDIWEF]\s+(\S[^:]*?)\s*:\s?(.*)$', line)
        if match and (pid is None or match.group(2) == pid):
            rows.append((float(match.group(1)), match.group(4), match.group(5)))
    return rows


def wait_for(predicate, timeout, interval=0.5):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def find_result(serial, since, mode):
    for _, tag, message in reversed(logs(serial, since)):
        if tag == 'GlobalConsole' and 'F680P11 RESULT ' in message:
            result = json.loads(message.split('F680P11 RESULT ', 1)[1])
            if result.get('mode') == mode:
                return result
    return None


def stop_host(serial):
    """autojs.exit() in a running host (as the drawer item does); returns False when that process does not go away.
    Where the system binds services of AutoJs6 (its notification listener or accessibility service, as on XQ-DQ72), it
    starts a new host process at once, so a different pid counts as gone too."""
    old = host_pid(serial)
    if not old:
        return True
    run_script(serial, 'exit.js')
    return bool(wait_for(lambda: host_pid(serial) != old, 15))


def foreground_restart(serial, mode=None):
    if not host_pid(serial):
        write_mode(serial, None)
        shell(serial, f'am start -W -n {launcher_activity(serial)}')
        time.sleep(4)
    # The mode file and the log start come before the exit: a host process the system starts again at once (for its
    # bound services) runs the startup task before any launcher intent.
    write_mode(serial, mode)
    since = device_epoch(serial)
    if not stop_host(serial):
        return None
    time.sleep(1)
    shell(serial, f'am start -W -n {launcher_activity(serial)}')
    return since


def background_start(serial, mode):
    write_mode(serial, mode)
    since = device_epoch(serial)
    shell(serial, f'am force-stop {PKG}')
    time.sleep(1)
    shell(serial, f'content call --uri {PROVIDER} --method f680_p11_wake')
    return since


def background_fate(serial, scenario, since):
    """Without samples: when the host process started, whether the Shizuku server sent its binder and whether the system
    killed the process (an empty background process) before the startup task could sample."""
    rows = logs(serial, since)
    started = next(((t, m) for t, tag, m in rows if tag == 'ActivityManager' and re.search(rf'Start proc \d+:{re.escape(PKG)}/', m)), None)
    if not started:
        return f'{scenario}: FAIL the host process did not start (host pid {host_pid(serial) or "-"})', False
    pid = re.search(r'Start proc (\d+):', started[1]).group(1)
    begin = started[0]
    sent = next((round((t - begin) * 1000) for t, tag, m in rows if tag == 'BinderSender' and 'sendBinder' in m and t >= begin), None)
    received = next((round((t - begin) * 1000) for t, tag, m in logs(serial, since, pid) if tag == 'WrappedShizuku' and 'Binder received' in m), None)
    killed = next(((round((t - begin) * 1000), m) for t, tag, m in rows if tag == 'ActivityManager' and re.search(rf'Killing {pid}:', m)), None)
    if killed:
        reason = re.sub(r'^Killing \S+ ', '', killed[1])[:60]
        return (f'{scenario}: SKIP started in the background, binder sent {sent} ms / received {received} ms, killed by the system at '
                f'{killed[0]} ms ({reason}) before the startup task sampled'), True
    return f'{scenario}: FAIL no result in the log (pid {pid}, binder sent {sent} ms / received {received} ms)', False


def summarize(serial, scenario, since):
    result = wait_for(lambda: find_result(serial, since, scenario), SAMPLES * INTERVAL_MS / 1000 + 25, 1.0)
    if not result:
        return background_fate(serial, scenario, since)
    pid = str(result['pid'])
    rows = logs(serial, since, pid)
    start = result['startEpoch'] / 1000
    binder = next((round((t - start) * 1000) for t, tag, msg in rows if tag == 'WrappedShizuku' and 'Binder received' in msg), None)
    connected = next((round((t - start) * 1000) for t, tag, msg in rows if tag == 'WrappedShizuku' and 'onServiceConnected' in msg), None)
    bind = next((round((t - start) * 1000) for t, tag, msg in rows if tag == 'WrappedShizuku' and 'bindUserServiceInBackground' in msg), None)
    first = result.get('first', {})
    operational, service = first.get('isOperational'), first.get('hasService')
    window = result['end']

    def ms(value):
        return f'{value} ms' if value is not None else f'none in {window} ms'

    detail = (f"binder {ms(binder)}, granted {ms(first.get('hasPermission'))}, operational {ms(operational)}, "
              f"bind on read {ms(bind)}, service {ms(service)} (connected {ms(connected)}), script from {result['begin']} ms, "
              f"importance {result['importanceBegin']} -> {result['importanceEnd']}")
    # The bind starts when the state is read (within CONVERGE_MS of the first operational sample); the user service process
    # then needs its own start-up time (about 2 s for a debug build on a Redmi 22120RN86C), up to SERVICE_START_MS.
    seen = max(operational, result['begin']) if operational is not None else None
    converged = (seen is not None and bind is not None and bind - seen <= CONVERGE_MS
                 and service is not None and service - seen <= SERVICE_START_MS)
    if scenario == 'c' and result['importanceBegin'] in (100, 200):
        ok, why = False, 'started in the foreground'
    elif scenario == 'd':
        execution = result.get('exec', {})
        text = execution.get('thrown') or execution.get('error') or ''
        ran = execution.get('code') == 0 and 'uid=' in execution.get('result', '')
        late_ok = operational is None or converged
        ok = not ran and any(s in text for s in NOT_CONNECTED) and late_ok
        why = (f"exec {execution.get('ms')} ms " + ('ran' if ran else f'error "{text[-160:]}"')
               + f", state before {result['initial']} after {execution.get('state')} ({' / '.join(FLAGS)})")
        detail = why + '; then the server starts: ' + detail
        why = '' if ok else ('unexpected error text' if late_ok else f'no bind within {CONVERGE_MS} ms or no service within {SERVICE_START_MS} ms of the late binder')
    elif scenario == 'c' and binder is None and operational is None:
        ok, why = True, 'binder not received in the background'
    else:
        ok = converged
        why = '' if ok else f'no bind within {CONVERGE_MS} ms or no service within {SERVICE_START_MS} ms of the operational sample'
    return f"{scenario}: {'PASS' if ok else 'FAIL'} {detail}" + (f' [{why}]' if why else ''), ok


def run(serial, scenarios, rounds):
    push_scripts(serial)
    since = device_epoch(serial)
    run_script(serial, 'setup.js')
    setup = wait_for(lambda: next((m for _, tag, m in logs(serial, since) if tag == 'GlobalConsole' and 'F680P11 SETUP' in m), None), 45)
    if not setup or not setup.strip().endswith(' 1'):
        print(f'setup: FAIL startup task not registered ({setup})')
        return 1
    print('setup: PASS startup intent task registered')
    failures = 0
    for index in range(1, rounds + 1):
        for scenario in scenarios:
            if scenario == 'd' and not stop_shizuku_server(serial):
                print(f'd#{index}: FAIL the Shizuku server did not stop')
                failures += 1
                continue
            scheduled = scenario == 'd' and SERVER_MODES.get(serial) == 'root'
            if scheduled:
                if not host_pid(serial):
                    shell(serial, f'am start -W -n {launcher_activity(serial)}')
                    time.sleep(4)
                schedule_root_server(serial, host_pid(serial))
            if scenario in ('a', 'b', 'd'):
                since = foreground_restart(serial, scenario if scenario in ('b', 'd') else None)
                if since is None:
                    print(f'{scenario}#{index}: FAIL the host did not exit')
                    failures += 1
                    if scenario == 'd' and not (scheduled and wait_for(lambda: shizuku_server_pid(serial), 90)) \
                            and not start_shizuku_server(serial):
                        print(f'd#{index} Shizuku server: FAIL not running, start it in the Shizuku app')
                    continue
                if scenario == 'a':
                    run_script(serial, 'sample-a.js')
                if scenario == 'd' and not scheduled:
                    # The binder arrives late: after the startup task has run its command, as when Shizuku is started
                    # (or reconnects) after AutoJs6.
                    time.sleep(LATE_SERVER_SECONDS)
                    start_shizuku_server(serial)
            else:
                since = background_start(serial, scenario)
            line, ok = summarize(serial, scenario, since)
            print(line.replace(f'{scenario}:', f'{scenario}#{index}:', 1))
            failures += not ok
            if scenario == 'd':
                started = bool(shizuku_server_pid(serial)) or start_shizuku_server(serial)
                print(f"d#{index} Shizuku server: {'PASS running again' if started else 'FAIL not running, start it in the Shizuku app'}")
                failures += not started
    return failures


def shizuku_server_pid(serial):
    return shell(serial, 'pidof shizuku_server').strip()


# How the server was running before d stopped it: 'root' (started by the Shizuku app with root) or 'adb' (shell).
SERVER_MODES = {}


def stop_shizuku_server(serial):
    pid = shizuku_server_pid(serial)
    if pid:
        root = shell(serial, f'ps -o USER= -p {pid}').strip() == 'root'
        SERVER_MODES[serial] = 'root' if root else 'adb'
        shell(serial, f"su -c 'kill {pid}'" if root else f'kill {pid}')
    return bool(wait_for(lambda: not shizuku_server_pid(serial), 10))


LATE_SERVER_SCRIPT = f'/data/local/tmp/{PREFIX}late-server.sh'


def root_starter(serial):
    """How the Shizuku app starts the server with root: its starter with the APK path."""
    apk = shell(serial, 'pm path moe.shizuku.privileged.api').strip().splitlines()[0].removeprefix('package:')
    starter = shell(serial, f'ls {apk.removesuffix("base.apk")}lib/*/libshizuku.so').strip().splitlines()[0]
    return f'{starter} --apk={apk}'


def schedule_root_server(serial, old_pid):
    """Root mode: a detached root shell on the device starts the server LATE_SERVER_SECONDS after a host process other
    than old_pid appears, so the delay does not depend on adb (a remote adb server adds seconds to every command)."""
    script = (f'n=0\nwhile [ $n -lt 300 ]; do p=$(pidof {PKG}); [ -n "$p" ] && [ "$p" != "{old_pid}" ] && break; '
              f'sleep 0.2; n=$((n+1)); done\nsleep {LATE_SERVER_SECONDS}\n{root_starter(serial)}\nrm -f {LATE_SERVER_SCRIPT}\n')
    subprocess.run(['adb', '-s', serial, 'shell', f'cat > {LATE_SERVER_SCRIPT}'], input=script.encode('utf-8'),
                   capture_output=True, check=True)
    shell(serial, f"su -c 'nohup sh {LATE_SERVER_SCRIPT} >/dev/null 2>&1 &'")


def start_shizuku_server(serial):
    if SERVER_MODES.get(serial) == 'root':
        # Start it again in the same mode, as the Shizuku app does with root.
        shell(serial, f"su -c '{root_starter(serial)}'")
    else:
        subprocess.run(['adb', '-s', serial, 'shell', f'sh {SHIZUKU_START}'], capture_output=True, timeout=60,
                       env={**__import__('os').environ, 'MSYS_NO_PATHCONV': '1'})
    return bool(wait_for(lambda: shizuku_server_pid(serial), 15))


def restore(serial, source):
    failures = 0
    push_scripts(serial)
    since = device_epoch(serial)
    run_script(serial, 'teardown.js')
    done = wait_for(lambda: next((m for _, tag, m in logs(serial, since) if tag == 'GlobalConsole' and 'F680P11 TEARDOWN' in m), None), 20)
    ok = bool(done) and done.strip().endswith(' 0')
    failures += not ok
    print(f"teardown: {'PASS' if ok else 'FAIL'} startup task removed ({done})")
    for name in [*SCRIPTS, MODE_FILE]:
        shell(serial, f'run-as {PKG} rm -f files/{PREFIX}{name}' if name in SCRIPTS else f'run-as {PKG} rm -f files/{name}')
    shell(serial, f'rm -f {LATE_SERVER_SCRIPT}')
    left = shell(serial, f'run-as {PKG} sh -c "ls files | grep {PREFIX}"').strip()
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
    parser.add_argument('--run')
    parser.add_argument('--rounds', type=int, default=1)
    parser.add_argument('--restore')
    parser.add_argument('--teardown', action='store_true', help='remove the startup task and test files only')
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    failures = 0
    if args.backup:
        failures += backup(args.serial, args.backup)
    if args.install:
        failures += install(args.serial, args.install)
    if args.run:
        failures += run(args.serial, [s.strip() for s in args.run.split(',') if s.strip()], args.rounds)
    if args.restore or args.teardown:
        failures += restore(args.serial, args.restore)
    raise SystemExit(1 if failures else 0)


if __name__ == '__main__':
    main()
