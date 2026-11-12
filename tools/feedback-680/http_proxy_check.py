#!/usr/bin/env python3
"""HTTP proxy routing of the http module on an emulator (feedback-680 P19.1, F33).

A group member reported that http requests "often fail or go direct" behind a proxy, while other script platforms work.
This script runs the host's http.get / http.post / http.request through a local proxy and counts, per request, whether
it went through the proxy, went direct, or failed.

PC side (all bound to 127.0.0.1, reached from the emulator as 10.0.2.2, so Windows Firewall does not ask):
  target   HTTP server (--port-base) and HTTPS server (+1, self-signed, scripts pass isInsecure) that log every
           request with its X-P19-Seq header and the peer port
  proxy    HTTP proxy (+2) with CONNECT tunnels; it adds X-P19-Via to forwarded requests and records the local port of
           every tunnel's upstream socket, so the target tells a proxied request from a direct one for both schemes.
           Modes: ok, 407 (Proxy-Authenticate: Basic), 502, and down (listener and all open connections closed)

Device side: one host script per batch (RunIntentActivity), steps of N requests each; every result records the system
proxy the script process saw (System.getProperty("http.proxyHost")) right before the request.

Scenarios (--only to pick some):
  system   global proxy (settings put global http_proxy 10.0.2.2:<port>), get / post / request, HTTP and HTTPS
  client   no global proxy, the client option {client: {proxy: new java.net.Proxy(...)}}
  forms    other ways of naming a proxy (top-level proxy option, strings, object literals) and whether a client option
           persists for later requests of the same script (sticky), with and without the global proxy
  flap     the proxy goes down for a few seconds in the middle of a batch and comes back (global and client proxy)
  status   the proxy answers 407 / 502: attempts per call with the default retries and with maxRetries 0
  switch   the global proxy is set and later cleared while a batch keeps requesting; PASS when the routing follows the
           change (one request per change may race). Variants: HTTPS with isInsecure (new TLS factory per request, no
           pooling), HTTPS with one TLS factory (pooled like a site with a real certificate), proxy on at start and
           cleared, and two script-side workarounds (header Connection: close, client connectionPool with 0 idle)
  retries  the system batch of http.get again with maxRetries 0

Usage:
  http_proxy_check.py --serial emulator-5862 [--apk host.apk] [--only system,flap] [--apis get] [--n 200] [--https-n 30]
                      [--out res.json]
  http_proxy_check.py --serial emulator-5862 --cleanup     restore the global proxy and delete the device files

The global proxy is always restored to ":0" at the end. Output: one line per batch with via proxy / direct / failed and
PASS / FAIL against the expectation, then a JSON file with all requests when --out is given.
"""

import argparse
import json
import re
import select
import socket
import ssl
import subprocess
import sys
import tempfile
import threading
import time
from collections import Counter
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
FILES = f'/data/user/0/{PKG}/files'
PREFIX = 'f680p19_'
GUEST_HOST = '10.0.2.2'
CRLF = b'\r\n'

