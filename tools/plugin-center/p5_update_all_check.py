"""Device check for plugin-center P5 ("Update all", the batch core of the plugin install wizard) on a temporary AVD.

Usage: py -3.12 -I -u tools/plugin-center/p5_update_all_check.py -s SERIAL --work DIR [--port 8766] COMMAND [options]

Needs the serve command below (or pc_device_check.py serve) running for the same NAME=APK pairs (--files), and
pc_device_check.py point NAME --apk APK [--route ok|slow] for the packages a scenario fetches (the cached index release of
the package of APK at /ROUTE/NAME).

  serve NAME=APK [NAME=APK ...] [--slow-pause 0.6]
                                    pc_device_check.py serve with a longer pause between the 16 KiB chunks of /slow/
  wizard --name A --name B          P5.1: the plugin install wizard installs two plugins through the batch core: first run
                                    (both downloaded, the system installer is left with the back key for both, the packages
                                    stay in the store), second run (cache hits: 0 GET requests, both installed at the
                                    versionCode of their APK)
  install-old OLD.apk [OLD.apk ...] [--off PACKAGE ...]
                                    installs the old versions (uninstalled first) and switches the plugins of --off off in
                                    Plugin Center, the others on
  update --name A --name B --name C [--off PACKAGE]
                                    P5.4: the banner and the menu item show the same count; the checklist opens with every
                                    plugin ticked, the one that is off marked, with the note that it stays off; "Update (N)"
                                    updates all of them (system installer pressed here): every plugin at its new versionCode,
                                    the one that was off still off, one GET per package; afterwards nothing can be updated:
                                    no banner, the menu item "Update all (0)" is disabled
  cancel --name A --name B --name C --slow A --slow C
                                    P5.4: A and C (the first and the last in title order) on /slow/, B on /ok/: once the
                                    installer of A shows, it is left with the back key and a script in the host presses
                                    "Stop updating" as soon as the progress dialog has its focus back (within the grace
                                    time): A and B rest as "Downloaded" in their rows with their packages in the store, C as
                                    "Paused" with a part, nothing is installed
  cleanup                           removes the device directory and the adb reverse rule

Dialogs and the system installer are read with uiautomator and pressed with input tap or the back key: only on a temporary
AVD (-s emulator-*). Each scenario prints PASS / FAIL with its key numbers and leaves screenshots in WORK.

Steps for a walkthrough on a phone with the real official index (no taps, no uninstallation of plugins the phone had: the
person holding the phone taps "Update all", the checklist and the installer):

  phone-host backup | install --apk HOST.apk | restore
                                    p1_device_check.py backup / install-host / restore-host (the host the phone had is
                                    pulled into WORK and installed back afterwards, md5 compared)
  phone-prepare OLD.apk [OLD.apk ...] [--off PACKAGE ...]
                                    installs old versions of plugins the phone does not have (refuses a plugin that is
                                    installed), opens Plugin Center and switches the plugins of --off off, the others on
  phone-read [--label L] [--expect N]
                                    reads the banner, the menu item and an open checklist from the views of the host (no
                                    uiautomator), with a screenshot; --expect N: the banner and the menu item show N, the
                                    banner is hidden and the item disabled at 0
  phone-result                      versionCodes and switches of the plugins phone-prepare installed
  phone-cleanup                     uninstalls exactly the plugins phone-prepare installed and removes the device directory

zh-CN: plugin-center P5 ("全部更新", 插件安装向导的批量核心) 设备检查. 对话框与系统安装器经 uiautomator 读取, 用 input tap 或返回键点按: 仅用于会话自建的
临时 AVD. phone-* 为真机走查步骤: 不点按, 不卸载设备原有的插件, "全部更新", 清单与安装器由手持设备的人点按.
"""
import argparse
import importlib.util
import json
import pathlib
import re
import sys
import time
import xml.etree.ElementTree as ET

HERE = pathlib.Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location('p3', HERE / 'p3_rows_check.py')
p3 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p3)
pc = p3.pc
p1 = pc.p1
p1.DEVICE_DIR = '/sdcard/Download/aj6-pc-p5'
p3.PROBE_OUT = p1.DEVICE_DIR + '/rows.json'
HOST = pc.HOST
UI_DUMP = '/data/local/tmp/aj6-pc-p5-ui.xml'
EVERY_ABI = ('arm64-v8a', 'armeabi-v7a', 'x86', 'x86_64')

WIZARD_JS = p1.OPEN_JS + """
var preselect = new java.util.HashSet();
%PACKAGES%.forEach(function (p) { preselect.add(p); });
act.runOnUiThread(new java.lang.Runnable({ run: function () {
    org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardDialog.INSTANCE.show(
        act, Packages.androidx.lifecycle.LifecycleOwnerKt.getLifecycleScope(act), false, preselect,
        new Packages.kotlin.jvm.functions.Function0({ invoke: function () { return Packages.kotlin.Unit.INSTANCE; } }));
} }));
"""

