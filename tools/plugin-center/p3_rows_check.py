"""Device check for plugin-center P3 (list rows): downloads started from the button of a Plugin Center row, with the
progress, the "Downloaded" state and the failure in the row (D1, D5, D7, T9).

Usage: py -3.12 -I -u tools/plugin-center/p3_rows_check.py -s SERIAL --work DIR --files NAME=APK [NAME=APK ...] SCENARIO NAME [NAME]

Needs pc_device_check.py serve running for the same NAME=APK pairs, and point NAME --apk APK --route slow for each NAME
(the cached index release of the package of APK at /slow/NAME, 16 KiB every 200 ms).

  rotate NAME      P3.3: tap the row's button; the row shows the progress; the screen rotates; the row of the recreated
                   page shows the progress again; once downloaded the system installer comes (pressed here): installed,
                   one GET with every byte
  leave NAME       P3.3 / P3.4: tap the row's button, go to the home screen, come back: the row still shows the progress;
                   the installer comes while the page is shown and is cancelled with the back key: the row shows
                   "Downloaded" and why it did not install; the row's button installs it again without a request
  two NAME NAME    P3.3: tap the buttons of two rows: both rows show their progress at the same time, the two GETs overlap,
                   both plugins install, one after the other
  cancel NAME      P3.3: tap the button, then the ring: the GET is aborted, the row shows "Paused" with the bytes kept, the
                   part stays in the store, no installer comes
  downgrade NEW OLD
                   P3.5: NEW (installed here) and OLD (a lower version with the same signer, offered by the cached index
                   as the matched release, so the row's update is a reinstall): tap the row's update, confirm "Reinstall"
                   twice; OLD downloads while NEW stays installed; only then the system asks to uninstall (pressed here);
                   once NEW is gone the stored OLD installs without a request
  downgrade-restart NEW OLD
                   Q33 B: as downgrade, but Plugin Center is left while OLD downloads, so the plan waits with OLD downloaded
                   and kept in its meta.json; the host process ends (force-stop) and Plugin Center opens again: the row
                   shows OLD as downloaded; NEW is uninstalled from outside (pm uninstall, as from the system settings)
                   while the page is shown, and the stored OLD installs without a request
  downgrade-cancel NEW OLD
                   Q33 B: as downgrade, but the system uninstall dialog is cancelled: the plan ends (log line, no plan in
                   meta.json), NEW stays, the row shows OLD as downloaded; "Reinstall" again asks for the uninstallation
                   without a request (pressed here) and the stored OLD installs
  resume NAME      P3.3: after cancel: tap the button again: one GET asks for Range: bytes=N- and receives exactly the rest;
                   installed
  cleanup          removes the device directory
  open | rows | press TITLE [TITLE] | back | log | shot NAME
                   walkthrough steps that are also allowed on a phone: open Plugin Center (--query), print the shown rows,
                   tap the buttons of rows, go home and back to the same page (--away), print the store log, screenshot;
                   they never touch the system installer or any permission dialog

The rows are read and tapped through a script in the host (RunIntentActivity), the system installer is pressed or
cancelled with uiautomator / the back key: only on a temporary AVD (-s emulator-*). Each scenario prints PASS / FAIL with
its key numbers and leaves screenshots in WORK.
zh-CN: plugin-center P3 (列表行) 设备检查: 从插件中心列表行按钮开始的下载, 进度, "已下载" 与失败都显示在行上 (D1, D5, D7, T9). 行经宿主内的脚本读取与点按,
系统安装器用 uiautomator / 返回键点按或取消: 仅用于会话自建的临时 AVD.
"""
import argparse
import importlib.util
import json
import pathlib
import re
import subprocess
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location('pc', HERE / 'pc_device_check.py')
pc = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(pc)
p1 = pc.p1
p1.DEVICE_DIR = '/sdcard/Download/aj6-pc-p3'
HOST = pc.HOST
PROBE_OUT = p1.DEVICE_DIR + '/rows.json'

OPEN_QUERY_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var Center = ctx.getClassLoader().loadClass('org.autojs.autojs.core.plugin.center.PluginCenterActivity');
var open = new android.content.Intent(ctx, Center);
open.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
open.putExtra('extra_initial_query', '%QUERY%');
ctx.startActivity(open);
"""

# Brings the existing Plugin Center page back to the front (a new one only when it is gone).
# zh-CN: 把已有的插件中心页面带回前台 (页面已不在时才新建).
RETURN_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var Center = ctx.getClassLoader().loadClass('org.autojs.autojs.core.plugin.center.PluginCenterActivity');
var open = new android.content.Intent(ctx, Center);
open.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
ctx.startActivity(open);
"""

