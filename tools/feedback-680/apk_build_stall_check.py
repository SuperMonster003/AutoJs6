"""feedback-680 P10: reproduce the APK build that stays on "Creating unsigned APK" (F27) and check the fix.

Usage:
  py -3.12 -I tools/feedback-680/apk_build_stall_check.py SERIAL [--backup DIR] [--host-apk APK] [--plugin-apk APK]
      [--fresh] [--grant none|storage,write-settings,secure-settings,notifications] [--project sdcard|internal]
      [--background-after S] [--return-after S] [--timeout S] [--stall S] [--log-dir DIR] [--restore DIR]

Steps, in order:
  --backup DIR        pull the installed host (org.autojs.autojs6) and APK Builder plugin APKs into DIR and record
                      their versionCode and md5 before anything is installed (real devices only).
  --fresh             uninstall host and plugin first, so both start from a fresh install (no drawer permission, no
                      plugin data, wizard never shown: the build page is opened directly).
  --host-apk/--plugin-apk  install these APKs (host first, so the plugin finds the host permission).
  --grant             after install, revoke every permission below and grant only the listed ones:
                      storage (MANAGE_EXTERNAL_STORAGE appop, API 30+; READ / WRITE_EXTERNAL_STORAGE below),
                      write-settings (WRITE_SETTINGS appop), secure-settings (WRITE_SECURE_SETTINGS),
                      notifications (POST_NOTIFICATIONS, API 33+). "none" revokes all four.
  build               force-stop both apps, put a minimal project (project.json + main.js) on shared storage
                      (/sdcard/脚本/f680p10) or in the host's own files dir (--project internal), open the build page
                      through RunIntentActivity with a script and press "Build" (BuildActivity.buildApk), then poll
                      every few seconds: the progress dialog text (uiautomator dump, read only), the host / plugin
                      pid, oom adj, process state and freezer state (dumpsys activity processes), and the
                      RemoteApkBuildClient result line.
  --background-after  press HOME this many seconds after the build starts (the host leaves the foreground);
                      --return-after brings the build page back after that many further seconds.
  --restore DIR       install the APKs backed up in DIR again (-r -d) and check the installed md5.

Outcome per run: PASS (result line SUCCEEDED and the output APK exists), FAIL (result line FAILED / CANCELLED / ...,
or a precheck / error dialog), STALL (the dialog keeps the same step for --stall seconds without a result), or
NOT_STARTED (no progress dialog, e.g. the page could not read the project). Prints key values only; the full logcat
of both processes goes to --log-dir (default: not kept). Nothing on the screen is tapped: the build is started by the
script and system dialogs are left to the person at the device.
"""
import argparse
import base64
import hashlib
import json
import re
import subprocess
import sys
import time
from pathlib import Path

