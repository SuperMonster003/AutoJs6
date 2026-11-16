"""Device check for plugin-center P6 (prefetch of update packages, package cache setting): the "Package cache" row of the
Plugin Center settings and its clearing (P6.1, D3), the "Prefetch update packages" switch and the daily index sync it
schedules (P6.1, P6.2), the prefetch task on a metered and an unmetered network (P6.2, D9, T13), and the row of a
prefetched update, whose update needs no request (P6.3).

Usage: py -3.12 -I -u tools/plugin-center/p6_prefetch_check.py -s SERIAL --work DIR --files NAME=APK [NAME=APK ...] SCENARIO NAME [NAME]

Needs pc_device_check.py serve running for the same NAME=APK pairs.

  cache NAME       P6.1: point NAME --route ok first. The row's button downloads NAME, the installer is cancelled, so NAME
                   rests as downloaded; the entries are made older than the 5 minutes an installer may still read them;
                   Plugin Center settings show the usage in the "Package cache" row; the row is tapped and the clearing
                   confirmed: the summary shows 0 B, the store holds no entry, the Plugin Center row is installable again
  prefetch OLD NEW P6.2 / P6.3: OLD (installed here) and NEW (a higher version of the same plugin, offered by the cached index
                   as its update at /ok/NEW). "Prefetch update packages" is switched on (through the setting, so the daily
                   sync is not scheduled), Wi-Fi is turned off (the cellular network is metered) and the prefetch task is
                   enqueued as a successful index sync does: no request while metered and the task waits; Wi-Fi on: one
                   GET, NEW stored as a prefetched package; Plugin Center shows the row of the plugin as downloaded; the
                   row's update installs NEW without a request (system installer pressed here)
  prefetch-all OLD NEW
                   P6.3 through "Update all" (P7.3): the same preparation as prefetch up to NEW stored as a prefetched
                   package; then the banner and the menu item show 1, the checklist marks the row as downloaded, and
                   "Update (1)" installs NEW (system installer pressed here) with 0 GET requests and a cache hit
  switch           P6.1 / P6.2: the switch of the settings page is tapped on: the daily index sync is scheduled (and,
                   once it succeeds on the real index, the prefetch is enqueued); tapped off: both are cancelled. Run it
                   last: the sync replaces the pointed index cache
  cleanup          removes the device directory, switches the prefetch off and Wi-Fi on

Only on a temporary AVD (-s emulator-*): the scenarios press the system installer, dialogs and switches through
uiautomator. Each scenario prints PASS / FAIL with its key numbers and leaves screenshots in WORK.
zh-CN: plugin-center P6 (更新包预下载, 安装包缓存设置项) 设备检查: 插件中心设置的 "安装包缓存" 行与清理 (P6.1, D3), "预下载更新包" 开关及其安排的每天索引同步
(P6.1, P6.2), 按流量计费与不计流量网络下的预下载任务 (P6.2, D9, T13), 预下载好的更新在行上的显示与无需请求的更新 (P6.3), 以及经 "全部更新" 时同样无需请求
(prefetch-all, P7.3). 仅用于会话自建的临时 AVD.
"""
import argparse
import importlib.util
import json
import pathlib
import re
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location('p3', HERE / 'p3_rows_check.py')
p3 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p3)
pc = p3.pc
p1 = p3.p1
_spec = importlib.util.spec_from_file_location('p5', HERE / 'p5_update_all_check.py')
p5 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p5)
HOST = pc.HOST
SYNC_WORK = 'plugin_index_auto_sync'
PREFETCH_WORK = 'plugin_update_prefetch'

