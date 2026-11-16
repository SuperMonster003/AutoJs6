"""Device check for plugin-center P12.3: the code generation model downloader and the Ace font downloader on the shared
download kit, with a local HTTP server as their mirrors.

Usage: py -3.12 -I -u tools/plugin-center/p12_model_font_check.py -s SERIAL --work DIR [--port 8767] COMMAND

  install [--apk A --test-apk T]
                  installs the debug host and its instrumentation APK (default: the newest x86_64 / test APK under
                  app/build/outputs/apk), install -r -t -d
  run             prepares the files in WORK (the model package and catalog of the unit tests, the package's SHA-256 in
                  the catalog, two mirrors; a font of --font-kib KiB with a WOFF2 header), serves them on 127.0.0.1:PORT
                  through adb reverse, runs ModelFontDownloadDeviceTest (am instrument) and checks the request sequence of
                  every scenario in the server log:
                    model-resume / font-resume: /cut1/ cuts the first request at 40 %; the retry asks for
                      Range: bytes=N- with If-Range and receives exactly the remaining bytes
                    model-mirror / font-mirror: /cutdead/ cuts the first request at 40 % and answers 503 afterwards; after
                      the two retries the second mirror /ok/ is asked for Range: bytes=N- without If-Range and sends exactly
                      the remaining bytes
                  Prints PASS / FAIL with the numbers; WORK/server.log (one JSON line per request) and WORK/summary.json
  cleanup         removes the adb reverse rule and the test directory of the host (run-as)

Only for a temporary AVD or a test device; nothing on the device is tapped.
zh-CN: plugin-center P12.3 设备检查: 建立在共用下载库上的代码生成模型下载器与 Ace 字体下载器, 以本机 HTTP 服务作镜像. run 准备文件, 经 adb reverse
提供服务, 运行 ModelFontDownloadDeviceTest, 按服务端日志核对每个场景的请求序列 (Range 与传输字节), 输出 PASS / FAIL 与关键数值.
"""
import argparse
import base64
import email.utils
import hashlib
import http.server
import json
import pathlib
import random
import re
import socketserver
import subprocess
import sys
import threading
import time

ROOT = pathlib.Path(__file__).resolve().parents[2]
PKG = 'org.autojs.autojs6'
RUNNER = 'org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner'
TEST_CLASS = 'org.autojs.autojs.core.accessibility.codegen.store.ModelFontDownloadDeviceTest'
MODEL = ROOT / 'app/src/test/resources/codegen/models/tiny-test-v1.ajcgm'
CATALOG = ROOT / 'app/src/test/resources/codegen/catalog/codegen_model_catalog_v1.json'
CUT_FRACTION = 0.4
DEVICE_TEST_DIR = 'cache/p12-device-test'

SCENARIOS = {
    'model-resume': ('modelResumesACutTransfer', 'model.ajcgm', ['cut1']),
    'model-mirror': ('modelNextMirrorContinuesTheBytes', 'model.ajcgm', ['cutdead', 'ok']),
    'font-resume': ('fontResumesACutTransfer', 'font.woff2', ['cut1']),
    'font-mirror': ('fontNextMirrorContinuesTheBytes', 'font.woff2', ['cutdead', 'ok']),
}


def adb(serial, *args, check=False, timeout=600):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout + result.stderr).decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        sys.exit('adb %s failed: %s' % (args[0], out.strip().splitlines()[-1:]))
    return out


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def report(ok, name, detail):
    print('%s %s: %s' % ('PASS' if ok else 'FAIL', name, detail), flush=True)
    return ok


# ---- files ----

def make_font(size):
    """A WOFF2 file as FontTestFixtures.validWoff2 builds it: the 16 header bytes the store checks, then random bytes."""
    rng = random.Random(1212)
    body = bytearray(rng.getrandbits(8) for _ in range(size))
    body[0:4] = b'wOF2'
    body[4:8] = bytes([0, 1, 0, 0])
    body[8:12] = size.to_bytes(4, 'big')
    body[12:16] = bytes([0, 1, 0, 0])
    return bytes(body)