HOST = 'org.autojs.autojs6'
PLUGIN = 'org.autojs.plugin.apkbuilder.template'
RUN_INTENT = f'{HOST}/org.autojs.autojs.external.open.RunIntentActivity'
BUILD_ACTIVITY = 'org.autojs.autojs.ui.project.BuildActivity'
LOG_ACTIVITY = 'org.autojs.autojs.ui.log.LogActivity'
SDCARD_DIR = '/storage/emulated/0/脚本'
SDCARD_PROJECT = SDCARD_DIR + '/f680p10'
PROJECT_JSON = '{"name":"F680P10","packageName":"org.autojs.f680p10","versionName":"1.0.0","versionCode":1,"main":"main.js"}'
MAIN_JS = 'toast("f680 p10");\n'
OUTPUT_NAME = 'F680P10_v1.0.0.apk'
UI_DUMP = '/sdcard/f680_p10_ui.xml'
RESULT_LINE = re.compile(r'remote_apk_build seq=\d+ .*?status=(\w+) phase=(\w+) elapsed_ms=(\d+)(?: output_bytes=(-?\d+))? error=(\w+)')
TRIGGER_JS = r'''
(function () {
    var SRC = '__SRC__', INTERNAL = __INTERNAL__, ACCEPT_RISK = __ACCEPT_RISK__, TAG = 'F680P10';
    var Log = android.util.Log, ctx = context.getApplicationContext();
    if (INTERNAL) {
        var dir = new java.io.File(ctx.getFilesDir(), 'f680p10');
        dir.mkdirs();
        files.write(new java.io.File(dir, 'project.json').getPath(), '__PROJECT_JSON__');
        files.write(new java.io.File(dir, 'main.js').getPath(), 'toast("f680 p10");\n');
        SRC = dir.getPath();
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
            Log.i(TAG, 'TRIGGER OK src=' + SRC);
            return;
        }
        // The same order as BuildActivity.buildApk, except that the "plugin template not fully compatible"
        // prompt of a debug host paired with a plugin built for another host version is accepted here.
        // Method.invoke returns a boxed java.lang.Boolean, which is always truthy in JavaScript; compare its text.
        function ok(name) { return String(method(name).invoke(act)) === 'true'; }
        if (!onUi(function () { return ok('runBuildPrecheck'); })) { Log.i(TAG, 'TRIGGER OK precheck dialog'); return; }
        if (!onUi(function () { return ok('checkInputs') && ok('checkAbis'); })) {
            Log.w(TAG, 'TRIGGER FAIL inputs'); return;
        }
        var resolver = ctx.getClassLoader().loadClass('org.autojs.autojs.apkbuilder.template.TemplateApkResolver');
        var decision = resolver.getField('INSTANCE').get(null).resolveBlocking(act);
        if (!decision.getCanBuild()) { Log.w(TAG, 'TRIGGER FAIL template unavailable'); return; }
        var field = cls.getDeclaredField('mTemplateApkSource');
        field.setAccessible(true);
        onUi(function () { field.set(act, decision.getSource()); method('doBuildingApk').invoke(act); });
        Log.i(TAG, 'TRIGGER OK src=' + SRC + ' riskAccepted=' + decision.getRequiresUserConfirmation());
    } catch (e) { Log.w(TAG, 'TRIGGER FAIL ' + e); }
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


def md5(path):
    return hashlib.md5(Path(path).read_bytes()).hexdigest()


def sdk(serial):
    return int(shell(serial, 'getprop ro.build.version.sdk').strip() or 0)


def apk_paths(serial, package):
    return [line.split(':', 1)[1].strip() for line in shell(serial, f'pm path {package}').splitlines()
            if line.startswith('package:')]


def version_code(serial, package):
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {package}'))
    return match.group(1) if match else '-'


def install(serial, apk):
    out = adb(serial, 'install', '-r', '-d', '-t', str(apk), check=False)
    if 'Success' not in out:
        raise SystemExit(f'install {Path(apk).name}: FAIL {out.strip()[-300:]}')


def backup(serial, target):
    target = Path(target)
    if (target / 'backup.json').exists():
        print(f'backup: SKIP, {target} already holds a backup')
        return
    target.mkdir(parents=True, exist_ok=True)
    meta = {}
    for package in (HOST, PLUGIN):
        entries = {}
        for remote in apk_paths(serial, package):
            local = target / f'{package}-{Path(remote).name}'
            adb(serial, 'pull', remote, str(local))
            entries[local.name] = md5(local)
        if entries:
            meta[package] = {'versionCode': version_code(serial, package), 'md5': entries}
    (target / 'backup.json').write_text(json.dumps(meta, indent=2))
    print('backup: PASS ' + '; '.join(f"{p} {m['versionCode']} md5 " + ', '.join(v[:8] for v in m['md5'].values())
                                      for p, m in meta.items()))


def restore(serial, source):
    source = Path(source)
    meta = json.loads((source / 'backup.json').read_text())
    failures = 0
    for package in (HOST, PLUGIN):
        if package not in meta:
            if apk_paths(serial, package):
                out = adb(serial, 'uninstall', package, check=False)
                print(f"uninstall {package} (not there before): {'PASS' if 'Success' in out else 'FAIL'}")
                failures += 'Success' not in out
            continue
        apks = [str(source / name) for name in meta[package]['md5']]
        out = adb(serial, 'install-multiple' if len(apks) > 1 else 'install', '-r', '-d', '-t', *apks, check=False)
        pulled = {}
        for remote in apk_paths(serial, package):
            probe = source / f'restored-{package}-{Path(remote).name}'
            adb(serial, 'pull', remote, str(probe))
            pulled[f'{package}-{Path(remote).name}'] = md5(probe)
            probe.unlink()
        ok = 'Success' in out and pulled == meta[package]['md5']
        failures += not ok
        print(f"restore {package}: {'PASS' if ok else 'FAIL'} versionCode {version_code(serial, package)}, md5 "
              + ', '.join(v[:8] for v in pulled.values()))
    return failures


def apply_grants(serial, grants):
    level = sdk(serial)
    want = set(grants)
    if level >= 30:
        shell(serial, f"appops set {HOST} MANAGE_EXTERNAL_STORAGE {'allow' if 'storage' in want else 'default'}")
    for perm in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
        if level < 30:
            shell(serial, f"pm {'grant' if 'storage' in want else 'revoke'} {HOST} android.permission.{perm}")
    shell(serial, f"appops set {HOST} WRITE_SETTINGS {'allow' if 'write-settings' in want else 'default'}")
    shell(serial, f"pm {'grant' if 'secure-settings' in want else 'revoke'} {HOST} android.permission.WRITE_SECURE_SETTINGS")
    if level >= 33:
        shell(serial, f"pm {'grant' if 'notifications' in want else 'revoke'} {HOST} android.permission.POST_NOTIFICATIONS")
    time.sleep(2)
    shell(serial, f'am force-stop {HOST}')
    state = permission_state(serial)
    print('grants: ' + ', '.join(f'{k}={v}' for k, v in state.items()))
    return state


def permission_state(serial):
    level = sdk(serial)
    dump = shell(serial, f'dumpsys package {HOST}')

    def granted(perm):
        match = re.search(rf'android\.permission\.{perm}: granted=(\w+)', dump)
        return match.group(1) == 'true' if match else False

    def appop(op):
        out = shell(serial, f'appops get {HOST} {op}')
        return 'allow' in out
    return {
        'storage': appop('MANAGE_EXTERNAL_STORAGE') if level >= 30 else granted('WRITE_EXTERNAL_STORAGE'),
        'write-settings': appop('WRITE_SETTINGS'),
        'secure-settings': granted('WRITE_SECURE_SETTINGS'),
        'notifications': granted('POST_NOTIFICATIONS') if level >= 33 else True,
    }


def pid_of(serial, package):
    out = shell(serial, f'pidof {package}').strip()
    return out.split()[0] if out else ''


def proc_state(serial, package):
    dump = shell(serial, f'dumpsys activity processes {package}')
    record = re.search(r'\*APP\* UID \d+ ProcessRecord\{\w+ (\d+):' + re.escape(package) + r'/', dump)
    if not record:
        return {'pid': '', 'adj': '-', 'procState': '-', 'sched': '-', 'frozen': '-', 'cpu': '-', 'wchan': '-'}
    body = dump[record.start():]
    adj = re.search(r'oom adj: .*? cur=(-?\d+)', body)
    state = re.search(r'curProcState=(\d+)', body)
    sched = re.search(r'mCurSchedGroup=(\d+)', body)
    frozen = re.search(r'isFrozen=(\w+)', body)
    pid = record.group(1)
    # CPU time (utime + stime, clock ticks) and the kernel wait channel tell a frozen process (no CPU time, wchan in
    # the freezer, also for vendor freezers that dumpsys does not report) from one that is still working.
    stat = shell(serial, f'cat /proc/{pid}/stat').strip()
    fields = stat.rsplit(')', 1)[-1].split()
    cpu = str(int(fields[11]) + int(fields[12])) if len(fields) > 12 and fields[11].isdigit() else '?'
    wchan = shell(serial, f'cat /proc/{pid}/wchan').strip().splitlines()
    return {
        'pid': pid,
        'adj': adj.group(1) if adj else '?',
        'procState': state.group(1) if state else '?',
        'sched': sched.group(1) if sched else '?',
        'frozen': frozen.group(1) if frozen else '?',
        'cpu': cpu,
        'wchan': (wchan[0] if wchan and 'No such' not in wchan[0] and 'denied' not in wchan[0] else '?')[:28],
    }


def screen_texts(serial):
    # A failed dump (no idle state) must not leave the previous dump in place to be read again.
    out = shell(serial, f'rm -f {UI_DUMP}; uiautomator dump {UI_DUMP}', timeout=60)
    if 'dumped' not in out:
        return ['<ui dump failed>']
    xml = shell(serial, f'cat {UI_DUMP}')
    # A text holding double quotes (such as the stall notice quoting "All files access") is written as text='...'.
    texts = [a or b for a, b in re.findall(r'''text=(?:"([^"]*)"|'([^']*)')''', xml) if (a or b).strip()]
    return [t.replace('&quot;', '"').replace('&apos;', "'").replace('&amp;', '&').replace('&#10;', ' ')
            for t in texts]


