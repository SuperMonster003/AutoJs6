"""3-Probe Debugger ROADMAP P7.2 (host) gate: the debugging service off costs nothing and a debug session leaves nothing.

Usage:
  py -3.12 -I tools/debug/p72_gate.py -s SERIAL [--baseline-loop MS --baseline-calls MS] [--memory-gate] [--label L]
                                      [--skip-dbp | --dbp-only] [--dbp-processes N --dbp-rounds N --dbp-tolerance T]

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
  time     medians of the off runs before and after the session (5 each, after 3 warm-up runs: on the XQ-AT72 the
           debug host needs a few runs to settle, 3-Probe Q214 A) (--pair-tolerance), and against the baseline of the
           device when given (--baseline-loop / --baseline-calls, --tolerance)
  memory   with --memory-gate: `tools/memory/run_gate.py --scenarios S1,S18 --merge` (S18 debugged once, then exit; S1 the
           reference of the same build), normal and force mode; its evidence goes to docs/memory/evidence as usual
  dbp      the data breakpoint hooks of the Rhino jar cost nothing while no data breakpoint is set (P10.2g): the jar of
           the checkout (libs/, what the host ships, B) against the original jar without the hooks (A), both dexed and run
           by app_process (tools/debug/p72_dbp, no APK involved), one jar per process: --dbp-processes processes of each
           of A, B and A2 (a second copy of A, the A / A control), interleaved and rotated, each with --dbp-warmup +
           --dbp-rounds rounds of the modes m0 (no debugger) and m1 (a minimal debugger without data breakpoints) after
           one discarded priming process per jar (ART verifies the dex then). Per process the median of each workload;
           the value of a jar is the median over its processes; the ratio is B / A. PASS when local, prop and elem in m0
           are within 1 + --dbp-tolerance (0.05). Recorded only: closure and fib, m1, and the A / A control (A2 / A,
           the noise of the method). Two Rhino jars in one process do not compare: the jar of the second or third class
           loader ran up to 1.6x slower whatever its content (inline caches of boot classes shared between the loaders;
           G8441, 2026-11-18), so every process loads one jar only. The processes are pinned with taskset to the CPUs
           faster than the little cluster (--dbp-cpus auto); unpinned, the XQ-AT72 ran whole processes on cores of
           different speed (A / A up to 1.14). closure and fib say little about the hooks: per process their call-heavy
           loops land in one of a few speed levels (JIT outcome, up to 3.5x apart on the XQ-AT72 whatever the jar).
  dbp hits the cost of a hit, recorded only: --dbp-hit-processes processes of B in the modes m1 and h (a watch on every
           written location, the listeners only count), (h - m1) / writes in us for a register local, a property, a
           closure variable and each write to a watched array; it fails only when the watches could not be placed.
           dbp needs javac (JAVA_HOME first) and d8 / android.jar of the Android SDK (local.properties sdk.dir).

Original jar of dbp: by default the last host jar without the hooks, read from the git history of this repository by
its blob id (libs/org-mozilla-rhino-2_0_0-SNAPSHOT.jar of ac71b91fd^, fork 4a33ad867, checked by sha256), so nothing
is committed for it and nothing goes into an APK. Besides the hooks it lacks only the 10 lines of fork Q69 (tail call
branch of Interpreter.DoCallByteCode; the local / prop / elem loops make no call). --dbp-original-jar takes another
one: once a later jar swap brings other changes of the interpreter or the slots the item measures those too, so build
a control from the fork commit of the new jar with the hooks reverted (tools/debug/p72_dbp/README.md). Dexed files are
cached under build/p72-dbp/; the device files go to /data/local/tmp/p72-dbp and are removed afterwards.

Writes docs/dev/evidence/p72-gate-<model>-<versionCode>[-<label>]-<yyyyMMdd>.md and the same-named .json (--out to change).
The script never installs APKs, never taps the screen and never changes settings.

zh-CN: 3-Probe Debugger ROADMAP P7.2 (宿主) 门禁: 调试服务关闭时没有开销, 调试会话结束后不留残留. 每项输出一行通过 / 失败与关键数值, 报告写入
docs/dev/evidence/. 用 debug 宿主或真正的 release 宿主测量, 不要用改成不可调试的 debug 构建 (cond-breakpoint-perf.md 第 8 节).
dbp 项 (P10.2g): 没有数据断点时, 本仓库 libs/ 里带写入钩子的 Rhino jar (B) 与不带钩子的原 jar (A) 由 app_process 运行, 每个进程只装一份 jar
(同一进程装两份时第二, 第三个类加载器的 jar 无论内容都会慢到 1.6 倍), A / B / A2 各若干进程交替轮换, 每个 jar 取各进程中位数的中位数, 比值 B / A;
m0 的 local / prop / elem 不超过 1 + 0.05 为通过. 原 jar 默认按 blob id 从本仓库 git 历史读取 (ac71b91fd^ 的 jar, fork 4a33ad867, 核对 sha256),
不入库也不进 APK; 它与钩子 jar 除钩子外只差 fork Q69 的 10 行 (尾调用分支). A / A 空白对照 (A2 / A), m1 与命中开销 (dbp hits) 只记录.
"""
import argparse
import datetime
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import statistics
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

