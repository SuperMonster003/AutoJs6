"""Device check of issue #600: after the network changes, server mode keeps advertising `_autojs6._tcp` with the new
address and the "Server mode" manager shows the new listening address (docs/issues/ROADMAP.md P11).

Usage:
  py -3.12 -I -u tools/issue600/network_switch_check.py -s SERIAL [--switch svc|flap|manual|none] [--rounds 1]
                                                          [--settle 8] [--expect issue|fixed] [--lan on|off] [--peer]
                                                          [--keep-server]

Steps: bring the host to the front, start server mode through a host script (needs a debuggable host for run-as),
open the server mode manager on the host's own Activity (no taps), then per round:
  1. read the device's Wi-Fi address, the host's view (discovery registered or not, the address the host computes and,
     on a fixed host, the address it publishes), the address shown by the manager (the `<ip>:7347` texts of the
     TextViews in its window, read by the host script on the main thread: the manager refreshes its uptime every
     second, so uiautomator never gets an idle window), the address in the drawer's "Server mode" item (the IPv4
     texts of MainActivity's TextViews, read with the drawer opened on the main thread as a person sees it, without
     taps; the subtitle the item holds is printed as well) and what this computer finds by mDNS (mdns_browse.py);
  2. change the network: `svc` turns Wi-Fi off for --off seconds and on again (the phone joins the saved network it
     prefers, not always the one it left), `flap` turns Wi-Fi off and on three times within about 3 seconds (a quick
     series of changes), `manual` asks the maintainer to switch to the other saved Wi-Fi on the phone and waits until
     the address changes (up to --wait seconds), `none` does nothing;
  3. after --settle seconds count the discovery records the host unregistered and registered meanwhile (logcat tag
     DevPluginDiscovery), check that the host process is the same one, and read the same values again.
An observation during which the device's address changed (the phone also moves to the saved network it prefers on its
own a while after joining one) is taken again after --settle seconds.
--lan off turns "LAN discovery" off first (as the manager's switch does) and expects no instance at all.
--peer keeps a dev connection (adb forward, like the extension over USB) open across the rounds and checks after each
change that it still answers a `sys.info` request: the connections already made behave as before.
--expect issue: after the change mDNS must not find the new address or the manager must keep the old one (the bug);
--expect fixed: before and after, mDNS finds exactly one instance of the device, at the current address with port
7347, the manager and the drawer show the address and the host publishes it (with --lan off: no instance before or
after). Prints one line per observation; no screen text, ids or tokens.
zh-CN: issue #600 的设备检查 (docs/issues/ROADMAP.md P11): 切换网络后服务端模式以新地址继续广播 `_autojs6._tcp`, "服务端模式"
面板显示新的监听地址. 经宿主脚本启动服务端并在宿主自己的 Activity 上打开面板 (不点按), 每轮读取设备 Wi-Fi 地址, 宿主的状态,
面板显示的地址 (宿主脚本在主线程读面板窗口里的 TextView, 只保留 `<ip>:7347`), 抽屉 "服务端模式" 一项的地址 (在主线程打开抽屉后读 MainActivity 里 TextView 的 IPv4 文本, 不点按; 另输出该项持有的副标题)
与本机 mDNS 的发现结果, 换网 (svc 关开 Wi-Fi / flap 约 3 秒内关开三次 / 维护者手动切换到另一个已保存的 Wi-Fi / 不换), 等待后统计期间注销与注册的
发现记录数, 确认宿主进程未变, 再读一遍. --peer 在各轮之间保持一条开发连接
(adb forward, 同 VSCode 经 USB 连接), 每次换网后确认它仍应答 `sys.info` 请求.
观测期间设备地址发生变化时 (手机加入某个网络一段时间后也会自行换到更优先的已保存网络), 等待 --settle 秒后重测.
"""
import argparse
import pathlib
import re
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
sys.path.insert(0, str(HERE.parent / 'issue597'))

from mdns_browse import browse  # noqa: E402
from protocol_client import (PKG, RUN_INTENT, Peer, ServerSession, adb, bring_host_to_front, describe_host,  # noqa: E402
                             shell, wait_for)

MARKER = 'AJ6I600'
STATE_PATH = 'files/aj6-i600-state.js'

