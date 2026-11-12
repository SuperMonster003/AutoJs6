"""feedback-680 P14 device checks: what happens to AutoJs6 when its main thread hangs, when the process is stopped (as the
cached app freezer does) and when the main thread crashes, and whether the process comes back with its "Run on AutoJs6
startup" tasks (F29, roadmap D18). Runs on any debuggable host build: 6.7.0 / 6.8.x without the watchdog are observed
(INFO lines), a build with the main thread watchdog of P14.2 / P14.3 is checked (PASS / FAIL).

Usage:
  py -3.12 -I tools/feedback-680/hang_recovery_check.py SERIAL [--backup DIR] [--install APK [--fresh]] [--a11y]
      [--run a,b,c,d,o,s,q] [--wait SECONDS] [--stop-seconds N] [--crashes N] [--teardown] [--restore DIR]

Steps, in order:
  --backup DIR   pull the installed host APK into DIR and record its versionCode, md5 and accessibility settings.
  --install APK  install a debuggable host APK with install -r -t -d (--fresh uninstalls the host first, which drops its
                 data; only for emulators).
  --run LIST     the scenarios below. Each starts a new host process (force-stop, launcher activity) whose startup task
                 (f680-p14-startup.js) writes a "start" mark, keeps a script thread alive and waits for a trigger file:
                   a  hang: the startup script posts an endless loop to the main thread, host in the background, screen off.
                      With the watchdog: a report within 13 s, then a relaunch within the threshold (60 s) + 15 s, by the
                      watchdog's own restart or, when the system ended the process first, by the relaunch armed at the
                      first report (Q92), and a restart notice either way. The restart keeps that armed relaunch when it
                      is due within 5 s, since an alarm set at the kill fires 5 s later at the earliest (AOSP min_futurity);
                      the result then says "armed relaunch kept".
                   b  the same with the host in the foreground and the screen on; one key event 2 s later (input
                      dispatching, as a user touching the frozen screen).
                   c  the host in the background is stopped with SIGSTOP for --stop-seconds (default 600) and continued.
                      With the watchdog: the freeze is recorded (freezes.txt, listed on the "Hang reports" page) and no
                      notice is written, so the next two launches show none (Roadmap Q90).
                   d  crash: the startup script throws on the main thread; each new process started within the wait throws
                      again until --crashes (default 2) crashes happened (a crash loop).
                   o  watchdog builds only: "Restart when not responding" off, a hang as in a; a report and no restart.
                   s  watchdog builds only: storm protection, threshold 30 s, three hangs in a row as in a; two restarts,
                      then a "restart skipped" report and no third restart.
                   q  watchdog builds only: normal use for --quiet-seconds (default 300): launcher, a few scripts, home,
                      screen off and on; no hang report and the heartbeat overhead.
  --a11y         enable the accessibility service of AutoJs6 before every new process (force-stop removes it), as most
                 users of automation scripts have it; the system then binds it, which also starts a dead process again.
  --teardown     remove the startup task and the test files (hang reports stay unless --clear-reports).
  --restore DIR  the same, then install the backed up APK again if it differs, check its md5 and put the accessibility
                 settings back.

Times are seconds after the trigger mark of the startup script. A relaunch is the next "start" mark of another pid, with
the hosting type of its am_proc_start (service / broadcast / activity / content provider) as what started it. Nothing on
the device is tapped; the ANR dialog of b is left to force-stop. Needs a debuggable host (run-as). Prints PASS / FAIL /
INFO and key values only.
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
PREFIX = 'f680-p14-'
STARTUP_ACTION = 'org.autojs.autojs.action.startup'
A11Y_SERVICE = f'{PKG}/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher'
REPORTS = 'hang-reports'
NL = chr(10)
RESTART_SLACK = 15

# The startup task. Pure Java I/O so that it runs on 6.7.0 as on HEAD. The trigger file holds "hang" or "crash"; the
# crash counter file makes every new process crash again (a crash loop) until it reaches 0.
STARTUP = r"""'use strict';
(function () {
    let dir = String(context.getFilesDir().getAbsolutePath()) + '/%PREFIX%';
    let nl = String.fromCharCode(10);
    let Proc = android.os.Process;
    let pid = Proc.myPid();
    let write = (name, text, append) => {
        let w = new java.io.FileWriter(dir + name, append);
        try { w.write(text); } finally { w.close(); }
    };
    let read = name => {
        let f = new java.io.File(dir + name);
        if (!f.exists()) return null;
        let text = String(new java.lang.String(java.nio.file.Files.readAllBytes(f.toPath()), 'UTF-8')).trim();
        if (!text) return null;
        f.delete();
        return text;
    };
    let importance = () => {
        let list = context.getSystemService(android.content.Context.ACTIVITY_SERVICE).getRunningAppProcesses();
        for (let i = 0; list && i < list.size(); i++) if (list.get(i).pid === pid) return list.get(i).importance;
        return -1;
    };
    let mark = text => write('marks.txt', text + nl, true);
    mark('start ' + pid + ' ' + Date.now() + ' ' + importance());
    let main = new android.os.Handler(android.os.Looper.getMainLooper());
    let act = mode => {
        mark('trigger ' + pid + ' ' + Date.now() + ' ' + mode + ' ' + importance());
        if (mode === 'hang') {
            main.post(new java.lang.Runnable({ run: function () { let n = 0; while (true) { n++; } } }));
        } else if (mode === 'crash') {
            main.post(new java.lang.Runnable({ run: function () { throw new java.lang.IllegalStateException('f680-p14 test crash on the main thread'); } }));
        }
    };
    let crashes = read('crashes.txt');
    if (crashes !== null && Number(crashes) > 0) {
        if (Number(crashes) > 1) write('crashes.txt', String(Number(crashes) - 1), false);
        sleep(3000);
        act('crash');
    }
    while (true) {
        let mode = read('trigger.txt');
        if (mode) act(mode);
        write('alive.txt', pid + ' ' + Date.now(), false);
        sleep(1000);
    }
})();
""".replace('%PREFIX%', PREFIX)

# Setting and statistics helpers; "unsupported" on a build without the watchdog.
SETTING = r"""'use strict';
(function () {
    let dir = String(context.getFilesDir().getAbsolutePath()) + '/%PREFIX%';
    let f = new java.io.File(dir + 'setting.txt');
    let value = String(new java.lang.String(java.nio.file.Files.readAllBytes(f.toPath()), 'UTF-8')).trim();
    f.delete();
    let result;
    try {
        let key = context.getString(org.autojs.autojs6.R.string['key_hang_auto_restart_' + value]);
        let keys = org.autojs.autojs.core.pref.keys.RunningKeys;
        keys.HANG_AUTO_RESTART.set(key);
        result = 'setting ' + value + ' ' + keys.hangAutoRestartMillis();
    } catch (e) {
        result = 'setting unsupported';
    }
    let w = new java.io.FileWriter(dir + 'result.txt', false);
    try { w.write(result); } finally { w.close(); }
})();
""".replace('%PREFIX%', PREFIX)

STATS = r"""'use strict';
(function () {
    let dir = String(context.getFilesDir().getAbsolutePath()) + '/%PREFIX%';
    let result;
    try {
        result = 'stats ' + android.os.Process.myPid() + ' ' + org.autojs.autojs.tool.hang.MainThreadWatchdog.INSTANCE.statsLine();
    } catch (e) {
        result = 'stats unsupported';
    }
    let w = new java.io.FileWriter(dir + 'result.txt', false);
    try { w.write(result); } finally { w.close(); }
})();
""".replace('%PREFIX%', PREFIX)

# Normal use for q: some main thread work that is short, as scripts with a UI do.
NORMAL = r"""'use strict';
toast('f680-p14 normal use');
let main = new android.os.Handler(android.os.Looper.getMainLooper());
for (let i = 0; i < 20; i++) {
    main.post(new java.lang.Runnable({ run: function () { let s = 0; for (let k = 0; k < 20000; k++) s += k; } }));
    sleep(100);
}
"""

SCRIPTS = {
    'startup.js': STARTUP,
    'setting.js': SETTING,
    'stats.js': STATS,
    'normal.js': NORMAL,
    'setup.js': (
        f"let path = String(context.getFilesDir().getAbsolutePath()) + '/{PREFIX}startup.js';{NL}"
        f"if (tasks.queryIntentTasks({{ path: path, action: '{STARTUP_ACTION}' }}).length === 0) {{{NL}"
        f"    tasks.addIntentTask({{ path: path, action: '{STARTUP_ACTION}' }});{NL}"
        f"}}{NL}"
        f"files.write(String(context.getFilesDir().getAbsolutePath()) + '/{PREFIX}result.txt', "
        f"'setup ' + tasks.queryIntentTasks({{ path: path }}).length);{NL}"
    ),
    'teardown.js': (
        f"let path = String(context.getFilesDir().getAbsolutePath()) + '/{PREFIX}startup.js';{NL}"
        f"tasks.queryIntentTasks({{ path: path }}).forEach(t => tasks.removeIntentTask(t.id));{NL}"
        f"files.write(String(context.getFilesDir().getAbsolutePath()) + '/{PREFIX}result.txt', "
        f"'teardown ' + tasks.queryIntentTasks({{ path: path }}).length);{NL}"
    ),
}
STATE_FILES = ('marks.txt', 'alive.txt', 'trigger.txt', 'crashes.txt', 'setting.txt', 'result.txt')


def adb(serial, *args, check=True, timeout=1800, data=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout, input=data)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace(chr(13), '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def run_as(serial, command):
    return shell(serial, f'run-as {PKG} sh -c "{command}"')


def md5(path):
    return hashlib.md5(Path(path).read_bytes()).hexdigest()


def apk_paths(serial):
    return [line.split(':', 1)[1].strip() for line in shell(serial, f'pm path {PKG}').splitlines() if line.startswith('package:')]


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


def a11y_settings(serial):
    return {name: shell(serial, f'settings get secure {name}').strip()
            for name in ('enabled_accessibility_services', 'accessibility_enabled')}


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
    meta = {'versionCode': version_code(serial), 'md5': entries, 'a11y': a11y_settings(serial)}
    (target / 'backup.json').write_text(json.dumps(meta, indent=2))
    print(f"backup: {'PASS' if entries else 'FAIL'} versionCode {meta['versionCode']}, md5 " + ', '.join(v[:8] for v in entries.values()))
    return 0 if entries else 1


def install(serial, apk, fresh):
    if fresh:
        shell(serial, f'pm uninstall {PKG}')
    out = adb(serial, 'install', '-r', '-t', '-d', str(apk), check=False)
    ok = 'Success' in out
    if ok and fresh:
        # A fresh host has no storage access, and RunIntentActivity then runs no script at all. Grant only that, as a
        # user does on the first launch (all files access on Android 11+, the storage permissions before).
        sdk = int(shell(serial, 'getprop ro.build.version.sdk').strip() or 0)
        if sdk >= 30:
            shell(serial, f'appops set --uid {PKG} MANAGE_EXTERNAL_STORAGE allow')
        else:
            for name in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
                shell(serial, f'pm grant {PKG} android.permission.{name}')
        if sdk >= 33:
            # 6.7.0 asks for it on the first launch, and the permission dialog left in the task then hides the host.
            shell(serial, f'pm grant {PKG} android.permission.POST_NOTIFICATIONS')
    print(f"install {Path(apk).name} (md5 {md5(apk)[:8]}{', fresh, storage access granted' if fresh else ''}): "
          f"{'PASS' if ok else 'FAIL ' + out.strip()[-200:]}, versionCode {version_code(serial)}")
    return 0 if ok else 1


def host_pid(serial):
    return shell(serial, f'pidof {PKG}').strip().split(' ')[0]


def device_epoch(serial):
    return float(shell(serial, 'date +%s.%N').strip()[:14])


def push_scripts(serial):
    for name, body in SCRIPTS.items():
        adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{PREFIX}{name}"', data=body.encode('utf-8'))


def put_file(serial, name, text):
    # Written to a temporary name and renamed: the startup script polls these files and deletes what it reads, so a file
    # that "cat >" has created but not yet filled would be read as empty and the trigger lost.
    tmp = f'files/{PREFIX}{name}.part'
    adb(serial, 'shell', f'run-as {PKG} sh -c "cat > {tmp} && mv -f {tmp} files/{PREFIX}{name}"', data=text.encode('utf-8'))


def read_file(serial, name):
    return run_as(serial, f'cat files/{name} 2>/dev/null')


def run_script(serial, name):
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{PREFIX}{name}')


def run_for_result(serial, name, prefix, timeout=30):
    run_as(serial, f'rm -f files/{PREFIX}result.txt')
    run_script(serial, name)
    return wait_for(lambda: (lambda t: t if t.startswith(prefix) else None)(read_file(serial, f'{PREFIX}result.txt').strip()), timeout)


def launcher_activity(serial):
    out = shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    return lines[0] if lines else f'{PKG}/org.autojs.autojs.ui.main.MainActivity'


def wait_for(predicate, timeout, interval=0.5):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def marks(serial):
    rows = []
    for line in read_file(serial, f'{PREFIX}marks.txt').splitlines():
        parts = line.split()
        if len(parts) >= 4 and parts[0] in ('start', 'trigger'):
            rows.append({'kind': parts[0], 'pid': parts[1], 't': int(parts[2]) / 1000, 'mode': parts[3] if parts[0] == 'trigger' else '',
                         'importance': parts[-1]})
    return rows


def events(serial, since):
    """am_* events of the host's main process since the epoch `since`: (epoch, tag, fields)."""
    out = adb(serial, 'logcat', '-b', 'events', '-d', '-v', 'epoch', '-T', f'{since:.3f}', check=False)
    rows = []
    for line in out.splitlines():
        match = re.match(r'\s*(\d+\.\d+)\s+(?:\d+\s+)?\d+\s+\d+\s+[VDIWEF]\s+(am_\w+)\s*:\s*\[(.*)\]\s*$', line)
        if match and PKG in match.group(3):
            rows.append((float(match.group(1)), match.group(2), match.group(3).split(',')))
    return rows


