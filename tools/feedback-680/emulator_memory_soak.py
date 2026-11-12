#!/usr/bin/env python3
"""Memory soak of a selector find() loop on an emulator (feedback-680 P20.1, F34).

A group member's emulator process on the PC (VirtualBox based) grew by several GB after hours of a script that runs
`className("android.widget.Button").packageName(pkg).find()` every 500 ms, while the host PSS inside the guest stayed
normal. This script runs the same loop on an official AVD (qemu) and samples, every few minutes:

  host         PSS, Java heap, native heap (App Summary), Dalvik / native heap alloc, views, binders
  target app   PSS of the app whose window the selector searches (it serves the accessibility node queries)
  system       system_server PSS, MemAvailable / MemFree / Cached of /proc/meminfo
  PC           working set, private bytes and peak working set of the qemu process of this emulator only (found by the
               parent PID given with --emulator-pid, never a sum over process names: other sessions run emulators too)
  loop         iterations, the size of the last find() result, find() errors, the resumed activity, a11y bound

Phases (each sampled at its start and then every --interval-s):

  setup      disable the Play Store (its auto updates kill the host; --keep-play-store), install --apk (optional),
             grant storage access, start the host, enable its accessibility service and wait
             until it is bound, keep the screen on, bring the target activity to the front
  baseline   --baseline-min minutes without any script (the idle control)
  soak       --soak-min minutes of the find() loop (--find-interval-ms between calls); at the end one more sample after
             asking the host process to collect garbage (SIGUSR1 through run-as, debug builds only)
  post       the loop is stopped (stop file), then --post-min minutes of samples to see whether anything falls back

Usage:
  emulator_memory_soak.py --serial emulator-5860 --emulator-pid 46656 --apk app-x86_64-debug.apk \\
      --target com.android.settings/.Settings --target-pkg com.android.settings --csv out.csv
  emulator_memory_soak.py ... --probe        only report how many buttons the selector finds in the target, then exit
  emulator_memory_soak.py --report out.csv   Markdown table of the samples, per-phase summary and least-squares slopes

Output: one line per sample with the key numbers, PASS / FAIL of the setup steps, and a summary of the change of every
metric per phase (first -> last, per hour). The CSV holds all samples.
"""

import argparse
import csv
import ctypes
import ctypes.wintypes as wt
import json
import re
import subprocess
import sys
import time
from datetime import datetime
from pathlib import Path

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
A11Y_SERVICE = f'{PKG}/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher'
PLAY_STORE = 'com.android.vending'
FILES = f'/data/user/0/{PKG}/files'
PREFIX = 'f680p20_'

SOAK_JS = r'''
'use strict';
let dir = context.getFilesDir().getAbsolutePath();
let progress = files.join(dir, '%(prefix)sprogress.txt');
let stop = files.join(dir, '%(prefix)sstop');
let pkg = '%(target_pkg)s';
let durationMs = %(duration_ms)d;
let intervalMs = %(interval_ms)d;
let t0 = Date.now(), n = 0, found = -1, errors = 0, lastError = '';
files.remove(stop);
auto();
files.write(progress, ['running', n, found, errors, Date.now(), lastError].join('\t'));
while (Date.now() - t0 < durationMs && !files.exists(stop)) {
    try {
        found = className('android.widget.Button').packageName(pkg).find().size();
    } catch (e) {
        errors++;
        lastError = String(e).replace(/\s+/g, ' ').slice(0, 160);
    }
    n++;
    if (n %% 20 === 0) files.write(progress, ['running', n, found, errors, Date.now(), lastError].join('\t'));
    sleep(intervalMs);
}
files.write(progress, ['done', n, found, errors, Date.now(), lastError].join('\t'));
'''

PROBE_JS = r'''
'use strict';
let dir = context.getFilesDir().getAbsolutePath();
let out = files.join(dir, '%(prefix)sprobe.txt');
auto();
let pkg = '%(target_pkg)s';
let all = packageName(pkg).find();
let buttons = className('android.widget.Button').packageName(pkg).find();
let names = [];
buttons.forEach(b => names.push(String(b.text() || b.desc() || b.id() || '?')));
files.write(out, ['probe', all.size(), buttons.size(), names.join(' | ')].join('\t'));
'''


# --- adb helpers --------------------------------------------------------------------------------------------------

