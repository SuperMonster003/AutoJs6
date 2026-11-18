"""Device check of the client identity in the dev connection hello (JetBrains plugin roadmap P7.1 / P7.2, appendix B).

Usage:
  py -3.12 -I -u tools/jetbrains-p7/dev_client_identity_check.py -s SERIAL [--out DIR] [--cases server,client]

The host must be a debuggable build containing P7.1 (run-as and the DevClientIdentity class). Steps:
  server  server mode (the IDE connects to AutoJs6, adb forward to 7347): a hello without `client` (VSCode extension)
          and a hello with `client: "jetbrains"` + `ide` connect side by side; checks the identities the host keeps,
          captures the connect toasts, the server mode manager (one row per client, JetBrains icon) and the
          disconnect toast of the JetBrains client.
  client  client mode (AutoJs6 connects to the IDE, adb reverse to a port on this PC): a JetBrains client that first
          answers `pending` (approval hint names the IDE) and then accepts, with the client mode manager captured;
          a JetBrains client 0.9.0 and a VSCode extension 1.0.12 that the host must reject (dialog captured); a
          VSCode extension 1.3.0 without `client` that is accepted as before.
Each item prints PASS / FAIL with its key values; screenshots (downscaled PNG) go to --out. Nothing here prints
tokens, device ids or screen text. Server mode is stopped again when this run started it; client connections are
switched off at the end of each case.
zh-CN: 开发连接 hello 中客户端身份的设备检查 (JetBrains 插件路线图 P7.1 / P7.2, 附录 B). 宿主须为含 P7.1 的可调试构建.
server: 服务端模式 (经 adb forward 连 7347), 无 client 与 client=jetbrains 两个连接并存, 核对宿主记录的身份, 截取连接提示,
服务端模式管理器 (每个客户端一行, JetBrains 图标) 与 JetBrains 断开提示. client: 客户端模式 (经 adb reverse 连到本机端口),
JetBrains 先回 pending 再接受 (等待确认提示显示 IDE 名称, 截取客户端模式管理器), JetBrains 0.9.0 与 VSCode 1.0.12 须被拒绝
(截取对话框), 无 client 的 VSCode 1.3.0 照常接受. 每项输出 PASS / FAIL 与关键数值, 截图 (缩小的 PNG) 存到 --out.
"""
import argparse
import io
import json
import pathlib
import re
import socket
import struct
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / 'issue597'))

from protocol_client import PKG, RUN_INTENT, Peer, ServerSession, adb, bring_host_to_front, describe_host, shell, wait_for  # noqa: E402

MARKER = 'AJ6P7ID'
PROBE_PATH = 'files/aj6-p7-probe.js'
FEATURES = ['heartbeat', 'request', 'fs', 'bye', 'fs.chunked', 'pairing']
PC_NAME = 'P7-CHECK-PC'
JETBRAINS = {'client': 'jetbrains', 'clientVersion': '1.0.0', 'ide': 'WebStorm 2026.2', 'extensionVersion': '1.1.0'}