DBP_SOURCES = ROOT / 'tools' / 'debug' / 'p72_dbp'
DBP_HOOKED_JAR = ROOT / 'libs' / 'org-mozilla-rhino-2_0_0-SNAPSHOT.jar'
# libs/org-mozilla-rhino-2_0_0-SNAPSHOT.jar of ac71b91fd^ (host 8a8faef3b - ac71b91fd, fork 4a33ad867): the last host jar
# without the data breakpoint hooks. A blob id survives a rewrite of the commits. zh-CN: 最后一份不带数据断点钩子的宿主 jar.
DBP_ORIGINAL_BLOB = '66c53fc0603dbadf3b2754201686471cfd004456'
DBP_ORIGINAL_SHA256 = 'cc9bdd7ad8bcc679426880825445487280468752e12c637f253221f877dab8c5'
DBP_DEVICE_DIR = '/data/local/tmp/p72-dbp'
DBP_WORK = ROOT / 'build' / 'p72-dbp'
DBP_WORKLOADS = ('local', 'prop', 'elem', 'closure', 'fib')
DBP_GATED = ('local', 'prop', 'elem')
# Writes per run of each workload (Runner.N); elem: every write to the watched array, closure: one write per call.
# zh-CN: 每次运行各负载的写入次数; elem 是对被监视数组的每次写入, closure 每次调用写一次.
DBP_WRITES = {'local': 200000, 'prop': 200000, 'elem': 200000, 'closure': 100000}
DBP_LINE = re.compile(r'^(RUN|WARM) (\S+) (\S+) (.*)$')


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
    # Reports of test packages before Q214 A carry no warmUp: they warmed up once. zh-CN: Q214 A 之前的测试包的报告没有 warmUp, 当时热身一次.
    detail = (f"{time.get('warmUp', 1)} warm-up + {time['rounds']} runs each; "
              f"loop {time['loopBefore']:.1f} -> {time['loopAfter']:.1f} ms (x{time['loopRatio']:.2f}), calls "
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


def file_sha256(path):
    digest = hashlib.sha256()
    with open(path, 'rb') as stream:
        for chunk in iter(lambda: stream.read(1 << 20), b''):
            digest.update(chunk)
    return digest.hexdigest()


def version_key(name):
    return [int(part) for part in re.findall(r'\d+', name)]


def sdk_tools():
    """(d8, android.jar) of the newest build-tools and platform of the Android SDK (local.properties sdk.dir first).
    zh-CN: Android SDK 中最新 build-tools 的 d8 与最新平台的 android.jar (先看 local.properties 的 sdk.dir)."""
    sdk = None
    properties = ROOT / 'local.properties'
    if properties.is_file():
        match = re.search(r'^sdk\.dir=(.*)$', properties.read_text(encoding='utf-8'), re.M)
        if match:
            sdk = Path(match.group(1).strip().replace('\\:', ':').replace('\\\\', '\\'))
    sdk = sdk or Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or '.')
    d8_name = 'd8.bat' if os.name == 'nt' else 'd8'
    tools = [d for d in (sdk / 'build-tools').glob('*') if (d / d8_name).is_file()]
    platforms = [p for p in (sdk / 'platforms').glob('android-*') if (p / 'android.jar').is_file()]
    if not tools or not platforms:
        raise RuntimeError(f'no d8 or android.jar under {sdk}; set sdk.dir in local.properties or ANDROID_HOME')
    return (max(tools, key=lambda d: version_key(d.name)) / d8_name,
            max(platforms, key=lambda p: version_key(p.name)) / 'android.jar')