def am_lines(serial, since, words):
    out = adb(serial, 'logcat', '-b', 'main,system', '-d', '-v', 'epoch', '-T', f'{since:.3f}', check=False)
    rows = []
    for line in out.splitlines():
        match = re.match(r'\s*(\d+\.\d+)\s+(?:\d+\s+)?\d+\s+\d+\s+[VDIWEF]\s+(ActivityManager|BroadcastQueue|ActiveServices)\s*:\s?(.*)$', line)
        if match and PKG in match.group(3) and any(w in match.group(3) for w in words):
            rows.append((float(match.group(1)), match.group(3)))
    return rows


def kept_armed_relaunch(serial, since):
    """Whether the restart of the watchdog kept the relaunch armed at the first report (Q92) instead of a new alarm."""
    out = adb(serial, 'logcat', '-b', 'main', '-d', '-v', 'epoch', '-T', f'{since:.3f}', '-s', 'MainThreadWatchdog', check=False)
    return 'Keeping the relaunch armed' in out


def reports(serial):
    """Hang reports of a watchdog build: [(wall seconds, kind, name)]."""
    rows = []
    for name in run_as(serial, f'ls files/{REPORTS}').split():
        match = re.match(r'hang-(\d+)(?:-\d+)?-([a-z_-]+)\.txt$', name)
        if match:
            # Kind ids use hyphens ("restart-skipped"); the checks below compare them with underscores.
            rows.append((int(match.group(1)) / 1000, match.group(2).replace('-', '_'), name))
    return sorted(rows)


