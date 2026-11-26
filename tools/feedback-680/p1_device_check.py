"""Device check for feedback-680 P1: index mirrors (T1), download retries and other download methods (T2), package checks (T3).

Usage: py -3.12 -I -u tools/feedback-680/p1_device_check.py -s SERIAL --work DIR COMMAND [options]

  backup                  pulls the installed host APK to WORK/host-original.apk, records its versionCode and MD5 (once)
  install-host APK        installs a debuggable host build (install -r -d) and starts its launcher
  restore-host            reinstalls WORK/host-original.apk, compares the MD5 of the installed APK with the backup,
                          writes the original index cache back when `index` saved one
  index MODE [--wizard]   T1 scenarios on the index cache of Plugin Center: MODE normal (c), offline (a, Wi-Fi off) or
                          blocked (b, raw.githubusercontent.com sent to an unroutable address by the temporary debug hook
                          PluginIndexDebugHostBlock, which was removed after the P1 check: a build without it fails (b)).
                          The cached sources are marked stale, the host is restarted and
                          Plugin Center (or, with --wizard, the plugin install wizard) opens; after --wait seconds the
                          logcat lines of PluginIndexRepository and the cache are read. Wi-Fi and the hook are restored.
  serve --apk A --short B --resigned C [--port 8765] [--content-type T]
                          local HTTP/1.1 server for the device (adb reverse) with Range and HEAD support; one JSON line
                          per request in WORK/server.log. /cut/NAME cuts the first 3 attempts of A after 40 % (later ones
                          are whole), /ok/NAME is A, /short/NAME and /notapk/NAME are B (a truncated copy, sent whole),
                          /resigned/NAME is C, /blob/NAME is random bytes of the size of A. Run it outside a sandbox
                          that has its own loopback: the adb server connects to the loopback of the host.
  point [--route short|cut]
                          makes the cached index entry of A point at /ROUTE/NAME (default short) with the size of A (the
                          size check of T3 with an index expectation); the cache is marked fresh so it is not fetched again
  walk --apk A --package P [--steps 1234] [--step-timeout S]
                          the steps that need the maintainer on the phone (wizard -> system download manager, Plugin
                          Center failure dialog -> copy link / browser, signature mismatch, normal install); see cmd_walk
  install-url CASE        runs PluginInstaller.installFromUrlWithPrompt in Plugin Center for http://127.0.0.1:PORT/CASE/NAME
                          and after --wait seconds prints the requests the server saw, the gaps between them and the top
                          activity (whether the system installer opened)
  shot NAME               saves a screenshot to WORK/NAME.png (looked at by the operator, never printed)
  cleanup                 removes the device directory, the adb reverse rule and the debug hook file

The host must be a debuggable build (run-as). Confirmations on the phone (installer, browser) are left to the maintainer.
zh-CN: feedback-680 P1 真机检查: 索引镜像 (T1), 下载重试与其他下载方式 (T2), 安装包校验 (T3). 需要人工确认的界面由维护者操作.
"""
import argparse
import hashlib
import http.server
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

HOST = 'org.autojs.autojs6'
RUN_ACTIVITY = 'org.autojs.autojs.external.open.RunIntentActivity'
DEVICE_DIR = '/sdcard/Download/aj6-f680-p1'
CACHE = 'files/plugin_center/autojs6_plugin_index_v12.json'
BLOCK_FILE = 'files/plugin_center/debug_blocked_index_hosts.txt'
TMP = '/data/local/tmp/aj6-f680-p1.tmp'
APK_NAME = 'p1-test.apk'
CUT_TRANSFERS = 3
TAG = 'PluginIndexRepository'

