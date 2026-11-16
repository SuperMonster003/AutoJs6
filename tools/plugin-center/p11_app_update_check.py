"""Device check for plugin-center P11: the app update on the shared download kit, through the debug-only update source
override (red line 13), on a temporary AVD.

Usage: py -3.12 -I -u tools/plugin-center/p11_app_update_check.py -s SERIAL --work DIR COMMAND [options]

  make-fake --out FILE    an APK named like the host (org.autojs.autojs6, versionCode 999999) signed with the debug keystore of
                          the SDK, so its certificate differs from the host's
  serve NAME=APK ...      local HTTP/1.1 server for the device (adb reverse), one JSON line per request in WORK/server.log. It
                          answers /version.properties and /repos/p11/autojs6/releases/latest from WORK/config.json (re-read on
                          every request) and the assets: /ok/NAME (Range honoured, If-Range ignored like GitHub's release
                          assets), /cut1/NAME (the first request without Range is cut at 40 %), /slow/NAME (as /ok/, at the
                          rate of the config), /reset (the cut happens again)
  point NAME [--route ok|cut1|slow] [--version 6.8.2] [--version-code N] [--no-digest] [--rate BYTES_PER_S]
                          writes WORK/config.json (the release offers APK NAME at /ROUTE/NAME, with its SHA-256 as digest unless
                          --no-digest) and the override file of the debug host (run-as files/app_update_source_override.json)
  scenario resume|background|away|damaged|signer|rotate|save
      resume      /cut1/: the automatic retry asks for Range: bytes=N- and receives exactly the remaining bytes; the package
                  passes the check and goes to the installer while the app is in the foreground
      background  /slow/: "Background" closes the progress dialog, the download goes on (one GET with every byte) and the
                  installer appears when it ends, the app being in the foreground
      away        /slow/: Home in the middle of the download: it ends without an installer and rests as downloaded; the
                  About page then shows "Install update" and installs with 0 GET (hash checked again)
      damaged     after away: one byte of the cached package changed: detected on install, deleted and downloaded whole again
      signer      point at make-fake: the package is refused (certificate), deleted, the failure dialog shows the reason
      rotate      /slow/: the screen rotates during the download; the progress dialog is back and follows the download
      save        after away (or any downloaded package): "Save to Download" twice: two files (the second numbered), both
                  with the SHA-256 of the cached package; the files are removed afterwards
  ui dialog|about NAME     brings up the update dialog of a check from the About page, or the About page, and takes a
                          screenshot NAME into WORK
  shot NAME               a screenshot into WORK
  unpoint                 removes the override file from the host
  cleanup                 removes the override, the update store of the host, the device directory and the adb reverse rule

Each scenario prints PASS / FAIL with its key numbers. The host must be a debug build (run-as, override). Buttons of the
host's dialogs and of the system installer are found with uiautomator and tapped, and the installer is dismissed with the
back key: only on a temporary AVD (-s emulator-*).
zh-CN: plugin-center P11 设备检查: 经仅 debug 构建可用的更新源覆盖入口 (红线 13), 在临时 AVD 上验证基于共用库的应用更新. 宿主对话框与系统安装器的按钮用
uiautomator 查找后点按, 安装器用返回键关闭: 仅用于会话自建的临时 AVD.
"""
import argparse
import email.utils
import hashlib
import http.server
import importlib.util
import json
import os
import pathlib
import re
import socketserver
import subprocess
import sys
import threading
import time
import urllib.request
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location('p1', HERE.parent / 'feedback-680' / 'p1_device_check.py')
p1 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(p1)
p1.DEVICE_DIR = '/sdcard/Download/aj6-pc-p11'
p1.TMP = '/data/local/tmp/aj6-pc-p11.tmp'

HOST = p1.HOST
STORE = 'cache/app_update'
OVERRIDE = 'files/app_update_source_override.json'
TAG = 'AppUpdate'
OWNER, REPO = 'p11', 'autojs6'
CUT_FRACTION = 0.4
INSTALLER_PACKAGES = ('com.google.android.packageinstaller', 'com.android.packageinstaller')
POSITIVE = 'md_buttonDefaultPositive'
NEGATIVE = 'md_buttonDefaultNegative'