# Reads the host's view of discovery and addresses, optionally switches LAN discovery or opens the manager.
# The fixed host publishes the address (DevPluginService.listeningAddress); the old one has no such member.
# zh-CN: 读取宿主眼中的发现状态与地址, 可选地切换 "局域网发现" 或打开面板. 修后的宿主发布地址 (listeningAddress), 修前没有该成员.
STATE_SCRIPT = r"""
let host = org.autojs.autojs.AutoJs.getInstance();
let methods = host.getClass().getMethods();
let svc = null;
for (let i = 0; i < methods.length; i++) {
    if (String(methods[i].getName()).indexOf('getDevPluginService') === 0) svc = methods[i].invoke(host);
}
let action = '%ACTION%';
let lanKey = org.autojs.autojs.core.pref.keys.ConnectionKeys.SERVER_MODE_LAN_DISCOVERY;
if (action === 'lan-on' || action === 'lan-off') {
    let enabled = action === 'lan-on';
    let follow = null;
    try { follow = svc.getClass().getMethod('setLanDiscoveryEnabled', java.lang.Boolean.TYPE); } catch (e) {}
    if (follow) {
        follow.invoke(svc, java.lang.Boolean.valueOf(enabled));
    } else {
        lanKey.set(java.lang.Boolean.valueOf(enabled), false);
        if (svc.isServerSocketConnected()) { if (enabled) svc.registerDiscovery(); else svc.getDiscovery().unregister(); }
    }
}
// The manager refreshes its uptime every second, so uiautomator never sees an idle window; the dialog opened here is kept in
// a system property of the process (test only, removed by 'panel-close') and its TextViews are read on the main thread.
// zh-CN: 面板每秒刷新运行时长, uiautomator 等不到空闲窗口; 这里打开的对话框存进进程的系统属性 (仅测试, 'panel-close' 时移除),
// 在主线程读取其 TextView.
let props = java.lang.System.getProperties();
function onMain(work) {
    let latch = new java.util.concurrent.CountDownLatch(1);
    let result = [];
    new android.os.Handler(android.os.Looper.getMainLooper()).post(new java.lang.Runnable({ run: function () {
        try { work(result); } catch (e) { result.push('error'); } finally { latch.countDown(); }
    } }));
    latch.await(5, java.util.concurrent.TimeUnit.SECONDS);
    return result;
}
if (action === 'panel') {
    let appUtils = host.getAppUtils();
    let activity = null;
    for (let i = 0; i < 40; i++) {
        activity = appUtils.getCurrentActivity();
        if (activity && String(activity.getClass().getName()).indexOf('MainActivity') >= 0) break;
        sleep(100);
    }
    if (activity && String(activity.getClass().getName()).indexOf('MainActivity') >= 0) {
        let target = activity;
        onMain(function () {
            let tool = new org.autojs.autojs.app.tool.JsonSocketServerTool(target);
            props.put('aj6.i600.panel', org.autojs.autojs.ui.devplugin.ServerModeManagerDialog.Companion.show(target, tool));
            props.put('aj6.i600.main', target);
        });
        sleep(800);
    }
}
if (action === 'panel-close') {
    let opened = props.get('aj6.i600.panel');
    props.remove('aj6.i600.panel');
    props.remove('aj6.i600.main');
    if (opened) onMain(function () { opened.dismiss(); });
}
let panel = 'closed';
let shown = props.get('aj6.i600.panel');
if (shown) {
    let texts = onMain(function (out) {
        if (!shown.isShowing()) { out.push('hidden'); return; }
        let stack = [shown.getWindow().getDecorView()];
        while (stack.length) {
            let view = stack.pop();
            if (view instanceof android.widget.TextView) {
                let found = String(view.getText()).match(/\d{1,3}(?:\.\d{1,3}){3}:7347/g);
                if (found) for (let i = 0; i < found.length; i++) out.push(found[i]);
            }
            if (view instanceof android.view.ViewGroup) for (let j = 0; j < view.getChildCount(); j++) stack.push(view.getChildAt(j));
        }
    });
    panel = texts.length ? texts.join(',') : 'none';
}
// The drawer of MainActivity: its "Server mode" item shows the address as the subtitle (no port). It is read as a person
// sees it: the drawer is opened on the main thread (no taps, no animation), read after a moment and closed again; a
// closed drawer of an Activity covered by the script runner may hold a row not bound again yet.
// zh-CN: MainActivity 的抽屉: "服务端模式" 一项以副标题显示地址 (不带端口). 按用户看到的样子读取: 在主线程打开抽屉 (不点按, 无动画),
// 稍候读取后再关上; 被脚本运行页盖住的 Activity 中, 关着的抽屉里的行可能尚未重新绑定.
let drawer = 'n/a';
let main = props.get('aj6.i600.main');
function drawerLayout(out) {
    let stack = [main.getWindow().getDecorView()];
    while (stack.length) {
        let view = stack.pop();
        if (view instanceof androidx.drawerlayout.widget.DrawerLayout) return view;
        if (view instanceof android.view.ViewGroup) for (let j = 0; j < view.getChildCount(); j++) stack.push(view.getChildAt(j));
    }
    return null;
}
if (main) {
    onMain(function () {
        let layout = drawerLayout();
        if (layout) layout.openDrawer(android.view.Gravity.START, false);
    });
    sleep(600);
    let texts = onMain(function (out) {
        let stack = [main.getWindow().getDecorView()];
        while (stack.length) {
            let view = stack.pop();
            if (view instanceof android.widget.TextView) {
                let found = String(view.getText()).match(/\d{1,3}(?:\.\d{1,3}){3}(?![\d.:])/g);
                if (found) for (let i = 0; i < found.length; i++) out.push(found[i]);
            }
            if (view instanceof android.view.ViewGroup) for (let j = 0; j < view.getChildCount(); j++) stack.push(view.getChildAt(j));
        }
    });
    drawer = texts.length ? texts.join(',') : 'none';
    onMain(function () {
        let layout = drawerLayout();
        if (layout) layout.closeDrawer(android.view.Gravity.START, false);
    });
}
// The subtitle the drawer item holds, to tell a wrong value from a row not bound again (field of DrawerFragment).
// zh-CN: 抽屉项持有的副标题, 用于区分值错误与行未重新绑定 (DrawerFragment 的字段).
let model = 'n/a';
if (main) {
    let values = onMain(function (out) {
        let fragments = main.getSupportFragmentManager().getFragments();
        for (let i = 0; i < fragments.size(); i++) {
            let fragment = fragments.get(i);
            if (String(fragment.getClass().getSimpleName()) !== 'DrawerFragment') continue;
            let field = fragment.getClass().getDeclaredField('mServerModeItem');
            field.setAccessible(true);
            let subtitle = field.get(fragment).getSubtitle();
            let found = subtitle == null ? null : String(subtitle).match(/\d{1,3}(?:\.\d{1,3}){3}/g);
            out.push(found ? found.join(',') : 'none');
        }
    });
    model = values.length ? values.join(',') : 'none';
}
let published = 'n/a';
try { published = String(svc.getClass().getMethod('getListeningAddress').invoke(svc).getValue()); } catch (e) {}
let discovery = svc.getDiscovery();
console.log('%MARKER% state listening=' + svc.isServerSocketConnected() + ' lan=' + lanKey.get()
    + ' registered=' + discovery.isRegistered() + ' confirmed=' + (discovery.getRegisteredName() != null)
    + ' computed=' + org.autojs.autojs.util.NetworkUtils.getIpAddress() + ' published=' + published + ' panel=' + panel
    + ' drawer=' + drawer + ' model=' + model);
"""
STATE_LINE = re.compile(MARKER + r' state listening=(\w+) lan=(\w+) registered=(\w+) confirmed=(\w+) computed=(\S+) '
                                 r'published=(\S+) panel=(\S+) drawer=(\S+) model=(\S+)')