# Host script run by RunIntentActivity. "ui" gives it an Activity, so the managers and the rejection dialog can show.
# zh-CN: 由 RunIntentActivity 运行的宿主脚本. "ui" 模式提供 Activity, 管理器与拒绝对话框得以显示.
PROBE = r'''%UI%
let host = org.autojs.autojs.AutoJs.getInstance();
let methods = host.getClass().getMethods();
let svc = null;
for (let i = 0; i < methods.length; i++) {
    if (String(methods[i].getName()).indexOf('getDevPluginService') === 0) svc = methods[i].invoke(host);
}
let mode = '%MODE%', arg = '%ARG%', hold = %HOLD%;
let out = function (s) { console.log('%MARKER% ' + s); };
let describe = function (tag, conn) {
    let id = conn.getPeerIdentity();
    out(tag + ' kind=' + id.getKind() + ' display=' + id.getDisplayName() + ' | description=' + id.getDescription()
        + ' | version=' + id.getDisplayVersion() + ' protocol=' + conn.getPeerProtocolVersion() + ' name=' + conn.getPeerName());
};
let notify = org.autojs.autojs.core.pref.keys.ConnectionKeys.SERVER_MODE_NOTIFY_CONNECTION_CHANGES;
if (mode === 'state') {
    let conns = svc.getServerConnections();
    out('state notify=' + notify.get() + ' server=' + conns.size()
        + ' clientNormally=' + org.autojs.autojs.pluginclient.JsonSocketClient.Companion.isClientSocketNormallyClosed());
    for (let i = 0; i < conns.size(); i++) describe('server', conns.get(i));
    out('state end');
} else if (mode === 'notify') {
    let before = notify.get();
    notify.set(arg === 'true');
    out('notify before=' + before + ' now=' + notify.get());
} else if (mode === 'client-normally') {
    org.autojs.autojs.pluginclient.JsonSocketClient.Companion.setClientSocketNormallyClosed(arg === 'true');
    out('notify clientNormally=' + org.autojs.autojs.pluginclient.JsonSocketClient.Companion.isClientSocketNormallyClosed());
} else if (mode === 'server-manager') {
    let tool = new org.autojs.autojs.app.tool.JsonSocketServerTool(activity);
    let dialog = org.autojs.autojs.ui.devplugin.ServerModeManagerDialog.Companion.show(activity, tool);
    out('manager shown');
    setTimeout(function () { dialog.dismiss(); out('manager closed'); activity.finish(); exit(); }, hold * 1000);
} else if (mode === 'client') {
    let Client = org.autojs.autojs.pluginclient.JsonSocketClient;
    svc.connectToRemoteServer(activity, arg, false).subscribe(function () {}, function (e) { out('client error ' + e); });
    threads.start(function () {
        let deadline = Date.now() + 15000;
        let settled = function () {
            let c = svc.getJsonSocketClient();
            let state = Client.Companion.getCxnState().getValue();
            return c && c.getPeerHelloAt() > 0 && !c.isWaitingForApproval() && state && !state.isConnecting();
        };
        while (Date.now() < deadline && !settled()) sleep(200);
        sleep(500);
        let c = svc.getJsonSocketClient();
        out('client connected=' + svc.isJsonSocketClientConnected() + ' rejected=' + (c ? c.isExtensionVersionCheckFailed() : 'none'));
        if (c) describe('client', c);
        ui.run(function () {
            let dialog = null;
            if (svc.isJsonSocketClientConnected()) {
                let tool = new org.autojs.autojs.app.tool.JsonSocketClientTool(activity);
                dialog = org.autojs.autojs.ui.devplugin.ClientModeManagerDialog.Companion.show(activity, tool);
                out('manager shown');
            }
            setTimeout(function () {
                if (dialog) dialog.dismiss();
                if (svc.isJsonSocketClientConnected()) svc.disconnectJsonSocketClient();
                out('client done');
                activity.finish();
                exit();
            }, hold * 1000);
        });
    });
}
'''


def marker_lines(serial):
    """The probe's lines in logcat, each once: with a dev connection open the host also logs the `log` frame it sends,
    whose JSON ends with `"}}` after the text. zh-CN: 探针在 logcat 中的输出, 每行只取一次: 有开发连接时宿主还会记录发出的
    `log` 帧, 其 JSON 在文本后以 `"}}` 结尾."""
    lines = []
    for line in adb(serial, 'logcat', '-d', '-v', 'brief', check=False).splitlines():
        if MARKER + ' ' not in line:
            continue
        text = line.split(MARKER + ' ', 1)[1].strip()
        lines.append(text[:-3] if text.endswith('"}}') else text)
    return list(dict.fromkeys(lines))


