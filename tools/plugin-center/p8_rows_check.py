"""Device checks for plugin-center P8 (the row redesign): the two cells of the Plugin Center rows, the progress ring, the
font scales and the floating action menu of the home "Plugins" tab (D17, D18, T25, T30).

Usage: py -3.12 -I -u tools/plugin-center/p8_rows_check.py -s SERIAL --work DIR COMMAND [options]

Read-only steps, also for a phone (no taps: the person holding the phone opens pages, taps rows and the system installer;
the scripts in the host only read views):

  rows [TITLE ...]          the shown rows of the shown Plugin Center page with their cells (left and right of "More" and
                            the center x of the main action on the screen) and whether a shown ring is whole. PASS when
                            every shown row has the same cells and no shown ring is clipped
  watch --seconds S         reads the rows every --interval seconds for S seconds (while the person starts a download and
                            scrolls): PASS when the cells never changed and every ring seen was whole
  shot NAME                 screenshot WORK/NAME.png

On a temporary AVD (-s emulator-*), as the steps change device settings or tap the home page:

  open [--query Q]          Plugin Center (the real list)
  fontscale SCALE NAME      sets the system font scale (0.85, 1.0, 1.3, ...), opens Plugin Center again, checks the rows
                            as "rows" and takes the screenshot NAME; "fontscale 1.0" restores the default
  night yes|no              dark or light mode of the system (the host follows the system by default)
  fab NAME                  the home page on the "Plugins" tab with its floating action menu expanded, screenshot NAME

zh-CN: plugin-center P8 (行重新设计) 设备检查: 插件中心列表行的两格, 进度环, 字体缩放与主页 "插件" 标签页的浮动按钮菜单 (D17, D18, T25, T30).
rows / watch / shot 只读, 可用于真机 (不点按, 页面, 行与系统安装器由手持设备的人点按); open / fontscale / night / fab 会改设备设置或点按主页, 只用于会话自建的临时 AVD.
"""

import argparse
import importlib.util
import json
import pathlib
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location('p3', HERE / 'p3_rows_check.py')
p3 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p3)
pc = p3.pc
p1 = p3.p1
p1.DEVICE_DIR = '/sdcard/Download/aj6-pc2-p8'
p3.PROBE_OUT = p1.DEVICE_DIR + '/rows.json'
HOST = pc.HOST
CENTER = 'org.autojs.autojs.core.plugin.center.PluginCenterActivity'

