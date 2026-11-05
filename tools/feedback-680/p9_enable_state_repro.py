"""Device check for feedback-680 P9 (F21): paths that switch an enabled plugin off while scripts run.

Usage: py -3.12 -I -u tools/feedback-680/p9_enable_state_repro.py -s SERIAL --case w1|w2|w5|w6 --work DIR
           [--package PKG] [--plugin-apk APK] [--runs 3] [--leave stay|home] [--kill-seconds 10] [--expect bug|fixed]

The host must be a debuggable build (run-as) and the plugin (default: Pinyin) must be installed and reachable.
  w1  Plugin Center discovery cannot reach the plugin (the plugin process is stopped again and again with
      `am force-stop` while the discovery runs, like a vendor that kills a plugin started in the background), then a
      script calls pinyin.simple(). Bug: the discovery suspends the plugin (stored enabled=false, suspended=true) and
      the script call fails with "is not enabled in Plugin Center" although the plugin is reachable again; reopening
      Plugin Center restores it. Fixed: the script call reconnects and restores the plugin.
      --leave home presses HOME 1.5 s after Plugin Center opened (the list keeps loading after the page is left).
      --unreachable freezes every process of the plugin (SIGSTOP, root adb shell) while the script calls it. Fixed:
      the call fails with the message of a suspension ("cannot be connected right now"), not "is not enabled", and
      the plugin stays suspended.
  w2  The plugin is reinstalled (`adb install -r --plugin-apk`) while Plugin Center is shown; the stored switch is
      polled for 15 s. Bug: a lasting off (enabled=false without suspended) appears.
  w5  A script switches the plugin on through PluginEnableStore and kills the host process right away (optionally
      after --delay-ms). Bug: the stored switch reads off after the host is gone (the asynchronous apply() was lost).
  w6  P9.5 (Q34 B): the plugin is switched on (not suspended, no Plugin Center discovery before); after a warm call it
      is force-stopped (a frozen plugin that is still bound only blocks the call until the thaw) and every process of it
      is frozen (SIGSTOP, root adb shell; a restarted process waits for a debugger, `am set-debug-app -w`) while a
      script calls it, so the call has to bind again and cannot. Bug (6.8.0 to P9.4): the call fails with "Missing
      required plugin" although the plugin is installed and switched on. Fixed: the call fails with "No available
      enabled ... plugin variants found (*): <package>/<service>: <connection error>"; after the thaw the call is OK.
Every run starts from the plugin switched on (w5: off), the enable store is written back byte for byte at the end.
Prints one line per run with the key values (no screen text) and a summary; returns 1 on FAIL (--expect fixed) or
when nothing could be measured.
zh-CN: feedback-680 P9 (F21) 设备检查: 脚本运行期间把已启用插件改成关闭的路径 (W1 发现连不上即挂起, W2 覆盖安装, W5 写入丢失).
"""
import argparse
import hashlib
import pathlib
import re
import subprocess
import sys
import time

HOST = "org.autojs.autojs6"
STORE = "shared_prefs/plugin_center_enable_state.xml"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
PINYIN = "io.github.supermonster003.autojs6.plugin.pinyin"
DEVICE_TMP = "/data/local/tmp/aj6-p9"
PRIVATE_DIR = "files/p9-probe"
RESULT = f"{PRIVATE_DIR}/result.txt"

PROBE_SCRIPT = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var out = new java.io.File(ctx.getFilesDir(), 'p9-probe/result.txt');
var text;
try {
    text = 'OK ' + pinyin.simple('拼音');
} catch (e) {
    text = 'ERR ' + String(e && e.message || e);
}
files.write(out.getAbsolutePath(), text);
"""

OPEN_SCRIPT = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var open = new android.content.Intent(ctx, ctx.getClassLoader().loadClass('org.autojs.autojs.core.plugin.center.PluginCenterActivity'));
open.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
ctx.startActivity(open);
"""