def adb(serial, *args, check=True, data=None, timeout=120):
    proc = subprocess.run(['adb', '-s', serial, *args], input=data, capture_output=True, timeout=timeout)
    out = proc.stdout.decode('utf-8', 'replace')
    if check and proc.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {proc.stderr.decode('utf-8', 'replace').strip()[-300:]}")
    return out


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def run_as(serial, command):
    return shell(serial, f"run-as {PKG} sh -c '{command}'")


def put_file(serial, name, text):
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{name}"', data=text.encode('utf-8'))


def read_file(serial, name):
    return run_as(serial, f'cat files/{name} 2>/dev/null').strip()


def wait_for(predicate, timeout, interval=1.0):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def pid_of(serial, name):
    return shell(serial, f'pidof {name}').strip().split(' ')[0]


def launcher_activity(serial):
    out = shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    return lines[0] if lines else f'{PKG}/org.autojs.autojs.ui.main.MainActivity'


def a11y_bound(serial):
    return 'label=AutoJs6' in shell(serial, 'dumpsys accessibility | grep -i "Bound services"')


def resumed_activity(serial):
    out = shell(serial, 'dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity"')
    match = re.search(r'u0 (\S+)', out)
    return match.group(1) if match else '?'


def start_target(serial, target):
    if '/' in target:
        shell(serial, f'am start -n {target}')
    else:
        shell(serial, f'am start -a {target}')


# --- parsing ------------------------------------------------------------------------------------------------------

def parse_meminfo(text):
    """Numbers (KB) from `dumpsys meminfo <pid>`; missing values are None."""

    def first(pattern):
        match = re.search(pattern, text, re.M)
        return int(match.group(1)) if match else None

    def heap_alloc(row):
        # Table row: name, then Pss Total, Private Dirty, Private Clean, SwapPss Dirty, [Rss Total], Heap Size, Alloc, Free.
        match = re.search(rf'^\s*{row}\s+([\d\s]+)$', text, re.M)
        if not match:
            return None
        numbers = match.group(1).split()
        return int(numbers[-2]) if len(numbers) >= 3 else None

    total = first(r'TOTAL PSS:\s+(\d+)') or first(r'^\s*TOTAL:\s+(\d+)') or first(r'^\s*TOTAL\s+(\d+)')
    return {
        'pss': total,
        'java': first(r'Java Heap:\s+(\d+)'),
        'native': first(r'Native Heap:\s+(\d+)'),
        'dalvik_alloc': heap_alloc('Dalvik Heap'),
        'native_alloc': heap_alloc('Native Heap'),
        'views': first(r'Views:\s+(\d+)'),
        'local_binders': first(r'Local Binders:\s+(\d+)'),
        'proxy_binders': first(r'Proxy Binders:\s+(\d+)'),
    }


def meminfo(serial, pid):
    if not pid:
        return parse_meminfo('')
    return parse_meminfo(shell(serial, f'dumpsys meminfo {pid}', timeout=180))


def proc_meminfo(serial):
    text = shell(serial, 'cat /proc/meminfo')
    values = {}
    for key in ('MemAvailable', 'MemFree', 'Cached'):
        match = re.search(rf'^{key}:\s+(\d+)', text, re.M)
        values[key] = int(match.group(1)) if match else None
    return values


# --- PC side: the qemu process of this emulator -------------------------------------------------------------------

class PROCESS_MEMORY_COUNTERS_EX(ctypes.Structure):
    _fields_ = [('cb', wt.DWORD), ('PageFaultCount', wt.DWORD), ('PeakWorkingSetSize', ctypes.c_size_t),
                ('WorkingSetSize', ctypes.c_size_t), ('QuotaPeakPagedPoolUsage', ctypes.c_size_t),
                ('QuotaPagedPoolUsage', ctypes.c_size_t), ('QuotaPeakNonPagedPoolUsage', ctypes.c_size_t),
                ('QuotaNonPagedPoolUsage', ctypes.c_size_t), ('PagefileUsage', ctypes.c_size_t),
                ('PeakPagefileUsage', ctypes.c_size_t), ('PrivateUsage', ctypes.c_size_t)]


def qemu_pid(emulator_pid):
    command = (f"Get-CimInstance Win32_Process -Filter 'ParentProcessId={emulator_pid}' | "
               f"Where-Object {{ $_.Name -like 'qemu-system*' }} | Select-Object -First 1 -ExpandProperty ProcessId")
    out = subprocess.run(['powershell', '-NoProfile', '-Command', command], capture_output=True, text=True).stdout.strip()
    return int(out) if out.isdigit() else None