# Reads every shown row (title, the button's description, the progress line, the badge) and taps the buttons of the rows
# whose titles are in TAP, on the UI thread of the shown Plugin Center page; writes JSON to PROBE_OUT.
# zh-CN: 在显示中的插件中心页面的 UI 线程读取每个显示中的行 (标题, 按钮描述, 进度行, 徽标), 并点按标题在 TAP 中的行的按钮; 结果以 JSON 写入 PROBE_OUT.
PROBE_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var Center = ctx.getClassLoader().loadClass('org.autojs.autojs.core.plugin.center.PluginCenterActivity');
var tap = %TAP%;
var act = null;
for (var i = 0; i < 100 && act == null; i++) {
    var a = runtime.app.getCurrentActivity();
    if (a != null && a.getClass() == Center) act = a; else sleep(100);
}
var result = { page: act != null ? java.lang.System.identityHashCode(act) : 0, rows: [], tapped: [] };
function id(name) { return ctx.getResources().getIdentifier(name, 'id', ctx.getPackageName()); }
function text(row, name) {
    var v = row.findViewById(id(name));
    if (v == null || !v.isShown()) return null;
    return String(v.getText());
}
if (act != null) {
    var latch = new java.util.concurrent.CountDownLatch(1);
    act.runOnUiThread(new java.lang.Runnable({ run: function () {
        try {
            var list = act.findViewById(id('plugin_center_recycler_view'));
            for (var i = 0; list != null && i < list.getChildCount(); i++) {
                var row = list.getChildAt(i);
                var button = row.findViewById(id('download_button'));
                var update = row.findViewById(id('btn_update'));
                var bar = row.findViewById(id('download_status_progress'));
                var ring = row.findViewById(id('download_ring'));
                var more = row.findViewById(id('more'));
                var main = row.findViewById(id('primary_action'));
                var title = text(row, 'title');
                // P8: the two cells on the screen (left and right of More, center x of the main action) and whether the
                // ring is whole (its visible rect is its size). zh-CN: P8: 两格在屏幕上的位置与进度环是否完整.
                var cells = null, ringWhole = null;
                if (more != null && main != null && more.isShown()) {
                    var a = java.lang.reflect.Array.newInstance(java.lang.Integer.TYPE, 2);
                    var b = java.lang.reflect.Array.newInstance(java.lang.Integer.TYPE, 2);
                    more.getLocationOnScreen(a);
                    main.getLocationOnScreen(b);
                    cells = [a[0], a[0] + more.getWidth(), b[0] + Math.floor(main.getWidth() / 2)];
                }
                if (ring != null && ring.isShown()) {
                    var r = new android.graphics.Rect();
                    ringWhole = ring.getGlobalVisibleRect(r) && r.width() == ring.getWidth() && r.height() == ring.getHeight();
                }
                result.rows.push({
                    title: title,
                    button: button != null && button.isShown() ? String(button.getContentDescription()) : null,
                    enabled: button != null && button.isEnabled(),
                    // The "Update" button may be left out where it does not fit (appendix A Q92, T49); its text still names the
                    // state of the update. zh-CN: "更新" 按钮放不下时不显示 (附录 A Q92, T49); 其文字仍表示更新的状态.
                    update: update != null && row.findViewById(id('update_line')).isShown() ? String(update.getText()) : null,
                    updateShown: update != null && update.isShown(),
                    status: text(row, 'download_status_text'),
                    badge: text(row, 'updatable_badge'),
                    bar: bar != null && bar.isShown() ? (bar.isIndeterminate() ? -1 : bar.getProgress()) : null,
                    ring: ring != null && ring.isShown() ? (ring.isIndeterminate() ? -1 : ring.getProgress()) : null,
                    more: more != null && more.isShown() ? String(more.getContentDescription()) : null,
                    cells: cells,
                    ringWhole: ringWhole
                });
                var target = row.findViewById(id('%TAPID%'));
                // Where the "Update" button is left out, its version lines start the update the same way (T49).
                // zh-CN: "更新" 按钮不显示时, 版本两行以同样方式发起更新 (T49).
                if ('%TAPID%' == 'btn_update' && target != null && !target.isShown()) target = row.findViewById(id('version_lines'));
                if (title != null && tap.indexOf(title) >= 0 && target != null && target.isShown()) {
                    target.performClick();
                    result.tapped.push(title);
                }
            }
        } finally {
            latch.countDown();
        }
    } }));
    latch.await(5, java.util.concurrent.TimeUnit.SECONDS);
}
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify(result)).getBytes('UTF-8'));
out.close();
"""


def probe(args, tap=(), view='download_button'):
    """The shown rows by title, after tapping VIEW (the button by default) of the rows titled in TAP."""
    p1.adb(args.serial, 'shell', 'rm', '-f', PROBE_OUT)
    source = PROBE_JS.replace('%TAP%', json.dumps(list(tap))).replace('%OUT%', PROBE_OUT).replace('%TAPID%', view)
    p1.run_js(args.serial, args.work, 'p3-probe.js', source)
    deadline = time.time() + 20
    while time.time() < deadline:
        out = p1.adb(args.serial, 'shell', 'cat', PROBE_OUT)
        if out.returncode == 0 and out.stdout.strip():
            try:
                data = json.loads(out.stdout.decode('utf-8'))
                return {r['title']: r for r in data['rows'] if r.get('title')}, data
            except ValueError:
                pass
        time.sleep(0.5)
    return {}, {'page': 0, 'rows': [], 'tapped': []}


def tap(args, *titles, view='download_button'):
    rows, data = probe(args, titles, view)
    missing = [t for t in titles if t not in data['tapped']]
    if missing:
        sys.exit('rows not found to tap: %s (shown: %s)' % (missing, list(rows)))
    return rows


def wait_row(args, title, check, timeout, label):
    deadline = time.time() + timeout
    row = None
    while time.time() < deadline:
        row = probe(args)[0].get(title)
        if row is not None and check(row):
            return row
        time.sleep(1)
    print('  (%s not reached; last row: %s)' % (label, row))
    return None


def downloading(row):
    return bool(row) and (row.get('button') or '').startswith('Cancel the download') and ' / ' in (row.get('status') or '')


class Target:
    def __init__(self, args, name):
        self.name = name
        self.apk = pc.files_of(args)[name]
        self.sha = pc.sha256_file(self.apk)
        self.package = pc.package_of(self.apk)
        self.size = self.apk.stat().st_size
        self.title = None


def title_of(args, target):
    cache, _ = p1.read_cache(args.serial)
    for item in (cache or {}).get('items') or []:
        if item.get('packageName') == target.package:
            return item.get('title')
    sys.exit('the index cache does not list %s' % target.package)


def prepare(args, names, query):
    """Fresh host process, the plugins not installed, nothing stored for them, Plugin Center opened on QUERY."""
    targets = [Target(args, n) for n in names]
    for t in targets:
        if not pc.pointed(args, t.name, t.apk, route='slow'):
            sys.exit('the index cache does not point at /slow/%s: run pc_device_check.py point %s --route slow first' % (t.name, t.name))
        t.title = title_of(args, t)
        p1.adb(args.serial, 'shell', 'pm', 'uninstall', t.package)
        p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (pc.STORE, t.sha))
    p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
    p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'user_rotation', '0')
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    p1.run_js(args.serial, args.work, 'p3-open.js', OPEN_QUERY_JS.replace('%QUERY%', query))
    for t in targets:
        if wait_row(args, t.title, lambda r: (r.get('button') or '').startswith('Install '), 30, 'row of %s' % t.title) is None:
            sys.exit('Plugin Center does not show an installable row of %s' % t.title)
    return targets


def gets_since(args, mark, name=None):
    return [r for r in pc.requests_since(args.work, mark) if r['method'] == 'GET' and (name is None or r['name'] == name)]


def install_through_installer(args, target, press=True):
    """Waits for the system installer; presses "Install" (or the back key) and waits for the result."""
    installer = pc.wait_for(lambda: pc.installer_on_top(args.serial), 60)
    if not installer:
        return False, None
    time.sleep(1.5)
    if not press:
        p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
        return True, None
    pc.press_install(args.serial, args.work)
    version = pc.wait_for(lambda: pc.installed_version(args.serial, target.package), 90)
    time.sleep(1.5)
    if pc.installer_on_top(args.serial):
        p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    return True, version


def shot(args, name):
    p1.shot(args.serial, args.work, 'p3-' + name)


# ---- scenarios ----

def scenario_rotate(args):
    t, = prepare(args, args.names[:1], args.query or args.names[0])
    mark = pc.log_mark(args.work)
    tap(args, t.title)
    before = wait_row(args, t.title, downloading, 15, 'progress before the rotation')
    shot(args, 'rotate-before')
    p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'user_rotation', '1')
    rotated_at = time.time()
    try:
        time.sleep(2.5)
        after = wait_row(args, t.title, downloading, 15, 'progress after the rotation')
        shot(args, 'rotate-after')
        downloaded = pc.wait_log(args.serial, r'Plugin package %s downloaded: (\d+) B' % t.sha[:12], 180)
        installer, version = install_through_installer(args, t)
        done = pc.wait_log(args.serial, r'Plugin %s installed at version (\d+)' % re.escape(t.package), 30)
    finally:
        p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'user_rotation', '0')
    gets = gets_since(args, mark, t.name)
    during = bool(gets) and gets[0]['start'] < rotated_at < gets[0]['end']
    ok = (bool(before) and bool(after) and bool(downloaded) and len(gets) == 1 and gets[0]['sent'] == t.size and not gets[0]['aborted']
          and during and installer and version is not None and bool(done))
    return p1.report(ok, 'P3.3 rotation during a download started in the row', (
        'row before: %s; row of the recreated page: %s; rotated %.1f s into the GET (lasted %.1f s); GET=%d %s; installer: %s, '
        'installed version %s, coordinator: %s') % (
        brief(before), brief(after), (rotated_at - gets[0]['start']) if gets else -1, (gets[0]['end'] - gets[0]['start']) if gets else -1,
        len(gets), [(r['status'], r['sent'], r['aborted']) for r in gets], installer, version, bool(done)))


def scenario_leave(args):
    t, = prepare(args, args.names[:1], args.query or args.names[0])
    mark = pc.log_mark(args.work)
    tap(args, t.title)
    started = wait_row(args, t.title, downloading, 15, 'progress')
    page = probe(args)[1]['page']
    p1.adb(args.serial, 'shell', 'input', 'keyevent', '3')
    left_at = time.time()
    time.sleep(2.0)
    away_installer = pc.installer_on_top(args.serial)
    p1.run_js(args.serial, args.work, 'p3-return.js', RETURN_JS)
    time.sleep(1.0)
    returned = wait_row(args, t.title, downloading, 10, 'progress after coming back')
    same_page = probe(args)[1]['page'] == page
    shot(args, 'leave-returned')
    downloaded = pc.wait_log(args.serial, r'Plugin package %s downloaded: (\d+) B' % t.sha[:12], 180)
    cancelled, _ = install_through_installer(args, t, press=False)
    rested = wait_row(args, t.title, lambda r: (r.get('button') or '').startswith('Install the downloaded') and r.get('status'), 20, 'downloaded row')
    shot(args, 'leave-downloaded')
    first = gets_since(args, mark, t.name)
    mark = pc.log_mark(args.work)
    p1.adb(args.serial, 'logcat', '-c')
    tap(args, t.title)
    hit = pc.wait_log(args.serial, r'hit %s \((\d+) B\) verified in (\d+) ms' % t.sha, 60)
    installer, version = install_through_installer(args, t)
    second = gets_since(args, mark)
    during = bool(first) and first[0]['start'] < left_at < first[0]['end']
    ok = (bool(started) and during and not away_installer and bool(returned) and bool(downloaded) and cancelled and bool(rested)
          and rested.get('badge') == 'Downloaded' and len(first) == 1 and first[0]['sent'] == t.size and bool(hit) and not second
          and installer and version is not None)
    return p1.report(ok, 'P3.3 / P3.4 left and back, downloaded, installed from the row', (
        'left %.1f s into the GET; installer while away: %s; row after coming back (same page: %s): %s; installer cancelled: %s -> row: %s; '
        'first GET=%d %s; again from the row: GET=%d, hit %s ms, installed version %s') % (
        (left_at - first[0]['start']) if first else -1, away_installer, same_page, brief(returned), cancelled, brief(rested),
        len(first), [(r['status'], r['sent']) for r in first], len(second), hit.group(2) if hit else '?', version))


def scenario_two(args):
    a, b = prepare(args, args.names[:2], args.query or 'Libraries')
    mark = pc.log_mark(args.work)
    tap(args, a.title, b.title)
    both = None
    deadline = time.time() + 15
    while time.time() < deadline and both is None:
        rows = probe(args)[0]
        if downloading(rows.get(a.title)) and downloading(rows.get(b.title)):
            both = rows
        else:
            time.sleep(1)
    shot(args, 'two-both-downloading')
    installed = {}
    for _ in range(2):
        installer = pc.wait_for(lambda: pc.installer_on_top(args.serial), 120)
        if not installer:
            break
        time.sleep(1.5)
        pc.press_install(args.serial, args.work)
        pc.wait_for(lambda: any(pc.installed_version(args.serial, t.package) and t.package not in installed for t in (a, b)), 90)
        for t in (a, b):
            if t.package not in installed and pc.installed_version(args.serial, t.package):
                installed[t.package] = time.time()
        time.sleep(1.5)
        if pc.installer_on_top(args.serial):
            p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    ga, gb = gets_since(args, mark, a.name), gets_since(args, mark, b.name)
    overlap = bool(ga) and bool(gb) and ga[0]['start'] < gb[0]['end'] and gb[0]['start'] < ga[0]['end']
    ok = (both is not None and len(ga) == 1 and len(gb) == 1 and ga[0]['sent'] == a.size and gb[0]['sent'] == b.size and overlap
          and len(installed) == 2)
    return p1.report(ok, 'P3.3 two downloads at once', (
        'both rows downloading at once: %s (%s | %s); GETs %s %s, overlapping %.1f s; installed one after the other: %s') % (
        both is not None, brief((both or {}).get(a.title)), brief((both or {}).get(b.title)),
        [(r['status'], r['sent']) for r in ga], [(r['status'], r['sent']) for r in gb],
        (min(ga[0]['end'], gb[0]['end']) - max(ga[0]['start'], gb[0]['start'])) if overlap else 0.0, sorted(installed)))


def part_bytes(args, sha):
    out = p1.adb(args.serial, 'shell', 'run-as', HOST, 'stat', '-c', '%s', '%s/%s/package.apk.part' % (pc.STORE, sha))
    text = out.stdout.decode('utf-8', 'replace').strip()
    return int(text) if out.returncode == 0 and text.isdigit() else None


def scenario_cancel(args):
    t, = prepare(args, args.names[:1], args.query or args.names[0])
    mark = pc.log_mark(args.work)
    tap(args, t.title)
    running = wait_row(args, t.title, downloading, 15, 'progress')
    time.sleep(1.0)
    tap(args, t.title)
    paused = wait_row(args, t.title, lambda r: (r.get('status') or '').startswith('Paused') and (r.get('button') or '').startswith('Install '), 15, 'paused row')
    shot(args, 'cancel-paused')
    time.sleep(4.0)
    installer = pc.installer_on_top(args.serial)
    part = part_bytes(args, t.sha)
    gets = gets_since(args, mark, t.name)
    ok = (bool(running) and bool(paused) and paused.get('bar') not in (None, -1) and len(gets) == 1 and gets[0]['aborted']
          and 0 < gets[0]['sent'] < t.size and part is not None and part > 0 and not installer)
    return p1.report(ok, 'P3.3 cancel from the row', 'row while downloading: %s; after the tap: %s; GET %s; part kept: %s B; installer: %s' % (
        brief(running), brief(paused), [(r['status'], r['sent'], r['aborted']) for r in gets], part, installer))


def scenario_resume(args):
    t = Target(args, args.names[0])
    t.title = title_of(args, t)
    part = part_bytes(args, t.sha)
    if not part:
        return p1.report(False, 'P3.3 resume from the row', 'no part in the store: run cancel first')
    p1.adb(args.serial, 'logcat', '-c')
    mark = pc.log_mark(args.work)
    tap(args, t.title)
    row = wait_row(args, t.title, downloading, 15, 'progress')
    downloaded = pc.wait_log(args.serial, r'Plugin package %s downloaded: (\d+) B' % t.sha[:12], 180)
    installer, version = install_through_installer(args, t)
    gets = gets_since(args, mark, t.name)
    ranged = bool(gets) and gets[0]['range'] == 'bytes=%d-' % part and gets[0]['status'] == 206
    ok = bool(row) and bool(downloaded) and len(gets) == 1 and ranged and gets[0]['sent'] == t.size - part and installer and version is not None
    return p1.report(ok, 'P3.3 resume from the row after an interruption', (
        'part %d B; row: %s; GET %s range=%s; sent %s of the remaining %d B; installed version %s') % (
        part, brief(row), [(r['status'], r['sent']) for r in gets], gets[0]['range'] if gets else None,
        gets[0]['sent'] if gets else None, t.size - part, version))


def version_of(apk):
    out = subprocess.run([str(pc.newest(pc.sdk_dir() / 'build-tools') / 'aapt2.exe'), 'dump', 'badging', str(apk)],
                         capture_output=True, text=True).stdout
    m = re.search(r"versionCode='(\d+)' versionName='([^']*)'", out)
    return int(m.group(1)), m.group(2)


def press_text(serial, pattern):
    """Taps the node whose text matches PATTERN (temporary AVD only). zh-CN: 点按文字匹配 PATTERN 的节点 (仅临时 AVD)."""
    p1.adb(serial, 'shell', 'uiautomator', 'dump', '/data/local/tmp/aj6-pc-ui.xml')
    xml = p1.adb(serial, 'shell', 'cat', '/data/local/tmp/aj6-pc-ui.xml').stdout.decode('utf-8', 'replace')
    p1.adb(serial, 'shell', 'rm', '-f', '/data/local/tmp/aj6-pc-ui.xml')
    for node in re.finditer(r'<node [^>]*>', xml):
        text = re.search(r' text="([^"]*)"', node.group(0))
        bounds = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node.group(0))
        if text and bounds and re.fullmatch(pattern, text.group(1), re.I):
            x1, y1, x2, y2 = map(int, bounds.groups())
            p1.adb(serial, 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))
            return True
    return False


def uninstaller_on_top(serial):
    return 'Uninstall' in p1.top_activity(serial)


def point_downgrade(args, new, old, old_code, old_name):
    """The cached index offers OLD as the release the compatibility matrix matched (as after a host downgrade).
    zh-CN: 缓存的索引把 OLD 作为兼容矩阵命中的发布提供 (如同宿主降级之后)."""
    cache, _ = p1.read_cache(args.serial)
    item = next(i for i in cache['items'] if i['packageName'] == new.package)
    base = max(item['releases'], key=lambda r: r.get('versionCode') or 0)
    lower = dict(base, versionName=old_name, versionCode=old_code, apkUrl='http://127.0.0.1:%d/slow/%s' % (args.port, old.name),
                 apkSizeBytes=old.size, apkSha256=old.sha, apkSignerSha256=pc.signers_of(old.apk), compatibilityMatrixMatched=True,
                 changelogText='%s %s' % (item.get('title'), old_name))
    item['releases'] = [r for r in item['releases'] if r.get('versionCode') != old_code] + [lower]
    now = int(time.time() * 1000)
    for source in list((cache.get('fetchedAtMs') or {}).keys()):
        cache['fetchedAtMs'][source] = now
    for i in cache.get('items') or []:
        if i.get('source') == 'OFFICIAL' and i.get('supportedAbis') is None:
            i['supportedAbis'] = []
    p1.stop_host(args.serial)
    p1.run_as_write(args.serial, p1.CACHE, json.dumps(cache, ensure_ascii=False).encode('utf-8'), args.work)
    return item.get('title')


class Downgrade:
    """NEW installed, OLD offered as the matched release at /slow/OLD, Plugin Center open on the row (begin)."""

    def __init__(self, args):
        self.new, self.old = Target(args, args.names[0]), Target(args, args.names[1])
        if self.new.package != self.old.package:
            sys.exit('NEW and OLD are not the same plugin')
        (self.new_code, _), (self.old_code, self.old_name) = version_of(self.new.apk), version_of(self.old.apk)
        if self.old_code >= self.new_code:
            sys.exit('OLD is not lower than NEW')
        self.row = None

    def begin(self, args, label):
        p1.adb(args.serial, 'shell', 'pm', 'uninstall', self.new.package)
        p1.adb(args.serial, 'install', str(self.new.apk), check=True)
        for t in (self.new, self.old):
            p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (pc.STORE, t.sha))
        self.new.title = point_downgrade(args, self.new, self.old, self.old_code, self.old_name)
        p1.start_host(args.serial)
        p1.adb(args.serial, 'logcat', '-c')
        p1.run_js(args.serial, args.work, 'p3-open.js', OPEN_QUERY_JS.replace('%QUERY%', args.query or self.new.title))
        self.row = wait_row(args, self.new.title, lambda r: r.get('update') is not None, 30, 'installed row with an update')
        if self.row is None:
            return False
        shot(args, label + '-row')
        return True

    def confirm(self, args):
        """Taps the row's update and confirms "Reinstall" twice (update dialog, compatibility prompt); the confirmations."""
        tap(args, self.new.title, view='btn_update')
        confirmations = 0
        for _ in range(2):
            if pc.wait_for(lambda: press_text(args.serial, 'reinstall'), 15, step=1.5):
                confirmations += 1
                time.sleep(1.5)
        return confirmations