def run_state(serial, action='read'):
    script = STATE_SCRIPT.replace('%ACTION%', action).replace('%MARKER%', MARKER)
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {STATE_PATH}"', stdin=script.encode(), check=False)
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{STATE_PATH}')

    def found():
        for line in adb(serial, 'logcat', '-d', '-v', 'brief', check=False).splitlines():
            match = STATE_LINE.search(line)
            if match:
                return match
        return None
    match = wait_for(found, 20, 0.5)
    if not match:
        return None
    keys = ('listening', 'lan', 'registered', 'confirmed', 'computed', 'published', 'panel', 'drawer', 'model')
    return dict(zip(keys, match.groups()))


def wifi_address(serial):
    out = shell(serial, 'ip -4 addr show wlan0')
    match = re.search(r'inet (\d+\.\d+\.\d+\.\d+)/', out)
    return match.group(1) if match else None


def mdns(timeout=4.0):
    """The AutoJs6 instances this computer finds, by instance name (all of them, the device id is not read)."""
    return browse(timeout)


def host_pid(serial):
    return shell(serial, f'pidof {PKG}').strip() or None


def discovery_log(serial):
    """(unregistered, registered) records in the host's log since it was last cleared."""
    log = adb(serial, 'logcat', '-d', '-s', 'DevPluginDiscovery:*', check=False)
    return len(re.findall(r'\bunregistered ', log)), len(re.findall(r'\bregistered as ', log))