def run_probe(serial, mode, arg='', hold=0, ui=False, expect=None, timeout=25):
    """Runs the probe and returns the marker lines it printed once [expect] (a regex) shows up."""
    script = (PROBE.replace('%UI%', '"ui";' if ui else '').replace('%MODE%', mode).replace('%ARG%', arg)
              .replace('%HOLD%', str(hold)).replace('%MARKER%', MARKER))
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {PROBE_PATH}"', stdin=script.encode(), check=False)
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{PROBE_PATH}')
    pattern = re.compile(expect or (MARKER + ' (state end|notify )'))

    def lines():
        found = marker_lines(serial)
        return found if any(pattern.search(MARKER + ' ' + x) for x in found) else None
    return wait_for(lines, timeout, 0.5) or []


def screenshot(serial, out_dir, name):
    if out_dir is None:
        return None
    png = subprocess_screencap(serial)
    path = out_dir / f'{name}.png'
    try:
        from PIL import Image
        image = Image.open(io.BytesIO(png))
        image.thumbnail((540, 1260))
        image.save(path, optimize=True)
    except ImportError:
        path.write_bytes(png)
    return path


def subprocess_screencap(serial):
    import subprocess
    return subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'], capture_output=True, timeout=30).stdout


class Report:
    def __init__(self):
        self.failures = 0

    def item(self, name, ok, detail=''):
        self.failures += 0 if ok else 1
        print(f"{'PASS' if ok else 'FAIL'} {name}{': ' + detail if detail else ''}", flush=True)


def ide_hello(**fields):
    return {'protocolVersion': 2, 'features': FEATURES, 'name': PC_NAME, 'platform': 'win32', **fields}


def identity_of(lines, tag, name=None):
    for line in lines:
        if line.startswith(tag + ' kind=') and (name is None or line.endswith('name=' + name)):
            return line
    return None


def check_server(serial, out_dir, report):
    session = ServerSession(serial)
    ok, detail = session.start()
    report.item('server mode listening', ok, detail)
    if not ok:
        return
    notify = run_probe(serial, 'state')
    notify_was = next((x for x in notify if x.startswith('state notify=')), '')
    restore_notify = 'notify=false' in notify_was
    if restore_notify:
        run_probe(serial, 'notify', 'true')
    peers = []
    try:
        vscode = Peer(serial, PC_NAME)
        peers.append(vscode)
        vscode.pump(3)
        vscode.send_json({'type': 'hello', 'data': ide_hello(extensionVersion='1.3.0')})
        time.sleep(0.6)
        screenshot(serial, out_dir, 'server-1-vscode-connected-toast')
        vscode.pump(2.5)

        jetbrains = Peer(serial, PC_NAME)
        peers.append(jetbrains)
        jetbrains.pump(3)
        jetbrains.send_json({'type': 'hello', 'data': ide_hello(**JETBRAINS)})
        time.sleep(0.6)
        screenshot(serial, out_dir, 'server-2-jetbrains-connected-toast')
        for peer in peers:
            peer.pump(1)

        lines = run_probe(serial, 'state')
        count = next((x for x in lines if x.startswith('state notify=')), '')
        servers = [x for x in lines if x.startswith('server ')]
        report.item('server mode keeps both clients', len(servers) == 2, count)
        vs = next((x for x in servers if 'kind=VSCODE' in x), None)
        report.item('hello without client is VSCode', bool(vs and 'display=VSCode |' in vs and 'version=1.3.0' in vs), vs or 'missing')
        jb = next((x for x in servers if 'kind=JETBRAINS' in x), None)
        report.item('hello with client=jetbrains shows the IDE', bool(
            jb and 'display=WebStorm 2026.2 |' in jb and 'description=JetBrains IDE (WebStorm 2026.2)' in jb and 'version=1.0.0' in jb),
            jb or 'missing')

        # The manager keeps refreshing while it is open; keep both connections answering pings meanwhile.
        # zh-CN: 管理器打开期间持续刷新; 同时保持两个连接应答心跳.
        run_probe(serial, 'server-manager', hold=6, ui=True, expect=MARKER + ' manager shown')
        for peer in peers:
            peer.pump(2.5)
        shot = screenshot(serial, out_dir, 'server-3-manager')
        report.item('server mode manager captured', True, str(shot.name) if shot else 'no --out')
        for peer in peers:
            peer.pump(4)

        jetbrains.close('user')
        peers.remove(jetbrains)
        time.sleep(0.6)
        screenshot(serial, out_dir, 'server-4-jetbrains-disconnected-toast')
        vscode.pump(2)
        lines = run_probe(serial, 'state')
        left = [x for x in lines if x.startswith('server ')]
        report.item('JetBrains client left, VSCode stays', len(left) == 1 and 'kind=VSCODE' in left[0], f'{len(left)} left')
    finally:
        for peer in peers:
            peer.close('user')
        if restore_notify:
            run_probe(serial, 'notify', 'false')
        stopped = session.close()
        report.item('server mode left as found', stopped in (None, True), 'stopped' if stopped else 'was running before')


