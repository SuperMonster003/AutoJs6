"""3-Probe P2.3 / P2.4 device check: the debug service of 3-Probe Debugger reached over the development connection, the
way the VS Code extension will reach it (roadmap P2.4, T105, T106; protocol: docs/dev/debug-adapter-protocol-v1.md,
"Development Connection Tunnel").

Usage:
  py -3.12 -I tools/debug/dev_connection_tunnel_check.py SERIAL [--prepare-plugin] [--keep-server]

Needs a debuggable AutoJs6 (run-as) with 3-Probe Debugger installed and authorized. `--prepare-plugin` opens the plugin
once (activation) and enables it in Plugin Center for the run, then puts the enable choice back; without it the plugin
has to be activated and enabled already.

Steps:
  1. (`--prepare-plugin`) activate and enable 3-Probe Debugger; bring the host to the front, record the state of the debug service and start server mode (port 7347) through a
     host script (RunIntentActivity) when it is not running yet;
  2. connect like the extension (adb forward); the host hello announces the feature `dap`;
  3. automatic start (T19, T106): when the service was stopped and the plugin has no user stop recorded, the handshake
     starts it without a request; the hold ends with the connection (the service stops again);
  4. `debug.start` answers the `debug.info` result with state `running` and the DAP port;
  5. tunnel: a `message` without `open` is closed with `not_open`; `open` -> initialize -> launch (text, stopOnEntry)
     -> configurationDone -> `stopped` (reason entry) -> disconnect -> `close`; `debug.info` shows the tunnel;
  6. the drawer switch turned off (a user stop): a new handshake does not start the service;
  7. bye, remove the forward, put the debug service and server mode back the way the run found them, remove the
     helper script.

Prints PASS / FAIL / INFO per step and key values only (no device id, hello fields or DAP payloads).
"""
import argparse
import json
import re
import socket
import struct
import subprocess
import sys
import time

PKG = 'org.autojs.autojs6'
PLUGIN_PKG = 'io.github.supermonster003.autojs6.plugin.three.probe.debugger'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
SERVER_PORT = 7347
HELPER_SCRIPT = 'files/probe-p24-helper.js'
MARKER = 'AJ6P24'
TYPE_JSON = 1

