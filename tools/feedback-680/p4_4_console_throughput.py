"""feedback-680 P4.4 throughput check: how long a script takes to print N console lines, to compare a host without
and with the kept console entries (the entries are queued and written in batches on another thread).

Usage:
  py -3.12 -I tools/feedback-680/p4_4_console_throughput.py SERIAL [--lines 10000] [--rounds 5] [--label TEXT]

Each round: bring the host to the front, run a script through RunIntentActivity that prints N lines with console.log
in a loop and writes the elapsed milliseconds (System.nanoTime) to a file of the app, then read it (run-as; needs a
debuggable host). The host process is stopped once before the first round. Prints the time of each round, the median
and, when the host keeps entries, the size of the kept file afterwards. Installs nothing.
"""
import argparse
import os
import re
import statistics
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import devplugin_project_run as dev  # noqa: E402

PKG = dev.PKG
SCRIPT = 'files/f680-p44-throughput.js'
RESULT = 'files/f680-p44-throughput.txt'

PRINT_SCRIPT = """
let n = %LINES%;
let t0 = java.lang.System.nanoTime();
for (let i = 0; i < n; i++) console.log('p44 throughput line ' + i);
let ms = (java.lang.System.nanoTime() - t0) / 1e6;
files.write('/data/user/0/%PKG%/%RESULT%', String(ms));
"""


def read_result(serial):
    text = dev.shell(serial, f'run-as {PKG} cat {RESULT}').strip()
    return float(text) if re.fullmatch(r'\d+(\.\d+)?', text) else None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--lines', type=int, default=10_000)
    parser.add_argument('--rounds', type=int, default=5)
    parser.add_argument('--label', default='')
    args = parser.parse_args()
    serial = args.serial
    match = re.search(r'versionCode=(\d+)', dev.shell(serial, f'dumpsys package {PKG}'))
    print(f"device {serial}: API {dev.shell(serial, 'getprop ro.build.version.sdk').strip()}, "
          f"host versionCode {match.group(1) if match else '?'} {args.label}".rstrip())
    script = PRINT_SCRIPT.replace('%LINES%', str(args.lines)).replace('%PKG%', PKG).replace('%RESULT%', RESULT)
    dev.adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {SCRIPT}"', stdin=script.encode(), check=False)
    dev.shell(serial, f'am force-stop {PKG}')
    times = []
    try:
        for round_no in range(1, args.rounds + 1):
            dev.bring_host_to_front(serial)
            time.sleep(2)
            dev.shell(serial, f'run-as {PKG} rm -f {RESULT}')
            dev.shell(serial, f'am start -n {dev.RUN_INTENT} -e path /data/user/0/{PKG}/{SCRIPT}')
            ms = dev.wait_for(lambda: read_result(serial), 120, 0.5)
            print(f'round {round_no}: ' + (f'{ms:.0f} ms' if ms is not None else 'FAIL, no result'))
            if ms is None:
                return 1
            times.append(ms)
            time.sleep(3)
        kept = re.search(r'\s(\d+)\s+\d{4}-\d\d-\d\d', dev.shell(serial, f'run-as {PKG} ls -l cache/console/entries.bin'))
        print(f'{args.lines} lines x {args.rounds}: median {statistics.median(times):.0f} ms, '
              f'min {min(times):.0f}, max {max(times):.0f}; kept file '
              + (f'{kept.group(1)} bytes' if kept else 'none'))
    finally:
        dev.shell(serial, f'run-as {PKG} rm -f {SCRIPT} {RESULT}')
        dev.shell(serial, 'input keyevent KEYCODE_HOME')
    return 0


if __name__ == '__main__':
    sys.exit(main())
