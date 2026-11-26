"""feedback-680 P25.2 / P25.3: device check of the signing heartbeat and of a cancel during signing (T11).

Usage:
  py -3.12 -I -X utf8 tools/feedback-680/p25_heartbeat_cancel_check.py SERIAL [--mode heartbeat|cancel|both]
      [--sign-delay 120] [--cancel-rounds 2] [--cancel-after 8] [--scheme "V1 + V2"] [--libs OpenCV]
      [--abis arm64-v8a] [--cleanup]

Needs a debug build of the APK Builder template with the P25 hooks: `debug.autojs6.apkbuilder.sign_delay_ms` makes the
signing step wait before apksig runs (release builds ignore it), so the signing takes longer than the host's 90 s
stall notice. The script sets the property, opens the build page through RunIntentActivity and presses "Build"
(BuildActivity.buildApk), then reads the progress dialog every 200 ms in the host process: its title, its content
(the step and the heartbeat line "elapsed N s") and the stall notice. Nothing on the screen is tapped; the cancel is
BuildActivity.requestBuildAbort, which the dialog's abort button calls.

heartbeat: one build with the delay (default 120 s). PASS when the build succeeds, the heartbeat line keeps counting
past 90 s, and the stall notice never shows.

cancel: per round, a build with the delay is aborted once the dialog has shown "Re-signing APK" for --cancel-after
seconds. PASS when the result is CANCELLED within a few seconds, no ClosedByInterruptException reaches the log, the
output directory, the host's build cache and the plugin's cache hold no new files, and a build started right after
(without the delay) succeeds.

The property is reset to 0 at the end. Output: one line per check with the key numbers and PASS / FAIL.
"""
import argparse
import base64
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import p25_sign_timing as base  # noqa: E402

HOST, PLUGIN, TAG = base.HOST, base.PLUGIN, 'F680P25HB'
DELAY_PROPERTY = 'debug.autojs6.apkbuilder.sign_delay_ms'
STALL_NOTICE_SECONDS = 90

CHECK_JS = r'''
(function () {
    var SRC = '__SRC__', TAG = '__TAG__', TIMEOUT_MS = __TIMEOUT_MS__, CANCEL_AFTER_MS = __CANCEL_AFTER_MS__;
    var STOP = new java.io.File('__STOP__');
    var Log = android.util.Log, SystemClock = android.os.SystemClock, ctx = context.getApplicationContext();
    var res = ctx.getResources(), pkg = ctx.getPackageName();
    var resign = String(res.getString(res.getIdentifier('text_re_signing_apk', 'string', pkg))).trim();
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
    function field(name) {
        try { var ff = cls.getDeclaredField(name); ff.setAccessible(true); return ff.get(act); } catch (e) { return null; }
    }
    function text(view) { return view == null ? '' : String(view.getText()).trim(); }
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
        onUi(function () { method('buildApk').invoke(act); });
        Log.i(TAG, 'TRIGGER OK ' + SystemClock.elapsedRealtime());
    } catch (e) { Log.w(TAG, 'TRIGGER FAIL ' + e); return; }
    var last = '', shown = false, goneSince = 0, resignSince = 0, cancelled = false;
    var end = SystemClock.elapsedRealtime() + TIMEOUT_MS;
    while (!STOP.exists() && SystemClock.elapsedRealtime() < end) {
        var snap = onUi(function () {
            var dlg = field('mProgressDialog'), notice = field('mStateNoticesText');
            var noticeShown = notice != null && notice.getVisibility() == android.view.View.VISIBLE && text(notice) !== '';
            return [dlg != null && dlg.isShowing(), text(field('mStateTitleText')),
                text(field('mStateContentText')).replace(/\s*\n\s*/g, ' / '), noticeShown ? 'NOTICE' : '-'];
        });
        var now = SystemClock.elapsedRealtime(), line = snap[1] + ' | ' + snap[2] + ' | ' + snap[3];
        if (line !== last) { Log.i(TAG, 'STATE ' + now + ' ' + line); last = line; }
        if (CANCEL_AFTER_MS > 0 && !cancelled && snap[2].indexOf(resign) === 0) {
            if (!resignSince) resignSince = now;
            else if (now - resignSince >= CANCEL_AFTER_MS) {
                onUi(function () { method('requestBuildAbort').invoke(act); });
                Log.i(TAG, 'CANCEL ' + SystemClock.elapsedRealtime());
                cancelled = true;
            }
        }
        if (snap[0]) { shown = true; goneSince = 0; }
        else if (shown) { if (!goneSince) goneSince = now; else if (now - goneSince > 1500) break; }
        sleep(200);
    }
    Log.i(TAG, 'END ' + SystemClock.elapsedRealtime());
    onUi(function () { act.finish(); });
})();
'''