class FakeIde:
    """A listening IDE for client mode, reached by the device through adb reverse."""

    def __init__(self, serial):
        self.serial = serial
        self.server = socket.socket()
        self.server.bind(('127.0.0.1', 0))
        self.server.listen(1)
        self.port = self.server.getsockname()[1]
        adb(serial, 'reverse', f'tcp:{self.port}', f'tcp:{self.port}')
        self.sock = None
        self.device_hello = None
        self.bye = None

    def accept(self, timeout=15):
        self.server.settimeout(timeout)
        self.sock, _ = self.server.accept()
        self.sock.settimeout(10)

    def send_json(self, obj):
        payload = json.dumps(obj).encode('utf-8')
        self.sock.sendall(struct.pack('>ii', len(payload), 1) + payload)

    def pump(self, seconds):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            self.sock.settimeout(max(0.05, deadline - time.monotonic()))
            try:
                header = self._read(8)
            except socket.timeout:
                return
            except (ConnectionError, OSError):
                return
            length, kind = struct.unpack('>ii', header)
            self.sock.settimeout(10)
            body = self._read(length)
            if kind != 1:
                continue
            message = json.loads(body.decode('utf-8'))
            if message.get('type') == 'hello':
                self.device_hello = message.get('data') or {}
            elif message.get('type') == 'ping':
                self.send_json({'type': 'pong', 'data': message.get('data') or {}})
            elif message.get('type') == 'bye':
                self.bye = (message.get('data') or {}).get('reason')

    def _read(self, size):
        chunks = []
        while size > 0:
            chunk = self.sock.recv(size)
            if not chunk:
                raise ConnectionError('closed by the device')
            chunks.append(chunk)
            size -= len(chunk)
        return b''.join(chunks)

    def close(self):
        for s in (self.sock, self.server):
            try:
                if s:
                    s.close()
            except OSError:
                pass
        adb(self.serial, 'reverse', '--remove', f'tcp:{self.port}', check=False)


CLIENT_CASES = [
    # name, hellos the fake IDE answers with, expected connected, expected identity fragments
    ('client mode JetBrains 1.0.0 (pending, then accepted)', [ide_hello(pending=True, **JETBRAINS), ide_hello(**JETBRAINS)], True,
     ['kind=JETBRAINS', 'display=WebStorm 2026.2 |', 'version=1.0.0']),
    ('client mode JetBrains 0.9.0 is rejected', [ide_hello(**{**JETBRAINS, 'clientVersion': '0.9.0'})], False,
     ['kind=JETBRAINS', 'version=0.9.0']),
    ('client mode VSCode 1.0.12 without client is rejected', [ide_hello(extensionVersion='1.0.12')], False,
     ['kind=VSCODE', 'display=VSCode |', 'version=1.0.12']),
    ('client mode VSCode 1.3.0 without client is accepted', [ide_hello(extensionVersion='1.3.0')], True,
     ['kind=VSCODE', 'display=VSCode |', 'version=1.3.0']),
]


