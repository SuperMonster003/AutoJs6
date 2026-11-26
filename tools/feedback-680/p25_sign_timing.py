"""feedback-680 P25.1: time each step of an APK build on a device, per signature scheme, two builds in a row (F40).

Usage:
  py -3.12 -I -X utf8 tools/feedback-680/p25_sign_timing.py SERIAL [--schemes all|"V1 + V2;V2"] [--runs 2]
      [--libs OpenCV] [--abis arm64-v8a] [--payload-mb N] [--project sdcard|internal] [--label NAME]
      [--background-at KEY] [--background-mode home|other-app] [--stall S] [--timeout S] [--markdown FILE]
      [--accept-template-risk] [--keep-output]

Per scheme: force-stop the host and the APK Builder plugin, write project.json with that scheme, then build --runs
times in a row without stopping anything in between (run 1 starts the plugin process, run 2 reuses it: the report says
the second build stays on "签名"). A script started through RunIntentActivity opens the build page and presses "Build"
(BuildActivity.buildApk; nothing on the screen is tapped), then reads the progress dialog every 100 ms in the host
process and logs each title change with SystemClock.elapsedRealtime(). A shell loop on the device samples the plugin
process every 0.5 s on the same clock (/proc/uptime): oom_score_adj, the freezer state (dumpsys), the scheduler state
and wchan, CPU time (utime + stime), RSS, Java / native heap (dumpsys meminfo, every 2 s) and the cgroups.

The dialog's "签名" step covers two sub-steps of the plugin: writing the unsigned APK (RemoteUnsignedApkWriter) and
apksig (com.mcal.apksigner signRelease, from "Using keystore" to "Sign completed"); they are timed apart.

One line per run: total, prepare / build / sign / clean (the dialog's own durations), unsigned APK, apksig, and for the
apksig window the plugin adj, frozen or not, cpuset, CPU ticks used with the CPU share, Java heap and RSS peaks, and
PASS / FAIL / STALL. The output APK's signature blocks are read back (V1 META-INF/*.SF, V2 / V3 / V3.1 blocks) to show
the requested scheme took effect, then the output is deleted. --markdown appends the rows as a table.
"""
import argparse
import base64
import re
import struct
import subprocess
import sys
import tempfile
import threading
import time
import zipfile
from pathlib import Path

HOST = 'org.autojs.autojs6'
PLUGIN = 'org.autojs.plugin.apkbuilder.template'
RUN_INTENT = f'{HOST}/org.autojs.autojs.external.open.RunIntentActivity'
BUILD_ACTIVITY = 'org.autojs.autojs.ui.project.BuildActivity'
LOG_ACTIVITY = 'org.autojs.autojs.ui.log.LogActivity'
SDCARD_DIR = '/storage/emulated/0/脚本'
PROJECT_NAME = 'f680p25'
SDCARD_PROJECT = f'{SDCARD_DIR}/{PROJECT_NAME}'
STOP_FILE = '/sdcard/f680_p25_stop'
SAMPLER = '/data/local/tmp/f680_p25_sampler.sh'
SAMPLER_RUN = '/data/local/tmp/f680_p25_sampler.run'
TAG = 'F680P25'
SCHEMES = ['V1 + V2', 'V1 + V3', 'V1 + V2 + V3', 'V1', 'V2 + V3', 'V2', 'V3']
OUTPUT_NAME = 'F680P25_v1.0.0.apk'
RESULT_LINE = re.compile(r'remote_apk_build seq=\d+ .*?status=(\w+) phase=(\w+) elapsed_ms=(\d+)'
                         r'(?: output_bytes=(-?\d+))? error=(\w+)')
# Resource names of the progress texts, mapped back from the localized dialog text by the script in the host process.
STEP_KEYS = {
    'text_creating_unsigned_apk': 'unsigned',
    'text_unsigned_apk_created': 'unsigned-done',
    'text_preparing_keystore': 'keystore',
    'text_using_keystore': 'apksig',
    'text_re_signing_apk': 're-signing',
    'text_sign_completed': 'sign-done',
    'text_writing_signed_apk': 'write-signed',
    'text_cleaning_workspace': 'clean',
    'text_build_completed': 'done',
    'text_processing': 'processing',
}

