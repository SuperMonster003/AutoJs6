"""Device check of issue #597: a script sent with the v1 `run` command of the dev protocol is reported as "runtime not
reclaimed" about 10 s after it ends, a file run through the v2 `script.run` request is not (docs/issues/ROADMAP.md P10).

Usage:
  py -3.12 -I -u tools/issue597/protocol_run_check.py -s SERIAL [--cases ok,error,stop,distinct,same-id,rerun,script-run]
                                                        [--quiet 15] [--distinct 5] [--expect issue|fixed] [--keep-server]

Steps: bring the host to the front, start server mode through a host script (needs a debuggable host for run-as),
connect to port 7347 through adb forward like the extension (hello, pings), then for each case send the commands and
count the MemoryDiagnostics warnings in logcat that name the case's scripts during --quiet seconds after they ended:
  ok          `run` of a one-line script that ends normally
  error       `run` of a script that throws a ReferenceError
  stop        `run` of a script kept alive by an interval, then `stop` with the same id while it runs (its exit
              handler must report the end)
  distinct    --distinct runs with different ids, one after the other (each one retained before the fix)
  same-id     two long `run` commands with the same id, then one `stop`: the second one ends, the first keeps running
              (the behaviour before the fix, which must not change); `stopAll` ends the first one
  rerun       a long script, `rerun` with the same id (the old one ends, the new one starts), then `stop`
  script-run  the same one-line script pushed to /sdcard/Download and run with the v2 `script.run` request (control)
--expect issue: the ok / error / distinct cases must warn (one warning per script) and stop / script-run must not;
--expect fixed: no case may warn. Without --expect the numbers are only printed. Behaviour of the stop / same-id /
rerun cases is judged in both modes. Prints one line per case; no screen text, ids or tokens.
zh-CN: issue #597 的设备检查 (docs/issues/ROADMAP.md P10): 经协议 v1 `run` 下发的脚本结束约 10 s 后报 "runtime 未被回收", 经 v2
`script.run` 运行的文件不报. 逐个用例下发命令, 在脚本结束后的 --quiet 秒内统计 logcat 中点名这些脚本的 MemoryDiagnostics 警告;
--expect issue 为修前预期, --expect fixed 为修后预期 (全部 0 条); stop / same-id / rerun 三例的行为在两种预期下都要成立.
"""
import argparse
import os
import pathlib
import re
import sys
import time
import uuid

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from protocol_client import Peer, ServerSession, adb, bring_host_to_front, describe_host, shell, PKG  # noqa: E402

CASES = ('ok', 'error', 'stop', 'distinct', 'same-id', 'rerun', 'script-run')
OUT = 'AJ6I597'
WARNING_LINE = re.compile(r'MemoryDiagnostics.*\[id=(\d+), exit=(\w+), elapsed=(\d+) ms\]')
EXIT_WAIT = 8


def token():
    return uuid.uuid4().hex[:8]


def long_script(label):
    return (f"console.log('{OUT} out {label}');\n"
            f"events.on('exit', function () {{ console.log('{OUT} exit {label}'); }});\n"
            "setInterval(function () {}, 1000);\n")