def javac():
    home = os.environ.get('JAVA_HOME')
    candidate = Path(home) / 'bin' / ('javac.exe' if os.name == 'nt' else 'javac') if home else None
    found = str(candidate) if candidate and candidate.is_file() else shutil.which('javac')
    if not found:
        raise RuntimeError('no javac; set JAVA_HOME to a JDK')
    return found


def run_tool(command, what):
    result = subprocess.run([str(part) for part in command], capture_output=True, cwd=ROOT, timeout=900)
    if result.returncode != 0:
        out = ((result.stdout or b'') + (result.stderr or b'')).decode('utf-8', 'replace').replace('\r', '')
        raise RuntimeError(f'{what} failed: {out.strip()[-600:]}')


def dex_jar(jar, d8, android_jar, work):
    """The dexed form of a jar (d8 --release, min API of the host), cached by its sha256. zh-CN: jar 的 dex 形式, 按 sha256 缓存."""
    digest = file_sha256(jar)
    out = work / f'rhino-{digest[:16]}.zip'
    if not out.is_file():
        partial = work / f'rhino-{digest[:16]}.partial.zip'
        run_tool([d8, '--release', '--min-api', '24', '--lib', android_jar, '--output', partial, jar], f'd8 {jar.name}')
        partial.replace(out)
    return out, digest


def original_jar(args, work):
    """(path, description) of the jar without the hooks. zh-CN: 不带钩子的原 jar 的路径与说明."""
    if args.dbp_original_jar:
        return Path(args.dbp_original_jar), f'given: {args.dbp_original_jar}'
    jar = work / 'original.jar'
    if not jar.is_file() or file_sha256(jar) != DBP_ORIGINAL_SHA256:
        result = subprocess.run(['git', 'cat-file', 'blob', DBP_ORIGINAL_BLOB], capture_output=True, cwd=ROOT, timeout=300)
        if result.returncode != 0:
            raise RuntimeError(f'blob {DBP_ORIGINAL_BLOB} is not in this repository; pass --dbp-original-jar')
        jar.write_bytes(result.stdout)
        if file_sha256(jar) != DBP_ORIGINAL_SHA256:
            raise RuntimeError(f'blob {DBP_ORIGINAL_BLOB} does not have the expected sha256')
    return jar, f'git blob {DBP_ORIGINAL_BLOB[:10]} (libs/ jar of ac71b91fd^, fork 4a33ad867)'


def build_runner(d8, android_jar, hooked, work):
    """(driver.zip, runner.zip) of tools/debug/p72_dbp/src, compiled against the hooked jar and cached.
    zh-CN: 编译 p72_dbp/src 得到驱动与 runner 的 dex (以钩子 jar 为编译依赖), 带缓存."""
    sources = sorted((DBP_SOURCES / 'src').rglob('*.java'))
    digest = hashlib.sha256(b''.join(p.read_bytes() for p in sources) + file_sha256(hooked).encode()).hexdigest()[:16]
    driver, runner = work / f'driver-{digest}.zip', work / f'runner-{digest}.zip'
    if driver.is_file() and runner.is_file():
        return driver, runner
    classes = work / 'classes'
    shutil.rmtree(classes, ignore_errors=True)
    classes.mkdir(parents=True)
    run_tool([javac(), '-source', '8', '-target', '8', '-Xlint:-options', '-encoding', 'UTF-8', '-cp',
              os.pathsep.join([str(hooked), str(android_jar)]), '-d', classes, *sources], 'javac')
    run_tool([d8, '--release', '--min-api', '24', '--lib', android_jar, '--output', driver, classes / 'P72DbpBench.class'],
             'd8 driver')
    run_tool([d8, '--release', '--min-api', '24', '--lib', android_jar, '--classpath', hooked, '--output', runner,
              *sorted((classes / 'org').rglob('*.class'))], 'd8 runner')
    return driver, runner