def check_client(serial, out_dir, report):
    before = next((x for x in run_probe(serial, 'state') if x.startswith('state notify=')), '')
    normally = re.search(r'clientNormally=(\w+)', before)
    try:
        run_client_cases(serial, out_dir, report)
    finally:
        if normally:
            # Restore the "closed by the person" flag read by "restore connection on launch". zh-CN: 恢复 "启动时恢复连接" 读取的标记.
            after = run_probe(serial, 'client-normally', normally.group(1))
            report.item('client mode flag left as found', any(f'clientNormally={normally.group(1)}' in x for x in after),
                        f'clientNormally={normally.group(1)}')


def run_client_cases(serial, out_dir, report):
    for index, (name, hellos, accepted, fragments) in enumerate(CLIENT_CASES, 1):
        ide = FakeIde(serial)
        try:
            adb(serial, 'logcat', '-c', check=False)
            hold = 7 if accepted else 5
            script = (PROBE.replace('%UI%', '"ui";').replace('%MODE%', 'client').replace('%ARG%', f'127.0.0.1:{ide.port}')
                      .replace('%HOLD%', str(hold)).replace('%MARKER%', MARKER))
            adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {PROBE_PATH}"', stdin=script.encode(), check=False)
            shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{PROBE_PATH}')
            ide.accept()
            ide.pump(2)
            device_ok = bool(ide.device_hello and ide.device_hello.get('protocol_version') == 2)
            for i, hello in enumerate(hellos):
                ide.send_json({'id': 1, 'type': 'hello', 'data': hello})
                if hello.get('pending'):
                    time.sleep(0.7)
                    screenshot(serial, out_dir, f'client-{index}-pending-toast')
                    ide.pump(2.5)
            time.sleep(1.5 if accepted else 1.2)
            if not accepted:
                screenshot(serial, out_dir, f'client-{index}-rejected-dialog')

            def answer():
                lines = marker_lines(serial)
                return lines if any(x.startswith('client connected=') for x in lines) and (
                    not accepted or any(x == 'manager shown' for x in lines)) else None
            lines = None
            deadline = time.monotonic() + 20
            while lines is None and time.monotonic() < deadline:
                ide.pump(0.5)
                lines = answer()
            lines = lines or []
            if accepted:
                ide.pump(2.5)
                screenshot(serial, out_dir, f'client-{index}-manager')
            state = next((x for x in lines if x.startswith('client connected=')), 'no answer')
            identity = identity_of(lines, 'client') or 'missing'
            ok = (device_ok and f'connected={str(accepted).lower()}' in state
                  and all(f in identity for f in fragments))
            report.item(name, ok, f'{state}; {identity}')
            ide.pump(hold + 1)
            if accepted:
                report.item(f'{name}: switched off with bye(user)', ide.bye == 'user', f'bye={ide.bye}')
        finally:
            ide.close()
            time.sleep(1)


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--out', type=pathlib.Path)
    parser.add_argument('--cases', default='server,client')
    args = parser.parse_args()
    if args.out:
        args.out.mkdir(parents=True, exist_ok=True)
    info = describe_host(args.serial)
    print(f"host api={info['api']} model={info['model']} versionCode={info['versionCode']} "
          f"debuggable={info['debuggable']} updated={info['lastUpdateTime']}", flush=True)
    if not info['debuggable']:
        raise SystemExit('the host must be debuggable (run-as)')
    report = Report()
    bring_host_to_front(args.serial)
    try:
        cases = args.cases.split(',')
        if 'server' in cases:
            check_server(args.serial, args.out, report)
        if 'client' in cases:
            check_client(args.serial, args.out, report)
    finally:
        shell(args.serial, f'run-as {PKG} rm -f {PROBE_PATH}')
    print(f"RESULT {'PASS' if report.failures == 0 else 'FAIL'} failures={report.failures}", flush=True)
    sys.exit(1 if report.failures else 0)


if __name__ == '__main__':
    main()