OPEN_ABOUT_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var About = ctx.getClassLoader().loadClass('org.autojs.autojs.ui.settings.AboutActivity');
function about() {
    var a = runtime.app.getCurrentActivity();
    return a != null && a.getClass() == About ? a : null;
}
if (about() == null) {
    var open = new android.content.Intent(ctx, About);
    open.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
    ctx.startActivity(open);
}
var act = null;
for (var i = 0; i < 100 && act == null; i++) { sleep(100); act = about(); }
if (act == null) throw new Error('The About page did not come to the front');
sleep(1200);
"""

CLICK_UPDATE_JS = OPEN_ABOUT_JS + """
act.runOnUiThread(new java.lang.Runnable({ run: function () {
    act.findViewById(ctx.getResources().getIdentifier('about_functions_button_update', 'id', ctx.getPackageName())).performClick();
} }));
sleep(500);
"""

SAVE_JS = OPEN_ABOUT_JS + """
var Updates = org.autojs.autojs.network.update.AppUpdates.INSTANCE;
var state = Updates.downloader(ctx).restore();
if (state.getClass().getSimpleName() != 'Downloaded') throw new Error('No downloaded package: ' + state);
for (var n = 0; n < 2; n++) {
    act.runOnUiThread(new java.lang.Runnable({ run: function () {
        org.autojs.autojs.network.update.AppUpdateUi.INSTANCE.saveToDownload(act, state.getTarget(), state.getKey());
    } }));
    sleep(4000);
}
"""


CHECK_DIALOG_JS = OPEN_ABOUT_JS + """
act.runOnUiThread(new java.lang.Runnable({ run: function () {
    new org.autojs.autojs.network.UpdateChecker.Builder(act)
        .setPromptMode(org.autojs.autojs.network.UpdateChecker.PromptMode.DIALOG)
        .setGitHubMainBranch('master').build().checkNow();
} }));
sleep(500);
"""

PROBE_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var act = null;
for (var i = 0; i < 50 && act == null; i++) {
    var a = runtime.app.getCurrentActivity();
    if (a != null && a.getClass().getSimpleName() != 'RunIntentActivity') act = a; else sleep(100);
}
var out = { activity: act != null ? String(act.getClass().getSimpleName()) : null, shown: false };
if (act != null && act.getSupportFragmentManager) {
    var f = act.getSupportFragmentManager().findFragmentByTag('app_update_progress');
    var d = f != null ? f.getDialog() : null;
    out.shown = d != null && d.isShowing();
    if (out.shown) {
        var DA = com.afollestad.materialdialogs.DialogAction;
        out.title = String(d.getTitleView().getText());
        out.progress = d.getCurrentProgress();
        out.max = d.getMaxProgress();
        out.buttons = [String(d.getActionButton(DA.NEUTRAL).getText()), String(d.getActionButton(DA.NEGATIVE).getText()), String(d.getActionButton(DA.POSITIVE).getText())];
        if ('%ACTION%' != 'PROBE') {
            act.runOnUiThread(new java.lang.Runnable({ run: function () { d.getActionButton(DA['%ACTION%']).performClick(); } }));
            out.clicked = '%ACTION%';
        }
    }
    var id = ctx.getResources().getIdentifier('about_functions_button_update_text', 'id', ctx.getPackageName());
    var tv = id ? act.findViewById(id) : null;
    out.aboutButton = tv != null ? String(tv.getText()) : null;
}
files.write(new java.io.File(ctx.getFilesDir(), 'p11-probe.json').getPath(), JSON.stringify(out));
"""


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def sdk_dir():
    for key in ('ANDROID_SDK_ROOT', 'ANDROID_HOME'):
        if os.environ.get(key):
            return pathlib.Path(os.environ[key])
    return pathlib.Path(os.environ['LOCALAPPDATA']) / 'Android' / 'Sdk'


def newest(path):
    return sorted((p for p in path.iterdir() if p.is_dir()), key=lambda p: [int(x) if x.isdigit() else x for x in re.split(r'[.-]', p.name)])[-1]


def run(command):
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        sys.exit('%s failed: %s' % (pathlib.Path(command[0]).name, (result.stderr or result.stdout).strip()[-300:]))


def cmd_make_fake(args):
    sdk = sdk_dir()
    tools = newest(sdk / 'build-tools')
    platform = newest(sdk / 'platforms') / 'android.jar'
    work = args.work / 'apk-fake'
    work.mkdir(parents=True, exist_ok=True)
    manifest = work / 'AndroidManifest.xml'
    manifest.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s" '
        'android:versionCode="999999" android:versionName="99.0.0">\n'
        '  <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="33" />\n'
        '  <application android:label="pc-p11 fake" android:hasCode="false" />\n'
        '</manifest>\n' % HOST, encoding='utf-8')
    base = work / 'base.apk'
    run([str(tools / 'aapt2.exe'), 'link', '-o', str(base), '--manifest', str(manifest), '-I', str(platform)])
    with zipfile.ZipFile(base, 'a', compression=zipfile.ZIP_STORED) as z:
        z.writestr(zipfile.ZipInfo('assets/blob.bin'), os.urandom(3 * 1024 * 1024), compress_type=zipfile.ZIP_STORED)
    aligned = work / 'aligned.apk'
    run([str(tools / 'zipalign.exe'), '-f', '-p', '4', str(base), str(aligned)])
    keystore = pathlib.Path.home() / '.android' / 'debug.keystore'
    run([str(tools / 'apksigner.bat'), 'sign', '--ks', str(keystore), '--ks-pass', 'pass:android', '--key-pass', 'pass:android',
         '--ks-key-alias', 'androiddebugkey', '--out', str(args.out), str(aligned)])
    for f in (base, aligned, manifest):
        f.unlink()
    work.rmdir()
    print('make-fake %s: %d B sha256=%s' % (args.out.name, args.out.stat().st_size, sha256_file(args.out)[:12]))
    return 0