STATE_LINE = re.compile(rf'{TAG}\s*: STATE (\d+) (.*?) \| (.*?) \| (NOTICE|-)\s*$', re.M)
ELAPSED = re.compile(r'(\d+)\s*s\b')


def shell(serial, command, timeout=120):
    return base.shell(serial, command, timeout)


def trigger(serial, source, timeout, cancel_after):
    script = (CHECK_JS.replace('__SRC__', source)
              .replace('__TAG__', TAG)
              .replace('__TIMEOUT_MS__', str(int(timeout * 1000)))
              .replace('__CANCEL_AFTER_MS__', str(int(cancel_after * 1000)))
              .replace('__STOP__', base.STOP_FILE)
              .replace('__BUILD_ACTIVITY__', base.BUILD_ACTIVITY))
    payload = base64.b64encode(script.encode('utf-8')).decode('ascii')
    boot = f'eval(String(new java.lang.String(android.util.Base64.decode("{payload}", 0), "UTF-8")))'
    shell(serial, f"am start -n {base.RUN_INTENT} --es script '{boot}'")


def set_delay(serial, seconds):
    shell(serial, f'setprop {DELAY_PROPERTY} {int(seconds * 1000)}')
    return shell(serial, f'getprop {DELAY_PROPERTY}').strip() == str(int(seconds * 1000))


def private_files(serial, package, dirs):
    out = shell(serial, f"run-as {package} sh -c 'find {dirs} -type f 2>/dev/null'")
    return set(line.strip() for line in out.splitlines() if line.strip() and 'run-as:' not in line)


def leftovers(serial, plugin_baseline):
    """Files a build left: the output directory, the host's build cache, new files in the plugin's cache."""
    found = [f'output:{name}' for name in shell(serial, f"ls '{base.SDCARD_PROJECT}/build' 2>/dev/null").split()]
    found += [f'host:{path}' for path in private_files(serial, HOST, 'cache/build')]
    found += [f'plugin:{path}' for path in private_files(serial, PLUGIN, 'cache files') - plugin_baseline]
    return found


def build(serial, source, timeout, cancel_after=0.0):
    """One build; returns the parsed states, the result line, the cancel time and the ClosedByInterrupt lines."""
    shell(serial, f'rm -f {base.STOP_FILE}')
    base.adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -W -n {HOST}/{base.LOG_ACTIVITY}')
    time.sleep(2)
    started = time.monotonic()
    trigger(serial, source, timeout, cancel_after)
    result, log = None, ''
    while time.monotonic() - started < timeout + 30:
        log = base.adb(serial, 'logcat', '-d', '-v', 'threadtime', '-s', f'{TAG}:*', 'RemoteApkBuildClient:*',
                       check=False)
        if 'TRIGGER FAIL' in log or (time.monotonic() - started > 40 and 'TRIGGER OK' not in log):
            break
        result = base.RESULT_LINE.search(log)
        if result and re.search(rf'{TAG}\s*: END', log):
            break
        time.sleep(1)
    shell(serial, f'touch {base.STOP_FILE}')
    time.sleep(1.5)
    log = base.adb(serial, 'logcat', '-d', '-v', 'threadtime', '-s', f'{TAG}:*', 'RemoteApkBuildClient:*',
                   check=False)
    result = base.RESULT_LINE.search(log)
    states = [(int(m.group(1)) / 1000.0, m.group(2).strip(), m.group(3).strip(), m.group(4) == 'NOTICE')
              for m in STATE_LINE.finditer(log)]
    cancel = re.search(rf'{TAG}\s*: CANCEL (\d+)', log)
    trigger_ok = re.search(rf'{TAG}\s*: TRIGGER OK (\d+)', log)
    full = base.adb(serial, 'logcat', '-d', '-v', 'brief', check=False)
    interrupt_lines = [line for line in full.splitlines() if 'ClosedByInterruptException' in line]
    return {
        'states': states,
        'result': result.groups() if result else None,
        'cancel_at': int(cancel.group(1)) / 1000.0 if cancel else None,
        'trigger_at': int(trigger_ok.group(1)) / 1000.0 if trigger_ok else None,
        'interrupts': interrupt_lines,
        'trigger_fail': 'TRIGGER FAIL' in log,
    }