RUNNER_JS = r'''
'use strict';
let dir = context.getFilesDir().getAbsolutePath();
let cfg = JSON.parse(files.read(files.join(dir, '%(prefix)scfg.json')));
let resultPath = files.join(dir, '%(prefix)sresult.json');
let progressPath = files.join(dir, '%(prefix)sprogress.txt');
let JProxy = java.net.Proxy;
function makeProxy(kind) {
    if (kind === 'proxy') return new JProxy(JProxy.Type.HTTP, new java.net.InetSocketAddress(cfg.host, cfg.proxyPort));
    if (kind === 'noproxy') return JProxy.NO_PROXY;
    if (kind === 'string') return cfg.host + ':' + cfg.proxyPort;
    if (kind === 'url') return 'http://' + cfg.host + ':' + cfg.proxyPort;
    if (kind === 'object') return { host: cfg.host, port: cfg.proxyPort };
    return undefined;
}
// The same TLS objects for every request keep the connection pool key equal, as with a site that has a real certificate.
let trust = null;
function trustAll() {
    if (trust) return trust;
    let tm = new javax.net.ssl.X509TrustManager({
        checkClientTrusted: function () {},
        checkServerTrusted: function () {},
        getAcceptedIssuers: function () { return java.lang.reflect.Array.newInstance(java.security.cert.X509Certificate, 0); },
    });
    let managers = java.lang.reflect.Array.newInstance(javax.net.ssl.TrustManager, 1);
    managers[0] = tm;
    let ctx = javax.net.ssl.SSLContext.getInstance('TLS');
    ctx.init(null, managers, new java.security.SecureRandom());
    let hv = new javax.net.ssl.HostnameVerifier({ verify: function () { return true; } });
    trust = { sslSocketFactory: [ctx.getSocketFactory(), tm], hostnameVerifier: hv };
    return trust;
}
let pool = null;
function noPool() {
    return pool || (pool = new Packages.okhttp3.ConnectionPool(0, 1, java.util.concurrent.TimeUnit.SECONDS));
}
function systemProxy() {
    let host = java.lang.System.getProperty('http.proxyHost');
    return host ? host + ':' + java.lang.System.getProperty('http.proxyPort') : '';
}
let out = [];
cfg.steps.forEach(function (step, si) {
    for (let i = 0; i < step.n; i++) {
        let seq = cfg.batch + '-' + si + '-' + i;
        let base = step.scheme === 'https' ? 'https://' + cfg.host + ':' + cfg.httpsPort : 'http://' + cfg.host + ':' + cfg.httpPort;
        let url = base + '/p19?seq=' + seq;
        let opts = { headers: { 'X-P19-Seq': seq } };
        let client = {};
        if (step.scheme === 'https') {
            if (step.tlsOnce) Object.assign(client, trustAll());
            else opts.isInsecure = true;
        }
        if (step.maxRetries !== undefined) opts.maxRetries = step.maxRetries;
        if (step.timeout) opts.timeout = step.timeout;
        if (step.clientProxy) client.proxy = makeProxy(step.clientProxy);
        if (step.connClose) opts.headers['Connection'] = 'close';
        if (step.noPool) client.connectionPool = noPool();
        if (Object.keys(client).length) opts.client = client;
        if (step.topProxy) opts.proxy = makeProxy(step.topProxy);
        let r = { seq: seq, step: si, sp: systemProxy() };
        let t = Date.now();
        try {
            let res;
            if (step.api === 'get') {
                res = http.get(url, opts);
            } else if (step.api === 'post') {
                res = http.post(url, { a: '1', seq: seq }, opts);
            } else {
                opts.method = 'POST';
                opts.contentType = 'application/json';
                opts.body = JSON.stringify({ seq: seq });
                res = http.request(url, opts);
            }
            r.status = res.statusCode;
            r.len = String(res.body.string()).length;
            r.ok = res.statusCode === 200;
        } catch (e) {
            r.ok = false;
            r.err = String(e).replace(/\s+/g, ' ').slice(0, 220);
        }
        r.ms = Date.now() - t;
        out.push(r);
        if (i %% 10 === 0) files.write(progressPath, si + ' ' + i);
        if (step.intervalMs) sleep(step.intervalMs);
    }
});
files.write(resultPath, JSON.stringify(out));
'''


# --- PC side servers ----------------------------------------------------------------------------------------------

class Log:
    def __init__(self):
        self.lock = threading.Lock()
        self.target = []  # {seq, scheme, via, peer, t}
        self.proxy = []  # {kind: http|connect, seq, mode, t}
        self.tunnel_ports = set()

    def add_target(self, entry):
        with self.lock:
            self.target.append(entry)

    def add_proxy(self, entry):
        with self.lock:
            self.proxy.append(entry)

    def reset(self):
        with self.lock:
            self.target.clear()
            self.proxy.clear()

    def target_count(self, batch):
        with self.lock:
            return sum(1 for e in self.target if e['seq'].startswith(batch + '-'))

    def proxy_count(self, batch):
        with self.lock:
            return sum(1 for e in self.proxy if (e['seq'] or '').startswith(batch + '-') or e['kind'] == 'connect')


def make_target_handler(log, scheme):
    class Handler(BaseHTTPRequestHandler):
        protocol_version = 'HTTP/1.1'
        timeout = 120  # idle keep-alive connections close after 2 minutes, like common servers

        def _handle(self):
            length = int(self.headers.get('Content-Length') or 0)
            if length:
                self.rfile.read(length)
            seq = self.headers.get('X-P19-Seq') or ''
            log.add_target({'seq': seq, 'scheme': scheme, 'via': self.headers.get('X-P19-Via') == 'proxy',
                            'peer': self.client_address[1], 't': time.time()})
            body = json.dumps({'ok': True, 'seq': seq}).encode()
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        do_GET = do_POST = do_PUT = _handle

        def log_message(self, *args):
            pass

    return Handler