SAMPLER_SH = r'''#!/system/bin/sh
# feedback-680 P25.1: one line per 0.5 s for the APK Builder plugin process (and the host adj), until the run file goes.
PKG=$1
i=0
while [ -f __RUN__ ]; do
  T=$(cut -d' ' -f1 /proc/uptime)
  P=$(pidof $PKG)
  HP=$(pidof __HOST__)
  HA=-
  [ -n "$HP" ] && HA=$(cat /proc/${HP%% *}/oom_score_adj 2>/dev/null)
  if [ -n "$P" ]; then
    P=${P%% *}
    S=$(cat /proc/$P/stat 2>/dev/null)
    A=$(cat /proc/$P/oom_score_adj 2>/dev/null)
    W=$(cat /proc/$P/wchan 2>/dev/null)
    C=$(cat /proc/$P/cgroup 2>/dev/null | tr '\n' ' ')
    R=$(grep VmRSS /proc/$P/status 2>/dev/null | tr -s ' ' | cut -d' ' -f2)
    F=$(dumpsys activity processes $PKG | grep -m1 -o 'isFrozen=[a-z]*' | cut -d= -f2)
    H=
    if [ $((i % 4)) -eq 0 ]; then
      H=$(dumpsys meminfo $P | grep -E 'Java Heap:|Native Heap:' | tr -s ' ' | cut -d' ' -f4 | tr '\n' ',')
    fi
    echo "$T|$P|$A|$F|$W|$R|$H|$HA|$C|$S"
  else
    echo "$T|-|||||||$HA|"
  fi
  i=$((i + 1))
  sleep 0.5
done
'''

