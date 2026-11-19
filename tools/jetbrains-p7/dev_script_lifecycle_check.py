"""Device check of the `script.lifecycle` feature of the dev connection (JetBrains plugin roadmap P7.4, Q31 A).

Usage:
  py -3.12 -I -u tools/jetbrains-p7/dev_script_lifecycle_check.py -s SERIAL

The host must be a debuggable build containing P7.4 (run-as starts server mode). Over server mode (adb forward to 7347)
an IDE-like connection that declares `script.lifecycle` runs scripts and checks the `script` frames it gets back:
  hello      the host's hello declares `script.lifecycle`
  success    a script that ends after 3 s: one `started` and one `ended` (success), durationMs about 3000, and the
             executionId equals the engine id the script logs (ScriptExecution.getId)
  error      a script that throws: `ended` (error) with a one-line summary
  stop       `stop` of a long script: `ended` (stopped)
  rerun      `rerun` of a running script: old `ended` (stopped) before the new `started` (command rerun), then its end
  short      a script that ends at once: still a full pair, started before ended
  typescript a .ts script: the delay from the command to `started` (compilation before onStart) and its pair
  node       a .node.js script (plugin engine): the delay from the command to `started` and its pair
  legacy     a connection without the feature gets no `script` frame, and its scripts are not reported to others
  list       `script.list` lists running scripts with `own`; a connection without the feature sees them as not own
  stopAll    one `ended` (stopped) per running script
  script.run a device file run by request: the result carries executionId, events carry command script.run
  run_project a project zip: events carry command run_project and the id as sent
  reconnect  the scripts of a closed connection are taken over by the next one that requests `script.list`; a script
             that ended while nobody was connected is not reported afterwards
Each item prints PASS / FAIL with its key values. Nothing here prints tokens, device ids or screen text. Server mode is
stopped again when this run started it; the device file and the probe files are removed.
zh-CN: 开发连接 `script.lifecycle` 能力的设备检查 (JetBrains 插件路线图 P7.4, Q31 A). 宿主须为含 P7.4 的可调试构建. 经服务端模式 (adb forward
到 7347), 声明了 `script.lifecycle` 的类 IDE 连接运行脚本并核对收到的 `script` 帧: 成功 (3 s, 执行 id 与脚本打印的引擎 id 一致), 出错, 停止,
重新运行的顺序, 立即结束的短脚本, TypeScript 的开始时机, 未声明的连接收不到事件, script.list, stopAll, script.run, run_project, 断开后接管.
每项输出 PASS / FAIL 与关键数值, 不打印令牌, 设备 ID 或屏幕文字.
"""
import argparse
import hashlib
import io
import json
import pathlib
import re
import socket
import struct
import sys
import time
import zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / 'issue597'))

from protocol_client import TYPE_BYTES, TYPE_JSON, Peer, ServerSession, bring_host_to_front, describe_host  # noqa: E402

FEATURE = 'script.lifecycle'
BASE_FEATURES = ['heartbeat', 'request', 'fs', 'bye', 'fs.chunked', 'pairing']
DEVICE_FILE = '/sdcard/Download/aj6-p74-script-run.js'


class LifecyclePeer(Peer):
    """A Peer that also keeps the `script` frames, and says hello with or without the feature."""

    def __init__(self, serial, name, declares):
        super().__init__(serial, name)
        self.declares = declares
        self.events = []

    def pump(self, timeout):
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
            kind_name, data = message.get('type'), message.get('data')
            if kind_name == 'hello':
                self.hello = data or {}
            elif kind_name == 'ping':
                self.send_json({'type': 'pong', 'data': data if isinstance(data, dict) else {}})
            elif kind_name == 'log' and isinstance(data, dict):
                self.logs.append(str(data.get('log', '')))
            elif kind_name == 'response':
                self.responses[message.get('id')] = data or {}
            elif kind_name == 'script' and isinstance(data, dict):
                self.events.append({**data, '_at': time.monotonic()})

    def handshake(self):
        self.pump(3)
        if self.hello is None:
            return False
        features = BASE_FEATURES + ([FEATURE] if self.declares else [])
        self.send_json({'type': 'hello', 'data': {'extensionVersion': '1.1.0', 'protocolVersion': 2, 'features': features,
                                                  'name': self.name, 'platform': 'python', 'client': 'jetbrains',
                                                  'clientVersion': '1.0.0', 'ide': 'P7.4 device check'}})
        self.pump(1)
        return True

    def run(self, view_id, script, command='run'):
        self.command(command, id=view_id, name=view_id.rsplit('/', 1)[-1], script=script)
        return time.monotonic()

    def of(self, view_id):
        return [e for e in self.events if e.get('id') == view_id]

    def wait_events(self, view_id, count, timeout):
        deadline = time.monotonic() + timeout
        while len(self.of(view_id)) < count and time.monotonic() < deadline:
            self.pump(min(0.5, deadline - time.monotonic()))
        return self.of(view_id)

    def run_project(self, project_id, files):
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, 'w') as archive:
            for name, content in files.items():
                archive.writestr(name, content)
        payload = buffer.getvalue()
        self.send(payload, TYPE_BYTES)
        self.next_id += 1
        self.send_json({'id': self.next_id, 'type': 'bytes_command', 'md5': hashlib.md5(payload).hexdigest(),
                        'data': {'id': project_id, 'name': 'p74-project', 'command': 'run_project', 'override': True,
                                 'deletedFiles': []}})
        return time.monotonic()