def dialog_step(texts):
    """The progress dialog lists the steps, then "<current state>:" and a detail line; return the state line.

    Only the step being run ends with a colon there (the success dialog's "Built APK file path:" is skipped)."""
    for index, text in enumerate(texts):
        if text.rstrip().endswith((':', '：')) and len(text) < 160 and 'APK file path' not in text \
                and '文件路径' not in text:
            detail = texts[index + 1] if index + 1 < len(texts) else ''
            return text.rstrip(' :：') + (f' [{detail[:60]}]' if detail and not detail.startswith('/') else '')
    return ''


def dialog_title(texts):
    keys = ('Building APK', 'Build succeeded', 'Build failed', '打包', '构建')
    return next((t for t in texts if t.startswith(keys) or t in keys), '')


def put_project(serial, location, payload_mb=0):
    if location == 'internal':
        return None
    if location == 'sdcard-file':
        # A single script: the build page fills its fields from the file name alone, without reading the file.
        from tempfile import TemporaryDirectory
        with TemporaryDirectory() as tmp:
            (Path(tmp) / 'f680p10.js').write_text(MAIN_JS, encoding='utf-8')
            shell(serial, f"mkdir -p '{SDCARD_DIR}'; rm -f '{SDCARD_DIR}/f680p10'*.apk")
            adb(serial, 'push', str(Path(tmp) / 'f680p10.js'), SDCARD_DIR + '/')
        return SDCARD_DIR + '/f680p10.js'
    from tempfile import TemporaryDirectory
    with TemporaryDirectory() as tmp:
        (Path(tmp) / 'project.json').write_text(PROJECT_JSON, encoding='utf-8')
        (Path(tmp) / 'main.js').write_text(MAIN_JS, encoding='utf-8')
        shell(serial, f"rm -rf '{SDCARD_PROJECT}'; mkdir -p '{SDCARD_PROJECT}'")
        adb(serial, 'push', str(Path(tmp) / 'project.json'), str(Path(tmp) / 'main.js'), SDCARD_PROJECT + '/')
    if payload_mb:
        # Random bytes do not compress, so the build spends a while in each copy and in the unsigned APK step.
        shell(serial, f"mkdir -p '{SDCARD_PROJECT}/res' && dd if=/dev/urandom of='{SDCARD_PROJECT}/res/payload.bin' "
                      f"bs=1048576 count={payload_mb} 2>/dev/null", timeout=300)
    return SDCARD_PROJECT