STOP_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var id = ctx.getResources().getIdentifier('md_buttonDefaultNegative', 'id', ctx.getPackageName());
function stopButton() {
    var roots = android.view.inspector.WindowInspector.getGlobalWindowViews();
    for (var i = 0; i < roots.size(); i++) {
        var b = roots.get(i).findViewById(id);
        if (b != null && b.isShown() && String(b.getText()).toLowerCase() == '%STOP%') return b;
    }
    return null;
}
var start = Date.now(), lostAt = 0, clicked = false, log = [];
while (Date.now() - start < 240000 && !clicked) {
    var button = stopButton();
    if (button != null) {
        var focused = button.hasWindowFocus();
        if (!focused && lostAt == 0) { lostAt = Date.now(); log.push('lost ' + (lostAt - start)); }
        if (focused && lostAt != 0) {
            if (Date.now() - lostAt >= 2000) {
                var target = button;
                target.post(new java.lang.Runnable({ run: function () { target.performClick(); } }));
                clicked = true;
                log.push('clicked ' + (Date.now() - start) + ' after ' + (Date.now() - lostAt));
            } else {
                log.push('back ' + (Date.now() - start));
                lostAt = 0;
            }
        }
    }
    sleep(50);
}
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify({ clicked: clicked, log: log })).getBytes('UTF-8'));
out.close();
"""

SWITCH_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var off = %OFF%;
%PACKAGES%.forEach(function (p) {
    org.autojs.autojs.core.plugin.center.PluginEnableStore.INSTANCE.setEnabled(ctx, p, off.indexOf(p) < 0);
});
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String('done').getBytes('UTF-8'));
out.close();
"""