def make_catalog(model):
    """The catalog of the unit tests (ModelDownloaderTest.Fixture) with the SHA-256 and size of the package and two mirrors."""
    envelope = json.loads(CATALOG.read_text(encoding='utf-8'))
    catalog = json.loads(base64.b64decode(envelope['catalogBase64']).decode('utf-8'))
    artifact = catalog['models'][0]['versions'][0]['artifact']
    digest = sha256(model)
    old_name = artifact['fileName']
    new_name = old_name.replace(artifact['sha256'][:8], digest[:8])
    artifact['fileName'] = new_name
    artifact['size'] = len(model)
    artifact['sha256'] = digest
    artifact['url'] = artifact['url'].replace(old_name, new_name)
    artifact['urls'] = [artifact['url'], artifact['url'].replace('codegen-models-v1/', 'codegen-models-v2/')]
    catalog['catalogVersion'] = 2
    catalog['releaseTag'] = 'codegen-models-v2'
    return json.dumps(catalog, ensure_ascii=False, separators=(',', ':')).encode('utf-8')


# ---- server ----

class Server(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True


def make_handler(files, log_path):
    """files: NAME -> bytes. Routes /raw/NAME, /ok/TAG/NAME, /cut1/TAG/NAME, /cutdead/TAG/NAME."""
    lock = threading.Lock()
    seen = set()
    validators = {name: ('"%s"' % sha256(body)[:16], email.utils.formatdate(time.time() - 3600, usegmt=True)) for name, body in files.items()}

    class Handler(http.server.BaseHTTPRequestHandler):
        protocol_version = 'HTTP/1.1'

        def log_message(self, *a):
            pass

        def do_GET(self):
            parts = self.path.strip('/').split('/')
            if len(parts) == 2 and parts[0] == 'raw' and parts[1] in files:
                body = files[parts[1]]
                self.send_response(200)
                self.send_header('Content-Length', str(len(body)))
                self.end_headers()
                self.wfile.write(body)
                return
            if len(parts) != 3 or parts[0] not in ('ok', 'cut1', 'cutdead') or parts[2] not in files:
                self.send_error(404)
                return
            route, tag, name = parts
            body = files[name]
            etag, modified = validators[name]
            total = len(body)
            requested = self.headers.get('Range')
            if_range = self.headers.get('If-Range')
            with lock:
                first_time = (route, tag, name) not in seen
                seen.add((route, tag, name))
            status, first = 200, 0
            if route == 'cutdead' and not first_time:
                status = 503
            else:
                match = re.fullmatch(r'bytes=(\d+)-', (requested or '').strip())
                if match and (not if_range or if_range in (etag, modified)):
                    first = int(match.group(1))
                    status = 416 if first >= total else 206
            span = 0 if status in (416, 503) else total - first
            cut = route in ('cut1', 'cutdead') and first_time and status == 200
            limit = int(span * CUT_FRACTION) if cut else span
            sent, aborted = 0, False
            try:
                self.send_response(status)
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
                while sent < limit:
                    chunk = body[first + sent:first + min(sent + 65536, limit)]
                    self.wfile.write(chunk)
                    sent += len(chunk)
                self.wfile.flush()
            except OSError:
                aborted = True
            if cut:
                self.close_connection = True
                try:
                    self.connection.shutdown(2)
                except OSError:
                    pass
            entry = {'route': route, 'tag': tag, 'name': name, 'status': status, 'range': requested, 'if_range': if_range,
                     'sent': sent, 'span': span, 'total': total, 'cut': cut, 'aborted': aborted, 'time': round(time.time(), 3)}
            with lock, open(log_path, 'a', encoding='utf-8') as f:
                f.write(json.dumps(entry) + '\n')

    return Handler


# ---- commands ----

def newest(pattern):
    found = sorted(ROOT.glob(pattern), key=lambda p: p.stat().st_mtime)
    return found[-1] if found else None


def cmd_install(args):
    apk = args.apk or newest('app/build/outputs/apk/app/debug/*x86_64*.apk')
    test_apk = args.test_apk or newest('app/build/outputs/apk/androidTest/app/debug/*.apk')
    if apk is None or test_apk is None:
        sys.exit('No host or test APK; build :app:assembleAppDebug :app:assembleAppDebugAndroidTest first')
    ok = True
    for label, path in (('host', apk), ('test', test_apk)):
        out = adb(args.serial, 'install', '-r', '-t', '-d', str(path))
        ok &= report('Success' in out, 'install %s' % label, '%s, md5 %s' % (path.name, hashlib.md5(path.read_bytes()).hexdigest()[:8]))
    return 0 if ok else 1


def outcomes(out):
    """{test: PASS / FAIL / ...} from `am instrument -r` output."""
    results, test = {}, None
    for line in out.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: test='):
            test = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: ') and test:
            code = int(line.split(': ', 1)[1])
            if code != 1:
                results[test] = {0: 'PASS', -1: 'ERROR', -2: 'FAIL', -3: 'IGNORED', -4: 'SKIPPED'}.get(code, str(code))
    return results


def check_sequence(tag, gets, total):
    """Whether the GETs of a scenario are the expected sequence; returns (ok, numbers)."""
    shape = [(g['route'], g['status']) for g in gets]
    if tag.endswith('-resume'):
        expected = [('cut1', 200), ('cut1', 206)]
        resumed, cut = (gets[1], gets[0]) if len(gets) == 2 else (None, None)
        if_range_ok = resumed is not None and resumed['if_range'] is not None
    else:
        expected = [('cutdead', 200), ('cutdead', 503), ('cutdead', 503), ('ok', 206)]
        resumed, cut = (gets[3], gets[0]) if len(gets) == 4 else (None, None)
        if_range_ok = resumed is not None and resumed['if_range'] is None
    ok = shape == expected and cut['cut'] and if_range_ok and resumed['range'] == 'bytes=%d-' % cut['sent'] and \
        resumed['sent'] == total - cut['sent']
    numbers = ', '.join('%s %d%s%s sent %d' % (g['route'], g['status'], ' Range ' + g['range'] if g['range'] else '',
                                                 ' If-Range ' + g['if_range'] if g['if_range'] else '', g['sent']) for g in gets)
    if resumed is not None and cut is not None:
        numbers += '; remaining %d = sent %d' % (total - cut['sent'], resumed['sent'])
    return bool(ok), numbers


def cmd_run(args):
    work = args.work
    model = MODEL.read_bytes()
    font = make_font(args.font_kib * 1024)
    files = {'model.ajcgm': model, 'font.woff2': font, 'catalog.json': make_catalog(model)}
    log_path = work / 'server.log'
    if log_path.exists():
        log_path.unlink()
    adb(args.serial, 'reverse', 'tcp:%d' % args.port, 'tcp:%d' % args.port, check=True)
    server = Server(('127.0.0.1', args.port), make_handler(files, log_path))
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    print('serving on %d: model %d B (%s), font %d B (%s)' % (args.port, len(model), sha256(model)[:12], len(font), sha256(font)[:12]), flush=True)
    try:
        started = time.time()
        out = adb(args.serial, 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', TEST_CLASS, '-e', 'p12Port', str(args.port),
                  '-e', 'p12FontSha256', sha256(font), '-e', 'p12FontSize', str(len(font)), RUNNER, timeout=900)
        elapsed = time.time() - started
    finally:
        server.shutdown()
        adb(args.serial, 'reverse', '--remove', 'tcp:%d' % args.port)
    (work / 'instrument.txt').write_text(out, encoding='utf-8')
    results = outcomes(out)
    entries = [json.loads(line) for line in log_path.read_text(encoding='utf-8').splitlines()] if log_path.exists() else []
    summary, ok = {}, True
    for tag, (test, name, _routes) in SCENARIOS.items():
        gets = [e for e in entries if e['tag'] == tag]
        sequence_ok, numbers = check_sequence(tag, gets, len(files[name]))
        outcome = results.get(test, 'MISSING')
        passed = outcome == 'PASS' and sequence_ok
        ok &= report(passed, tag, '%s (%s): %s' % (test, outcome, numbers))
        summary[tag] = {'test': test, 'outcome': outcome, 'sequence': sequence_ok, 'requests': gets}
    print('instrumentation %.1f s, %d requests' % (elapsed, len(entries)), flush=True)
    (work / 'summary.json').write_text(json.dumps(summary, indent=1), encoding='utf-8')
    return 0 if ok else 1


def cmd_cleanup(args):
    adb(args.serial, 'reverse', '--remove', 'tcp:%d' % args.port)
    adb(args.serial, 'shell', 'run-as', PKG, 'rm', '-rf', DEVICE_TEST_DIR)
    print('cleanup done')
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('-s', '--serial', required=True)
    parser.add_argument('--work', type=pathlib.Path, required=True)
    parser.add_argument('--port', type=int, default=8767)
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('install')
    p.add_argument('--apk', type=pathlib.Path)
    p.add_argument('--test-apk', type=pathlib.Path)
    p = sub.add_parser('run')
    p.add_argument('--font-kib', type=int, default=600)
    sub.add_parser('cleanup')
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    return globals()['cmd_' + args.command](args)


if __name__ == '__main__':
    sys.exit(main())