def parse_dbp(output):
    """The RUN lines of one benchmark process as dicts (label, mode, the workload times in ms and the other fields).
    zh-CN: 一个基准进程的 RUN 行 (标签, 模式, 各负载耗时 ms 与其他字段)."""
    runs = []
    for line in output.splitlines():
        match = DBP_LINE.match(line.strip())
        if not match or match.group(1) != 'RUN':
            continue
        run = {'label': match.group(2), 'mode': match.group(3)}
        for pair in match.group(4).split():
            key, _, value = pair.partition('=')
            run[key] = float(value) if key in DBP_WORKLOADS else value
        runs.append(run)
    return runs


def dbp_medians(runs, label, mode):
    selected = [run for run in runs if run['label'] == label and run['mode'] == mode]
    return {w: statistics.median(run[w] for run in selected) for w in DBP_WORKLOADS} if selected else None


def dbp_values(processes, label, mode):
    """(median over the processes, per-process medians) of one jar in one mode, in ms. zh-CN: 一份 jar 一种模式各进程中位数的中位数."""
    per_process = [m for m in (dbp_medians(runs, label, mode) for runs in processes) if m]
    if not per_process:
        return None, []
    return {w: statistics.median(p[w] for p in per_process) for w in DBP_WORKLOADS}, per_process


def dbp_ratio(top, bottom):
    return {w: top[w] / bottom[w] for w in DBP_WORKLOADS}


def dbp_hit_costs(processes):
    """(median over the processes, per-process list) of the cost of a hit in us per write: (h - m1) / writes, hooked jar.
    zh-CN: 命中开销 (每次写入微秒): (h - m1) / 写入次数, 带钩子的 jar."""
    per_process = []
    for runs in processes:
        base, hit = dbp_medians(runs, 'B', 'm1'), dbp_medians(runs, 'B', 'h')
        if base and hit:
            per_process.append({w: (hit[w] - base[w]) * 1000.0 / writes for w, writes in DBP_WRITES.items()})
    if not per_process:
        return None, []
    return {w: statistics.median(p[w] for p in per_process) for w in DBP_WRITES}, per_process


def dbp_problems(processes, hit_processes, expected, expected_hits):
    """Runs missing, results differing between the jars, or watches not placed. zh-CN: 缺少运行, 结果不一致, 或监视未设上."""
    problems, watch_problems = [], []
    for index, runs in enumerate(processes, 1):
        if len(runs) != expected:
            problems.append(f"process {index} ({runs[0]['label'] if runs else '?'}): {len(runs)} of {expected} runs")
    results = {run.get('r') for runs in processes + hit_processes for run in runs}
    if len(results) > 1:
        problems.append('the results differ between the jars or modes: ' + ', '.join(sorted(map(str, results))))
    for index, runs in enumerate(hit_processes, 1):
        if len(runs) != expected_hits:
            watch_problems.append(f'hit process {index}: {len(runs)} of {expected_hits} runs')
        for run in runs:
            if run['mode'] == 'h' and (run.get('watched') != '4' or run.get('registers') != '1'
                                       or any(n in ('', '0') for n in run.get('hits', '').split('/'))):
                watch_problems.append(f"hit process {index}: watched {run.get('watched')}, registers {run.get('registers')}, "
                                      f"hits {run.get('hits')}")
                break
    return problems, watch_problems