ENABLED_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var result = {};
%PACKAGES%.forEach(function (p) {
    result[p] = org.autojs.autojs.core.plugin.center.PluginEnableStore.INSTANCE.isEnabled(ctx, p, true);
});
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify(result)).getBytes('UTF-8'));
out.close();
"""


# ---- uiautomator (temporary AVD only) ----

def ui_nodes(serial):
    p1.adb(serial, 'shell', 'uiautomator', 'dump', UI_DUMP)
    raw = p1.adb(serial, 'shell', 'cat', UI_DUMP).stdout.decode('utf-8', 'replace')
    p1.adb(serial, 'shell', 'rm', '-f', UI_DUMP)
    start = raw.find('<?xml')
    if start < 0:
        return []
    try:
        root = ET.fromstring(raw[start:raw.rfind('>') + 1])
    except ET.ParseError:
        return []
    nodes = []

    # A menu row disables itself, not its title: "usable" says whether the node and all its ancestors are enabled.
    # zh-CN: 菜单行禁用的是行本身而不是其标题: "usable" 表示节点及其所有祖先是否都已启用.
    def walk(element, usable):
        for child in element.findall('node'):
            attrs = dict(child.attrib)
            attrs['usable'] = usable and attrs.get('enabled') == 'true'
            nodes.append(attrs)
            walk(child, attrs['usable'])

    walk(root, True)
    return nodes


def find_node(nodes, text=None, rid=None, desc=None):
    for n in nodes:
        if text is not None and not re.fullmatch(text, n.get('text', ''), re.I):
            continue
        if rid is not None and not n.get('resource-id', '').endswith(rid):
            continue
        if desc is not None and not re.fullmatch(desc, n.get('content-desc', '')):
            continue
        return n
    return None


def tap_node(serial, node):
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node['bounds']))
    p1.adb(serial, 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))


def wait_node(serial, timeout, **match):
    return pc.wait_for(lambda: find_node(ui_nodes(serial), **match), timeout, step=1.0)


def back(serial):
    p1.adb(serial, 'shell', 'input', 'keyevent', '4')
    time.sleep(1)


# ---- host scripts with a result file ----

def run_js_result(args, name, source, timeout=20):
    out = p1.DEVICE_DIR + '/' + name + '.out'
    p1.adb(args.serial, 'shell', 'rm', '-f', out)
    p1.run_js(args.serial, args.work, name + '.js', source.replace('%OUT%', out))
    deadline = time.time() + timeout
    while time.time() < deadline:
        result = p1.adb(args.serial, 'shell', 'cat', out)
        if result.returncode == 0 and result.stdout.strip():
            return result.stdout.decode('utf-8', 'replace')
        time.sleep(0.5)
    return None


def enabled_states(args, packages):
    out = run_js_result(args, 'p5-enabled', ENABLED_JS.replace('%PACKAGES%', json.dumps(packages)))
    return json.loads(out) if out else {}


def gets(args, mark, name=None):
    return [r for r in pc.requests_since(args.work, mark) if r['method'] == 'GET' and (name is None or r['name'] == name)]


def stored(args, sha):
    out = p1.adb(args.serial, 'shell', 'run-as', HOST, 'ls', '%s/%s' % (pc.STORE, sha)).stdout.decode('utf-8', 'replace')
    return 'package.apk' in out or '.apk' in out


def targets_of(args, route='ok'):
    targets = [p3.Target(args, n) for n in args.name]
    for t, r in zip(targets, route if isinstance(route, list) else [route] * len(targets)):
        if not pc.pointed(args, t.name, t.apk, route=r):
            sys.exit('the index cache does not point at /%s/%s: run pc_device_check.py point %s --route %s first' % (r, t.name, t.name, r))
        t.title = p3.title_of(args, t)
        t.version = p3.version_of(t.apk)[0]
    return targets


# ---- P5.1: the wizard on the batch core ----

def run_wizard(args, targets, press):
    """Opens the wizard with TARGETS preselected, taps "Install (N)" and handles each system installer: pressed or left."""
    p1.run_js(args.serial, args.work, 'p5-wizard.js', WIZARD_JS.replace('%PACKAGES%', json.dumps([t.package for t in targets])))
    button = wait_node(args.serial, 60, rid='md_buttonDefaultPositive', text=r'Install \(%d\)' % len(targets))
    if button is None:
        p1.shot(args.serial, args.work, 'wizard-no-button-%d' % int(time.time()))
        return False
    tap_node(args.serial, button)
    for i, t in enumerate(targets):
        if not pc.wait_for(lambda: pc.installer_on_top(args.serial), 120):
            print('  (no system installer for %s)' % t.package)
            return False
        time.sleep(1.5)
        p1.shot(args.serial, args.work, 'wizard-%s-installer-%d' % ('press' if press else 'leave', i + 1))
        if press:
            install_with_installer(args, t)
        else:
            back(args.serial)
        pc.wait_for(lambda: not pc.installer_on_top(args.serial), 30)
    return True


def install_with_installer(args, target):
    """Presses "Install" of the system installer, waits for the new version and closes the result screen with "Done"
    (the batch waits for that screen to close before it starts the next installation)."""
    pc.press_install(args.serial, args.work)
    reached = pc.wait_for(lambda: pc.installed_version(args.serial, target.package) == target.version, 60)
    done = wait_node(args.serial, 10, text='Done', rid='android:id/button2')
    if done:
        tap_node(args.serial, done)
    return reached


def scenario_wizard(args):
    targets = targets_of(args)
    for t in targets:
        p1.adb(args.serial, 'shell', 'pm', 'uninstall', t.package)
        p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (pc.STORE, t.sha))
    p1.start_host(args.serial)
    mark = pc.log_mark(args.work)
    first = run_wizard(args, targets, press=False)
    summary = wait_node(args.serial, 30, text='Plugin installation finished')
    p1.shot(args.serial, args.work, 'wizard-first-summary')
    if summary:
        back(args.serial)
    first_gets = {t.name: len(gets(args, mark, t.name)) for t in targets}
    kept = {t.name: stored(args, t.sha) for t in targets}
    none_installed = all(pc.installed_version(args.serial, t.package) is None for t in targets)
    p1.report(first and all(v == 1 for v in first_gets.values()) and all(kept.values()) and none_installed,
              'P5.1 wizard, first run (installers left)',
              'GETs %s, kept in the store %s, installed none %s, summary %s' % (first_gets, kept, none_installed, bool(summary)))

    p1.start_host(args.serial)
    mark = pc.log_mark(args.work)
    second = run_wizard(args, targets, press=True)
    time.sleep(3)
    p1.shot(args.serial, args.work, 'wizard-second-end')
    versions = {t.name: pc.installed_version(args.serial, t.package) for t in targets}
    second_gets = len(gets(args, mark))
    ok = second and second_gets == 0 and all(versions[t.name] == t.version for t in targets)
    return p1.report(ok, 'P5.1 wizard, second run (cache hits)', 'GETs %d, installed %s (expected %s)' % (
        second_gets, versions, {t.name: t.version for t in targets}))


# ---- P5.4: "Update all" ----

BANNER_TEXT = r'(\d+) plugins? can be updated(, .* in total)?'
MENU_TEXT = r'Update all \((\d+)\)'


def open_center(args):
    # An installer screen left over from an earlier run would count as the installer of this one (temporary AVD only).
    # zh-CN: 之前运行遗留的安装器界面会被当成本次的安装器 (仅限临时 AVD).
    for package in pc.INSTALLER_PACKAGES:
        p1.adb(args.serial, 'shell', 'am', 'force-stop', package)
    p1.start_host(args.serial)
    p1.run_js(args.serial, args.work, 'p5-open.js', p1.OPEN_JS)
    return pc.wait_for(lambda: 'PluginCenterActivity' in p1.top_activity(args.serial), 30)


def banner_count(nodes):
    node = find_node(nodes, text=BANNER_TEXT, rid='plugin_center_update_all_banner_text')
    return int(re.match(r'\d+', node['text']).group(0)) if node else 0, node


def menu_item(args):
    """Opens the overflow menu, reads "Update all (N)" (count, enabled) and closes the menu again."""
    more = wait_node(args.serial, 10, desc='More options')
    if more is None:
        return None, None
    tap_node(args.serial, more)
    node = wait_node(args.serial, 10, text=MENU_TEXT)
    time.sleep(0.5)
    p1.shot(args.serial, args.work, 'menu-%d' % int(time.time()))
    result = (int(re.search(r'\d+', node['text']).group(0)), node['usable']) if node else (None, None)
    back(args.serial)
    return result


def check_counts(args, expected, label):
    """The banner and the menu item agree on EXPECTED; the banner is hidden and the item disabled without updates."""
    nodes = pc.wait_for(lambda: (lambda n: n if banner_count(n)[0] == expected else None)(ui_nodes(args.serial)), 30, step=1.0) or ui_nodes(args.serial)
    shown, node = banner_count(nodes)
    p1.shot(args.serial, args.work, 'counts-%s' % label)
    count, enabled = menu_item(args)
    ok = shown == expected and count == expected and enabled == (expected > 0)
    return p1.report(ok, 'P5.4 %s: banner and menu item' % label, 'banner %s (%r), menu item "Update all (%s)" enabled %s, expected %d' % (
        shown, node['text'] if node else None, count, enabled, expected))


def open_checklist(args):
    button = wait_node(args.serial, 30, rid='plugin_center_update_all_banner_button')
    if button is None:
        return None
    tap_node(args.serial, button)
    return wait_node(args.serial, 15, rid='md_buttonDefaultPositive', text=r'Update \(\d+\)')


def checklist_rows(nodes):
    """(title, versions line, ticked) of the rows of the checklist. zh-CN: 清单各行的 (标题, 版本行, 是否勾选)."""
    titles = [n for n in nodes if n.get('resource-id', '').endswith('plugin_update_all_item_title')]
    versions = [n for n in nodes if n.get('resource-id', '').endswith('plugin_update_all_item_versions')]
    boxes = [n for n in nodes if n.get('resource-id', '').endswith('plugin_update_all_item_checkbox')]
    return [(t['text'], v['text'], b.get('checked') == 'true') for t, v, b in zip(titles, versions, boxes)]


def old_ready(args, targets):
    versions = {t.name: pc.installed_version(args.serial, t.package) for t in targets}
    return versions, all(v is not None and v < t.version for t, v in zip(targets, versions.values()))


def scenario_update(args):
    targets = targets_of(args)
    off = [t for t in targets if t.package in (args.off or [])]
    before, ready = old_ready(args, targets)
    states_before = enabled_states(args, [t.package for t in targets])
    if not ready or len(off) != len(args.off or []) or any(states_before.get(t.package) is (t in off) for t in targets):
        return p1.report(False, 'P5.4 update', 'run install-old first: installed %s, enabled %s, --off %s' % (before, states_before, args.off))
    for t in targets:
        p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (pc.STORE, t.sha))
    open_center(args)
    results = [check_counts(args, len(targets), 'before')]
    mark = pc.log_mark(args.work)
    positive = open_checklist(args)
    nodes = ui_nodes(args.serial)
    rows = checklist_rows(nodes)
    note = find_node(nodes, rid='plugin_update_all_note')
    p1.shot(args.serial, args.work, 'update-checklist')
    off_titles = {t.title for t in off}
    marked = all(v.endswith('Off') == (title in off_titles) for title, v, _ in rows)
    results.append(p1.report(
        positive is not None and len(rows) == len(targets) and all(ticked for _, _, ticked in rows) and marked and (note is not None) == bool(off),
        'P5.4 update: checklist', 'button %r, rows %s, note shown %s' % (positive and positive['text'], rows, note is not None)))
    if positive is None:
        return False
    tap_node(args.serial, positive)
    pending = list(targets)
    for i in range(len(targets)):
        if not pc.wait_for(lambda: pc.installer_on_top(args.serial), 120):
            break
        time.sleep(1.5)
        p1.shot(args.serial, args.work, 'update-installer-%d' % (i + 1))
        pc.press_install(args.serial, args.work)
        reached = pc.wait_for(lambda: [t for t in pending if pc.installed_version(args.serial, t.package) == t.version], 60)
        for t in reached or []:
            pending.remove(t)
        done = wait_node(args.serial, 10, text='Done', rid='android:id/button2')
        if done:
            tap_node(args.serial, done)
        pc.wait_for(lambda: not pc.installer_on_top(args.serial), 30)
    snack = wait_node(args.serial, 10, text=r'All selected plugins are updated \(%d\)' % len(targets))
    p1.shot(args.serial, args.work, 'update-end')
    after = {t.name: pc.installed_version(args.serial, t.package) for t in targets}
    states = enabled_states(args, [t.package for t in targets])
    requests = {t.name: len(gets(args, mark, t.name)) for t in targets}
    still_off = all(states.get(t.package) is (t not in off) for t in targets)
    results.append(p1.report(
        not pending and still_off and all(n == 1 for n in requests.values()),
        'P5.4 update: all updated, the one that was off still off',
        'versions %s -> %s, enabled %s, GETs %s, snackbar %s' % (before, after, states, requests, snack is not None)))
    open_center(args)
    results.append(check_counts(args, 0, 'after'))
    return all(results)


def scenario_cancel(args):
    targets = targets_of(args, route=['slow' if n in args.slow else 'ok' for n in args.name])
    slow = targets[-1]
    before, ready = old_ready(args, targets)
    if not ready or [t.name for t in targets if t.name in args.slow] != [targets[0].name, slow.name]:
        return p1.report(False, 'P5.4 cancel', 'run install-old first; --slow names the first and the last in title order: installed %s' % before)
    for t in targets:
        p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (pc.STORE, t.sha))
    open_center(args)
    mark = pc.log_mark(args.work)
    positive = open_checklist(args)
    if positive is None:
        return p1.report(False, 'P5.4 cancel', 'the checklist did not open')
    tap_node(args.serial, positive)
    first = targets[0]
    # A dump of the progress dialog fails while it moves, and after the return from the installer only the grace time
    # (3 s) is left: a script in the host presses "Stop updating" as soon as the dialog has its focus back after losing
    # it for 2 s or more. The first package downloads slowly, so the script is in place before its installer comes.
    # zh-CN: 进度对话框在变化时 dump 会失败, 而从安装器返回后只剩宽限时间 (3 s): 由宿主内的脚本在对话框失去焦点 2 s 以上又重新获得焦点时立即点按
    # "停止更新". 第一个安装包下载较慢, 使脚本在其安装器出现之前就绪.
    time.sleep(2)
    out = p1.DEVICE_DIR + '/p5-stop.out'
    p1.adb(args.serial, 'shell', 'rm', '-f', out)
    p1.run_js(args.serial, args.work, 'p5-stop.js', STOP_JS.replace('%OUT%', out).replace('%STOP%', 'stop updating'))
    installer = pc.wait_for(lambda: pc.installer_on_top(args.serial), 240) and wait_node(args.serial, 20, rid='android:id/button1')
    p1.shot(args.serial, args.work, 'cancel-installer')
    time.sleep(2)
    back(args.serial)
    stop = pc.wait_for(lambda: (lambda r: r.stdout.decode('utf-8', 'replace') if r.returncode == 0 and r.stdout.strip() else None)(
        p1.adb(args.serial, 'shell', 'cat', out)), 20)
    stop = json.loads(stop) if stop else {}
    summary = wait_node(args.serial, 20, text='Plugin update finished')
    p1.shot(args.serial, args.work, 'cancel-summary')
    if summary:
        back(args.serial)
    time.sleep(2)
    rows, _ = p3.probe(args)
    shown = {t.name: p3.brief(rows.get(t.title) or {}) for t in targets}
    downloaded = [t for t in targets if (rows.get(t.title) or {}).get('badge') == 'Downloaded']
    paused = (rows.get(slow.title) or {}).get('status') or ''
    after = {t.name: pc.installed_version(args.serial, t.package) for t in targets}
    kept = {t.name: stored(args, t.sha) for t in targets if t is not slow}
    sent = {t.name: sum(r['sent'] for r in gets(args, mark, t.name)) for t in targets}
    p1.shot(args.serial, args.work, 'cancel-rows')
    ok = (bool(installer) and stop.get('clicked') and downloaded == targets[:-1] and paused.startswith('Paused') and after == before
          and all(kept.values()) and 0 < sent[slow.name] < slow.size)
    return p1.report(ok, 'P5.4 cancel: stop after the first installer', 'rows %s, installed %s (before %s), kept %s, bytes sent %s, first %s, stop %s' % (
        shown, after, before, kept, sent, first.name, stop.get('log')))


def cmd_install_old(args):
    if not args.serial.startswith('emulator-'):
        sys.exit('install-old uninstalls plugins and is meant for a temporary AVD (emulator-*)')
    packages = []
    for apk in args.apks:
        package = pc.package_of(apk)
        p1.adb(args.serial, 'shell', 'pm', 'uninstall', package)
        result = p1.adb(args.serial, 'install', str(apk))
        print('%s %s: %s' % (package, p3.version_of(apk), result.stdout.decode('utf-8', 'replace').strip().splitlines()[-1:]))
        packages.append(package)
    # Plugin Center gives plugins installed while it was closed the switch of a fresh installation (it forgets an earlier
    # off), so the plugins are switched off only after it has seen them.
    # zh-CN: 插件中心会给关闭期间装入的插件全新安装时的开关 (忘掉此前的关闭), 因此在它看到这些插件之后才关闭.
    open_center(args)
    time.sleep(args.settle)
    done = run_js_result(args, 'p5-switch', SWITCH_JS.replace('%PACKAGES%', json.dumps(packages)).replace('%OFF%', json.dumps(args.off or [])))
    states = enabled_states(args, packages)
    return 0 if p1.report(done == 'done' and all(states.get(p) is (p not in (args.off or [])) for p in packages), 'install-old',
                          'enabled %s' % states) else 1


def cmd_serve(args):
    pc.SLOW_PAUSE = args.slow_pause
    return pc.cmd_serve(args)


def cmd_point(args):
    """pc_device_check.py point, then official entries without ABI facts get every ABI: the cache reader takes an empty
    list (or "universal") for unknown, and an unknown ABI makes a new host process fetch the index once, which replaces
    the pointed release."""
    status = pc.cmd_point(args)
    cache, _ = p1.read_cache(args.serial)
    gaps = 0
    for item in (cache or {}).get('items') or []:
        if item.get('source') == 'OFFICIAL' and (not item.get('supportedAbis') or item['supportedAbis'] == ['universal']):
            item['supportedAbis'] = list(EVERY_ABI)
            gaps += 1
    if gaps:
        p1.run_as_write(args.serial, p1.CACHE, json.dumps(cache, ensure_ascii=False).encode('utf-8'), args.work)
    print('official entries without ABI facts given every ABI: %d' % gaps)
    return status


# ---- commands ----

def cmd_scenario(args):
    if not args.serial.startswith('emulator-'):
        sys.exit('scenarios press dialogs and the system installer and are meant for a temporary AVD (emulator-*)')
    p1.adb(args.serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')
    return 0 if globals()['scenario_' + args.command](args) else 1


def cmd_cleanup(args):
    p1.adb(args.serial, 'shell', 'rm', '-rf', p1.DEVICE_DIR, UI_DUMP)
    p1.adb(args.serial, 'reverse', '--remove', 'tcp:%d' % args.port)
    print('cleanup done')
    return 0


# ---- steps for a walkthrough on a phone ----
# The host is started without a force-stop (that would clear its accessibility service) and everything is read from the
# views of the host; the person holding the phone does every tap.
# zh-CN: 真机走查的步骤: 启动宿主不用 force-stop (否则会清掉其无障碍服务), 一切经宿主的视图读取; 所有点按由手持设备的人完成.

PHONE_STATE = 'phone-state.json'

READ_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var res = ctx.getResources(), pkg = ctx.getPackageName();
function id(name) { return res.getIdentifier(name, 'id', pkg); }
function text(v) { return v == null ? null : String(v.getText()); }
var result = { page: false, banner: null, bannerShown: false, menu: null, menuEnabled: null, rows: [], total: null, note: null, positive: null };
var a = runtime.app.getCurrentActivity();
if (a != null && a.getClass().getName() == 'org.autojs.autojs.core.plugin.center.PluginCenterActivity') {
    result.page = true;
    var f = a.getClass().getDeclaredField('updateAllMenuItem');
    f.setAccessible(true);
    var item = f.get(a);
    if (item != null) { result.menu = String(item.getTitle()); result.menuEnabled = item.isEnabled() == true; }
}
var views = android.view.inspector.WindowInspector.getGlobalWindowViews();
for (var i = 0; i < views.size(); i++) {
    var root = views.get(i);
    if (!root.isShown()) continue;
    var banner = root.findViewById(id('plugin_center_update_all_banner_text'));
    if (banner != null) { result.banner = text(banner); result.bannerShown = banner.isShown() == true; }
    var rows = root.findViewById(id('plugin_update_all_rows'));
    if (rows != null) {
        for (var j = 0; j < rows.getChildCount(); j++) {
            var r = rows.getChildAt(j);
            var title = r.findViewById(id('plugin_update_all_item_title'));
            if (title == null) { result.rows.push({ group: true, shown: r.isShown() == true }); continue; }
            var box = r.findViewById(id('plugin_update_all_item_checkbox'));
            result.rows.push({ title: text(title), versions: text(r.findViewById(id('plugin_update_all_item_versions'))),
                size: text(r.findViewById(id('plugin_update_all_item_size'))), ticked: box != null && box.isChecked() == true,
                shown: r.isShown() == true });
        }
        result.total = text(root.findViewById(id('plugin_update_all_total')));
        var note = root.findViewById(id('plugin_update_all_note'));
        result.note = note != null && note.isShown() ? text(note) : null;
        var positive = root.findViewById(id('md_buttonDefaultPositive'));
        if (positive != null) result.positive = text(positive) + (positive.isEnabled() ? '' : ' (disabled)');
    }
}
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify(result)).getBytes('UTF-8'));
out.close();
"""