def plan_of(args, sha):
    """The reinstall plan in the meta.json of SHA in the store (Q33 B), None without one."""
    raw = p1.run_as_read(args.serial, '%s/%s/meta.json' % (pc.STORE, sha))
    try:
        return json.loads(raw.decode('utf-8')).get('reinstall') if raw else None
    except ValueError:
        return None


def has_package(args, sha):
    out = p1.adb(args.serial, 'shell', 'run-as', HOST, 'ls', '%s/%s' % (pc.STORE, sha)).stdout.decode('utf-8', 'replace')
    return 'package.apk' in out.split()


def scenario_downgrade(args):
    d = Downgrade(args)
    new, old, new_code, old_code = d.new, d.old, d.new_code, d.old_code
    if not d.begin(args, 'downgrade'):
        return p1.report(False, 'P3.5 downgrade reinstall', 'no update on the installed row')
    row = d.row
    mark = pc.log_mark(args.work)
    confirmations = d.confirm(args)
    downloading_row = wait_row(args, new.title, lambda r: ' / ' in (r.get('status') or ''), 10, 'progress of the downgrade')
    still_installed = pc.installed_version(args.serial, new.package)
    uninstaller = pc.wait_for(lambda: uninstaller_on_top(args.serial), 120)
    asked_at = time.time()
    time.sleep(1.5)
    shot(args, 'downgrade-uninstall')
    gets_before = gets_since(args, mark, old.name)
    after_mark = pc.log_mark(args.work)
    pressed = bool(uninstaller) and pc.press_install(args.serial, args.work)
    gone = pc.wait_for(lambda: pc.installed_version(args.serial, new.package) is None, 30)
    hit = pc.wait_log(args.serial, r'hit %s \((\d+) B\) verified in (\d+) ms' % old.sha, 60)
    installer = pc.wait_for(lambda: pc.installer_on_top(args.serial) and not uninstaller_on_top(args.serial), 60)
    time.sleep(1.5)
    shot(args, 'downgrade-installer')
    if installer:
        pc.press_install(args.serial, args.work)
    version = pc.wait_for(lambda: pc.installed_version(args.serial, old.package) == old_code and old_code, 90)
    time.sleep(1.5)
    if pc.installer_on_top(args.serial):
        p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    gets_after = gets_since(args, after_mark)
    before_ask = bool(gets_before) and gets_before[0]['end'] <= asked_at
    ok = (confirmations == 2 and still_installed == new_code and len(gets_before) == 1 and gets_before[0]['sent'] == old.size and before_ask
          and pressed and bool(gone) and bool(hit) and bool(installer) and version == old_code and not gets_after)
    return p1.report(ok, 'P3.5 downgrade reinstall', (
        'row update: %r; confirmations: %d; row while downloading: %s, installed meanwhile: %s; GET before the uninstallation: %s, '
        'finished %.1f s before it was asked; uninstalled: %s; stored package hit: %s ms; installer: %s; installed version %s -> %s; '
        'GET after the uninstallation: %d') % (
        row.get('update'), confirmations, brief(downloading_row), still_installed, [(r['status'], r['sent']) for r in gets_before],
        (asked_at - gets_before[0]['end']) if gets_before else -1, bool(gone), hit.group(2) if hit else None, bool(installer),
        new_code, version, len(gets_after)))