def heartbeat_elapsed(states, resign_text=None):
    """The heartbeat seconds shown during signing: the number in the last ' / ' part of the content."""
    values = []
    for _, title, content, _ in states:
        parts = content.split(' / ')
        if len(parts) >= 2:
            match = ELAPSED.search(parts[-1])
            if match:
                values.append(int(match.group(1)))
    return values


def check_heartbeat(serial, source, delay):
    if not set_delay(serial, delay):
        print('heartbeat: FAIL (could not set the debug property)')
        return False
    run = build(serial, source, timeout=delay + 300)
    set_delay(serial, 0)
    status = run['result'][0] if run['result'] else 'NO_RESULT'
    total = int(run['result'][2]) / 1000.0 if run['result'] else None
    beats = heartbeat_elapsed(run['states'])
    notice = any(s[3] for s in run['states'])
    longest = max(beats) if beats else 0
    ok = status == 'SUCCEEDED' and longest >= STALL_NOTICE_SECONDS + 10 and not notice
    print(f"heartbeat: delay {delay} s, result {status}, total {base.fmt(total)} s, heartbeat lines {len(beats)}, "
          f"last shown {longest} s, stall notice {'shown' if notice else 'never'}: {'PASS' if ok else 'FAIL'}")
    return ok


def check_cancel(serial, source, delay, rounds, cancel_after):
    plugin_baseline = private_files(serial, PLUGIN, 'cache files')
    all_ok = True
    for index in range(1, rounds + 1):
        base.put_project(serial, 'sdcard', base.project_json(ARGS.scheme, LIBS, ABIS), 0)
        if not set_delay(serial, delay):
            print(f'cancel round {index}: FAIL (could not set the debug property)')
            return False
        run = build(serial, source, timeout=delay + 300, cancel_after=cancel_after)
        set_delay(serial, 0)
        status = run['result'][0] if run['result'] else 'NO_RESULT'
        phase = run['result'][1] if run['result'] else '-'
        closed = None
        if run['cancel_at'] is not None:
            after = [s for s in run['states'] if s[0] >= run['cancel_at']]
            closed = (run['states'][-1][0] - run['cancel_at']) if after else None
        time.sleep(2)
        left = leftovers(serial, plugin_baseline)
        cancel_ok = (status == 'CANCELLED' and run['cancel_at'] is not None and not run['interrupts']
                     and not left and (closed is None or closed <= 10))
        print(f"cancel round {index}: aborted {'yes' if run['cancel_at'] else 'no'} after {cancel_after:.0f} s of "
              f"re-signing, result {status}/{phase}, dialog closed {base.fmt(closed)} s after the abort, "
              f"ClosedByInterruptException lines {len(run['interrupts'])}, leftovers {len(left)}"
              f"{' (' + ', '.join(left[:4]) + ')' if left else ''}: {'PASS' if cancel_ok else 'FAIL'}")
        # Build again at once, without the delay: the template must be ready for the next build.
        again = build(serial, source, timeout=300)
        again_status = again['result'][0] if again['result'] else 'NO_RESULT'
        output = shell(serial, f"ls '{base.SDCARD_PROJECT}/build' 2>/dev/null").split()
        shell(serial, f"rm -rf '{base.SDCARD_PROJECT}/build'")
        time.sleep(2)
        left_again = leftovers(serial, plugin_baseline)
        again_ok = again_status == 'SUCCEEDED' and base.OUTPUT_NAME in output and not left_again
        print(f"rebuild after round {index}: result {again_status}, total "
              f"{base.fmt(int(again['result'][2]) / 1000.0 if again['result'] else None)} s, output "
              f"{'present' if base.OUTPUT_NAME in output else 'missing'}, leftovers after removing it {len(left_again)}"
              f"{' (' + ', '.join(left_again[:4]) + ')' if left_again else ''}: {'PASS' if again_ok else 'FAIL'}")
        all_ok = all_ok and cancel_ok and again_ok
    return all_ok