class Checker:
    def __init__(self, serial, peer, quiet, distinct):
        self.serial = serial
        self.peer = peer
        self.quiet = quiet
        self.distinct = distinct

    def out_line(self, label, since, timeout=20):
        return self.peer.wait_log(re.compile(re.escape(f'{OUT} out {label}') + r'\b'), timeout, since)

    def exit_line(self, label, since, timeout=EXIT_WAIT):
        return self.peer.wait_log(re.compile(re.escape(f'{OUT} exit {label}') + r'\b'), timeout, since)

    def warnings(self, names):
        """Waits --quiet seconds (keeping the connection alive), then counts the logcat warnings naming [names]."""
        deadline = time.monotonic() + self.quiet
        while time.monotonic() < deadline:
            self.peer.pump(min(1.0, deadline - time.monotonic()))
        counts = {name: 0 for name in names}
        kinds = set()
        for line in adb(self.serial, 'logcat', '-d', '-v', 'brief', '-s', 'MemoryDiagnostics:W', check=False).splitlines():
            match = WARNING_LINE.search(line)
            if not match:
                continue
            for name in names:
                if re.search(re.escape(name) + r'(?![A-Za-z0-9-])', line):
                    counts[name] += 1
                    kinds.add(match.group(2))
        return counts, kinds

    def run_case(self, case):
        """Returns (warnings, expected_issue_warnings, behaviour_ok, note)."""
        adb(self.serial, 'logcat', '-c', check=False)
        since = len(self.peer.logs)
        if case in ('ok', 'error'):
            name = f'i597-{case}-{token()}'
            body = f"console.log('{OUT} out {case}');\n" + ("undefinedFunction597();\n" if case == 'error' else '')
            self.peer.command('run', id=f'issue597/{name}.js', name=f'{name}.js', script=body)
            ran = self.out_line(case, since) is not None
            counts, kinds = self.warnings([name])
            return sum(counts.values()), 1, ran, f"ran={ran}{' exit=' + '/'.join(sorted(kinds)) if kinds else ''}"
        if case == 'stop':
            name = f'i597-stop-{token()}'
            view_id = f'issue597/{name}.js'
            self.peer.command('run', id=view_id, name=f'{name}.js', script=long_script('stop'))
            ran = self.out_line('stop', since) is not None
            time.sleep(1)
            self.peer.command('stop', id=view_id)
            ended = self.exit_line('stop', since) is not None
            counts, kinds = self.warnings([name])
            return sum(counts.values()), 0, ran and ended, f'ran={ran} stopped-by-id={ended}'
        if case == 'distinct':
            names = [f'i597-distinct{i}-{token()}' for i in range(self.distinct)]
            ran = 0
            for i, name in enumerate(names):
                self.peer.command('run', id=f'issue597/{name}.js', name=f'{name}.js',
                                  script=f"console.log('{OUT} out distinct{i}');\n")
                ran += self.out_line(f'distinct{i}', since) is not None
            counts, kinds = self.warnings(names)
            warned = sum(1 for n in names if counts[n] > 0)
            return sum(counts.values()), self.distinct, ran == self.distinct, f'ran={ran}/{self.distinct} scripts-warned={warned}'
        if case == 'same-id':
            view_id = f'issue597/i597-same-{token()}.js'
            names = []
            for label in ('same-a', 'same-b'):
                name = f'i597-{label}-{token()}'
                names.append(name)
                self.peer.command('run', id=view_id, name=f'{name}.js', script=long_script(label))
                self.out_line(label, since)
            time.sleep(1)
            self.peer.command('stop', id=view_id)
            b_ended = self.exit_line('same-b', since) is not None
            a_ended_early = self.exit_line('same-a', since, timeout=3) is not None
            self.peer.command('stopAll')
            a_ended = a_ended_early or self.exit_line('same-a', since) is not None
            counts, kinds = self.warnings(names)
            ok = b_ended and not a_ended_early and a_ended
            return sum(counts.values()), 0, ok, (f'stop ended the second={b_ended} the first={a_ended_early} '
                                                  f'(stopAll ended the first={a_ended})')
        if case == 'rerun':
            view_id = f'issue597/i597-rerun-{token()}.js'
            names = []
            name = f'i597-rerun-a-{token()}'
            names.append(name)
            self.peer.command('run', id=view_id, name=f'{name}.js', script=long_script('rerun-a'))
            self.out_line('rerun-a', since)
            name = f'i597-rerun-b-{token()}'
            names.append(name)
            self.peer.command('rerun', id=view_id, name=f'{name}.js', script=long_script('rerun-b'))
            a_ended = self.exit_line('rerun-a', since) is not None
            b_ran = self.out_line('rerun-b', since) is not None
            time.sleep(1)
            self.peer.command('stop', id=view_id)
            b_ended = self.exit_line('rerun-b', since) is not None
            counts, kinds = self.warnings(names)
            return sum(counts.values()), 0, a_ended and b_ran and b_ended, (f'rerun ended the old={a_ended} started the new={b_ran} '
                                                                              f'stop ended the new={b_ended}')
        if case == 'script-run':
            name = f'i597-scriptrun-{token()}'
            device_path = f'/sdcard/Download/{name}.js'
            local = pathlib.Path(os.environ.get('TEMP', '.')) / f'{name}.js'
            local.write_text(f"console.log('{OUT} out script-run');\n", encoding='utf-8')
            try:
                adb(self.serial, 'push', str(local), device_path)
            finally:
                local.unlink(missing_ok=True)
            try:
                response = self.peer.request('script.run', {'path': device_path})
                accepted = bool(response and response.get('ok'))
                ran = self.out_line('script-run', since) is not None
                counts, kinds = self.warnings([name])
            finally:
                shell(self.serial, f'rm -f {device_path}')
            return sum(counts.values()), 0, accepted and ran, f'request ok={accepted} ran={ran}'
        raise ValueError(case)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--cases', default=','.join(CASES))
    parser.add_argument('--quiet', type=float, default=15.0, help='seconds to watch for warnings after the scripts ended')
    parser.add_argument('--distinct', type=int, default=5)
    parser.add_argument('--expect', choices=('issue', 'fixed'))
    parser.add_argument('--keep-server', action='store_true')
    args = parser.parse_args()
    cases = [c.strip() for c in args.cases.split(',') if c.strip()]
    unknown = [c for c in cases if c not in CASES]
    if unknown:
        parser.error(f'unknown cases: {unknown}')

    info = describe_host(args.serial)
    print(f"device {info['model']} API {info['api']}: host versionCode {info['versionCode']}, "
          f"debuggable={info['debuggable']}, installed {info['lastUpdateTime']}")
    if not info['debuggable']:
        print('FAIL the host is not debuggable (run-as is needed to start server mode)')
        return 2
    shell(args.serial, f'am force-stop {PKG}')
    bring_host_to_front(args.serial)
    server = ServerSession(args.serial, keep=args.keep_server)
    started, note = server.start()
    print(f"start server mode: {'PASS' if started else 'FAIL'} ({note}); unreclaimed warning setting={server.warning_enabled}")
    if not started:
        return 1
    failures = 0
    peer = None
    try:
        peer = Peer(args.serial, name='issue #597 check')
        ok = peer.handshake()
        print(f"hello: {'PASS' if ok else 'FAIL'}" + (f" (protocol {peer.hello.get('protocol_version')})" if ok else ''))
        if not ok:
            return 1
        checker = Checker(args.serial, peer, args.quiet, args.distinct)
        for case in cases:
            warnings, issue_expected, behaviour, note = checker.run_case(case)
            expected = {'issue': issue_expected, 'fixed': 0}.get(args.expect)
            verdict = behaviour and (expected is None or warnings == expected)
            failures += not verdict
            expectation = '' if expected is None else f' (expected {expected})'
            print(f"{case:<10} {'PASS' if verdict else 'FAIL'} warnings={warnings}{expectation} {note}")
    finally:
        if peer is not None:
            peer.close()
        stopped = server.close()
        if stopped is not None:
            print(f"stop server mode again: {'PASS' if stopped else 'FAIL'}")
            failures += not stopped
        shell(args.serial, 'input keyevent KEYCODE_HOME')
    print(f"issue #597 protocol run: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