ENABLE_AND_DIE_SCRIPT = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var out = new java.io.File(ctx.getFilesDir(), 'p9-probe/result.txt');
var text;
try {
    var store = org.autojs.autojs.core.plugin.center.PluginEnableStore.INSTANCE;
    store.setEnabled(ctx, '%(package)s', true);
    text = 'SET ' + store.isEnabled(ctx, '%(package)s', false);
} catch (e) {
    text = 'ERR ' + String(e && e.message || e);
}
files.write(out.getAbsolutePath(), text);
if (%(delay)d > 0) java.lang.Thread.sleep(%(delay)d);
if (%(kill)s) android.os.Process.killProcess(android.os.Process.myPid());
"""


def adb(serial, *args, check=False, timeout=300, stdin=None):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, input=stdin, timeout=timeout)
    if check and result.returncode != 0:
        text = (result.stderr or result.stdout).decode("utf-8", "replace").strip().splitlines()[-1:]
        sys.exit(f"adb {args[0]} failed: {text}")
    return result


def shell(serial, command, timeout=300):
    return adb(serial, "shell", command, timeout=timeout).stdout.decode("utf-8", "replace").replace("\r", "")


def installed(serial, package):
    return f"package:{package}" in shell(serial, f"pm list packages {package}").split()


def read_private(serial, relative):
    """Content of the host's private file [relative], or None when it does not exist (exec-out mixes in cat's error)."""
    result = adb(serial, "exec-out", "run-as", HOST, "sh", "-c", f"test -f {relative} && echo P9-FILE && cat {relative}")
    if result.returncode != 0 or not result.stdout.startswith(b"P9-FILE"):
        return None
    return result.stdout[len(b"P9-FILE"):].lstrip(b"\r\n")


def read_store(serial):
    data = read_private(serial, STORE)
    if data is None:
        sys.exit(f"run-as could not read {STORE}: is the host a debuggable build?")
    return data


def push_private(serial, work, name, content):
    """Copies [content] into the host's private files/p9-probe/[name] (no storage permission needed)."""
    local = work / name
    local.write_bytes(content if isinstance(content, bytes) else content.encode("utf-8"))
    adb(serial, "shell", "mkdir", "-p", DEVICE_TMP, check=True)
    adb(serial, "push", str(local), f"{DEVICE_TMP}/{name}", check=True)
    adb(serial, "shell", f"run-as {HOST} mkdir -p {PRIVATE_DIR} && cat {DEVICE_TMP}/{name} | "
                         f"run-as {HOST} sh -c 'cat > {PRIVATE_DIR}/{name}'", check=True)
    adb(serial, "shell", "rm", "-f", f"{DEVICE_TMP}/{name}")


def write_store(serial, data, work):
    """Writes the enable store with the host stopped, through /data/local/tmp and a shell pipe into run-as."""
    if not data:
        sys.exit("refusing to write an empty enable store")
    adb(serial, "shell", "am", "force-stop", HOST)
    local = work / "enable-store-write.xml"
    local.write_bytes(data)
    adb(serial, "shell", "mkdir", "-p", DEVICE_TMP, check=True)
    adb(serial, "push", str(local), f"{DEVICE_TMP}/store.xml", check=True)
    adb(serial, "shell", f"test -s {DEVICE_TMP}/store.xml && cat {DEVICE_TMP}/store.xml | run-as {HOST} sh -c 'cat > {STORE}'",
        check=True)
    adb(serial, "shell", "rm", "-f", f"{DEVICE_TMP}/store.xml")
    if read_store(serial) != data:
        sys.exit("the enable store on the device differs from the bytes just written")


def record(data, package):
    """(enabled, suspended) of [package]: "true" / "false", or "-" for no record."""
    text = data.decode("utf-8", "replace")
    values = []
    for kind in ("enabled", "suspended"):
        match = re.search(rf'name="key_\$_{kind}_plugin_\$_{re.escape(package)}" value="(\w+)"', text)
        values.append(match.group(1) if match else "-")
    return tuple(values)


def short(state):
    return f"{state[0]}/{state[1]}"


def prepared(data, package, enabled):
    text = data.decode("utf-8")
    text = re.sub(rf'\s*<boolean name="key_\$_(enabled|suspended)_plugin_\$_{re.escape(package)}" value="\w+" />', "", text)
    value = "true" if enabled else "false"
    if "<map />" in text:
        text = text.replace("<map />", "<map>\n</map>")
    text = text.replace("</map>", f'    <boolean name="key_$_enabled_plugin_$_{package}" value="{value}" />\n</map>')
    return text.encode("utf-8")