HELPER = """
let mode = '%MODE%';
let marker = '%MARKER%';
let plugin = '%PLUGIN%';
let owner = org.autojs.autojs.app.tool.DebugAdapterOwner.Companion.get(context);
function debugState() {
    let status = owner.status();
    let state = status == null ? null : status.getString('statusState');
    return state == null ? 'stopped' : String(state);
}
// AutoJs.devPluginService is internal (its getter name carries the module suffix), so find it by prefix.
function devService() {
    let host = org.autojs.autojs.AutoJs.getInstance();
    let getters = host.getClass().getMethods();
    for (let i = 0; i < getters.length; i++) {
        if (String(getters[i].getName()).indexOf('getDevPluginService') === 0) return getters[i].invoke(host);
    }
    return null;
}
if (mode === 'status') {
    console.log(marker + ' status debug=' + debugState() + ' wanted=' + owner.getState().getValue().getState());
} else if (mode.indexOf('wait:') === 0) {
    let target = mode.substring(5);
    let deadline = Date.now() + 15000;
    while (debugState() !== target && Date.now() < deadline) sleep(200);
    console.log(marker + ' status debug=' + debugState() + ' wanted=' + owner.getState().getValue().getState());
} else if (mode === 'switch-off') {
    owner.disconnect();
    let deadline = Date.now() + 15000;
    while (debugState() !== 'stopped' && Date.now() < deadline) sleep(200);
    console.log(marker + ' status debug=' + debugState() + ' wanted=' + owner.getState().getValue().getState());
} else if (mode === 'switch-on') {
    ui.run(function () { owner.connect(false); });
    let deadline = Date.now() + 15000;
    while (debugState() !== 'running' && Date.now() < deadline) sleep(200);
    console.log(marker + ' status debug=' + debugState() + ' wanted=' + owner.getState().getValue().getState());
} else if (mode === 'server-start') {
    let svc = devService();
    let before = svc.isServerSocketConnected();
    if (!before) {
        svc.enableLocalServer().subscribe(function () {}, function (e) { console.log(marker + ' server error ' + e); });
    }
    let deadline = Date.now() + 10000;
    while (!svc.isServerSocketConnected() && Date.now() < deadline) sleep(200);
    console.log(marker + ' server before=' + before + ' listening=' + svc.isServerSocketConnected()
        + ' normally=' + svc.isServerSocketNormallyClosed());
} else if (mode.indexOf('server-stop:') === 0) {
    let svc = devService();
    svc.disconnectJsonSocketServer();
    // Stopping marks the server as closed on purpose; keep the flag the run found (restore on launch reads it).
    svc.setServerSocketNormallyClosed(mode.substring(12) === 'true');
    console.log(marker + ' server stopped listening=' + svc.isServerSocketConnected());
} else if (mode === 'plugin-enable' || mode.indexOf('plugin-restore:') === 0) {
    let store = org.autojs.autojs.core.plugin.center.PluginEnableStore.INSTANCE;
    let prefs = context.getSharedPreferences('plugin_center_enable_state', 0);
    let key = 'key_$_enabled_plugin_$_' + plugin;
    if (mode === 'plugin-enable') {
        let prev = prefs.contains(key) ? String(prefs.getBoolean(key, false)) : 'none';
        store.setEnabled(context, plugin, true);
        console.log(marker + ' plugin prev=' + prev + ' enabled=' + store.isEnabled(context, plugin, false));
    } else {
        let prev = mode.substring(15);
        // No saved choice before the run: drop the one the run saved (the plugin is off by default).
        if (prev === 'none') prefs.edit().remove(key).commit();
        else store.setEnabled(context, plugin, prev === 'true');
        console.log(marker + ' plugin restored=' + prev);
    }
}
"""

STATUS = re.compile(MARKER + r' status debug=(\w+) wanted=(\w+)')
PLUGIN = re.compile(MARKER + r' plugin (?:prev=(\w+) enabled=(\w+)|restored=(\w+))')
SERVER = re.compile(MARKER + r' server (?:before=(\w+) listening=(\w+) normally=(\w+)|stopped listening=(\w+)|error (.*))')

# A text launch that stops on entry. zh-CN: 在入口处停下的文本启动.
LAUNCH_CONTENT = "let total = 0;\nfor (let i = 0; i < 3; i++) total += i;\nconsole.log('p24 tunnel check ' + total);\n"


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


def bring_to_front(serial, package=PKG):
    out = shell(serial, f'cmd package resolve-activity --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {package}')
    lines = [line.strip() for line in out.splitlines() if '/' in line and ' ' not in line.strip()]
    if lines:
        shell(serial, f'am start -W -n {lines[-1]}')
    else:
        shell(serial, f'monkey -p {package} -c android.intent.category.LAUNCHER 1')
    time.sleep(2)


def run_helper(serial, mode, pattern, timeout=30):
    script = HELPER.replace('%MODE%', mode).replace('%MARKER%', MARKER).replace('%PLUGIN%', PLUGIN_PKG)
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {HELPER_SCRIPT}"', stdin=script.encode(), check=False)
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{HELPER_SCRIPT}')

    def found():
        for line in adb(serial, 'logcat', '-d', check=False).splitlines():
            match = pattern.search(line)
            if match:
                return match
        return None
    return wait_for(found, timeout, 0.5)


def debug_status(serial, mode='status'):
    match = run_helper(serial, mode, STATUS)
    return match.group(1) if match else None


def version_code(serial, package):
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {package}'))
    return match.group(1) if match else None