def dbp_items(dbp):
    """(name, ok, detail) of the dbp and dbp hits items. zh-CN: dbp 与 dbp hits 两项."""
    if dbp.get('error'):
        return [('dbp', False, 'not measured: ' + dbp['error'])]
    tolerance = dbp['tolerance']
    off, aa, on = dbp['ratios']['m0'], dbp['aa']['m0'], dbp['ratios']['m1']
    over = [w for w in DBP_GATED if off[w] > 1 + tolerance]

    def ratios(values, workloads):
        return ' / '.join(f'{values[w]:.3f}' for w in workloads)

    detail = (f"no debugger B/A local / prop / elem {ratios(off, DBP_GATED)} (A / A {ratios(aa, DBP_GATED)}), closure / fib "
              f"{ratios(off, ('closure', 'fib'))}; debugger without data breakpoints B/A {ratios(on, DBP_WORKLOADS)}; "
              f"{dbp['processes']} processes per jar x {dbp['rounds']} rounds, tolerance {tolerance:.2f}")
    if over:
        detail += '; over the tolerance: ' + ', '.join(over)
    if dbp['problems']:
        detail += '; ' + '; '.join(dbp['problems'])
    items = [('dbp', not over and not dbp['problems'], detail)]
    hits = dbp['hits']
    if hits:
        hit_detail = (f"us per write: register local {hits['local']:.2f}, property {hits['prop']:.2f}, closure variable "
                      f"{hits['closure']:.2f}, each write to a watched array {hits['elem']:.2f} (recorded only; "
                      f"{dbp['hitProcesses']} processes, hits per run local / prop / elem / closure {dbp['hitCounts']})")
    else:
        hit_detail = 'no hit runs'
    if dbp['watchProblems']:
        hit_detail += '; ' + '; '.join(dbp['watchProblems'])
    items.append(('dbp hits', bool(hits) and not dbp['watchProblems'], hit_detail))
    return items


def fast_cpu_mask(frequencies):
    """Hex affinity mask of the CPUs faster than the slowest cluster (by cpuinfo_max_freq), or None when all are alike.
    zh-CN: 比最慢一簇快的 CPU 的亲和掩码 (按最高频率), 全部相同时为 None."""
    known = {cpu: f for cpu, f in frequencies.items() if f > 0}
    if len(set(known.values())) < 2:
        return None
    slowest = min(known.values())
    return format(sum(1 << cpu for cpu, f in known.items() if f > slowest), 'x')


def dbp_cpu_mask(serial, choice):
    """The taskset mask of the benchmark processes: auto (fast_cpu_mask of the device), all (none) or a hex mask.
    zh-CN: 基准进程的 taskset 掩码: auto (设备上比小核快的 CPU), all (不绑定) 或十六进制掩码."""
    if choice == 'all':
        return None
    if choice != 'auto':
        return choice
    out = adb(serial, 'shell', 'for c in /sys/devices/system/cpu/cpu[0-9]*; do echo "${c##*/} $(cat $c/cpufreq/cpuinfo_max_freq '
                               '2>/dev/null)"; done; command -v taskset')
    if 'taskset' not in out:
        return None
    frequencies = {int(m.group(1)): int(m.group(2)) for m in re.finditer(r'^cpu(\d+) (\d+)$', out, re.M)}
    return fast_cpu_mask(frequencies)


def dbp_process(serial, label, modes, warmup, rounds, mask=None):
    pin = f'taskset {mask} ' if mask else ''
    return adb(serial, 'shell', f'cd {DBP_DEVICE_DIR} && CLASSPATH={DBP_DEVICE_DIR}/driver.zip {pin}app_process {DBP_DEVICE_DIR} '
                                f'P72DbpBench {DBP_DEVICE_DIR}/runner.zip {DBP_DEVICE_DIR}/workload.js {warmup} {rounds} '
                                f"{','.join(modes)} {label}={DBP_DEVICE_DIR}/{label}.zip", timeout=1800)


