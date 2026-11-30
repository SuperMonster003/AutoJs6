"""3-Probe Q240 device check: the heartbeat of AutoJs6 while one large frame needs minutes on a slow network (PeerLiveness,
protocol.md of the VSCode extension, section 5).

Usage:
  py -3.12 -I tools/debug/dev_connection_slow_frame_check.py SERIAL [--only receive,send,stall-in,stall-out] [--rate KIB]

Needs a debuggable AutoJs6 (run-as), no taps and no Wi-Fi: server mode (port 7347) is started by a host script
(RunIntentActivity) when it is not running yet, and this script is the client, over adb forward. It speaks the protocol
itself and never gives up the device, so only the heartbeat of AutoJs6 is measured. Default rate: 400 KiB/s.

Checks:
  receive    the computer sends a project of 36 MiB in one frame (about 92 s; AutoJs6 gave up after 60 to 80 s): the
             connection outlives it, the file on the device has the same md5, the device stays visible meanwhile (its
             pings; released clients give up after 25 to 30 s without one), the heartbeat goes on afterwards;
  send       the computer reads a file of 28 MiB with one `fs.read` (37 MiB as base64, about 95 s), slowly: the same;
  stall-in   the computer stops in the middle of a frame: AutoJs6 gives it up 60 to 80 s after the last byte;
  stall-out  the computer stops reading in the middle of the answer: AutoJs6 gives it up 40 to 85 s later.

About 7 minutes. Prints PASS / FAIL per check with the key numbers only (no device id, no hello fields), puts server mode
back and deletes its files on the device.
"""
import argparse
import base64
import hashlib
import io
import json
import os
import re
import socket
import struct
import subprocess
import sys
import threading
import time
import uuid
import zipfile

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
SERVER_PORT = 7347
HELPER_SCRIPT = 'files/probe-q240-helper.js'
MARKER = 'AJ6Q240'
TYPE_JSON = 1
TYPE_BYTES = 2
CHUNK = 16 * 1024
RECEIVE_BYTES = 36 * 1024 * 1024
SEND_BYTES = 28 * 1024 * 1024
# Idle time before the checks: what the helper script left to log must not count as traffic.
# zh-CN: 各检查之前的静默: 助手脚本遗留的日志行不能算作往来数据.
QUIET_SECONDS = 25
CHECKS = ('receive', 'send', 'stall-in', 'stall-out')

HELPER = """
// AutoJs.devPluginService is internal (its getter name carries the module suffix), so find it by prefix.
let host = org.autojs.autojs.AutoJs.getInstance();
let getters = host.getClass().getMethods();
let svc = null;
for (let i = 0; i < getters.length; i++) {
    if (String(getters[i].getName()).indexOf('getDevPluginService') === 0) svc = getters[i].invoke(host);
}
let mode = '%MODE%';
if (mode === 'start') {
    let before = svc.isServerSocketConnected();
    let normally = svc.isServerSocketNormallyClosed();
    if (!before) {
        svc.enableLocalServer().subscribe(function () {}, function (e) { console.log('%MARKER% server error ' + e); });
    }
    let deadline = Date.now() + 10000;
    while (!svc.isServerSocketConnected() && Date.now() < deadline) sleep(200);
    console.log('%MARKER% server before=' + before + ' listening=' + svc.isServerSocketConnected() + ' normally=' + normally);
} else {
    svc.disconnectJsonSocketServer();
    // Stopping marks the server as closed on purpose; keep the flag the run found (restore on launch reads it).
    svc.setServerSocketNormallyClosed(%NORMALLY%);
    console.log('%MARKER% server stopped listening=' + svc.isServerSocketConnected());
}
"""
SERVER = re.compile(MARKER + r' server (?:before=(\w+) listening=(\w+) normally=(\w+)|stopped listening=(\w+)|error (.*))')
TIMED_OUT = re.compile(r'heartbeat timed out after (\d+) ms')

failures = 0


def report(label, ok, detail=''):
    global failures
    failures += 0 if ok else 1
    print(f"{'PASS' if ok else 'FAIL'} {label}" + (f' | {detail}' if detail else ''), flush=True)
    return ok


