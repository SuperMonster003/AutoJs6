"""Device checks for plugin-center P7 (closing): scrolling the list during a download (P7.4), downloads from GitHub on a
temporary API 24 AVD (P7.3), and read-only steps for the walkthrough on phones (P7.3).

Usage: py -3.12 -I -u tools/plugin-center/p7_closing_check.py -s SERIAL --work DIR COMMAND [options]

On a temporary AVD (-s emulator-*):

  scroll NAME --files NAME=APK      P7.4: needs pc_device_check.py serve for NAME=APK and point NAME --apk APK --route slow.
                                    Plugin Center opens on the whole list (real official index); a script in the host
                                    counts the notifications of the list's adapter, the attached and the recycled rows,
                                    scrolls to the row of NAME, taps its button, then scrolls the list down and up while
                                    the download runs and samples the progress ring of the row. PASS: the ring moved
                                    through several values while the list scrolled, the adapter got no full refresh
                                    (notifyDataSetChanged) and no item changes at all, one GET with every byte. The system
                                    installer that follows is left with the back key (the package rests as "Downloaded")
  github --title T --package P      P7.3: real official index, nothing pointed: the row of T taps its button, the package
                                    comes from GitHub (or does not); prints the store log, the row and whether the system
                                    installer came (left with the back key). PASS when the package was downloaded and
                                    checked; otherwise FAIL with the reason the host gives (for an Android 7.0 without
                                    ISRG Root X1 this is the expected outcome, see the evidence)

Read-only steps for a phone (no taps, no uninstallation: the person holding the phone taps rows, chips, dialogs and the
system installer; the scripts in the host only read views):

  store                             entries of the package store: key, package.apk / package.apk.part sizes, origin
  watch --package P [--timeout S] [--interval S] [--expect-version V]
                                    adb-only timeline while the person acts (no script in the host, so nothing comes in
                                    front of the system installer): store files (a part growing, stalling, the package
                                    committed), the activity on top, the installed versionCode of P and the new lines of
                                    the store log; ends once P reaches --expect-version (or any version without it) or
                                    after --timeout. The summary gives the part when the download stalled, whether it
                                    finished "(resumed)", the cache hits and the final version
  chips                             the category chips of the shown Plugin Center page (title with count, selected) and
                                    the number of rows of the list with the first titles
  rows [TITLE ...]                  the shown rows (button, status line, ring, badge) of the shown Plugin Center page

zh-CN: plugin-center P7 (收口) 设备检查: 下载中滚动列表 (P7.4), 临时 API 24 AVD 上从 GitHub 下载 (P7.3), 以及真机走查的只读步骤 (P7.3).
scroll / github 只用于会话自建的临时 AVD (会点按行按钮与返回键); store / watch / chips / rows 只读, 不点按, 不卸载, 行, 标签, 对话框与系统安装器由手持设备的人点按.
watch 只用 adb 读取 (不运行宿主内脚本), 不会挡住系统安装器.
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
p1.DEVICE_DIR = '/sdcard/Download/aj6-pc-p7'
p3.PROBE_OUT = p1.DEVICE_DIR + '/rows.json'
HOST = pc.HOST
CENTER = 'org.autojs.autojs.core.plugin.center.PluginCenterActivity'

# Waits for the shown Plugin Center page; RESULT is written as JSON to %OUT%. zh-CN: 等待显示中的插件中心页面; RESULT 以 JSON 写入 %OUT%.
PAGE_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var Center = ctx.getClassLoader().loadClass('%CENTER%');
var act = null;
for (var i = 0; i < 100 && act == null; i++) {
    var a = runtime.app.getCurrentActivity();
    if (a != null && a.getClass() == Center) act = a; else sleep(100);
}
function id(name) { return ctx.getResources().getIdentifier(name, 'id', ctx.getPackageName()); }
function onUi(fn) {
    var latch = new java.util.concurrent.CountDownLatch(1);
    act.runOnUiThread(new java.lang.Runnable({ run: function () { try { fn(); } finally { latch.countDown(); } } }));
    latch.await(5, java.util.concurrent.TimeUnit.SECONDS);
}
function titleOf(row) {
    var v = row.findViewById(id('title'));
    return v == null ? null : String(v.getText());
}
var result = { page: act != null };
try {
    if (act != null) {
%BODY%
    }
} catch (e) {
    result.error = String(e);
}
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify(result)).getBytes('UTF-8'));
out.close();
"""