def install_stored(args, d, after_mark):
    """After NEW left: the stored OLD is hit and installed through the system installer (pressed here)."""
    hit = pc.wait_log(args.serial, r'hit %s \((\d+) B\) verified in (\d+) ms' % d.old.sha, 60)
    installer = pc.wait_for(lambda: pc.installer_on_top(args.serial) and not uninstaller_on_top(args.serial), 60)
    time.sleep(1.5)
    if installer:
        pc.press_install(args.serial, args.work)
    version = pc.wait_for(lambda: pc.installed_version(args.serial, d.old.package) == d.old_code and d.old_code, 90)
    time.sleep(1.5)
    if pc.installer_on_top(args.serial):
        p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    return hit, bool(installer), version, gets_since(args, after_mark)


def scenario_downgrade_restart(args):
    """Q33 B: the plan outlives the host process (meta.json) and installs once NEW is gone."""
    d = Downgrade(args)
    name = 'Q33 B downgrade plan after a process restart'
    if not d.begin(args, 'restart'):
        return p1.report(False, name, 'no update on the installed row')
    mark = pc.log_mark(args.work)
    confirmations = d.confirm(args)
    downloading_row = wait_row(args, d.new.title, lambda r: ' / ' in (r.get('status') or ''), 10, 'progress of the downgrade')
    # Leave while OLD downloads: no page is shown when it is ready, so the plan waits with OLD downloaded.
    # zh-CN: OLD 下载期间离开: 就绪时没有显示中的页面, 计划带着已下载的 OLD 等待.
    p1.adb(args.serial, 'shell', 'input', 'keyevent', '3')
    stored = pc.wait_for(lambda: has_package(args, d.old.sha), 120)
    waits = pc.wait_log(args.serial, r'Plugin reinstall of %s waits' % re.escape(d.new.package), 15)
    plan = plan_of(args, d.old.sha)
    no_dialog = not uninstaller_on_top(args.serial)
    gets_before = gets_since(args, mark, d.old.name)
    # The host process ends; Plugin Center opens again in a new process. zh-CN: 宿主进程结束; 插件中心在新进程中再次打开.
    p1.stop_host(args.serial)
    after_mark = pc.log_mark(args.work)
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    p1.run_js(args.serial, args.work, 'p3-open.js', OPEN_QUERY_JS.replace('%QUERY%', args.query or d.new.title))
    row_after = wait_row(args, d.new.title, lambda r: 'Downloaded' in (r.get('badge') or ''), 30, 'row with OLD downloaded after the restart')
    restored = pc.wait_log(args.serial, r'Plugin reinstall of %s restored' % re.escape(d.new.package), 15)
    shot(args, 'restart-row')
    # NEW leaves from outside while the page is shown. zh-CN: 页面显示期间 NEW 在外部被卸载.
    p1.adb(args.serial, 'shell', 'pm', 'uninstall', d.new.package)
    gone = pc.wait_for(lambda: pc.installed_version(args.serial, d.new.package) is None, 30)
    hit, installer, version, gets_after = install_stored(args, d, after_mark)
    ok = (confirmations == 2 and bool(stored) and bool(waits) and bool(plan) and no_dialog and len(gets_before) == 1
          and gets_before[0]['sent'] == d.old.size and row_after is not None and bool(restored) and bool(gone) and bool(hit)
          and installer and version == d.old_code and not gets_after)
    return p1.report(ok, name, (
        'confirmations: %d; row while downloading: %s; OLD stored while away: %s, plan waits: %s, plan in meta.json: %s, '
        'uninstall dialog: %s; GET before the restart: %s; after the restart: row %s, plan restored: %s; NEW uninstalled: %s; '
        'stored package hit: %s ms; installer: %s; installed version %s -> %s; GET after the restart: %d') % (
        confirmations, brief(downloading_row), bool(stored), bool(waits), plan, not no_dialog,
        [(r['status'], r['sent']) for r in gets_before], brief(row_after), bool(restored), bool(gone), hit.group(2) if hit else None,
        installer, d.new_code, version, len(gets_after)))