def phone_state(args):
    path = args.work / PHONE_STATE
    return json.loads(path.read_text(encoding='utf-8')) if path.exists() else {'installed': {}}


def save_phone_state(args, state):
    (args.work / PHONE_STATE).write_text(json.dumps(state, indent=1), encoding='utf-8')


def launch_host(serial):
    """p1_device_check.start_host without its force-stop. zh-CN: 不带 force-stop 的 start_host."""
    listing = p1.shell(serial, 'cmd package query-activities --brief -a android.intent.action.MAIN '
                               '-c android.intent.category.LAUNCHER %s' % HOST)
    activity = next(l.strip() for l in listing.splitlines() if l.strip().startswith(HOST + '/') and 'leakcanary' not in l)
    p1.adb(serial, 'shell', 'am', 'start', '-n', activity, check=True)
    time.sleep(4)


def phone_open(args):
    launch_host(args.serial)
    p1.run_js(args.serial, args.work, 'p5-open.js', p1.OPEN_JS)
    return pc.wait_for(lambda: 'PluginCenterActivity' in p1.top_activity(args.serial), 30)


CLOSE_JS = """
var a = runtime.app.getCurrentActivity();
var closed = a != null && a.getClass().getName() == 'org.autojs.autojs.core.plugin.center.PluginCenterActivity';
if (closed) a.finish();
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(closed ? 'closed' : 'none').getBytes('UTF-8'));
out.close();
"""