class Proxy:
    def __init__(self, port, log, http_port, https_port):
        self.port, self.log, self.http_port, self.https_port = port, log, http_port, https_port
        self.mode = 'ok'
        self.listener = None
        self.sockets = set()
        self.lock = threading.Lock()
        self.running = False

    def up(self):
        for attempt in range(40):
            listener = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            try:
                listener.bind(('127.0.0.1', self.port))
                break
            except OSError:
                listener.close()
                if attempt == 39:
                    raise
                time.sleep(0.25)
        listener.listen(64)
        self.listener = listener
        self.running = True
        threading.Thread(target=self._accept, args=(self.listener,), daemon=True).start()

    def down(self):
        self.running = False
        if self.listener:
            self.listener.close()
            self.listener = None
        with self.lock:
            for s in list(self.sockets):
                try:
                    s.shutdown(socket.SHUT_RDWR)
                except OSError:
                    pass
                s.close()
            self.sockets.clear()

    def _track(self, s):
        with self.lock:
            self.sockets.add(s)

    def _accept(self, listener):
        while self.running and listener is self.listener:
            try:
                ready, _, _ = select.select([listener], [], [], 0.2)
                if not ready:
                    continue
                client, _ = listener.accept()
            except OSError:
                return
            self._track(client)
            threading.Thread(target=self._serve, args=(client,), daemon=True).start()

    @staticmethod
    def _read_head(reader):
        line = reader.readline()
        if not line:
            return None, None
        headers = []
        while True:
            h = reader.readline()
            if not h or h in (b'\r\n', b'\n'):
                break
            headers.append(h.decode('latin-1').rstrip('\r\n'))
        return line.decode('latin-1').rstrip('\r\n'), headers

    def _serve(self, client):
        try:
            reader = client.makefile('rb')
            while True:
                line, headers = self._read_head(reader)
                if not line:
                    return
                method, target, _ = line.split(' ', 2)
                hmap = {h.split(':', 1)[0].strip().lower(): h.split(':', 1)[1].strip() for h in headers if ':' in h}
                if not self._ours(method, target):
                    # Other apps on the emulator follow the global proxy too; nothing leaves this machine.
                    self.log.add_proxy({'kind': 'foreign', 'seq': '', 'mode': self.mode, 't': time.time()})
                    client.sendall(b'HTTP/1.1 403 Forbidden' + CRLF + b'Content-Length: 0' + CRLF + b'Connection: close' + CRLF + CRLF)
                    return
                if method == 'CONNECT':
                    self._connect(client, reader, target)
                    return
                length = int(hmap.get('content-length') or 0)
                body = reader.read(length) if length else b''
                self.log.add_proxy({'kind': 'http', 'seq': hmap.get('x-p19-seq', ''), 'mode': self.mode, 't': time.time()})
                if self.mode in ('407', '502'):
                    self._status(client, self.mode)
                    continue
                client.sendall(self._forward(method, target, headers, body))
        except (OSError, ValueError):
            pass
        finally:
            with self.lock:
                self.sockets.discard(client)
            try:
                client.close()
            except OSError:
                pass

    def _ours(self, method, target):
        if method == 'CONNECT':
            authority = target
        else:
            match = re.match(r'http://([^/]+)', target)
            authority = match.group(1) if match else ''
        return authority in (f'{GUEST_HOST}:{self.http_port}', f'{GUEST_HOST}:{self.https_port}')

    @staticmethod
    def _status(client, mode):
        if mode == '407':
            head = b'HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm="p19"\r\n'
        else:
            head = b'HTTP/1.1 502 Bad Gateway\r\n'
        client.sendall(head + b'Content-Length: 0\r\nConnection: keep-alive\r\n\r\n')

    def _forward(self, method, target, headers, body):
        match = re.match(r'http://([^/:]+):(\d+)(/.*)?$', target)
        path = match.group(3) or '/'
        port = int(match.group(2))
        kept = [h for h in headers if h.split(':', 1)[0].strip().lower() not in ('connection', 'proxy-connection', 'keep-alive')]
        request = f'{method} {path} HTTP/1.1\r\n' + ''.join(h + '\r\n' for h in kept)
        request += 'X-P19-Via: proxy\r\nConnection: close\r\n\r\n'
        upstream = socket.create_connection(('127.0.0.1', port), timeout=30)
        try:
            upstream.sendall(request.encode('latin-1') + body)
            reader = upstream.makefile('rb')
            status, rheaders = self._read_head(reader)
            rmap = {h.split(':', 1)[0].strip().lower(): h.split(':', 1)[1].strip() for h in rheaders if ':' in h}
            rbody = reader.read(int(rmap.get('content-length') or 0))
        finally:
            upstream.close()
        kept = [h for h in rheaders if h.split(':', 1)[0].strip().lower() not in ('connection', 'keep-alive')]
        return (status + '\r\n' + ''.join(h + '\r\n' for h in kept) + 'Connection: keep-alive\r\n\r\n').encode('latin-1') + rbody

    def _connect(self, client, reader, target):
        self.log.add_proxy({'kind': 'connect', 'seq': '', 'mode': self.mode, 't': time.time()})
        if self.mode in ('407', '502'):
            self._status(client, self.mode)
            # OkHttp gives up the tunnel after these answers and opens a new connection for any further attempt.
            return
        port = int(target.rsplit(':', 1)[1])
        upstream = socket.create_connection(('127.0.0.1', port), timeout=30)
        self.log.tunnel_ports.add(upstream.getsockname()[1])
        self._track(upstream)
        client.sendall(b'HTTP/1.1 200 Connection established\r\n\r\n')
        pending = reader.peek(0) if hasattr(reader, 'peek') else b''
        buffered = reader.read1(len(pending)) if pending else b''
        if buffered:
            upstream.sendall(buffered)
        pair = {client: upstream, upstream: client}
        try:
            while True:
                ready, _, _ = select.select(list(pair), [], [], 130)
                if not ready:
                    return
                for s in ready:
                    data = s.recv(65536)
                    if not data:
                        return
                    pair[s].sendall(data)
        except OSError:
            return
        finally:
            with self.lock:
                self.sockets.discard(upstream)
            upstream.close()