OPEN_JS = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var Center = ctx.getClassLoader().loadClass('org.autojs.autojs.core.plugin.center.PluginCenterActivity');
function center() {
    var a = runtime.app.getCurrentActivity();
    return a != null && a.getClass() == Center ? a : null;
}
if (center() == null) {
    var open = new android.content.Intent(ctx, Center);
    open.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
    ctx.startActivity(open);
}
var act = null;
for (var i = 0; i < 100 && act == null; i++) { sleep(100); act = center(); }
if (act == null) throw new Error('Plugin Center did not come to the front');
"""

WIZARD_JS = OPEN_JS + """
act.runOnUiThread(new java.lang.Runnable({ run: function () {
    org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardDialog.INSTANCE.show(
        act, Packages.androidx.lifecycle.LifecycleOwnerKt.getLifecycleScope(act), false,
        new Packages.kotlin.jvm.functions.Function0({ invoke: function () { return Packages.kotlin.Unit.INSTANCE; } }));
} }));
sleep(1500);
"""

INSTALL_JS = OPEN_JS + """
var url = '%URL%';
var block = new Packages.kotlin.jvm.functions.Function2({ invoke: function (scope, cont) {
    return org.autojs.autojs.core.plugin.center.PluginInstaller.INSTANCE.installFromUrlWithPrompt(act, url, null, cont);
} });
Packages.kotlinx.coroutines.BuildersKt.launch(
    Packages.androidx.lifecycle.LifecycleOwnerKt.getLifecycleScope(act),
    Packages.kotlinx.coroutines.Dispatchers.getMain(), Packages.kotlinx.coroutines.CoroutineStart.DEFAULT, block);