def phone_reopen(args):
    """Finishes Plugin Center and opens it again, so the list reads switches a script changed. zh-CN: 关闭并重新打开插件中心, 让列表读到脚本改过的开关."""
    run_js_result(args, 'p5-close', CLOSE_JS)
    time.sleep(2)
    return phone_open(args)


def first_number(text, pattern=r'\d+'):
    m = re.findall(pattern, text or '')
    return int(m[0]) if m else None


def cmd_phone_host(args):
    if args.action == 'backup':
        return p1.cmd_backup(args)
    if args.action == 'install':
        if args.apk is None:
            sys.exit('phone-host install needs --apk')
        if not (args.work / 'host-backup.json').exists():
            sys.exit('run phone-host backup first')
        return p1.cmd_install_host(args)
    return p1.cmd_restore_host(args)


def cmd_phone_prepare(args):
    state = phone_state(args)
    packages = [pc.package_of(apk) for apk in args.apks]
    for apk, package in zip(args.apks, packages):
        if package in state['installed']:
            continue
        if pc.installed_version(args.serial, package) is not None:
            sys.exit('%s is installed on the phone: this step only installs plugins the phone does not have' % package)
        result = p1.adb(args.serial, 'install', str(apk), timeout=300)
        version = pc.installed_version(args.serial, package)
        print('install %s: %s, versionCode %s' % (apk.name, (result.stdout + result.stderr).decode('utf-8', 'replace').strip().splitlines()[-1:], version))
        if version is None:
            return 1
        state['installed'][package] = version
        save_phone_state(args, state)
    # Plugin Center forgets an earlier "off" of plugins installed while it was closed: switch them only after it saw them.
    # zh-CN: 插件中心会忘掉其关闭期间装入的插件此前的 "关闭": 在它看到这些插件之后再设置开关.
    if not phone_open(args):
        return p1.report(False, 'phone-prepare', 'Plugin Center did not open') and 0 or 1
    time.sleep(args.settle)
    done = run_js_result(args, 'p5-switch', SWITCH_JS.replace('%PACKAGES%', json.dumps(packages)).replace('%OFF%', json.dumps(args.off or [])))
    states = enabled_states(args, packages)
    # The open list keeps the switches it read; it shows the new ones once opened again.
    # zh-CN: 已打开的列表保留它读到的开关; 重新打开后才显示新的开关.
    reopened = phone_reopen(args)
    return 0 if p1.report(done == 'done' and reopened and all(states.get(p) is (p not in (args.off or [])) for p in packages), 'phone-prepare',
                          'installed %s, enabled %s' % (state['installed'], states)) else 1