def start_servers(port_base, log, workdir):
    http_server = ThreadingHTTPServer(('127.0.0.1', port_base), make_target_handler(log, 'http'))
    https_server = ThreadingHTTPServer(('127.0.0.1', port_base + 1), make_target_handler(log, 'https'))
    cert, key = workdir / 'cert.pem', workdir / 'key.pem'
    subprocess.run(['openssl', 'req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-keyout', str(key), '-out', str(cert),
                    '-days', '2', '-subj', '/CN=10.0.2.2'], check=True, capture_output=True)
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.load_cert_chain(str(cert), str(key))
    https_server.socket = context.wrap_socket(https_server.socket, server_side=True)
    for server in (http_server, https_server):
        threading.Thread(target=server.serve_forever, daemon=True).start()
    proxy = Proxy(port_base + 2, log, port_base, port_base + 1)
    proxy.up()
    return http_server, https_server, proxy


# --- device side --------------------------------------------------------------------------------------------------

def adb(serial, *args, check=True, data=None, timeout=180):
    proc = subprocess.run(['adb', '-s', serial, *args], input=data, capture_output=True, timeout=timeout)
    if check and proc.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {proc.stderr.decode('utf-8', 'replace').strip()[-300:]}")
    return proc.stdout.decode('utf-8', 'replace')


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


def run_as(serial, command):
    return shell(serial, f"run-as {PKG} sh -c '{command}'")


def put_file(serial, name, text):
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > files/{name}"', data=text.encode('utf-8'))


def set_system_proxy(serial, value):
    shell(serial, f'settings put global http_proxy {value}')