# ---- serve ----

class Server(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True


def make_handler(files, work):
    """files: NAME -> (bytes, etag, last-modified, sha256)."""
    lock = threading.Lock()
    cut_done = set()
    log_path = work / 'server.log'

    def config():
        path = work / 'config.json'
        return json.loads(path.read_text(encoding='utf-8')) if path.exists() else {}

    class Handler(http.server.BaseHTTPRequestHandler):
        protocol_version = 'HTTP/1.1'

        def log_message(self, *a):
            pass

        def do_HEAD(self):
            self.answer(head=True)

        def do_GET(self):
            self.answer(head=False)

        def text(self, status, body, content_type):
            data = body.encode('utf-8')
            self.send_response(status)
            self.send_header('Content-Type', content_type)
            self.send_header('Content-Length', str(len(data)))
            self.end_headers()
            self.wfile.write(data)
            self.log({'path': self.path, 'status': status, 'sent': len(data)})

        def log(self, entry):
            entry.setdefault('method', self.command)
            entry.setdefault('start', round(time.time(), 3))
            with lock, open(log_path, 'a', encoding='utf-8') as f:
                f.write(json.dumps(entry) + '\n')

        def answer(self, head):
            cfg = config()
            path = self.path.split('?')[0]
            if path == '/reset':
                with lock:
                    cut_done.clear()
                return self.text(200, 'reset', 'text/plain')
            if path == '/version.properties':
                return self.text(200, 'VERSION_NAME=%s\nVERSION_BUILD=%d\n' % (cfg['version'], cfg['versionCode']), 'text/plain')
            if path == '/repos/%s/%s/releases/latest' % (OWNER, REPO):
                name = cfg['asset']
                body, _, _, sha = files[name]
                asset = {
                    'name': 'autojs6-v%s-universal-p11.apk' % cfg['version'],
                    'size': len(body),
                    'content_type': 'application/vnd.android.package-archive',
                    'browser_download_url': 'http://127.0.0.1:%d/%s/%s' % (cfg['port'], cfg['route'], name),
                    'digest': ('sha256:' + sha) if cfg.get('digest', True) else None,
                }
                release = {
                    'tag_name': 'v' + cfg['version'], 'name': '%s (plugin-center P11 device check)' % cfg['version'],
                    'html_url': 'http://127.0.0.1:%d/release' % cfg['port'],
                    'body': '* `improvement` plugin-center P11 device check: the update package comes from a local server',
                    'published_at': '2026-11-16T00:00:00Z', 'prerelease': False, 'assets': [asset],
                }
                return self.text(200, json.dumps(release), 'application/json')
            parts = path.strip('/').split('/')
            if len(parts) != 2 or parts[1] not in files or parts[0] not in ('ok', 'cut1', 'slow'):
                return self.text(404, 'not found', 'text/plain')
            route, name = parts
            body, etag, modified, _ = files[name]
            total = len(body)
            requested = self.headers.get('Range')
            status, first = 200, 0
            match = re.fullmatch(r'bytes=(\d+)-', (requested or '').strip())
            if match:
                # GitHub's release assets answer 206 whatever If-Range says; the client compares the ETag (P1 Q1).
                # zh-CN: GitHub 的发布资产无论 If-Range 如何都答 206; 由客户端比对 ETag (P1 Q1).
                first = int(match.group(1))
                status = 416 if first >= total else 206
            span = 0 if status == 416 else total - first
            with lock:
                cut = route == 'cut1' and not head and not requested and name not in cut_done and status == 200
                if cut:
                    cut_done.add(name)
            limit = int(span * CUT_FRACTION) if cut else span
            rate = int(cfg.get('rate') or 2 * 1024 * 1024)
            sent, aborted = 0, False
            start = time.time()
            try:
                self.send_response(status)
                self.send_header('Content-Type', 'application/vnd.android.package-archive')
                self.send_header('Accept-Ranges', 'bytes')
                self.send_header('Content-Length', str(span))
                self.send_header('ETag', etag)
                self.send_header('Last-Modified', modified)
                if status == 206:
                    self.send_header('Content-Range', 'bytes %d-%d/%d' % (first, total - 1, total))
                if status == 416:
                    self.send_header('Content-Range', 'bytes */%d' % total)
                if cut:
                    self.send_header('Connection', 'close')
                self.end_headers()
                step = 65536
                while not head and sent < limit:
                    chunk = body[first + sent:first + min(sent + step, limit)]
                    self.wfile.write(chunk)
                    sent += len(chunk)
                    if route == 'slow':
                        self.wfile.flush()
                        time.sleep(len(chunk) / rate)
                    elif cut:
                        time.sleep(0.01)
                self.wfile.flush()
            except OSError:
                aborted = True
            if cut:
                self.close_connection = True
                try:
                    self.connection.shutdown(2)
                except OSError:
                    pass
            self.log({'path': path, 'route': route, 'name': name, 'method': 'HEAD' if head else 'GET', 'status': status,
                      'start': round(start, 3), 'end': round(time.time(), 3), 'sent': sent, 'span': span, 'total': total,
                      'cut': cut, 'aborted': aborted, 'range': requested, 'if_range': self.headers.get('If-Range')})

    return Handler


def cmd_serve(args):
    files = {}
    for spec in args.files:
        name, path = spec.split('=', 1)
        data = pathlib.Path(path).read_bytes()
        sha = hashlib.sha256(data).hexdigest()
        etag = '"0x%s"' % sha[:15].upper()
        modified = email.utils.formatdate(pathlib.Path(path).stat().st_mtime, usegmt=True)
        files[name] = (data, etag, modified, sha)
    p1.adb(args.serial, 'reverse', 'tcp:%d' % args.port, 'tcp:%d' % args.port, check=True)
    server = Server(('127.0.0.1', args.port), make_handler(files, args.work))
    print('serving on %d: %s' % (args.port, {k: len(v[0]) for k, v in files.items()}), flush=True)
    try:
        server.serve_forever()
    finally:
        p1.adb(args.serial, 'reverse', '--remove', 'tcp:%d' % args.port)
    return 0


# ---- device helpers ----

def requests_since(work, mark, assets_only=True):
    path = work / 'server.log'
    lines = path.read_text(encoding='utf-8').splitlines()[mark:] if path.exists() else []
    entries = sorted((json.loads(l) for l in lines), key=lambda r: r['start'])
    return [e for e in entries if 'route' in e] if assets_only else entries


def log_mark(work):
    path = work / 'server.log'
    return len(path.read_text(encoding='utf-8').splitlines()) if path.exists() else 0


def host_log(serial):
    return p1.adb(serial, 'logcat', '-d', '-s', '%s:*' % TAG).stdout.decode('utf-8', 'replace').splitlines()


def wait_log(serial, pattern, timeout):
    deadline = time.time() + timeout
    while time.time() < deadline:
        for line in host_log(serial):
            m = re.search(pattern, line)
            if m:
                return m
        time.sleep(1)
    return None


def wait_for(check, timeout, step=0.5):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = check()
        if value:
            return value
        time.sleep(step)
    return None


def ui_dump(serial):
    p1.adb(serial, 'shell', 'uiautomator', 'dump', '/data/local/tmp/aj6-p11-ui.xml')
    xml = p1.adb(serial, 'shell', 'cat', '/data/local/tmp/aj6-p11-ui.xml').stdout.decode('utf-8', 'replace')
    p1.adb(serial, 'shell', 'rm', '-f', '/data/local/tmp/aj6-p11-ui.xml')
    return xml


def find_button(xml, resource, enabled_only=True):
    """(text, x, y) of the node whose resource-id ends with RESOURCE, or None."""
    for node in re.findall(r'<node [^>]*>', xml):
        if not re.search(r'resource-id="[^"]*%s"' % re.escape(resource), node):
            continue
        if enabled_only and 'enabled="true"' not in node:
            continue
        text = re.search(r' text="([^"]*)"', node).group(1)
        x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
        if x2 > x1 and y2 > y1:
            return text, (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap(serial, x, y):
    p1.adb(serial, 'shell', 'input', 'tap', str(x), str(y))


def tap_button(serial, resource, texts, timeout=30):
    """Waits for an enabled dialog button with one of TEXTS and taps it; returns its text or None."""
    def ready():
        found = find_button(ui_dump(serial), resource)
        return found if found and found[0].casefold() in {t.casefold() for t in texts} else None
    found = wait_for(ready, timeout, step=1.0)
    if found:
        tap(serial, found[1], found[2])
        return found[0]
    return None


def has_text(serial, *texts):
    xml = ui_dump(serial).casefold()
    return any(('text="%s"' % t).casefold() in xml for t in texts)


def top_activity(serial):
    """The resumed activity on top. `topResumedActivity` exists from Android 10 on; Android 9 and lower only print
    `mResumedActivity`.
    zh-CN: 顶部处于 resumed 的活动. `topResumedActivity` 从 Android 10 起才有, Android 9 及以下只输出 `mResumedActivity`."""
    m = re.search(r'(?:topResumedActivity=|mResumedActivity: )ActivityRecord\{\S+ \S+ (\S+)', p1.shell(serial, 'dumpsys activity activities'))
    return m.group(1) if m else '?'


def installer_on_top(serial):
    return any(pkg in top_activity(serial) for pkg in INSTALLER_PACKAGES)


def store_files(serial):
    out = p1.adb(serial, 'shell', 'run-as', HOST, 'sh', '-c', "'ls -l %s/*/ 2>/dev/null'" % STORE).stdout.decode('utf-8', 'replace')
    return out


def config(args):
    return json.loads((args.work / 'config.json').read_text(encoding='utf-8'))


def http_get(args, path):
    with urllib.request.urlopen('http://127.0.0.1:%d%s' % (args.port, path), timeout=10) as r:
        return r.read()


def fresh(args, clear_store=True):
    """A host without a running update, at the About page, with an empty log."""
    p1.stop_host(args.serial)
    if clear_store:
        p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', STORE)
    http_get(args, '/reset')
    p1.adb(args.serial, 'logcat', '-c')
    p1.start_host(args.serial)


def check_and_update(args):
    """Clicks "Update" on the About page, then "Update" of the update dialog. Returns the dialog button's text or None."""
    p1.run_js(args.serial, args.work, 'p11-check.js', CLICK_UPDATE_JS)
    return tap_button(args.serial, POSITIVE, ('Update', '立即更新'), timeout=40)


def probe(args, action='PROBE'):
    """State of the host's update progress dialog (and the About button text) read by a script in the host, optionally
    clicking one of its buttons. uiautomator cannot dump while the progress changes (no idle state), so this is used during
    downloads.
    zh-CN: 由宿主内的脚本读取更新进度框 (及关于页按钮文字) 的状态, 可选点按其按钮. 进度变化时 uiautomator 等不到空闲无法转储, 下载期间用它."""
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-f', 'files/p11-probe.json')
    p1.run_js(args.serial, args.work, 'p11-probe.js', PROBE_JS.replace('%ACTION%', action))
    def parsed():
        data = p1.run_as_read(args.serial, 'files/p11-probe.json')
        try:
            return json.loads(data) if data else None
        except ValueError:
            return None
    return wait_for(parsed, 15) or {}

def dismiss_installer(args):
    p1.adb(args.serial, 'shell', 'input', 'keyevent', 'KEYCODE_BACK')
    time.sleep(1.5)


def ready_line(args, timeout):
    return wait_log(args.serial, r'App update (\w+): (downloaded|reused) (\d+) B, package check passed \(versionCode (\d+)\), (installing|rests as downloaded)', timeout)


# ---- scenarios ----

def scenario_resume(args):
    cfg = config(args)
    if cfg['route'] != 'cut1':
        sys.exit('point --route cut1 first')
    fresh(args)
    mark = log_mark(args.work)
    pressed = check_and_update(args)
    ready = ready_line(args, 240)
    installer = wait_for(lambda: installer_on_top(args.serial), 20)
    if installer:
        p1.shot(args.serial, args.work, 'p11-resume-installer')
        dismiss_installer(args)
    gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    resumed = gets[1] if len(gets) == 2 else None
    first_cut = gets[0]['sent'] if gets else -1
    ok = (bool(pressed) and bool(ready) and ready.group(5) == 'installing' and len(gets) == 2 and gets[0]['range'] is None and resumed is not None
          and resumed['range'] == 'bytes=%d-' % first_cut and resumed['status'] == 206 and resumed['sent'] == resumed['total'] - first_cut and bool(installer))
    return p1.report(ok, 'P11.6 resume', 'GET=%d %s; cut at %d B, resumed with %s -> %s, sent %s / remaining %s; check %s; installer: %s' % (
        len(gets), [(r['status'], r['sent']) for r in gets], first_cut, resumed and resumed['range'], resumed and resumed['status'],
        resumed and resumed['sent'], resumed and resumed['total'] - first_cut, ready.group(5) if ready else None, bool(installer)))


def scenario_background(args):
    cfg = config(args)
    if cfg['route'] != 'slow':
        sys.exit('point --route slow first')
    fresh(args)
    mark = log_mark(args.work)
    pressed = check_and_update(args)
    time.sleep(args.after)
    p1.shot(args.serial, args.work, 'p11-background-progress')
    before = probe(args, 'POSITIVE')
    background = before.get('clicked') and before['buttons'][2]
    closed_at = time.time()
    time.sleep(1.5)
    after = probe(args)
    closed = before.get('shown') is True and after.get('shown') is False
    on_about = after.get('activity') == 'AboutActivity'
    p1.shot(args.serial, args.work, 'p11-background-about')
    ready = ready_line(args, 600)
    installer = wait_for(lambda: installer_on_top(args.serial), 20)
    if installer:
        p1.shot(args.serial, args.work, 'p11-background-installer')
        dismiss_installer(args)
    gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    ok = (bool(pressed) and bool(background) and closed and on_about and bool(ready) and ready.group(5) == 'installing' and len(gets) == 1
          and gets[0]['sent'] == gets[0]['total'] and gets[0]['end'] > closed_at and bool(installer))
    return p1.report(ok, 'P11.6 background', 'dialog at %s/%s closed by "%s": %s (About page on top: %s, its button "%s"); GET=%d %s, transfer ended %.1f s after the dialog closed; check %s; installer: %s' % (
        before.get('progress'), before.get('max'), background, closed, on_about, after.get('aboutButton'), len(gets), [(r['status'], r['sent']) for r in gets], (gets[0]['end'] - closed_at) if gets else -1,
        ready.group(5) if ready else None, bool(installer)))


def scenario_away(args):
    cfg = config(args)
    if cfg['route'] != 'slow':
        sys.exit('point --route slow first')
    fresh(args)
    mark = log_mark(args.work)
    pressed = check_and_update(args)
    time.sleep(args.after)
    p1.adb(args.serial, 'shell', 'input', 'keyevent', 'KEYCODE_HOME')
    left_at = time.time()
    ready = ready_line(args, 600)
    time.sleep(3)
    installer_while_away = installer_on_top(args.serial)
    first = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    # Back to the app: the About page shows "Install update" and installs without a request (D20).
    # zh-CN: 回到应用: 关于页显示 "安装更新", 安装时不发请求 (D20).
    mark2 = log_mark(args.work)
    p1.adb(args.serial, 'logcat', '-c')
    p1.run_js(args.serial, args.work, 'p11-about.js', OPEN_ABOUT_JS)
    label = wait_for(lambda: has_text(args.serial, 'Install update', '安装更新'), 20, step=1.0)
    p1.shot(args.serial, args.work, 'p11-away-about-install')
    p1.run_js(args.serial, args.work, 'p11-check.js', CLICK_UPDATE_JS)
    again = ready_line(args, 60)
    hit = wait_log(args.serial, r'App update[^:]*: hit[^(]*\((\d+) B\) verified in (\d+) ms', 5)
    installer = wait_for(lambda: installer_on_top(args.serial), 20)
    if installer:
        dismiss_installer(args)
    second = requests_since(args.work, mark2, assets_only=False)
    ok = (bool(pressed) and bool(ready) and ready.group(5) == 'rests as downloaded' and not installer_while_away and len(first) == 1
          and first[0]['end'] > left_at and bool(label) and bool(again) and again.group(2) == 'reused' and len(second) == 0 and bool(installer))
    return p1.report(ok, 'P11.6 away', 'left %.1f s into the download; GET=%d %s ended %.1f s after leaving; check: %s; installer while away: %s; '
                                       'About shows "Install update": %s; again: requests=%d, hit %s ms (%s B), %s; installer: %s' % (
        left_at - first[0]['start'] if first else -1, len(first), [(r['status'], r['sent']) for r in first],
        (first[0]['end'] - left_at) if first else -1, ready.group(5) if ready else None, installer_while_away, bool(label), len(second),
        hit.group(2) if hit else '?', hit.group(1) if hit else '?', again.group(2) if again else None, bool(installer)))


def scenario_damaged(args):
    listing = store_files(args.serial)
    m = re.search(r'%s/([0-9a-f]{64})/' % STORE, p1.adb(args.serial, 'shell', 'run-as', HOST, 'sh', '-c', "'ls -d %s/*/'" % STORE).stdout.decode('utf-8', 'replace'))
    if not m or 'update.apk' not in listing:
        sys.exit('run scenario away first (a downloaded package is needed)')
    key = m.group(1)
    target = '%s/%s/update.apk' % (STORE, key)
    p1.stop_host(args.serial)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'sh', '-c',
           "'printf \"\\\\377\" | dd of=%s bs=1 seek=65536 count=1 conv=notrunc 2>/dev/null'" % target)
    changed = p1.adb(args.serial, 'exec-out', 'run-as', HOST, 'sha256sum', target).stdout.decode('utf-8', 'replace').split()[:1]
    mark = log_mark(args.work)
    http_get(args, '/reset')
    p1.adb(args.serial, 'logcat', '-c')
    p1.start_host(args.serial)
    p1.run_js(args.serial, args.work, 'p11-check.js', CLICK_UPDATE_JS)
    mismatch = wait_log(args.serial, r'App update[^:]*: cached .*hashed to (\w+)', 60)
    ready = ready_line(args, 600)
    installer = wait_for(lambda: installer_on_top(args.serial), 20)
    if installer:
        dismiss_installer(args)
    gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    ok = (bool(changed) and changed[0] != key and bool(mismatch) and len(gets) == 1 and gets[0]['range'] is None and gets[0]['status'] == 200
          and gets[0]['sent'] == gets[0]['total'] and bool(ready) and ready.group(2) == 'downloaded' and bool(installer))
    return p1.report(ok, 'P11.6 damaged', 'one byte changed (sha256 %s... instead of %s...): detected %s; GET=%d %s (Range %s); check %s; installer: %s' % (
        changed[0][:12] if changed else '?', key[:12], bool(mismatch), len(gets), [(r['status'], r['sent']) for r in gets],
        gets[0]['range'] if gets else '-', ready.group(2) if ready else None, bool(installer)))


def scenario_signer(args):
    fresh(args)
    mark = log_mark(args.work)
    pressed = check_and_update(args)
    refused = wait_log(args.serial, r'App update (\w+): package check failed \((\w+): package=([\w.]+), versionCode=(\d+), signers=(\d+)\), deleted', 240)
    dialog = wait_for(lambda: has_text(args.serial, 'Package check failed', '安装包检查未通过'), 20, step=1.0)
    if dialog:
        p1.shot(args.serial, args.work, 'p11-signer-failure')
    gone = 'update.apk' not in store_files(args.serial)
    abandon = tap_button(args.serial, NEGATIVE, ('Abandon', '放弃'), timeout=10)
    installer = installer_on_top(args.serial)
    gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    ok = bool(pressed) and bool(refused) and refused.group(2) == 'SignerMismatch' and bool(dialog) and gone and not installer and len(gets) == 1
    return p1.report(ok, 'P11.6 signer', 'GET=%d %s; refused: %s (package %s, versionCode %s, signers %s); package deleted: %s; failure dialog: %s (closed: %s); installer: %s' % (
        len(gets), [(r['status'], r['sent']) for r in gets], refused.group(2) if refused else None, refused.group(3) if refused else '?',
        refused.group(4) if refused else '?', refused.group(5) if refused else '?', gone, bool(dialog), abandon, installer))


def scenario_rotate(args):
    cfg = config(args)
    if cfg['route'] != 'slow':
        sys.exit('point --route slow first')
    fresh(args)
    mark = log_mark(args.work)
    pressed = check_and_update(args)
    time.sleep(args.after)
    before = probe(args)
    p1.shell(args.serial, 'settings put system accelerometer_rotation 0')
    p1.shell(args.serial, 'settings put system user_rotation 1')
    time.sleep(4)
    p1.shot(args.serial, args.work, 'p11-rotate-landscape')
    after1 = probe(args)
    time.sleep(3)
    after2 = probe(args, 'NEGATIVE')
    p1.shell(args.serial, 'settings put system user_rotation 0')
    time.sleep(2)
    cancelled = wait_log(args.serial, r'App update (\w+): cancelled', 10)
    part = store_files(args.serial)
    gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    ok = (bool(pressed) and before.get('shown') is True and after1.get('shown') is True and after2.get('shown') is True
          and (after1.get('progress') or 0) > (before.get('progress') or 0) and (after2.get('progress') or 0) > (after1.get('progress') or 0)
          and after2.get('clicked') == 'NEGATIVE' and bool(cancelled) and len(gets) == 1 and 'update.apk.part' in part)
    return p1.report(ok, 'P11.3 rotate', 'progress %s%% before; after rotating the dialog is back (%s, %s), %s%% -> %s%% 3 s later; cancelled: %s; GET=%d %s; .part kept: %s' % (
        before.get('progress'), after1.get('activity'), after1.get('shown'), after1.get('progress'), after2.get('progress'), bool(cancelled),
        len(gets), [(r['status'], r['sent'], r['aborted']) for r in gets], 'update.apk.part' in part))


def scenario_save(args):
    m = re.search(r'%s/([0-9a-f]{64})/' % STORE, p1.adb(args.serial, 'shell', 'run-as', HOST, 'sh', '-c', "'ls -d %s/*/'" % STORE).stdout.decode('utf-8', 'replace'))
    if not m:
        sys.exit('run scenario away first (a downloaded package is needed)')
    key = m.group(1)
    name = 'autojs6-v%s-universal-p11.apk' % config(args)['version']
    base = name[:-4]
    paths = ['/sdcard/Download/%s' % name, '/sdcard/Download/%s (1).apk' % base]
    for path in paths:
        p1.adb(args.serial, 'shell', 'rm', '-f', "'%s'" % path)
    sdk = int(p1.shell(args.serial, 'getprop ro.build.version.sdk').strip())
    if sdk < 29:
        p1.adb(args.serial, 'shell', 'pm', 'grant', HOST, 'android.permission.WRITE_EXTERNAL_STORAGE')
    p1.adb(args.serial, 'logcat', '-c')
    p1.run_js(args.serial, args.work, 'p11-save.js', SAVE_JS)
    saved = wait_for(lambda: len(re.findall(r'save to Download: Saved', '\n'.join(host_log(args.serial)))) >= 2, 40, step=1.0)
    lines = [l for l in host_log(args.serial) if 'save to Download' in l]
    sums = {}
    for path in paths:
        out = p1.adb(args.serial, 'shell', 'sha256sum', "'%s'" % path).stdout.decode('utf-8', 'replace').split()
        sums[path] = out[0] if out and len(out[0]) == 64 else None
    store_sum = p1.adb(args.serial, 'exec-out', 'run-as', HOST, 'sha256sum', '%s/%s/update.apk' % (STORE, key)).stdout.decode('utf-8', 'replace').split()[:1]
    ok = bool(saved) and all(v == key for v in sums.values()) and store_sum == [key]
    result = p1.report(ok, 'P11.4 save (API %d)' % sdk, 'saved twice: %s; %s; store %s...' % (
        bool(saved), ', '.join('%s: %s' % (pathlib.PurePosixPath(p).name, (v or 'missing')[:12]) for p, v in sums.items()),
        store_sum[0][:12] if store_sum else '?'))
    for line in lines:
        print('  ' + line.split(': ', 1)[-1][:200])
    for path in paths:
        p1.adb(args.serial, 'shell', 'rm', '-f', "'%s'" % path)
    return result


def cmd_scenario(args):
    if not args.serial.startswith('emulator-'):
        sys.exit('scenarios tap dialog buttons and are meant for a temporary AVD (emulator-*)')
    p1.adb(args.serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')
    return 0 if globals()['scenario_' + args.which](args) else 1


def cmd_point(args):
    files = dict(spec.split('=', 1) for spec in args.files)
    if args.point_name not in files:
        sys.exit('%s is not one of --files' % args.point_name)
    cfg = {'asset': args.point_name, 'route': args.route, 'version': args.version, 'versionCode': args.version_code,
           'digest': not args.no_digest, 'rate': args.rate, 'port': args.port}
    (args.work / 'config.json').write_text(json.dumps(cfg, indent=2), encoding='utf-8')
    override = {'versionPropertiesUrl': 'http://127.0.0.1:%d/version.properties' % args.port,
                'apiBaseUrl': 'http://127.0.0.1:%d' % args.port, 'owner': OWNER, 'repo': REPO}
    p1.run_as_write(args.serial, OVERRIDE, json.dumps(override).encode('utf-8'), args.work)
    return 0 if p1.report(True, 'point', '%s at /%s/%s (%s, digest %s), version %s (%d)' % (
        files[args.point_name], args.route, args.point_name, sha256_file(files[args.point_name])[:12], not args.no_digest,
        args.version, args.version_code)) else 1


def cmd_shot(args):
    p1.shot(args.serial, args.work, args.name)
    return 0


def cmd_ui(args):
    """Brings up one screen for a screenshot: "dialog" = the update dialog of a check from the About page (with a downloaded
    package it shows "Install" and the menu "Save to Download"), "about" = the About page.
    zh-CN: 为截图打开一个界面: "dialog" = 关于页检查更新的更新对话框 (已下载时显示 "安装" 与菜单 "保存到 Download"), "about" = 关于页."""
    p1.run_js(args.serial, args.work, 'p11-ui.js', CHECK_DIALOG_JS if args.what == 'dialog' else OPEN_ABOUT_JS)
    time.sleep(args.wait)
    p1.shot(args.serial, args.work, args.name)
    return 0

def cmd_unpoint(args):
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-f', OVERRIDE)
    print('override removed')
    return 0


def cmd_cleanup(args):
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', STORE, OVERRIDE)
    p1.adb(args.serial, 'shell', 'rm', '-rf', p1.DEVICE_DIR, p1.TMP)
    p1.adb(args.serial, 'reverse', '--remove', 'tcp:%d' % args.port)
    p1.adb(args.serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'default')
    print('cleanup done')
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8767)
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('make-fake')
    p.add_argument('--out', type=pathlib.Path, required=True)
    p = sub.add_parser('serve')
    p.add_argument('files', nargs='+', metavar='NAME=APK')
    p = sub.add_parser('point')
    p.add_argument('point_name', metavar='NAME')
    p.add_argument('--files', nargs='+', required=True, metavar='NAME=APK', help='the same NAME=APK pairs as serve')
    p.add_argument('--route', choices=['ok', 'cut1', 'slow'], default='ok')
    p.add_argument('--version', default='6.8.2')
    p.add_argument('--version-code', type=int, default=6641)
    p.add_argument('--no-digest', action='store_true')
    p.add_argument('--rate', type=int, default=2 * 1024 * 1024, help='bytes per second of /slow/')
    p = sub.add_parser('scenario')
    p.add_argument('which', choices=['resume', 'background', 'away', 'damaged', 'signer', 'rotate', 'save'])
    p.add_argument('--after', type=float, default=4.0, help='seconds after the start before leaving, closing or rotating')
    p = sub.add_parser('ui')
    p.add_argument('what', choices=['dialog', 'about'])
    p.add_argument('name')
    p.add_argument('--wait', type=float, default=4.0)
    p = sub.add_parser('shot')
    p.add_argument('name')
    sub.add_parser('unpoint')
    sub.add_parser('cleanup')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    return globals()['cmd_' + args.command.replace('-', '_')](args)


if __name__ == '__main__':
    sys.exit(main())