def cmd_phone_read(args):
    out = run_js_result(args, 'p5-read', READ_JS)
    if out is None:
        return p1.report(False, 'phone-read', 'no result from the host') and 0 or 1
    data = json.loads(out)
    p1.shot(args.serial, args.work, 'phone-%s' % (args.label or int(time.time())))
    banner = first_number(data['banner']) if data['bannerShown'] else 0
    menu = first_number(data['menu'], r'\((\d+)\)')
    print('page %s; banner %r (shown %s); menu item %r (enabled %s)' % (data['page'], data['banner'], data['bannerShown'], data['menu'], data['menuEnabled']))
    for row in data['rows']:
        print('  row %s' % ('(group, shown %s)' % row['shown'] if row.get('group') else
                            '%s | %s | %s | ticked %s%s' % (row['title'], row['versions'], row['size'], row['ticked'], '' if row['shown'] else ' (folded)')))
    if data['rows']:
        print('  total %r, note %r, positive %r' % (data['total'], data['note'], data['positive']))
    if args.expect is None:
        return 0
    ok = data['page'] and banner == args.expect and menu == args.expect and data['menuEnabled'] == (args.expect > 0)
    return 0 if p1.report(ok, 'phone-read %s' % (args.label or ''), 'banner %s, menu item %s (enabled %s), expected %d' % (
        banner, menu, data['menuEnabled'], args.expect)) else 1


