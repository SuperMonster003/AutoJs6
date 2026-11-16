"""Device check for plugin-center P1 (T16) and P2: the package store, resumed downloads, conditional requests, and the
download manager with its install coordinator on a device.

Usage: py -3.12 -I -u tools/plugin-center/pc_device_check.py -s SERIAL --work DIR COMMAND [options]

  make-apk --package P --size-mb N --out FILE
                          builds a signed test APK of about N MB (a stored random asset) with build-tools from the SDK
  serve NAME=APK [NAME=APK ...] [--port 8766]
                          local HTTP/1.1 server for the device (adb reverse), one JSON line per request in WORK/server.log
                          (method, route, Range, If-Range, If-None-Match, status, bytes sent). Every file has an ETag and a
                          Last-Modified. Routes per NAME: /ok/NAME (Range and If-Range honoured), /cut1/NAME (the first
                          request without Range is cut at 40 %, everything later is whole), /gh/NAME (If-Range ignored,
                          like the release assets of GitHub), /plain/NAME (no ETag, no Last-Modified), /slow/NAME (as /ok/,
                          16 KiB every 200 ms, so a download lasts long enough to rotate the screen or leave the page)
  point NAME --apk APK [--fake-signer] [--route ok|slow|cut1]
                          points the cached index release of the package of APK at /ROUTE/NAME (size and SHA-256 of APK,
                          signers read from APK, or replaced by a made-up one with --fake-signer) and marks the cache fresh
  scenario a|b|c|d|e|f|g|h [--name NAME ...]
                          a: download, cancel the package dialog, install again: 0 GET requests the second time
                          b: /cut1/: the retry asks for Range: bytes=N- and receives exactly the remaining bytes
                          c: one byte of the cached package changed: detected, deleted and downloaded again whole
                          d: verification time of a cache hit for each --name (the 30 MB and 250 MB test packages)
                          e: install from a URL the index does not list (/gh/, no SHA-256) twice: the second request is
                             conditional and answered 304; /plain/ (no validators) downloads whole both times
                          f: after point --fake-signer: the package is refused as signed by an undeclared certificate (T11)
                             and leaves the store
                          g: after point --route slow (P2.4): the screen rotates in the middle of the download, the download
                             goes on (one GET with every byte) and the recreated page installs the package (system installer
                             confirmed here), the store deletes it and no copy appears in cache/from_uri (D11)
                          h: after point --route slow (P2.2, D5): Plugin Center is closed in the middle of the download, the
                             package rests as downloaded without an installer; installing again needs no request, and a
                             cancelled installer leaves it downloaded with the reason
  cleanup                 removes the device directory, the adb reverse rule and the package store of the host

Each scenario prints PASS / FAIL with its key numbers. The host must be a debuggable build (run-as); the package dialog or
the system installer is dismissed with the back key, scenario g presses "Install" of the system installer, and scenarios
allow "install unknown apps" for the host with appops: only on a temporary AVD (-s emulator-*).
zh-CN: plugin-center P1 / P2 设备检查: 安装包仓库, 断点续传, 条件请求, 下载管理器与安装协调器. 安装包对话框或系统安装器用返回键关闭, 场景 g 点按系统
安装器的 "安装", 场景会用 appops 允许宿主安装未知应用: 仅用于会话自建的临时 AVD.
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
p1.DEVICE_DIR = '/sdcard/Download/aj6-pc-p1'
p1.TMP = '/data/local/tmp/aj6-pc-p1.tmp'

HOST = p1.HOST
STORE = 'cache/plugin_dl'
TAG = 'PluginPackageStore'
CUT_FRACTION = 0.4
SLOW_CHUNK = 16384
SLOW_PAUSE = 0.2
INSTALLER_PACKAGES = ('com.google.android.packageinstaller', 'com.android.packageinstaller')

INSTALL_JS = p1.OPEN_JS + """
var url = '%URL%';
var sha = %SHA%;
var block = new Packages.kotlin.jvm.functions.Function2({ invoke: function (scope, cont) {
    return org.autojs.autojs.core.plugin.center.PluginInstaller.INSTANCE.installFromUrlWithPrompt(act, url, sha, cont);
} });
Packages.kotlinx.coroutines.BuildersKt.launch(
    Packages.androidx.lifecycle.LifecycleOwnerKt.getLifecycleScope(act),
    Packages.kotlinx.coroutines.Dispatchers.getMain(), Packages.kotlinx.coroutines.CoroutineStart.DEFAULT, block);