def wait_for(predicate, timeout, interval=0.5):
    deadline = time.time() + timeout
    while time.time() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def launcher_activity(serial):
    out = shell(serial, f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    return lines[0] if lines else f'{PKG}/org.autojs.autojs.ui.main.MainActivity'


def prepare(serial, apk):
    if apk:
        out = adb(serial, 'install', '-r', '-t', str(apk), check=False, timeout=600)
        print(f"install {Path(apk).name}: {'PASS' if 'Success' in out else 'FAIL ' + out.strip()[-200:]}")
    version = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {PKG} | grep versionCode'))
    print(f"host versionCode: {version.group(1) if version else '?'}")
    sdk = int(shell(serial, 'getprop ro.build.version.sdk').strip() or 0)
    if sdk >= 30:
        shell(serial, f'appops set --uid {PKG} MANAGE_EXTERNAL_STORAGE allow')
    else:
        for name in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
            shell(serial, f'pm grant {PKG} android.permission.{name}')
    shell(serial, 'svc power stayon true')
    shell(serial, 'input keyevent KEYCODE_WAKEUP')
    shell(serial, f'am start -n {launcher_activity(serial)}')
    started = wait_for(lambda: shell(serial, f'pidof {PKG}').strip(), 30)
    print(f"host started: {'PASS' if started else 'FAIL'}")
    put_file(serial, f'{PREFIX}runner.js', RUNNER_JS % {'prefix': PREFIX})
    return bool(started)


def run_batch(serial, ports, batch, steps, action=None, log=None):
    cfg = {'batch': batch, 'host': GUEST_HOST, 'httpPort': ports[0], 'httpsPort': ports[1], 'proxyPort': ports[2],
           'steps': steps}
    run_as(serial, f'rm -f files/{PREFIX}result.json files/{PREFIX}progress.txt')
    put_file(serial, f'{PREFIX}cfg.json', json.dumps(cfg))
    shell(serial, f'am start -n {RUN_INTENT} -e path {FILES}/{PREFIX}runner.js')
    worker = None
    if action:
        worker = threading.Thread(target=action, daemon=True)
        worker.start()
    budget = 60 + sum(s['n'] * (s.get('intervalMs', 0) / 1000 + 0.5) for s in steps)
    text = wait_for(lambda: run_as(serial, f'cat files/{PREFIX}result.json 2>/dev/null').strip(), budget, 1.0)
    if worker:
        worker.join(timeout=30)
    if not text:
        progress = run_as(serial, f'cat files/{PREFIX}progress.txt 2>/dev/null').strip()
        raise RuntimeError(f'{batch}: no result within {budget:.0f} s (progress {progress or "-"})')
    return json.loads(text)


# --- classification -----------------------------------------------------------------------------------------------

def classify(results, log):
    with log.lock:
        by_seq = {}
        for e in log.target:
            by_seq.setdefault(e['seq'], []).append(e)
        proxy_attempts = Counter(e['seq'] for e in log.proxy if e['kind'] == 'http')
        connects = sum(1 for e in log.proxy if e['kind'] == 'connect')
        tunnels = set(log.tunnel_ports)
    for r in results:
        hits = by_seq.get(r['seq'], [])
        if r['ok']:
            if not hits:
                r['route'] = 'ok-unseen'
            elif any(h['via'] or h['peer'] in tunnels for h in hits):
                r['route'] = 'proxy'
            else:
                r['route'] = 'direct'
        else:
            r['route'] = 'failed'
            if hits:
                r['route'] = 'failed-but-' + ('proxy' if any(h['via'] or h['peer'] in tunnels for h in hits) else 'direct')
        r['proxyAttempts'] = proxy_attempts.get(r['seq'], 0)
        r['targetHits'] = len(hits)
    return connects


def describe(results):
    routes = Counter(r['route'] for r in results)
    errors = Counter(re.sub(r'\d+', 'N', (r.get('err') or f"status {r.get('status')}"))[:110]
                     for r in results if not r['ok'])
    ms = sorted(r['ms'] for r in results)
    text = (f"proxy {routes.get('proxy', 0)}, direct {routes.get('direct', 0)}, failed "
            f"{sum(v for k, v in routes.items() if k.startswith('failed'))}"
            + (f", unseen {routes['ok-unseen']}" if routes.get('ok-unseen') else '')
            + (f", median {ms[len(ms) // 2]} ms" if ms else ''))
    if errors:
        text += '; errors: ' + ' | '.join(f'{v}x {k}' for k, v in errors.most_common(3))
    return routes, text


# --- scenarios ----------------------------------------------------------------------------------------------------

class Runner:
    def __init__(self, args, ports, log, proxy):
        self.args, self.ports, self.log, self.proxy = args, ports, log, proxy
        self.records = []
        self.failures = 0

    def batch(self, name, steps, expect, setup=None, action=None, note=''):
        self.log.reset()
        self.log.tunnel_ports.clear()
        if setup:
            setup()
        started = time.time()
        results = run_batch(self.args.serial, self.ports, name, steps, action=action, log=self.log)
        connects = classify(results, self.log)
        routes, text = describe(results)
        verdict = expect(results, routes, connects) if expect else None
        status = '' if verdict is None else ('PASS ' if verdict else 'FAIL ')
        if verdict is False:
            self.failures += 1
        print(f"{status}{name}{' (' + note + ')' if note else ''}: {text}"
              + (f", CONNECT {connects}" if connects else '') + f" [{time.time() - started:.0f} s]", flush=True)
        self.records.append({'batch': name, 'note': note, 'steps': steps, 'connects': connects, 'results': results})
        return results, connects

    def system(self, on):
        set_system_proxy(self.args.serial, f'{GUEST_HOST}:{self.ports[2]}' if on else ':0')
        time.sleep(1.5)

    # Expectations

    @staticmethod
    def all_proxy(results, routes, connects):
        return routes.get('proxy', 0) == len(results)

    @staticmethod
    def all_direct(results, routes, connects):
        return routes.get('direct', 0) == len(results)

    @staticmethod
    def no_direct(results, routes, connects):
        return routes.get('direct', 0) == 0 and not any(k.endswith('direct') for k in routes)


def scenario_system(r, apis, n, https_n):
    r.system(True)
    r.proxy.mode = 'ok'
    for api in apis:
        r.batch(f'sys-{api}-http', [{'api': api, 'scheme': 'http', 'n': n}], r.all_proxy)
    for api in apis:
        r.batch(f'sys-{api}-https', [{'api': api, 'scheme': 'https', 'n': https_n}], r.all_proxy)
    r.system(False)


def scenario_retries(r, apis, n, https_n):
    r.system(True)
    r.proxy.mode = 'ok'
    r.batch('sys-get-http-r0', [{'api': 'get', 'scheme': 'http', 'n': n, 'maxRetries': 0}], r.all_proxy, note='maxRetries 0')
    r.system(False)


def scenario_client(r, apis, n, https_n):
    r.system(False)
    r.proxy.mode = 'ok'
    for api in apis:
        r.batch(f'cli-{api}-http', [{'api': api, 'scheme': 'http', 'n': n, 'clientProxy': 'proxy'}], r.all_proxy)
    for api in apis:
        r.batch(f'cli-{api}-https', [{'api': api, 'scheme': 'https', 'n': https_n, 'clientProxy': 'proxy'}], r.all_proxy)


def scenario_forms(r, apis, n, https_n):
    r.proxy.mode = 'ok'
    k = 5

    def steps_summary(results, labels):
        parts = []
        for i, label in enumerate(labels):
            part = [x for x in results if x['step'] == i]
            routes = Counter(x['route'] for x in part)
            err = next((x.get('err') for x in part if x.get('err')), '')
            parts.append(f"{label}: " + ', '.join(f'{key} {v}' for key, v in routes.items()) + (f' ({err[:90]})' if err else ''))
        return parts

    # Each group runs in its own script, so a client option persisted by one group cannot leak into the next.
    groups = [
        ('top', [('no options', {}), ('top-level proxy object', {'topProxy': 'proxy'}),
                 ('top-level proxy string', {'topProxy': 'string'})]),
        ('bad', [('client proxy string', {'clientProxy': 'string'}), ('client proxy url', {'clientProxy': 'url'}),
                 ('client proxy object literal', {'clientProxy': 'object'}), ('no options after them', {})]),
        ('sticky', [('client proxy object', {'clientProxy': 'proxy'}), ('no options after it', {}),
                    ('client NO_PROXY', {'clientProxy': 'noproxy'}), ('no options after it', {})]),
    ]
    for system_on in (False, True):
        r.system(system_on)
        for group, items in groups:
            steps = [dict({'api': 'get', 'scheme': 'http', 'n': k}, **kind) for _, kind in items]
            name = f"forms-{group}-{'sys' if system_on else 'nosys'}"
            results, _ = r.batch(name, steps, None, note=f"global proxy {'on' if system_on else 'off'}")
            for line in steps_summary(results, [label for label, _ in items]):
                print(f'    {line}')
    r.system(False)


def scenario_flap(r, apis, n, https_n):
    r.proxy.mode = 'ok'
    down_s = 5

    def flap_after(batch, count, down):
        def action():
            if wait_for(lambda: r.log.proxy_count(batch) >= count, 120, 0.05):
                r.proxy.down()
                time.sleep(down)
                r.proxy.up()
        return action

    r.system(True)
    for api in apis:
        r.batch(f'flap-sys-{api}-http', [{'api': api, 'scheme': 'http', 'n': n, 'intervalMs': 50, 'timeout': 10000}],
                r.no_direct, action=flap_after(f'flap-sys-{api}-http', 60, down_s), note=f'proxy down {down_s} s after 60')
    r.batch('flap-sys-get-http-r0', [{'api': 'get', 'scheme': 'http', 'n': n, 'intervalMs': 50, 'timeout': 10000, 'maxRetries': 0}],
            r.no_direct, action=flap_after('flap-sys-get-http-r0', 60, down_s), note=f'maxRetries 0, proxy down {down_s} s after 60')
    r.batch('flap-sys-get-https', [{'api': 'get', 'scheme': 'https', 'n': max(https_n * 2, 40), 'intervalMs': 100, 'timeout': 10000}],
            r.no_direct, action=flap_after('flap-sys-get-https', 15, 3), note='proxy down 3 s after 15 CONNECT')
    r.system(False)
    r.batch('flap-cli-get-http', [{'api': 'get', 'scheme': 'http', 'n': n, 'intervalMs': 50, 'timeout': 10000, 'clientProxy': 'proxy'}],
            r.no_direct, action=flap_after('flap-cli-get-http', 60, down_s), note=f'client proxy, down {down_s} s after 60')


def scenario_status(r, apis, n, https_n):
    k = max(10, n // 7)
    r.system(True)
    for mode in ('407', '502'):
        r.proxy.mode = mode
        for api in apis:
            results, _ = r.batch(f'st{mode}-{api}-http', [{'api': api, 'scheme': 'http', 'n': k}], r.no_direct)
            attempts = Counter(x['proxyAttempts'] for x in results)
            print(f'    attempts per call through the proxy: {dict(attempts)}')
        results, _ = r.batch(f'st{mode}-get-http-r0', [{'api': 'get', 'scheme': 'http', 'n': k, 'maxRetries': 0}], r.no_direct,
                             note='maxRetries 0')
        print(f"    attempts per call through the proxy: {dict(Counter(x['proxyAttempts'] for x in results))}")
        m = max(5, https_n // 3)
        _, connects = r.batch(f'st{mode}-get-https', [{'api': 'get', 'scheme': 'https', 'n': m}], r.no_direct)
        print(f'    CONNECT per call: {connects / m:.2f}')
        _, connects = r.batch(f'st{mode}-get-https-r0', [{'api': 'get', 'scheme': 'https', 'n': m, 'maxRetries': 0}], r.no_direct,
                              note='maxRetries 0')
        print(f'    CONNECT per call: {connects / m:.2f}')
    r.proxy.mode = 'ok'
    r.system(False)


def scenario_switch(r, apis, n, https_n):
    r.proxy.mode = 'ok'
    total = max(150, n * 3 // 4)

    def switch(batch, before, during):
        def action():
            if not wait_for(lambda: r.log.target_count(batch) >= before, 120, 0.05):
                return
            set_system_proxy(r.args.serial, f'{GUEST_HOST}:{r.ports[2]}')
            if not wait_for(lambda: r.log.target_count(batch) >= before + during, 180, 0.05):
                return
            set_system_proxy(r.args.serial, ':0')
        return action

    def report(results):
        # The process's own view of the global proxy decides what was expected for each request.
        on = [x for x in results if x['sp']]
        first_on = next((i for i, x in enumerate(results) if x['sp']), None)
        last_on = max((i for i, x in enumerate(results) if x['sp']), default=None)
        before = results[:first_on] if first_on is not None else results
        after = results[last_on + 1:] if last_on is not None else []
        c_on, c_before, c_after = Counter(x['route'] for x in on), Counter(x['route'] for x in before), Counter(x['route'] for x in after)
        print(f'    before the global proxy: {dict(c_before)}; while the process saw it: {dict(c_on)}; after it was cleared: {dict(c_after)}')
        stale_direct = c_on.get('direct', 0)
        stale_proxy = c_after.get('proxy', 0)
        return stale_direct, stale_proxy, len(on), len(after)

    def clear_after(batch, before):
        def action():
            if wait_for(lambda: r.log.target_count(batch) >= before, 120, 0.05):
                set_system_proxy(r.args.serial, ':0')
        return action

    def run(batch, step, action, note, start_on=False):
        r.system(start_on)
        results, _ = r.batch(batch, [step], None, action=action, note=note)
        sd, sp, n_on, n_after = report(results)
        # One request per change may race with the broadcast that updates the process, so one mismatch is tolerated.
        verdict = sd <= 1 and sp <= 1
        if not verdict:
            r.failures += 1
        print(f"    {'PASS' if verdict else 'FAIL'}: stale direct while set {sd} / {n_on}; stale proxy after clear {sp} / {n_after}")

    for api in apis:
        run(f'switch-{api}-http', {'api': api, 'scheme': 'http', 'n': total, 'intervalMs': 200},
            switch(f'switch-{api}-http', 20, 60), 'global proxy set after 20, cleared 60 later')
    # HTTPS with isInsecure builds a new TLS factory for every request, so no pooled connection is ever reused.
    run('switch-get-https', {'api': 'get', 'scheme': 'https', 'n': 100, 'intervalMs': 200},
        switch('switch-get-https', 15, 40), 'isInsecure, global proxy set after 15, cleared 40 later')
    # HTTPS as with a real certificate: the same TLS objects for every request (client options), so connections pool.
    run('switch-get-https-pooled', {'api': 'get', 'scheme': 'https', 'n': 100, 'intervalMs': 200, 'tlsOnce': True},
        switch('switch-get-https-pooled', 15, 40), 'one TLS factory, global proxy set after 15, cleared 40 later')
    run('switch-off-get-http', {'api': 'get', 'scheme': 'http', 'n': 100, 'intervalMs': 200},
        clear_after('switch-off-get-http', 20), 'global proxy on at start, cleared after 20', start_on=True)
    # Workarounds a script can use today.
    run('switch-get-http-close', {'api': 'get', 'scheme': 'http', 'n': total, 'intervalMs': 200, 'connClose': True},
        switch('switch-get-http-close', 20, 60), 'header Connection: close')
    run('switch-get-http-nopool', {'api': 'get', 'scheme': 'http', 'n': total, 'intervalMs': 200, 'noPool': True},
        switch('switch-get-http-nopool', 20, 60), 'client connectionPool with 0 idle connections')
    r.system(False)


SCENARIOS = {'system': scenario_system, 'retries': scenario_retries, 'client': scenario_client, 'forms': scenario_forms,
             'flap': scenario_flap, 'status': scenario_status, 'switch': scenario_switch}


def cleanup(serial):
    set_system_proxy(serial, ':0')
    run_as(serial, f'rm -f files/{PREFIX}*')
    print(f"cleanup: global proxy {shell(serial, 'settings get global http_proxy').strip() or 'null'}, device files removed")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--apk', type=Path)
    parser.add_argument('--port-base', type=int, default=18690)
    parser.add_argument('--only', default=','.join(SCENARIOS))
    parser.add_argument('--apis', default='get,post,request')
    parser.add_argument('--n', type=int, default=200)
    parser.add_argument('--https-n', type=int, default=30)
    parser.add_argument('--out', type=Path)
    parser.add_argument('--cleanup', action='store_true')
    args = parser.parse_args()

    if args.cleanup:
        cleanup(args.serial)
        return 0

    log = Log()
    workdir = Path(tempfile.mkdtemp(prefix='p19-'))
    _, _, proxy = start_servers(args.port_base, log, workdir)
    ports = (args.port_base, args.port_base + 1, args.port_base + 2)
    print(f'servers: target http {ports[0]}, https {ports[1]}, proxy {ports[2]} on 127.0.0.1 ({GUEST_HOST} in the emulator)')
    runner = Runner(args, ports, log, proxy)
    try:
        if not prepare(args.serial, args.apk):
            return 1
        apis = args.apis.split(',')
        for name in args.only.split(','):
            print(f'== {name}', flush=True)
            SCENARIOS[name](runner, apis, args.n, args.https_n)
    finally:
        set_system_proxy(args.serial, ':0')
        print(f"global proxy restored: {shell(args.serial, 'settings get global http_proxy').strip() or 'null'}")
        if args.out:
            args.out.write_text(json.dumps(runner.records, indent=1), encoding='utf-8')
        for f in workdir.iterdir():
            f.unlink()
        workdir.rmdir()
    print(f"result: {'PASS' if runner.failures == 0 else f'FAIL ({runner.failures} batches off the expectation)'}")
    return 0 if runner.failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