def cmd_phone_result(args):
    state = phone_state(args)
    versions = {p: pc.installed_version(args.serial, p) for p in state['installed']}
    states = enabled_states(args, list(state['installed']))
    print('before %s' % state['installed'])
    print('now    %s, enabled %s' % (versions, states))
    return 0


def cmd_phone_cleanup(args):
    state = phone_state(args)
    for package in list(state['installed']):
        result = p1.adb(args.serial, 'uninstall', package)
        print('uninstall %s: %s' % (package, result.stdout.decode('utf-8', 'replace').strip()))
        if pc.installed_version(args.serial, package) is None:
            del state['installed'][package]
    save_phone_state(args, state)
    p1.adb(args.serial, 'shell', 'rm', '-rf', p1.DEVICE_DIR)
    return 0 if not state['installed'] else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8766)
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('serve')
    p.add_argument('files', nargs='+', metavar='NAME=APK')
    p.add_argument('--slow-pause', type=float, default=0.6, help='seconds between the 16 KiB chunks of /slow/')
    p = sub.add_parser('point')
    p.add_argument('point_name', metavar='NAME')
    p.add_argument('--apk', type=pathlib.Path, required=True)
    p.add_argument('--fake-signer', action='store_true')
    p.add_argument('--route', choices=['ok', 'slow'], default='ok')
    p = sub.add_parser('install-old')
    p.add_argument('apks', nargs='+', type=pathlib.Path, metavar='OLD.apk')
    p.add_argument('--off', action='append', metavar='PACKAGE')
    p.add_argument('--settle', type=float, default=10.0, help='seconds Plugin Center gets to take in the installations')
    for name in ('wizard', 'update', 'cancel'):
        p = sub.add_parser(name)
        p.add_argument('--name', action='append', required=True, help='a NAME given to serve')
        p.add_argument('--files', nargs='+', required=True, metavar='NAME=APK', help='the same NAME=APK pairs as serve')
        if name == 'update':
            p.add_argument('--off', action='append', metavar='PACKAGE')
        if name == 'cancel':
            p.add_argument('--slow', action='append', required=True, metavar='NAME',
                           help='a NAME pointed at /slow/: the first and the last in title order')
    sub.add_parser('cleanup')
    p = sub.add_parser('phone-host')
    p.add_argument('action', choices=['backup', 'install', 'restore'])
    p.add_argument('--apk', type=pathlib.Path)
    p = sub.add_parser('phone-prepare')
    p.add_argument('apks', nargs='+', type=pathlib.Path, metavar='OLD.apk')
    p.add_argument('--off', action='append', metavar='PACKAGE')
    p.add_argument('--settle', type=float, default=10.0, help='seconds Plugin Center gets to take in the installations')
    p = sub.add_parser('phone-read')
    p.add_argument('--label')
    p.add_argument('--expect', type=int)
    sub.add_parser('phone-result')
    sub.add_parser('phone-cleanup')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    if args.command in ('cleanup', 'serve', 'point', 'install-old') or args.command.startswith('phone-'):
        return globals()['cmd_' + args.command.replace('-', '_')](args)
    return cmd_scenario(args)


if __name__ == '__main__':
    sys.exit(main())