def main_stack_frames(serial, name):
    """Number of frames listed under the main thread of a report and whether one of them is in the script engine."""
    lines = run_as(serial, f'cat files/{REPORTS}/{name}').splitlines()
    try:
        start = next(i for i, line in enumerate(lines) if line.startswith('"main" '))
    except StopIteration:
        return 0, False
    frames = []
    for line in lines[start + 1:]:
        if not line.startswith('    at '):
            break
        frames.append(line)
    return len(frames), any('org.mozilla.javascript' in f for f in frames)


def enable_a11y(serial):
    shell(serial, f'settings put secure enabled_accessibility_services {A11Y_SERVICE}')
    shell(serial, 'settings put secure accessibility_enabled 1')
    bound = wait_for(lambda: 'label=AutoJs6' in shell(serial, 'dumpsys accessibility | grep -i "Bound services"'), 20, 1.0)
    if not bound:
        shell(serial, 'settings put secure enabled_accessibility_services null')
        time.sleep(1)
        shell(serial, f'settings put secure enabled_accessibility_services {A11Y_SERVICE}')
        bound = wait_for(lambda: 'label=AutoJs6' in shell(serial, 'dumpsys accessibility | grep -i "Bound services"'), 20, 1.0)
    return bool(bound)


def screen(serial, on):
    shell(serial, 'input keyevent KEYCODE_WAKEUP' if on else 'input keyevent KEYCODE_SLEEP')
    if on:
        shell(serial, 'wm dismiss-keyguard')
    time.sleep(1.5)


