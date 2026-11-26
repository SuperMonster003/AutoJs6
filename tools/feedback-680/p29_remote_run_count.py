"""feedback-680 P29.1 (F34 continued): does a script run again and again through the remote run channel leave its
runtime behind? A group member saw "The runtime of script $remote/main.js was not reclaimed after it ended" on 6.8.0
with the VS Code extension. This check runs one minimal script --runs times through the dev protocol (the v1 `run`
command of the extension, same file id every time, like pressing "Run" on one file), then --runs times as a local
file (RunIntentActivity, the way a file of the device is run) as the control, and reports per mode:

  warnings    MemoryDiagnostics "not reclaimed" warnings naming the mode's script (logcat, counted until --quiet
              seconds after the last run; the check reports a runtime 10 s after its script ended)
  runtimes    finished runtimes still reachable right after the runs (no GC) and after the host collected garbage
              (MemoryDiagnostics.collect, up to 10 s), with the sources of the ones left
  memory      host PSS and Java heap (dumpsys meminfo App Summary, KB) and the Java heap the VM reports, at the start
              and the end of the mode, both read after the collection above

Usage:
  py -3.12 -I -u tools/feedback-680/p29_remote_run_count.py -s SERIAL [--runs 200] [--modes remote,local]
                                                           [--quiet 20] [--gap 0.3] [--json OUT] [--keep-server]

Needs a debuggable host (run-as writes the local script, the probe and the server mode helper). Server mode is
started for the run and stopped again when this run started it (--keep-server keeps it). Prints one line per
measurement and per mode, then the conclusion: "leak" (runtimes of the mode's script are still reachable after the
collection), "false alarm" (warnings, but nothing is left after the collection) or "neither" (no warning, nothing
left). No screen text, ids or tokens are printed.

zh-CN: feedback-680 P29.1 (F34 续): 经远程运行通道反复运行的脚本是否留下 runtime? 群友在 6.8.0 上用 VS Code 扩展时看到
"脚本 $remote/main.js 结束后 runtime 未被回收". 本检查经开发协议 (扩展的 v1 `run` 命令, 每次同一文件 id, 相当于对同一文件反复点
"运行") 运行一个最小脚本 --runs 次, 再以本地文件 (RunIntentActivity, 即运行设备上的文件) 运行 --runs 次作对照, 每种方式报告:
点名该脚本的 "未回收" 告警数, 运行结束时未经 GC 与宿主回收后仍可达的已结束 runtime 数 (及剩下的来源), 以及起止时宿主的 PSS 与 Java 堆.
结论为 "有泄漏" (回收后仍有该脚本的 runtime), "告警是误报" (有告警但回收后什么也不剩) 或 "都没有".
"""
import argparse
import json
import pathlib
import re
import subprocess
import sys
import threading
import time

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / 'issue597'))
sys.path.insert(0, str(HERE))

from protocol_client import PKG, RUN_INTENT, Peer, ServerSession, adb, bring_host_to_front, describe_host, shell, wait_for  # noqa: E402
from emulator_memory_soak import parse_meminfo  # noqa: E402

MARK = 'F680P29'
PREFIX = 'f680-p29-'
FILES = f'/data/user/0/{PKG}/files'
REMOTE_NAME = f'{PREFIX}remote.js'
REMOTE_ID = f'f680-p29/{REMOTE_NAME}'
LOCAL_NAME = f'{PREFIX}local.js'
PROBE_NAME = f'{PREFIX}probe.js'
WARNING = re.compile(r'MemoryDiagnostics.*\[id=(\d+), exit=(\w+), elapsed=(\d+) ms\]')

# The minimal script: builds a small array so the runtime holds a few objects, prints one line and ends.
# zh-CN: 最小脚本: 建一个小数组让 runtime 持有一些对象, 打印一行后结束.
SCRIPT = ("var list = [];\n"
          "for (var i = 0; i < 1000; i++) list.push('item ' + i);\n"
          "console.log('" + MARK + " %MODE% ' + list.length);\n")

# Reads the reachable finished runtimes before and after the host collects garbage, and the Java heap the VM reports.
# zh-CN: 读取宿主回收前后仍可达的已结束 runtime, 以及虚拟机报告的 Java 堆.
PROBE = """
let d = org.autojs.autojs.runtime.memory.MemoryDiagnostics.INSTANCE;
let raw = d.retainedCount();
let s = d.collect(10000);
let left = d.retained();
let sources = [];
for (let i = 0; i < left.size(); i++) sources.push(String(left.get(i).getSource()));
console.log('%MARK% probe raw=' + raw + ' retained=' + s.getRetainedRuntimes() + ' engines=' + s.getEngines()
    + ' heapKb=' + Math.round(s.getJavaHeapUsed() / 1024) + ' sources=' + JSON.stringify(sources));
"""
PROBE_LINE = re.compile(MARK + r' probe raw=(\d+) retained=(\d+) engines=(\d+) heapKb=(\d+) sources=(.*)$')