def observe(serial, label, settle=8.0):
    """Observes once the network holds still: the phone may move to another saved network on its own (it prefers the
    stronger one a while after joining), and an observation that spans such a change mixes two networks; it is taken
    again after [settle] seconds (up to 3 times)."""
    for attempt in range(3):
        obs = observe_once(serial, label)
        now = wifi_address(serial)
        if now == obs['ip'] and (not obs['state'] or obs['state']['published'] != '0.0.0.0' or now is None):
            return obs
        print(f"  the network changed during the observation ({obs['ip'] or 'none'} -> {now or 'none'}), observing again")
        time.sleep(settle)
    return obs


def observe_once(serial, label):
    ip = wifi_address(serial)
    bring_host_to_front(serial)
    state = run_state(serial)
    panel = [] if not state or state['panel'] in ('closed', 'none', 'hidden', 'error') else state['panel'].split(',')
    drawer = [] if not state or state['drawer'] in ('n/a', 'none', 'error') else sorted(set(state['drawer'].split(',')))
    instances = mdns()
    seen = {address: entry['port'] for entry in instances.values() for address in entry['addresses']}
    own = sum(1 for entry in instances.values() if ip and ip in entry['addresses'])
    print(f"{label}: wifi={ip or '-'} host listening={state and state['listening']} lan={state and state['lan']} "
          f"registered={state and state['registered']} confirmed={state and state['confirmed']} "
          f"computed={state and state['computed']} published={state and state['published']}; "
          f"panel={','.join(sorted(set(panel))) if panel else (state and state['panel'])}; "
          f"drawer={','.join(drawer) if drawer else (state and state['drawer'])} (item {state and state['model']}); "
          f"mdns={','.join(f'{a}:{p}' for a, p in sorted(seen.items())) or 'none'} (instances at the device's address: {own})")
    return {'ip': ip, 'state': state, 'panel': sorted({a.split(':')[0] for a in panel}), 'drawer': drawer, 'mdns': seen,
            'own': own}


def switch(serial, mode, off_seconds, wait_seconds, before_ip):
    if mode == 'svc':
        shell(serial, 'svc wifi disable')
        time.sleep(off_seconds)
        print(f"  wifi off for {off_seconds:.0f} s: wlan0 {wifi_address(serial) or 'down'}")
        shell(serial, 'svc wifi enable')
        ip = wait_for(lambda: wifi_address(serial), 60, 1)
        print(f"  wifi on again: {ip or 'no address within 60 s'}")
        return ip is not None
    if mode == 'flap':
        for _ in range(3):
            shell(serial, 'svc wifi disable')
            time.sleep(0.5)
            shell(serial, 'svc wifi enable')
            time.sleep(0.5)
        ip = wait_for(lambda: wifi_address(serial), 60, 1)
        print(f"  wifi turned off and on 3 times: {ip or 'no address within 60 s'}")
        return ip is not None
    if mode == 'manual':
        print(f"  ACTION for the maintainer: on the phone, switch Wi-Fi to the other saved network (now {before_ip}); "
              f"the check waits up to {wait_seconds:.0f} s for a new address")
        sys.stdout.flush()
        ip = wait_for(lambda: (lambda a: a if a and a != before_ip else None)(wifi_address(serial)), wait_seconds, 2)
        print(f"  new address: {ip or 'none'}")
        return ip is not None
    return True