def start_host(serial):
    """Starts the host's launcher activity (debug builds also have LeakCanary's, which would open the chooser)."""
    adb(serial, "shell", "am", "force-stop", HOST)
    out = shell(serial, f"cmd package query-activities --brief -a android.intent.action.MAIN "
                        f"-c android.intent.category.LAUNCHER {HOST}")
    activities = [l.strip() for l in out.splitlines() if l.strip().startswith(HOST + "/") and "leakcanary" not in l]
    if not activities:
        sys.exit("no launcher activity of the host")
    adb(serial, "shell", "am", "start", "-n", activities[0], check=True)
    deadline = time.time() + 15
    while time.time() < deadline and not shell(serial, f"pidof {HOST}").strip():
        time.sleep(0.3)
    time.sleep(4)


def run_private_script(serial, name):
    files_dir = shell(serial, f"run-as {HOST} pwd").strip()
    adb(serial, "shell", "am", "start", "-n", f"{HOST}/{RUN_ACTIVITY}", "-e", "path",
        f"{files_dir}/{PRIVATE_DIR}/{name}", check=True)


LAST_MESSAGE = ["-"]


def probe(serial, work, timeout=90.0):
    """Runs pinyin.simple() in a script; returns OK, NOT_ENABLED, SUSPENDED, NO_VARIANT, MISSING, or OTHER(<head of
    the message>). The head of this call's error message is kept in LAST_MESSAGE[0] ("-" without one)."""
    LAST_MESSAGE[0] = "-"
    adb(serial, "shell", f"run-as {HOST} rm -f {RESULT}")
    push_private(serial, work, "probe.js", PROBE_SCRIPT)
    run_private_script(serial, "probe.js")
    deadline = time.time() + timeout
    while time.time() < deadline:
        data = read_private(serial, RESULT)
        if data:
            text = data.decode("utf-8", "replace").strip()
            if text.startswith("OK "):
                return "OK"
            LAST_MESSAGE[0] = re.sub(r"\s+", " ", text[4:])[:200]
            if "not enabled in Plugin Center" in text or "未在插件中心启用" in text:
                return "NOT_ENABLED"
            if "cannot be connected right now" in text or "当前无法连接" in text:
                return "SUSPENDED"
            if "No available enabled" in text or "未找到可用且已启用的" in text:
                return "NO_VARIANT"
            if "Missing required plugin" in text or "所需的插件" in text:
                return "MISSING"
            return "OTHER(" + LAST_MESSAGE[0][:90] + ")"
        time.sleep(0.5)
    return "NO_RESULT"


def freeze_plugin(serial, package):
    """Keeps the plugin unreachable (at most 240 s) by freezing every process of it with SIGSTOP, like the background
    freezers of vivo / ColorOS; a killed plugin would restart on the next binding and answer. No pause between the
    checks: the system kills a frozen plugin after its service timeout (ANR) and restarts it, and the restarted one
    answers within about 50 ms. Needs a root adb shell (AVD). Returns the process to pass to thaw_plugin()."""
    stop_flag = f"{DEVICE_TMP}/p9-unreachable.stop"
    shell(serial, f"mkdir -p {DEVICE_TMP}; rm -f {stop_flag}")
    blocker = subprocess.Popen(["adb", "-s", serial, "shell",
                                f"end=$(( $(date +%s) + 240 )); while [ ! -f {stop_flag} ] && [ $(date +%s) -lt $end ]; do "
                                f"for p in $(pidof {package}); do kill -STOP $p; done; done; "
                                f"for p in $(pidof {package}); do kill -CONT $p; done; am force-stop {package}"],
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.5)
    return blocker


def thaw_plugin(serial, blocker):
    stop_flag = f"{DEVICE_TMP}/p9-unreachable.stop"
    shell(serial, f"touch {stop_flag}")
    blocker.wait(timeout=30)
    shell(serial, f"rm -f {stop_flag}")


def open_plugin_center(serial, work):
    push_private(serial, work, "open.js", OPEN_SCRIPT)
    run_private_script(serial, "open.js")


def discovery_failures(serial, package):
    out = adb(serial, "logcat", "-d", "-t", "30000").stdout.decode("utf-8", "replace")
    lines = [l for l in out.splitlines() if "Failed to discover plugin services for " + package in l
             or (package in l and ("onBindingDied" in l or "binderDied" in l or "Bind timeout" in l))]
    first = re.sub(r"\s+", " ", lines[0])[:170] if lines else "-"
    return len(lines), first