def run_dbp(args):
    """Item dbp: prepares the jars, runs the benchmark processes on the device and returns the report dict.
    zh-CN: dbp 项: 准备 jar, 在设备上跑基准进程, 返回报告."""
    work = args.dbp_work
    work.mkdir(parents=True, exist_ok=True)
    try:
        d8, android_jar = sdk_tools()
        original, source = original_jar(args, work)
        hooked = Path(args.dbp_hooked_jar)
        original_dex, original_sha = dex_jar(original, d8, android_jar, work)
        hooked_dex, hooked_sha = dex_jar(hooked, d8, android_jar, work)
        driver, runner = build_runner(d8, android_jar, hooked, work)
    except (RuntimeError, OSError, subprocess.TimeoutExpired) as e:
        return {'error': str(e)}
    labels = ['A', 'B', 'A2']
    processes, hit_processes = [], []
    mask = dbp_cpu_mask(args.serial, args.dbp_cpus)
    print(f"dbp: processes pinned to CPU mask {mask}" if mask else 'dbp: processes not pinned', flush=True)
    adb(args.serial, 'shell', f'rm -rf {DBP_DEVICE_DIR}; mkdir -p {DBP_DEVICE_DIR}')
    try:
        for local, name in ((original_dex, 'A.zip'), (original_dex, 'A2.zip'), (hooked_dex, 'B.zip'), (driver, 'driver.zip'),
                            (runner, 'runner.zip'), (DBP_SOURCES / 'workload.js', 'workload.js')):
            adb(args.serial, 'push', str(local), f'{DBP_DEVICE_DIR}/{name}')
        for label in labels:
            # Priming, discarded: the first load of a dex makes ART verify it and write its vdex. zh-CN: 预热, 不计.
            dbp_process(args.serial, label, ('m0',), 0, 1, mask)
        for index in range(args.dbp_processes):
            for label in labels[index % 3:] + labels[:index % 3]:
                processes.append(parse_dbp(dbp_process(args.serial, label, ('m0', 'm1'), args.dbp_warmup, args.dbp_rounds, mask)))
            a, _ = dbp_values(processes, 'A', 'm0')
            b, _ = dbp_values(processes, 'B', 'm0')
            print(f'dbp {index + 1} / {args.dbp_processes}' +
                  (f": B/A m0 so far {' / '.join(f'{b[w] / a[w]:.3f}' for w in DBP_GATED)}" if a and b else ''), flush=True)
        for index in range(args.dbp_hit_processes):
            hit_processes.append(parse_dbp(dbp_process(args.serial, 'B', ('m1', 'h'), args.dbp_warmup, args.dbp_rounds, mask)))
            print(f'dbp hits {index + 1} / {args.dbp_hit_processes}', flush=True)
    finally:
        adb(args.serial, 'shell', f'rm -rf {DBP_DEVICE_DIR}')
    problems, watch_problems = dbp_problems(processes, hit_processes, 2 * args.dbp_rounds, 2 * args.dbp_rounds)
    values = {label: {mode: dbp_values(processes, label, mode) for mode in ('m0', 'm1')} for label in labels}
    if any(values[label][mode][0] is None for label in labels for mode in ('m0', 'm1')):
        return {'error': 'no complete benchmark process; ' + '; '.join(problems)}
    hits, hits_per = dbp_hit_costs(hit_processes)
    hit_counts = next((run['hits'] for runs in hit_processes for run in runs if run['mode'] == 'h'), '-')
    return {'original': {'source': source, 'sha256': original_sha},
            'hooked': {'path': hooked.relative_to(ROOT).as_posix() if hooked.is_relative_to(ROOT) else str(hooked),
                       'sha256': hooked_sha},
            'processes': args.dbp_processes, 'hitProcesses': args.dbp_hit_processes, 'warmup': args.dbp_warmup,
            'rounds': args.dbp_rounds, 'tolerance': args.dbp_tolerance, 'cpuMask': mask,
            'values': {label: {mode: values[label][mode][0] for mode in ('m0', 'm1')} for label in labels},
            'ratios': {mode: dbp_ratio(values['B'][mode][0], values['A'][mode][0]) for mode in ('m0', 'm1')},
            'aa': {mode: dbp_ratio(values['A2'][mode][0], values['A'][mode][0]) for mode in ('m0', 'm1')},
            'perProcess': {label: values[label]['m0'][1] for label in labels}, 'hits': hits, 'hitsPerProcess': hits_per,
            'hitCounts': hit_counts, 'problems': problems, 'watchProblems': watch_problems}