def judge(expect, lan, before, after):
    def advertised(obs):
        return obs['ip'] is not None and obs['mdns'].get(obs['ip']) == 7347 and obs['own'] == 1

    def shown(obs):
        return obs['ip'] is not None and obs['ip'] in obs['panel']

    def drawn(obs):
        return obs['ip'] is not None and obs['drawer'] == [obs['ip']]

    def published(obs):
        return obs['state']['published'] == obs['ip']
    if lan == 'off':
        quiet = not before['mdns'] and not after['mdns'] and before['state']['registered'] == 'false' \
            and after['state']['registered'] == 'false'
        return quiet, f"no instance and not registered before and after: {quiet}"
    if expect == 'fixed':
        checks = [(name, check(obs)) for obs in (before, after) for name, check in
                  (('advertised', advertised), ('shown', shown), ('drawer', drawn), ('published', published))]
        return all(ok for _, ok in checks), (
            f"before advertised={checks[0][1]} shown={checks[1][1]} drawer={checks[2][1]} published={checks[3][1]}; "
            f"after advertised={checks[4][1]} shown={checks[5][1]} drawer={checks[6][1]} published={checks[7][1]}")
    if expect == 'issue':
        broken = not advertised(after) or not shown(after) or not drawn(after)
        return broken, (f"after the change advertised={advertised(after)} shown={shown(after)} drawer={drawn(after)} "
                        f"(the bug needs one false)")
    return True, f"after advertised={advertised(after)} shown={shown(after)} drawer={drawn(after)}"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--switch', choices=('svc', 'flap', 'manual', 'none'), default='svc')
    parser.add_argument('--rounds', type=int, default=1)
    parser.add_argument('--off', type=float, default=5.0, help='seconds Wi-Fi stays off with --switch svc')
    parser.add_argument('--wait', type=float, default=300.0, help='seconds to wait for a manual switch')
    parser.add_argument('--settle', type=float, default=8.0, help='seconds after the change before observing')
    parser.add_argument('--expect', choices=('issue', 'fixed'))
    parser.add_argument('--lan', choices=('on', 'off'), default='on')
    parser.add_argument('--peer', action='store_true', help='keep a dev connection open across the changes')
    parser.add_argument('--keep-server', action='store_true')
    args = parser.parse_args()

    info = describe_host(args.serial)
    print(f"device {info['model']} API {info['api']}: host versionCode {info['versionCode']}, "
          f"debuggable={info['debuggable']}, installed {info['lastUpdateTime']}")
    if not info['debuggable']:
        print('FAIL the host is not debuggable (run-as is needed)')
        return 2
    shell(args.serial, f'am force-stop {PKG}')
    bring_host_to_front(args.serial)
    server = ServerSession(args.serial, keep=args.keep_server)
    started, note = server.start()
    print(f"start server mode: {'PASS' if started else 'FAIL'} ({note})")
    if not started:
        return 1
    failures = 0
    lan_before = None
    peer = None
    try:
        if args.peer:
            peer = Peer(args.serial, name='issue #600 check')
            alive = peer.handshake() and bool(peer.request('sys.info', {}))
            print(f"dev connection over adb forward: {'PASS' if alive else 'FAIL'}")
            failures += not alive
        state = run_state(args.serial)
        lan_before = state and state['lan']
        if lan_before != ('true' if args.lan == 'on' else 'false'):
            state = run_state(args.serial, 'lan-' + args.lan)
            print(f"LAN discovery set {args.lan} (was {lan_before})")
        opened = None
        for attempt in range(5):
            if attempt:
                time.sleep(2)
            # The script's own RunIntentActivity must have gone, so the manager opens on MainActivity.
            # zh-CN: 须等脚本自己的 RunIntentActivity 退出, 面板才会开在 MainActivity 上.
            bring_host_to_front(args.serial)
            opened = run_state(args.serial, 'panel')
            if opened and opened['panel'] not in ('closed', 'hidden', 'error'):
                break
        print(f"server mode manager opened: {'PASS' if opened and opened['panel'] not in ('closed', 'hidden', 'error') else 'FAIL'}")
        time.sleep(2)
        for round_index in range(1, args.rounds + 1):
            before = observe(args.serial, f'round {round_index} before', args.settle)
            pid = host_pid(args.serial)
            if not switch(args.serial, args.switch, args.off, args.wait, before['ip']):
                print(f'round {round_index}: FAIL the network did not change as asked')
                failures += 1
                break
            time.sleep(args.settle)
            unregistered, registered = discovery_log(args.serial)
            kept = pid is not None and host_pid(args.serial) == pid
            print(f"  meanwhile the host unregistered {unregistered} and registered {registered} discovery records; "
                  f"same host process: {'PASS' if kept else 'FAIL'}")
            failures += not kept
            after = observe(args.serial, f'round {round_index} after ', args.settle)
            if before['state'] is None or after['state'] is None:
                print(f'round {round_index}: FAIL no answer from the host script')
                failures += 1
                continue
            ok, note = judge(args.expect, args.lan, before, after)
            failures += not ok
            print(f"round {round_index}: {'PASS' if ok else 'FAIL'} {note}")
            if peer:
                try:
                    alive = bool(peer.request('sys.info', {}))
                except OSError as e:
                    alive = False
                    print(f"  dev connection error: {type(e).__name__}")
                print(f"round {round_index}: dev connection still answers: {'PASS' if alive else 'FAIL'}")
                failures += not alive
    finally:
        if peer:
            try:
                peer.close()
            except OSError:
                pass
        if lan_before in ('true', 'false') and lan_before != ('true' if args.lan == 'on' else 'false'):
            run_state(args.serial, 'lan-' + ('on' if lan_before == 'true' else 'off'))
            print(f"LAN discovery restored to {lan_before}")
        run_state(args.serial, 'panel-close')
        stopped = server.close()
        if stopped is not None:
            print(f"stop server mode again: {'PASS' if stopped else 'FAIL'}")
            failures += not stopped
        shell(args.serial, f'run-as {PKG} rm -f {STATE_PATH}')
        shell(args.serial, 'input keyevent KEYCODE_HOME')
    print(f"issue #600 network switch: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