def adb(serial, *args, check=True, timeout=180, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


def wait_for(predicate, timeout, interval=0.25):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def bring_host_to_front(serial):
    out = shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if line.strip().startswith(PKG + '/') and 'leakcanary' not in line]
    if lines:
        shell(serial, f'am start -W -n {lines[0]}')
    else:
        shell(serial, f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(2)


def run_helper(serial, mode, normally='true'):
    script = HELPER.replace('%MODE%', mode).replace('%MARKER%', MARKER).replace('%NORMALLY%', normally)
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {HELPER_SCRIPT}"', stdin=script.encode(), check=False)
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{HELPER_SCRIPT}')
    return wait_for(lambda: SERVER.search(adb(serial, 'logcat', '-d', check=False)), 25, 0.5)


class Client:
    """One connection. A thread reads (as slowly as asked) and keeps the whole messages.
    zh-CN: 一个连接. 由线程读取 (可限速) 并保存完整的消息."""

    def __init__(self, port, read_rate=None):
        self.sock = socket.socket()
        if read_rate:
            # Bytes that only reached the buffers of this computer were not read. zh-CN: 只进了本机缓冲的字节不算读取.
            self.sock.setsockopt(socket.SOL_SOCKET, socket.SO_RCVBUF, 4 * CHUNK)
        self.sock.settimeout(10)
        self.sock.connect(('127.0.0.1', port))
        self.sock.settimeout(None)
        self.read_rate = None
        self.slow_rate = read_rate
        self.paused = threading.Event()
        self.paused.set()
        self.hello = None
        self.responses = {}
        self.inbound = []  # when bytes came
        self.messages = []  # (when, type) of every whole message
        self.received = 0
        self.closed_at = None
        self.close_reason = None
        self.send_lock = threading.Lock()
        self.answer_pings = True
        threading.Thread(target=self._read, daemon=True).start()

    def _read(self):
        buffer = bytearray()
        free = time.monotonic()
        try:
            while True:
                self.paused.wait()
                data = self.sock.recv(CHUNK if self.read_rate else 256 * 1024)
                if not data:
                    raise ConnectionError('end of stream')
                now = time.monotonic()
                self.inbound.append(now)
                self.received += len(data)
                buffer += data
                while len(buffer) >= 8:
                    length, kind = struct.unpack('>ii', buffer[:8])
                    if len(buffer) < 8 + length:
                        break
                    body = bytes(buffer[8:8 + length])
                    del buffer[:8 + length]
                    if kind == TYPE_JSON:
                        self._message(json.loads(body.decode('utf-8')))
                if self.read_rate:
                    free = max(free, now - 0.1) + len(data) / self.read_rate
                    if free > time.monotonic():
                        time.sleep(free - time.monotonic())
        except (OSError, ConnectionError) as e:
            self.closed_at = time.monotonic()
            self.close_reason = str(e)

    def _message(self, message):
        kind = message.get('type')
        self.messages.append((time.monotonic(), kind))
        if kind == 'hello':
            self.hello = message.get('data') or {}
        elif kind == 'ping' and self.answer_pings:
            # Waits behind the frame that is being sent, like the pong of a real client.
            # zh-CN: 与真实客户端的 pong 一样, 排在正在发送的帧之后.
            threading.Thread(target=self._pong, args=(message.get('data') or {},), daemon=True).start()
        elif kind == 'response':
            self.responses[message.get('id')] = message.get('data') or {}

    def _pong(self, data):
        try:
            self.send_json({'type': 'pong', 'data': data})
        except OSError:
            pass

    def send_json(self, obj):
        payload = json.dumps(obj).encode('utf-8')
        with self.send_lock:
            self.sock.sendall(struct.pack('>ii', len(payload), TYPE_JSON) + payload)

    def send_slowly(self, data, rate, stop_after=None):
        """Returns how many bytes went out. zh-CN: 返回发出的字节数."""
        free = time.monotonic()
        sent = 0
        with self.send_lock:
            while sent < len(data) and (stop_after is None or sent < stop_after):
                if self.closed_at:
                    break
                piece = data[sent:sent + CHUNK]
                try:
                    self.sock.sendall(piece)
                except OSError:
                    break
                sent += len(piece)
                free = max(free, time.monotonic() - 0.1) + len(piece) / rate
                if free > time.monotonic():
                    time.sleep(free - time.monotonic())
        return sent

    def handshake(self):
        if not wait_for(lambda: self.hello is not None, 5):
            return False
        self.send_json({'type': 'hello', 'data': {'extensionVersion': '0.0.0-q240-check', 'protocolVersion': 2, 'features': [],
                                                  'name': 'AutoJs6 slow frame check', 'platform': 'python'}})
        time.sleep(1)
        self.read_rate = self.slow_rate
        return self.closed_at is None

    def silence(self, start, end):
        """Longest time without a byte from the device. zh-CN: 没有收到设备任何字节的最长时间."""
        times = [start] + [t for t in self.inbound if start <= t <= end] + [end]
        return max(b - a for a, b in zip(times, times[1:]))

    def close(self):
        try:
            if self.closed_at is None and self.send_lock.acquire(timeout=0.1):
                self.send_lock.release()
                self.send_json({'type': 'bye', 'data': {'reason': 'user'}})
                time.sleep(0.5)
        except OSError:
            pass
        finally:
            self.paused.set()
            self.sock.close()


def goes_on(client):
    """The heartbeat after the frame: the device pings within 20 to 40 s and stays.
    zh-CN: 该帧之后的心跳: 设备在 20 - 40 s 内发送 ping 且保持连接."""
    start = time.monotonic()
    ping = wait_for(lambda: client.closed_at or any(t > start and k == 'ping' for t, k in client.messages), 50)
    time.sleep(2)
    return bool(ping) and client.closed_at is None


def check_receive(serial, port, rate, name, working):
    content = os.urandom(RECEIVE_BYTES)
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, 'w', zipfile.ZIP_STORED) as archive:
        archive.writestr('project.json', json.dumps({'name': name, 'main': 'main.js'}))
        archive.writestr('main.js', "console.log('slow frame');\n")
        archive.writestr('data.bin', content)
    data = buffer.getvalue()
    client = Client(port)
    try:
        if not report('receive: connected', client.handshake()):
            return
        start = time.monotonic()
        sent = client.send_slowly(struct.pack('>ii', len(data), TYPE_BYTES) + data, rate)
        end = time.monotonic()
        report('receive: the connection outlives the frame', client.closed_at is None and sent >= len(data) and end - start > 85,
               f'{(client.closed_at or end) - start:.1f} s, {sent // 1024} of {len(data) // 1024} KiB'
               + (f', closed: {client.close_reason}' if client.closed_at else ''))
        pings = sum(1 for t, k in client.messages if k == 'ping' and start <= t <= end)
        silence = client.silence(start, end)
        report('receive: the device stays visible to a client that gives up after 25 s', silence < 25,
               f'{pings} pings, longest silence {silence:.1f} s')
        if client.closed_at:
            return
        client.send_json({'type': 'bytes_command', 'md5': hashlib.md5(data).hexdigest(),
                          'data': {'id': name, 'name': name, 'deletedFiles': [], 'override': True, 'command': 'save_project'}})
        remote = f'{working}/{name}/data.bin'
        expected = hashlib.md5(content).hexdigest()
        found = wait_for(lambda: shell(serial, f'md5sum {remote} 2>/dev/null').split(' ')[0].strip() == expected, 60, 1)
        report('receive: the file on the device has the same md5', bool(found))
        report('receive: the heartbeat goes on afterwards', goes_on(client), client.close_reason or 'connected')
    finally:
        client.close()