def trigger(serial, source, accept_risk=False):
    script = (TRIGGER_JS.replace('__SRC__', source or '')
              .replace('__ACCEPT_RISK__', 'true' if accept_risk else 'false')
              .replace('__INTERNAL__', 'false' if source else 'true')
              .replace('__PROJECT_JSON__', PROJECT_JSON)
              .replace('__BUILD_ACTIVITY__', BUILD_ACTIVITY))
    payload = base64.b64encode(script.encode('utf-8')).decode('ascii')
    boot = f'eval(String(new java.lang.String(android.util.Base64.decode("{payload}", 0), "UTF-8")))'
    shell(serial, f"am start -n {RUN_INTENT} --es script '{boot}'")


def run_build(serial, args):
    shell(serial, f'am force-stop {HOST}')
    shell(serial, f'am force-stop {PLUGIN}')
    source = put_project(serial, args.project, args.payload_mb)
    adb(serial, 'logcat', '-c', check=False)
    # Android 14+ blocks an activity start from a host whose only activity has finished (ASM), so the log page keeps
    # the host in the foreground while the script opens the build page.
    shell(serial, f'am start -W -n {HOST}/{LOG_ACTIVITY}')
    time.sleep(2)
    started = time.monotonic()
    trigger(serial, source, args.accept_template_risk)
    timeline, last_step, last_change, result, outcome = [], None, started, None, None
    step_cpu = None
    frozen_at = frozen_pid = None
    thawed = False
    last_notice = ''
    backgrounded = returned = False
    pids = {}
    while True:
        now = time.monotonic() - started
        log = adb(serial, 'logcat', '-d', '-v', 'threadtime', '-s', 'F680P10:*', 'RemoteApkBuildClient:*',
                  'BuildActivity:*', check=False)
        if 'TRIGGER FAIL' in log:
            outcome = 'NOT_STARTED'
            print('  ' + [line for line in log.splitlines() if 'TRIGGER FAIL' in line][-1].split(': ', 1)[-1])
            break
        match = RESULT_LINE.search(log)
        texts = screen_texts(serial)
        step = dialog_step(texts)
        host, plugin = proc_state(serial, HOST), proc_state(serial, PLUGIN)
        for name, state in (('host', host), ('plugin', plugin)):
            if state['pid']:
                pids.setdefault(name, set()).add(state['pid'])
        if step != last_step:
            last_step, last_change = step, time.monotonic()
            step_cpu = plugin['cpu']
        sample = (f"{now:6.1f}s [{dialog_title(texts)}] step='{step}' host adj={host['adj']} ps={host['procState']} frozen={host['frozen']}"
                  f" plugin pid={plugin['pid'] or '-'} adj={plugin['adj']} ps={plugin['procState']}"
                  f" sched={plugin['sched']} frozen={plugin['frozen']} cpu={plugin['cpu']} wchan={plugin['wchan']}")
        key = re.sub(r'^\s*\S+ | cpu=\S+', '', sample)
        if not timeline or timeline[-1][0] != key or now - timeline[-1][1] >= 30:
            timeline.append((key, now))
            print('  ' + sample)
        if match:
            result = match
            break
        if any(t in ('预检', 'Precheck') or '打包前' in t or 'before building' in t for t in texts):
            outcome = 'PRECHECK'
            print('  precheck dialog: ' + ' | '.join(texts[:8]))
            break
        if now > 30 and 'TRIGGER' not in log:
            outcome = 'NOT_STARTED'
            print('  the trigger script did not report (RunIntentActivity did not run it)')
            break
        if now > 20 and not step and last_step in (None, '') and not plugin['pid'] and 'TRIGGER OK' in log:
            outcome = 'NOT_STARTED'
            break
        if args.freeze_plugin_on and not frozen_at and args.freeze_plugin_on in step and plugin['pid']:
            # SIGSTOP stands in for a system freezer stopping the plugin process (needs su: emulator images only).
            shell(serial, f"su 0 kill -STOP {plugin['pid']}")
            state = shell(serial, f"cat /proc/{plugin['pid']}/stat").split(') ', 1)[-1][:1]
            if state != 'T':
                print(f"  {now:6.1f}s SIGSTOP did not take effect (state {state or '?'}; this image has no su), "
                      f"the build goes on unfrozen")
                args.freeze_plugin_on = None
            else:
                frozen_at, frozen_pid = time.monotonic(), plugin['pid']
                print(f'  {now:6.1f}s plugin {frozen_pid} stopped (SIGSTOP) for {args.freeze_for:.0f} s')
        if frozen_at and not thawed and time.monotonic() - frozen_at >= args.freeze_for:
            shell(serial, f'su 0 kill -CONT {frozen_pid}')
            thawed = True
            last_change = time.monotonic()
            print(f'  {now:6.1f}s plugin {frozen_pid} continued (SIGCONT)')
        notice = next((t for t in texts if t.startswith(('Current step:', '当前步骤:'))), '')
        if notice and notice != last_notice:
            print(f'  {now:6.1f}s notice: {notice[:160]}')
        last_notice = notice
        on_step = args.background_on and args.background_on in step
        if not backgrounded and ((args.background_after is not None and now >= args.background_after) or on_step):
            shell(serial, 'input keyevent KEYCODE_HOME')
            if args.background_mode == 'other-app':
                # Another app becomes the "previous" one, so the host drops to a cached state (freezer after ~10 s).
                shell(serial, 'am start -W -a android.settings.SETTINGS')
                shell(serial, 'input keyevent KEYCODE_HOME')
            backgrounded, background_at = True, time.monotonic()
            print(f'  {now:6.1f}s HOME pressed ({args.background_mode})')
        if backgrounded and not returned and args.return_after is not None \
                and time.monotonic() - background_at >= args.return_after:
            shell(serial, f'am start -n {HOST}/{BUILD_ACTIVITY} --activity-reorder-to-front')
            returned = True
            last_change = time.monotonic()
            print(f'  {time.monotonic() - started:6.1f}s build page brought back')
        if step and time.monotonic() - last_change >= args.stall and not backgrounded and not (frozen_at and not thawed):
            outcome = 'STALL'
            break
        if backgrounded and returned and step and time.monotonic() - last_change >= args.stall:
            outcome = 'STALL'
            break
        if now >= args.timeout:
            outcome = 'STALL' if step else 'NOT_STARTED'
            break
        time.sleep(args.interval)
    elapsed = time.monotonic() - started
    if args.log_dir:
        save_logs(serial, Path(args.log_dir), pids)
    if result:
        status, phase, ms, size, error = result.groups()
        if args.project == 'sdcard-file':
            output = shell(serial, f"ls -l '{SDCARD_DIR}/' | grep -i 'f680p10.*[.]apk'")
            exists = '.apk' in output
        else:
            output = shell(serial, f"ls -l '{(source or '/data/user/0/' + HOST + '/files/f680p10')}/build/{OUTPUT_NAME}'")
            exists = OUTPUT_NAME in output and 'No such' not in output
        outcome = 'PASS' if status == 'SUCCEEDED' and (exists or not source) else 'FAIL'
        print(f'  result: status={status} phase={phase} elapsed_ms={ms} output_bytes={size} error={error}'
              f" output_on_disk={'yes' if exists else 'no' if source else 'n/a'}")
    else:
        final = proc_state(serial, PLUGIN)
        if step_cpu not in (None, '?', '-') and final['cpu'] not in ('?', '-'):
            print(f"  plugin CPU time during the last step: +{int(final['cpu']) - int(step_cpu)} ticks, "
                  f"frozen={final['frozen']} wchan={final['wchan']}")
        print(f"  last step '{last_step}' unchanged {time.monotonic() - last_change:.0f} s, texts: "
              + ' | '.join(screen_texts(serial)[:6]))
    print(f'build: {outcome} ({elapsed:.0f} s)')
    return outcome