class Session:
    def __init__(self, serial, args):
        self.serial = serial
        self.args = args
        self.watchdog = False
        self.label = ''

    # A new host process with the startup task running, in the foreground or the background.
    def new_process(self, foreground, screen_on=True, clear_reports=True):
        serial = self.serial
        screen(serial, True)
        shell(serial, f'am force-stop {PKG}')
        run_as(serial, f'rm -f files/{PREFIX}trigger.txt files/{PREFIX}crashes.txt')
        if clear_reports:
            run_as(serial, f'rm -rf files/{REPORTS}')
        since = device_epoch(serial)
        if self.args.a11y and not enable_a11y(serial):
            print('  accessibility service: FAIL not bound')
        shell(serial, f'am start -W -f 0x10008000 -n {launcher_activity(serial)}')
        pid = wait_for(lambda: (lambda p: p if any(m['kind'] == 'start' and m['pid'] == p for m in marks(serial)) else None)(host_pid(serial)), 60, 1.0)
        if not pid:
            return None, since
        time.sleep(2)
        if not foreground:
            shell(serial, 'input keyevent KEYCODE_HOME')
            time.sleep(2)
        if not screen_on:
            screen(serial, False)
        return pid, since

    def trigger(self, pid, mode):
        before = len([m for m in marks(self.serial) if m['kind'] == 'trigger'])
        put_file(self.serial, 'trigger.txt', mode)
        mark = wait_for(lambda: (lambda ts: ts[-1] if len(ts) > before and ts[-1]['pid'] == pid else None)(
            [m for m in marks(self.serial) if m['kind'] == 'trigger']), 15, 0.5)
        if not mark:
            # Why not: is the startup script still polling (alive.txt), and is the trigger file still waiting?
            alive = (read_file(self.serial, f'{PREFIX}alive.txt') or '').split()
            age = f'{device_epoch(self.serial) - int(alive[1]) / 1000:.1f} s ago by pid {alive[0]}' if len(alive) == 2 else 'never'
            waiting = bool(read_file(self.serial, f'{PREFIX}trigger.txt'))
            print(f'  trigger not taken: host pid {host_pid(self.serial)} (expected {pid}), alive.txt written {age}, '
                  f"trigger file {'still waiting' if waiting else 'gone'}")
        return mark

    def observe(self, pid, t0, since, seconds, stop_when=None):
        """Watches for `seconds` after the trigger (or until stop_when(state) is true) and gathers what happened to pid."""
        serial = self.serial
        deadline = time.time() + seconds
        while time.time() < deadline:
            time.sleep(2)
            if stop_when and stop_when(self.state(pid, t0, since)):
                break
        return self.state(pid, t0, since)

    def state(self, pid, t0, since):
        serial = self.serial
        ev = events(serial, since)
        rel = lambda t: round(t - t0, 1)
        starts = [m for m in marks(serial) if m['kind'] == 'start' and m['t'] >= t0]
        procs = [(t, f) for t, tag, f in ev if tag == 'am_proc_start' and len(f) >= 5 and f[3] == PKG and t >= t0 - 1]
        hosting = {}
        for t, f in procs:
            hosting[f[1]] = (rel(t), ','.join(f[4:])[:90])
        return {
            'anr': next((rel(t) for t, tag, f in ev if tag == 'am_anr' and f[1] == pid), None),
            'anr_reason': next((','.join(f[4:])[:80] for t, tag, f in ev if tag == 'am_anr' and f[1] == pid), ''),
            'crashes': [(rel(t), f[0]) for t, tag, f in ev if tag == 'am_crash'],
            'died': next((rel(t) for t, tag, f in ev if tag == 'am_proc_died' and f[1] == pid), None),
            'kill': next(((rel(t), ','.join(f[3:])[:80]) for t, tag, f in ev if tag == 'am_kill' and f[1] == pid), None),
            'alive': host_pid(serial) == pid,
            'starts': [(rel(m['t']), m['pid'], hosting.get(m['pid'], (None, '?'))[1], m['importance']) for m in starts],
            'procs': [(rel(t), f[1], ','.join(f[4:])[:90]) for t, f in procs],
            'reports': [(rel(t), kind, name) for t, kind, name in reports(serial) if t >= t0 - 1] if self.watchdog else [],
            'am': [(rel(t), m[:110]) for t, m in am_lines(serial, since, ('crash', 'bad', 'Skipping', 'restart', 'Killing', 'died', 'ANR'))
                   if t >= t0 - 1][:6],
            'now': rel(device_epoch(serial)),
        }

    def describe(self, s):
        parts = [f"anr {s['anr']} s ({s['anr_reason']})" if s['anr'] is not None else 'anr none',
                 f"crashes {len(s['crashes'])}" + (f" at {', '.join(str(c[0]) for c in s['crashes'])} s" if s['crashes'] else ''),
                 f"died {s['died']} s" if s['died'] is not None else ('process alive' if s['alive'] else 'died (no event)'),
                 ]
        if s['kill']:
            parts.append(f"am_kill {s['kill'][0]} s ({s['kill'][1]})")
        parts.append('relaunch ' + ('; '.join(f'{t} s pid {p} by {h} (importance {i})' for t, p, h, i in s['starts']) if s['starts'] else 'none'))
        other = [p for p in s['procs'] if p[1] not in {x[1] for x in s['starts']}]
        if other:
            parts.append('process starts without the startup task ' + '; '.join(f'{t} s pid {p} by {h}' for t, p, h in other))
        if self.watchdog:
            parts.append('reports ' + (', '.join(f'{k} {t} s' for t, k, _ in s['reports']) or 'none'))
        return ', '.join(parts)

    def print_am(self, s):
        for t, line in s['am']:
            print(f'    am {t} s: {line}')

    def set_restart(self, value):
        if not self.watchdog:
            return True
        put_file(self.serial, 'setting.txt', value)
        result = run_for_result(self.serial, 'setting.js', 'setting')
        return bool(result) and result.startswith(f'setting {value} ')

    # Scenarios.
    def hang(self, name, foreground):
        threshold = 60
        if not self.set_restart('60s'):
            return f'{name}: FAIL could not set the restart threshold', False
        pid, since = self.new_process(foreground, screen_on=foreground)
        if not pid:
            return f'{name}: FAIL no host process with the startup task', False
        mark = self.trigger(pid, 'hang')
        if not mark:
            return f'{name}: FAIL the startup script did not take the trigger', False
        t0 = mark['t']
        if foreground:
            time.sleep(2)
            shell(self.serial, 'input keyevent KEYCODE_DPAD_DOWN')
        wait = self.args.wait or (threshold + 40 if self.watchdog else 240)
        # The system may end the hung process before the threshold (on Android 13 an ANR of a background job after about
        # 40 s); the relaunch the watchdog armed at its first report (Q92) then starts it, with no restart report.
        ended_first = lambda st: st['died'] is not None and st['died'] < threshold
        s = self.observe(pid, t0, since, wait, stop_when=lambda st: st['starts'] and (
            not self.watchdog or len(st['reports']) >= 2 or ended_first(st)))
        head = f"{name}: trigger importance {mark['importance']}, " + self.describe(s)
        if not self.watchdog:
            return f'{head} [INFO observed for {s["now"]} s]', True
        unresponsive = next((r for r in s['reports'] if r[1] == 'unresponsive'), None)
        restart = next((r for r in s['reports'] if r[1] == 'restart'), None)
        frames, in_engine = main_stack_frames(self.serial, unresponsive[2]) if unresponsive else (0, False)
        relaunch = s['starts'][0] if s['starts'] else None
        armed = (restart is None and ended_first(s) and relaunch is not None and 'HangRelaunchReceiver' in str(relaunch[2]))
        # Either path leaves a restart notice for the next launch (written by the old process or by the relaunched one).
        notice = 'kind=restart' in read_file(self.serial, f'{REPORTS}/notice.properties')
        ok = (unresponsive is not None and unresponsive[0] <= 13 and frames > 0 and in_engine and (restart is not None or armed)
              and notice and relaunch is not None and relaunch[0] <= threshold + RESTART_SLACK)
        path = 'armed relaunch after the system ended the process' if armed else ('watchdog restart' if restart else 'no restart')
        if restart and kept_armed_relaunch(self.serial, since):
            path += ' (armed relaunch kept)'
        return (f"{head}, main stack {frames} frames{' (script engine)' if in_engine else ''}, {path}, "
                f"restart notice {'written' if notice else 'missing'} [{'PASS' if ok else 'FAIL'}]"), ok

    def stop(self, name):
        serial = self.serial
        seconds = self.args.stop_seconds
        pid, since = self.new_process(False)
        if not pid:
            return f'{name}: FAIL no host process with the startup task', False
        freezes_before = read_file(serial, f'{REPORTS}/freezes.txt').strip().splitlines() if self.watchdog else []
        t0 = device_epoch(serial)
        run_as(serial, f'kill -STOP {pid}')
        state = lambda: (shell(serial, f'cat /proc/{pid}/stat').split(') ')[-1:] or [''])[0][:1]
        if state() != 'T':
            shell(serial, f'su 0 kill -STOP {pid}')
        if state() != 'T':
            shell(serial, f'run-as {PKG} kill -CONT {pid}')
            return f'{name}: FAIL could not stop pid {pid} (state {state()})', False
        died_at = None
        deadline = time.time() + seconds
        while time.time() < deadline:
            time.sleep(10)
            if host_pid(serial) != pid:
                died_at = round(device_epoch(serial) - t0, 1)
                break
        if died_at is None:
            run_as(serial, f'kill -CONT {pid}')
            if state() == 'T':
                shell(serial, f'su 0 kill -CONT {pid}')
        # A relaunched process needs some seconds before its startup task writes the mark (about 10 s for 6.7.0 started
        # by the accessibility service), so wait for it; a process still alive 30 s after the resume ends the wait.
        s = self.observe(pid, t0, since, 75, stop_when=lambda st: st['starts'] or (st['alive'] and st['now'] >= seconds + 30))
        head = f"{name}: stopped {seconds} s, " + (f'gone at {died_at} s, ' if died_at is not None else '') + self.describe(s)
        alive_after = s['alive']
        if not self.watchdog:
            return f'{head} [INFO]', True
        freezes = read_file(serial, f'{REPORTS}/freezes.txt').strip().splitlines()
        new = [line for line in freezes if line not in freezes_before]
        frozen = max((int(line.split(',')[1]) for line in new if len(line.split(',')) >= 3), default=0) / 1000
        # A freeze is only recorded (Roadmap Q90): the record is what the "Hang reports" page lists, and no notice is
        # written for it, so neither the next launch nor the one after it has anything to show.
        written = 'kind=' in read_file(serial, f'{REPORTS}/notice.properties')
        shell(serial, f'am start -W -n {launcher_activity(serial)}')
        time.sleep(5)
        if self.args.screenshot:
            shot = Path(self.args.screenshot) / f'{self.label}-c-launch.png'
            shot.parent.mkdir(parents=True, exist_ok=True)
            shot.write_bytes(subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
        shell(serial, 'input keyevent KEYCODE_HOME')
        time.sleep(2)
        shell(serial, f'am start -W -n {launcher_activity(serial)}')
        time.sleep(4)
        later = 'kind=' in read_file(serial, f'{REPORTS}/notice.properties')
        ok = alive_after and bool(new) and abs(frozen - seconds) <= max(15, seconds * 0.1) and not written and not later
        return (f"{head}, freeze recorded {frozen:.0f} s ({len(new)} new), notice {'written' if written else 'none'}"
                f"{', a notice on a later launch' if later else ''} [{'PASS' if ok else 'FAIL'}]"), ok

    def crash(self, name):
        serial = self.serial
        pid, since = self.new_process(False, screen_on=False)
        if not pid:
            return f'{name}: FAIL no host process with the startup task', False
        if self.args.crashes > 1:
            put_file(serial, 'crashes.txt', str(self.args.crashes - 1))
        mark = self.trigger(pid, 'crash')
        if not mark:
            return f'{name}: FAIL the startup script did not take the trigger', False
        t0 = mark['t']
        s = self.observe(pid, t0, since, self.args.wait or 150)
        last = s['starts'][-1][1] if s['starts'] else pid
        alive = host_pid(serial)
        end = f", host at the end {'pid ' + alive if alive else 'not running'}" + (' (last relaunch)' if alive and alive == last and s['starts'] else '')
        self.print_am(s)
        return f"{name}: " + self.describe(s) + end + ' [INFO]', True

    def off(self, name):
        if not self.watchdog:
            return f'{name}: SKIP no watchdog in this build', True
        if not self.set_restart('off'):
            return f'{name}: FAIL could not turn the restart off', False
        pid, since = self.new_process(False, screen_on=False)
        mark = self.trigger(pid, 'hang') if pid else None
        if not mark:
            self.set_restart('60s')
            return f'{name}: FAIL no hang', False
        s = self.observe(mark['pid'], mark['t'], since, 60 + RESTART_SLACK)
        shell(self.serial, f'am force-stop {PKG}')
        unresponsive = [r for r in s['reports'] if r[1] == 'unresponsive']
        # The system may still kill a hung background process (bg ANR) and start it again (a11y service, WorkManager);
        # 'off' only means the watchdog itself neither writes a restart report nor relaunches the host.
        ours = [x for x in s['starts'] if 'HangRelaunchReceiver' in str(x[2])]
        ok = bool(unresponsive) and not ours and not any(r[1] == 'restart' for r in s['reports'])
        self.new_process(True, clear_reports=False)
        restored = self.set_restart('60s')
        return f"{name}: restart off, " + self.describe(s) + f"{'' if restored else ', setting NOT restored'} [{'PASS' if ok and restored else 'FAIL'}]", ok and restored

    def storm(self, name):
        if not self.watchdog:
            return f'{name}: SKIP no watchdog in this build', True
        if not self.set_restart('30s'):
            return f'{name}: FAIL could not set 30 s', False
        pid, since = self.new_process(False, screen_on=False)
        results = []
        for episode in range(1, 4):
            mark = self.trigger(pid, 'hang') if pid else None
            if not mark:
                results.append(f'#{episode} no hang')
                break
            s = self.observe(pid, mark['t'], since, 30 + RESTART_SLACK + 10, stop_when=lambda st: bool(st['starts']))
            kinds = [r[1] for r in s['reports']]
            relaunch = s['starts'][0] if s['starts'] else None
            results.append(f"#{episode} {'/'.join(kinds) or 'no report'}, " + (f'relaunch {relaunch[0]} s' if relaunch else 'no relaunch'))
            if not relaunch:
                break
            pid = relaunch[1]
            time.sleep(3)
        shell(self.serial, f'am force-stop {PKG}')
        ok = (len(results) == 3 and 'relaunch' in results[0] and 'no relaunch' not in results[0] and 'no relaunch' not in results[1]
              and 'restart_skipped' in results[2] and 'no relaunch' in results[2])
        self.new_process(True, clear_reports=False)
        restored = self.set_restart('60s')
        return f"{name}: threshold 30 s, " + '; '.join(results) + f"{'' if restored else ', setting NOT restored'} [{'PASS' if ok and restored else 'FAIL'}]", ok and restored

    def quiet(self, name):
        if not self.watchdog:
            return f'{name}: SKIP no watchdog in this build', True
        serial = self.serial
        pid, since = self.new_process(True)
        if not pid:
            return f'{name}: FAIL no host process', False
        t0 = device_epoch(serial)
        end = time.time() + self.args.quiet_seconds
        rounds = 0
        while time.time() < end:
            rounds += 1
            run_script(serial, 'normal.js')
            time.sleep(5)
            shell(serial, 'input keyevent KEYCODE_HOME')
            time.sleep(3)
            screen(serial, False)
            time.sleep(min(60, max(5, end - time.time())))
            screen(serial, True)
            shell(serial, f'am start -W -n {launcher_activity(serial)}')
            time.sleep(5)
        stats = run_for_result(serial, 'stats.js', 'stats') or 'stats none'
        bad = [r for r in reports(serial) if r[0] >= t0 - 1 and r[1] in ('unresponsive', 'restart', 'restart_skipped')]
        same = host_pid(serial) == pid
        ok = not bad and same
        return (f"{name}: {self.args.quiet_seconds} s normal use ({rounds} rounds), hang reports {len(bad)}, process "
                f"{'unchanged' if same else 'changed'}, {stats.split(' ', 2)[-1]} [{'PASS' if ok else 'FAIL'}]"), ok


def run(serial, args, scenarios):
    session = Session(serial, args)
    session.label = f'{version_code(serial)}'
    shell(serial, f'am force-stop {PKG}')
    push_scripts(serial)
    run_as(serial, f'rm -f files/{PREFIX}marks.txt')
    shell(serial, f'am start -W -f 0x10008000 -n {launcher_activity(serial)}')
    time.sleep(3)
    setup = run_for_result(serial, 'setup.js', 'setup', 45)
    if setup != 'setup 1':
        print(f'setup: FAIL startup task not registered ({setup})')
        return 1
    stats = run_for_result(serial, 'stats.js', 'stats') or ''
    session.watchdog = bool(stats) and 'unsupported' not in stats
    print(f"setup: PASS host versionCode {session.label}, startup intent task registered, "
          f"{'watchdog present' if session.watchdog else 'no watchdog (observed only)'}"
          f"{', accessibility service enabled for every process' if args.a11y else ''}")
    failures = 0
    table = {'a': lambda: session.hang('a', False), 'b': lambda: session.hang('b', True), 'c': lambda: session.stop('c'),
             'd': lambda: session.crash('d'), 'o': lambda: session.off('o'), 's': lambda: session.storm('s'),
             'q': lambda: session.quiet('q')}
    for scenario in scenarios:
        if scenario not in table:
            print(f'{scenario}: FAIL unknown scenario')
            failures += 1
            continue
        line, ok = table[scenario]()
        print(line)
        failures += not ok
        shell(serial, f'am force-stop {PKG}')
        screen(serial, True)
    return failures


def restore(serial, args, source):
    failures = 0
    screen(serial, True)
    shell(serial, f'am force-stop {PKG}')
    push_scripts(serial)
    shell(serial, f'am start -W -f 0x10008000 -n {launcher_activity(serial)}')
    time.sleep(3)
    done = run_for_result(serial, 'teardown.js', 'teardown', 30)
    ok = done == 'teardown 0'
    failures += not ok
    print(f"teardown: {'PASS' if ok else 'FAIL'} startup task removed ({done})")
    shell(serial, f'am force-stop {PKG}')
    names = ' '.join(f'files/{PREFIX}{n}' for n in [*SCRIPTS, *STATE_FILES])
    run_as(serial, f'rm -f {names}')
    if args.clear_reports:
        run_as(serial, f'rm -rf files/{REPORTS}')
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
        print(f"restore host: {'PASS' if ok else 'FAIL'} versionCode {version_code(serial)}, md5 " + ', '.join(v[:8] for v in now))
        for name, value in meta.get('a11y', {}).items():
            shell(serial, f'settings put secure {name} {value}' if value and value != 'null' else f'settings delete secure {name}')
        same = a11y_settings(serial) == {k: (v if v else 'null') for k, v in meta.get('a11y', {}).items()}
        failures += not same
        print(f"restore accessibility settings: {'PASS' if same else 'FAIL'}")
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--backup')
    parser.add_argument('--install')
    parser.add_argument('--fresh', action='store_true')
    parser.add_argument('--a11y', action='store_true')
    parser.add_argument('--run')
    parser.add_argument('--wait', type=int, default=0, help='seconds to watch after a trigger (default per scenario)')
    parser.add_argument('--stop-seconds', type=int, default=600)
    parser.add_argument('--crashes', type=int, default=2)
    parser.add_argument('--quiet-seconds', type=int, default=300)
    parser.add_argument('--screenshot', help='directory for a screenshot of the launch after the freeze in c, which shows no notice (not printed)')
    parser.add_argument('--restore')
    parser.add_argument('--teardown', action='store_true')
    parser.add_argument('--clear-reports', action='store_true')
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    failures = 0
    if args.backup:
        failures += backup(args.serial, args.backup)
    if args.install:
        failures += install(args.serial, args.install, args.fresh)
    if args.run:
        failures += run(args.serial, args, [s.strip() for s in args.run.split(',') if s.strip()])
    if args.restore or args.teardown:
        failures += restore(args.serial, args, args.restore)
    raise SystemExit(1 if failures else 0)


if __name__ == '__main__':
    main()