def read_request(client, path):
    client.send_json({'id': 1, 'type': 'request', 'data': {'method': 'fs.read', 'params': {'path': path, 'encoding': 'base64'}}})


def check_send(serial, port, rate, path, content):
    client = Client(port, read_rate=rate)
    try:
        if not report('send: connected', client.handshake()):
            return
        start = time.monotonic()
        read_request(client, path)
        wait_for(lambda: client.closed_at or 1 in client.responses, 300)
        end = time.monotonic()
        response = client.responses.get(1) or {}
        report('send: the connection outlives the frame', client.closed_at is None and bool(response.get('ok')) and end - start > 85,
               f'{end - start:.1f} s, {client.received // 1024} KiB read'
               + (f', closed: {client.close_reason}' if client.closed_at else ''))
        if client.closed_at:
            return
        same = base64.b64decode((response.get('result') or {}).get('content') or '') == content
        report('send: the content is the same', same)
        report('send: the heartbeat goes on afterwards', goes_on(client), client.close_reason or 'connected')
    finally:
        client.close()


def device_time(serial):
    return shell(serial, "date '+%m-%d %H:%M:%S.000'").strip()


def timed_out(serial, since):
    """Seconds of silence in the line AutoJs6 logs when it gives a peer up. zh-CN: AutoJs6 判失联时的日志行中的静默秒数."""
    match = TIMED_OUT.search(adb(serial, 'logcat', '-d', '-T', since, '-s', 'JsonSocket:W', check=False))
    return int(match.group(1)) / 1000 if match else None