def scenario_downgrade_cancel(args):
    """Q33 B: an uninstall dialog that returns with NEW still installed ends the plan; "Reinstall" again needs no download."""
    d = Downgrade(args)
    name = 'Q33 B cancelled uninstallation ends the plan'
    if not d.begin(args, 'cancel'):
        return p1.report(False, name, 'no update on the installed row')
    mark = pc.log_mark(args.work)
    confirmations = d.confirm(args)
    dialog = pc.wait_for(lambda: uninstaller_on_top(args.serial), 120)
    time.sleep(1.5)
    shot(args, 'cancel-uninstall')
    cancelled = bool(dialog) and press_text(args.serial, 'cancel')
    ended = pc.wait_log(args.serial, r'Plugin reinstall of %s ends: the uninstall dialog returned' % re.escape(d.new.package), 15)
    still = pc.installed_version(args.serial, d.new.package)
    plan_left = plan_of(args, d.old.sha)
    row = wait_row(args, d.new.title, lambda r: 'Downloaded' in (r.get('badge') or ''), 15, 'row with OLD downloaded after the cancel')
    shot(args, 'cancel-row')
    gets_first = gets_since(args, mark, d.old.name)
    # "Reinstall" again: the stored OLD is checked, the uninstallation asked for again and confirmed here.
    # zh-CN: 再次 "重新安装": 只校验仓库中的 OLD, 再次请求卸载并在此确认.
    after_mark = pc.log_mark(args.work)
    p1.adb(args.serial, 'logcat', '-c')
    again = d.confirm(args)
    dialog_again = pc.wait_for(lambda: uninstaller_on_top(args.serial), 60)
    time.sleep(1.5)
    pressed = bool(dialog_again) and pc.press_install(args.serial, args.work)
    gone = pc.wait_for(lambda: pc.installed_version(args.serial, d.new.package) is None, 30)
    hit, installer, version, gets_after = install_stored(args, d, after_mark)
    ok = (confirmations == 2 and cancelled and bool(ended) and still == d.new_code and plan_left is None and row is not None
          and len(gets_first) == 1 and again == 2 and pressed and bool(gone) and bool(hit) and installer and version == d.old_code
          and not gets_after)
    return p1.report(ok, name, (
        'confirmations: %d; uninstall dialog cancelled: %s; plan ended: %s; NEW still installed: %s; plan in meta.json afterwards: %s; '
        'row: %s; GET: %s; reinstall again: %d confirmations, dialog confirmed: %s, NEW uninstalled: %s, stored package hit: %s ms, '
        'installer: %s; installed version %s -> %s; GET after the cancel: %d') % (
        confirmations, cancelled, bool(ended), still, plan_left, brief(row), [(r['status'], r['sent']) for r in gets_first], again,
        pressed, bool(gone), hit.group(2) if hit else None, installer, d.new_code, version, len(gets_after)))