def selection_log(serial, package):
    """The first line the script call's selection logged about the plugin (AidlPluginHost "select: ..."), or "-"."""
    out = adb(serial, "logcat", "-d", "-t", "30000").stdout.decode("utf-8", "replace")
    lines = [l for l in out.splitlines() if "select: " in l and package in l]
    return re.sub(r"\s+", " ", lines[0])[:200] if lines else "-"


def case_w1(serial, args, package, original, work, index):
    write_store(serial, prepared(original, package, enabled=True), work)
    start_host(serial)
    warm = probe(serial, work)
    adb(serial, "logcat", "-c")
    loop = (f"end=$(( $(date +%s) + {args.kill_seconds} )); n=0; while [ $(date +%s) -lt $end ]; do "
            f"am force-stop {package}; n=$((n+1)); sleep 0.2; done; echo $n")
    killer = subprocess.Popen(["adb", "-s", serial, "shell", loop], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
    time.sleep(0.5)
    open_plugin_center(serial, work)
    if args.leave == "home":
        time.sleep(1.5)
        adb(serial, "shell", "input", "keyevent", "KEYCODE_HOME")
    kills = (killer.communicate(timeout=args.kill_seconds + 60)[0] or b"").decode().strip() or "?"
    # The discovery may still be waiting for a binding: give it the 60 s bind timeout plus a margin.
    deadline = time.time() + args.settle
    after_discovery = record(read_store(serial), package)
    while time.time() < deadline and after_discovery[1] != "true":
        time.sleep(1.0)
        after_discovery = record(read_store(serial), package)
    failures, first = discovery_failures(serial, package)
    # Keeps the plugin unreachable for the whole call (both bindings and the wake in between).
    blocker = freeze_plugin(serial, package) if args.unreachable else None
    started = time.time()
    call = probe(serial, work, timeout=240.0 if args.unreachable else 90.0)
    call_seconds = time.time() - started
    after_call = record(read_store(serial), package)
    selection = selection_log(serial, package)
    if blocker:
        # Reopening Plugin Center below must find the plugin reachable again.
        thaw_plugin(serial, blocker)
    # Reopening means a new Plugin Center page (and a new list load): leave the open one first.
    adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(1.0)
    open_plugin_center(serial, work)
    time.sleep(args.reopen_settle)
    after_reopen = record(read_store(serial), package)
    call_after_reopen = probe(serial, work)
    triggered = after_discovery == ("false", "true")
    reproduced = triggered and call == "NOT_ENABLED"
    if args.expect == "bug":
        verdict = "REPRODUCED" if reproduced else "NOT REPRODUCED"
    elif not triggered:
        verdict = "SKIP (not suspended)"
    elif args.unreachable:
        verdict = "PASS" if call == "SUSPENDED" and after_call == ("false", "true") else "FAIL"
    else:
        verdict = "PASS" if call == "OK" and after_call[0] == "true" and after_call[1] != "true" else "FAIL"
    mode = f"leave {args.leave}" + (", unreachable during the call" if args.unreachable else "")
    print(f"{verdict} w1 run {index} [{mode}]: warm call {warm}; force-stops {kills}; "
          f"store after discovery {short(after_discovery)}; script call {call} ({call_seconds:.1f} s), store {short(after_call)}; "
          f"after reopening Plugin Center {short(after_reopen)}, call {call_after_reopen}; discovery failures {failures}",
          flush=True)
    if first != "-":
        print(f"    log: {first}", flush=True)
    if selection != "-":
        print(f"    select: {selection}", flush=True)
    return verdict


def case_w6(serial, args, package, original, work, index):
    write_store(serial, prepared(original, package, enabled=True), work)
    start_host(serial)
    warm = probe(serial, work)
    # A frozen plugin that is still bound only blocks the call until the thaw: drop the binding, so the call has to bind
    # again (bind timeout, wake, second bind) and reaches the selection failure. Freeze first, then force-stop: the host
    # rebinds a dead plugin right away, and a plugin restarted before the freeze would be bound again in time.
    # A restarted plugin can still answer the bind within about 50 ms, before the freezer stops it, and the call then
    # blocks on the frozen process (2026-11-06: 3 of 6 runs). So the restarted process also waits for a debugger
    # (`am set-debug-app -w`, debuggable AVD image): it never creates the service and cannot answer the bind.
    adb(serial, "logcat", "-c")
    shell(serial, f"am set-debug-app -w --persistent {package}")
    try:
        blocker = freeze_plugin(serial, package)
        adb(serial, "shell", "am", "force-stop", package)
        time.sleep(1.5)
        started = time.time()
        call = probe(serial, work, timeout=240.0)
        call_seconds = time.time() - started
        message = LAST_MESSAGE[0]
        after_call = record(read_store(serial), package)
        selection = selection_log(serial, package)
    finally:
        # Cleared before the thaw, whose force-stop lets the next binding start the plugin normally.
        shell(serial, "am clear-debug-app")
    thaw_plugin(serial, blocker)
    call_after_thaw = probe(serial, work)
    # The message must name the plugin service it could not reach (the connection error follows it).
    names_service = package + "/" in message
    # Q52 B: "(*): <package>/..." without the period before the colon, and the label "Pinyin plugin" is not repeated
    # as "Pinyin plugin plugin variants" (English) or "Pinyin plugin 插件变体" (Chinese).
    reads_cleanly = "(*): " + package + "/" in message and "plugin plugin" not in message and "plugin 插件" not in message
    if warm != "OK":
        verdict = "SKIP (warm call failed)"
    elif args.expect == "bug":
        verdict = "REPRODUCED" if call == "MISSING" else "NOT REPRODUCED"
    else:
        verdict = "PASS" if call == "NO_VARIANT" and names_service and reads_cleanly and call_after_thaw == "OK" else "FAIL"
    print(f"{verdict} w6 run {index}: warm call {warm}; frozen call {call} ({call_seconds:.1f} s), names the service "
          f"{'yes' if names_service else 'no'}, reads cleanly {'yes' if reads_cleanly else 'no'}, "
          f"store {short(after_call)}; after the thaw {call_after_thaw}", flush=True)
    print(f"    message: {message}", flush=True)
    if selection != "-":
        print(f"    select: {selection}", flush=True)
    return verdict


def case_w2(serial, args, package, original, work, index):
    if not args.plugin_apk:
        sys.exit("--case w2 needs --plugin-apk")
    write_store(serial, prepared(original, package, enabled=True), work)
    start_host(serial)
    open_plugin_center(serial, work)
    time.sleep(args.settle_w2)
    adb(serial, "logcat", "-c")
    t0 = time.time()
    installer = subprocess.Popen(["adb", "-s", serial, "install", "-r", "-t", str(args.plugin_apk)],
                                 stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    trace = [(0.0, record(read_store(serial), package))]
    while time.time() - t0 < args.watch:
        state = record(read_store(serial), package)
        if state != trace[-1][1]:
            trace.append((time.time() - t0, state))
    installer.wait(timeout=120)
    lasting_off = any(s[0] == "false" and s[1] != "true" for _, s in trace)
    final = trace[-1][1]
    if args.expect == "bug":
        verdict = "REPRODUCED" if lasting_off else "NOT REPRODUCED"
    else:
        verdict = "PASS" if not lasting_off and final[0] == "true" and final[1] != "true" else "FAIL"
    failures, first = discovery_failures(serial, package)
    detail = " -> ".join(f"{t:.2f}s {short(s)}" for t, s in trace)
    print(f"{verdict} w2 run {index}: install exit {installer.returncode}; {detail}; discovery failures {failures}", flush=True)
    if first != "-":
        print(f"    log: {first}", flush=True)
    return verdict


def case_w5(serial, args, package, original, work, index):
    write_store(serial, prepared(original, package, enabled=False), work)
    start_host(serial)
    adb(serial, "shell", f"run-as {HOST} rm -f {RESULT}")
    kill = "false" if args.no_kill else "true"
    push_private(serial, work, "enable_and_die.js",
                 ENABLE_AND_DIE_SCRIPT % {"package": package, "delay": args.delay_ms, "kill": kill})
    pid_before = shell(serial, f"pidof {HOST}").strip()
    if not pid_before:
        sys.exit("the host is not running before the w5 script")
    run_private_script(serial, "enable_and_die.js")
    deadline = time.time() + 20
    if args.no_kill:
        while time.time() < deadline and not read_private(serial, RESULT):
            time.sleep(0.2)
        time.sleep(max(1.0, args.delay_ms / 1000.0 + 1.0))
    else:
        while time.time() < deadline and not read_private(serial, RESULT):
            time.sleep(0.2)
        while time.time() < deadline and shell(serial, f"pidof {HOST}").strip() == pid_before:
            time.sleep(0.2)
    died = shell(serial, f"pidof {HOST}").strip() != pid_before
    script = (read_private(serial, RESULT) or b"NO_RESULT").decode("utf-8", "replace").strip()[:60]
    time.sleep(1.0)
    adb(serial, "shell", "am", "force-stop", HOST)
    after = record(read_store(serial), package)
    lost = after[0] != "true"
    if not script.startswith("SET true") or (not args.no_kill and not died):
        verdict = "SKIP"
    elif args.expect == "bug":
        verdict = "REPRODUCED" if lost else "NOT REPRODUCED"
    else:
        verdict = "FAIL" if lost else "PASS"
    mode = "no kill, control" if args.no_kill else f"delay {args.delay_ms} ms"
    print(f"{verdict} w5 run {index} [{mode}]: script {script}; host process ended {died}; stored after {short(after)}",
          flush=True)
    return verdict


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--case", choices=("w1", "w2", "w5", "w6"), required=True)
    parser.add_argument("--package", default=PINYIN)
    parser.add_argument("--plugin-apk", type=pathlib.Path)
    parser.add_argument("--work", required=True, type=pathlib.Path)
    parser.add_argument("--runs", type=int, default=3)
    parser.add_argument("--leave", choices=("stay", "home"), default="stay")
    parser.add_argument("--kill-seconds", type=int, default=10)
    parser.add_argument("--settle", type=float, default=75.0, help="w1: seconds to wait for the discovery to suspend")
    parser.add_argument("--reopen-settle", type=float, default=12.0)
    parser.add_argument("--settle-w2", type=float, default=10.0)
    parser.add_argument("--watch", type=float, default=15.0)
    parser.add_argument("--delay-ms", type=int, default=0)
    parser.add_argument("--no-kill", action="store_true", help="w5 control: switch on without killing the host")
    parser.add_argument("--unreachable", action="store_true", help="w1: keep the plugin frozen during the script call (root)")
    parser.add_argument("--expect", choices=("bug", "fixed"), default="bug")
    args = parser.parse_args()
    serial = args.serial
    args.work.mkdir(parents=True, exist_ok=True)
    if not installed(serial, args.package):
        sys.exit(f"{args.package} is not installed")
    version = re.search(r"versionCode=(\d+)", shell(serial, f"dumpsys package {HOST}"))
    print(f"host versionCode {version.group(1) if version else '?'}", flush=True)

    adb(serial, "shell", "am", "force-stop", HOST)
    original = read_store(serial)
    (args.work / "enable-store-backup.xml").write_bytes(original)
    original_md5 = hashlib.md5(original).hexdigest()
    print(f"enable store backup: {len(original)} bytes, md5 {original_md5[:8]}, record before {short(record(original, args.package))}",
          flush=True)
    case = {"w1": case_w1, "w2": case_w2, "w5": case_w5, "w6": case_w6}[args.case]
    verdicts = []
    try:
        for index in range(1, args.runs + 1):
            verdicts.append(case(serial, args, args.package, original, work=args.work, index=index))
    finally:
        adb(serial, "shell", "am", "force-stop", HOST)
        write_store(serial, original, args.work)
        restored = hashlib.md5(read_store(serial)).hexdigest()
        adb(serial, "shell", f"run-as {HOST} rm -rf {PRIVATE_DIR}")
        adb(serial, "shell", "rm", "-rf", DEVICE_TMP)
        print(f"enable store restored: md5 {restored[:8]} ({'same' if restored == original_md5 else 'DIFFERENT'})", flush=True)
    counts = {v: verdicts.count(v) for v in dict.fromkeys(verdicts)}
    print("summary: " + ", ".join(f"{k} {n}" for k, n in counts.items()), flush=True)
    if args.expect == "fixed":
        return 1 if "FAIL" in verdicts or not any(v == "PASS" for v in verdicts) else 0
    return 0 if verdicts else 1


if __name__ == "__main__":
    sys.exit(main())
