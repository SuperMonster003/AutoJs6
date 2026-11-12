"""feedback-680 P15.2 check: multi-select on the log page.

Usage:
  py -3.12 -I tools/feedback-680/p15_multiselect_check.py SERIAL [--big 4096] [--chars 1000] [--shot PNG] [--label TEXT]

Starts a helper script in the host (through RunIntentActivity) that keeps running in the background and answers
commands written to a file of the app: it fills the global console, reports where entries and the multi-select menu
items are on the screen, the multi-select state and the clipboard. The checks tap and long-press with adb input; the
double tap is two input taps started together (one after the other they are too slow, and injecting from the app
needs INJECT_EVENTS).

  link_normal     a tap on the Memory diagnostics path opens that page (multi-select off)
  long_press_link a long press on that link starts multi-select with that entry selected and opens nothing
  tap_toggle      taps select two more entries; the title shows the count
  tap_link_multi  a tap on the link during multi-select deselects that entry and opens nothing
  new_logs        entries printed during multi-select keep the selection and the scroll position
  copy            "Copy" ends multi-select and puts the selected entries, oldest first, on the clipboard
  back_exits      Back ends multi-select and stays on the log page
  share           "Share" opens the system share sheet
  double_tap      a double tap selects a word inside one entry without starting multi-select
  select_all_big  with BIG long entries, "Select all" + "Copy" stays within the clipboard budget and the host survives

Needs a debuggable host with P15.2 (run-as). Installs nothing; removes its files from the app at the end.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import devplugin_project_run as dev  # noqa: E402

PKG = dev.PKG
LOG_ACTIVITY = f'{PKG}/org.autojs.autojs.ui.log.LogActivity'
DIR = f'/data/user/0/{PKG}/files'
HELPER_SCRIPT = 'files/f680-p15-ms.js'
CMD_FILE = 'files/f680-p15-ms-cmd.json'
CMD_TMP = 'files/f680-p15-ms-cmd.tmp'
RES_FILE = 'files/f680-p15-ms-res.json'
BUDGET = 256 * 1024

HELPER = r"""
let gc = org.autojs.autojs.AutoJs.Companion.getInstance().getGlobalConsole();
let mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
let DIR = '%DIR%';
let MARKER = 'p15-ms-marker-%MARK%';
function onMain(fn) {
    let box = { done: false, value: null, error: null };
    mainHandler.post(new java.lang.Runnable({ run() {
        try { box.value = fn(); } catch (e) { box.error = String(e); }
        box.done = true;
    } }));
    let until = Date.now() + 60000;
    while (!box.done && Date.now() < until) sleep(20);
    return box;
}
function field(obj, name) {
    let c = obj.getClass();
    while (c != null) {
        try { let f = c.getDeclaredField(name); f.setAccessible(true); return f.get(obj); } catch (e) { /* superclass */ }
        c = c.getSuperclass();
    }
    return null;
}
function consoleView() { let ref = field(gc, 'mConsoleView'); return ref == null ? null : ref.get(); }
function entries(cv) { return field(cv, 'mLogEntries'); }
function activityOf(view) {
    let c = view.getContext();
    while (c != null && !(c instanceof android.app.Activity) && c instanceof android.content.ContextWrapper) c = c.getBaseContext();
    return c instanceof android.app.Activity ? c : null;
}
function diagnosticsPath(cv) { return String(org.autojs.autojs.ui.settings.memory.MemoryDiagnosticsEntry.path(cv.getContext())); }
function budgetOf(s) {
    let n = 0;
    for (let i = 0; i < s.length; i++) {
        let c = s.charCodeAt(i);
        if (c >= 0xD800 && c <= 0xDBFF && i + 1 < s.length) { n += 4; i++; } else if (c < 0x800) n += 2; else n += 3;
    }
    return n;
}
function state() {
    let cv = consoleView();
    if (cv == null) return { error: 'no console view' };
    let sel = cv.getSelectedEntries();
    let ids = [];
    for (let i = 0; i < sel.size(); i++) ids.push(sel.get(i).getId());
    let mode = field(cv, 'mMultiSelectMode');
    let title = mode == null || mode.getTitle() == null ? null : String(mode.getTitle());
    return { multi: !!cv.isMultiSelecting(), selected: ids, total: entries(cv).size(), title: title };
}
function pointAt(tv, offset, loc) {
    let layout = tv.getLayout();
    let line = layout.getLineForOffset(offset);
    let x = loc[0] + tv.getTotalPaddingLeft() - tv.getScrollX() + layout.getPrimaryHorizontal(offset);
    let y = loc[1] + tv.getTotalPaddingTop() - tv.getScrollY() + (layout.getLineTop(line) + layout.getLineBottom(line)) / 2;
    return [Math.round(x), Math.round(y)];
}
function coords() {
    let cv = consoleView();
    if (cv == null) return { error: 'no console view' };
    let rv = cv.findViewById(org.autojs.autojs6.R.id.log_list);
    let list = entries(cv);
    let path = diagnosticsPath(cv);
    let loc = java.lang.reflect.Array.newInstance(java.lang.Integer.TYPE, 2);
    rv.getLocationOnScreen(loc);
    let top = loc[1], bottom = loc[1] + rv.getHeight();
    let rows = [];
    for (let i = 0; i < rv.getChildCount(); i++) {
        let child = rv.getChildAt(i);
        let pos = rv.getChildAdapterPosition(child);
        if (pos < 0 || pos >= list.size()) continue;
        child.getLocationOnScreen(loc);
        let text = String(child.getText());
        let row = {
            pos: pos, id: list.get(pos).getId(), head: text.substring(0, 40),
            visible: loc[1] >= top && loc[1] + child.getHeight() <= bottom,
            top: loc[1], selection: !!child.hasSelection(),
        };
        let word = text.indexOf('filler');
        row.word = word >= 0 ? pointAt(child, word + 3, loc) : pointAt(child, 0, loc);
        let link = text.indexOf(path);
        if (link >= 0) row.link = pointAt(child, link + Math.floor(path.length / 2), loc);
        rows.push(row);
    }
    return { rows: rows, listTop: top, listBottom: bottom };
}
function findText(view, title) {
    if (view instanceof android.widget.TextView && String(view.getText()) == title && view.isShown()) return view;
    if (view instanceof android.view.ViewGroup) {
        for (let i = 0; i < view.getChildCount(); i++) {
            let found = findText(view.getChildAt(i), title);
            if (found != null) return found;
        }
    }
    return null;
}
function menu(name) {
    let cv = consoleView();
    let activity = activityOf(cv);
    let title = String(activity.getString(org.autojs.autojs6.R.string[name]));
    let view = findText(activity.getWindow().getDecorView(), title);
    if (view == null) return { error: 'menu item not shown: ' + title };
    let loc = java.lang.reflect.Array.newInstance(java.lang.Integer.TYPE, 2);
    view.getLocationOnScreen(loc);
    return { x: Math.round(loc[0] + view.getWidth() / 2), y: Math.round(loc[1] + view.getHeight() / 2), title: title };
}
function selection(id) {
    let cv = consoleView();
    let rv = cv.findViewById(org.autojs.autojs6.R.id.log_list);
    let list = entries(cv);
    for (let i = 0; i < rv.getChildCount(); i++) {
        let child = rv.getChildAt(i);
        let pos = rv.getChildAdapterPosition(child);
        if (pos < 0 || pos >= list.size() || list.get(pos).getId() != id) continue;
        let start = child.getSelectionStart(), end = child.getSelectionEnd();
        let text = start >= 0 && end > start ? String(child.getText().subSequence(start, end)) : '';
        return { hasSelection: !!child.hasSelection(), text: text };
    }
    return { error: 'entry not shown' };
}
function expected(ids) {
    let cv = consoleView();
    let list = entries(cv);
    let lines = [];
    for (let i = 0; i < list.size(); i++) {
        let entry = list.get(i);
        if (ids.indexOf(entry.getId()) >= 0) lines.push(String(gc.formatEntry(entry, true)));
    }
    return lines.join('\n');
}
function fill(count, chars, link) {
    onMain(() => gc.clear());
    sleep(300);
    let unit = 'p15 long entry abcdefghij 0123456789 ' + '中文日志' + ' 😀 ';
    let body = '';
    while (body.length < chars) body += unit;
    body = body.substring(0, chars);
    for (let i = 0; i < count; i++) gc.println(android.util.Log.DEBUG, 'p15ms#' + i + ' filler ' + body);
    if (link) {
        let path = onMain(() => diagnosticsPath(consoleView())).value || '';
        gc.println(android.util.Log.WARN, 'p15ms link: see ' + path + ' for details');
        for (let i = 0; i < 3; i++) gc.println(android.util.Log.DEBUG, 'p15ms tail#' + i + ' filler entry');
    }
    sleep(1000);
    return { count: gc.logEntries.size() };
}
function readClip(ids, tail) {
    let until = Date.now() + 30000;
    let clip = null;
    while (Date.now() < until) {
        clip = onMain(() => {
            let value = org.autojs.autojs.util.ClipboardUtils.getClip(gc.getContext());
            return value == null ? null : String(value);
        }).value;
        if (clip != null && clip !== MARKER) break;
        sleep(500);
    }
    if (clip == null) return { clipChars: -1 };
    if (clip === MARKER) return { isMarker: true };
    let result = { clipChars: clip.length, budget: budgetOf(clip), lines: clip.length == 0 ? 0 : clip.split('\n').length };
    if (ids) result.same = clip === onMain(() => expected(ids)).value;
    if (tail) {
        let all = String(gc.joinLogEntries(true));
        result.isTail = all.length >= clip.length && all.substring(all.length - clip.length) === clip;
        result.allChars = all.length;
    }
    return result;
}
function handle(cmd) {
    switch (cmd.op) {
        case 'state': return onMain(state).value;
        case 'coords': return onMain(coords).value;
        case 'menu': return onMain(() => menu(cmd.name)).value;
        case 'selection': return onMain(() => selection(cmd.id)).value;
        case 'fill': return fill(cmd.count, cmd.chars, cmd.link);
        case 'log':
            for (let i = 0; i < cmd.count; i++) gc.println(android.util.Log.INFO, 'p15ms new#' + i + ' filler during multi-select');
            sleep(800);
            return { done: true };
        case 'mark': return { error: onMain(() => org.autojs.autojs.util.ClipboardUtils.setClip(gc.getContext(), MARKER)).error };
        case 'read': return readClip(cmd.ids || null, !!cmd.tail);
        case 'quit': return { done: true };
    }
    return { error: 'unknown op ' + cmd.op };
}
let seq = 0;
let idleUntil = Date.now() + 15 * 60000;
while (Date.now() < idleUntil) {
    let file = new java.io.File(DIR + '/f680-p15-ms-cmd.json');
    if (file.exists()) {
        let cmd = null;
        try { cmd = JSON.parse(String(files.read(file.getPath()))); } catch (e) { cmd = null; }
        if (cmd != null && cmd.seq > seq) {
            seq = cmd.seq;
            let result;
            try { result = handle(cmd) || {}; } catch (e) { result = { error: String(e) }; }
            result.seq = seq;
            files.write(DIR + '/f680-p15-ms-res.tmp', JSON.stringify(result));
            new java.io.File(DIR + '/f680-p15-ms-res.tmp').renameTo(new java.io.File(DIR + '/f680-p15-ms-res.json'));
            idleUntil = Date.now() + 15 * 60000;
            if (cmd.op == 'quit') break;
        }
    }
    sleep(150);
}
"""


class Helper:
    def __init__(self, serial):
        self.serial = serial
        self.seq = 0

    def send(self, op, timeout=90, **kwargs):
        self.seq += 1
        payload = json.dumps(dict(op=op, seq=self.seq, **kwargs)).encode()
        dev.adb(self.serial, 'shell', f'run-as {PKG} sh -c "cat > {CMD_TMP} && mv {CMD_TMP} {CMD_FILE}"', stdin=payload, check=False)
        seq = self.seq

        def result():
            text = dev.shell(self.serial, f'run-as {PKG} cat {RES_FILE} 2>/dev/null').strip()
            try:
                value = json.loads(text) if text.startswith('{') else None
            except ValueError:
                return None
            return value if value and value.get('seq') == seq else None

        return dev.wait_for(result, timeout, 0.3) or {'error': f'no answer to {op}'}


def resumed(serial):
    out = dev.shell(serial, 'dumpsys activity activities')
    match = re.search(r'(?:topResumedActivity|mResumedActivity|ResumedActivity)[=:]\s*ActivityRecord\{\S+ \S+ ([^\s}]+)', out)
    return match.group(1) if match else ''


def on_log_page(serial):
    return resumed(serial).endswith('LogActivity')


def tap(serial, point):
    dev.shell(serial, f'input tap {point[0]} {point[1]}')
    time.sleep(0.8)


def long_press(serial, point):
    dev.shell(serial, f'input swipe {point[0]} {point[1]} {point[0]} {point[1]} 900')
    time.sleep(1)


def double_tap(serial, point):
    # Two input commands started together land within the double tap timeout; injecting from the app itself needs
    # INJECT_EVENTS on API 33.
    dev.shell(serial, f'input tap {point[0]} {point[1]} & sleep 0.05; input tap {point[0]} {point[1]}; wait')
    time.sleep(1)


def back(serial):
    dev.shell(serial, 'input keyevent KEYCODE_BACK')
    time.sleep(1)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--big', type=int, default=4096)
    parser.add_argument('--chars', type=int, default=1000)
    parser.add_argument('--shot', default='', help='save a screenshot after "Copy" in select_all_big')
    parser.add_argument('--label', default='')
    args = parser.parse_args()
    serial = args.serial
    match = re.search(r'versionCode=(\d+)', dev.shell(serial, f'dumpsys package {PKG}'))
    print(f"device {serial}: API {dev.shell(serial, 'getprop ro.build.version.sdk').strip()}, "
          f"host versionCode {match.group(1) if match else '?'} {args.label}".rstrip())
    script = HELPER.replace('%DIR%', DIR).replace('%MARK%', str(int(time.time())))
    dev.adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {HELPER_SCRIPT}"', stdin=script.encode(), check=False)
    dev.shell(serial, f'run-as {PKG} rm -f {CMD_FILE} {RES_FILE}')
    helper = Helper(serial)
    results = []

    def check(name, ok, detail):
        results.append(ok)
        print(f"{name}: {'PASS' if ok else 'FAIL'}, {detail}")

    def ensure_log_page():
        if not on_log_page(serial):
            dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
            time.sleep(1.5)

    def row_of(rows, predicate, skip=()):
        for row in reversed(rows):
            if row['visible'] and predicate(row) and row['id'] not in skip:
                return row
        return None

    def top_filler(rows):
        # Rows near the bottom can sit under the clipboard overlay that API 33+ shows for a few seconds after a copy.
        for row in rows:
            if row['visible'] and 'filler' in row['head']:
                return row
        return None

    try:
        dev.shell(serial, f'am force-stop {PKG}')
        # The log page brings the host to the front without the main page, which asks for storage permissions on a
        # fresh device; Home only moves such a dialog left over from earlier out of the way.
        dev.shell(serial, 'input keyevent KEYCODE_HOME')
        dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
        time.sleep(2)
        dev.shell(serial, f'am start -n {dev.RUN_INTENT} -e path /data/user/0/{PKG}/{HELPER_SCRIPT}')
        time.sleep(2)
        dev.shell(serial, f'am start -W -n {LOG_ACTIVITY}')
        time.sleep(2)
        pid = dev.shell(serial, f'pidof {PKG}').strip()
        filled = helper.send('fill', count=40, chars=60, link=True)
        time.sleep(1)
        ensure_log_page()
        # A slower device may still be scrolling to the newest entries.
        until = time.time() + 8
        while True:
            layout = helper.send('coords')
            rows = layout.get('rows', [])
            link_row = row_of(rows, lambda r: 'link' in r)
            if link_row or time.time() > until:
                break
            time.sleep(0.5)
        if not link_row:
            print(f"setup: FAIL, link entry not visible ({filled}, {layout.get('error')})")
            return 1
        print(f"setup: {filled.get('count')} entries, {sum(1 for r in rows if r['visible'])} fully visible")

        # link_normal
        tap(serial, link_row['link'])
        time.sleep(1.5)
        top = resumed(serial)
        check('link_normal', top.endswith('MemoryDiagnosticsActivity'), f'resumed {top.split("/")[-1]}')
        if not on_log_page(serial):
            back(serial)
            ensure_log_page()

        # long_press_link
        rows = helper.send('coords').get('rows', [])
        link_row = row_of(rows, lambda r: 'link' in r)
        long_press(serial, link_row['link'])
        st = helper.send('state')
        top = resumed(serial)
        check('long_press_link', st.get('multi') and st.get('selected') == [link_row['id']] and top.endswith('LogActivity'),
              f"multi {st.get('multi')}, selected {len(st.get('selected', []))}, title '{st.get('title')}', resumed {top.split('/')[-1]}")

        # tap_toggle
        a = row_of(rows, lambda r: 'filler' in r['head'] and 'link' not in r, skip=(link_row['id'],))
        b = row_of(rows, lambda r: 'filler' in r['head'] and 'link' not in r, skip=(link_row['id'], a['id']))
        tap(serial, a['word'])
        tap(serial, b['word'])
        st = helper.send('state')
        want = sorted([link_row['id'], a['id'], b['id']])
        check('tap_toggle', st.get('multi') and sorted(st.get('selected', [])) == want and '3' in (st.get('title') or ''),
              f"selected {len(st.get('selected', []))}, title '{st.get('title')}'")

        # tap_link_multi
        tap(serial, link_row['link'])
        time.sleep(1)
        st = helper.send('state')
        top = resumed(serial)
        check('tap_link_multi', st.get('multi') and sorted(st.get('selected', [])) == sorted([a['id'], b['id']])
              and top.endswith('LogActivity'), f"selected {len(st.get('selected', []))}, resumed {top.split('/')[-1]}")

        # new_logs
        before = {r['id']: r['top'] for r in helper.send('coords').get('rows', [])}
        helper.send('log', count=10)
        st = helper.send('state')
        after = {r['id']: r['top'] for r in helper.send('coords').get('rows', [])}
        kept = [i for i in (a['id'], b['id']) if i in before and i in after and before[i] == after[i]]
        check('new_logs', st.get('multi') and sorted(st.get('selected', [])) == sorted([a['id'], b['id']]) and len(kept) == 2,
              f"total {st.get('total')}, selected {len(st.get('selected', []))}, positions kept {len(kept)} / 2")

        # copy
        helper.send('mark')
        item = helper.send('menu', name='text_copy')
        if 'x' in item:
            tap(serial, (item['x'], item['y']))
        time.sleep(2)
        st = helper.send('state')
        clip = helper.send('read', ids=[a['id'], b['id']])
        check('copy', 'x' in item and not st.get('multi') and clip.get('same') and clip.get('lines') == 2,
              f"menu '{item.get('title') or item.get('error')}', multi {st.get('multi')}, clip {clip.get('clipChars')} chars / "
              f"{clip.get('lines')} lines, same as selection {clip.get('same')}")
        ensure_log_page()

        # back_exits
        rows = helper.send('coords').get('rows', [])
        c = top_filler(rows)
        long_press(serial, c['word'])
        entered = helper.send('state').get('multi')
        back(serial)
        st = helper.send('state')
        top = resumed(serial)
        check('back_exits', entered and not st.get('multi') and top.endswith('LogActivity'),
              f"entered {entered}, multi after Back {st.get('multi')}, resumed {top.split('/')[-1]}")
        ensure_log_page()

        # share
        rows = helper.send('coords').get('rows', [])
        c = top_filler(rows)
        long_press(serial, c['word'])
        entered = helper.send('state').get('multi')
        item = helper.send('menu', name='text_share')
        if 'x' in item:
            tap(serial, (item['x'], item['y']))
        top = ''
        for _ in range(10):
            time.sleep(1)
            top = resumed(serial)
            if re.search(r'Chooser|Resolver|intentresolver', top):
                break
        st = helper.send('state')
        check('share', entered and 'x' in item and re.search(r'Chooser|Resolver|intentresolver', top) is not None
              and not st.get('multi'),
              f"entered {entered}, menu '{item.get('title') or item.get('error')}', resumed {top.split('/')[-1]}")
        for _ in range(3):
            if on_log_page(serial):
                break
            back(serial)
        ensure_log_page()

        # double_tap
        rows = helper.send('coords').get('rows', [])
        c = row_of(rows, lambda r: 'filler' in r['head'])
        sel = {}
        for _ in range(3):
            double_tap(serial, c['word'])
            sel = helper.send('selection', id=c['id'])
            if sel.get('hasSelection'):
                break
            back(serial)
            ensure_log_page()
        st = helper.send('state')
        check('double_tap', sel.get('hasSelection') and 'filler' in sel.get('text', '') and not st.get('multi'),
              f"selection '{sel.get('text', sel.get('error'))}', multi {st.get('multi')}")
        back(serial)
        ensure_log_page()

        # select_all_big
        filled = helper.send('fill', count=args.big, chars=args.chars, link=False, timeout=600)
        ensure_log_page()
        time.sleep(2)
        # On a small screen a long entry can be taller than the list, so any entry whose word is on screen will do.
        c = None
        until = time.time() + 10
        while c is None and time.time() < until:
            layout = helper.send('coords')
            rows = layout.get('rows', [])
            c = row_of(rows, lambda r: 'filler' in r['head']) or next(
                (r for r in reversed(rows) if 'filler' in r['head'] and r.get('word')
                 and layout.get('listTop', 0) < r['word'][1] < layout.get('listBottom', 0)), None)
            if c is None:
                time.sleep(0.5)
        if c is None:
            check('select_all_big', False, 'no entry on screen to long-press')
            return 1
        long_press(serial, c['word'])
        item = helper.send('menu', name='text_select_all')
        if 'x' in item:
            tap(serial, (item['x'], item['y']))
        st = helper.send('state')
        all_selected = len(st.get('selected', [])) == st.get('total') == filled.get('count')
        helper.send('mark')
        item = helper.send('menu', name='text_copy')
        if 'x' in item:
            tap(serial, (item['x'], item['y']))
        time.sleep(5)
        if args.shot:
            with open(args.shot, 'wb') as out:
                out.write(subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)
            print(f'select_all_big: screenshot saved ({os.path.getsize(args.shot)} bytes)')
        clip = helper.send('read', tail=True, timeout=120)
        alive = dev.shell(serial, f'pidof {PKG}').strip()
        back(serial)
        st_after = helper.send('state')
        check('select_all_big', all_selected and alive == pid and clip.get('isTail') and 0 < clip.get('budget', 0) <= BUDGET
              and not st_after.get('multi'),
              f"selected {len(st.get('selected', []))} / {st.get('total')}, clip {clip.get('clipChars')} chars / budget "
              f"{clip.get('budget')} bytes / {clip.get('lines')} lines of {clip.get('allChars')} chars, tail {clip.get('isTail')}, "
              f"host pid {pid} -> {alive or 'none'}")
        failures = results.count(False)
        print(f"summary: {'PASS' if failures == 0 else 'FAIL'} ({failures} failed of {len(results)})")
        return 0 if failures == 0 else 1
    finally:
        helper.send('quit', timeout=10)
        dev.shell(serial, f'run-as {PKG} rm -f {HELPER_SCRIPT} {CMD_FILE} {CMD_TMP} {RES_FILE} files/f680-p15-ms-res.tmp')


if __name__ == '__main__':
    sys.exit(main())