def process_memory(pid):
    """(working set, private bytes, peak working set) in MB, or Nones when the process is gone."""
    if not pid:
        return None, None, None
    kernel32 = ctypes.WinDLL('kernel32', use_last_error=True)
    psapi = ctypes.WinDLL('psapi', use_last_error=True)
    kernel32.OpenProcess.restype = wt.HANDLE
    handle = kernel32.OpenProcess(0x1000 | 0x0010, False, pid)  # PROCESS_QUERY_LIMITED_INFORMATION | PROCESS_VM_READ
    if not handle:
        return None, None, None
    try:
        counters = PROCESS_MEMORY_COUNTERS_EX()
        counters.cb = ctypes.sizeof(counters)
        if not psapi.GetProcessMemoryInfo(handle, ctypes.byref(counters), counters.cb):
            return None, None, None
        mb = 1024 * 1024
        return (round(counters.WorkingSetSize / mb, 1), round(counters.PrivateUsage / mb, 1),
                round(counters.PeakWorkingSetSize / mb, 1))
    finally:
        kernel32.CloseHandle(handle)


# --- sampling -----------------------------------------------------------------------------------------------------

FIELDS = ['time', 'phase', 'phase_min', 'host_pid', 'host_pss_kb', 'host_java_kb', 'host_native_kb', 'dalvik_alloc_kb',
          'native_alloc_kb', 'views', 'local_binders', 'proxy_binders', 'target_pss_kb', 'sys_pss_kb',
          'mem_available_kb', 'mem_free_kb', 'cached_kb', 'qemu_ws_mb', 'qemu_private_mb', 'qemu_peak_ws_mb',
          'iterations', 'found', 'find_errors', 'resumed', 'a11y_bound']


def sample(args, phase, phase_start, qemu):
    host_pid = pid_of(args.serial, PKG)
    host = meminfo(args.serial, host_pid)
    target = meminfo(args.serial, pid_of(args.serial, args.target_pkg))
    system = meminfo(args.serial, pid_of(args.serial, 'system_server'))
    mem = proc_meminfo(args.serial)
    ws, private, peak = process_memory(qemu)
    progress = read_file(args.serial, f'{PREFIX}progress.txt').split('\t')
    row = {
        'time': datetime.now().strftime('%H:%M:%S'), 'phase': phase,
        'phase_min': round((time.time() - phase_start) / 60, 1), 'host_pid': host_pid,
        'host_pss_kb': host['pss'], 'host_java_kb': host['java'], 'host_native_kb': host['native'],
        'dalvik_alloc_kb': host['dalvik_alloc'], 'native_alloc_kb': host['native_alloc'], 'views': host['views'],
        'local_binders': host['local_binders'], 'proxy_binders': host['proxy_binders'], 'target_pss_kb': target['pss'],
        'sys_pss_kb': system['pss'], 'mem_available_kb': mem['MemAvailable'], 'mem_free_kb': mem['MemFree'],
        'cached_kb': mem['Cached'], 'qemu_ws_mb': ws, 'qemu_private_mb': private, 'qemu_peak_ws_mb': peak,
        'iterations': progress[1] if len(progress) > 2 else '', 'found': progress[2] if len(progress) > 2 else '',
        'find_errors': progress[3] if len(progress) > 3 else '', 'resumed': resumed_activity(args.serial),
        'a11y_bound': int(a11y_bound(args.serial)),
    }
    with open(args.csv, 'a', newline='', encoding='utf-8') as f:
        csv.DictWriter(f, FIELDS).writerow(row)

    def mb(kb):
        return f'{kb / 1024:.1f}' if isinstance(kb, int) else '?'

    print(f"[{row['time']}] {phase:<8} {row['phase_min']:>6} min  host {mb(row['host_pss_kb'])} MB "
          f"(java {mb(row['host_java_kb'])} / native {mb(row['host_native_kb'])})  target {mb(row['target_pss_kb'])}  "
          f"system_server {mb(row['sys_pss_kb'])}  MemAvailable {mb(row['mem_available_kb'])}  "
          f"Cached {mb(row['cached_kb'])}  qemu ws {ws} / private {private} MB  "
          f"loop {row['iterations'] or '-'} found {row['found'] or '-'} err {row['find_errors'] or '-'}  "
          f"a11y {'ok' if row['a11y_bound'] else 'LOST'}  {row['resumed']}", flush=True)
    return row