sleep(1500);
"""


def adb(serial, *args, check=False, timeout=300, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
    if check and result.returncode != 0:
        text = (result.stderr or result.stdout).decode('utf-8', 'replace').strip().splitlines()[-1:]
        sys.exit('adb %s failed: %s' % (args[0], text))
    return result


def shell(serial, command):
    return adb(serial, 'shell', command).stdout.decode('utf-8', 'replace').replace('\r', '')


def md5(data):
    return hashlib.md5(data).hexdigest()


def host_apk(serial):
    path = shell(serial, 'pm path %s' % HOST).strip().splitlines()[0].split(':', 1)[1]
    return adb(serial, 'exec-out', 'cat', path, check=True).stdout


def host_version(serial):
    m = re.search(r'versionCode=(\d+)', shell(serial, 'dumpsys package %s' % HOST))
    return int(m.group(1)) if m else None


def run_as_read(serial, rel):
    result = adb(serial, 'exec-out', 'run-as', HOST, 'cat', rel)
    return result.stdout if result.returncode == 0 else None


def run_as_write(serial, rel, data, work):
    local = work / 'run-as-write.tmp'
    local.write_bytes(data)
    adb(serial, 'push', str(local), TMP, check=True)
    adb(serial, 'shell', "cat %s | run-as %s sh -c 'cat > %s'" % (TMP, HOST, rel), check=True)
    adb(serial, 'shell', 'rm', '-f', TMP)
    local.unlink()
    if run_as_read(serial, rel) != data:
        sys.exit('%s on the device differs from the bytes just written' % rel)


def stop_host(serial):
    adb(serial, 'shell', 'am', 'force-stop', HOST)


def start_host(serial):
    stop_host(serial)
    # Debug builds have a second launcher activity (LeakCanary), so resolve-activity gives the chooser.
    # zh-CN: debug 构建另有一个启动器活动 (LeakCanary), resolve-activity 会得到选择框.
    listing = shell(serial, 'cmd package query-activities --brief -a android.intent.action.MAIN '
                            '-c android.intent.category.LAUNCHER %s' % HOST)
    activity = next(l.strip() for l in listing.splitlines() if l.strip().startswith(HOST + '/') and 'leakcanary' not in l)
    adb(serial, 'shell', 'am', 'start', '-n', activity, check=True)
    time.sleep(4)


def run_js(serial, work, name, source):
    local = work / name
    local.write_text(source, encoding='utf-8')
    adb(serial, 'shell', 'mkdir', '-p', DEVICE_DIR, check=True)
    adb(serial, 'push', str(local), '%s/%s' % (DEVICE_DIR, name), check=True)
    adb(serial, 'shell', 'am', 'start', '-n', '%s/%s' % (HOST, RUN_ACTIVITY), '-e', 'path', '%s/%s' % (DEVICE_DIR, name),
        check=True)


def shot(serial, work, name):
    data = adb(serial, 'exec-out', 'screencap', '-p', check=True).stdout
    (work / ('%s.png' % name)).write_bytes(data)
    print('shot %s.png bytes=%d' % (name, len(data)))


def top_activity(serial):
    m = re.search(r'topResumedActivity=ActivityRecord\{\S+ \S+ (\S+)', shell(serial, 'dumpsys activity activities'))
    return m.group(1) if m else '?'


def report(ok, name, detail):
    print('%s %s: %s' % ('PASS' if ok else 'FAIL', name, detail))
    return ok


# ---- backup / restore ----

def cmd_backup(args):
    meta = args.work / 'host-backup.json'
    if meta.exists():
        print('backup exists: %s' % json.loads(meta.read_text(encoding='utf-8')))
        return 0
    data = host_apk(args.serial)
    (args.work / 'host-original.apk').write_bytes(data)
    info = {'versionCode': host_version(args.serial), 'md5': md5(data), 'bytes': len(data)}
    meta.write_text(json.dumps(info), encoding='utf-8')
    print('backup versionCode=%s md5=%s bytes=%d' % (info['versionCode'], info['md5'][:8], info['bytes']))
    return 0


def cmd_install_host(args):
    result = adb(args.serial, 'install', '-r', '-d', str(args.apk), timeout=600)
    out = (result.stdout + result.stderr).decode('utf-8', 'replace').strip().splitlines()[-1:]
    data = host_apk(args.serial)
    print('install-host %s versionCode=%s md5=%s' % (out, host_version(args.serial), md5(data)[:8]))
    start_host(args.serial)
    return 0 if result.returncode == 0 else 1


def cmd_restore_host(args):
    info = json.loads((args.work / 'host-backup.json').read_text(encoding='utf-8'))
    original_cache = args.work / 'index-cache-original.json'
    stop_host(args.serial)
    result = adb(args.serial, 'install', '-r', '-d', str(args.work / 'host-original.apk'), timeout=600)
    data = host_apk(args.serial)
    ok = report(result.returncode == 0 and md5(data) == info['md5'], 'restore-host',
                'versionCode=%s md5=%s (backup %s)' % (host_version(args.serial), md5(data)[:8], info['md5'][:8]))
    if original_cache.exists():
        run_as_write(args.serial, CACHE, original_cache.read_bytes(), args.work)
        ok = report(True, 'restore-cache', 'md5=%s' % md5(original_cache.read_bytes())[:8]) and ok
    return 0 if ok else 1


# ---- T1 index ----

def read_cache(serial):
    data = run_as_read(serial, CACHE)
    return (json.loads(data.decode('utf-8')), data) if data else (None, None)


def cache_facts(cache):
    times = cache.get('fetchedAtMs') or {}
    counts = {}
    for item in cache.get('items') or []:
        counts[item.get('source')] = counts.get(item.get('source'), 0) + 1
    return times, counts


def wifi(serial, on):
    adb(serial, 'shell', 'svc', 'wifi', 'enable' if on else 'disable')


def cmd_index(args):
    serial, work = args.serial, args.work
    cache, raw = read_cache(serial)
    if cache is None:
        sys.exit('no index cache on the device: open Plugin Center once with a working network first')
    original = work / 'index-cache-original.json'
    if not original.exists():
        original.write_bytes(raw)
    stop_host(serial)
    for source in list((cache.get('fetchedAtMs') or {}).keys()):
        cache['fetchedAtMs'][source] = 1
    stale = json.dumps(cache, ensure_ascii=False).encode('utf-8')
    run_as_write(serial, CACHE, stale, work)
    _, counts_before = cache_facts(cache)
    if args.drop_cache:
        adb(serial, 'shell', 'run-as', HOST, 'rm', '-f', CACHE)
        counts_before = {}
    wifi_before = shell(serial, 'settings get global wifi_on').strip()
    try:
        if args.mode == 'offline':
            wifi(serial, False)
            time.sleep(3)
        if args.mode == 'blocked':
            run_as_write(serial, BLOCK_FILE, b'raw.githubusercontent.com\n', work)
        adb(serial, 'logcat', '-c')
        start_host(serial)
        run_js(serial, work, 'p1-open.js', WIZARD_JS if args.wizard else OPEN_JS)
        time.sleep(args.wait)
        shot(serial, work, 'index-%s%s' % (args.mode, '-wizard' if args.wizard else ''))
        if args.refresh:
            # Opening Plugin Center refreshes silently over a cache; a pull-to-refresh shows the error of each source.
            # zh-CN: 有缓存时打开插件中心的自动刷新不提示; 下拉刷新才显示每个来源的错误.
            w, h = map(int, re.search(r'(\d+)x(\d+)', shell(serial, 'wm size')).groups())
            adb(serial, 'shell', 'input', 'swipe', str(w // 2), str(h // 4), str(w // 2), str(h * 3 // 4), '400')
            time.sleep(1.2)
            shot(serial, work, 'index-%s-refresh' % args.mode)
            time.sleep(2.5)
            shot(serial, work, 'index-%s-refresh-2' % args.mode)
        log = adb(serial, 'logcat', '-d', '-s', '%s:*' % TAG).stdout.decode('utf-8', 'replace').splitlines()
    finally:
        if args.mode == 'offline' and wifi_before == '1':
            wifi(serial, True)
        if args.mode == 'blocked':
            adb(serial, 'shell', 'run-as', HOST, 'rm', '-f', BLOCK_FILE)
    after, _ = read_cache(serial)
    times_after, counts_after = cache_facts(after or {})
    if args.drop_cache:
        run_as_write(serial, CACHE, stale, work)
    host_failures = [m.groups() for m in (re.search(r'Plugin index host (\S+) failed \((.*)\), try (\S+)\.', l) for l in log) if m]
    source_failures = [m.group(1) for m in (re.search(r'Failed to fetch (official|third-party) plugin index', l) for l in log) if m]
    refreshed = sorted(s for s, t in times_after.items() if t > 1)
    print('index %s%s: host-failures=%d source-failures=%s refreshed=%s items before=%s after=%s' % (
        args.mode, ' wizard' if args.wizard else '', len(host_failures), source_failures, refreshed, counts_before, counts_after))
    for failed, reason, nxt in host_failures[:8]:
        print('  host %s failed (%s) -> %s' % (failed, reason[:80], nxt))
    # The wizard fetches only the sources it needs (the official index), Plugin Center fetches every enabled source.
    # zh-CN: 向导只获取所需的来源 (官方索引), 插件中心获取全部已启用的来源.
    all_refreshed = bool(refreshed) if args.wizard else len(refreshed) == len(times_after)
    if args.mode == 'normal':
        ok = report(not host_failures and not source_failures and all_refreshed, 'T1 (c) normal',
                    'sources refreshed from the primary host: %s' % refreshed)
    elif args.mode == 'offline':
        # A pull-to-refresh fetches every source again, so count the sources, not the failures.
        # zh-CN: 下拉刷新会再获取一轮, 因此按来源计数, 不按失败次数.
        failed_all = bool(source_failures) if args.wizard or args.drop_cache else len(set(source_failures)) == len(times_after)
        ok = report(failed_all and not refreshed and counts_after == counts_before, 'T1 (a) offline',
                    'sources failed: %s, cached entries kept: %s' % (source_failures, counts_after))
    else:
        fell_back = [h for h in host_failures if h[0] == 'raw.githubusercontent.com' and h[2] == 'cdn.jsdelivr.net']
        ok = report(bool(fell_back) and not source_failures and all_refreshed, 'T1 (b) blocked',
                    'raw.githubusercontent.com -> cdn.jsdelivr.net %d time(s), refreshed %s' % (len(fell_back), refreshed))
    return 0 if ok else 1


# ---- T2 / T3 downloads ----

class Server(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True


def make_handler(files, log_path, content_type):
    # Some ROMs (MIUI on the Redmi test device) split a large plain-HTTP download into ranged requests inside the app
    # process and hand the app an empty 204 when the server ignores Range, so the server answers ranges like a CDN.
    # A cut route cuts every request of the first CUT_TRANSFERS attempts; an attempt starts with a request without Range.
    # zh-CN: 部分 ROM (测试机 Redmi 的 MIUI) 会在应用进程内把较大的明文 HTTP 下载拆成多个 Range 请求, 服务器忽略 Range 时
    # zh-CN: 应用只拿到空的 204, 因此服务器像 CDN 一样应答 Range. cut 路由中断前 CUT_TRANSFERS 次尝试的全部请求,
    # zh-CN: 一次尝试从一个不带 Range 的请求开始.
    counters = {}
    attempts = {}
    lock = threading.Lock()

    class Handler(http.server.BaseHTTPRequestHandler):
        protocol_version = 'HTTP/1.1'

        def log_message(self, *a):
            pass

        def do_HEAD(self):
            self.answer(head=True)

        def do_GET(self):
            self.answer(head=False)

        def answer(self, head):
            parts = self.path.strip('/').split('/')
            if parts == ['reset']:
                with lock:
                    counters.clear()
                    attempts.clear()
                self.send_response(204)
                self.send_header('Content-Length', '0')
                self.end_headers()
                return
            route = parts[0] if parts else ''
            body = files.get(route)
            if body is None or len(parts) != 2:
                self.send_error(404)
                return
            total = len(body)
            first, last = 0, total - 1
            requested = self.headers.get('Range')
            match = re.fullmatch(r'bytes=(\d*)-(\d*)', (requested or '').strip())
            if match and (match.group(1) or match.group(2)):
                if match.group(1):
                    first = int(match.group(1))
                    last = min(int(match.group(2)), total - 1) if match.group(2) else total - 1
                else:
                    first = max(0, total - int(match.group(2)))
            with lock:
                index = counters.get(route, 0)
                counters[route] = index + 1
                if not head and not match:
                    attempts[route] = attempts.get(route, 0) + 1
                attempt = attempts.get(route, 0)
            span = last - first + 1
            cut = route == 'cut' and not head and attempt <= CUT_TRANSFERS
            limit = int(span * 0.4) if cut else span
            start = time.time()
            sent = 0
            aborted = False
            try:
                self.send_response(206 if match else 200)
                self.send_header('Content-Type', content_type)
                self.send_header('Accept-Ranges', 'bytes')
                self.send_header('Content-Length', str(span))
                if match:
                    self.send_header('Content-Range', 'bytes %d-%d/%d' % (first, last, total))
                if cut:
                    self.send_header('Connection', 'close')
                self.end_headers()
                step = 16384
                while not head and sent < limit:
                    chunk = body[first + sent:first + min(sent + step, limit)]
                    self.wfile.write(chunk)
                    sent += len(chunk)
                    if cut:
                        time.sleep(0.05)
                self.wfile.flush()
            except OSError:
                aborted = True
            if cut:
                self.close_connection = True
                try:
                    self.connection.shutdown(2)
                except OSError:
                    pass
            entry = {'route': route, 'n': index + 1, 'attempt': attempt, 'method': 'HEAD' if head else 'GET',
                     'start': round(start, 3), 'end': round(time.time(), 3), 'sent': sent, 'whole': head or sent == span,
                     'aborted': aborted, 'port': self.client_address[1], 'range': requested,
                     'ua': (self.headers.get('User-Agent') or '')[:60]}
            with lock, open(log_path, 'a', encoding='utf-8') as f:
                f.write(json.dumps(entry) + '\n')

    return Handler


def cmd_serve(args):
    files = {'cut': args.apk.read_bytes(), 'ok': args.apk.read_bytes(), 'short': args.short.read_bytes(),
             'notapk': args.short.read_bytes(), 'resigned': args.resigned.read_bytes()}
    # Random bytes of the same size, to tell a system that inspects APK downloads from the host's own handling.
    # zh-CN: 同样大小的随机字节, 用于区分系统对 APK 下载的拦截与宿主自身的处理.
    files['blob'] = os.urandom(len(files['ok']))
    adb(args.serial, 'reverse', 'tcp:%d' % args.port, 'tcp:%d' % args.port, check=True)
    server = Server(('127.0.0.1', args.port), make_handler(files, args.work / 'server.log', args.content_type))
    print('serving on %d: %s' % (args.port, {k: len(v) for k, v in files.items()}), flush=True)
    try:
        server.serve_forever()
    finally:
        adb(args.serial, 'reverse', '--remove', 'tcp:%d' % args.port)
    return 0


def cmd_point(args):
    cache, raw = read_cache(args.serial)
    original = args.work / 'index-cache-original.json'
    if not original.exists():
        original.write_bytes(raw)
    package = subprocess.run([str(args.aapt2), 'dump', 'packagename', str(args.apk)], capture_output=True,
                             text=True).stdout.strip()
    url = 'http://127.0.0.1:%d/%s/%s' % (args.port, args.route, APK_NAME)
    hits = 0
    for item in cache.get('items') or []:
        if item.get('packageName') == package and item.get('releases'):
            release = max(item['releases'], key=lambda r: r.get('versionCode') or 0)
            release['apkUrl'] = url
            release['apkSizeBytes'] = args.apk.stat().st_size
            release.pop('apkSha256', None)
            hits += 1
    now = int(time.time() * 1000)
    for source in list((cache.get('fetchedAtMs') or {}).keys()):
        cache['fetchedAtMs'][source] = now
    stop_host(args.serial)
    run_as_write(args.serial, CACHE, json.dumps(cache, ensure_ascii=False).encode('utf-8'), args.work)
    return 0 if report(hits == 1, 'point', '%s release -> /%s/ with size %d' % (package, args.route, args.apk.stat().st_size)) else 1


def cmd_install_url(args):
    log_path = args.work / 'server.log'
    seen = len(log_path.read_text(encoding='utf-8').splitlines()) if log_path.exists() else 0
    url = 'http://127.0.0.1:%d/%s/%s' % (args.port, args.case, APK_NAME)
    if not args.keep_counters:
        urllib.request.urlopen('http://127.0.0.1:%d/reset' % args.port, timeout=10).close()
    seen = len(log_path.read_text(encoding='utf-8').splitlines()) if log_path.exists() else seen
    if args.start_host:
        start_host(args.serial)
    run_js(args.serial, args.work, 'p1-install.js', INSTALL_JS.replace('%URL%', url))
    time.sleep(args.wait)
    shot(args.serial, args.work, 'install-%s' % args.case)
    lines = log_path.read_text(encoding='utf-8').splitlines()[seen:] if log_path.exists() else []
    requests = [json.loads(l) for l in lines]
    requests.sort(key=lambda r: r['start'])
    gaps = ['%.1f' % (b['start'] - a['end']) for a, b in zip(requests, requests[1:])]
    print('install-url %s: requests=%d sent=%s whole=%s aborted=%s ranges=%s gaps-s=%s ua=%s top=%s' % (
        args.case, len(requests), [r['sent'] for r in requests], [r['whole'] for r in requests],
        [r.get('aborted') for r in requests], sorted({str(r.get('range')) for r in requests}), gaps,
        sorted({r['ua'].split('/')[0] for r in requests}), top_activity(args.serial)))
    return 0


def server_requests(log_path, mark):
    lines = log_path.read_text(encoding='utf-8').splitlines()[mark:] if log_path.exists() else []
    return sorted((json.loads(l) for l in lines), key=lambda r: r['start'])


def client_kind(ua):
    if ua.startswith('AndroidDownloadManager'):
        return 'download-manager'
    return 'host' if ua.startswith('Dalvik') else 'browser'


def wait_for(timeout, condition, interval=1.5):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = condition()
        if value:
            return value
        time.sleep(interval)
    return None


def is_installer(activity):
    # The system installer or an installer plugin (3-Setup Installer confirms in its own activity): anything in front
    # of the host counts.
    # zh-CN: 系统安装器或安装器插件 (3-Setup Installer 在自身活动中确认): 宿主以外的前台界面都算.
    return bool(activity) and (HOST + '/') not in activity


def last_update(serial, package):
    found = re.search(r'lastUpdateTime=(.+)', shell(serial, 'dumpsys package %s' % package))
    return found.group(1).strip() if found else None


def cmd_walk(args):
    """T2 / T3 steps that need the maintainer on the phone; each step waits for the expected result.

    1 wizard: the APK release points at /cut/ and the lists load offline (cache fallback); the maintainer installs only
      that plugin in the wizard, picks "Other download methods" > "Download with the system download manager" in the
      summary and confirms an installer if one opens (an installer plugin with Shizuku installs silently).
    2 Plugin Center /cut/: the maintainer picks "Copy download link", then "Download with browser" (and confirms the
      browser download).
    3 /resigned/ with the plugin installed: no interaction, the signature check must stop before the installer.
    4 /ok/: the maintainer taps "Install" in the package dialog (and confirms a system installer if one opens);
      the package must be reinstalled.

    zh-CN: 需要维护者在手机上操作的 T2 / T3 步骤; 每步等待预期结果出现.
    """
    serial, work, log_path = args.serial, args.work, args.work / 'server.log'
    base = 'http://127.0.0.1:%d' % args.port
    installed = lambda: bool(shell(serial, 'pm path %s' % args.package).strip())
    results = []

    def reset():
        urllib.request.urlopen(base + '/reset', timeout=10).close()
        return len(log_path.read_text(encoding='utf-8').splitlines()) if log_path.exists() else 0

    def cut_attempts_done(mark):
        done = [r for r in server_requests(log_path, mark) if r['route'] == 'cut' and client_kind(r['ua']) == 'host'
                and not r.get('range') and r['method'] == 'GET']
        return len(done) >= CUT_TRANSFERS and time.time() - done[-1]['end'] > 3

    def summary(mark):
        requests = server_requests(log_path, mark)
        return ['%s#%d:%s:%d%s' % (r['route'], r.get('attempt', 0), r['ua'].split('/')[0][:24], r['sent'],
                                   '' if r['whole'] else '(cut)') for r in requests if r['method'] == 'GET']

    def external_whole(mark):
        # MIUI may hand a browser download to its download manager, so any client other than the host counts.
        # zh-CN: MIUI 的浏览器可能把下载交给下载管理器, 因此宿主以外的客户端都算.
        return [r for r in server_requests(log_path, mark)
                if r['route'] == 'cut' and r['method'] == 'GET' and client_kind(r['ua']) != 'host' and r['whole']]

    if '1' in args.steps:
        print('step 1 (wizard): uninstalled before=%s' % (not installed()), flush=True)
        point_args = argparse.Namespace(**vars(args))
        point_args.route = 'cut'
        cmd_point(point_args)
        mark = reset()
        # The first index read of a host process fetches online and would replace the pointed release, so Plugin
        # Center and the wizard load offline and fall back to the cache; Wi-Fi is back on before the download.
        # zh-CN: 宿主进程首次读取索引会联网获取并覆盖改指的发行版, 因此插件中心与向导在断网时加载并回退到缓存,
        # zh-CN: 下载开始前恢复 Wi-Fi.
        wifi_before = shell(serial, 'settings get global wifi_on').strip()
        try:
            wifi(serial, False)
            time.sleep(3)
            adb(serial, 'logcat', '-c')
            start_host(serial)
            run_js(serial, work, 'p1-open.js', WIZARD_JS)
            fell_back = wait_for(60, lambda: 'Failed to fetch official plugin index' in adb(
                serial, 'logcat', '-d', '-s', '%s:*' % TAG).stdout.decode('utf-8', 'replace'))
        finally:
            if wifi_before == '1':
                wifi(serial, True)
        print('step 1: wizard open (cache fallback %s), waiting for the maintainer' % bool(fell_back), flush=True)
        if wait_for(args.step_timeout, lambda: cut_attempts_done(mark)):
            time.sleep(2)
            shot(serial, work, 'walk-1-summary')
        route = wait_for(args.step_timeout, lambda: 'ui' if is_installer(top_activity(serial)) else (
            'silent' if installed() else None))
        if route == 'ui':
            shot(serial, work, 'walk-1-installer')
        ok = route and wait_for(args.step_timeout, installed)
        requests = summary(mark)
        dm_whole = bool(external_whole(mark))
        results.append(report(bool(ok) and dm_whole, 'walk 1 wizard -> system download manager -> installed',
                              'requests %s, route %s, installed %s' % (requests, route, bool(ok))))
    if '2' in args.steps:
        mark = reset()
        start_host(serial)
        run_js(serial, work, 'p1-install.js', INSTALL_JS.replace('%URL%', '%s/cut/%s' % (base, APK_NAME)))
        print('step 2: Plugin Center download started, waiting for the maintainer', flush=True)
        if wait_for(args.step_timeout, lambda: cut_attempts_done(mark)):
            time.sleep(1)
            shot(serial, work, 'walk-2-dialog')
        browser = wait_for(args.step_timeout, lambda: external_whole(mark))
        time.sleep(3)
        shot(serial, work, 'walk-2-browser')
        requests = summary(mark)
        results.append(report(bool(browser), 'walk 2 Plugin Center cut -> copy link, browser download',
                              'requests %s, top %s' % (requests, top_activity(serial))))
    if '3' in args.steps and not installed():
        # Without the official package installed the re-signed one would be a first install and open the installer.
        # zh-CN: 未安装官方包时重签名包属于首次安装, 会打开安装器, 因此跳过.
        results.append(report(False, 'walk 3 resigned package', 'skipped: %s is not installed' % args.package))
    elif '3' in args.steps:
        mark = reset()
        start_host(serial)
        run_js(serial, work, 'p1-install.js', INSTALL_JS.replace('%URL%', '%s/resigned/%s' % (base, APK_NAME)))
        time.sleep(10)
        shot(serial, work, 'walk-3-resigned')
        top = top_activity(serial)
        requests = summary(mark)
        results.append(report(bool(requests) and not is_installer(top), 'walk 3 resigned package',
                              'requests %s, top %s' % (requests, top)))
    if '4' in args.steps:
        mark = reset()
        updated_before = last_update(serial, args.package)
        start_host(serial)
        run_js(serial, work, 'p1-install.js', INSTALL_JS.replace('%URL%', '%s/ok/%s' % (base, APK_NAME)))
        # Judge only after the download: a screen left in front by the previous step is not an installer.
        # zh-CN: 下载完成后才判定: 上一步留在前台的界面不是安装器.
        fetched = wait_for(120, lambda: [r for r in server_requests(log_path, mark)
                                         if r['route'] == 'ok' and r['method'] == 'GET' and r['whole']])
        time.sleep(2)
        shot(serial, work, 'walk-4-prompt')
        print('step 4: waiting for the maintainer to install from the package dialog', flush=True)
        # An installer plugin with Shizuku or root installs without an interface; otherwise the system installer opens.
        # zh-CN: 安装器插件在有 Shizuku 或 Root 时无界面安装; 否则打开系统安装器.
        route = fetched and wait_for(args.step_timeout, lambda: 'ui' if is_installer(top_activity(serial)) else (
            'silent' if last_update(serial, args.package) != updated_before else None))
        if route == 'ui':
            shot(serial, work, 'walk-4-installer')
        reinstalled = route and wait_for(args.step_timeout, lambda: last_update(serial, args.package) != updated_before)
        time.sleep(3)
        shot(serial, work, 'walk-4-after')
        results.append(report(bool(reinstalled), 'walk 4 normal package installs',
                              'requests %s, route %s, lastUpdateTime %s -> %s' % (
                                  summary(mark), route, updated_before, last_update(serial, args.package))))
    return 0 if all(results) else 1


def cmd_shot(args):
    shot(args.serial, args.work, args.name)
    print('top=%s' % top_activity(args.serial))
    return 0


def cmd_cleanup(args):
    adb(args.serial, 'shell', 'rm', '-rf', DEVICE_DIR, TMP)
    adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-f', BLOCK_FILE)
    adb(args.serial, 'reverse', '--remove-all')
    print('cleanup done')
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8765)
    parser.add_argument('--wait', type=float, default=30)
    parser.add_argument('--aapt2', type=pathlib.Path, default=pathlib.Path('aapt2'))
    sub = parser.add_subparsers(dest='command', required=True)
    sub.add_parser('backup')
    p = sub.add_parser('install-host')
    p.add_argument('apk', type=pathlib.Path)
    sub.add_parser('restore-host')
    p = sub.add_parser('index')
    p.add_argument('mode', choices=['normal', 'offline', 'blocked'])
    p.add_argument('--wizard', action='store_true')
    p.add_argument('--refresh', action='store_true', help='pull to refresh after --wait and take two more screenshots')
    p.add_argument('--drop-cache', action='store_true', help='start without an index cache (written back afterwards)')
    p = sub.add_parser('serve')
    p.add_argument('--apk', type=pathlib.Path, required=True)
    p.add_argument('--short', type=pathlib.Path, required=True)
    p.add_argument('--resigned', type=pathlib.Path, required=True)
    p.add_argument('--content-type', default='application/vnd.android.package-archive')
    p = sub.add_parser('point')
    p.add_argument('--apk', type=pathlib.Path, required=True)
    p.add_argument('--route', choices=['short', 'cut'], default='short')
    p = sub.add_parser('walk')
    p.add_argument('--apk', type=pathlib.Path, required=True, help='the APK served by the server as /ok/ and /cut/')
    p.add_argument('--package', required=True, help='package name of --apk')
    p.add_argument('--step-timeout', type=float, default=360)
    p.add_argument('--steps', default='1234')
    p = sub.add_parser('install-url')
    p.add_argument('case', choices=['cut', 'ok', 'short', 'notapk', 'resigned'])
    p.add_argument('--start-host', action='store_true')
    p.add_argument('--keep-counters', action='store_true', help='do not reset the request counters of the server first')
    p = sub.add_parser('shot')
    p.add_argument('name')
    sub.add_parser('cleanup')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    return globals()['cmd_' + args.command.replace('-', '_')](args)


if __name__ == '__main__':
    sys.exit(main())