def brief(row):
    if not row:
        return None
    return '{button=%r, update=%r, status=%r, bar=%r, ring=%r, badge=%r, cells=%r, ringWhole=%r}' % (
        row.get('button'), row.get('update'), row.get('status'), row.get('bar'), row.get('ring'), row.get('badge'), row.get('cells'),
        row.get('ringWhole'))


# ---- steps for a walkthrough on a phone: they only open Plugin Center, read rows, tap row buttons and read the store log;
# the system installer, uninstallation and permission dialogs are left to the person holding the phone ----
# zh-CN: 真机走查的步骤: 只打开插件中心, 读取行, 点按行内按钮与读取安装包仓库日志; 系统安装器, 卸载与权限对话框留给手持设备的人.

def step_open(args):
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    p1.run_js(args.serial, args.work, 'p3-open.js', OPEN_QUERY_JS.replace('%QUERY%', args.query or ''))
    time.sleep(3)
    return step_rows(args)


def step_rows(args):
    rows, data = probe(args)
    print('page %s, top %s' % (bool(data['page']), p1.top_activity(args.serial)))
    for title, row in rows.items():
        if not args.names or title in args.names:
            print('  %s: %s' % (title, brief(row)))
    return 0 if data['page'] else 1


def step_press(args):
    rows = tap(args, *args.names)
    print('pressed %s' % ', '.join(args.names))
    return 0 if rows is not None else 1