# Runs BODY with ctx in the host and writes the value of `result` as JSON to %OUT%. zh-CN: 在宿主中以 ctx 运行 BODY, 把 result 的值以 JSON 写入 %OUT%.
SCRIPT_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var result = {};
try {
%BODY%
} catch (e) {
    result.error = String(e);
}
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify(result)).getBytes('UTF-8'));
out.close();
"""

WORK_STATES_JS = """
var wm = androidx.work.WorkManager.getInstance(ctx);
['%SYNC%', '%PREFETCH%'].forEach(function (name) {
    var infos = wm.getWorkInfosForUniqueWork(name).get();
    var states = [];
    for (var i = 0; i < infos.size(); i++) states.push(String(infos.get(i).getState().name()));
    result[name] = states;
});
"""

SET_PREFETCH_JS = """
var keys = org.autojs.autojs.core.pref.keys.PluginCenterKeys.INSTANCE;
keys.PLUGIN_CENTER_PREFETCH_UPDATES.set(java.lang.Boolean.valueOf(%ON%), true);
keys.PLUGIN_CENTER_AUTO_CHECK_UPDATES.set(java.lang.Boolean.TRUE, true);
result.prefetch = String(keys.PLUGIN_CENTER_PREFETCH_UPDATES.get()) == 'true';
"""

ENQUEUE_JS = """
org.autojs.autojs.core.plugin.center.update.PluginUpdatePrefetchWorker.Companion.enqueue(ctx);
result.enqueued = true;
"""

OPEN_SETTINGS_JS = """
var Settings = ctx.getClassLoader().loadClass('org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity');
var open = new android.content.Intent(ctx, Settings);
open.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
ctx.startActivity(open);
result.opened = true;
"""


_runs = [0]


def script(args, name, body, timeout=20):
    # Each run writes its own file: a script started again (or late) never answers for another one.
    # zh-CN: 每次运行写自己的文件: 再次 (或延迟) 启动的脚本不会冒充另一次的结果.
    _runs[0] += 1
    out_path = '%s/p6-%d-%d.json' % (p1.DEVICE_DIR, int(time.time()), _runs[0])
    p1.run_js(args.serial, args.work, name, SCRIPT_JS.replace('%BODY%', body).replace('%OUT%', out_path))
    deadline = time.time() + timeout
    while time.time() < deadline:
        out = p1.adb(args.serial, 'shell', 'cat', out_path)
        if out.returncode == 0 and out.stdout.strip():
            try:
                result = json.loads(out.stdout.decode('utf-8'))
                p1.adb(args.serial, 'shell', 'rm', '-f', out_path)
                return result
            except ValueError:
                pass
        time.sleep(0.5)
    return {'error': 'no result'}


def work_states(args):
    return script(args, 'p6-work.js', WORK_STATES_JS.replace('%SYNC%', SYNC_WORK).replace('%PREFETCH%', PREFETCH_WORK))


def ui_nodes(serial):
    p1.adb(serial, 'shell', 'uiautomator', 'dump', '/data/local/tmp/aj6-pc-ui.xml')
    xml = p1.adb(serial, 'shell', 'cat', '/data/local/tmp/aj6-pc-ui.xml').stdout.decode('utf-8', 'replace')
    p1.adb(serial, 'shell', 'rm', '-f', '/data/local/tmp/aj6-pc-ui.xml')
    return re.findall(r'<node [^>]*>', xml)


def texts(serial):
    return [re.search(r' text="([^"]*)"', n).group(1) for n in ui_nodes(serial) if re.search(r' text="([^"]+)"', n)]


def cache_summary(serial):
    return next((t for t in texts(serial) if t.startswith('Uses ')), None)


def switch_checked(serial, title, timeout=10):
    """The checked state of the switch in the row titled TITLE of a preference list (None when not shown within TIMEOUT)."""
    deadline = time.time() + timeout
    while True:
        nodes = ui_nodes(serial)
        for i, node in enumerate(nodes):
            if re.search(r' text="%s"' % re.escape(title), node):
                for following in nodes[i + 1:i + 8]:
                    if 'Switch' in following or 'checkable="true"' in following:
                        m = re.search(r' checked="(true|false)"', following)
                        if m:
                            return m.group(1) == 'true'
        if time.time() >= deadline:
            return None
        time.sleep(1)


def store_keys(args):
    out = p1.adb(args.serial, 'shell', 'run-as', HOST, 'ls', pc.STORE).stdout.decode('utf-8', 'replace')
    return [line.strip() for line in out.splitlines() if re.fullmatch(r'[0-9a-f]{64}|url-[0-9a-f]{32}', line.strip())]


def meta_of(args, key):
    raw = p1.run_as_read(args.serial, '%s/%s/meta.json' % (pc.STORE, key))
    try:
        return json.loads(raw.decode('utf-8')) if raw else None
    except ValueError:
        return None


def age_entries(args, minutes):
    """Moves the last use of every entry MINUTES back (as if no installer read them since). zh-CN: 把每个条目的最近使用时间往前移 MINUTES 分钟."""
    aged = 0
    for key in store_keys(args):
        meta = meta_of(args, key)
        if meta is None:
            continue
        meta['lastUsedAt'] = int(time.time() * 1000) - minutes * 60_000
        p1.run_as_write(args.serial, '%s/%s/meta.json' % (pc.STORE, key), json.dumps(meta, indent=2).encode('utf-8'), args.work)
        aged += 1
    return aged


def open_settings(args):
    script(args, 'p6-settings.js', OPEN_SETTINGS_JS)
    return pc.wait_for(lambda: 'PluginCenterSettingsActivity' in p1.top_activity(args.serial), 15)


def shot(args, name):
    p1.shot(args.serial, args.work, 'p6-' + name)


# ---- scenarios ----

def scenario_cache(args):
    name = 'P6.1 package cache usage and clearing'
    target = p3.Target(args, args.names[0])
    if not pc.pointed(args, target.name, target.apk, route='ok'):
        sys.exit('the index cache does not point at /ok/%s: run pc_device_check.py point %s first' % (target.name, target.name))
    target.title = p3.title_of(args, target)
    p1.adb(args.serial, 'shell', 'pm', 'uninstall', target.package)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', pc.STORE)
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    p1.run_js(args.serial, args.work, 'p3-open.js', p3.OPEN_QUERY_JS.replace('%QUERY%', target.title))
    if p3.wait_row(args, target.title, lambda r: (r.get('button') or '').startswith('Install '), 30, 'installable row') is None:
        return p1.report(False, name, 'no installable row of %s' % target.title)
    p3.tap(args, target.title)
    installer = pc.wait_for(lambda: pc.installer_on_top(args.serial), 60)
    time.sleep(1.5)
    p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    # Settled: while the row still says "Installing" the package counts as in use and the clearing keeps it.
    # zh-CN: 等行稳定: 行上仍显示 "Installing" 时安装包算作使用中, 清理会保留它.
    downloaded = p3.wait_row(args, target.title, lambda r: 'Downloaded' in (r.get('badge') or '')
                             and not (r.get('button') or '').startswith('Installing'), 30, 'downloaded row')
    keys_before = store_keys(args)
    aged = age_entries(args, 10)
    opened = open_settings(args)
    time.sleep(1.5)
    before = cache_summary(args.serial)
    shot(args, 'cache-before')
    tapped = p3.press_text(args.serial, 'Package cache')
    dialog = pc.wait_for(lambda: any(t.startswith('Delete the packages') for t in texts(args.serial)), 10)
    shot(args, 'cache-dialog')
    cleared = bool(dialog) and p3.press_text(args.serial, 'clear')
    log = pc.wait_log(args.serial, r'cleared from the settings page: (\d+) B', 10)
    time.sleep(1.5)
    after = pc.wait_for(lambda: (lambda s: s if s and s.startswith('Uses 0') else None)(cache_summary(args.serial)), 10)
    shot(args, 'cache-after')
    keys_after = store_keys(args)
    p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    time.sleep(1.5)
    row = p3.wait_row(args, target.title, lambda r: (r.get('button') or '').startswith('Install ') and 'Downloaded' not in (r.get('badge') or ''),
                      15, 'installable row after the clearing')
    ok = (bool(installer) and downloaded is not None and len(keys_before) == 1 and aged == 1 and bool(opened) and bool(before)
          and not before.startswith('Uses 0') and tapped and cleared and bool(log) and bool(after) and not keys_after and row is not None)
    return p1.report(ok, name, (
        'installer cancelled: %s; row: %s; store entries before: %d (aged: %d); settings summary before: %r; dialog: %s; freed: %s B; '
        'summary after: %r; store entries after: %d; Plugin Center row after: %s') % (
        bool(installer), p3.brief(downloaded), len(keys_before), aged, before, bool(dialog), log.group(1) if log else None, after,
        len(keys_after), p3.brief(row)))


def point_update(args, old, new, new_code, new_name):
    """The cached index offers NEW (at /ok/NEW) as the newest release of the plugin of OLD. zh-CN: 缓存的索引把 NEW (位于 /ok/NEW) 作为该插件的最新发布."""
    cache, _ = p1.read_cache(args.serial)
    item = next(i for i in cache['items'] if i['packageName'] == new.package)
    base = max(item['releases'], key=lambda r: r.get('versionCode') or 0)
    newest = dict(base, versionName=new_name, versionCode=new_code, apkUrl='http://127.0.0.1:%d/ok/%s' % (args.port, new.name),
                  apkSizeBytes=new.size, apkSha256=new.sha, apkSignerSha256=pc.signers_of(new.apk), changelogText='%s %s' % (item.get('title'), new_name))
    newest.pop('compatibilityMatrixMatched', None)
    item['releases'] = [r for r in item['releases'] if r.get('versionCode') != new_code] + [newest]
    now = int(time.time() * 1000)
    for source in list((cache.get('fetchedAtMs') or {}).keys()):
        cache['fetchedAtMs'][source] = now
    for i in cache.get('items') or []:
        if i.get('source') == 'OFFICIAL' and i.get('supportedAbis') is None:
            i['supportedAbis'] = []
    p1.stop_host(args.serial)
    p1.run_as_write(args.serial, p1.CACHE, json.dumps(cache, ensure_ascii=False).encode('utf-8'), args.work)
    return item.get('title')


def metered(serial):
    """Whether the default network is metered (no NOT_METERED capability). zh-CN: 默认网络是否按流量计费 (没有 NOT_METERED 能力)."""
    out = p1.shell(serial, 'dumpsys connectivity')
    m = re.search(r'Active default network: (\d+)', out)
    if not m:
        return None
    caps = re.search(r'NetworkAgentInfo\{network\{%s\}[^\n]*' % m.group(1), out)
    return caps is not None and 'NOT_METERED' not in caps.group(0)


def prefetch_stage(args):
    """OLD installed, NEW offered at /ok/NEW, the prefetch task run on a metered and then an unmetered network.
    zh-CN: 安装 OLD, 索引在 /ok/NEW 提供 NEW, 预下载任务先在按流量计费再在不计流量的网络上运行."""
    old, new = p3.Target(args, args.names[0]), p3.Target(args, args.names[1])
    (old_code, _), (new_code, new_name) = p3.version_of(old.apk), p3.version_of(new.apk)
    if old.package != new.package or new_code <= old_code:
        sys.exit('NEW is not a higher version of the plugin of OLD')
    p1.adb(args.serial, 'shell', 'pm', 'uninstall', old.package)
    p1.adb(args.serial, 'install', str(old.apk), check=True)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', pc.STORE)
    new.title = point_update(args, old, new, new_code, new_name)
    new.version = new_code
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    switched = script(args, 'p6-switch.js', SET_PREFETCH_JS.replace('%ON%', 'true'))
    p1.wifi(args.serial, False)
    p1.adb(args.serial, 'shell', 'svc', 'data', 'enable')
    is_metered = pc.wait_for(lambda: metered(args.serial), 30)
    mark = pc.log_mark(args.work)
    script(args, 'p6-enqueue.js', ENQUEUE_JS)
    time.sleep(args.metered_wait)
    states_metered = work_states(args).get(PREFETCH_WORK)
    gets_metered = p3.gets_since(args, mark, new.name)
    p1.wifi(args.serial, True)
    unmetered = pc.wait_for(lambda: metered(args.serial) is False, 60)
    finished = pc.wait_log(args.serial, r'Plugin update prefetch finished: (\d+) of (\d+) ready', 180)
    gets_prefetch = p3.gets_since(args, mark, new.name)
    meta = meta_of(args, new.sha)
    ok = (switched.get('prefetch') is True and bool(is_metered) and states_metered == ['ENQUEUED'] and not gets_metered
          and bool(unmetered) and bool(finished) and finished.group(1) == '1' and len(gets_prefetch) == 1
          and gets_prefetch[0]['sent'] == new.size and meta is not None and meta.get('origin') == 'PREFETCH')
    detail = 'metered: task %s, GET %d; unmetered: prefetch GET %s, stored origin %s' % (
        states_metered, len(gets_metered), [(r['status'], r['sent']) for r in gets_prefetch], meta and meta.get('origin'))
    return ok, detail, old_code, new


def scenario_prefetch_all(args):
    name = 'P6.3 (P7.3) a prefetched update through "Update all"'
    stage_ok, stage, old_code, new = prefetch_stage(args)
    if not stage_ok:
        return p1.report(False, name, 'prefetch stage: %s' % stage)
    after_mark = pc.log_mark(args.work)
    p1.adb(args.serial, 'logcat', '-c')
    p5.open_center(args)
    counts = p5.check_counts(args, 1, 'prefetched')
    positive = p5.open_checklist(args)
    nodes = p5.ui_nodes(args.serial)
    rows = p5.checklist_rows(nodes)
    shot(args, 'prefetch-all-checklist')
    marked = len(rows) == 1 and rows[0][0] == new.title and 'Downloaded' in rows[0][1] and rows[0][2]
    if positive is not None:
        p5.tap_node(args.serial, positive)
    installer = pc.wait_for(lambda: pc.installer_on_top(args.serial), 60)
    hit = pc.wait_log(args.serial, r'hit %s \((\d+) B\) verified in (\d+) ms' % new.sha, 5)
    time.sleep(1.5)
    shot(args, 'prefetch-all-installer')
    reached = bool(installer) and p5.install_with_installer(args, new)
    pc.wait_for(lambda: not pc.installer_on_top(args.serial), 30)
    version = pc.installed_version(args.serial, new.package)
    gets_update = p3.gets_since(args, after_mark)
    p5.open_center(args)
    counts_after = p5.check_counts(args, 0, 'prefetched-after')
    ok = counts and marked and positive is not None and bool(installer) and bool(hit) and bool(reached) and version == new.version \
        and not gets_update and counts_after
    return p1.report(ok, name, (
        '%s; banner / menu 1: %s; checklist %s (button %r); hit: %s; installer: %s; installed version %s -> %s; '
        'GET for "Update all": %d; afterwards 0: %s') % (
        stage, counts, rows, positive and positive['text'], '%s B in %s ms' % hit.groups() if hit else None, bool(installer),
        old_code, version, len(gets_update), counts_after))


def scenario_prefetch(args):
    name = 'P6.2 / P6.3 prefetch of an update package'
    old, new = p3.Target(args, args.names[0]), p3.Target(args, args.names[1])
    (old_code, _), (new_code, new_name) = p3.version_of(old.apk), p3.version_of(new.apk)
    if old.package != new.package or new_code <= old_code:
        sys.exit('NEW is not a higher version of the plugin of OLD')
    p1.adb(args.serial, 'shell', 'pm', 'uninstall', old.package)
    p1.adb(args.serial, 'install', str(old.apk), check=True)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', pc.STORE)
    new.title = point_update(args, old, new, new_code, new_name)
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    switched = script(args, 'p6-switch.js', SET_PREFETCH_JS.replace('%ON%', 'true'))
    # Metered: Wi-Fi off, the cellular network of the AVD. zh-CN: 按流量计费: 关闭 Wi-Fi, 使用 AVD 的蜂窝网络.
    p1.wifi(args.serial, False)
    p1.adb(args.serial, 'shell', 'svc', 'data', 'enable')
    is_metered = pc.wait_for(lambda: metered(args.serial), 30)
    mark = pc.log_mark(args.work)
    script(args, 'p6-enqueue.js', ENQUEUE_JS)
    time.sleep(args.metered_wait)
    states_metered = work_states(args).get(PREFETCH_WORK)
    gets_metered = p3.gets_since(args, mark, new.name)
    # Unmetered: Wi-Fi on. zh-CN: 不计流量: 打开 Wi-Fi.
    p1.wifi(args.serial, True)
    unmetered = pc.wait_for(lambda: metered(args.serial) is False, 60)
    finished = pc.wait_log(args.serial, r'Plugin update prefetch finished: (\d+) of (\d+) ready', 180)
    summary = pc.wait_log(args.serial, r'Plugin update prefetch: [^\n]*', 5)
    gets_prefetch = p3.gets_since(args, mark, new.name)
    meta = meta_of(args, new.sha)
    states_after = work_states(args).get(PREFETCH_WORK)
    # P6.3: the row shows the prefetched update as downloaded; its update installs it without a request.
    # zh-CN: P6.3: 行把预下载的更新显示为已下载; 行上的更新无需请求即安装.
    after_mark = pc.log_mark(args.work)
    p1.run_js(args.serial, args.work, 'p3-open.js', p3.OPEN_QUERY_JS.replace('%QUERY%', args.query or new.title))
    row = p3.wait_row(args, new.title, lambda r: 'Downloaded' in (r.get('badge') or ''), 30, 'row with the prefetched update')
    shot(args, 'prefetch-row')
    p3.tap(args, new.title, view='btn_update')
    hit = pc.wait_log(args.serial, r'hit %s \((\d+) B\) verified in (\d+) ms' % new.sha, 60)
    installer = pc.wait_for(lambda: pc.installer_on_top(args.serial), 60)
    time.sleep(1.5)
    shot(args, 'prefetch-installer')
    if installer:
        pc.press_install(args.serial, args.work)
    version = pc.wait_for(lambda: pc.installed_version(args.serial, new.package) == new_code and new_code, 90)
    time.sleep(1.5)
    if pc.installer_on_top(args.serial):
        p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    gets_update = p3.gets_since(args, after_mark)
    ok = (switched.get('prefetch') is True and bool(is_metered) and states_metered == ['ENQUEUED'] and not gets_metered
          and bool(unmetered) and bool(finished) and finished.group(1) == '1' and len(gets_prefetch) == 1
          and gets_prefetch[0]['sent'] == new.size and meta is not None and meta.get('origin') == 'PREFETCH'
          and row is not None and bool(hit) and bool(installer) and version == new_code and not gets_update)
    return p1.report(ok, name, (
        'switch: %s; metered: %s, task %s after %.0f s, GET while metered: %d; unmetered: %s; prefetch: %s; GET: %s; '
        'stored origin: %s; task afterwards: %s; row: %s; row update hit: %s ms; installer: %s; installed version %s -> %s; '
        'GET for the update: %d') % (
        switched, bool(is_metered), states_metered, args.metered_wait, len(gets_metered), bool(unmetered),
        summary.group(0) if summary else None, [(r['status'], r['sent']) for r in gets_prefetch], meta and meta.get('origin'),
        states_after, p3.brief(row), hit.group(2) if hit else None, bool(installer), old_code, version, len(gets_update)))


def scenario_switch(args):
    name = 'P6.1 / P6.2 the prefetch switch schedules the daily index sync'
    script(args, 'p6-switch.js', SET_PREFETCH_JS.replace('%ON%', 'false'))
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    opened = open_settings(args)
    time.sleep(1.5)
    title = 'Prefetch update packages'
    before = switch_checked(args.serial, title)
    states_before = work_states(args)
    open_settings(args)
    time.sleep(1.0)
    p3.press_text(args.serial, title)
    time.sleep(1.5)
    on = switch_checked(args.serial, title)
    shot(args, 'switch-on')
    states_on = work_states(args)
    synced = pc.wait_log(args.serial, r'Plugin update prefetch enqueued', args.sync_wait)
    states_synced = work_states(args)
    open_settings(args)
    time.sleep(1.0)
    p3.press_text(args.serial, title)
    time.sleep(1.5)
    off = switch_checked(args.serial, title)
    states_off = work_states(args)
    done = ('CANCELLED', 'SUCCEEDED')
    ok = (bool(opened) and before is False and on is True and off is False
          and any(s in ('ENQUEUED', 'RUNNING') for s in states_on.get(SYNC_WORK) or [])
          and all(s in done for s in states_off.get(SYNC_WORK) or []) and all(s in done for s in states_off.get(PREFETCH_WORK) or []))
    return p1.report(ok, name, (
        'switch %s -> %s -> %s; work before: %s; after on: %s; prefetch enqueued by the sync within %d s: %s (%s); after off: %s') % (
        before, on, off, states_before, states_on, args.sync_wait, bool(synced), states_synced, states_off))


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8766)
    parser.add_argument('--files', nargs='+', default=[], metavar='NAME=APK', help='the same NAME=APK pairs as serve')
    parser.add_argument('--query', help='the search text Plugin Center opens with (default: the title of NAME)')
    parser.add_argument('--metered-wait', type=float, default=30.0, help='prefetch: seconds on the metered network')
    parser.add_argument('--sync-wait', type=int, default=90, help='switch: seconds to wait for the sync to enqueue the prefetch')
    parser.add_argument('which', choices=['cache', 'prefetch', 'prefetch-all', 'switch', 'cleanup'])
    parser.add_argument('names', nargs='*', metavar='NAME')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    if not args.serial.startswith('emulator-'):
        sys.exit('the scenarios press the installer, dialogs and switches: meant for a temporary AVD (emulator-*)')
    if args.which == 'cleanup':
        script(args, 'p6-switch.js', SET_PREFETCH_JS.replace('%ON%', 'false'))
        p1.wifi(args.serial, True)
        p1.adb(args.serial, 'shell', 'rm', '-rf', p1.DEVICE_DIR)
        print('cleanup done')
        return 0
    p1.adb(args.serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')
    return 0 if globals()['scenario_' + args.which.replace('-', '_')](args) else 1


if __name__ == '__main__':
    sys.exit(main())