class Peer:
    def __init__(self, port, name):
        self.sock = socket.create_connection(('127.0.0.1', port), timeout=10)
        self.name = name
        self.hello = None
        self.responses = {}
        self.dap = []
        self.next_id = 1

    def send_json(self, obj):
        payload = json.dumps(obj).encode('utf-8')
        self.sock.sendall(struct.pack('>ii', len(payload), TYPE_JSON) + payload)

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
        """Reads frames for up to [timeout] seconds; answers pings, keeps hello, responses and dap frames."""
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            self.sock.settimeout(max(0.05, deadline - time.monotonic()))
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
            elif kind_name == 'response':
                self.responses[message.get('id')] = data or {}
            elif kind_name == 'dap' and isinstance(data, dict):
                self.dap.append(data)

    def handshake(self):
        self.pump(3)
        if self.hello is None:
            return False
        self.send_json({'type': 'hello', 'data': {'extensionVersion': '0.0.0-p24-check', 'protocolVersion': 2,
                                                  'features': [], 'name': self.name, 'platform': 'python'}})
        self.pump(1)
        return True

    def request(self, method, timeout=20):
        request_id = self.next_id
        self.next_id += 1
        self.send_json({'id': request_id, 'type': 'request', 'data': {'method': method, 'params': {}}})
        deadline = time.monotonic() + timeout
        while request_id not in self.responses and time.monotonic() < deadline:
            self.pump(min(0.5, deadline - time.monotonic()))
        return self.responses.pop(request_id, None)

    def info(self):
        response = self.request('debug.info')
        return response.get('result') if response and response.get('ok') else None

    def dap_frame(self, data):
        self.send_json({'type': 'dap', 'data': data})

    def wait_dap(self, predicate, timeout):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            for index, frame in enumerate(self.dap):
                if predicate(frame):
                    return self.dap.pop(index)
            self.pump(min(0.5, deadline - time.monotonic()))
        return None

    def close(self):
        try:
            self.send_json({'type': 'bye', 'data': {'reason': '3-probe P2.4 check finished'}})
            time.sleep(0.5)
        except OSError:
            pass
        finally:
            self.sock.close()


class Dap:
    """DAP messages inside the tunnel of [peer]. zh-CN: [peer] 隧道里的 DAP 消息."""

    def __init__(self, peer):
        self.peer = peer
        self.seq = 1
        self.events = []

    def send(self, command, arguments=None):
        seq = self.seq
        self.seq += 1
        message = {'seq': seq, 'type': 'request', 'command': command}
        if arguments is not None:
            message['arguments'] = arguments
        self.peer.dap_frame({'kind': 'message', 'payload': json.dumps(message)})
        return seq

    def _take(self, predicate, timeout):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            for index, message in enumerate(self.events):
                if predicate(message):
                    return self.events.pop(index)
            frame = self.peer.wait_dap(lambda f: True, min(0.5, deadline - time.monotonic()))
            if frame is None:
                continue
            if frame.get('kind') == 'close':
                return {'closed': frame}
            if frame.get('kind') == 'message':
                self.events.append(json.loads(frame.get('payload') or '{}'))
        return None

    def response(self, seq, timeout=20):
        return self._take(lambda m: m.get('type') == 'response' and m.get('request_seq') == seq, timeout)

    def event(self, name, timeout=20):
        return self._take(lambda m: m.get('type') == 'event' and m.get('event') == name, timeout)


def report(label, ok, detail=''):
    print(f"{label}: {'PASS' if ok else 'FAIL'}" + (f' ({detail})' if detail else ''))
    return 0 if ok else 1


def connect(serial, port, name):
    peer = Peer(port, name)
    if not peer.handshake():
        peer.close()
        return None
    return peer