def run_phase(args, phase, minutes, qemu, rows):
    start = time.time()
    end = start + minutes * 60
    while True:
        rows.append(sample(args, phase, start, qemu))
        if not rows[-1]['a11y_bound']:
            # Keep the host in the state the user has (service enabled and bound) in every phase; the CSV keeps the
            # LOST sample and the host PID, so a restart stays visible.
            print(f"re-enable accessibility service: {'PASS' if ensure_a11y(args.serial) else 'FAIL'}", flush=True)
        if args.target_pkg not in rows[-1]['resumed']:
            start_target(args.serial, args.target)
        next_at = start + len([r for r in rows if r['phase'] == phase]) * args.interval_s
        if next_at > end + 1:
            break
        time.sleep(max(0.0, next_at - time.time()))


# --- setup --------------------------------------------------------------------------------------------------------

def ensure_a11y(serial):
    shell(serial, f'settings put secure enabled_accessibility_services {A11Y_SERVICE}')
    shell(serial, 'settings put secure accessibility_enabled 1')
    if wait_for(lambda: a11y_bound(serial), 30):
        return True
    shell(serial, 'settings put secure enabled_accessibility_services null')
    time.sleep(1)
    shell(serial, f'settings put secure enabled_accessibility_services {A11Y_SERVICE}')
    return bool(wait_for(lambda: a11y_bound(serial), 30))


def setup(args):
    ok = True
    booted = wait_for(lambda: shell(args.serial, 'getprop sys.boot_completed').strip() == '1', 300, 2)
    print(f"boot completed: {'PASS' if booted else 'FAIL'}")
    if not args.keep_play_store and 'package:' in shell(args.serial, f'pm path {PLAY_STORE}'):
        # A Play image updates WebView, Maps, Photos... a few minutes after boot. The updates kill the host (it depends
        # on WebView) and add install traffic to the idle baseline. Use a -read-only instance: this does not persist.
        out = shell(args.serial, f'pm disable-user --user 0 {PLAY_STORE}')
        print(f"disable Play Store auto updates: {'PASS' if 'disabled' in out else 'FAIL ' + out.strip()[-120:]}")
    if args.apk:
        out = adb(args.serial, 'install', '-r', '-t', str(args.apk), check=False, timeout=600)
        installed = 'Success' in out
        ok &= installed
        print(f"install {Path(args.apk).name}: {'PASS' if installed else 'FAIL ' + out.strip()[-200:]}")
    version = re.search(r'versionCode=(\d+)', shell(args.serial, f'dumpsys package {PKG} | grep versionCode'))
    print(f"host versionCode: {version.group(1) if version else '?'}")
    sdk = int(shell(args.serial, 'getprop ro.build.version.sdk').strip() or 0)
    if sdk >= 30:
        shell(args.serial, f'appops set --uid {PKG} MANAGE_EXTERNAL_STORAGE allow')
    else:
        for name in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
            shell(args.serial, f'pm grant {PKG} android.permission.{name}')
    if sdk >= 33:
        shell(args.serial, f'pm grant {PKG} android.permission.POST_NOTIFICATIONS')
    shell(args.serial, f'am start -n {launcher_activity(args.serial)}')
    started = wait_for(lambda: pid_of(args.serial, PKG), 30)
    print(f"host started: {'PASS pid ' + started if started else 'FAIL'}")
    bound = ensure_a11y(args.serial)
    print(f"accessibility service bound: {'PASS' if bound else 'FAIL'}")
    shell(args.serial, 'svc power stayon true')
    shell(args.serial, 'input keyevent KEYCODE_WAKEUP')
    shell(args.serial, 'wm dismiss-keyguard')
    run_as(args.serial, f'rm -f files/{PREFIX}progress.txt files/{PREFIX}stop files/{PREFIX}probe.txt')
    time.sleep(3)
    start_target(args.serial, args.target)
    front = wait_for(lambda: args.target_pkg in resumed_activity(args.serial), 20)
    print(f"target in front: {'PASS ' + resumed_activity(args.serial) if front else 'FAIL ' + resumed_activity(args.serial)}")
    return ok and bool(started) and bound and bool(front)