CHIPS_BODY = """
onUi(function () {
    var chips = act.findViewById(id('plugin_center_category_chips'));
    result.chips = [];
    for (var i = 0; chips != null && i < chips.getChildCount(); i++) {
        var c = chips.getChildAt(i);
        if (c.getVisibility() != android.view.View.VISIBLE) continue;
        result.chips.push({ text: String(c.getText()), selected: c.isSelected() == true });
    }
    result.barShown = chips != null && chips.isShown() == true;
    var list = act.findViewById(id('plugin_center_recycler_view'));
    result.count = list != null && list.getAdapter() != null ? list.getAdapter().getItemCount() : null;
    result.titles = [];
    for (var j = 0; list != null && j < list.getChildCount(); j++) {
        var t = titleOf(list.getChildAt(j));
        if (t != null) result.titles.push(t);
    }
});
"""

# Counts what the list's adapter is told while NAME downloads and the list scrolls. zh-CN: 统计 NAME 下载且列表滚动期间列表适配器收到的通知.
SCROLL_BODY = """
var RV = androidx.recyclerview.widget.RecyclerView;
var list = act.findViewById(id('plugin_center_recycler_view'));
var adapter = list.getAdapter();
var c = { changed: 0, rangeChanged: 0, rangeChangedItems: 0, inserted: 0, removed: 0, moved: 0, attached: 0, recycled: 0 };
var observer = new JavaAdapter(RV.AdapterDataObserver, {
    onChanged: function () { c.changed++; },
    onItemRangeChanged: function (start, count) { c.rangeChanged++; c.rangeChangedItems += count; },
    onItemRangeInserted: function (start, count) { c.inserted += count; },
    onItemRangeRemoved: function (start, count) { c.removed += count; },
    onItemRangeMoved: function (from, to, count) { c.moved += count; }
});
var attach = new RV.OnChildAttachStateChangeListener({
    onChildViewAttachedToWindow: function (v) { c.attached++; },
    onChildViewDetachedFromWindow: function (v) {}
});
var recycle = new RV.RecyclerListener({ onViewRecycled: function (h) { c.recycled++; } });
var title = '%TITLE%';
result.itemCount = adapter.getItemCount();
var position = -1;
var current = adapter.getCurrentList();
for (var i = 0; i < current.size(); i++) if (String(current.get(i).getTitle()) == title) position = i;
result.position = position;
function row() {
    for (var i = 0; i < list.getChildCount(); i++) if (titleOf(list.getChildAt(i)) == title) return list.getChildAt(i);
    return null;
}
function sample() {
    var s = null;
    onUi(function () {
        var r = row();
        if (r == null) { s = { shown: false }; return; }
        var ring = r.findViewById(id('download_ring'));
        var button = r.findViewById(id('download_button'));
        s = { shown: true, ring: ring != null && ring.isShown() ? (ring.isIndeterminate() ? -1 : ring.getProgress()) : null,
              button: button != null ? String(button.getContentDescription()) : null };
    });
    return s;
}
if (position >= 0) {
    onUi(function () {
        adapter.registerAdapterDataObserver(observer);
        list.addOnChildAttachStateChangeListener(attach);
        list.addRecyclerListener(recycle);
        list.scrollToPosition(position);
    });
    sleep(1200);
    onUi(function () {
        var r = row();
        if (r != null) { r.findViewById(id('download_button')).performClick(); result.tapped = true; }
    });
    var samples = [], scrolls = 0, downloading = true, started = Date.now();
    var dy = Math.floor(list.getHeight() * 1.5);
    while (Date.now() - started < %SECONDS% * 1000) {
        var direction = (scrolls % 2 == 0) ? 1 : -1;
        onUi(function () { list.smoothScrollBy(0, direction * dy); });
        scrolls++;
        for (var k = 0; k < 4; k++) {
            sleep(250);
            var s = sample();
            if (s.shown) samples.push(s.ring);
            if (s.shown && s.button != null && s.button.indexOf('Cancel the download') != 0 && Date.now() - started > 3000) downloading = false;
        }
        if (!downloading) break;
    }
    onUi(function () {
        adapter.unregisterAdapterDataObserver(observer);
        list.removeOnChildAttachStateChangeListener(attach);
        list.removeRecyclerListener(recycle);
    });
    result.scrolls = scrolls;
    result.samples = samples;
    result.seconds = (Date.now() - started) / 1000;
    result.finished = !downloading;
}
result.counts = c;
"""