class Report:
    def __init__(self):
        self.failures = 0

    def item(self, name, ok, detail=''):
        self.failures += 0 if ok else 1
        print(f"{'PASS' if ok else 'FAIL'} {name}{': ' + detail if detail else ''}", flush=True)


def kinds(events):
    """'started:run, ended:success' for a compact detail. zh-CN: 紧凑的事件摘要."""
    return ', '.join(f"{e['event']}:{e.get('reason') or e.get('command')}" for e in events)


def pair_ok(events, reason, command='run'):
    return (len(events) == 2 and events[0]['event'] == 'started' and events[1]['event'] == 'ended'
            and events[1].get('reason') == reason and events[0].get('executionId') == events[1].get('executionId')
            and isinstance(events[0].get('executionId'), int) and events[0].get('command') == command == events[1].get('command'))


def check(serial, report):
    session = ServerSession(serial)
    ok, detail = session.start()
    report.item('server mode listening', ok, detail)
    if not ok:
        return
    peers = []
    try:
        ide = LifecyclePeer(serial, 'P74-IDE', declares=True)
        peers.append(ide)
        legacy = LifecyclePeer(serial, 'P74-LEGACY', declares=False)
        peers.append(legacy)
        report.item('handshakes', ide.handshake() and legacy.handshake())
        features = (ide.hello or {}).get('features') or []
        report.item('hello declares script.lifecycle', FEATURE in features, f'features={len(features)}')

        # success: 3 s, executionId == engine id. zh-CN: 成功: 3 s, 执行 id 等于引擎 id.
        sent = ide.run('p74/success.js', 'log("P74ID " + engines.myEngine().id); sleep(3000);')
        events = ide.wait_events('p74/success.js', 2, 15)
        logged = ide.wait_log(re.compile(r'P74ID (\d+)'), 2)
        engine_id = int(re.search(r'P74ID (\d+)', logged).group(1)) if logged else None
        duration = events[1].get('durationMs') if len(events) == 2 else None
        report.item('success: one started then one ended (success)', pair_ok(events, 'success'), kinds(events))
        report.item('success: durationMs about 3 s', duration is not None and 2900 <= duration <= 4500, f'durationMs={duration}')
        report.item('success: executionId is the engine id', engine_id is not None and events and events[0]['executionId'] == engine_id,
                    f"executionId={events[0]['executionId'] if events else None} engineId={engine_id}")
        report.item('success: started soon after the command', bool(events) and events[0]['_at'] - sent < 3,
                    f"commandToStartedMs={int((events[0]['_at'] - sent) * 1000) if events else None}")
        report.item('success: name and ts present', bool(events) and 'success.js' in str(events[0].get('name'))
                    and isinstance(events[1].get('ts'), int) and events[1]['ts'] - events[0]['ts'] == duration,
                    f"name={events[0].get('name') if events else None}")

        # error. zh-CN: 出错.
        ide.run('p74/error.js', 'sleep(200); throw new Error("p74 boom");')
        events = ide.wait_events('p74/error.js', 2, 15)
        error = events[1].get('error') if len(events) == 2 else None
        report.item('error: ended (error) with a one-line summary', pair_ok(events, 'error') and error is not None
                    and 'p74 boom' in error and '\n' not in error, f'{kinds(events)} error={error!r}')

        # stop. zh-CN: 停止.
        ide.run('p74/stop.js', 'sleep(30000);')
        started = ide.wait_events('p74/stop.js', 1, 15)
        ide.command('stop', id='p74/stop.js')
        events = ide.wait_events('p74/stop.js', 2, 15)
        report.item('stop: ended (stopped)', bool(started) and pair_ok(events, 'stopped'),
                    f"{kinds(events)} durationMs={events[1].get('durationMs') if len(events) == 2 else None}")

        # rerun: old ended before new started. zh-CN: 重新运行: 旧的结束在新的开始之前.
        ide.run('p74/rerun.js', 'sleep(30000);')
        first = ide.wait_events('p74/rerun.js', 1, 15)
        ide.run('p74/rerun.js', 'sleep(1000);', command='rerun')
        events = ide.wait_events('p74/rerun.js', 4, 20)
        order = [(e['event'], e.get('command'), e.get('reason')) for e in events]
        expected = [('started', 'run', None), ('ended', 'run', 'stopped'), ('started', 'rerun', None), ('ended', 'rerun', 'success')]
        ids_ok = len(events) == 4 and events[0]['executionId'] == events[1]['executionId'] != events[2]['executionId'] == events[3]['executionId']
        report.item('rerun: old ended (stopped) before the new started, then its end', bool(first) and order == expected and ids_ok,
                    kinds(events))
        time.sleep(0.5)
        ide.pump(1)
        report.item('rerun: no late event of the old execution', len(ide.of('p74/rerun.js')) == 4, f'events={len(ide.of("p74/rerun.js"))}')

        # short: ends at once. zh-CN: 短脚本: 立即结束.
        ide.run('p74/short.js', '1 + 1;')
        events = ide.wait_events('p74/short.js', 2, 15)
        report.item('short: full pair, started before ended', pair_ok(events, 'success'),
                    f"{kinds(events)} durationMs={events[1].get('durationMs') if len(events) == 2 else None}")

        # typescript: compiled before onStart; without a TypeScript compiler the launch may give no execution at all.
        # zh-CN: TypeScript: onStart 之前先编译; 没有 TypeScript 编译器时启动可能根本没有执行.
        sent = ide.run('p74/typed.ts', 'const p74: number = 1;\nsleep(300);\n')
        ide.wait_events('p74/typed.ts', 2, 60)
        events = ide.of('p74/typed.ts')
        if len(events) == 1 and events[0]['event'] == 'ended':
            report.item('typescript: a launch without an execution is a single ended (executionId null)',
                        events[0].get('executionId') is None and events[0].get('reason') == 'error', f"error={events[0].get('error')!r}")
        else:
            delay = int((events[0]['_at'] - sent) * 1000) if events else None
            reason = events[1].get('reason') if len(events) == 2 else None
            report.item('typescript: a full pair (success, or error when it fails before it starts)',
                        len(events) == 2 and events[0]['event'] == 'started' and reason in ('success', 'error'),
                        f"{kinds(events)} commandToStartedMs={delay} startedToEndedMs={events[1].get('durationMs') if len(events) == 2 else None}"
                        f" error={events[1].get('error') if len(events) == 2 else None!r}")

        # node: a plugin engine (Node.js Runtime plugin); started once the plugin runtime runs the script.
        # zh-CN: 插件引擎 (Node.js Runtime 插件); 插件运行时开始运行脚本时才算开始.
        sent = ide.run('p74/plugin.node.js', 'console.log("p74 node"); setTimeout(() => {}, 500);\n')
        ide.wait_events('p74/plugin.node.js', 2, 60)
        events = ide.of('p74/plugin.node.js')
        if len(events) == 1 and events[0]['event'] == 'ended':
            report.item('node: a launch without an execution is a single ended (executionId null)',
                        events[0].get('executionId') is None and events[0].get('reason') == 'error', f"error={events[0].get('error')!r}")
        else:
            report.item('node: a full pair (success, or error when the plugin is unavailable)',
                        len(events) == 2 and events[0]['event'] == 'started' and events[1].get('reason') in ('success', 'error'),
                        f"{kinds(events)} commandToStartedMs={int((events[0]['_at'] - sent) * 1000) if events else None}"
                        f" startedToEndedMs={events[1].get('durationMs') if len(events) == 2 else None}"
                        f" error={events[1].get('error') if len(events) == 2 else None!r}")

        # legacy: no frames, not reported to others. zh-CN: 未声明的连接: 收不到帧, 也不报告给他人.
        legacy.run('p74/legacy.js', 'sleep(500);')
        time.sleep(2.5)
        legacy.pump(0.5)
        ide.pump(0.5)
        report.item('legacy: no script frame for a connection without the feature', not legacy.events, f'events={len(legacy.events)}')
        report.item('legacy: its scripts are not reported to the IDE', not ide.of('p74/legacy.js'), f'events={len(ide.of("p74/legacy.js"))}')

        # script.list and stopAll. zh-CN: script.list 与 stopAll.
        ide.run('p74/all-a.js', 'sleep(30000);')
        ide.run('p74/all-b.js', 'sleep(30000);')
        ide.wait_events('p74/all-a.js', 1, 15)
        ide.wait_events('p74/all-b.js', 1, 15)
        listed = (ide.request('script.list', {}) or {}).get('result', {}).get('scripts', [])
        mine = {s['id']: s for s in listed}
        report.item('list: running scripts with own and startedAt', {'p74/all-a.js', 'p74/all-b.js'} <= set(mine)
                    and all(mine[i]['own'] and isinstance(mine[i].get('startedAt'), int) for i in ('p74/all-a.js', 'p74/all-b.js')),
                    f'scripts={len(listed)}')
        others = (legacy.request('script.list', {}) or {}).get('result', {}).get('scripts', [])
        report.item('list: not own for a connection without the feature', bool(others) and not any(s['own'] for s in others),
                    f'scripts={len(others)}')
        ide.command('stopAll')
        a = ide.wait_events('p74/all-a.js', 2, 15)
        b = ide.wait_events('p74/all-b.js', 2, 15)
        report.item('stopAll: one ended (stopped) per running script', pair_ok(a, 'stopped') and pair_ok(b, 'stopped'),
                    f'a=[{kinds(a)}] b=[{kinds(b)}]')
        listed = (ide.request('script.list', {}) or {}).get('result', {}).get('scripts', [])
        report.item('list: empty once they ended', not listed, f'scripts={len(listed)}')

        # script.run. zh-CN: script.run.
        written = ide.request('fs.write', {'path': DEVICE_FILE, 'content': 'sleep(500);'})
        result = ide.request('script.run', {'path': DEVICE_FILE}) or {}
        execution_id = (result.get('result') or {}).get('executionId')
        events = ide.wait_events(DEVICE_FILE, 2, 15)
        report.item('script.run: result carries executionId, events carry command script.run',
                    bool(written and written.get('ok')) and isinstance(execution_id, int) and pair_ok(events, 'success', 'script.run')
                    and events[0]['executionId'] == execution_id, f'{kinds(events)} executionId={execution_id}')
        ide.request('fs.delete', {'path': DEVICE_FILE})

        # run_project. zh-CN: run_project.
        project_id = 'D:\\p74\\project'
        ide.run_project(project_id, {'project.json': json.dumps({'name': 'p74-project', 'main': 'main.js'}),
                                     'main.js': 'sleep(800);'})
        events = ide.wait_events(project_id, 2, 20)
        report.item('run_project: pair with command run_project and the id as sent', pair_ok(events, 'success', 'run_project'),
                    kinds(events))

        # reconnect: take over, and no replay. zh-CN: 重连: 接管, 不补发.
        gone = LifecyclePeer(serial, 'P74-GONE', declares=True)
        peers.append(gone)
        gone.handshake()
        gone.run('p74/orphan.js', 'sleep(12000);')
        gone.wait_events('p74/orphan.js', 1, 15)
        gone.run('p74/missed.js', 'sleep(1000);')
        gone.wait_events('p74/missed.js', 1, 15)
        gone.close('shutdown')
        peers.remove(gone)
        time.sleep(2)
        back = LifecyclePeer(serial, 'P74-BACK', declares=True)
        peers.append(back)
        back.handshake()
        listed = (back.request('script.list', {}) or {}).get('result', {}).get('scripts', [])
        orphan = next((s for s in listed if s['id'] == 'p74/orphan.js'), None)
        report.item('reconnect: script.list takes over the running script of the closed connection',
                    orphan is not None and orphan['own'] and not any(s['id'] == 'p74/missed.js' for s in listed),
                    f'scripts={[s["id"] for s in listed]}')
        events = back.wait_events('p74/orphan.js', 1, 15)
        report.item('reconnect: its ended goes to the new connection', len(events) == 1 and events[0]['event'] == 'ended'
                    and events[0].get('reason') == 'success', kinds(events))
        back.pump(1)
        report.item('reconnect: nothing replayed for the script that ended meanwhile', not back.of('p74/missed.js'),
                    f'events={len(back.of("p74/missed.js"))}')
    finally:
        for peer in peers:
            peer.close()
        stopped = session.close()
        if stopped is not None:
            report.item('server mode stopped again', stopped)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument('-s', '--serial', required=True)
    args = parser.parse_args()
    host = describe_host(args.serial)
    print(f"device api={host['api']} model={host['model']} host versionCode={host['versionCode']} "
          f"debuggable={host['debuggable']} lastUpdateTime={host['lastUpdateTime']}", flush=True)
    if not host['debuggable']:
        raise SystemExit('the host must be a debuggable build')
    bring_host_to_front(args.serial)
    report = Report()
    check(args.serial, report)
    print(f"{'ALL PASS' if report.failures == 0 else str(report.failures) + ' FAILED'}", flush=True)
    sys.exit(1 if report.failures else 0)


if __name__ == '__main__':
    main()
