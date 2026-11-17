"""Device checks for plugin-center P16 (three pages of a plugin): the copy menu and the "Copy code" dialog of the usage
instruction page (D35, T57), the classic release history page in plugin mode opened by a package name (T54, T55) and
the "About plugin and developer" page (D34, T56).

Usage: py -3.12 -I -u tools/plugin-center/p16_pages_check.py -s SERIAL --work DIR COMMAND [ARG ...]

The pages are not wired into the plugin settings page yet (P17), so the steps open them through a script in the host
(RunIntentActivity) and read their views the same way. Only for a temporary AVD (-s emulator-*): the steps open pages,
change the network, the theme and the system language.

  install-host APK              installs the debug host (install -r -d) and starts it
  open instruction|history|about PACKAGE TITLE [--source OFFICIAL|THIRD_PARTY] [--hard-coded FILE]
                                opens the page of PACKAGE ("history" with only the package name, T55; "--hard-coded" is the
                                usage instruction of a package that is not installed)
  open own-history              the release history of AutoJs6 itself (its title has no plugin name)
  menu [open]                   the three items of the instruction page's menu: title and enabled ("open" also shows the
                                overflow menu, for screenshots)
  copy content|markdown|code    copies through the menu of the shown instruction page ("code" ticks every block and
                                presses "Copy") and checks the clipboard: the text without Markdown marks, the Markdown as
                                loaded, the fenced blocks joined with two line breaks
  code-dialog [none|invert]     opens the "Copy code" dialog (for screenshots); "none" / "invert" applies the option of
                                its menu; prints the rows and the state of "Copy"
  history                       the shown release history page: title, subtitle, versions (PASS when no version repeats)
  about                         the shown about page: name, version, package, developers, function buttons
  about-click TEXT              clicks the function button TEXT of the shown about page and prints the resumed activity
  third-party on|off            the "Third-party plugins" source of Plugin Center, and fetches the index again
  net on|off                    Wi-Fi and mobile data of the AVD
  night yes|no                  dark or light mode of the system (the host follows the system by default)
  locale TAG                    the system language (e.g. zh-CN, en-US); restarts the framework of the AVD (needs adb root)
  back                          the back key
  shot NAME                     screenshot WORK/NAME.png

zh-CN: plugin-center P16 (插件的三个子页面) 设备检查: 使用说明页的复制菜单与 "复制代码" 对话框 (D35, T57), 按包名打开的经典发行历史页插件模式 (T54, T55),
"关于插件与开发者" 页 (D34, T56). 页面尚未接入插件设置页 (P17), 因此经宿主内的脚本 (RunIntentActivity) 打开并读取视图. 只用于会话自建的临时 AVD
(会打开页面, 改网络, 主题与系统语言).
"""

import argparse
import importlib.util
import json
import pathlib
import re
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location('p1', HERE.parent / 'feedback-680' / 'p1_device_check.py')
p1 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p1)
p1.DEVICE_DIR = '/sdcard/Download/aj6-pc3-p16'
p1.TMP = '/data/local/tmp/aj6-pc3-p16.tmp'