FAB_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var Main = ctx.getClassLoader().loadClass('org.autojs.autojs.ui.main.MainActivity');
function id(name) { return ctx.getResources().getIdentifier(name, 'id', ctx.getPackageName()); }
var act = null;
for (var i = 0; i < 100 && act == null; i++) {
    var a = runtime.app.getCurrentActivity();
    if (a != null && a.getClass() == Main) act = a; else sleep(100);
}
var result = { main: act != null };
if (act != null) {
    act.runOnUiThread(new java.lang.Runnable({ run: function () {
        var pager = act.findViewById(id('viewpager'));
        pager.setCurrentItem(2, false);
    } }));
    sleep(1500);
    act.runOnUiThread(new java.lang.Runnable({ run: function () { act.findViewById(id('fab')).performClick(); } }));
    sleep(1500);
}
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify(result)).getBytes('UTF-8'));
out.close();
"""


def center_on_top(serial):
    return CENTER.split('.')[-1] in p1.top_activity(serial)


def read_rows(args):
    rows, data = p3.probe(args)
    shown = {t: r for t, r in rows.items() if not args.names or t in args.names}
    return shown, data


def judge(rows):
    cells = {tuple(r['cells']) for r in rows.values() if r.get('cells')}
    rings = [r.get('ringWhole') for r in rows.values() if r.get('ringWhole') is not None]
    missing = [t for t, r in rows.items() if not r.get('cells')]
    return len(cells) == 1 and not missing and all(rings), cells, rings, missing


def cmd_rows(args):
    if not center_on_top(args.serial):
        return 0 if p1.report(False, 'P8 rows', 'Plugin Center is not on top (%s): nothing read' % p1.top_activity(args.serial)) else 1
    rows, data = read_rows(args)
    for title, row in rows.items():
        print('  %s: %s, more=%r' % (title, p3.brief(row), row.get('more')))
    ok, cells, rings, missing = judge(rows)
    p1.report(ok and bool(rows), 'P8 rows', '%d rows; cells (more left, more right, main center x) %s; rings shown %d, whole %d; rows without cells %s' % (
        len(rows), sorted(cells), len(rings), sum(1 for r in rings if r), missing))
    return 0 if ok and rows else 1


def cmd_watch(args):
    started = time.time()
    seen_cells, rings, reads, titles = set(), [], 0, set()
    while time.time() - started < args.seconds:
        if center_on_top(args.serial):
            rows, _ = read_rows(args)
            ok, cells, ring, missing = judge(rows)
            seen_cells |= cells
            rings += ring
            titles |= set(rows)
            reads += 1
        time.sleep(args.interval)
    ok = reads > 0 and len(seen_cells) == 1 and all(rings)
    p1.report(ok, 'P8 watch', '%d reads in %.0f s, %d rows seen; cells seen %s; rings seen %d, whole %d' % (
        reads, time.time() - started, len(titles), sorted(seen_cells), len(rings), sum(1 for r in rings if r)))
    return 0 if ok else 1


def cmd_shot(args):
    p1.shot(args.serial, args.work, args.names[0])
    return 0


def cmd_open(args):
    p1.start_host(args.serial)
    p1.run_js(args.serial, args.work, 'p8-open.js', p3.OPEN_QUERY_JS.replace('%QUERY%', args.query or ''))
    ok = pc.wait_for(lambda: center_on_top(args.serial), 30)
    time.sleep(3)
    return 0 if p1.report(ok, 'open', 'Plugin Center on top: %s' % ok) else 1


def cmd_fontscale(args):
    scale, name = args.names[0], args.names[1]
    args.names = []  # the rows read below are not filtered by these two arguments
    p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'font_scale', scale)
    if cmd_open(args):
        return 1
    # After a font change the page is recreated and its list may arrive a few seconds later. zh-CN: 字体改变后页面重建, 列表可能晚几秒才到.
    deadline = time.time() + 15
    while time.time() < deadline and not read_rows(args)[0]:
        time.sleep(1)
    status = cmd_rows(args)
    p1.shot(args.serial, args.work, name)
    return status


def cmd_night(args):
    p1.adb(args.serial, 'shell', 'cmd', 'uimode', 'night', args.names[0])
    print('night %s: %s' % (args.names[0], p1.shell(args.serial, 'cmd uimode night').strip()))
    return 0


def cmd_fab(args):
    p1.start_host(args.serial)
    out = p1.DEVICE_DIR + '/fab.json'
    p1.adb(args.serial, 'shell', 'rm', '-f', out)
    p1.run_js(args.serial, args.work, 'p8-fab.js', FAB_JS.replace('%OUT%', out))
    deadline = time.time() + 30
    result = {}
    while time.time() < deadline:
        got = p1.adb(args.serial, 'shell', 'cat', out)
        if got.returncode == 0 and got.stdout.strip():
            result = json.loads(got.stdout.decode('utf-8'))
            break
        time.sleep(0.5)
    time.sleep(1)
    p1.shot(args.serial, args.work, args.names[0])
    return 0 if p1.report(bool(result.get('main')), 'fab', 'home page found: %s, menu expanded and shot %s' % (result.get('main'), args.names[0])) else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--query', help='open: the search text')
    parser.add_argument('--seconds', type=float, default=60.0, help='watch: seconds')
    parser.add_argument('--interval', type=float, default=1.0, help='watch: seconds between two reads')
    parser.add_argument('which', choices=['rows', 'watch', 'shot', 'open', 'fontscale', 'night', 'fab'])
    parser.add_argument('names', nargs='*', metavar='ARG')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    args.away = 2.0
    if args.which in ('open', 'fontscale', 'night', 'fab') and not args.serial.startswith('emulator-'):
        sys.exit('%s changes device settings or taps the home page: meant for a temporary AVD (emulator-*)' % args.which)
    if args.which in ('fontscale', 'shot', 'fab') and len(args.names) < (2 if args.which == 'fontscale' else 1):
        sys.exit('missing arguments for %s' % args.which)
    return globals()['cmd_' + args.which](args)


if __name__ == '__main__':
    sys.exit(main())
