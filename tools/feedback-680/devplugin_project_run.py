"""feedback-680 P2.1 (F5) device check: a project sent the way the VS Code extension sends it runs, with a project.json
that has no packageName, `main` written as "/src/main.js" and a relative require of "./core/Core.js"; an archive that
cannot be unpacked is reported back to the extension as a log line instead of silence.

Usage:
  py -3.12 -I tools/feedback-680/devplugin_project_run.py SERIAL [--keep-server]

Steps:
  1. bring the host to the front and start server mode through a host script (RunIntentActivity) when it is not
     running yet (DevPluginService.enableLocalServer, port 7347; the switch on the drawer follows the state);
  2. adb forward a local port to 7347 and connect like the extension: read the host hello, send an extension hello;
  3. run_project: send the project archive (bytes frame) and its bytes_command, then wait up to 30 s for the log line
     the main script prints after requiring ./core/Core.js (core/Core.js at the project root: the main script's
     require resolves from the project directory, `require.root`);
  4. INFO only: the same project with Core.js beside the main script (src/core/Core.js), which was "Cannot find
     module" before P2.6 (Q15) and loads through the main script directory fallback since then (Q17 = B, checked
     by p2_6_require_fallback_check.py);
  5. unpack failure: send a truncated archive under another id and wait for the "failed to unpack" log line;
  6. bye, remove the forward, stop server mode again if this run started it (unless --keep-server), remove the
     unpacked projects and the helper script (run-as; needs a debuggable host).

Prints PASS / FAIL per step and the matched log lines (without the device id or other hello fields).
"""
import argparse
import hashlib
import io
import json
import re
import socket
import struct
import subprocess
import sys
import time
import zipfile

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
SERVER_PORT = 7347
HELPER_SCRIPT = 'files/f5-server.js'
MARKER = 'AJ6F5'
PROJECT_ID = 'feedback-680-f5-check'
SUBDIR_ID = 'feedback-680-f5-subdir'
BROKEN_ID = 'feedback-680-f5-broken'
TYPE_JSON = 1
TYPE_BYTES = 2
UNPACK_FAILED = re.compile(r'Failed to unpack the project sent from VSCode|解压 VSCode 发来的项目失败')

SERVER_SCRIPT = """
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
    if (!before) {
        svc.enableLocalServer().subscribe(function () {}, function (e) { console.log('%MARKER% server error ' + e); });
    }
    let deadline = Date.now() + 10000;
    while (!svc.isServerSocketConnected() && Date.now() < deadline) sleep(200);
    console.log('%MARKER% server before=' + before + ' listening=' + svc.isServerSocketConnected()
        + ' normally=' + svc.isServerSocketNormallyClosed());
} else {
    svc.disconnectJsonSocketServer();
    // Stopping marks the server as closed on purpose; keep the flag the run found (restore on launch reads it).
    svc.setServerSocketNormallyClosed(%NORMALLY%);
    console.log('%MARKER% server stopped listening=' + svc.isServerSocketConnected());
}
"""