def run_script(serial, name, body):
    put_file(serial, name, body)
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{name}')


def probe(args):
    run_script(args.serial, f'{PREFIX}probe.js', PROBE_JS % {'prefix': PREFIX, 'target_pkg': args.target_pkg})
    time.sleep(2)
    start_target(args.serial, args.target)
    result = wait_for(lambda: read_file(args.serial, f'{PREFIX}probe.txt'), 30)
    parts = (result or '').split('\t')
    if len(parts) >= 3:
        print(f"probe {args.target_pkg}: nodes {parts[1]}, buttons {parts[2]} ({parts[3] if len(parts) > 3 else ''})")
    else:
        print(f'probe {args.target_pkg}: FAIL no result')
    return 0 if len(parts) >= 3 else 1


def summary(rows):
    print('\nsummary (first -> last of each phase, change per hour):')
    keys = [('host_pss_kb', 'host PSS MB', 1024), ('host_java_kb', 'host Java MB', 1024),
            ('host_native_kb', 'host native MB', 1024), ('target_pss_kb', 'target PSS MB', 1024),
            ('sys_pss_kb', 'system_server MB', 1024), ('mem_available_kb', 'MemAvailable MB', 1024),
            ('cached_kb', 'Cached MB', 1024), ('qemu_ws_mb', 'qemu WS MB', 1), ('qemu_private_mb', 'qemu private MB', 1)]
    for phase in ('baseline', 'soak', 'soak-gc', 'post'):
        part = [r for r in rows if r['phase'] == phase]
        if len(part) < 1:
            continue
        hours = max(part[-1]['phase_min'] / 60, 1e-9)
        items = []
        for key, label, div in keys:
            a, b = part[0][key], part[-1][key]
            if isinstance(a, (int, float)) and isinstance(b, (int, float)):
                delta = (b - a) / div
                rate = f', {delta / hours:+.1f}/h' if len(part) > 1 else ''
                items.append(f'{label} {a / div:.1f} -> {b / div:.1f} ({delta:+.1f}{rate})')
        print(f'  {phase} ({len(part)} samples, {part[-1]["phase_min"]} min): ' + '; '.join(items))


def slope_per_hour(part, key):
    """Least-squares slope over all samples of a phase, less sensitive to one noisy sample than first -> last."""
    points = [(r['phase_min'] / 60, r[key]) for r in part if isinstance(r.get(key), (int, float))]
    if len(points) < 3:
        return None
    mx = sum(x for x, _ in points) / len(points)
    my = sum(y for _, y in points) / len(points)
    var = sum((x - mx) ** 2 for x, _ in points)
    return sum((x - mx) * (y - my) for x, y in points) / var if var else None