def dbp_markdown(dbp):
    if not dbp or dbp.get('error'):
        return []

    def row(values, workloads, digits=3):
        return ' | '.join(f'{values[w]:.{digits}f}' for w in workloads)

    lines = ['', '## Data breakpoint hooks (dbp, 3-Probe P10.2g)', '',
             f"- Original jar (A): {dbp['original']['source']}, sha256 {dbp['original']['sha256'][:16]}; A2 is a second copy of it "
             f"(A / A control)",
             f"- Hooked jar (B): `{dbp['hooked']['path']}`, sha256 {dbp['hooked']['sha256'][:16]}",
             f"- app_process, one jar per process: {dbp['processes']} processes per jar, interleaved and rotated, each "
             f"{dbp['warmup']} warm-up + {dbp['rounds']} rounds of m0 (no debugger) and m1 (debugger without data breakpoints); "
             f"value of a jar = median over its processes of the per-process medians; tolerance of local / prop / elem in m0: "
             f"{dbp['tolerance']:.2f}; " + (f"processes pinned to CPU mask {dbp['cpuMask']} (taskset)" if dbp.get('cpuMask')
                                            else 'processes not pinned'),
             '- closure and fib are recorded only: their call-heavy loops land in one of a few speed levels per process (JIT '
             'outcome; up to 3.5x apart on the XQ-AT72 whatever the jar), so their ratios say little about the hooks', '',
             '| | ' + ' | '.join(DBP_WORKLOADS) + ' |', '| --- |' + ' --- |' * len(DBP_WORKLOADS)]
    for mode in ('m0', 'm1'):
        for label in ('A', 'B', 'A2'):
            lines.append(f"| {label} {mode} (ms) | {row(dbp['values'][label][mode], DBP_WORKLOADS, 1)} |")
    for mode in ('m0', 'm1'):
        lines += [f"| B/A {mode} | {row(dbp['ratios'][mode], DBP_WORKLOADS)} |", f"| A/A {mode} | {row(dbp['aa'][mode], DBP_WORKLOADS)} |"]
    lines += ['', 'Per-process medians in m0 (ms, local / prop / elem):', '', '| Process | A | B | A2 |', '| --- | --- | --- | --- |']
    per = dbp['perProcess']
    for index in range(max(len(p) for p in per.values())):
        cells = [' / '.join(f'{per[label][index][w]:.1f}' for w in DBP_GATED) if index < len(per[label]) else '-'
                 for label in ('A', 'B', 'A2')]
        lines.append(f"| {index + 1} | {' | '.join(cells)} |")
    if dbp['hits']:
        lines += ['', f"Cost of a hit (hooked jar, (h - m1) / writes, {dbp['hitProcesses']} processes, hits per run "
                      f"local / prop / elem / closure {dbp['hitCounts']}):", '', '| Location | us per write | per process |',
                  '| --- | --- | --- |']
        for workload, name in (('local', 'register local'), ('prop', 'property'), ('closure', 'closure variable'),
                               ('elem', 'each write to a watched array')):
            lines.append(f"| {name} | {dbp['hits'][workload]:.3f} | "
                         f"{', '.join(f'{p[workload]:.3f}' for p in dbp['hitsPerProcess'])} |")
    return lines