TRIGGER_JS = r'''
(function () {
    var SRC = '__SRC__', INTERNAL = __INTERNAL__, ACCEPT_RISK = __ACCEPT_RISK__, TAG = '__TAG__';
    var TIMEOUT_MS = __TIMEOUT_MS__, STOP = new java.io.File('__STOP__');
    var Log = android.util.Log, SystemClock = android.os.SystemClock, ctx = context.getApplicationContext();
    if (INTERNAL) {
        var dir = new java.io.File(ctx.getFilesDir(), '__PROJECT_NAME__');
        dir.mkdirs();
        files.write(new java.io.File(dir, 'project.json').getPath(), '__PROJECT_JSON__');
        files.write(new java.io.File(dir, 'main.js').getPath(), 'toast("f680 p25");\n');
        SRC = dir.getPath();
    }
    var res = ctx.getResources(), keys = __STEP_KEYS__, localized = {};
    Object.keys(keys).forEach(function (name) {
        var id = res.getIdentifier(name, 'string', ctx.getPackageName());
        if (id) localized[String(res.getString(id)).trim()] = keys[name];
    });
    function key(text) {
        var t = String(text).replace(/[:：]\s*$/, '').trim();
        return localized[t] || (t ? 'raw:' + t.substring(0, 60) : '');
    }
    var cls = ctx.getClassLoader().loadClass('__BUILD_ACTIVITY__');
    var captured = null;
    var cb = new android.app.Application.ActivityLifecycleCallbacks({
        onActivityCreated: function (a, b) {}, onActivityStarted: function (a) {},
        onActivityResumed: function (a) { if (cls.isInstance(a)) captured = a; },
        onActivityPaused: function (a) {}, onActivityStopped: function (a) {},
        onActivitySaveInstanceState: function (a, b) {}, onActivityDestroyed: function (a) {}
    });
    ctx.registerActivityLifecycleCallbacks(cb);
    ctx.startActivity(new android.content.Intent(ctx, cls)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra('__BUILD_ACTIVITY__.extra_source_file', SRC));
    for (var i = 0; i < 150 && captured == null; i++) sleep(100);
    ctx.unregisterActivityLifecycleCallbacks(cb);
    if (captured == null) { Log.w(TAG, 'TRIGGER FAIL no build page'); return; }
    sleep(2500);
    var act = captured;
    function method(name) { var mm = cls.getDeclaredMethod(name); mm.setAccessible(true); return mm; }
    var fieldCache = {};
    function field(name) {
        if (!(name in fieldCache)) {
            try { var ff = cls.getDeclaredField(name); ff.setAccessible(true); fieldCache[name] = ff; }
            catch (e) { fieldCache[name] = null; }
        }
        return fieldCache[name];
    }
    function text(name) {
        var ff = field(name), view = ff ? ff.get(act) : null;
        return view == null ? '' : String(view.getText());
    }
    function onUi(fn) {
        var done = new java.util.concurrent.CountDownLatch(1), out = { value: null, error: null };
        act.runOnUiThread(new java.lang.Runnable({ run: function () {
            try { out.value = fn(); } catch (e) { out.error = e; } finally { done.countDown(); }
        }}));
        done.await(10, java.util.concurrent.TimeUnit.SECONDS);
        if (out.error) throw out.error;
        return out.value;
    }
    try {
        if (!ACCEPT_RISK) {
            onUi(function () { method('buildApk').invoke(act); });
        } else {
            function ok(name) { return String(method(name).invoke(act)) === 'true'; }
            if (!onUi(function () { return ok('runBuildPrecheck'); })) { Log.w(TAG, 'TRIGGER FAIL precheck dialog'); return; }
            if (!onUi(function () { return ok('checkInputs') && ok('checkAbis'); })) { Log.w(TAG, 'TRIGGER FAIL inputs'); return; }
            var resolver = ctx.getClassLoader().loadClass('org.autojs.autojs.apkbuilder.template.TemplateApkResolver');
            var decision = resolver.getField('INSTANCE').get(null).resolveBlocking(act);
            if (!decision.getCanBuild()) { Log.w(TAG, 'TRIGGER FAIL template unavailable'); return; }
            var source = cls.getDeclaredField('mTemplateApkSource');
            source.setAccessible(true);
            onUi(function () { source.set(act, decision.getSource()); method('doBuildingApk').invoke(act); });
        }
        Log.i(TAG, 'TRIGGER OK ' + SystemClock.elapsedRealtime());
    } catch (e) { Log.w(TAG, 'TRIGGER FAIL ' + e); return; }
    var last = '', shown = false, goneSince = 0, end = SystemClock.elapsedRealtime() + TIMEOUT_MS;
    while (!STOP.exists() && SystemClock.elapsedRealtime() < end) {
        var snap = onUi(function () {
            var dlg = field('mProgressDialog') ? field('mProgressDialog').get(act) : null;
            return [dlg != null && dlg.isShowing(), key(text('mStateTitleText')), key(text('mStateContentText'))];
        });
        var now = SystemClock.elapsedRealtime(), line = snap[1] + ' | ' + snap[2];
        if (line !== last) { Log.i(TAG, 'STEP ' + now + ' ' + line); last = line; }
        if (snap[0]) { shown = true; goneSince = 0; }
        else if (shown) { if (!goneSince) goneSince = now; else if (now - goneSince > 1500) break; }
        sleep(100);
    }
    var durations = onUi(function () {
        return ['Prepare', 'Build', 'Sign', 'Clean'].map(function (n) { return text('mProgress' + n + 'DurationText'); });
    });
    Log.i(TAG, 'DUR ' + SystemClock.elapsedRealtime() + ' ' + durations.join(' / '));
    // A later NEW_TASK start would only bring this task back (no new instance, no onResume), so close the page.
    onUi(function () { act.finish(); });
})();
'''


