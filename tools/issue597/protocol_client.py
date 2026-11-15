"""A minimal client of the AutoJs6 dev protocol (VSCode extension protocol.md) for device checks, shared by
tools/issue597 and tools/issue600.

What it does:
  - adb helpers (one serial, output decoded, no shell quoting surprises);
  - start / stop server mode on the device through a host script run by RunIntentActivity
    (DevPluginService.enableLocalServer; needs a debuggable host for run-as);
  - Peer: connects to port 7347 through `adb forward`, answers the host hello like an extension, answers pings,
    keeps log lines, sends v1 commands and v2 requests.

Nothing here prints tokens, device ids or screen text.
zh-CN: AutoJs6 开发协议 (VSCode 扩展 protocol.md) 的最小客户端, 供 tools/issue597 与 tools/issue600 的设备检查共用:
adb 辅助, 经 RunIntentActivity 运行宿主脚本启动 / 停止服务端模式 (需要可调试的宿主以便 run-as), 以及经 `adb forward`
连接 7347 端口, 像扩展一样应答 hello 与 ping, 收集日志行, 发送 v1 命令与 v2 请求的 Peer. 不打印令牌, 设备 ID 或屏幕文字.
"""
import json
import re
import socket
import struct
import subprocess
import time

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
SERVER_PORT = 7347
TYPE_JSON = 1
TYPE_BYTES = 2

HELPER_MARKER = 'AJ6DEVPROTO'

# DevPluginService is reached through AutoJs.getInstance(); its getter is internal in Kotlin (the name carries the
# module suffix), so it is found by prefix. zh-CN: AutoJs.devPluginService 为 Kotlin internal, getter 名带模块后缀, 按前缀查找.
HELPER_SCRIPT = """
let host = org.autojs.autojs.AutoJs.getInstance();
let getters = host.getClass().getMethods();
let svc = null;
for (let i = 0; i < getters.length; i++) {
    if (String(getters[i].getName()).indexOf('getDevPluginService') === 0) svc = getters[i].invoke(host);
}
let mode = '%MODE%';
let warn = 'unknown';
try { warn = String(org.autojs.autojs.runtime.memory.MemoryDiagnostics.INSTANCE.isUnreclaimedWarningEnabled()); } catch (e) {}
if (mode === 'start') {
    let before = svc.isServerSocketConnected();
    if (!before) {
        svc.enableLocalServer().subscribe(function () {}, function (e) { console.log('%MARKER% server error ' + e); });
    }
    let deadline = Date.now() + 10000;
    while (!svc.isServerSocketConnected() && Date.now() < deadline) sleep(200);
    console.log('%MARKER% server before=' + before + ' listening=' + svc.isServerSocketConnected()
        + ' normally=' + svc.isServerSocketNormallyClosed() + ' warn=' + warn);
} else {
    svc.disconnectJsonSocketServer();
    // Stopping marks the server as closed on purpose; keep the flag the run found (restore on launch reads it).
    // zh-CN: 停止会把服务端标记为有意关闭; 恢复运行开始时的标记 (启动时恢复会读取它).
    svc.setServerSocketNormallyClosed(%NORMALLY%);
    console.log('%MARKER% server stopped listening=' + svc.isServerSocketConnected());
}
"""
HELPER_PATH = 'files/aj6-devproto-helper.js'