def save_logs(serial, target, pids):
    target.mkdir(parents=True, exist_ok=True)
    full = adb(serial, 'logcat', '-d', '-v', 'threadtime', check=False)
    stamp = time.strftime('%H%M%S')
    for name, values in pids.items():
        lines = [line for line in full.splitlines() if any(re.match(rf'\S+ \S+\s+{pid}\s', line) for pid in values)]
        (target / f'{stamp}-{name}.log').write_text('\n'.join(lines), encoding='utf-8')
    system = [line for line in full.splitlines() if re.match(r'\S+ \S+\s+\d+\s+\d+ \w (ActivityManager|Freezer|'
                                                              r'CachedAppOptimizer|ActivityTaskManager)', line)]
    (target / f'{stamp}-system.log').write_text('\n'.join(system), encoding='utf-8')


def main():
    sys.stdout.reconfigure(line_buffering=True)
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--backup')
    parser.add_argument('--restore')
    parser.add_argument('--fresh', action='store_true')
    parser.add_argument('--host-apk')
    parser.add_argument('--plugin-apk')
    parser.add_argument('--grant', default=None, help='none or a comma list of storage,write-settings,'
                                                      'secure-settings,notifications')
    parser.add_argument('--project', choices=('sdcard', 'sdcard-file', 'internal'), default='sdcard')
    parser.add_argument('--no-build', action='store_true')
    parser.add_argument('--accept-template-risk', action='store_true',
                        help='debug host with a plugin built for another host version: accept the compatibility prompt '
                             'in the host process (precheck and input checks still run first; needs a 6.8.1+ host)')
    parser.add_argument('--background-after', type=float)
    parser.add_argument('--background-on', help='press HOME as soon as the dialog shows a step containing this text')
    parser.add_argument('--background-mode', choices=('home', 'other-app'), default='home')
    parser.add_argument('--return-after', type=float)
    parser.add_argument('--payload-mb', type=int, default=0, help='add an incompressible file of this size (MB)')
    parser.add_argument('--freeze-plugin-on', help='SIGSTOP the plugin process when the dialog shows a step containing '
                                                   'this text (emulator with su only)')
    parser.add_argument('--freeze-for', type=float, default=120)
    parser.add_argument('--timeout', type=float, default=300)
    parser.add_argument('--stall', type=float, default=120)
    parser.add_argument('--interval', type=float, default=2.0)
    parser.add_argument('--log-dir')
    args = parser.parse_args()
    serial = args.serial
    if args.backup:
        backup(serial, args.backup)
    if args.fresh:
        for package in (PLUGIN, HOST):
            if apk_paths(serial, package):
                out = adb(serial, 'uninstall', package, check=False)
                print(f"uninstall {package}: {'PASS' if 'Success' in out else 'FAIL ' + out.strip()[-200:]}")
    if args.host_apk:
        install(serial, args.host_apk)
    if args.plugin_apk:
        install(serial, args.plugin_apk)
    if args.host_apk or args.plugin_apk or args.fresh:
        print(f'installed: host {version_code(serial, HOST)}, plugin {version_code(serial, PLUGIN)}')
    if args.grant is not None:
        apply_grants(serial, [] if args.grant == 'none' else [g.strip() for g in args.grant.split(',') if g.strip()])
    failures = 0
    if not args.no_build and not args.restore:
        outcome = run_build(serial, args)
        failures += outcome not in ('PASS', 'PRECHECK')
        shell(serial, f'rm -f {UI_DUMP}')
    if args.restore:
        # Restoring ends a test round: no build, and the pushed projects and the UI dump are removed.
        failures += restore(serial, args.restore)
        shell(serial, f"rm -rf '{SDCARD_PROJECT}' '{SDCARD_DIR}/f680p10.js' {UI_DUMP}")
        left = shell(serial, f"ls -d '{SDCARD_PROJECT}' '{SDCARD_DIR}/f680p10.js' {UI_DUMP} 2>/dev/null")
        print(f"pushed files removed: {'PASS' if not left.strip() else 'FAIL ' + left.strip()}")
        failures += bool(left.strip())
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
