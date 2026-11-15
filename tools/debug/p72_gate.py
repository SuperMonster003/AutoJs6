"""3-Probe Debugger ROADMAP P7.2 (host) gate: the debugging service off costs nothing and a debug session leaves nothing.

Usage:
  py -3.12 -I tools/debug/p72_gate.py -s SERIAL [--baseline-loop MS --baseline-calls MS] [--memory-gate] [--label L]

Needs the debuggable AutoJs6 app build and its instrumentation package (`:app:assembleAppDebug`,
`:app:assembleAppDebugAndroidTest`) installed. Measure on a debug host or a real release host, never on a debug build
made non-debuggable (3-Probe notes cond-breakpoint-perf.md section 8); the instrumentation needs the debug host. Run the
JVM part first (`gradlew :app:testAppDebugUnitTest --tests org.autojs.autojs.core.debug.DebugResidueTest
--tests org.autojs.autojs.memory.StaticReferenceGuardTest`), or pass --skip-jvm.

Items, one PASS / FAIL line each with the key numbers:
  guard    the static reference guard whitelist is current (`tools/memory/static_audit.py --guard --check`; its scope
           includes core/debug/ since P7.2)
  jvm      JUnit results of DebugResidueTest (debugging off hooks nothing; a finished session leaves no listener, no
           target, no pause and is collected) and StaticReferenceGuardTest
  hooks    DebugOffGateDeviceTest: no debug hook (target, Context debugger or debugger data) in any run with the service off
  residue  one session stops once, is inspected and ends; then no lease, no target, the same global execution listeners,
           no reported UI thread pause, the target collected
  time     medians of the off runs before and after the session (--pair-tolerance), and against the baseline of the
           device when given (--baseline-loop / --baseline-calls, --tolerance)
  memory   with --memory-gate: `tools/memory/run_gate.py --scenarios S1,S18 --merge` (S18 debugged once, then exit; S1 the
           reference of the same build), normal and force mode; its evidence goes to docs/memory/evidence as usual

Writes docs/dev/evidence/p72-gate-<model>-<versionCode>[-<label>]-<yyyyMMdd>.md and the same-named .json (--out to change).
The script never installs APKs, never taps the screen and never changes settings.

zh-CN: 3-Probe Debugger ROADMAP P7.2 (宿主) 门禁: 调试服务关闭时没有开销, 调试会话结束后不留残留. 每项输出一行通过 / 失败与关键数值, 报告写入
docs/dev/evidence/. 用 debug 宿主或真正的 release 宿主测量, 不要用改成不可调试的 debug 构建 (cond-breakpoint-perf.md 第 8 节).
"""
import argparse
import datetime
import json
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ElementTree

ROOT = Path(__file__).resolve().parents[2]
PKG = 'org.autojs.autojs6'
RUNNER = f'{PKG}.test/androidx.test.runner.AndroidJUnitRunner'
TEST = 'org.autojs.autojs.core.debug.DebugOffGateDeviceTest'
STATUS_KEY = 'p72_json'
JVM_SUITES = ('org.autojs.autojs.core.debug.DebugResidueTest', 'org.autojs.autojs.memory.StaticReferenceGuardTest')
JVM_RESULTS = ROOT / 'app' / 'build' / 'test-results' / 'testAppDebugUnitTest'
STATUS_LINE = re.compile(r'^INSTRUMENTATION_STATUS: ' + STATUS_KEY + r'=(\{.*\})\s*$', re.M)