sleep(1500);
"""


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            digest.update(chunk)
    return digest.hexdigest()


# ---- make-apk ----

def sdk_dir():
    for line in pathlib.Path('local.properties').read_text(encoding='utf-8').splitlines():
        if line.startswith('sdk.dir='):
            return pathlib.Path(line.split('=', 1)[1].replace('\\:', ':').replace('\\\\', '\\'))
    sys.exit('sdk.dir not found in local.properties (run from the repository root)')


def newest(path):
    return sorted(path.iterdir(), key=lambda p: [int(x) if x.isdigit() else 0 for x in re.split(r'[.-]', p.name)])[-1]


def cmd_make_apk(args):
    sdk = sdk_dir()
    tools = newest(sdk / 'build-tools')
    platform = newest(sdk / 'platforms') / 'android.jar'
    work = args.work / ('apk-%s' % args.package)
    work.mkdir(parents=True, exist_ok=True)
    manifest = work / 'AndroidManifest.xml'
    manifest.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s" '
        'android:versionCode="1" android:versionName="1.0">\n'
        '  <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="33" />\n'
        '  <application android:label="pc-p1 test" android:hasCode="false" />\n'
        '</manifest>\n' % args.package, encoding='utf-8')
    base = work / 'base.apk'
    run([str(tools / 'aapt2.exe'), 'link', '-o', str(base), '--manifest', str(manifest), '-I', str(platform)])
    with zipfile.ZipFile(base, 'a', compression=zipfile.ZIP_STORED) as z:
        z.writestr(zipfile.ZipInfo('assets/blob.bin'), os.urandom(args.size_mb * 1024 * 1024), compress_type=zipfile.ZIP_STORED)
    aligned = work / 'aligned.apk'
    run([str(tools / 'zipalign.exe'), '-f', '-p', '4', str(base), str(aligned)])
    keystore = pathlib.Path.home() / '.android' / 'debug.keystore'
    run([str(tools / 'apksigner.bat'), 'sign', '--ks', str(keystore), '--ks-pass', 'pass:android', '--key-pass', 'pass:android',
         '--ks-key-alias', 'androiddebugkey', '--out', str(args.out), str(aligned)])
    for f in (base, aligned, manifest):
        f.unlink()
    work.rmdir()
    print('make-apk %s: %d B sha256=%s' % (args.out.name, args.out.stat().st_size, sha256_file(args.out)[:12]))
    return 0


def run(command):
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        sys.exit('%s failed: %s' % (pathlib.Path(command[0]).name, (result.stderr or result.stdout).strip()[-300:]))


# ---- serve ----

class Server(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True


def make_handler(files, log_path):
    """files: NAME -> (bytes, etag, last-modified)."""
    lock = threading.Lock()
    cut_done = set()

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
                    cut_done.clear()
                self.send_response(204)
                self.send_header('Content-Length', '0')
                self.end_headers()
                return
            if len(parts) != 2 or parts[1] not in files or parts[0] not in ('ok', 'cut1', 'gh', 'plain', 'slow'):
                self.send_error(404)
                return
            route, name = parts
            body, etag, modified = files[name]
            validators = route != 'plain'
            total = len(body)
            requested = self.headers.get('Range')
            if_range = self.headers.get('If-Range')
            if_none_match = self.headers.get('If-None-Match')
            if_modified_since = self.headers.get('If-Modified-Since')
            status, first = 200, 0
            if validators and ((if_none_match and if_none_match == etag) or (not if_none_match and if_modified_since == modified)):
                status = 304
            else:
                match = re.fullmatch(r'bytes=(\d+)-', (requested or '').strip())
                if match:
                    current = route == 'gh' or not if_range or if_range in (etag, modified)
                    if current:
                        first = int(match.group(1))
                        status = 416 if first >= total else 206
            span = 0 if status in (304, 416) else total - first
            with lock:
                cut = route == 'cut1' and not head and not requested and name not in cut_done and status == 200
                if cut:
                    cut_done.add(name)
            limit = int(span * CUT_FRACTION) if cut else span
            sent, aborted = 0, False
            start = time.time()
            try:
                self.send_response(status)
                self.send_header('Content-Type', 'application/vnd.android.package-archive')
                self.send_header('Accept-Ranges', 'bytes')
                self.send_header('Content-Length', str(span))
                if validators:
                    self.send_header('ETag', etag)
                    self.send_header('Last-Modified', modified)
                if status == 206:
                    self.send_header('Content-Range', 'bytes %d-%d/%d' % (first, total - 1, total))
                if status == 416:
                    self.send_header('Content-Range', 'bytes */%d' % total)
                if cut:
                    self.send_header('Connection', 'close')
                self.end_headers()
                step = SLOW_CHUNK if route == 'slow' else 65536
                while not head and sent < limit:
                    chunk = body[first + sent:first + min(sent + step, limit)]
                    self.wfile.write(chunk)
                    sent += len(chunk)
                    if cut:
                        time.sleep(0.02)
                    elif route == 'slow':
                        self.wfile.flush()
                        time.sleep(SLOW_PAUSE)
                self.wfile.flush()
            except OSError:
                aborted = True
            if cut:
                self.close_connection = True
                try:
                    self.connection.shutdown(2)
                except OSError:
                    pass
            entry = {'route': route, 'name': name, 'method': 'HEAD' if head else 'GET', 'status': status, 'start': round(start, 3),
                     'end': round(time.time(), 3), 'sent': sent, 'span': span, 'total': total, 'cut': cut, 'aborted': aborted,
                     'range': requested, 'if_range': if_range, 'if_none_match': if_none_match, 'if_modified_since': if_modified_since}
            with lock, open(log_path, 'a', encoding='utf-8') as f:
                f.write(json.dumps(entry) + '\n')

    return Handler


def cmd_serve(args):
    files = {}
    for spec in args.files:
        name, path = spec.split('=', 1)
        data = pathlib.Path(path).read_bytes()
        etag = '"%s"' % hashlib.sha256(data).hexdigest()[:16]
        modified = email.utils.formatdate(pathlib.Path(path).stat().st_mtime, usegmt=True)
        files[name] = (data, etag, modified)
    p1.adb(args.serial, 'reverse', 'tcp:%d' % args.port, 'tcp:%d' % args.port, check=True)
    server = Server(('127.0.0.1', args.port), make_handler(files, args.work / 'server.log'))
    print('serving on %d: %s' % (args.port, {k: len(v[0]) for k, v in files.items()}), flush=True)
    try:
        server.serve_forever()
    finally:
        p1.adb(args.serial, 'reverse', '--remove', 'tcp:%d' % args.port)
    return 0


# ---- device helpers ----

def requests_since(work, mark):
    path = work / 'server.log'
    lines = path.read_text(encoding='utf-8').splitlines()[mark:] if path.exists() else []
    return sorted((json.loads(l) for l in lines), key=lambda r: r['start'])


def log_mark(work):
    path = work / 'server.log'
    return len(path.read_text(encoding='utf-8').splitlines()) if path.exists() else 0


def store_log(serial):
    return p1.adb(serial, 'logcat', '-d', '-s', '%s:*' % TAG).stdout.decode('utf-8', 'replace').splitlines()


def wait_log(serial, pattern, timeout):
    deadline = time.time() + timeout
    while time.time() < deadline:
        for line in store_log(serial):
            m = re.search(pattern, line)
            if m:
                return m
        time.sleep(1)
    return None


def install(args, route, name, sha, wait_pattern, timeout=180):
    """Starts an installation of /ROUTE/NAME and waits for a store log line; then dismisses the package dialog."""
    p1.adb(args.serial, 'logcat', '-c')
    url = 'http://127.0.0.1:%d/%s/%s' % (args.port, route, name)
    p1.run_js(args.serial, args.work, 'pc-install.js', INSTALL_JS.replace('%URL%', url).replace('%SHA%', "'%s'" % sha if sha else 'null'))
    found = wait_log(args.serial, wait_pattern, timeout)
    shot_name = 'scenario-%s-%s-%d' % (route, name, int(time.time()))
    # The package dialog appears after the copy into the installer cache; give it time, then close it.
    # zh-CN: 安装包对话框在复制到安装缓存后出现; 等待片刻再关闭.
    time.sleep(args.dialog_wait)
    p1.shot(args.serial, args.work, shot_name)
    p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    time.sleep(1)
    return found


def store_entries(serial):
    listing = p1.adb(serial, 'shell', 'run-as', HOST, 'ls', '-l', STORE + '/*').stdout.decode('utf-8', 'replace')
    return listing


def pointed(args, name, apk, route='ok'):
    """True when the cached index still points the package of APK at /ROUTE/NAME (an index refresh replaces it)."""
    cache, _ = p1.read_cache(args.serial)
    url = 'http://127.0.0.1:%d/%s/%s' % (args.port, route, name)
    sha = sha256_file(apk)
    return any(r.get('apkUrl') == url and r.get('apkSha256') == sha for item in (cache or {}).get('items') or [] for r in item.get('releases') or [])


def files_of(args):
    return {spec.split('=', 1)[0]: pathlib.Path(spec.split('=', 1)[1]) for spec in args.files}


# ---- scenarios ----

def scenario_a(args):
    name = args.name[0]
    apk = files_of(args)[name]
    sha = sha256_file(apk)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (STORE, sha))
    p1.start_host(args.serial)
    mark = log_mark(args.work)
    first = install(args, 'ok', name, sha, r'Plugin package %s downloaded: (\d+) B' % sha[:12])
    first_gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    if any('goes to the installer' in line for line in store_log(args.serial)):
        # After point the index release goes through the download manager (P2) to the system installer, which reports a
        # cancelled installer 3 s after the page returns (AndroidInstallRoute); an earlier request joins that installation.
        # zh-CN: point 之后索引发布经下载管理器 (P2) 交给系统安装器, 页面返回 3 s 后才判定安装器被取消 (AndroidInstallRoute); 更早的请求会并入那次安装.
        time.sleep(5)
    mark = log_mark(args.work)
    second = install(args, 'ok', name, sha, r'hit %s \((\d+) B\) verified in (\d+) ms' % sha)
    second_gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    refused = re.search(r'check failed: key=%s' % sha[:12], chr(10).join(store_log(args.serial)))
    return p1.report(bool(first) and bool(second) and len(first_gets) == 1 and not second_gets and not refused, 'P1.7 a reinstall after cancel',
                     'first: GET=%d sent=%s; second: GET=%d, hit verified in %s ms; index expectation (size, SHA-256, signers) in use: %s' % (
                         len(first_gets), [r['sent'] for r in first_gets], len(second_gets), second.group(2) if second else '?',
                         pointed(args, name, apk)))


def scenario_b(args):
    name = args.name[0]
    apk = files_of(args)[name]
    sha = sha256_file(apk)
    size = apk.stat().st_size
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (STORE, sha))
    urllib.request.urlopen('http://127.0.0.1:%d/reset' % args.port, timeout=10).close()
    p1.start_host(args.serial)
    mark = log_mark(args.work)
    done = install(args, 'cut1', name, sha, r'Plugin package %s downloaded: (\d+) B \(resumed\)' % sha[:12])
    gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    # With point --route cut1 the index release goes through the download manager (P2), whose retry resumes it.
    # zh-CN: 先执行 point --route cut1 时, 索引发布经下载管理器 (P2) 下载, 由其重试续传.
    managed = any('goes to the installer' in line or 'no install host' in line for line in store_log(args.serial))
    ok = len(gets) == 2 and gets[0]['cut'] and gets[1]['status'] == 206
    first_sent = gets[0]['sent'] if gets else 0
    expected_range = 'bytes=%d-' % first_sent
    ok = ok and gets[1]['range'] == expected_range and gets[1]['sent'] == size - first_sent and bool(done)
    return p1.report(ok, 'P1.7 b resume after a cut', 'download manager: %s; requests %s; first sent %d of %d, retry Range %s If-Range %s sent %s (remaining %d)' % (
        managed, [(r['status'], r['sent']) for r in gets], first_sent, size, gets[1]['range'] if len(gets) > 1 else None,
        gets[1]['if_range'] if len(gets) > 1 else None, gets[1]['sent'] if len(gets) > 1 else None, size - first_sent))


def scenario_c(args):
    name = args.name[0]
    apk = files_of(args)[name]
    sha = sha256_file(apk)
    size = apk.stat().st_size
    target = '%s/%s/package.apk' % (STORE, sha)
    present = p1.adb(args.serial, 'shell', 'run-as', HOST, 'ls', target).returncode == 0
    if not present:
        return p1.report(False, 'P1.7 c changed byte', 'no cached package: run scenario a first')
    # Flip one byte in the middle of the cached package. zh-CN: 改动缓存安装包中间的 1 个字节.
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'sh', '-c',
           "'printf X | dd of=%s bs=1 seek=%d conv=notrunc 2>/dev/null'" % (target, size // 2))
    p1.start_host(args.serial)
    mark = log_mark(args.work)
    p1.adb(args.serial, 'logcat', '-c')
    done = install(args, 'ok', name, sha, r'Plugin package %s downloaded: (\d+) B' % sha[:12])
    log = '\n'.join(store_log(args.serial))
    detected = re.search(r'cached %s hashed to ([0-9a-f]{64}), deleted' % sha, log)
    gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    ok = bool(detected) and bool(done) and len(gets) == 1 and gets[0]['sent'] == size and not gets[0]['range']
    return p1.report(ok, 'P1.7 c changed byte', 'detected %s, then GET=%d sent=%s range=%s' % (
        bool(detected), len(gets), [r['sent'] for r in gets], [r['range'] for r in gets]))


def scenario_d(args):
    ok = True
    for name in args.name:
        apk = files_of(args)[name]
        sha = sha256_file(apk)
        size = apk.stat().st_size
        p1.start_host(args.serial)
        present = p1.adb(args.serial, 'shell', 'run-as', HOST, 'ls', '%s/%s/package.apk' % (STORE, sha)).returncode == 0
        if not present:
            install(args, 'ok', name, sha, r'Plugin package %s downloaded: (\d+) B' % sha[:12], timeout=600)
        times = []
        for _ in range(args.repeat):
            mark = log_mark(args.work)
            hit = install(args, 'ok', name, sha, r'hit %s \((\d+) B\) verified in (\d+) ms' % sha, timeout=300)
            gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
            if hit and not gets:
                times.append(int(hit.group(2)))
            else:
                ok = False
        ok = ok and len(times) == args.repeat
        p1.report(len(times) == args.repeat, 'P1.7 d hit verification %s' % name,
                  '%d B (%.1f MB): %s ms' % (size, size / 1e6, times))
    return ok


def scenario_e(args):
    # /gh/ is a URL the index does not list, so the package is a URL package even while point is in effect.
    # zh-CN: 索引中没有 /gh/ 地址, 因此即使 point 生效, 该安装包也按 URL 安装包处理.
    name = args.name[0]
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'sh', '-c', "'rm -rf %s/url-*'" % STORE)
    p1.start_host(args.serial)
    mark = log_mark(args.work)
    install(args, 'gh', name, None, r'Plugin package url-[0-9a-f]{8} downloaded: (\d+) B')
    first = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    mark = log_mark(args.work)
    confirmed = install(args, 'gh', name, None, r'the server confirmed the cached package \(304\)')
    second = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    mark = log_mark(args.work)
    install(args, 'plain', name, None, r'Plugin package url-[0-9a-f]{8} downloaded: (\d+) B')
    install(args, 'plain', name, None, r'Plugin package url-[0-9a-f]{8} downloaded: (\d+) B')
    plain = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    ok = (len(first) == 1 and first[0]['status'] == 200 and len(second) == 1 and second[0]['status'] == 304 and bool(confirmed)
          and second[0]['if_none_match'] is not None and len(plain) == 2 and all(r['status'] == 200 and not r['if_none_match'] for r in plain))
    return p1.report(ok, 'P1.4 e URL package', 'first %s, again %s (If-None-Match %s), without validators %s' % (
        [r['status'] for r in first], [(r['status'], r['sent']) for r in second], second[0]['if_none_match'] if second else None,
        [(r['status'], r['sent']) for r in plain]))


def scenario_f(args):
    name = args.name[0]
    apk = files_of(args)[name]
    sha = sha256_file(apk)
    if not pointed(args, name, apk):
        return p1.report(False, 'P1.6 f undeclared signer', 'the index cache does not point at /ok/%s: run point --fake-signer first' % name)
    p1.start_host(args.serial)
    found = install(args, 'ok', name, sha, r'check failed: key=%s, problem=(\w+)' % sha[:12])
    left = p1.adb(args.serial, 'shell', 'run-as', HOST, 'ls', '%s/%s/package.apk' % (STORE, sha)).returncode == 0
    ok = bool(found) and found.group(1) == 'UndeclaredSigner' and not left
    return p1.report(ok, 'P1.6 f undeclared signer', 'problem %s, package left in the store: %s' % (found.group(1) if found else None, left))


def package_of(apk):
    return subprocess.run([str(newest(sdk_dir() / 'build-tools') / 'aapt2.exe'), 'dump', 'packagename', str(apk)],
                          capture_output=True, text=True).stdout.strip()


def installed_version(serial, package):
    out = p1.adb(serial, 'shell', 'pm', 'list', 'packages', '--show-versioncode', package).stdout.decode('utf-8', 'replace')
    m = re.search(r'package:%s versionCode:(\d+)' % re.escape(package), out)
    return int(m.group(1)) if m else None


def wait_for(check, timeout, step=0.5):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = check()
        if value:
            return value
        time.sleep(step)
    return None


def installer_on_top(serial):
    return any(pkg in p1.top_activity(serial) for pkg in INSTALLER_PACKAGES)


def press_install(serial, work):
    """Presses the positive button of the system installer (temporary AVD only). zh-CN: 点按系统安装器的确认按钮 (仅临时 AVD)."""
    p1.adb(serial, 'shell', 'uiautomator', 'dump', '/data/local/tmp/aj6-pc-ui.xml')
    xml = p1.adb(serial, 'shell', 'cat', '/data/local/tmp/aj6-pc-ui.xml').stdout.decode('utf-8', 'replace')
    p1.adb(serial, 'shell', 'rm', '-f', '/data/local/tmp/aj6-pc-ui.xml')
    m = re.search(r'resource-id="android:id/button1"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m:
        return False
    x1, y1, x2, y2 = map(int, m.groups())
    p1.adb(serial, 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))
    return True


def from_uri_imports(serial):
    out = p1.adb(serial, 'shell', 'run-as', HOST, 'ls', 'cache/from_uri').stdout.decode('utf-8', 'replace')
    return sorted(line.strip() for line in out.splitlines() if line.strip().startswith('import-'))


def start_slow_install(args, name, sha):
    url = 'http://127.0.0.1:%d/slow/%s' % (args.port, name)
    p1.run_js(args.serial, args.work, 'pc-install.js', INSTALL_JS.replace('%URL%', url).replace('%SHA%', "'%s'" % sha))


def prepare_slow(args, name):
    apk = files_of(args)[name]
    sha = sha256_file(apk)
    package = package_of(apk)
    if not pointed(args, name, apk, route='slow'):
        return None
    p1.adb(args.serial, 'shell', 'pm', 'uninstall', package)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', '%s/%s' % (STORE, sha))
    p1.start_host(args.serial)
    p1.adb(args.serial, 'logcat', '-c')
    return apk, sha, package


def scenario_g(args):
    name = args.name[0]
    prepared = prepare_slow(args, name)
    if prepared is None:
        return p1.report(False, 'P2.4 g rotation', 'the index cache does not point at /slow/%s: run point --route slow first' % name)
    apk, sha, package = prepared
    size = apk.stat().st_size
    imports_before = from_uri_imports(args.serial)
    mark = log_mark(args.work)
    start_slow_install(args, name, sha)
    time.sleep(args.rotate_after)
    p1.shot(args.serial, args.work, 'g-before-rotation')
    p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
    p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'user_rotation', '1')
    rotated_at = time.time()
    try:
        downloaded = wait_log(args.serial, r'Plugin package %s downloaded: (\d+) B' % sha[:12], 180)
        installer = wait_for(lambda: installer_on_top(args.serial), 30)
        if installer:
            time.sleep(1.5)
            p1.shot(args.serial, args.work, 'g-installer-after-rotation')
        pressed = bool(installer) and press_install(args.serial, args.work)
        version = wait_for(lambda: installed_version(args.serial, package), 90)
        # The installer's result screen goes with the back key; the coordinator waits for the page to come back.
        # zh-CN: 安装器的结果页用返回键关闭; 协调器等待页面回到前台.
        time.sleep(1.5)
        if installer_on_top(args.serial):
            p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
        done = wait_log(args.serial, r'Plugin %s installed at version (\d+)' % re.escape(package), 30)
    finally:
        p1.adb(args.serial, 'shell', 'settings', 'put', 'system', 'user_rotation', '0')
    gets = [r for r in requests_since(args.work, mark) if r['method'] == 'GET' and r['route'] == 'slow']
    left = p1.adb(args.serial, 'shell', 'run-as', HOST, 'ls', '%s/%s' % (STORE, sha)).returncode == 0
    imports_after = from_uri_imports(args.serial)
    during = bool(gets) and gets[0]['start'] < rotated_at < gets[0]['end']
    ok = (bool(downloaded) and len(gets) == 1 and gets[0]['sent'] == size and not gets[0]['aborted'] and during and pressed
          and version is not None and bool(done) and not left and imports_after == imports_before)
    return p1.report(ok, 'P2.4 g rotation during the download', (
        'GET=%d %s; rotated %.1f s after the request started (lasted %.1f s); installer after rotation: %s, pressed: %s; '
        'installed version %s, coordinator: %s; store entry left: %s; from_uri copies %d -> %d') % (
        len(gets), [(r['status'], r['sent'], r['aborted']) for r in gets], (rotated_at - gets[0]['start']) if gets else -1,
        (gets[0]['end'] - gets[0]['start']) if gets else -1, bool(installer), pressed, version, bool(done), left,
        len(imports_before), len(imports_after)))


def scenario_h(args):
    name = args.name[0]
    prepared = prepare_slow(args, name)
    if prepared is None:
        return p1.report(False, 'P2.2 h left page', 'the index cache does not point at /slow/%s: run point --route slow first' % name)
    apk, sha, package = prepared
    size = apk.stat().st_size
    mark = log_mark(args.work)
    start_slow_install(args, name, sha)
    time.sleep(args.rotate_after)
    # Back twice: the download dialog cannot be cancelled, the first back reaches nothing; the page closes.
    # zh-CN: 按两次返回键: 下载对话框不可取消, 第一次不起作用; 之后页面关闭.
    p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    time.sleep(0.5)
    p1.adb(args.serial, 'shell', 'am', 'start', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME')
    left_at = time.time()
    rested = wait_log(args.serial, r'Plugin package of %s is downloaded, no install host is shown' % re.escape(package), 180)
    installer_shown = installer_on_top(args.serial)
    first = [r for r in requests_since(args.work, mark) if r['method'] == 'GET' and r['route'] == 'slow']
    mark = log_mark(args.work)
    # Installing again (Plugin Center in front) needs no request; the installer is cancelled with the back key.
    # zh-CN: 再次安装 (插件中心在前台) 无需请求; 用返回键取消安装器.
    p1.adb(args.serial, 'logcat', '-c')
    start_slow_install(args, name, sha)
    hit = wait_log(args.serial, r'hit %s \((\d+) B\) verified in (\d+) ms' % sha, 60)
    installer = wait_for(lambda: installer_on_top(args.serial), 30)
    time.sleep(1.5)
    p1.adb(args.serial, 'shell', 'input', 'keyevent', '4')
    meta = wait_for(lambda: re.search(r'"lastInstallFailure":\s*"([^"]*)"', p1.adb(
        args.serial, 'shell', 'run-as', HOST, 'cat', '%s/%s/meta.json' % (STORE, sha)).stdout.decode('utf-8', 'replace')), 20)
    second = [r for r in requests_since(args.work, mark) if r['method'] == 'GET']
    kept = p1.adb(args.serial, 'shell', 'run-as', HOST, 'ls', '%s/%s/package.apk' % (STORE, sha)).returncode == 0
    during = bool(first) and first[0]['start'] < left_at < first[0]['end']
    ok = (bool(rested) and not installer_shown and len(first) == 1 and first[0]['sent'] == size and during and bool(hit) and not second
          and bool(installer) and bool(meta) and kept and installed_version(args.serial, package) is None)
    return p1.report(ok, 'P2.2 h left page, downloaded, install again', (
        'left %.1f s into the download; rested as downloaded: %s, installer while away: %s; GET=%d %s; again: GET=%d, hit %s ms, '
        'installer: %s, cancelled -> reason "%s", package kept: %s') % (
        (left_at - first[0]['start']) if first else -1, bool(rested), installer_shown, len(first), [(r['status'], r['sent']) for r in first],
        len(second), hit.group(2) if hit else '?', bool(installer), meta.group(1) if meta else None, kept))


def cmd_scenario(args):
    if not args.serial.startswith('emulator-'):
        sys.exit('scenarios press the back key and are meant for a temporary AVD (emulator-*)')
    # The system installer path asks for "install unknown apps" first; allowed here so no settings page comes in between.
    # zh-CN: 系统安装器路径会先请求 "安装未知应用"; 此处预先允许, 避免中途出现设置页.
    p1.adb(args.serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'allow')
    return 0 if globals()['scenario_' + args.which](args) else 1


def signers_of(apk):
    """SHA-256 of the signing certificates of APK, as the index declares them (signerSha256)."""
    tools = newest(sdk_dir() / 'build-tools')
    out = subprocess.run([str(tools / 'apksigner.bat'), 'verify', '--print-certs', str(apk)], capture_output=True, text=True).stdout
    return sorted(set(m.lower() for m in re.findall(r'certificate SHA-256 digest: ([0-9a-fA-F]{64})', out)))


def cmd_point(args):
    cache, raw = p1.read_cache(args.serial)
    if cache is None:
        sys.exit('no index cache on the device: open Plugin Center once with a working network first')
    package = package_of(args.apk)
    url = 'http://127.0.0.1:%d/%s/%s' % (args.port, args.route, args.point_name)
    hits = 0
    for item in cache.get('items') or []:
        if item.get('packageName') == package and item.get('releases'):
            release = max(item['releases'], key=lambda r: r.get('versionCode') or 0)
            release['apkUrl'] = url
            release['apkSizeBytes'] = args.apk.stat().st_size
            release['apkSha256'] = sha256_file(args.apk)
            release['apkSignerSha256'] = ['0' * 64] if args.fake_signer else signers_of(args.apk)
            hits += 1
    # An official entry without ABI facts makes every new host process fetch the index again, which replaces this cache.
    # zh-CN: 缺少 ABI 信息的官方条目会让每个新的宿主进程重新获取索引, 从而覆盖这份缓存.
    gaps = 0
    for item in cache.get('items') or []:
        if item.get('source') == 'OFFICIAL' and item.get('supportedAbis') is None:
            item['supportedAbis'] = []
            gaps += 1
    now = int(time.time() * 1000)
    for source in list((cache.get('fetchedAtMs') or {}).keys()):
        cache['fetchedAtMs'][source] = now
    p1.stop_host(args.serial)
    p1.run_as_write(args.serial, p1.CACHE, json.dumps(cache, ensure_ascii=False).encode('utf-8'), args.work)
    signers = [r.get('apkSignerSha256') for item in cache.get('items') or [] if item.get('packageName') == package for r in item['releases']]
    return 0 if p1.report(hits == 1, 'point', '%s -> /%s/%s, signers in the cache: %s, ABI gaps filled: %d' % (
        package, args.route, args.point_name, [[x[:12] for x in s] for s in signers], gaps)) else 1


def cmd_cleanup(args):
    p1.adb(args.serial, 'shell', 'rm', '-rf', p1.DEVICE_DIR, p1.TMP)
    p1.adb(args.serial, 'shell', 'run-as', HOST, 'rm', '-rf', STORE)
    p1.adb(args.serial, 'reverse', '--remove', 'tcp:%d' % args.port)
    p1.adb(args.serial, 'shell', 'appops', 'set', HOST, 'REQUEST_INSTALL_PACKAGES', 'default')
    print('cleanup done')
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8766)
    parser.add_argument('--dialog-wait', type=float, default=4.0, help='seconds between the store log line and the back key')
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('make-apk')
    p.add_argument('--package', required=True)
    p.add_argument('--size-mb', type=int, required=True)
    p.add_argument('--out', type=pathlib.Path, required=True)
    p = sub.add_parser('serve')
    p.add_argument('files', nargs='+', metavar='NAME=APK')
    p = sub.add_parser('point')
    p.add_argument('point_name', metavar='NAME')
    p.add_argument('--apk', type=pathlib.Path, required=True)
    p.add_argument('--fake-signer', action='store_true')
    p.add_argument('--route', choices=['ok', 'slow', 'cut1'], default='ok')
    p = sub.add_parser('scenario')
    p.add_argument('which', choices=['a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'])
    p.add_argument('--name', action='append', required=True, help='a NAME given to serve')
    p.add_argument('--files', nargs='+', required=True, metavar='NAME=APK', help='the same NAME=APK pairs as serve')
    p.add_argument('--repeat', type=int, default=3)
    p.add_argument('--rotate-after', type=float, default=3.0, help='g / h: seconds after the start before rotating or leaving')
    sub.add_parser('cleanup')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    return globals()['cmd_' + args.command.replace('-', '_')](args)


if __name__ == '__main__':
    sys.exit(main())