def main():
    global ARGS, LIBS, ABIS
    sys.stdout.reconfigure(line_buffering=True)
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--mode', choices=('heartbeat', 'cancel', 'both'), default='both')
    parser.add_argument('--sign-delay', type=float, default=120, help='seconds the signing waits in the heartbeat check')
    parser.add_argument('--cancel-delay', type=float, default=60, help='seconds the signing waits in a cancel round')
    parser.add_argument('--cancel-rounds', type=int, default=2)
    parser.add_argument('--cancel-after', type=float, default=8, help='abort after this long on "Re-signing APK"')
    parser.add_argument('--scheme', default='V1 + V2')
    parser.add_argument('--libs', default='OpenCV')
    parser.add_argument('--abis', default='arm64-v8a')
    parser.add_argument('--cleanup', action='store_true', help='only reset the property and remove the project')
    ARGS = parser.parse_args()
    serial = ARGS.serial
    LIBS = [lib.strip() for lib in ARGS.libs.split(',') if lib.strip()]
    ABIS = [abi.strip() for abi in ARGS.abis.split(',') if abi.strip()]
    if ARGS.cleanup:
        set_delay(serial, 0)
        shell(serial, f"rm -rf '{base.SDCARD_PROJECT}' {base.STOP_FILE}")
        left = shell(serial, f"ls -d '{base.SDCARD_PROJECT}' {base.STOP_FILE} 2>/dev/null").strip()
        prop = shell(serial, f'getprop {DELAY_PROPERTY}').strip()
        ok = not left and prop in ('', '0')
        print(f"cleanup: property {prop or '(unset)'}, {'PASS' if ok else 'FAIL ' + left}")
        return 0 if ok else 1
    print(f'device: {base.device_info(serial)}')
    print(f'host {base.package_version(serial, HOST)}, plugin {base.package_version(serial, PLUGIN)}; '
          f'scheme {ARGS.scheme}, libs {LIBS or "-"}, abis {ABIS}')
    shell(serial, f'am force-stop {HOST}')
    shell(serial, f'am force-stop {PLUGIN}')
    source = base.put_project(serial, 'sdcard', base.project_json(ARGS.scheme, LIBS, ABIS), 0)
    results = []
    try:
        if ARGS.mode in ('heartbeat', 'both'):
            results.append(check_heartbeat(serial, source, ARGS.sign_delay))
            shell(serial, f"rm -rf '{base.SDCARD_PROJECT}/build'")
        if ARGS.mode in ('cancel', 'both'):
            results.append(check_cancel(serial, source, ARGS.cancel_delay, ARGS.cancel_rounds, ARGS.cancel_after))
    finally:
        set_delay(serial, 0)
        shell(serial, f'rm -f {base.STOP_FILE}')
    print(f"summary: {'PASS' if all(results) else 'FAIL'} ({sum(results)} / {len(results)} checks)")
    return 0 if all(results) else 1


if __name__ == '__main__':
    sys.exit(main())