_runs = [0]


def page_script(args, name, body, timeout=30, **values):
    _runs[0] += 1
    out_path = '%s/p7-%d-%d.json' % (p1.DEVICE_DIR, int(time.time()), _runs[0])
    source = PAGE_JS.replace('%BODY%', body).replace('%OUT%', out_path).replace('%CENTER%', CENTER)
    for key, value in values.items():
        source = source.replace('%' + key + '%', str(value))
    p1.run_js(args.serial, args.work, name, source)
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


def top(serial):
    """The resumed activity (API 24 has no topResumedActivity line). zh-CN: 前台活动 (API 24 没有 topResumedActivity 行)."""
    text = p1.shell(serial, 'dumpsys activity activities')
    m = re.search(r'(?:topResumedActivity|mResumedActivity|mFocusedActivity)[=:] ?ActivityRecord\{\S+ \S+ (\S+)', text)
    return m.group(1) if m else '?'


def installer_on_top(serial):
    return any(pkg in top(serial) for pkg in pc.INSTALLER_PACKAGES)


def center_on_top(serial):
    return CENTER.rsplit('.', 1)[1] in top(serial)


# ---- AVD scenarios ----

def scenario_scroll(args):
    name = 'P7.4 scrolling the list while a row downloads'
    target = p3.Target(args, args.names[0])
    if not pc.pointed(args, target.name, target.apk, route='slow'):
        sys.exit('the index cache does not point at /slow/%s: run pc_device_check.py point %s --route slow first' % (target.name, target.name))
    target.title = p3.title_of(args, target)
    p1.adb(args.serial, 'shell', 'pm', 'uninstall', target.package)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (pc.STORE, target.sha))
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    p1.run_js(args.serial, args.work, 'p3-open.js', p3.OPEN_QUERY_JS.replace('%QUERY%', ''))
    if not pc.wait_for(lambda: center_on_top(args.serial), 30):
        return p1.report(False, name, 'Plugin Center did not open')
    time.sleep(3)
    mark = pc.log_mark(args.work)
    result = page_script(args, 'p7-scroll.js', SCROLL_BODY, timeout=args.seconds + 60, TITLE=target.title.replace("'", "\\'"),
                         SECONDS=int(args.seconds))
    p1.shot(args.serial, args.work, 'p7-scroll-end')
    installer = pc.wait_for(lambda: installer_on_top(args.serial), 60)
    if installer:
        time.sleep(1.5)
        p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    gets = p3.gets_since(args, mark, target.name)
    counts = result.get('counts') or {}
    samples = [s for s in result.get('samples') or [] if s is not None and s >= 0]
    distinct = sorted(set(samples))
    ok = (result.get('tapped') is True and result.get('finished') is True and (result.get('scrolls') or 0) >= 6
          and len(distinct) >= 5 and counts.get('changed') == 0 and counts.get('rangeChangedItems') == 0
          and counts.get('inserted') == 0 and counts.get('removed') == 0 and counts.get('moved') == 0
          and counts.get('attached', 0) > 0 and len(gets) == 1 and gets[0]['sent'] == target.size)
    return p1.report(ok, name, (
        'list of %s rows, row at %s, tapped %s; %s scrolls in %.1f s while downloading (finished %s); ring values seen: %d '
        '(%s ... %s); adapter: full refreshes %s, item changes %s (%s calls), inserted %s, removed %s, moved %s; rows attached %s, '
        'recycled %s; GET %s; installer afterwards: %s; error: %s') % (
        result.get('itemCount'), result.get('position'), result.get('tapped'), result.get('scrolls'), result.get('seconds') or 0,
        result.get('finished'), len(distinct), distinct[:1], distinct[-1:], counts.get('changed'), counts.get('rangeChangedItems'),
        counts.get('rangeChanged'), counts.get('inserted'), counts.get('removed'), counts.get('moved'), counts.get('attached'),
        counts.get('recycled'), [(r['status'], r['sent']) for r in gets], bool(installer), result.get('error')))