class Logcat:
    """Keeps the logcat lines of the marker and of MemoryDiagnostics while the check runs."""

    def __init__(self, serial):
        adb(serial, 'logcat', '-c', check=False)
        self.serial = serial
        self.lines = []
        self.seen = set()
        self.restarts = 0
        self.closed = False
        self.process = None
        self.lock = threading.Lock()
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        # The adb server is shared with other sessions; when it restarts the stream ends. It is opened again and reads the
        # buffer from the start, so each line is kept once by its full text (threadtime carries the time in ms).
        # zh-CN: adb server 与其他会话共用, 它重启时日志流会结束. 这里重新打开并从缓冲区开头读, 按整行文字去重 (threadtime 带毫秒时间).
        while not self.closed:
            self.process = subprocess.Popen(['adb', '-s', self.serial, 'logcat', '-v', 'threadtime'],
                                            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
            for raw in self.process.stdout:
                line = raw.decode('utf-8', 'replace').rstrip()
                if MARK in line or 'MemoryDiagnostics' in line:
                    with self.lock:
                        if line not in self.seen:
                            self.seen.add(line)
                            self.lines.append(line)
            if self.closed:
                break
            with self.lock:
                self.restarts += 1
            time.sleep(2)

    def snapshot(self, since=0):
        with self.lock:
            return self.lines[since:]

    def size(self):
        with self.lock:
            return len(self.lines)

    def close(self):
        self.closed = True
        if self.process:
            self.process.terminate()


def put(serial, name, text):
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{name}"', stdin=text.encode(), check=False)


def run_local(serial, name):
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{name}')


def host_pid(serial):
    return shell(serial, f'pidof {PKG}').strip().split(' ')[0]


class Check:
    def __init__(self, args, peer, logcat):
        self.args = args
        self.serial = args.serial
        self.peer = peer
        self.logcat = logcat
        self.reconnects = 0

    def reconnect(self):
        """Opens the connection again after it dropped (an adb server restart by another session ends the forward)."""
        try:
            self.peer.sock.close()
        except OSError:
            pass
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline:
            try:
                peer = Peer(self.serial, 'feedback-680 P29.1')
                if peer.handshake():
                    self.peer = peer
                    self.reconnects += 1
                    print(f'connection: reconnected ({self.reconnects})', flush=True)
                    return
                peer.close()
            except (OSError, ValueError, ConnectionError, SystemExit, subprocess.SubprocessError):
                pass
            time.sleep(3)
        raise ConnectionError('could not connect again within 180 s')

    def pump(self, timeout):
        try:
            self.peer.pump(timeout)
        except (ConnectionError, OSError):
            self.reconnect()

    def command(self, command, **data):
        try:
            self.peer.command(command, **data)
        except (ConnectionError, OSError):
            self.reconnect()
            self.peer.command(command, **data)

    def idle(self, seconds):
        """Waits, answering the pings of the connection."""
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            self.pump(min(0.5, max(0.05, deadline - time.monotonic())))

    def wait_line(self, pattern, since, timeout):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            for line in self.logcat.snapshot(since):
                match = pattern.search(line)
                if match:
                    return match
            self.pump(0.2)
        return None

    def measure(self, label):
        since = self.logcat.size()
        run_local(self.serial, PROBE_NAME)
        probe = self.wait_line(PROBE_LINE, since, 40)
        mem = parse_meminfo(shell(self.serial, f'dumpsys meminfo {host_pid(self.serial)}', timeout=180))
        row = {
            'label': label,
            'reachable_before_gc': int(probe.group(1)) if probe else None,
            'reachable_after_gc': int(probe.group(2)) if probe else None,
            'engines': int(probe.group(3)) if probe else None,
            'vm_java_heap_kb': int(probe.group(4)) if probe else None,
            'sources_after_gc': json.loads(probe.group(5)) if probe else None,
            'pss_kb': mem['pss'],
            'java_heap_kb': mem['java'],
        }
        print(f"measure {label}: runtimes reachable {row['reachable_before_gc']} before / {row['reachable_after_gc']} after GC"
              f" (left: {row['sources_after_gc']}), engines {row['engines']}, PSS {row['pss_kb']} KB,"
              f" Java heap {row['java_heap_kb']} KB (VM used {row['vm_java_heap_kb']} KB)", flush=True)
        return row

    def run_mode(self, mode):
        name = REMOTE_NAME if mode == 'remote' else LOCAL_NAME
        start = self.measure(f'{mode}-start')
        since = self.logcat.size()
        line = re.compile(MARK + ' ' + mode + r' 1000\b')
        ran = 0
        started = time.monotonic()
        for i in range(self.args.runs):
            before = sum(1 for x in self.logcat.snapshot(since) if line.search(x))
            if mode == 'remote':
                self.command('run', id=REMOTE_ID, name=REMOTE_NAME, script=SCRIPT.replace('%MODE%', mode))
            else:
                run_local(self.serial, LOCAL_NAME)
            done = wait_for(lambda: sum(1 for x in self.logcat.snapshot(since) if line.search(x)) > before, 20, 0.05)
            self.pump(0.05)
            if done:
                ran += 1
            if (i + 1) % 50 == 0:
                print(f'{mode}: {i + 1} runs sent, {ran} ran ({time.monotonic() - started:.0f} s)', flush=True)
            time.sleep(self.args.gap)
        elapsed = time.monotonic() - started
        self.idle(self.args.quiet)
        warnings = [x for x in self.logcat.snapshot(since) if WARNING.search(x)]
        own = [x for x in warnings if name in x]
        others = len(warnings) - len(own)
        end = self.measure(f'{mode}-end')
        left_own = sum(1 for s in (end['sources_after_gc'] or []) if name in s)
        result = {
            'mode': mode, 'runs': self.args.runs, 'ran': ran, 'seconds': round(elapsed),
            'reconnects': self.reconnects, 'logcat_restarts': self.logcat.restarts,
            'warnings': len(own), 'other_warnings': others,
            'reachable_before_gc_end': end['reachable_before_gc'], 'reachable_after_gc_end': end['reachable_after_gc'],
            'own_left_after_gc': left_own,
            'pss_kb': [start['pss_kb'], end['pss_kb']], 'java_heap_kb': [start['java_heap_kb'], end['java_heap_kb']],
            'vm_java_heap_kb': [start['vm_java_heap_kb'], end['vm_java_heap_kb']],
            'start': start, 'end': end,
        }
        print(f"{mode}: ran {ran}/{self.args.runs} in {elapsed:.0f} s, warnings {len(own)} (other scripts {others}),"
              f" own runtimes left after GC {left_own}, PSS {start['pss_kb']} -> {end['pss_kb']} KB,"
              f" Java heap {start['java_heap_kb']} -> {end['java_heap_kb']} KB"
              f" (reconnects {self.reconnects}, logcat restarts {self.logcat.restarts})", flush=True)
        return result


def conclusion(results):
    if any(r['own_left_after_gc'] for r in results):
        return 'leak'
    if any(r['warnings'] for r in results):
        return 'false alarm'
    return 'neither'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--runs', type=int, default=200)
    parser.add_argument('--modes', default='remote,local')
    parser.add_argument('--quiet', type=float, default=20)
    parser.add_argument('--gap', type=float, default=0.3)
    parser.add_argument('--json')
    parser.add_argument('--keep-server', action='store_true')
    args = parser.parse_args()
    modes = [m for m in args.modes.split(',') if m]
    if any(m not in ('remote', 'local') for m in modes):
        raise SystemExit(f'unknown mode in {args.modes}')

    host = describe_host(args.serial)
    print(f"host: API {host['api']}, {host['model']}, versionCode {host['versionCode']}, installed {host['lastUpdateTime']},"
          f" debuggable {host['debuggable']}", flush=True)
    if not host['debuggable']:
        raise SystemExit('FAIL the host is not debuggable (run-as is needed)')

    bring_host_to_front(args.serial)
    put(args.serial, LOCAL_NAME, SCRIPT.replace('%MODE%', 'local'))
    put(args.serial, PROBE_NAME, PROBE.replace('%MARK%', MARK))
    server = ServerSession(args.serial, keep=args.keep_server)
    ok, detail = server.start()
    print(f"server mode: {'PASS' if ok else 'FAIL'} ({detail}, warning switch {server.warning_enabled})", flush=True)
    if not ok:
        server.close()
        return 1
    peer = Peer(args.serial, 'feedback-680 P29.1')
    logcat = None
    check = None
    results = []
    try:
        if not peer.handshake():
            print('connection: FAIL no hello from the host', flush=True)
            return 1
        print('connection: PASS', flush=True)
        logcat = Logcat(args.serial)
        check = Check(args, peer, logcat)
        for mode in modes:
            results.append(check.run_mode(mode))
    finally:
        (check.peer if check else peer).close()
        if logcat:
            logcat.close()
        stopped = server.close()
        shell(args.serial, f'run-as {PKG} rm -f files/{LOCAL_NAME} files/{PROBE_NAME}')
        print(f'cleanup: server stopped {stopped}, test files removed', flush=True)

    verdict = conclusion(results)
    complete = all(r['ran'] == r['runs'] for r in results)
    print(f"conclusion: {verdict}{'' if complete else ' (INCOMPLETE: not every run printed its line)'}", flush=True)
    if args.json:
        pathlib.Path(args.json).write_text(json.dumps({'host': host, 'args': vars(args), 'results': results,
                                                       'conclusion': verdict, 'complete': complete},
                                                      ensure_ascii=False, indent=2), encoding='utf-8')
    return 0 if complete else 1


if __name__ == '__main__':
    sys.exit(main())