def adb(serial, *args, check=True, timeout=120, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def wait_for(predicate, timeout, interval=0.25):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def describe_host(serial):
    """API level, host versionCode, whether it is debuggable and when it was installed (no ids)."""
    dump = shell(serial, f'dumpsys package {PKG}')
    code = re.search(r'versionCode=(\d+)', dump)
    updated = re.search(r'lastUpdateTime=([0-9: -]+)', dump)
    flags = re.search(r'pkgFlags=\[([^\]]*)\]', dump)
    return {
        'api': shell(serial, 'getprop ro.build.version.sdk').strip(),
        'model': shell(serial, 'getprop ro.product.model').strip(),
        'versionCode': code.group(1) if code else '?',
        'lastUpdateTime': updated.group(1).strip() if updated else '?',
        'debuggable': bool(flags and 'DEBUGGABLE' in flags.group(1)),
    }


def bring_host_to_front(serial):
    # monkey picks the launcher entry without the chooser that several launcher activities would show.
    # zh-CN: 宿主有多个启动器入口 (debug 版另有 LeakCanary), 用 monkey 启动可避开选择器.
    shell(serial, f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(2)


def run_helper(serial, mode, normally='true'):
    """Runs the server helper; returns the match of its answer line or None (20 s)."""
    script = HELPER_SCRIPT.replace('%MODE%', mode).replace('%MARKER%', HELPER_MARKER).replace('%NORMALLY%', normally)
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {HELPER_PATH}"', stdin=script.encode(), check=False)
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{HELPER_PATH}')
    pattern = re.compile(HELPER_MARKER + r' server (?:before=(\w+) listening=(\w+) normally=(\w+) warn=(\w+)'
                                         r'|stopped listening=(\w+)|error (.*))')

    def found():
        for line in adb(serial, 'logcat', '-d', '-v', 'brief', check=False).splitlines():
            match = pattern.search(line)
            if match:
                return match
        return None
    return wait_for(found, 20, 0.5)


def remove_helper(serial):
    shell(serial, f'run-as {PKG} rm -f {HELPER_PATH}')


class ServerSession:
    """Starts server mode if needed and stops it again on close when this session started it."""

    def __init__(self, serial, keep=False):
        self.serial = serial
        self.keep = keep
        self.started_here = False
        self.normally = 'true'
        self.warning_enabled = 'unknown'

    def start(self):
        answer = run_helper(self.serial, 'start')
        if not answer or answer.group(6) or answer.group(2) != 'true':
            return False, (answer.group(0) if answer else 'no answer from the helper script')
        self.started_here = answer.group(1) == 'false'
        self.normally = answer.group(3)
        self.warning_enabled = answer.group(4)
        return True, f'was running {answer.group(1)}'

    def stop(self):
        if not self.started_here or self.keep:
            return None
        answer = run_helper(self.serial, 'stop', self.normally)
        return bool(answer) and answer.group(5) == 'false'

    def close(self):
        result = self.stop()
        remove_helper(self.serial)
        return result


class Peer:
    """One extension-like connection to the host's server mode through adb forward."""

    def __init__(self, serial, name='issue check'):
        self.serial = serial
        self.local_port = int(adb(serial, 'forward', 'tcp:0', f'tcp:{SERVER_PORT}').strip())
        self.sock = socket.create_connection(('127.0.0.1', self.local_port), timeout=10)
        self.logs = []
        self.responses = {}
        self.hello = None
        self.next_id = 100
        self.name = name

    def send(self, payload, kind=TYPE_JSON):
        self.sock.sendall(struct.pack('>ii', len(payload), kind) + payload)

    def send_json(self, obj):
        self.send(json.dumps(obj).encode('utf-8'), TYPE_JSON)

    def read_exact(self, size):
        chunks = []
        while size > 0:
            chunk = self.sock.recv(size)
            if not chunk:
                raise ConnectionError('closed by the host')
            chunks.append(chunk)
            size -= len(chunk)
        return b''.join(chunks)

    def pump(self, timeout):
        """Reads frames for up to [timeout] seconds; answers pings, keeps hello, log lines and responses."""
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            self.sock.settimeout(max(0.05, deadline - time.monotonic()))
            try:
                header = self.read_exact(8)
            except socket.timeout:
                return
            length, kind = struct.unpack('>ii', header)
            self.sock.settimeout(10)
            body = self.read_exact(length)
            if kind != TYPE_JSON:
                continue
            message = json.loads(body.decode('utf-8'))
            kind_name = message.get('type')
            data = message.get('data')
            if kind_name == 'hello':
                self.hello = data or {}
            elif kind_name == 'ping':
                self.send_json({'type': 'pong', 'data': data if isinstance(data, dict) else {}})
            elif kind_name == 'log' and isinstance(data, dict):
                self.logs.append(str(data.get('log', '')))
            elif kind_name == 'response':
                self.responses[message.get('id')] = data or {}

    def handshake(self):
        self.pump(3)
        if self.hello is None:
            return False
        self.send_json({'type': 'hello', 'data': {'extensionVersion': '0.0.0-device-check', 'protocolVersion': 2,
                                                  'features': ['heartbeat', 'request'], 'name': self.name,
                                                  'platform': 'python'}})
        self.pump(1)
        return True

    def command(self, command, **data):
        self.next_id += 1
        self.send_json({'id': self.next_id, 'type': 'command', 'data': {'command': command, **data}})

    def request(self, method, params, timeout=15):
        self.next_id += 1
        request_id = self.next_id
        self.send_json({'id': request_id, 'type': 'request', 'data': {'method': method, 'params': params}})
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline and request_id not in self.responses:
            self.pump(min(0.5, deadline - time.monotonic()))
        return self.responses.get(request_id)

    def wait_log(self, pattern, timeout, since=0):
        """The first log line matching [pattern] from index [since], waiting up to [timeout] seconds."""
        deadline = time.monotonic() + timeout
        while True:
            for line in self.logs[since:]:
                if pattern.search(line):
                    return line
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                return None
            self.pump(min(0.5, remaining))

    def close(self, reason='device check finished'):
        try:
            self.send_json({'type': 'bye', 'data': {'reason': reason}})
            time.sleep(0.5)
        except OSError:
            pass
        finally:
            self.sock.close()
            adb(self.serial, 'forward', '--remove', f'tcp:{self.local_port}', check=False)