def scenario_github(args):
    name = 'P7.3 download of an official plugin from GitHub'
    p1.adb(args.serial, 'shell', 'pm', 'uninstall', args.package)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', pc.STORE)
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    p1.run_js(args.serial, args.work, 'p3-open.js', p3.OPEN_QUERY_JS.replace('%QUERY%', args.title))
    row = p3.wait_row(args, args.title, lambda r: (r.get('button') or '').startswith('Install '), 120, 'installable row')
    if row is None:
        p1.shot(args.serial, args.work, 'p7-github-no-row')
        rows = p3.probe(args)[0]
        return p1.report(False, name, 'no installable row of %s (rows: %s); index log: %s' % (
            args.title, list(rows), index_log(args.serial)[-6:]))
    p3.tap(args, args.title)
    done = pc.wait_for(lambda: [l for l in pc.store_log(args.serial) if re.search(r'downloaded: \d+ B|retry|failed|Failed|refused', l)]
                       and (installer_on_top(args.serial) or failure_shown(args)), args.timeout, step=2)
    p1.shot(args.serial, args.work, 'p7-github-%s' % ('installer' if installer_on_top(args.serial) else 'row'))
    installer = installer_on_top(args.serial)
    if installer:
        time.sleep(1.5)
        p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
        time.sleep(2)
    log = [l.split(': ', 1)[-1].strip() for l in pc.store_log(args.serial)]
    final = p3.probe(args)[0].get(args.title)
    downloaded = next((l for l in log if re.search(r'downloaded: \d+ B', l)), None)
    # Installing again: a cache hit without a download, the system installer pressed here.
    # zh-CN: 再次安装: 命中仓库而不下载, 系统安装器在此点按.
    again = hit = version = None
    if downloaded and installer and 'Downloaded' in ((final or {}).get('badge') or ''):
        p1.adb(args.serial, 'logcat', '-c')
        p3.tap(args, args.title)
        again = pc.wait_for(lambda: installer_on_top(args.serial), 60)
        hit = pc.wait_log(args.serial, r'hit \S+ \((\d+) B\) verified in (\d+) ms', 5)
        if again:
            time.sleep(1.5)
            version = press_installer_until_installed(args.serial, args.package)
            time.sleep(1.5)
            if installer_on_top(args.serial):
                p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    second = [l.split(': ', 1)[-1].strip() for l in pc.store_log(args.serial)]
    ok = bool(downloaded) and bool(installer) and bool(again) and bool(hit) and version is not None \
        and not any(re.search(r'downloaded: \d+ B', l) for l in second)
    return p1.report(ok, name, 'first: installer %s, %s, row after the back key %s; again: installer %s, hit %s, '
                               'downloads %d, installed versionCode %s; store log: %s' % (
        installer, downloaded, p3.brief(final), bool(again), '%s B in %s ms' % hit.groups() if hit else None,
        sum(1 for l in second if re.search(r'downloaded: \d+ B', l)), version, log[-4:] + second[-3:]))


def installed_version(serial, package):
    """versionCode from dumpsys (API 24 has no pm list packages --show-versioncode). zh-CN: 从 dumpsys 读 versionCode (API 24 不支持 --show-versioncode)."""
    out = p1.shell(serial, 'dumpsys package %s' % package)
    m = re.search(r'versionCode=(\d+)', out) if 'Package [%s]' % package in out else None
    return int(m.group(1)) if m else None