def step_back(args):
    """Home screen, then back to the same Plugin Center page. zh-CN: 回到桌面, 再回到同一个插件中心页面."""
    page = probe(args)[1]['page']
    p1.adb(args.serial, 'shell', 'input', 'keyevent', '3')
    time.sleep(args.away)
    away = p1.top_activity(args.serial)
    p1.run_js(args.serial, args.work, 'p3-return.js', RETURN_JS)
    time.sleep(1.5)
    rows, data = probe(args)
    print('away %.1f s on %s; back on the same page: %s' % (args.away, away, data['page'] == page))
    for title, row in rows.items():
        if not args.names or title in args.names:
            print('  %s: %s' % (title, brief(row)))
    return 0


def step_log(args):
    """The store and coordinator lines since the last open (downloads, hits, installs). zh-CN: 自上次打开以来的仓库与协调器日志行."""
    for line in pc.store_log(args.serial):
        print('  ' + line.split(': ', 1)[-1].strip())
    return 0


def step_shot(args):
    shot(args, 'phone-' + (args.names[0] if args.names else str(int(time.time()))))
    return 0


PHONE_STEPS = {'open': step_open, 'rows': step_rows, 'press': step_press, 'back': step_back, 'log': step_log, 'shot': step_shot}


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('--away', type=float, default=3.0, help='back: seconds on the home screen')
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8766)
    parser.add_argument('--files', nargs='+', default=[], metavar='NAME=APK', help='the same NAME=APK pairs as serve')
    parser.add_argument('--query', help='the search text Plugin Center opens with (default: the first NAME, or "Libraries" for two)')
    parser.add_argument('which', choices=['rotate', 'leave', 'two', 'cancel', 'resume', 'downgrade', 'downgrade-restart', 'downgrade-cancel',
                                          'cleanup'] + list(PHONE_STEPS))
    parser.add_argument('names', nargs='*', metavar='NAME')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    if args.which == 'cleanup':
        p1.adb(args.serial, 'shell', 'rm', '-rf', p1.DEVICE_DIR)
        print('cleanup done')
        return 0
    if args.which in PHONE_STEPS:
        return PHONE_STEPS[args.which](args)
    if not args.serial.startswith('emulator-'):
        sys.exit('the scenarios tap rows, the system installer and the back key: meant for a temporary AVD (emulator-*)')
    p1.adb(args.serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')
    return 0 if globals()['scenario_' + args.which.replace('-', '_')](args) else 1


if __name__ == '__main__':
    sys.exit(main())