PREFIX = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
function id(name) { return ctx.getResources().getIdentifier(name, 'id', ctx.getPackageName()); }
function cls(name) { return ctx.getClassLoader().loadClass(name); }
function current(name) {
    for (var i = 0; i < 100; i++) {
        var a = runtime.app.getCurrentActivity();
        // Skips an instance already closed (the back key, a recreation): the host may still name it the current one.
        if (a != null && !a.isDestroyed() && !a.isFinishing() && (name == null || String(a.getClass().getSimpleName()) == name)) return a;
        sleep(100);
    }
    return null;
}
function onUi(act, fn) {
    var box = { value: null, error: null };
    var latch = new java.util.concurrent.CountDownLatch(1);
    act.runOnUiThread(new java.lang.Runnable({ run: function () {
        try { box.value = fn(); } catch (e) { box.error = String(e); } finally { latch.countDown(); }
    } }));
    latch.await(10, java.util.concurrent.TimeUnit.SECONDS);
    if (box.error != null) throw new Error(box.error);
    return box.value;
}
function field(obj, name) {
    var f = obj.getClass().getDeclaredField(name);
    f.setAccessible(true);
    return f.get(obj);
}
// A boolean field comes back as a java.lang.Boolean object, which is always truthy in the script.
function flag(obj, name) { return String(field(obj, name)) == 'true'; }
function clip() {
    var cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
    var c = cm.getPrimaryClip();
    return c == null || c.getItemCount() == 0 ? null : String(c.getItemAt(0).coerceToText(ctx));
}
function write(result) {
    var out = new java.io.FileOutputStream('%OUT%');
    out.write(new java.lang.String(JSON.stringify(result)).getBytes('UTF-8'));
    out.close();
}
var result = {};
"""

OPEN_JS = PREFIX + """
var kind = '%KIND%', pkg = '%PKG%', title = '%TITLE%', source = '%SOURCE%', hard = %HARD%;
var names = {
    instruction: 'org.autojs.autojs.core.plugin.center.PluginInstructionActivity',
    about: 'org.autojs.autojs.core.plugin.center.PluginAboutActivity',
    history: 'org.autojs.autojs.ui.settings.DisplayReleaseHistoryActivity',
    'own-history': 'org.autojs.autojs.ui.settings.DisplayReleaseHistoryActivity',
};
var intent = new android.content.Intent(ctx, cls(names[kind]));
intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
if (kind == 'history') {
    intent.putExtra('org.autojs.autojs.ui.settings.extra.PLUGIN_PACKAGE_NAME', pkg);
    intent.putExtra('org.autojs.autojs.ui.settings.extra.PLUGIN_TITLE', title);
    intent.putExtra('org.autojs.autojs.ui.settings.extra.PLUGIN_SOURCE', source);
} else if (kind != 'own-history') {
    intent.putExtra('extra_package_name', pkg);
    intent.putExtra('extra_title', title);
    intent.putExtra('extra_source', source);
    if (hard != null) intent.putExtra('extra_instruction_hard_coded', hard);
}
ctx.startActivity(intent);
var act = current(String(names[kind].split('.').pop()));
result.activity = act != null ? String(act.getClass().getSimpleName()) : null;
write(result);
"""

MENU_JS = PREFIX + """
var act = current('PluginInstructionActivity');
for (var i = 0; i < 50 && !flag(act, 'contentLoaded'); i++) sleep(100);
sleep(300);
result.items = onUi(act, function () {
    var menu = act.findViewById(id('toolbar')).getMenu();
    var items = [];
    for (var i = 0; i < menu.size(); i++) {
        var it = menu.getItem(i);
        items.push({ title: String(it.getTitle()), enabled: it.isEnabled(), visible: it.isVisible(), action: it.getShowAsAction ? null : null });
    }
    return items;
});
result.blocks = field(act, 'codeBlocks').size();
if (%OPEN%) onUi(act, function () { return act.findViewById(id('toolbar')).showOverflowMenu(); });
write(result);
"""

COPY_JS = PREFIX + """
var kind = '%KIND%';
var act = current('PluginInstructionActivity');
for (var i = 0; i < 50 && !flag(act, 'contentLoaded'); i++) sleep(100);
sleep(1500); // the page renders before its text can be read. zh-CN: 页面渲染后才能读取文本.
var ids = { content: 'action_copy_content', markdown: 'action_copy_markdown', code: 'action_copy_code' };
var marker = 'p16-clipboard-marker-' + Date.now();
ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE).setPrimaryClip(android.content.ClipData.newPlainText('p16', marker));
onUi(act, function () {
    var item = act.findViewById(id('toolbar')).getMenu().findItem(id(ids[kind]));
    return act.onOptionsItemSelected(item);
});
sleep(1200);
if (kind == 'code') {
    var dialog = null;
    for (var i = 0; i < 30 && dialog == null; i++) {
        var views = Packages.android.view.inspector.WindowInspector.getGlobalWindowViews();
        for (var j = 0; j < views.size(); j++) {
            var v = views.get(j);
            var b = v.findViewById(ctx.getResources().getIdentifier('md_buttonDefaultPositive', 'id', ctx.getPackageName()));
            if (b != null && b.isShown()) dialog = b;
        }
        if (dialog == null) sleep(100);
    }
    result.dialog = dialog != null;
    if (dialog != null) {
        onUi(act, function () { return dialog.performClick(); });
        sleep(800);
    }
}
var markdown = String(field(act, 'markdownContent'));
var blocks = org.autojs.autojs.core.plugin.center.PluginInstructionCodeBlocks.INSTANCE.extract(markdown);
result.markdown = markdown;
result.expectedCode = String(org.autojs.autojs.core.plugin.center.PluginInstructionCodeBlocks.INSTANCE.join(blocks));
result.blocks = blocks.size();
var got = clip();
result.clipboard = got == marker ? null : got;
write(result);
"""

DIALOG_JS = PREFIX + """
var option = '%OPTION%';
var act = current('PluginInstructionActivity');
for (var i = 0; i < 50 && !flag(act, 'contentLoaded'); i++) sleep(100);
sleep(500);
var shown = runtime.app.getCurrentActivity();
var dialog = null;
function findDialog() {
    var views = Packages.android.view.inspector.WindowInspector.getGlobalWindowViews();
    for (var j = 0; j < views.size(); j++) {
        var v = views.get(j);
        var list = v.findViewById(ctx.getResources().getIdentifier('md_contentRecyclerView', 'id', ctx.getPackageName()));
        if (list != null && list.isShown()) return v;
    }
    return null;
}
dialog = findDialog();
if (dialog == null) {
    onUi(act, function () {
        var item = act.findViewById(id('toolbar')).getMenu().findItem(id('action_copy_code'));
        return act.onOptionsItemSelected(item);
    });
    for (var i = 0; i < 30 && dialog == null; i++) { sleep(100); dialog = findDialog(); }
}
result.dialog = dialog != null;
if (dialog != null) {
    var list = dialog.findViewById(ctx.getResources().getIdentifier('md_contentRecyclerView', 'id', ctx.getPackageName()));
    var adapter = list.getAdapter();
    if (option == 'none') onUi(act, function () { adapter.clearSelection(); return true; });
    if (option == 'invert') onUi(act, function () { adapter.invertSelection(); return true; });
    sleep(400);
    result.rows = onUi(act, function () {
        var rows = [];
        for (var i = 0; i < list.getChildCount(); i++) {
            var row = list.getChildAt(i);
            rows.push({
                first: String(row.findViewById(id('code_block_first_line')).getText()),
                summary: String(row.findViewById(id('code_block_summary')).getText()),
                checked: row.findViewById(id('code_block_checkbox')).isChecked(),
                lines: row.findViewById(id('code_block_first_line')).getLineCount() + row.findViewById(id('code_block_summary')).getLineCount(),
            });
        }
        return rows;
    });
    result.count = adapter.getItemCount();
    var positive = dialog.findViewById(ctx.getResources().getIdentifier('md_buttonDefaultPositive', 'id', ctx.getPackageName()));
    result.copyEnabled = positive.isEnabled();
    result.listHeight = list.getHeight();
    result.listScrollable = list.canScrollVertically(1) || list.canScrollVertically(-1);
}
write(result);
"""

HISTORY_JS = PREFIX + """
var act = current('DisplayReleaseHistoryActivity');
var deadline = Date.now() + %WAIT% * 1000;
while (Date.now() < deadline && !flag(act, 'mAllDataHandled')) sleep(200);
result.done = flag(act, 'mAllDataHandled');
result.state = onUi(act, function () {
    var tb = act.findViewById(id('toolbar'));
    var adapter = field(act, 'mAdapter');
    var data = field(adapter, 'mData');
    var versions = [], dates = [];
    for (var i = 0; i < data.size(); i++) { versions.push(String(data.get(i).getVersion())); dates.push(String(data.get(i).getDate())); }
    var loading = act.findViewById(id('loading_container'));
    return {
        title: String(tb.getTitle()), subtitle: tb.getSubtitle() == null ? null : String(tb.getSubtitle()),
        versions: versions, dates: dates,
        loadingShown: loading.getVisibility() == 0, loadingText: String(act.findViewById(id('loading_text')).getText()),
    };
});
write(result);
"""

ABOUT_JS = PREFIX + """
var act = current('PluginAboutActivity');
for (var i = 0; i < 80 && field(act, 'info') == null; i++) sleep(100);
sleep(500);
result.state = onUi(act, function () {
    var tb = act.findViewById(id('toolbar'));
    function text(name) { var v = act.findViewById(id(name)); return v == null ? null : { text: String(v.getText()), shown: v.isShown() }; }
    var devs = [], dl = act.findViewById(id('developers'));
    for (var i = 0; i < dl.getChildCount(); i++) {
        var row = dl.getChildAt(i);
        devs.push({
            name: String(row.findViewById(id('name')).getText()), role: String(row.findViewById(id('role')).getText()),
            link: row.findViewById(id('open_profile')).isShown(),
            avatar: row.findViewById(id('avatar_image')).isShown() ? 'image' : String(row.findViewById(id('avatar_letter')).getText()),
        });
    }
    var buttons = [], bl = act.findViewById(id('function_buttons'));
    for (var i = 0; i < bl.getChildCount(); i++) {
        var b = bl.getChildAt(i);
        buttons.push({ text: String(b.findViewById(id('function_text')).getText()), alpha: b.getAlpha(), width: b.getWidth() });
    }
    var content = act.findViewById(id('content'));
    return {
        title: String(tb.getTitle()), name: text('title'), version: text('version'), packageName: text('package_name'),
        developers: devs, buttons: buttons, developersWidth: dl.getWidth(), contentWidth: content.getWidth(),
        density: ctx.getResources().getDisplayMetrics().density,
    };
});
write(result);
"""

ABOUT_CLICK_JS = PREFIX + """
var act = current('PluginAboutActivity');
for (var i = 0; i < 80 && field(act, 'info') == null; i++) sleep(100);
sleep(300);
result.clicked = onUi(act, function () {
    var bl = act.findViewById(id('function_buttons'));
    for (var i = 0; i < bl.getChildCount(); i++) {
        var b = bl.getChildAt(i);
        if (String(b.findViewById(id('function_text')).getText()) == '%TEXT%') { b.performClick(); return true; }
    }
    return false;
});
write(result);
"""

THIRD_PARTY_JS = PREFIX + """
var on = %ON%;
var key = org.autojs.autojs.core.pref.keys.PluginCenterKeys.PLUGIN_CENTER_SHOW_THIRD_PARTY_PLUGINS;
key.set(java.lang.Boolean.valueOf(on), true);
var sources = org.autojs.autojs.core.plugin.center.PluginOnlineSettingsStore.INSTANCE.selectedSources();
var repo = new org.autojs.autojs.core.plugin.center.PluginIndexRepository();
var block = new Packages.kotlin.jvm.functions.Function2({ invoke: function (scope, cont) {
    return repo.fetchOnlineIndex(ctx, true, sources, null, cont);
} });
var entries = Packages.kotlinx.coroutines.BuildersKt.runBlocking(Packages.kotlin.coroutines.EmptyCoroutineContext.INSTANCE, block);
result.sources = String(sources);
result.entries = entries.size();
var counts = {};
for (var i = 0; i < entries.size(); i++) { var s = String(entries.get(i).getSource()); counts[s] = (counts[s] || 0) + 1; }
result.counts = counts;
write(result);
"""


def run_json(args, name, source, timeout=40.0):
    out = p1.DEVICE_DIR + '/' + name + '.json'
    p1.adb(args.serial, 'shell', 'rm', '-f', out)
    p1.run_js(args.serial, args.work, name + '.js', source.replace('%OUT%', out))
    deadline = time.time() + timeout
    while time.time() < deadline:
        got = p1.adb(args.serial, 'shell', 'cat', out)
        if got.returncode == 0 and got.stdout.strip():
            return json.loads(got.stdout.decode('utf-8'))
        time.sleep(0.5)
    sys.exit('%s gave no result in %d s' % (name, timeout))


def js_text(value):
    return json.dumps(value, ensure_ascii=True).replace("'", "\\u0027")


def cmd_open(args):
    kind = args.names[0]
    hard = pathlib.Path(args.hard_coded).read_text(encoding='utf-8') if args.hard_coded else None
    pkg = args.names[1] if len(args.names) > 1 else ''
    title = args.names[2] if len(args.names) > 2 else pkg
    source = (OPEN_JS.replace('%KIND%', kind).replace('%PKG%', pkg).replace('%TITLE%', title.replace("'", ' '))
              .replace('%SOURCE%', args.source).replace('%HARD%', js_text(hard) if hard is not None else 'null'))
    result = run_json(args, 'p16-open', source)
    return 0 if p1.report(result.get('activity') is not None, 'open %s' % kind, str(result.get('activity'))) else 1


def cmd_menu(args):
    result = run_json(args, 'p16-menu', MENU_JS.replace('%OPEN%', 'true' if args.names[:1] == ['open'] else 'false'))
    for item in result['items']:
        print('  %-24s enabled=%s visible=%s' % (item['title'], item['enabled'], item['visible']))
    print('code blocks: %d' % result['blocks'])
    return 0


MARKDOWN_MARKS = [re.compile(p, re.M) for p in (r'```', r'^\s{0,3}#{1,6}\s', r'\*\*[^*\n]+\*\*', r'\]\(https?://', r'^\s*[-*+]\s+`')]


def cmd_copy(args):
    kind = args.names[0]
    result = run_json(args, 'p16-copy-' + kind, COPY_JS.replace('%KIND%', kind), timeout=60)
    got = result.get('clipboard')
    if got is None:
        return 0 if p1.report(False, 'copy %s' % kind, 'the clipboard did not change') else 1
    if kind == 'content':
        marks = [m.pattern for m in MARKDOWN_MARKS if m.search(got)]
        ok = bool(got.strip()) and not marks and got.strip() != result['markdown'].strip()
        detail = 'chars=%d lines=%d markdown-marks=%s (markdown chars=%d)' % (len(got), got.count('\n') + 1, marks, len(result['markdown']))
    elif kind == 'markdown':
        ok = got == result['markdown']
        detail = 'chars=%d equal-to-markdown=%s' % (len(got), ok)
    else:
        ok = result.get('dialog') and got == result['expectedCode']
        detail = 'dialog=%s blocks=%d chars=%d separators=%d equal-to-joined-blocks=%s' % (
            result.get('dialog'), result['blocks'], len(got), got.count('\n\n'), got == result['expectedCode'])
    (args.work / ('copy-%s.txt' % kind)).write_text(got, encoding='utf-8')
    return 0 if p1.report(ok, 'copy %s' % kind, detail) else 1


def cmd_code_dialog(args):
    option = args.names[0] if args.names else ''
    result = run_json(args, 'p16-dialog', DIALOG_JS.replace('%OPTION%', option))
    if not result.get('dialog'):
        return 0 if p1.report(False, 'code-dialog', 'no dialog') else 1
    for row in result['rows']:
        print('  [%s] %-40s | %s (lines=%d)' % ('x' if row['checked'] else ' ', row['first'][:40], row['summary'], row['lines']))
    ok = all(row['lines'] <= 2 for row in result['rows'])
    return 0 if p1.report(ok, 'code-dialog %s' % option, 'rows=%d shown=%d copy-enabled=%s scrollable=%s' % (
        result['count'], len(result['rows']), result['copyEnabled'], result['listScrollable'])) else 1


def cmd_history(args):
    result = run_json(args, 'p16-history', HISTORY_JS.replace('%WAIT%', str(args.wait)), timeout=args.wait + 20)
    s = result['state']
    versions = s['versions']
    repeats = sorted({v for v in versions if versions.count(v) > 1})
    print('title=%r subtitle=%r done=%s loading=%s %r' % (s['title'], s['subtitle'], result['done'], s['loadingShown'], s['loadingText']))
    print('versions (%d): %s' % (len(versions), ', '.join('%s %s' % (v, d) for v, d in zip(versions[:12], s['dates'][:12]))))
    return 0 if p1.report(not repeats, 'history', 'versions=%d repeats=%s' % (len(versions), repeats)) else 1


def cmd_about(args):
    s = run_json(args, 'p16-about', ABOUT_JS)['state']
    print('title=%r name=%r version=%r package=%r' % (s['title'], s['name'], s['version'], s['packageName']))
    for d in s['developers']:
        print('  developer %r role=%r avatar=%r link=%s' % (d['name'], d['role'], d['avatar'], d['link']))
    for b in s['buttons']:
        print('  button %r alpha=%.2f width=%dpx' % (b['text'], b['alpha'], b['width']))
    print('developers width=%.0fdp content width=%.0fdp' % (s['developersWidth'] / s['density'], s['contentWidth'] / s['density']))
    return 0


def cmd_about_click(args):
    text = args.names[0]
    result = run_json(args, 'p16-about-click', ABOUT_CLICK_JS.replace('%TEXT%', text.replace("'", ' ')))
    time.sleep(2)
    return 0 if p1.report(result.get('clicked'), 'about-click %s' % text, 'top=%s' % p1.top_activity(args.serial)) else 1


def cmd_third_party(args):
    on = args.names[0] == 'on'
    result = run_json(args, 'p16-third-party', THIRD_PARTY_JS.replace('%ON%', 'true' if on else 'false'), timeout=120)
    print('sources=%s entries=%s counts=%s' % (result['sources'], result['entries'], result['counts']))
    return 0


def cmd_net(args):
    state = 'enable' if args.names[0] == 'on' else 'disable'
    p1.adb(args.serial, 'shell', 'svc', 'wifi', state)
    p1.adb(args.serial, 'shell', 'svc', 'data', state)
    time.sleep(3)
    print('net %s: wifi_on=%s' % (args.names[0], p1.shell(args.serial, 'settings get global wifi_on').strip()))
    return 0


def cmd_night(args):
    p1.adb(args.serial, 'shell', 'cmd', 'uimode', 'night', args.names[0])
    print('night %s: %s' % (args.names[0], p1.shell(args.serial, 'cmd uimode night').strip()))
    return 0


def cmd_locale(args):
    tag = args.names[0]
    p1.adb(args.serial, 'root')
    time.sleep(2)
    p1.adb(args.serial, 'wait-for-device')
    p1.adb(args.serial, 'shell', 'setprop', 'persist.sys.locale', tag)
    p1.adb(args.serial, 'shell', 'setprop', 'ctl.restart', 'zygote')
    deadline = time.time() + 120
    time.sleep(8)
    while time.time() < deadline and p1.shell(args.serial, 'getprop sys.boot_completed').strip() != '1':
        time.sleep(2)
    time.sleep(6)
    print('locale %s: persist.sys.locale=%s' % (tag, p1.shell(args.serial, 'getprop persist.sys.locale').strip()))
    return 0


def cmd_back(args):
    p1.adb(args.serial, 'shell', 'input', 'keyevent', 'KEYCODE_BACK')
    time.sleep(0.8)
    return 0


def cmd_shot(args):
    p1.shot(args.serial, args.work, args.names[0])
    return 0


def cmd_install_host(args):
    args.apk = pathlib.Path(args.names[0])
    return p1.cmd_install_host(args)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', required=True, type=pathlib.Path)
    parser.add_argument('--source', default='OFFICIAL', choices=['OFFICIAL', 'THIRD_PARTY'])
    parser.add_argument('--hard-coded')
    parser.add_argument('--wait', type=int, default=30, help='seconds the release history may take to load')
    parser.add_argument('which', choices=['install-host', 'open', 'menu', 'copy', 'code-dialog', 'history', 'about', 'about-click', 'third-party',
                                          'net', 'night', 'locale', 'back', 'shot'])
    parser.add_argument('names', nargs='*')
    args = parser.parse_args()
    if not args.serial.startswith('emulator-'):
        sys.exit('p16_pages_check.py opens pages and changes settings: only for a temporary AVD (emulator-*)')
    args.work.mkdir(parents=True, exist_ok=True)
    handler = {
        'install-host': cmd_install_host, 'open': cmd_open, 'menu': cmd_menu, 'copy': cmd_copy, 'code-dialog': cmd_code_dialog,
        'history': cmd_history, 'about': cmd_about, 'about-click': cmd_about_click, 'third-party': cmd_third_party, 'net': cmd_net, 'night': cmd_night,
        'locale': cmd_locale, 'back': cmd_back, 'shot': cmd_shot,
    }[args.which]
    sys.exit(handler(args))


if __name__ == '__main__':
    main()
