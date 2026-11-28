"""Device checks for plugin-center P9 (columns of the plugin lists): the grid of the shown Plugin Center page or of the
home "Plugins" tab against the column settings, screenshots at phone and tablet sizes, light and dark (D19 / D25,
T26 - T29).

Usage: py -3.12 -I -u tools/plugin-center/p9_columns_check.py -s SERIAL --work DIR COMMAND [ARG ...]

Read-only steps, also for a phone (no taps: the person holding the phone opens pages and dialogs; the scripts in the
host only read views):

  grid [--expect N]         the plugin list of the shown page (Plugin Center or the "Plugins" tab of the home page), once
                            it has loaded (its load and the index finished, not refreshing, its rows the same for 1 s;
                            up to 30 s, docs/multi-column/ROADMAP.md P9.3): its size in dp and orientation, the stored
                            settings, the columns of the grid and the columns the settings give for this size, the cells shown per column, and the place of "More" and of the
                            main action inside each cell. PASS when the grid has the columns of the settings (or
                            --expect), the app computes the same count as this script (a fixed setting is at most one
                            column per 180dp of the list, docs/multi-column/ROADMAP.md P1.1 / P1.4; automatic: one
                            column per 320dp from 600dp), the cells of one grid row start at the same top, and every
                            cell has its two
                            cells at the same place relative to its own left edge (within 1 px: cells of a list width
                            the columns do not divide evenly differ by one pixel). Appendix A Q92 (T49): a cell
                            narrower than 260dp is narrow: no main action cell (its action is in "More"), no
                            "Updatable" or attention badge (the title is colored instead); cells of 260dp and wider show
                            them; a cell narrower than 340dp shows a small icon before its title in place of the large
                            one (Q209, T111, T112); every cell shows its version and author lines (180dp cells: shortened); a cell with an
                            update offers it on the version lines (and on the badge where it shows), and shows the
                            "Update" button only where it fits; a narrow cell of a plugin that is not installed shows
                            its state icon at the end of the title (the download; while downloading the ring), and no cell
                            has a mark before its version (T104, in place of the mark of Q95)
  shot NAME                 screenshot WORK/NAME.png

On a temporary AVD (-s emulator-*), as the steps change device settings or open pages:

  open [--query Q]          Plugin Center (the real list)
  tab                       the home page on the "Plugins" tab (its script is sent once the home page is in front,
                            docs/multi-column/ROADMAP.md P9.3)
  columns PORTRAIT LANDSCAPE
                            stores the column settings (auto or 1 - 16 each; a value above what the list holds is
                            kept and laid out tightened) and reloads the shown plugin list
  size WIDTHxHEIGHT DPI | size reset
                            wm size and density of the display (a tablet on a phone AVD)
  rotate land|port|auto     fixed landscape or portrait (accelerometer off), or back to auto rotation
  night yes|no              dark or light mode of the system
  wizard                    opens the plugin install wizard from the shown Plugin Center (its "Install" menu)

zh-CN: plugin-center P9 (插件列表多列) 设备检查: 显示中的插件中心或主页 "插件" 标签页的网格与列数设置是否一致, 手机与平板尺寸,
浅色与深色截图 (D19 / D25, T26 - T29). grid / shot 只读, 可用于真机 (不点按, 页面与对话框由手持设备的人打开); 其余命令会改设备设置
或打开页面, 只用于会话自建的临时 AVD.
"""

import argparse
import importlib.util
import json
import pathlib
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
# A cell narrower than this is narrow (PluginCenterRowCompaction.NARROW_BELOW_DP, appendix A Q92, T49).
# zh-CN: 窄于此值的单元格为窄单元格 (PluginCenterRowCompaction.NARROW_BELOW_DP, 附录 A Q92, T49).
NARROW_BELOW_DP = 260
# A cell narrower than this shows a small icon before its title in place of the large one
# (PluginCenterRowCompaction.COMPACT_BELOW_DP, Q209, T111, T112).
# zh-CN: 窄于此值的单元格以标题前的小图标代替大图标 (PluginCenterRowCompaction.COMPACT_BELOW_DP, Q209, T111, T112).
COMPACT_BELOW_DP = 340
_spec = importlib.util.spec_from_file_location('p8', HERE / 'p8_rows_check.py')
p8 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p8)
p3 = p8.p3
pc = p8.pc
p1 = p8.p1
p1.DEVICE_DIR = '/sdcard/Download/aj6-pc2-p9'
p3.PROBE_OUT = p1.DEVICE_DIR + '/rows.json'