def adb(serial, *args, check=True, timeout=600):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    err = (result.stderr or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out + (err if not check else '')


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def package_version(serial, package):
    dump = shell(serial, f'dumpsys package {package}')
    name = re.search(r'versionName=(\S+)', dump)
    code = re.search(r'versionCode=(\d+)', dump)
    flags = re.search(r'pkgFlags=\[([^\]]*)\]', dump)
    debuggable = ' debug' if flags and 'DEBUGGABLE' in flags.group(1) else ''
    return f"{name.group(1) if name else '-'} ({code.group(1) if code else '-'}{debuggable})"


def device_info(serial):
    props = {k: shell(serial, f'getprop {k}').strip() for k in (
        'ro.product.model', 'ro.build.version.release', 'ro.mi.os.version.incremental', 'ro.build.version.incremental')}
    low_power = shell(serial, 'settings get global low_power').strip()
    battery = re.search(r'level: (\d+)', shell(serial, 'dumpsys battery'))
    standby = shell(serial, f'am get-standby-bucket {PLUGIN}').strip()
    bg = shell(serial, f'appops get {PLUGIN} RUN_ANY_IN_BACKGROUND').strip()
    os_version = props['ro.mi.os.version.incremental'] or props['ro.build.version.incremental']
    return (f"{props['ro.product.model']}, Android {props['ro.build.version.release']}, {os_version}; "
            f"low_power={low_power}, battery={battery.group(1) if battery else '?'}%, plugin standby bucket {standby}, "
            f"plugin {bg or 'RUN_ANY_IN_BACKGROUND default'}")


def project_json(scheme, libs, abis):
    libs_json = ','.join(f'"{lib}"' for lib in libs)
    abis_json = ','.join(f'"{abi}"' for abi in abis)
    return ('{"name":"F680P25","packageName":"org.autojs.f680p25","versionName":"1.0.0","versionCode":1,'
            f'"main":"main.js","abis":[{abis_json}],"libs":[{libs_json}],"signatureScheme":"{scheme}"}}')


def put_project(serial, location, config, payload_mb):
    if location == 'internal':
        return None
    with tempfile.TemporaryDirectory() as tmp:
        (Path(tmp) / 'project.json').write_text(config, encoding='utf-8')
        (Path(tmp) / 'main.js').write_text('toast("f680 p25");\n', encoding='utf-8')
        keep_payload = payload_mb and shell(serial, f"stat -c %s '{SDCARD_PROJECT}/res/payload.bin'").strip() \
            == str(payload_mb * 1048576)
        shell(serial, f"mkdir -p '{SDCARD_PROJECT}'; rm -rf '{SDCARD_PROJECT}/build'"
                      + ('' if keep_payload else f"; rm -rf '{SDCARD_PROJECT}/res'"))
        adb(serial, 'push', str(Path(tmp) / 'project.json'), str(Path(tmp) / 'main.js'), SDCARD_PROJECT + '/')
    if payload_mb and not keep_payload:
        # Random bytes do not compress: every signing scheme has to read and digest all of them.
        shell(serial, f"mkdir -p '{SDCARD_PROJECT}/res' && dd if=/dev/urandom of='{SDCARD_PROJECT}/res/payload.bin' "
                      f"bs=1048576 count={payload_mb} 2>/dev/null", timeout=300)
    return SDCARD_PROJECT


def trigger(serial, source, config, accept_risk, timeout):
    step_keys = '{' + ','.join(f"'{k}':'{v}'" for k, v in STEP_KEYS.items()) + '}'
    script = (TRIGGER_JS.replace('__SRC__', source or '')
              .replace('__INTERNAL__', 'false' if source else 'true')
              .replace('__ACCEPT_RISK__', 'true' if accept_risk else 'false')
              .replace('__TAG__', TAG)
              .replace('__TIMEOUT_MS__', str(int(timeout * 1000)))
              .replace('__STOP__', STOP_FILE)
              .replace('__PROJECT_NAME__', PROJECT_NAME)
              .replace('__PROJECT_JSON__', config)
              .replace('__STEP_KEYS__', step_keys)
              .replace('__BUILD_ACTIVITY__', BUILD_ACTIVITY))
    payload = base64.b64encode(script.encode('utf-8')).decode('ascii')
    boot = f'eval(String(new java.lang.String(android.util.Base64.decode("{payload}", 0), "UTF-8")))'
    shell(serial, f"am start -n {RUN_INTENT} --es script '{boot}'")


class Sampler:
    """Runs the shell loop on the device and keeps its lines (device boot clock in seconds, then the values)."""

    def __init__(self, serial):
        self.serial, self.lines = serial, []
        shell(serial, f'touch {SAMPLER_RUN}')
        self.proc = subprocess.Popen(['adb', '-s', serial, 'shell', 'sh', SAMPLER, PLUGIN],
                                     stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        self.thread = threading.Thread(target=self._read, daemon=True)
        self.thread.start()

    def _read(self):
        for raw in self.proc.stdout:
            self.lines.append(raw.decode('utf-8', 'replace').strip())

    def stop(self):
        shell(self.serial, f'rm -f {SAMPLER_RUN}')
        try:
            self.proc.wait(timeout=10)
        except subprocess.TimeoutExpired:
            self.proc.kill()
        self.thread.join(timeout=5)
        return [parse_sample(line) for line in self.lines if '|' in line]


def parse_sample(line):
    parts = line.split('|', 9)
    parts += [''] * (10 - len(parts))
    t, pid, adj, frozen, wchan, rss, heap, host_adj, cgroup, stat = parts
    sample = {'t': float(t) if re.match(r'^[\d.]+$', t) else 0.0, 'pid': '' if pid == '-' else pid, 'adj': adj,
              'frozen': frozen, 'wchan': wchan, 'rss_kb': int(rss) if rss.isdigit() else 0, 'host_adj': host_adj,
              'java_kb': 0, 'native_kb': 0, 'cpuset': '', 'state': '', 'cpu': None}
    heaps = [h for h in heap.split(',') if h.isdigit()]
    if len(heaps) >= 2:
        sample['java_kb'], sample['native_kb'] = int(heaps[0]), int(heaps[1])
    cpuset = re.search(r'cpuset:(\S*)', cgroup)
    sample['cpuset'] = cpuset.group(1) if cpuset else ''
    fields = stat.rsplit(')', 1)[-1].split()
    if len(fields) > 12 and fields[11].isdigit():
        sample['state'] = fields[0]
        sample['cpu'] = int(fields[11]) + int(fields[12])
    return sample


def apk_schemes(path):
    data = Path(path).read_bytes()
    found = []
    with zipfile.ZipFile(path) as archive:
        if any(re.fullmatch(r'META-INF/[^/]+\.SF', name) for name in archive.namelist()):
            found.append('V1')
    eocd = data.rfind(b'PK\x05\x06')
    if eocd < 0:
        return found
    cd_offset = struct.unpack_from('<I', data, eocd + 16)[0]
    if data[cd_offset - 16:cd_offset] == b'APK Sig Block 42':
        size = struct.unpack_from('<Q', data, cd_offset - 24)[0]
        pos, end = cd_offset - size - 8 + 8, cd_offset - 24
        names = {0x7109871a: 'V2', 0xf05368c0: 'V3', 0x1b93ad61: 'V3.1'}
        while pos + 12 <= end:
            length = struct.unpack_from('<Q', data, pos)[0]
            block_id = struct.unpack_from('<I', data, pos + 8)[0]
            if block_id in names:
                found.append(names[block_id])
            pos += 8 + length
    return found


def parse_log(log):
    steps = []
    for match in re.finditer(rf'{TAG}\s*: STEP (\d+) (.*?) \| (.*)$', log, re.M):
        steps.append((int(match.group(1)) / 1000.0, match.group(2).strip(), match.group(3).strip()))
    durations = re.search(rf'{TAG}\s*: DUR \d+ (.*)$', log, re.M)
    trigger_ok = re.search(rf'{TAG}\s*: TRIGGER OK (\d+)', log)
    return steps, durations.group(1).strip() if durations else '', \
        int(trigger_ok.group(1)) / 1000.0 if trigger_ok else None


def first_time(steps, *names, after=None):
    for t, title, content in steps:
        if after is not None and t <= after:
            continue
        if title in names or content in names:
            return t
    return None


def first_other(steps, name, after):
    """Time of the first step after `after` whose title is not `name` (the poll can miss short steps)."""
    for t, title, content in steps:
        if t > after and title != name:
            return t
    return None


def window_stats(samples, start, end):
    inside = [s for s in samples if s['pid'] and start - 0.25 <= s['t'] <= end + 0.25]
    if not inside:
        return None
    cpus = [s['cpu'] for s in inside if s['cpu'] is not None]
    seconds = max(end - start, 0.001)
    ticks = cpus[-1] - cpus[0] if len(cpus) >= 2 else 0
    return {
        'adj': '/'.join(sorted({s['adj'] for s in inside if s['adj']}, key=lambda v: int(v) if v.lstrip('-').isdigit() else 0)),
        'host_adj': '/'.join(sorted({s['host_adj'] for s in inside if s['host_adj'] not in ('', '-')})),
        'frozen': 'yes' if any(s['frozen'] == 'true' or 'freez' in s['wchan'] for s in inside) else 'no',
        'cpuset': '/'.join(sorted({s['cpuset'] for s in inside if s['cpuset']})),
        'states': ''.join(sorted({s['state'] for s in inside if s['state']})),
        'ticks': ticks,
        'share': ticks / (100.0 * seconds),
        'java_mb': max((s['java_kb'] for s in inside), default=0) / 1024.0,
        'native_mb': max((s['native_kb'] for s in inside), default=0) / 1024.0,
        'rss_mb': max((s['rss_kb'] for s in inside), default=0) / 1024.0,
        'samples': len(inside),
        'pids': {s['pid'] for s in inside},
    }


def run_build(serial, args, scheme, run, source, config):
    shell(serial, f'rm -f {STOP_FILE}')
    adb(serial, 'logcat', '-c', check=False)
    sampler = Sampler(serial)
    started = time.monotonic()
    trigger(serial, source, config, args.accept_template_risk, args.timeout)
    result = None
    outcome = None
    last_change, last_steps = time.monotonic(), 0
    backgrounded = False
    log = ''
    while True:
        log = adb(serial, 'logcat', '-d', '-v', 'threadtime', '-s', f'{TAG}:*', 'RemoteApkBuildClient:*', check=False)
        if 'TRIGGER FAIL' in log:
            outcome = 'NOT_STARTED'
            print('    ' + [line for line in log.splitlines() if 'TRIGGER FAIL' in line][-1].split(': ', 1)[-1])
            break
        steps, _, _ = parse_log(log)
        if len(steps) != last_steps:
            last_steps, last_change = len(steps), time.monotonic()
        if args.background_at and not backgrounded and any(args.background_at in (s[1], s[2]) for s in steps):
            shell(serial, 'input keyevent KEYCODE_HOME')
            if args.background_mode == 'other-app':
                shell(serial, 'am start -W -a android.settings.SETTINGS')
                shell(serial, 'input keyevent KEYCODE_HOME')
            backgrounded = True
        match = RESULT_LINE.search(log)
        if match:
            result = match
            break
        now = time.monotonic() - started
        if now > 40 and 'TRIGGER OK' not in log:
            outcome = 'NOT_STARTED'
            print('    the trigger script did not report (RunIntentActivity did not run it)')
            break
        if steps and time.monotonic() - last_change >= args.stall:
            outcome = 'STALL'
            break
        if now >= args.timeout:
            outcome = 'STALL' if steps else 'NOT_STARTED'
            break
        time.sleep(0.5)
    shell(serial, f'touch {STOP_FILE}')
    for _ in range(12):
        log = adb(serial, 'logcat', '-d', '-v', 'threadtime', '-s', f'{TAG}:*', 'RemoteApkBuildClient:*', check=False)
        if f'{TAG}: DUR' in log or re.search(rf'{TAG}\s*: DUR', log) or outcome == 'NOT_STARTED':
            break
        time.sleep(0.5)
    samples = sampler.stop()
    steps, durations, trigger_at = parse_log(log)
    row = {'scheme': scheme, 'run': run, 'durations': durations, 'steps': steps}
    # Sign step = unsigned APK writing (template), then re-signing (template, apksig), then the host copying the
    # signed APK out of the plugin; each part ends at the first later step with another title.
    t_unsigned = first_time(steps, 'unsigned')
    t_apksig = first_other(steps, 'unsigned', t_unsigned) if t_unsigned else None
    t_sign_done = first_time(steps, 'sign-done', 'write-signed', 'clean', 'done', after=t_apksig) if t_apksig else None
    t_write = first_time(steps, 'write-signed', after=t_apksig) if t_apksig else None
    t_write_done = first_other(steps, 'write-signed', t_write) if t_write else None
    end_of_samples = samples[-1]['t'] if samples else None
    row['unsigned_s'] = (t_apksig - t_unsigned) if t_unsigned and t_apksig else None
    row['apksig_s'] = (t_sign_done - t_apksig) if t_apksig and t_sign_done else None
    row['transfer_s'] = (t_write_done - t_write) if t_write and t_write_done else None
    window_end = t_sign_done or end_of_samples
    sign_start = t_unsigned or t_apksig
    row['sign_stats'] = window_stats(samples, sign_start, window_end) if sign_start and window_end else None
    row['all_stats'] = window_stats(samples, trigger_at, end_of_samples) if trigger_at and end_of_samples else None
    row['schemes_found'] = ''
    if result:
        status, phase, ms, size, error = result.groups()
        row['total_s'] = int(ms) / 1000.0
        row['bytes'] = int(size) if size and size.lstrip('-').isdigit() else -1
        remote = (f'{source}/build/{OUTPUT_NAME}' if source
                  else f'/data/user/0/{HOST}/files/{PROJECT_NAME}/build/{OUTPUT_NAME}')
        if source and status == 'SUCCEEDED':
            with tempfile.TemporaryDirectory() as tmp:
                local = Path(tmp) / OUTPUT_NAME
                adb(serial, 'pull', remote, str(local), check=False)
                if local.exists():
                    row['schemes_found'] = ' + '.join(apk_schemes(local))
            if not args.keep_output:
                shell(serial, f"rm -f '{remote}'")
        expected = scheme.replace(' ', '')
        found = row['schemes_found'].replace(' ', '').replace('+V3.1', '')
        scheme_ok = not source or found == expected
        outcome = 'PASS' if status == 'SUCCEEDED' and scheme_ok else 'FAIL'
        row['status'] = f'{status}/{phase}' + ('' if error in ('NONE', 'None', 'null') else f'/{error}')
    else:
        row['total_s'] = time.monotonic() - started
        row['bytes'] = -1
        row['status'] = outcome
    row['outcome'] = outcome
    row['last_step'] = steps[-1][1] + (f' ({steps[-1][2]})' if steps and steps[-1][2] else '') if steps else '-'
    if outcome == 'STALL':
        shell(serial, f'am force-stop {HOST}')
        shell(serial, f'am force-stop {PLUGIN}')
    return row


def fmt(value, digits=1):
    return '-' if value is None else f'{value:.{digits}f}'


def print_row(row):
    s = row['sign_stats'] or {}
    print(f"  [{row['scheme']}] run {row['run']}: {row['outcome']} total {fmt(row['total_s'])} s "
          f"(dialog {row['durations'] or '-'}), unsigned {fmt(row['unsigned_s'])} s, apksig {fmt(row['apksig_s'])} s, copy out {fmt(row['transfer_s'])} s; "
          f"sign window: plugin adj {s.get('adj', '-')}, frozen {s.get('frozen', '-')}, cpuset {s.get('cpuset', '-')}, "
          f"state {s.get('states', '-')}, CPU {s.get('ticks', '-')} ticks ({fmt(s.get('share'), 2)} core), "
          f"Java heap {fmt(s.get('java_mb'))} MB, RSS {fmt(s.get('rss_mb'))} MB, host adj {s.get('host_adj', '-')}; "
          f"output {row['bytes']} B, signed {row['schemes_found'] or '-'}"
          + ('' if row['outcome'] == 'PASS' else f"; status {row['status']}, last step {row['last_step']}"))


def markdown_rows(label, rows):
    out = []
    for row in rows:
        s = row['sign_stats'] or {}
        out.append(f"| {label} | {row['scheme']} | {row['run']} | {row['outcome']} | {fmt(row['total_s'])} | "
                   f"{row['durations'] or '-'} | {fmt(row['unsigned_s'])} | {fmt(row['apksig_s'])} | {fmt(row['transfer_s'])} | "
                   f"{s.get('adj', '-')} | {s.get('frozen', '-')} | {s.get('cpuset', '-') or '-'} | "
                   f"{s.get('ticks', '-')} ({fmt(s.get('share'), 2)}) | {fmt(s.get('java_mb'))} / {fmt(s.get('rss_mb'))} | "
                   f"{row['schemes_found'] or '-'} |")
    return out


def main():
    sys.stdout.reconfigure(line_buffering=True)
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--schemes', default='all', help='"all" or a list separated by ";" (labels as on the build page)')
    parser.add_argument('--runs', type=int, default=2)
    parser.add_argument('--libs', default='OpenCV', help='comma list of build page library labels ("" for none)')
    parser.add_argument('--abis', default='arm64-v8a')
    parser.add_argument('--payload-mb', type=int, default=0, help='add an incompressible file of this size (MB)')
    parser.add_argument('--project', choices=('sdcard', 'internal'), default='sdcard')
    parser.add_argument('--label', help='group name for the table (default: host and plugin versions)')
    parser.add_argument('--background-at', help='press HOME once the dialog reaches this step key (unsigned, apksig, ...)')
    parser.add_argument('--background-mode', choices=('home', 'other-app'), default='home')
    parser.add_argument('--accept-template-risk', action='store_true',
                        help='debug host with a plugin built for another host version: accept the compatibility '
                             'prompt in the host process (needs a 6.8.1+ host)')
    parser.add_argument('--stall', type=float, default=240, help='no new dialog text for this long: STALL')
    parser.add_argument('--timeout', type=float, default=900)
    parser.add_argument('--keep-output', action='store_true')
    parser.add_argument('--markdown', help='append the rows to this file as a markdown table')
    parser.add_argument('--cleanup', action='store_true', help='only remove the pushed project, sampler and marker')
    args = parser.parse_args()
    serial = args.serial
    if args.cleanup:
        shell(serial, f"rm -rf '{SDCARD_PROJECT}' {STOP_FILE} {SAMPLER} {SAMPLER_RUN}")
        shell(serial, f'run-as {HOST} rm -rf files/{PROJECT_NAME} 2>/dev/null')
        left = shell(serial, f"ls -d '{SDCARD_PROJECT}' {STOP_FILE} {SAMPLER} {SAMPLER_RUN} 2>/dev/null").strip()
        print(f"cleanup: {'PASS' if not left else 'FAIL ' + left}")
        return 1 if left else 0
    schemes = SCHEMES if args.schemes == 'all' else [s.strip() for s in args.schemes.split(';') if s.strip()]
    libs = [lib.strip() for lib in args.libs.split(',') if lib.strip()]
    abis = [abi.strip() for abi in args.abis.split(',') if abi.strip()]
    host_version, plugin_version = package_version(serial, HOST), package_version(serial, PLUGIN)
    label = args.label or f'host {host_version}, plugin {plugin_version}'
    print(f'device: {device_info(serial)}')
    print(f'host {host_version}, plugin {plugin_version}; libs {libs or "-"}, abis {abis}, payload {args.payload_mb} MB, '
          f'project {args.project}' + (f', HOME at {args.background_at} ({args.background_mode})' if args.background_at else ''))
    with tempfile.TemporaryDirectory() as tmp:
        script = Path(tmp) / 'sampler.sh'
        script.write_bytes(SAMPLER_SH.replace('__RUN__', SAMPLER_RUN).replace('__HOST__', HOST).encode('utf-8'))
        adb(serial, 'push', str(script), SAMPLER)
    rows = []
    failures = 0
    for scheme in schemes:
        config = project_json(scheme, libs, abis)
        shell(serial, f'am force-stop {HOST}')
        shell(serial, f'am force-stop {PLUGIN}')
        source = put_project(serial, args.project, config, args.payload_mb)
        # Android 14+ blocks an activity start from a host whose only activity has finished (ASM), so the log page
        # keeps the host in the foreground while the script opens the build page.
        shell(serial, f'am start -W -n {HOST}/{LOG_ACTIVITY}')
        time.sleep(2)
        for run in range(1, args.runs + 1):
            row = run_build(serial, args, scheme, run, source, config)
            rows.append(row)
            print_row(row)
            failures += row['outcome'] != 'PASS'
            if row['outcome'] in ('NOT_STARTED', 'STALL'):
                break
            if row['outcome'] == 'FAIL':
                # A failed build opens the error page in its own task, after which the next build page start is
                # ignored; restarting the host (not the plugin) keeps the runs of this scheme consecutive for the plugin.
                shell(serial, f'am force-stop {HOST}')
            shell(serial, f'am start -W -n {HOST}/{LOG_ACTIVITY}')
            time.sleep(2)
    shell(serial, f'rm -f {STOP_FILE}')
    if args.markdown:
        path = Path(args.markdown)
        lines = []
        if not path.exists() or not path.read_text(encoding='utf-8').strip():
            lines += ['| group | scheme | run | result | total s | dialog prepare / build / sign / clean | unsigned APK s | '
                      'apksig s | copy out s | plugin adj | frozen | cpuset | CPU ticks (cores) | Java heap / RSS MB | signed |',
                      '| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |']
        lines += markdown_rows(label, rows)
        with path.open('a', encoding='utf-8') as handle:
            handle.write('\n'.join(lines) + '\n')
    passed = sum(row['outcome'] == 'PASS' for row in rows)
    print(f'summary: {passed} / {len(rows)} PASS')
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