def markdown(meta, items, report, dbp=None):
    lines = [f"# P7.2 debug gate {meta['identity']['model']} {meta['identity']['versionCode']}", '',
             f"- Date: {meta['date']}, device {meta['identity']['model']} ({meta['identity']['serial']}, API {meta['identity']['sdk']}), "
             f"host {meta['identity']['versionName']} ({meta['identity']['versionCode']}, debuggable {meta['identity']['debuggable']})",
             '- Tool: `tools/debug/p72_gate.py` (3-Probe Debugger ROADMAP P7.2)', '', '| Item | Verdict | Key numbers |', '| --- | --- | --- |']
    for name, ok, detail in items:
        lines.append(f"| {name} | {'PASS' if ok else 'FAIL'} | {detail.replace('|', '/')} |")
    if report:
        time = report['time']
        lines += ['', f"## Off runs (ms, after {time.get('warmUp', 1)} warm-up runs)", '', '| | loop(200000) | fib(20) |', '| --- | --- | --- |',
                  f"| before | {', '.join(f'{v:.1f}' for v in time['loopBeforeRuns'])} | {', '.join(f'{v:.1f}' for v in time['callsBeforeRuns'])} |",
                  f"| after | {', '.join(f'{v:.1f}' for v in time['loopAfterRuns'])} | {', '.join(f'{v:.1f}' for v in time['callsAfterRuns'])} |"]
        if report.get('failures'):
            lines += ['', '## Failures', ''] + [f'- {f}' for f in report['failures']]
    lines += dbp_markdown(dbp)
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
    parser.add_argument('--skip-dbp', action='store_true', help='Leave out the data breakpoint hook items (dbp, dbp hits)')
    parser.add_argument('--dbp-only', action='store_true', help='Run only dbp and dbp hits (no host APK needed; label "dbp")')
    parser.add_argument('--dbp-tolerance', type=float, default=0.05, help='Allowed B/A of local, prop and elem without debugger')
    parser.add_argument('--dbp-processes', type=int, default=8, help='Benchmark processes per jar (A, B and A2 each)')
    parser.add_argument('--dbp-hit-processes', type=int, default=3, help='Processes of the hooked jar for the cost of a hit')
    parser.add_argument('--dbp-warmup', type=int, default=3, help='Warm-up rounds per process (not counted)')
    parser.add_argument('--dbp-rounds', type=int, default=8, help='Counted rounds per process')
    parser.add_argument('--dbp-cpus', default='auto',
                        help='taskset mask of the benchmark processes: auto (the CPUs faster than the little cluster), all, or hex')
    parser.add_argument('--dbp-original-jar', help='Rhino jar without the hooks (default: the git blob of the last such host jar)')
    parser.add_argument('--dbp-hooked-jar', type=Path, default=DBP_HOOKED_JAR, help='Rhino jar with the hooks (default: libs/)')
    parser.add_argument('--dbp-work', type=Path, default=DBP_WORK, help='Cache of the extracted and dexed files')
    parser.add_argument('--label', default='')
    parser.add_argument('--out', type=Path, default=ROOT / 'docs' / 'dev' / 'evidence')
    args = parser.parse_args()
    if args.dbp_only and args.skip_dbp:
        parser.error('--dbp-only and --skip-dbp exclude each other')
    if args.dbp_only and not args.label:
        args.label = 'dbp'

    identity = device_identity(args.serial)
    print(f"device {identity['model']} API {identity['sdk']}, host {identity['versionName']} ({identity['versionCode']}), "
          f"debuggable {identity['debuggable']}")
    items, report, dbp = [], None, None
    if not args.dbp_only:
        items.append(run_guard())
        if not args.skip_jvm:
            items += run_jvm(args.jvm_results)
        report, device = run_device(args)
        items += device
        if args.memory_gate:
            items.append(run_memory(args))
    if not args.skip_dbp:
        dbp = run_dbp(args)
        items += dbp_items(dbp)
    for name, ok, detail in items:
        print(f"{name}: {'PASS' if ok else 'FAIL'} ({detail})")

    today = datetime.date.today().strftime('%Y%m%d')
    model = re.sub(r'[^A-Za-z0-9_.-]', '_', identity['model'])
    stem = f"p72-gate-{model}-{identity['versionCode']}" + (f'-{args.label}' if args.label else '') + f'-{today}'
    meta = {'date': today, 'identity': identity, 'baseline': {'loop': args.baseline_loop, 'calls': args.baseline_calls,
            'tolerance': args.tolerance}, 'pairTolerance': args.pair_tolerance}
    args.out.mkdir(parents=True, exist_ok=True)
    (args.out / f'{stem}.json').write_text(json.dumps({'meta': meta, 'items': [{'name': n, 'pass': ok, 'detail': d} for n, ok, d in items],
                                                      'device': report, 'dbp': dbp}, indent=2, ensure_ascii=False) + '\n',
                                           encoding='utf-8')
    (args.out / f'{stem}.md').write_text(markdown(meta, items, report, dbp), encoding='utf-8')
    passed = all(ok for _, ok, _ in items)
    print(f"P7.2 gate: {'PASS' if passed else 'FAIL'}; evidence {(args.out / stem).relative_to(ROOT) if args.out.is_relative_to(ROOT) else args.out / stem}.md/.json")
    return 0 if passed else 1


if __name__ == '__main__':
    raise SystemExit(main())