def tunnel_round_trip(peer):
    failures = 0
    peer.dap_frame({'kind': 'message', 'payload': '{}'})
    frame = peer.wait_dap(lambda f: f.get('kind') == 'close', 5)
    failures += report('message without open is closed', bool(frame) and frame.get('errorCode') == 'not_open',
                       frame.get('errorCode') if frame else 'no close frame')

    peer.dap_frame({'kind': 'open', 'clientName': '3-probe P2.4 check'})
    dap = Dap(peer)
    seq = dap.send('initialize', {'clientID': 'p24-check', 'clientName': '3-probe P2.4 check', 'adapterID': 'autojs6',
                                  'linesStartAt1': True, 'columnsStartAt1': True, 'pathFormat': 'path',
                                  'supportsVariableType': True})
    response = dap.response(seq)
    ok = bool(response) and response.get('success') is True
    detail = 'closed: ' + str(response['closed'].get('errorCode')) if response and 'closed' in response else (
        f"{len((response or {}).get('body') or {})} capabilities" if ok else str((response or {}).get('message')))
    failures += report('tunnel initialize', ok, detail)
    if not ok:
        return failures + 1
    info = peer.info()
    failures += report('debug.info shows the tunnel', bool(info) and info.get('tunnel') is True)

    seq = dap.send('launch', {'content': LAUNCH_CONTENT, 'program': 'p24-tunnel-check.js', 'stopOnEntry': True,
                              'engine': 'rhino'})
    initialized = dap.event('initialized', 20)
    failures += report('initialized event', bool(initialized) and 'closed' not in initialized)
    done = dap.send('configurationDone')
    launch = dap.response(seq, 30)
    failures += report('launch', bool(launch) and launch.get('success') is True,
                       '' if launch and launch.get('success') else str((launch or {}).get('message')))
    dap.response(done, 10)
    stopped = dap.event('stopped', 30)
    reason = ((stopped or {}).get('body') or {}).get('reason')
    failures += report('stopped event', bool(stopped) and 'closed' not in stopped, f'reason {reason}')
    if stopped and 'closed' not in stopped:
        seq = dap.send('threads')
        threads = dap.response(seq)
        count = len(((threads or {}).get('body') or {}).get('threads') or [])
        failures += report('threads while stopped', count > 0, f'{count} thread(s)')

    seq = dap.send('disconnect', {'terminateDebuggee': True})
    response = dap.response(seq, 20)
    failures += report('disconnect', bool(response) and response.get('success') is True)
    peer.dap_frame({'kind': 'close'})
    peer.pump(1)
    info = peer.info()
    failures += report('tunnel closed', bool(info) and info.get('tunnel') is False)
    return failures


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--keep-server', action='store_true')
    parser.add_argument('--prepare-plugin', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    failures = 0
    plugin_version = version_code(serial, PLUGIN_PKG)
    print(f"device: API {shell(serial, 'getprop ro.build.version.sdk').strip()}, host versionCode "
          f"{version_code(serial, PKG) or '?'}, plugin versionCode {plugin_version or 'not installed'}")
    prepared = None
    if args.prepare_plugin:
        bring_to_front(serial, PLUGIN_PKG)
        bring_to_front(serial)
        prepared = run_helper(serial, 'plugin-enable', PLUGIN)
        ok = bool(prepared) and prepared.group(2) == 'true'
        failures += report('prepare plugin (activated, enabled)', ok, f'saved choice before {prepared.group(1)}' if prepared else 'no answer')
        if not ok:
            return 1
    else:
        bring_to_front(serial)
    initial = debug_status(serial)
    if initial is None:
        print('read the debug service state: FAIL (no answer from the helper script)')
        return 1
    print(f'INFO debug service before the run: {initial}')
    started = run_helper(serial, 'server-start', SERVER)
    if not started or started.group(5) or started.group(2) != 'true':
        print(f"start server mode: FAIL {started.group(0) if started else 'no answer from the helper script'}")
        return 1
    started_here = started.group(1) == 'false'
    print(f"start server mode: PASS (was running {started.group(1)})")
    local_port = int(adb(serial, 'forward', 'tcp:0', f'tcp:{SERVER_PORT}').strip())
    peer = None
    try:
        peer = Peer(local_port, '3-probe P2.4 check')
        peer.pump(3)
        features = (peer.hello or {}).get('features') or []
        failures += report('hello announces dap', 'dap' in features, f"{len(features)} feature(s)")
        if peer.hello is None:
            return 1
        peer.send_json({'type': 'hello', 'data': {'extensionVersion': '0.0.0-p24-check', 'protocolVersion': 2,
                                                  'features': [], 'name': peer.name, 'platform': 'python'}})
        peer.pump(1)
        info = peer.info()
        if not info:
            return failures + report('debug.info', False, 'no result')
        print(f"INFO debug.info: supported {info.get('supported')}, available {info.get('available')}, "
              f"reason {info.get('reason')}, autoStart {info.get('autoStart')}, plugin {info.get('pluginVersionCode')}")
        if not info.get('available'):
            return failures + report('3-Probe Debugger available', False, str(info.get('reason')))

        # Automatic start on handshake. zh-CN: 握手时自动开启.
        if initial == 'stopped' and info.get('autoStart'):
            reached = wait_for(lambda: (peer.info() or {}).get('state') == 'running', 15, 0.5)
            if reached:
                print('automatic start on handshake: PASS')
                peer.close()
                peer = None
                after = debug_status(serial, 'wait:stopped')
                failures += report('hold ends with the connection', after == 'stopped', f'debug service {after}')
                peer = connect(serial, local_port, '3-probe P2.4 check')
                if peer is None:
                    return failures + report('reconnect', False)
            else:
                print('INFO automatic start on handshake: not started (the plugin records a user stop from an earlier '
                      'run; a fresh plugin install checks it)')
        else:
            print(f"INFO automatic start on handshake: not checked (service {initial}, autoStart {info.get('autoStart')})")

        response = peer.request('debug.start', 30)
        result = (response or {}).get('result') or {}
        ok = bool(response) and response.get('ok') is True and result.get('state') == 'running'
        failures += report('debug.start', ok, f"state {result.get('state')}, dapPort {result.get('dapPort')}, "
                                              f"relayPort {result.get('relayPort')}" if ok else str((response or {}).get('error')))
        if ok:
            failures += tunnel_round_trip(peer)
        peer.close()
        peer = None

        # A user stop keeps the handshake from starting the service. zh-CN: 用户停止后握手不再开启服务.
        after = debug_status(serial, 'switch-off')
        failures += report('drawer switch off', after == 'stopped', f'debug service {after}')
        peer = connect(serial, local_port, '3-probe P2.4 check')
        if peer is None:
            return failures + report('reconnect', False)
        time.sleep(4)
        state = (peer.info() or {}).get('state')
        failures += report('no automatic start after a user stop', state == 'stopped', f'state {state}')
    finally:
        if peer is not None:
            peer.close()
        adb(serial, 'forward', '--remove', f'tcp:{local_port}', check=False)
        if initial == 'running':
            restored = debug_status(serial, 'switch-on')
            failures += report('debug service back on', restored == 'running', f'debug service {restored}')
        else:
            print(f'INFO debug service left stopped (the drawer switch is off)')
        if started_here and not args.keep_server:
            stopped = run_helper(serial, f'server-stop:{started.group(3)}', SERVER)
            ok = bool(stopped) and stopped.group(4) == 'false'
            failures += report('stop server mode again', ok)
        if prepared:
            restored = run_helper(serial, f'plugin-restore:{prepared.group(1)}', PLUGIN)
            failures += report('enable choice put back', bool(restored), prepared.group(1))
        shell(serial, f'run-as {PKG} rm -f {HELPER_SCRIPT}')
        shell(serial, 'input keyevent KEYCODE_HOME')
    print(f"P2.4 development connection tunnel: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