def adb(serial, *args, timeout=900):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    return (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')


def device_identity(serial):
    model = adb(serial, 'shell', 'getprop', 'ro.product.model').strip() or serial
    sdk = adb(serial, 'shell', 'getprop', 'ro.build.version.sdk').strip()
    package = adb(serial, 'shell', 'dumpsys', 'package', PKG)
    code = re.search(r'versionCode=(\d+)', package)
    name = re.search(r'versionName=(\S+)', package)
    flags = re.search(r'pkgFlags=\[([^\]]*)\]', package)
    return {'serial': serial, 'model': model, 'sdk': sdk, 'versionCode': code.group(1) if code else '?',
            'versionName': name.group(1) if name else '?', 'debuggable': bool(flags and 'DEBUGGABLE' in flags.group(1))}


def junit_summary(directory, suite):
    """(tests, failed, skipped, timestamp) of one JUnit XML suite, or None when it has no result.
    zh-CN: 一个 JUnit XML 测试类的 (用例数, 失败数, 跳过数, 时间戳), 没有结果时为 None."""
    path = Path(directory) / f'TEST-{suite}.xml'
    if not path.is_file():
        return None
    root = ElementTree.parse(path).getroot()
    tests = int(root.get('tests', 0))
    failed = int(root.get('failures', 0)) + int(root.get('errors', 0))
    return tests, failed, int(root.get('skipped', 0)), root.get('timestamp', '')


def parse_report(output):
    """The JSON report the device test sends as the instrumentation status `p72_json`, or None.
    zh-CN: 设备测试以 instrumentation 状态 `p72_json` 送出的 JSON 报告, 没有时为 None."""
    match = STATUS_LINE.search(output)
    return json.loads(match.group(1)) if match else None


def device_items(report):
    """(name, ok, detail) of the hooks, residue and time items of a device report. zh-CN: 设备报告的 hooks / residue / time 三项."""
    failures = report.get('failures', [])

    def failed(*words):
        return [f for f in failures if any(w in f for w in words)]

    hooks = report['hooks']
    residue = report['residue']
    time = report['time']
    items = [
        ('hooks', not failed('hook'),
         f"hooked runs {hooks['hookedRuns']} / {hooks['offRuns']}, the debugged run {hooks['debuggedRunHooks']}"),
        ('residue', not failed('session stopped', 'inspection', 'still on', 'targets left', 'listeners', 'pause', 'reachable'),
         f"stops {residue['stops']}, enabled {residue['enabled']}, targets {residue['targets']}, listeners "
         f"{residue['listenersBefore']} -> {residue['listenersAfter']}, UI pause {residue['uiThreadPaused']}, "
         f"target collected {residue['targetCollected']}"),
    ]
    detail = (f"loop {time['loopBefore']:.1f} -> {time['loopAfter']:.1f} ms (x{time['loopRatio']:.2f}), calls "
              f"{time['callsBefore']:.1f} -> {time['callsAfter']:.1f} ms (x{time['callsRatio']:.2f}), tolerance {time['pairTolerance']:.2f}")
    if 'baselineLoop' in time:
        detail += (f"; off {time['loopOff']:.1f} / {time['callsOff']:.1f} ms against the baseline {time['baselineLoop']:.1f} / "
                   f"{time['baselineCalls']:.1f} (x{time['loopVsBaseline']:.2f} / x{time['callsVsBaseline']:.2f}, tolerance "
                   f"{time['baselineTolerance']:.2f})")
    items.append(('time', not failed('after the session', 'of the baseline'), detail))
    return items


def run_guard():
    result = subprocess.run([sys.executable, '-I', str(ROOT / 'tools' / 'memory' / 'static_audit.py'), '--guard', '--check'],
                            capture_output=True, cwd=ROOT, timeout=600)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    rows = re.search(r'^(\d+ generated rows.*)$', out, re.M)
    return 'guard', result.returncode == 0, (rows.group(1) if rows else out.strip()[-200:])


def run_jvm(directory):
    items = []
    for suite in JVM_SUITES:
        summary = junit_summary(directory, suite)
        name = 'jvm ' + suite.rsplit('.', 1)[1]
        if summary is None:
            items.append((name, False, f'no result in {directory}; run the JVM tests first or pass --skip-jvm'))
        else:
            tests, failed, skipped, stamp = summary
            items.append((name, tests > 0 and failed == 0, f'{tests} tests, {failed} failed, {skipped} skipped, run {stamp}'))
    return items


def run_device(args):
    command = ['shell', 'am', 'instrument', '-w', '-r', '-e', 'class', TEST, '-e', 'p72PairTolerance', str(args.pair_tolerance)]
    if args.baseline_loop is not None and args.baseline_calls is not None:
        command += ['-e', 'p72BaselineLoopMs', str(args.baseline_loop), '-e', 'p72BaselineCallsMs', str(args.baseline_calls),
                    '-e', 'p72BaselineTolerance', str(args.tolerance)]
    command.append(RUNNER)
    output = adb(args.serial, *command)
    report = parse_report(output)
    if report is None:
        tail = [line for line in output.splitlines() if line.strip()][-6:]
        return None, [('device', False, 'no report from ' + TEST + ': ' + ' | '.join(tail)[-400:])]
    return report, device_items(report)


def run_memory(args):
    # S1 runs alongside as the reference of the same build and day; --merge keeps other scenarios of a report of the same name.
    # zh-CN: S1 同轮运行, 作为同一构建同一天的参照; --merge 保留同名报告中的其他场景.
    command = [sys.executable, '-I', str(ROOT / 'tools' / 'memory' / 'run_gate.py'), '-s', args.serial, '--scenarios', 'S1,S18',
               '--mode', 'both', '--merge', '--label', 'p72' + (f'-{args.label}' if args.label else '')]
    result = subprocess.run(command, capture_output=True, cwd=ROOT, timeout=7200)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    lines = [re.sub(r'\s+', ' ', line.strip()) for line in out.splitlines() if line.startswith(('S1 ', 'S18', 'Totals'))]
    return 'memory S1 / S18', result.returncode == 0, ' | '.join(lines)[-900:] or out.strip()[-300:]


def markdown(meta, items, report):
    lines = [f"# P7.2 debug gate {meta['identity']['model']} {meta['identity']['versionCode']}", '',
             f"- Date: {meta['date']}, device {meta['identity']['model']} ({meta['identity']['serial']}, API {meta['identity']['sdk']}), "
             f"host {meta['identity']['versionName']} ({meta['identity']['versionCode']}, debuggable {meta['identity']['debuggable']})",
             '- Tool: `tools/debug/p72_gate.py` (3-Probe Debugger ROADMAP P7.2)', '', '| Item | Verdict | Key numbers |', '| --- | --- | --- |']
    for name, ok, detail in items:
        lines.append(f"| {name} | {'PASS' if ok else 'FAIL'} | {detail.replace('|', '/')} |")
    if report:
        time = report['time']
        lines += ['', '## Off runs (ms)', '', '| | loop(200000) | fib(20) |', '| --- | --- | --- |',
                  f"| before | {', '.join(f'{v:.1f}' for v in time['loopBeforeRuns'])} | {', '.join(f'{v:.1f}' for v in time['callsBeforeRuns'])} |",
                  f"| after | {', '.join(f'{v:.1f}' for v in time['loopAfterRuns'])} | {', '.join(f'{v:.1f}' for v in time['callsAfterRuns'])} |"]
        if report.get('failures'):
            lines += ['', '## Failures', ''] + [f'- {f}' for f in report['failures']]
    return '\n'.join(lines) + '\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n', 1)[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--baseline-loop', type=float, help='Recorded off-state loop(200000) median of the device, ms')
    parser.add_argument('--baseline-calls', type=float, help='Recorded off-state fib(20) median of the device, ms')
    parser.add_argument('--tolerance', type=float, default=0.20, help='Allowed ratio deviation from the baseline (day-to-day drift)')
    parser.add_argument('--pair-tolerance', type=float, default=0.15, help='Allowed ratio deviation, after the session against before')
    parser.add_argument('--skip-jvm', action='store_true')
    parser.add_argument('--jvm-results', type=Path, default=JVM_RESULTS)
    parser.add_argument('--memory-gate', action='store_true', help='Also run memory gate S18 through tools/memory/run_gate.py')
    parser.add_argument('--label', default='')
    parser.add_argument('--out', type=Path, default=ROOT / 'docs' / 'dev' / 'evidence')
    args = parser.parse_args()

    identity = device_identity(args.serial)
    print(f"device {identity['model']} API {identity['sdk']}, host {identity['versionName']} ({identity['versionCode']}), "
          f"debuggable {identity['debuggable']}")
    items = [run_guard()]
    if not args.skip_jvm:
        items += run_jvm(args.jvm_results)
    report, device = run_device(args)
    items += device
    if args.memory_gate:
        items.append(run_memory(args))
    for name, ok, detail in items:
        print(f"{name}: {'PASS' if ok else 'FAIL'} ({detail})")

    today = datetime.date.today().strftime('%Y%m%d')
    model = re.sub(r'[^A-Za-z0-9_.-]', '_', identity['model'])
    stem = f"p72-gate-{model}-{identity['versionCode']}" + (f'-{args.label}' if args.label else '') + f'-{today}'
    meta = {'date': today, 'identity': identity, 'baseline': {'loop': args.baseline_loop, 'calls': args.baseline_calls,
            'tolerance': args.tolerance}, 'pairTolerance': args.pair_tolerance}
    args.out.mkdir(parents=True, exist_ok=True)
    (args.out / f'{stem}.json').write_text(json.dumps({'meta': meta, 'items': [{'name': n, 'pass': ok, 'detail': d} for n, ok, d in items],
                                                      'device': report}, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
    (args.out / f'{stem}.md').write_text(markdown(meta, items, report), encoding='utf-8')
    passed = all(ok for _, ok, _ in items)
    print(f"P7.2 gate: {'PASS' if passed else 'FAIL'}; evidence {(args.out / stem).relative_to(ROOT) if args.out.is_relative_to(ROOT) else args.out / stem}.md/.json")
    return 0 if passed else 1


if __name__ == '__main__':
    raise SystemExit(main())