def check_stall_in(serial, port, rate):
    client = Client(port)
    try:
        if not report('stall-in: connected', client.handshake()):
            return
        since = device_time(serial)
        frame = struct.pack('>ii', RECEIVE_BYTES, TYPE_BYTES) + bytes(RECEIVE_BYTES)
        client.answer_pings = False
        client.send_slowly(frame, rate, stop_after=12 * rate)  # 12 s of the frame, then nothing
        start = time.monotonic()
        wait_for(lambda: client.closed_at, 120)
        seconds = (client.closed_at or time.monotonic()) - start
        report('stall-in: given up 60 to 80 s after the last byte', bool(client.closed_at) and 58 <= seconds <= 83,
               f'{seconds:.1f} s, heartbeat timed out after {timed_out(serial, since)} s')
    finally:
        client.close()


def check_stall_out(serial, port, rate, path):
    client = Client(port, read_rate=rate)
    try:
        if not report('stall-out: connected', client.handshake()):
            return
        since = device_time(serial)
        read_request(client, path)
        time.sleep(12)  # 12 s of the answer, then nothing is read
        client.paused.clear()
        start = time.monotonic()
        silent = wait_for(lambda: timed_out(serial, since), 120, 1)
        seconds = time.monotonic() - start
        report('stall-out: given up 40 to 85 s after the last read', bool(silent) and 38 <= seconds <= 88,
               f'{seconds:.1f} s, heartbeat timed out after {silent} s')
    finally:
        client.close()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--only', default=','.join(CHECKS), help='comma list of ' + ', '.join(CHECKS))
    parser.add_argument('--rate', type=int, default=400, help='KiB per second')
    args = parser.parse_args()
    serial, rate = args.serial, args.rate * 1024
    only = [c.strip() for c in args.only.split(',') if c.strip()]
    if any(c not in CHECKS for c in only):
        parser.error('unknown check')
    package = shell(serial, f'dumpsys package {PKG}')
    version = re.search(r'versionCode=(\d+)', package)
    updated = re.search(r'lastUpdateTime=(.+)', package)
    print(f"host {version.group(1) if version else '?'}, installed {updated.group(1).strip() if updated else '?'}, "
          f"API {shell(serial, 'getprop ro.build.version.sdk').strip()}, {args.rate} KiB/s")
    bring_host_to_front(serial)
    started = run_helper(serial, 'start')
    if not started or started.group(5) or started.group(2) != 'true':
        report('server mode on', False, started.group(0) if started else 'no answer from the helper script')
        return 1
    started_here = started.group(1) == 'false'
    report('server mode on', True, f'was running: {started.group(1)}')
    forwards = adb(serial, 'forward', '--list')
    port = int(adb(serial, 'forward', 'tcp:0', f'tcp:{SERVER_PORT}').strip())
    name = 'q240-slow-frame-' + uuid.uuid4().hex[:8]
    storage = shell(serial, 'echo $EXTERNAL_STORAGE').strip() or '/sdcard'
    working = None
    path = f'{storage}/{name}.bin'
    try:
        client = Client(port)
        if client.handshake():
            client.send_json({'id': 7, 'type': 'request', 'data': {'method': 'fs.roots', 'params': {}}})
            wait_for(lambda: 7 in client.responses, 10)
            working = ((client.responses.get(7) or {}).get('result') or {}).get('workingDir')
        client.close()
        if not report('working directory known', bool(working) and working.startswith('/')):
            return 1
        content = os.urandom(SEND_BYTES)
        if 'send' in only or 'stall-out' in only:
            local = os.path.join(os.environ.get('TEMP', '.'), name + '.bin')
            with open(local, 'wb') as f:
                f.write(content)
            try:
                adb(serial, 'push', local, path)
            finally:
                os.remove(local)
        time.sleep(QUIET_SECONDS)
        if 'receive' in only:
            check_receive(serial, port, rate, name, working)
        if 'send' in only:
            check_send(serial, port, rate, path, content)
        if 'stall-in' in only:
            check_stall_in(serial, port, rate)
        if 'stall-out' in only:
            check_stall_out(serial, port, rate, path)
    finally:
        adb(serial, 'forward', '--remove', f'tcp:{port}', check=False)
        report('the forward is removed', adb(serial, 'forward', '--list') == forwards)
        if started_here:
            stopped = run_helper(serial, 'stop', started.group(3))
            report('server mode off again', bool(stopped) and stopped.group(4) == 'false')
        shell(serial, f'rm -rf {path}' + (f' {working}/{name}' if working else ''))
        shell(serial, f'run-as {PKG} rm -f {HELPER_SCRIPT}')
        left = shell(serial, f'ls -d {storage}/{name}* {working or storage}/{name}* 2>/dev/null').strip()
        report('the files on the device are deleted', not left, left)
    print(f"slow frame check: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