FIND_LIST_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
function id(name) { return ctx.getResources().getIdentifier(name, 'id', ctx.getPackageName()); }
var act = null, list = null;
for (var i = 0; i < 100 && list == null; i++) {
    act = runtime.app.getCurrentActivity();
    list = act != null ? act.findViewById(id('plugin_center_recycler_view')) : null;
    if (list == null || !list.isShown()) { list = null; sleep(100); }
}
"""

# The list as loaded (docs/multi-column/ROADMAP.md P9.3): the load of the page finished (the index too: the fragment's
# latestIndexLoaded, when it can be read), not refreshing, with rows, its rows the same for LOADED_MS. Right after a page
# opens its list can still be empty, or hold only the installed plugins and be about to take the rows of the online index.
# zh-CN: 加载完成的列表 (docs/multi-column/ROADMAP.md P9.3): 页面的加载已结束 (含索引: 能读到时以 Fragment 的 latestIndexLoaded 为准), 不在刷新,
# 有行, 各行在 LOADED_MS 内不变. 页面刚打开时列表可能仍为空, 或只有已安装的插件, 即将换成在线索引的行.
LOADED_JS = """
var loaded = false, waitedMs = 0, indexState = 'unknown';
if (list != null) {
    var refresh = list.getParent();
    var fragment = null, indexField = null;
    try {
        fragment = Packages.androidx.fragment.app.FragmentManager.findFragment(list);
        indexField = fragment.getClass().getDeclaredField('latestIndexLoaded');
        indexField.setAccessible(true);
    } catch (e) {
        indexField = null;
    }
    var last = null, steady = 0;
    while (!loaded && waitedMs < %LOAD_TIMEOUT_MS%) {
        var state = null;
        try {
            var indexLoaded = indexField == null || indexField.getBoolean(fragment);
            indexState = indexField == null ? 'unknown' : String(indexLoaded);
            var adapter = list.getAdapter();
            var count = adapter != null ? adapter.getItemCount() : 0;
            var refreshing = refresh instanceof Packages.androidx.swiperefreshlayout.widget.SwipeRefreshLayout && refresh.isRefreshing();
            var first = list.getChildCount() > 0 ? list.getChildAdapterPosition(list.getChildAt(0)) : -1;
            if (indexLoaded && !refreshing && count > 0 && list.getChildCount() > 0 && !list.isLayoutRequested()) state = count + ':' + list.getChildCount() + ':' + first;
        } catch (e) {
            state = null;
        }
        if (state != null && state == last) steady += 100; else steady = 0;
        last = state;
        if (steady >= %LOADED_MS%) loaded = true; else { sleep(100); waitedMs += 100; }
    }
}
"""

GRID_JS = FIND_LIST_JS + LOADED_JS + """
var result = { found: list != null, loaded: loaded, waitedMs: waitedMs, indexLoaded: indexState };
if (list != null) {
    var latch = new java.util.concurrent.CountDownLatch(1);
    act.runOnUiThread(new java.lang.Runnable({ run: function () {
        try {
            var keys = Packages.org.autojs.autojs.core.pref.keys.PluginCenterKeys;
            var policy = Packages.org.autojs.autojs.core.plugin.center.PluginCenterColumns.INSTANCE.getPolicy();
            var density = ctx.getResources().getDisplayMetrics().density;
            var manager = list.getLayoutManager();
            var w = list.getWidth(), h = list.getHeight();
            var landscape = w - list.getPaddingLeft() - list.getPaddingRight() > h - list.getPaddingTop() - list.getPaddingBottom();
            var setting = keys.columnsSetting(landscape);
            result.activity = String(act.getClass().getSimpleName());
            result.widthDp = w / density;
            result.heightDp = h / density;
            result.density = density;
            result.landscape = landscape;
            result.settings = [keys.columnsSetting(false), keys.columnsSetting(true)];
            result.manager = String(manager.getClass().getSimpleName());
            result.spanCount = manager.getSpanCount ? manager.getSpanCount() : 1;
            result.columns = manager.getColumns ? manager.getColumns() : 1;
            result.expected = policy.columns(w, list.getPaddingLeft(), list.getPaddingRight(), density, setting);
            result.paddingDp = (list.getPaddingLeft() + list.getPaddingRight()) / density;
            result.rtl = list.getLayoutDirection() == 1;
            result.cells = [];
            // Whether the plugin of a position is installed, from the list of the adapter (null when not readable).
            // zh-CN: 某位置的插件是否已安装, 取自适配器的列表 (读不到时为 null).
            var installedAt = function (l, position) {
                try { return !!l.getAdapter().getCurrentList().get(position).isInstalled(); } catch (e) { return null; }
            };
            for (var i = 0; i < list.getChildCount(); i++) {
                var cell = list.getChildAt(i);
                var more = cell.findViewById(id('more'));
                var main = cell.findViewById(id('primary_action'));
                var text = cell.findViewById(id('text_area'));
                var title = cell.findViewById(id('title'));
                var icon = cell.findViewById(id('icon'));
                var titleIcon = cell.findViewById(id('title_icon'));
                var version = cell.findViewById(id('version_info'));
                var author = cell.findViewById(id('author'));
                var lines = cell.findViewById(id('version_lines'));
                var badge = cell.findViewById(id('updatable_badge'));
                var attention = cell.findViewById(id('attention_badge'));
                var update = cell.findViewById(id('btn_update'));
                var updateLine = cell.findViewById(id('update_line'));
                var status = cell.findViewById(id('title_status'));
                var ellipsized = function (v) { return v != null && v.getLayout() != null && v.getLayout().getEllipsisCount(0) > 0; };
                var entry = {
                    position: list.getChildAdapterPosition(cell),
                    left: cell.getLeft(), top: cell.getTop(), width: cell.getWidth(), height: cell.getHeight(),
                    title: title != null ? String(title.getText()) : null,
                    textTop: text != null ? text.getTop() : null,
                    // Appendix A Q92 (T49). zh-CN: 附录 A Q92 (T49).
                    widthDp: cell.getWidth() / density,
                    icon: icon != null && icon.isShown(),
                    // Q209, T111, T112. zh-CN: Q209, T111, T112.
                    titleIcon: titleIcon != null && titleIcon.isShown(),
                    version: version != null && version.isShown() && version.getWidth() > 0,
                    versionShort: ellipsized(version),
                    author: author != null && author.isShown() && author.getWidth() > 0,
                    authorShort: ellipsized(author),
                    updatable: updateLine != null && updateLine.isShown(),
                    main: main != null && main.isShown(),
                    updatableBadge: badge != null && badge.isShown() && String(badge.getText()) == String(ctx.getString(ctx.getResources().getIdentifier('text_updatable', 'string', ctx.getPackageName()))),
                    attention: attention != null && attention.isShown(),
                    titleColor: title != null ? (title.getCurrentTextColor() >>> 0).toString(16) : null,
                    // T104 (in place of the mark of appendix A Q95). zh-CN: T104 (取代附录 A Q95 的标记).
                    mark: version != null && version.getCompoundDrawablesRelative()[0] != null,
                    stateIcon: status != null && status.isShown(),
                    installed: installedAt(list, list.getChildAdapterPosition(cell)),
                    linesEntry: lines != null && lines.isClickable(),
                    badgeEntry: badge != null && badge.isShown() && badge.isClickable(),
                    button: update != null && update.isShown(),
                    buttonFits: updateLine != null && updateLine.isShown() ? updateLine.getButtonFits() : null
                };
                if (more != null && main != null && more.isShown()) {
                    var a = new android.graphics.Rect(0, 0, more.getWidth(), more.getHeight());
                    cell.offsetDescendantRectToMyCoords(more, a);
                    // A narrow cell has no main action cell (T49). zh-CN: 窄单元格没有主操作格 (T49).
                    var center = -1;
                    if (main.isShown()) {
                        var b = new android.graphics.Rect(0, 0, main.getWidth(), main.getHeight());
                        cell.offsetDescendantRectToMyCoords(main, b);
                        center = b.centerX();
                    }
                    entry.inner = [a.left, a.right, center];
                }
                result.cells.push(entry);
            }
        } catch (e) {
            result.error = String(e);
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

COLUMNS_JS = FIND_LIST_JS + """
var keys = Packages.org.autojs.autojs.core.pref.keys.PluginCenterKeys;
keys.setColumnsSetting(false, %PORTRAIT%);
keys.setColumnsSetting(true, %LANDSCAPE%);
var result = { found: list != null, settings: [keys.columnsSetting(false), keys.columnsSetting(true)] };
if (list != null) {
    act.runOnUiThread(new java.lang.Runnable({ run: function () { list.getLayoutManager().reload(); list.requestLayout(); } }));
    sleep(800);
}
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify(result)).getBytes('UTF-8'));
out.close();
"""

TAB_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var Main = ctx.getClassLoader().loadClass('org.autojs.autojs.ui.main.MainActivity');
function id(name) { return ctx.getResources().getIdentifier(name, 'id', ctx.getPackageName()); }
var act = null;
for (var i = 0; i < 100 && act == null; i++) {
    var a = runtime.app.getCurrentActivity();
    if (a != null && a.getClass() == Main) act = a; else sleep(100);
}
if (act != null) {
    act.runOnUiThread(new java.lang.Runnable({ run: function () { act.findViewById(id('viewpager')).setCurrentItem(2, false); } }));
    sleep(2500);
}
var out = new java.io.FileOutputStream('%OUT%');
out.write(new java.lang.String(JSON.stringify({ main: act != null })).getBytes('UTF-8'));
out.close();
"""

WIZARD_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
function id(name) { return ctx.getResources().getIdentifier(name, 'id', ctx.getPackageName()); }
var act = runtime.app.getCurrentActivity();
var result = { activity: act != null ? String(act.getClass().getSimpleName()) : null, opened: false };
if (act != null) {
    var latch = new java.util.concurrent.CountDownLatch(1);
    act.runOnUiThread(new java.lang.Runnable({ run: function () {
        try {
            var item = act.findViewById(id('toolbar')).getMenu().findItem(id('action_plugin_install_wizard'));
            result.opened = item != null && act.onOptionsItemSelected(item);
        } catch (e) {
            result.error = String(e);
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


def run_json(args, name, source, timeout=30.0):
    out = p1.DEVICE_DIR + '/' + name + '.json'
    p1.adb(args.serial, 'shell', 'rm', '-f', out)
    p1.run_js(args.serial, args.work, name + '.js', source.replace('%OUT%', out))
    deadline = time.time() + timeout
    while time.time() < deadline:
        got = p1.adb(args.serial, 'shell', 'cat', out)
        if got.returncode == 0 and got.stdout.strip():
            return json.loads(got.stdout.decode('utf-8'))
        time.sleep(0.5)
    return {}


# The column widths of PluginCenterColumns (COLUMN_MIN_WIDTH_DP, COLUMN_FLOOR_WIDTH_DP) and ColumnPolicy
# (WIDE_MIN_WIDTH_DP, STORED_MAX). zh-CN: PluginCenterColumns 与 ColumnPolicy 的列宽常量.
COLUMN_MIN_DP, COLUMN_FLOOR_DP, WIDE_MIN_DP, STORED_MAX = 320, 180, 600, 16
# The grid waits for its list to load at most this long, and takes it as loaded once its rows stay the same this long.
# zh-CN: grid 最多等待列表加载这么久, 各行保持不变这么久即视为加载完成.
LOAD_TIMEOUT_MS, LOADED_MS = 30000, 1000
# The activity of the home page, as p1.top_activity shows it. zh-CN: 主页的活动, 即 p1.top_activity 所显示的.
HOME_ACTIVITY = '/org.autojs.autojs.ui.main.MainActivity'


def setting_value(text):
    value = 0 if text == 'auto' else int(text)
    if not 0 <= value <= STORED_MAX:
        raise SystemExit('a column setting is auto or 1 - %d: %s' % (STORED_MAX, text))
    return value


def script_columns(width_dp, setting):
    """ColumnPolicy.columns of the plugin lists, computed apart from the app: a fixed [setting] is at most one column
    per COLUMN_FLOOR_DP (1 - STORED_MAX), automatic is one column per COLUMN_MIN_DP from WIDE_MIN_DP.
    zh-CN: 与应用分开计算的插件列表列数: 固定设置不超过每 COLUMN_FLOOR_DP 一列 (1 - STORED_MAX), 自动时宽度达到 WIDE_MIN_DP 起每
    COLUMN_MIN_DP 一列."""
    most = max(1, min(STORED_MAX, int(width_dp // COLUMN_FLOOR_DP))) if width_dp > 0 else 1
    if 1 <= setting <= STORED_MAX:
        return min(setting, most)
    return 1 if width_dp < WIDE_MIN_DP else max(1, min(most, int(width_dp // COLUMN_MIN_DP)))


def judge(grid, expect=None):
    cells = grid.get('cells') or []
    expected = expect if expect is not None else grid.get('expected')
    setting = (grid.get('settings') or [0, 0])[1 if grid.get('landscape') else 0]
    own = script_columns(grid.get('widthDp', 0) - grid.get('paddingDp', 0), setting)
    lefts = sorted({c['left'] for c in cells})
    by_row = {}
    for c in cells:
        by_row.setdefault(c['top'], []).append(c)
    rows_aligned = all(len({c['textTop'] for c in row}) == 1 and len({c['height'] for c in row}) == 1 for row in by_row.values())
    inner = {tuple(c['inner']) for c in cells if c.get('inner')}
    # A list width the columns do not divide evenly gives cells one pixel apart in width (800 / 801 px), and the two
    # cells on the right of a row follow the right edge: one pixel is rounding. zh-CN: 列表宽度不能被列数整除时单元格宽度差 1 px
    # (800 / 801 px), 行右侧的两格跟随右边缘: 1 px 属于取整.
    spread = max((max(v[i] for v in inner) - min(v[i] for v in inner) for i in range(3)), default=0) if inner else 0
    narrow = narrow_problems(cells)
    ok = bool(cells) and grid.get('columns') == expected and grid.get('expected') == own and len(lefts) == min(expected or 0, len(cells)) \
        and rows_aligned and spread <= 1 and not narrow
    grid['script'] = own
    return ok, lefts, by_row, inner, rows_aligned


def narrow_problems(cells):
    """Appendix A Q92 (T49): what each cell shows for its width. zh-CN: 附录 A Q92 (T49): 各单元格按宽度显示的内容."""
    problems = []
    for c in cells:
        if 'icon' not in c:
            continue
        where = 'position %s (%.0fdp)' % (c['position'], c['widthDp'])
        narrow = c['widthDp'] < NARROW_BELOW_DP
        # Below COMPACT_BELOW_DP the large icon gives way to a small one before the title (Q209, T111, T112).
        # zh-CN: 窄于 COMPACT_BELOW_DP 时大图标让位于标题前的小图标 (Q209, T111, T112).
        compact = c['widthDp'] < COMPACT_BELOW_DP
        if c['icon'] == compact:
            problems.append('%s: icon %s' % (where, 'shown' if c['icon'] else 'hidden'))
        if 'titleIcon' in c and c['titleIcon'] != compact:
            problems.append('%s: small icon before the title %s (T111)' % (where, 'shown' if c['titleIcon'] else 'hidden'))
        if c['main'] == narrow:
            problems.append('%s: main action cell %s' % (where, 'shown' if c['main'] else 'hidden'))
        if narrow and (c['updatableBadge'] or c['attention']):
            problems.append('%s: a badge shows in a narrow cell (the title stands for it)' % where)
        # T104: the state of a narrow cell is an icon at the end of its title (a plugin that is not installed: the download
        # or, while downloading, the ring; installed: the warning after enabling failed, which this script cannot tell
        # apart); no cell keeps the mark of Q95 before its version.
        # zh-CN: T104: 窄单元格的状态是标题末尾的图标 (未安装: 下载, 下载中为圆环; 已安装: 启用失败后的警告, 本脚本无法区分);
        # 任何单元格都不再有 Q95 那样在版本前的标记.
        if c['mark']:
            problems.append('%s: a mark before the version (replaced by the state icon of T104)' % where)
        if not narrow and c.get('stateIcon'):
            problems.append('%s: a state icon in a wide cell (T104)' % where)
        if narrow and c.get('installed') is False and not c.get('stateIcon'):
            problems.append('%s: state icon of a plugin that is not installed missing (T104)' % where)
        if not (c['version'] and c['author']):
            problems.append('%s: version or author line missing' % where)
        if c['updatable'] and not (c['linesEntry'] and (narrow or c['badgeEntry'])):
            problems.append('%s: the version lines (and the badge) do not offer the update' % where)
        if c['updatable'] and c['button'] != bool(c['buttonFits']):
            problems.append('%s: the Update button shows where it does not fit (or not where it does)' % where)
    return problems


def cmd_grid(args):
    source = GRID_JS.replace('%LOAD_TIMEOUT_MS%', str(LOAD_TIMEOUT_MS)).replace('%LOADED_MS%', str(LOADED_MS))
    grid = run_json(args, 'p9-grid', source, timeout=30.0 + LOAD_TIMEOUT_MS / 1000.0)
    if not grid.get('found'):
        return 0 if p1.report(False, 'P9 grid', 'no plugin list shown (%s)' % p1.top_activity(args.serial)) else 1
    print('  list loaded: %s after %.1f s (index loaded: %s)' % (grid.get('loaded'), grid.get('waitedMs', 0) / 1000.0, grid.get('indexLoaded')))
    if not grid.get('loaded'):
        return 0 if p1.report(False, 'P9 grid', 'the list did not finish loading within %d s' % (LOAD_TIMEOUT_MS // 1000)) else 1
    if grid.get('error'):
        print('  error: %s' % grid['error'])
    ok, lefts, by_row, inner, rows_aligned = judge(grid, args.expect)
    (args.work / 'p9-grid-last.json').write_text(json.dumps(grid, ensure_ascii=False, indent=1), encoding='utf-8')
    heights = [sorted({c['height'] for c in row})[0] for _, row in sorted(by_row.items())]
    cells = grid.get('cells') or []
    widths = sorted({round(c['widthDp']) for c in cells if 'widthDp' in c})
    narrow = [c for c in cells if c.get('widthDp', 999) < NARROW_BELOW_DP]
    print('  cells %s dp: %d narrow, icon / main action cell hidden in %d / %d of them, badges shown in %d; version / author '
          'shortened in %d / %d; with an update %d, Update button shown in %d, version lines as entry in %d, badge as entry in %d; '
          'state icons %d (not installed %d), marks before the version %d; title colors %s' % (
              widths, len(narrow), sum(1 for c in narrow if not c['icon']), sum(1 for c in narrow if not c['main']),
              sum(1 for c in narrow if c['updatableBadge'] or c['attention']),
              sum(1 for c in narrow if c['versionShort']), sum(1 for c in narrow if c['authorShort']),
              sum(1 for c in cells if c.get('updatable')), sum(1 for c in cells if c.get('updatable') and c.get('button')),
              sum(1 for c in cells if c.get('updatable') and c.get('linesEntry')),
              sum(1 for c in cells if c.get('updatable') and c.get('badgeEntry')),
              sum(1 for c in cells if c.get('stateIcon')), sum(1 for c in cells if c.get('installed') is False),
              sum(1 for c in cells if c.get('mark')),
              sorted({c.get('titleColor') for c in cells if c.get('titleColor')})))
    for problem in narrow_problems(cells):
        print('  Q92: %s' % problem)
    p1.report(ok, 'P9 grid', '%s %.0f x %.0f dp (%s, %s), settings portrait %s landscape %s; columns %s (spans %s, expected %s, script %s), shown at %d lefts %s; '
              'grid rows %d, row heights px %s, cells of a row start at one top: %s; "More" / main inside each cell %s%s' % (
                  grid.get('activity'), grid['widthDp'], grid['heightDp'], 'landscape' if grid['landscape'] else 'portrait',
                  'rtl' if grid.get('rtl') else 'ltr', grid['settings'][0] or 'auto', grid['settings'][1] or 'auto',
                  grid['columns'], grid['spanCount'], args.expect if args.expect is not None else grid['expected'], grid.get('script'),
                  len(lefts), lefts, len(by_row), heights[:6], rows_aligned, sorted(inner), '' if not grid.get('error') else ' (error)'))
    return 0 if ok else 1


def cmd_columns(args):
    portrait, landscape = (setting_value(v) for v in args.names[:2])
    result = run_json(args, 'p9-columns', COLUMNS_JS.replace('%PORTRAIT%', str(portrait)).replace('%LANDSCAPE%', str(landscape)))
    ok = result.get('settings') == [portrait, landscape]
    return 0 if p1.report(ok, 'columns', 'stored %s, list reloaded: %s' % (result.get('settings'), result.get('found'))) else 1


def cmd_size(args):
    if args.names[0] == 'reset':
        p1.adb(args.serial, 'shell', 'wm', 'size', 'reset')
        p1.adb(args.serial, 'shell', 'wm', 'density', 'reset')
    else:
        p1.adb(args.serial, 'shell', 'wm', 'size', args.names[0])
        p1.adb(args.serial, 'shell', 'wm', 'density', args.names[1])
    time.sleep(2)
    print('size: %s; density: %s' % (p1.shell(args.serial, 'wm size').strip().replace('\n', ', '), p1.shell(args.serial, 'wm density').strip().replace('\n', ', ')))
    return 0


def cmd_rotate(args):
    which = args.names[0]
    if which == 'auto':
        p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'accelerometer_rotation', '1')
    else:
        p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
        p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'user_rotation', '1' if which == 'land' else '0')
    time.sleep(3)
    print('rotation %s: user_rotation %s' % (which, p1.shell(args.serial, 'settings get system user_rotation').strip()))
    return 0


def cmd_tab(args):
    p1.start_host(args.serial)
    # At a tablet size the splash screen can take longer than the 4 s start_host waits; a script sent before the splash
    # opens the home page is covered by it and runs only with the next intent (docs/multi-column/ROADMAP.md P9.3).
    # zh-CN: 平板尺寸下启动画面可能超过 start_host 等待的 4 秒; 在它打开主页之前发出的脚本会被主页盖住, 要到下一个 intent 才运行 (P9.3).
    home = pc.wait_for(lambda: HOME_ACTIVITY in p1.top_activity(args.serial), 30)
    if not home:
        return 0 if p1.report(False, 'tab', 'the home page did not come to the front within 30 s (%s)' % p1.top_activity(args.serial)) else 1
    result = run_json(args, 'p9-tab', TAB_JS)
    return 0 if p1.report(bool(result.get('main')), 'tab', 'home page on the "Plugins" tab: %s' % result.get('main')) else 1


def cmd_wizard(args):
    result = run_json(args, 'p9-wizard', WIZARD_JS)
    time.sleep(6)
    return 0 if p1.report(bool(result.get('opened')), 'wizard', 'opened from %s: %s %s' % (result.get('activity'), result.get('opened'), result.get('error') or '')) else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--query', help='open: the search text')
    parser.add_argument('--expect', type=int, help='grid: the expected column count (default: what the settings give)')
    parser.add_argument('which', choices=['grid', 'shot', 'open', 'tab', 'columns', 'size', 'rotate', 'night', 'wizard'])
    parser.add_argument('names', nargs='*', metavar='ARG')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    args.away = 2.0
    if args.which not in ('grid', 'shot') and not args.serial.startswith('emulator-'):
        sys.exit('%s changes device settings or opens pages: meant for a temporary AVD (emulator-*)' % args.which)
    needed = {'shot': 1, 'columns': 2, 'size': 1, 'rotate': 1, 'night': 1}.get(args.which, 0)
    if len(args.names) < needed or (args.which == 'size' and args.names[0] != 'reset' and len(args.names) < 2):
        sys.exit('missing arguments for %s' % args.which)
    if args.which == 'shot':
        return p8.cmd_shot(args)
    if args.which == 'open':
        return p8.cmd_open(args)
    if args.which == 'night':
        return p8.cmd_night(args)
    return globals()['cmd_' + args.which](args)


if __name__ == '__main__':
    sys.exit(main())