def report(path):
    """Markdown table of a CSV written by this script, plus the per-phase summary and least-squares slopes."""
    rows = []
    with open(path, encoding='utf-8') as f:
        for raw in csv.DictReader(f):
            row = {}
            for key, value in raw.items():
                try:
                    row[key] = float(value) if '.' in value else int(value)
                except (TypeError, ValueError):
                    row[key] = value
            rows.append(row)
    columns = [('time', 'time', None), ('phase', 'phase', None), ('phase_min', 'min', None),
               ('host_pss_kb', 'host PSS', 1024), ('host_java_kb', 'Java', 1024), ('host_native_kb', 'native', 1024),
               ('views', 'views', None), ('target_pss_kb', 'target PSS', 1024), ('sys_pss_kb', 'system_server', 1024),
               ('mem_available_kb', 'MemAvailable', 1024), ('qemu_ws_mb', 'qemu WS', 1), ('qemu_private_mb', 'qemu private', 1),
               ('iterations', 'loops', None), ('found', 'found', None)]
    print('| ' + ' | '.join(label for _, label, _ in columns) + ' |')
    print('|' + '---|' * len(columns))
    for row in rows:
        cells = []
        for key, _, div in columns:
            value = row.get(key, '')
            cells.append(f'{value / div:.1f}' if div and isinstance(value, (int, float)) else str(value))
        print('| ' + ' | '.join(cells) + ' |')
    summary(rows)
    print('\nleast-squares slope per hour (MB/h):')
    for phase in ('baseline', 'soak', 'post'):
        part = [r for r in rows if r['phase'] == phase]
        items = []
        for key, label, div in [('host_pss_kb', 'host PSS', 1024), ('host_java_kb', 'Java', 1024),
                                ('host_native_kb', 'native', 1024), ('target_pss_kb', 'target PSS', 1024),
                                ('sys_pss_kb', 'system_server', 1024), ('mem_available_kb', 'MemAvailable', 1024),
                                ('qemu_ws_mb', 'qemu WS', 1), ('qemu_private_mb', 'qemu private', 1)]:
            slope = slope_per_hour(part, key)
            if slope is not None:
                items.append(f'{label} {slope / div:+.1f}')
        if items:
            print(f'  {phase} ({len(part)} samples): ' + '; '.join(items))
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--report', type=Path, help='print a Markdown table and slopes of an existing CSV, then exit')
    parser.add_argument('--serial')
    parser.add_argument('--emulator-pid', type=int, help='PID of emulator.exe; its qemu child is sampled on the PC side')
    parser.add_argument('--apk', type=Path)
    parser.add_argument('--target', help='component (pkg/.Activity) or intent action brought to the front')
    parser.add_argument('--target-pkg')
    parser.add_argument('--csv', type=Path, default=Path('emulator_memory_soak.csv'))
    parser.add_argument('--baseline-min', type=float, default=60)
    parser.add_argument('--soak-min', type=float, default=240)
    parser.add_argument('--post-min', type=float, default=15)
    parser.add_argument('--interval-s', type=float, default=300)
    parser.add_argument('--find-interval-ms', type=int, default=500)
    parser.add_argument('--skip-setup', action='store_true')
    parser.add_argument('--keep-play-store', action='store_true',
                        help='do not disable the Play Store during setup (its auto updates disturb the baseline)')
    parser.add_argument('--probe', action='store_true', help='report the buttons the selector finds in the target, then exit')
    args = parser.parse_args()

    if args.report:
        return report(args.report)
    if not (args.serial and args.target and args.target_pkg):
        parser.error('--serial, --target and --target-pkg are required unless --report is given')
    if not args.skip_setup and not setup(args):
        print('setup: FAIL')
        return 1
    if args.probe:
        return probe(args)

    qemu = qemu_pid(args.emulator_pid) if args.emulator_pid else None
    print(f"qemu process: {qemu or 'not sampled'}")
    with open(args.csv, 'w', newline='', encoding='utf-8') as f:
        csv.DictWriter(f, FIELDS).writeheader()
    rows = []

    if args.baseline_min > 0:
        run_phase(args, 'baseline', args.baseline_min, qemu, rows)

    duration_ms = int((args.soak_min * 60 + args.interval_s) * 1000)  # the stop file ends it; the duration is a backstop
    run_script(args.serial, f'{PREFIX}soak.js', SOAK_JS % {
        'prefix': PREFIX, 'target_pkg': args.target_pkg, 'duration_ms': duration_ms, 'interval_ms': args.find_interval_ms})
    time.sleep(3)
    start_target(args.serial, args.target)
    running = wait_for(lambda: read_file(args.serial, f'{PREFIX}progress.txt').startswith('running'), 60)
    print(f"soak script running: {'PASS' if running else 'FAIL'}")
    if not running:
        return 1
    run_phase(args, 'soak', args.soak_min, qemu, rows)

    # One more sample after a forced collection: separates garbage not yet collected from objects still referenced.
    pid = pid_of(args.serial, PKG)
    run_as(args.serial, f'kill -10 {pid}')
    time.sleep(15)
    rows.append(sample(args, 'soak-gc', time.time(), qemu))

    put_file(args.serial, f'{PREFIX}stop', 'stop')
    done = wait_for(lambda: read_file(args.serial, f'{PREFIX}progress.txt').startswith('done'), 30)
    final = read_file(args.serial, f'{PREFIX}progress.txt').split('\t')
    print(f"soak script stopped: {'PASS' if done else 'FAIL'} iterations {final[1] if len(final) > 1 else '?'}, "
          f"find errors {final[3] if len(final) > 3 else '?'}{', last error ' + final[5] if len(final) > 5 and final[5] else ''}")
    if args.post_min > 0:
        run_phase(args, 'post', args.post_min, qemu, rows)
    summary(rows)
    (args.csv.with_suffix('.json')).write_text(json.dumps(rows, indent=1), encoding='utf-8')
    return 0


if __name__ == '__main__':
    sys.exit(main())