def press_installer_until_installed(serial, package, timeout=90):
    """Presses the positive button of the system installer ("Next" until "Install" on API 24) until PACKAGE is installed
    (temporary AVD only). zh-CN: 点按系统安装器的确认按钮 (API 24 先 "下一步" 直到 "安装"), 直到 PACKAGE 装上 (仅临时 AVD)."""
    deadline = time.time() + timeout
    while time.time() < deadline:
        version = installed_version(serial, package)
        if version is not None:
            return version
        if installer_on_top(serial):
            p1.adb(serial, 'shell', 'uiautomator', 'dump', '/data/local/tmp/aj6-pc-p7-ui.xml')
            xml = p1.adb(serial, 'shell', 'cat', '/data/local/tmp/aj6-pc-p7-ui.xml').stdout.decode('utf-8', 'replace')
            m = re.search(r'resource-id="(?:android:id/button1|com\.android\.packageinstaller:id/ok_button)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                p1.adb(serial, 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))
        time.sleep(2)
    return installed_version(serial, package)


def failure_shown(args):
    row = p3.probe(args)[0].get(args.title)
    return bool(row) and (row.get('status') or '').startswith('Download failed')


def index_log(serial):
    return p1.adb(serial, 'logcat', '-d', '-s', 'PluginIndexRepository:*').stdout.decode('utf-8', 'replace').splitlines()


# ---- read-only steps for a phone ----

def store_files(serial):
    """{key: {'apk': size, 'part': size}} of the package store. zh-CN: 安装包仓库的 {key: {'apk': 大小, 'part': 大小}}."""
    out = p1.adb(serial, 'shell', 'run-as', HOST, 'sh', '-c', "'find %s -type f -exec ls -ln {} +'" % pc.STORE).stdout.decode('utf-8', 'replace')
    files = {}
    for line in out.splitlines():
        m = re.match(r'\S+\s+\d+\s+\d+\s+\d+\s+(\d+)\s+.*?%s/([^/]+)/(\S+)$' % re.escape(pc.STORE), line.strip())
        if not m:
            continue
        size, key, file = int(m.group(1)), m.group(2), m.group(3)
        kind = {'package.apk': 'apk', 'package.apk.part': 'part'}.get(file)
        if kind:
            files.setdefault(key, {})[kind] = size
    return files


def origin_of(serial, key):
    raw = p1.run_as_read(serial, '%s/%s/meta.json' % (pc.STORE, key))
    try:
        meta = json.loads(raw.decode('utf-8')) if raw else {}
    except ValueError:
        meta = {}
    return meta.get('origin'), meta.get('packageName')


def cmd_store(args):
    files = store_files(args.serial)
    print('store entries: %d' % len(files))
    for key, sizes in sorted(files.items()):
        origin, package = origin_of(args.serial, key)
        print('  %s %s origin %s %s' % (key[:12], sizes, origin, package or ''))
    return 0


def device_epoch(serial):
    try:
        return float(p1.shell(serial, 'date +%s').strip())
    except ValueError:
        return 0.0


def store_lines_since(serial, since):
    out = p1.adb(serial, 'logcat', '-d', '-v', 'epoch', '-s', '%s:*' % pc.TAG).stdout.decode('utf-8', 'replace')
    lines = []
    for line in out.splitlines():
        m = re.match(r'\s*(\d+\.\d+)\s+.*?%s\s*:\s*(.*)$' % pc.TAG, line)
        if m and float(m.group(1)) >= since:
            lines.append((float(m.group(1)), m.group(2).strip()))
    return lines


def cmd_watch(args):
    start_device = device_epoch(args.serial)
    start = time.time()
    seen_lines = set()
    last_state = None
    last_growth_print = 0.0
    part_peak = {}
    stalled = {}
    last_part = {}
    last_change = {}
    final_version = None
    reached_at = None
    print('watch %s from device time %.0f (timeout %d s)' % (args.package, start_device, args.timeout))
    while time.time() - start < args.timeout:
        now = time.time() - start
        files = store_files(args.serial)
        activity = top(args.serial).rsplit('/', 1)[-1].rsplit('.', 1)[-1].rstrip('}')
        version = pc.installed_version(args.serial, args.package)
        state = (tuple(sorted((k, tuple(sorted((kk for kk in v)))) for k, v in files.items())), activity, version)
        growth = []
        for key, sizes in files.items():
            part = sizes.get('part')
            if part is None:
                continue
            part_peak[key] = max(part_peak.get(key, 0), part)
            if part != last_part.get(key):
                last_part[key] = part
                last_change[key] = now
            elif now - last_change.get(key, now) >= args.stall and stalled.get(key, [None])[-1] != part:
                stalled.setdefault(key, []).append(part)
                print('%6.1f s  part %s stalled at %d B' % (now, key[:12], part))
            growth.append('%s part %d B' % (key[:12], part))
        if state != last_state or (growth and now - last_growth_print >= 3):
            print('%6.1f s  top %s, version %s, store %s' % (now, activity, version, {
                k[:12]: v for k, v in files.items()}))
            last_state = state
            last_growth_print = now
        for t, text in store_lines_since(args.serial, start_device - 1):
            if (t, text) not in seen_lines:
                seen_lines.add((t, text))
                print('%6.1f s  log: %s' % (t - start_device, text))
        if version is not None and (args.expect_version is None or version >= args.expect_version):
            final_version = version
            reached_at = reached_at or now
            if now - reached_at >= 3:
                break
        time.sleep(args.interval)
    lines = [text for _, text in sorted(seen_lines)]
    resumed = [l for l in lines if '(resumed)' in l]
    hits = [l for l in lines if re.search(r'\bhit\b', l)]
    retries = [l for l in lines if 'retry' in l]
    # After the last stall the part only grew: the rest came on top of the bytes kept (the host appends only to a 206 whose
    # Content-Range starts at the size of the part, and checks the SHA-256 of the whole package).
    # zh-CN: 最后一次停顿之后 part 只增长: 剩余部分接在保留的字节之后 (宿主只在 206 的 Content-Range 起点等于 part 大小时追加, 并校验整包 SHA-256).
    after = {}
    for key, sizes in stalled.items():
        total = next((int(m.group(1)) for l in resumed if l.startswith('Plugin package %s ' % key[:12])
                      for m in [re.search(r'downloaded: (\d+) B', l)] if m), None)
        if total is not None:
            after[key[:12]] = 'kept %d B, fetched %d B of %d B after the last stall' % (sizes[-1], total - sizes[-1], total)
    print('summary: peak parts %s; stalls %s; resumed %s; %s; retries %d; hits %s; version %s' % (
        {k[:12]: v for k, v in part_peak.items()}, {k[:12]: v for k, v in stalled.items()}, resumed, after or 'no resume after a stall',
        len(retries), hits, final_version))
    return 0


def cmd_chips(args):
    if not center_on_top(args.serial):
        return p1.report(False, 'chips', 'Plugin Center is not on top (%s): nothing read' % top(args.serial)) and 0 or 1
    result = page_script(args, 'p7-chips.js', CHIPS_BODY)
    p1.shot(args.serial, args.work, 'p7-chips-%d' % int(time.time()))
    selected = [c['text'] for c in result.get('chips') or [] if c['selected']]
    print('chips (bar shown %s): %s' % (result.get('barShown'), ', '.join('[%s]' % c['text'] if c['selected'] else c['text']
                                                                          for c in result.get('chips') or [])))
    print('rows in the list: %s; shown: %s' % (result.get('count'), result.get('titles')))
    number = re.search(r'(\d+)$', selected[0]) if selected else None
    if number:
        p1.report(int(number.group(1)) == result.get('count'), 'chips', 'selected %r, list rows %s' % (selected[0], result.get('count')))
    return 0 if result.get('page') else 1


def cmd_rows(args):
    if not center_on_top(args.serial):
        return p1.report(False, 'rows', 'Plugin Center is not on top (%s): nothing read' % top(args.serial)) and 0 or 1
    return p3.step_rows(args)


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8766)
    parser.add_argument('--files', nargs='+', default=[], metavar='NAME=APK', help='the same NAME=APK pairs as serve')
    parser.add_argument('--seconds', type=float, default=40.0, help='scroll: longest time the script scrolls')
    parser.add_argument('--title', help='github: the title of the row')
    parser.add_argument('--package', help='github / watch: the package of the plugin')
    parser.add_argument('--timeout', type=int, default=180, help='github / watch: seconds')
    parser.add_argument('--interval', type=float, default=1.0, help='watch: seconds between two reads')
    parser.add_argument('--stall', type=float, default=5.0, help='watch: seconds without growth that count as a stalled part')
    parser.add_argument('--expect-version', type=int, help='watch: ends once the plugin reaches this versionCode')
    parser.add_argument('which', choices=['scroll', 'github', 'store', 'watch', 'chips', 'rows'])
    parser.add_argument('names', nargs='*', metavar='NAME')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    args.query = None
    if args.which in ('scroll', 'github'):
        if not args.serial.startswith('emulator-'):
            sys.exit('scroll and github tap rows and the back key: meant for a temporary AVD (emulator-*)')
        p1.adb(args.serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')
        return 0 if globals()['scenario_' + args.which](args) else 1
    return globals()['cmd_' + args.which](args)


if __name__ == '__main__':
    sys.exit(main())