def adb(serial, *args, check=True, timeout=120, stdin=None):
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
    out = shell(serial, f'cmd package resolve-activity --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if '/' in line]
    if lines:
        shell(serial, f'am start -W -n {lines[-1]}')
    else:
        shell(serial, f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(2)


def run_helper(serial, mode, normally='true'):
    script = SERVER_SCRIPT.replace('%MODE%', mode).replace('%MARKER%', MARKER).replace('%NORMALLY%', normally)
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {HELPER_SCRIPT}"', stdin=script.encode(), check=False)
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{HELPER_SCRIPT}')
    pattern = re.compile(MARKER + r' server (?:before=(\w+) listening=(\w+) normally=(\w+)|stopped listening=(\w+)|error (.*))')

    def found():
        for line in adb(serial, 'logcat', '-d', check=False).splitlines():
            match = pattern.search(line)
            if match:
                return match
        return None
    return wait_for(found, 20, 0.5)


def md5_of(name):
    return hashlib.md5(f'{name}'.encode()).hexdigest()


def project_archive(core_dir=''):
    """The shape of the report: no packageName, main given from the project root with a leading slash. The main
    script's own require resolves from the project directory (the working directory, `require.root`), so the module
    is looked up at `<core_dir>core/Core.js` of the project.
    zh-CN: 反馈中的形态: 没有 packageName, main 以前导斜杠从项目根写起. 主脚本自身的 require 从项目目录 (工作目录, require.root) 解析,
    因此模块在项目的 `<core_dir>core/Core.js` 处查找."""
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, 'w', zipfile.ZIP_DEFLATED) as archive:
        archive.writestr('project.json', json.dumps({'name': 'f5-check', 'main': '/src/main.js', 'version': '1.0.0'}))
        archive.writestr('src/main.js', "let core = require('./core/Core.js');\n"
                                        f"console.log('{MARKER} main ' + core.hello());\n")
        archive.writestr(f'{core_dir}core/Core.js', "module.exports = { hello: function () { return 'core-ok'; } };\n")
    return buffer.getvalue()


def broken_archive():
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, 'w', zipfile.ZIP_DEFLATED) as archive:
        archive.writestr('project.json', json.dumps({'name': 'f5-broken', 'main': 'main.js'}))
        archive.writestr('main.js', ''.join(f'log({i});\n' for i in range(4000)))
    data = buffer.getvalue()
    # Cut inside the deflated data of the second entry: unpacking ends with an EOFException.
    # zh-CN: 截断在第二个条目的压缩数据内: 解压以 EOFException 结束.
    return data[:len(data) // 2]


class Peer:
    def __init__(self, port):
        self.sock = socket.create_connection(('127.0.0.1', port), timeout=10)
        self.logs = []
        self.hello = None

    def send(self, payload, kind):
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
        """Read frames for up to [timeout] seconds; answers pings, keeps hello and log lines. zh-CN: 读帧并应答 ping."""
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            self.sock.settimeout(max(0.1, deadline - time.monotonic()))
            try:
                length, kind = struct.unpack('>ii', self.read_exact(8))
            except socket.timeout:
                return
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

    def wait_log(self, pattern, timeout):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            for line in self.logs:
                if pattern.search(line):
                    return line
            self.pump(min(1.0, deadline - time.monotonic()))
        return None

    def close(self):
        try:
            self.send_json({'type': 'bye', 'data': {'reason': 'feedback-680 P2.1 check finished'}})
            time.sleep(0.5)
        finally:
            self.sock.close()


def send_project(peer, project_id, name, data):
    digest = hashlib.md5(data).hexdigest()
    peer.send(data, TYPE_BYTES)
    peer.send_json({'type': 'bytes_command', 'md5': digest,
                    'data': {'id': project_id, 'name': name, 'deletedFiles': [], 'override': True,
                             'command': 'run_project'}})


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--keep-server', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    failures = 0
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {PKG}'))
    print(f"device {serial}: API {shell(serial, 'getprop ro.build.version.sdk').strip()}, "
          f"host versionCode {match.group(1) if match else '?'}")
    shell(serial, f'am force-stop {PKG}')
    bring_host_to_front(serial)
    started = run_helper(serial, 'start')
    if not started or started.group(5) or started.group(2) != 'true':
        print(f"start server mode: FAIL {started.group(0) if started else 'no answer from the helper script'}")
        return 1
    started_here = started.group(1) == 'false'
    print(f"start server mode: PASS (was running {started.group(1)})")
    local_port = adb(serial, 'forward', 'tcp:0', f'tcp:{SERVER_PORT}').strip()
    peer = None
    try:
        peer = Peer(int(local_port))
        peer.pump(3)
        print(f"host hello: {'PASS' if peer.hello is not None else 'FAIL'}"
              + (f" (protocol {peer.hello.get('protocol_version')}, app {peer.hello.get('app_version_code')})" if peer.hello else ''))
        failures += peer.hello is None
        peer.send_json({'type': 'hello', 'data': {'extensionVersion': '0.0.0-f5-check', 'protocolVersion': 2,
                                                  'features': [], 'name': 'feedback-680 P2.1 check', 'platform': 'python'}})
        peer.pump(1)

        send_project(peer, PROJECT_ID, 'f5-check', project_archive())
        line = peer.wait_log(re.compile(MARKER + r' main core-ok'), 30)
        if line is None:
            console = [l for l in adb(serial, 'logcat', '-d', check=False).splitlines() if MARKER + ' main' in l]
            line = console[-1].split(MARKER, 1)[1] if console else None
            source = 'logcat'
        else:
            source = 'extension log'
        print(f"run project (no packageName, main /src/main.js, require ./core/Core.js): "
              f"{'PASS' if line else 'FAIL'}" + (f" via {source}: {line.strip()[-60:]}" if line else ''))
        failures += line is None
        if line is None and 'ErrorDialogActivity' in shell(serial, 'dumpsys activity activities | grep -i resumed'):
            print('    the host showed ErrorDialogActivity (the project was rejected); closing it')
            shell(serial, 'input keyevent KEYCODE_BACK')

        # The same main script with Core.js next to it (src/core/Core.js): "Cannot find module" before P2.6 (Q15),
        # loaded through the main script directory fallback since then (Q17 = B). Reported, not counted.
        # zh-CN: 同一主脚本, Core.js 放在它旁边 (src/core/Core.js): P2.6 之前为 "Cannot find module" (Q15), 之后经主脚本目录回退加载 (Q17 = B). 只报告, 不计失败.
        peer.logs.clear()
        send_project(peer, SUBDIR_ID, 'f5-subdir', project_archive('src/'))
        line = peer.wait_log(re.compile(r"AJ6F5 main core-ok|Cannot find module '\./core/Core\.js'"), 30)
        found = re.search(r"Cannot find module '[^']+' \(from [^)]*\)", line or '')
        shown = (found.group(0).replace(f'/data/user/0/{PKG}/cache/remote_project/{md5_of(SUBDIR_ID)}', '<project dir>')
                 if found else (line or 'no answer').strip()[-60:])
        print(f'INFO Core.js beside the main script (src/core/Core.js): {shown}')

        peer.logs.clear()
        send_project(peer, BROKEN_ID, 'f5-broken', broken_archive())
        line = peer.wait_log(UNPACK_FAILED, 20)
        print(f"unpack failure reported to the extension: {'PASS' if line else 'FAIL'}"
              + (f": {line.strip()[:120]}" if line else ''))
        failures += line is None
    finally:
        if peer is not None:
            peer.close()
        adb(serial, 'forward', '--remove', f'tcp:{local_port}', check=False)
        if started_here and not args.keep_server:
            stopped = run_helper(serial, 'stop', started.group(3))
            ok = bool(stopped) and stopped.group(4) == 'false'
            print(f"stop server mode again: {'PASS' if ok else 'FAIL'}")
            failures += not ok
        dirs = ' '.join(f'cache/remote_project/{md5_of(i)}' for i in (PROJECT_ID, SUBDIR_ID, BROKEN_ID))
        shell(serial, f'run-as {PKG} rm -rf {dirs} {HELPER_SCRIPT}')
        shell(serial, 'input keyevent KEYCODE_HOME')
    print(f"F5 project run: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
