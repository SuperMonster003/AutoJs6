"""P23 (feedback-680 F36, Q106 / Q107 / Q108): recovery of the 3-Adapt A11y compatibility service after the plugin is
stopped or killed, before and after the fixes.

Usage: py -3.12 -I tools/feedback-680/p23_adapt_a11y_recovery.py -s SERIAL --scenario SCENARIO
       [--stop force-stop|kill] [--gap-ms N] [--plugin-wss on|off|keep] [--host-wss on|off|keep] [--repeat N]
       [--timeout S] [--screencap DIR] [--json OUT]

Scenarios (each run starts with both services enabled and bound, written with adb shell settings put):

  writeback      Q107 check: the plugin is force-stopped (the system drops it from enabled_accessibility_services),
                 then the list is written back with the plugin included the way a privileged host would write it,
                 without opening the plugin; reports whether and when the system binds it while the package is stopped
  rewrite        Q106 check: the plugin process is killed (kill -9 through run-as, the system marks it crashed),
                 then the plugin is taken out of the list and put back with --gap-ms between the two writes (0 = two
                 writes in one shell command); reports whether and when it is bound again
  open-plugin    P23.1 / P23.2: the plugin is stopped (--stop), then its main activity is opened (a cold start);
                 reports whether and when the service is bound again; --screencap saves a screenshot of the main
                 screen at the end (to look at the manual-action hint), --repeat runs several rounds
  host-recover   P23.3: the plugin is stopped (--stop) and nothing else is done; AutoJs6 keeps running with its own
                 service bound; reports whether and how many seconds after the stop the service is bound again
                 without opening the plugin (the state right after the stop is sampled at once)

--plugin-wss / --host-wss grant or revoke WRITE_SECURE_SETTINGS for the run (keep = leave as is). Root is not
available on the test devices; Shizuku is started and authorized outside this script and left as it is. Every change
is undone at the end, also after an error: the setting and accessibility_enabled get their old values, both
permissions their old state, the plugin is force-stopped again when it was stopped before. uiautomator dump is not
used (its UiAutomation connection unbinds the other accessibility services). The output keeps one line per round with
the facts only; logcat lines of interest after the stop (OplusAppStartupManager prevent start, the plugin's and the
host's sync tags) are counted and the first few are printed shortened.
"""
import argparse
import json
import pathlib
import subprocess
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import p18_adapt_a11y_check as p18  # noqa: E402

PLUGIN = p18.PLUGIN
PLUGIN_SERVICE = p18.PLUGIN_SERVICE
PLUGIN_MAIN = p18.PLUGIN_MAIN
HOST = p18.HOST
HOST_SERVICE = p18.HOST_SERVICE
HOST_MAIN = p18.HOST_MAIN
WSS = p18.WSS
LOG_TAGS = ("OplusAppStartupManager", "A11yCompanionSync", "CompatServiceSync", "CompatServiceController",
            "ShizukuShell", "AccessibilityManagerService")
LOG_WORDS = ("prevent start", "A11yCompanionSync", "CompatServiceSync", "CompatServiceController", "ShizukuShell",
             PLUGIN)

adb = p18.adb
sh = p18.sh


def granted(serial, package):
    return (WSS + ": granted=true") in adb(serial, "shell", "dumpsys", "package", package).stdout


def set_grant(serial, package, want):
    if want is None or granted(serial, package) == want:
        return
    adb(serial, "shell", "pm", "grant" if want else "revoke", package, WSS)


def items_of(raw):
    return [item.strip() for item in raw.replace(chr(10), "").split(":") if item.strip() and item.strip() != "null"]


def put_list(serial, items):
    adb(serial, "shell", "settings", "put", "secure", "enabled_accessibility_services", ":".join(items))


def plugin_state(serial):
    p = p18.probe(serial)
    return {
        "listed": PLUGIN_SERVICE in items_of(p["enabled"]),
        "bound": p18.PLUGIN_LABEL in p["bound"],
        "host_bound": p18.HOST_LABEL in p["bound"],
        "crashed": p18.in_component_set(p["crashed"], PLUGIN, p18.PLUGIN_CLASS),
        "binding": p18.in_component_set(p["binding"], PLUGIN, p18.PLUGIN_CLASS),
        "pid": p["pid"],
        "stopped": p["stopped"],
        "enabled": p["enabled"],
    }


def wait_until(serial, predicate, timeout, step=1.0, start=None):
    """Polls plugin_state until predicate(state) holds; returns (seconds since start or None, last state)."""
    start = start or time.time()
    state = plugin_state(serial)
    while not predicate(state):
        if time.time() - start >= timeout:
            return None, state
        time.sleep(step)
        state = plugin_state(serial)
    return round(time.time() - start, 1), state


def device_time(serial):
    return sh(serial, "date '+%m-%d %H:%M:%S.000'")


def log_since(serial, since):
    out = adb(serial, "shell", "logcat", "-d", "-v", "time", "-T", "'" + since + "'", timeout=90).stdout.splitlines()
    return [line for line in out if any(word in line for word in LOG_WORDS)]


def summarize_log(lines, limit):
    prevent = [line for line in lines if "prevent start" in line and PLUGIN in line]
    host = [line for line in lines if "A11yCompanionSync" in line]
    plugin = [line for line in lines if "CompatServiceSync" in line or "CompatServiceController" in line
              or "ShizukuShell" in line]
    shown = [line[:220] for line in (prevent[:2] + host[:limit] + plugin[:limit])]
    return {"prevent_start": len(prevent), "host_lines": len(host), "plugin_lines": len(plugin), "shown": shown}


HOST_WRITER_JS = """
var out = '@OUT@';
try {
    var resolver = context.getContentResolver();
    var Secure = android.provider.Settings.Secure;
    var t0 = java.lang.System.nanoTime();
    Secure.putString(resolver, 'enabled_accessibility_services', '@FIRST@');
    if (@GAP@ > 0) java.lang.Thread.sleep(@GAP@);
    Secure.putString(resolver, 'enabled_accessibility_services', '@SECOND@');
    files.write(out, 'ok ' + ((java.lang.System.nanoTime() - t0) / 1e6).toFixed(2));
} catch (e) {
    files.write(out, 'error ' + e);
}
"""


def host_rewrite(serial, first, second, gap_ms, work):
    """Writes the two values from inside the AutoJs6 process (needs WRITE_SECURE_SETTINGS for AutoJs6), the way an
    in-process strategy does it: two Settings.Secure.putString calls with gap_ms between them."""
    device_dir = "/sdcard/Download/aj6-p23"
    out, remote = device_dir + "/writer.txt", device_dir + "/writer.js"
    local = work / "p23_writer.js"
    local.write_text(HOST_WRITER_JS.replace("@OUT@", out).replace("@FIRST@", first).replace("@SECOND@", second)
                     .replace("@GAP@", str(gap_ms)), encoding="utf-8")
    sh(serial, "mkdir -p " + device_dir + "; rm -f " + out)
    adb(serial, "push", str(local), remote)
    local.unlink()
    adb(serial, "shell", "am", "start", "-n", HOST_MAIN)
    time.sleep(1.5)
    adb(serial, "shell", "am", "start", "-n", p18.RUN_ACTIVITY, "-e", "path", remote)
    result = ""
    deadline = time.time() + 20
    while time.time() < deadline and not result:
        time.sleep(0.5)
        result = sh(serial, "cat " + out + " 2>/dev/null")
    sh(serial, "rm -rf " + device_dir)
    adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
    return result or "no result"


def setup_both(serial, others):
    # Without the plugin first: a plugin left crashed by an earlier round stays crashed when the value does not change.
    put_list(serial, others + [HOST_SERVICE])
    time.sleep(1.5)
    put_list(serial, others + [HOST_SERVICE, PLUGIN_SERVICE])
    seconds, state = wait_until(serial, lambda s: s["bound"] and s["host_bound"], 30)
    time.sleep(3)  # the plugin's service-connected sync and the host's companion pass settle
    return seconds is not None, state


def stop_plugin(serial, method):
    if method == "force-stop":
        adb(serial, "shell", "am", "force-stop", PLUGIN)
        return "am force-stop"
    pid = p18.probe(serial)["pid"]
    killed = adb(serial, "shell", "run-as", PLUGIN, "kill", "-9", pid)
    if pid != "-" and killed.returncode == 0:
        return "run-as kill -9"
    # Newer SELinux policies (an API 33 emulator) do not let run-as signal the app process; adbd running as root
    # (adb root on an emulator) can.
    if pid != "-" and sh(serial, "id -u").strip() == "0":
        killed = adb(serial, "shell", "kill", "-9", pid)
        if killed.returncode == 0:
            return "kill -9 (adb root)"
    return "kill failed: " + (killed.stderr.strip() or killed.stdout.strip() or "no pid")


def one_round(args, serial, others, index, work):
    record = {"round": index}
    ok, state = setup_both(serial, others)
    record["setup_bound"] = ok
    if not ok:
        record["setup_state"] = state
        return record
    since = device_time(serial)  # only what follows the stop; the setup writes wake the running plugin too
    if args.scenario == "writeback":
        record["stop"] = stop_plugin(serial, "force-stop")
        time.sleep(3)
        after = plugin_state(serial)
        record.update({"after_stop_listed": after["listed"], "after_stop_stopped": after["stopped"]})
        current = items_of(after["enabled"])
        put_list(serial, [item for item in current if item != PLUGIN_SERVICE] + [PLUGIN_SERVICE])
        seconds, final = wait_until(serial, lambda s: s["bound"], args.timeout)
    elif args.scenario == "rewrite":
        record["stop"] = stop_plugin(serial, "kill")
        crashed_after, after = wait_until(serial, lambda s: s["crashed"] or not s["listed"], 10)
        record.update({"after_stop_listed": after["listed"], "after_stop_crashed": after["crashed"],
                       "after_stop_bound": after["bound"]})
        if after["bound"] or not after["listed"]:
            record["note"] = "not in the crashed state, rewrite skipped"
            seconds, final = None, after
        else:
            current = items_of(after["enabled"])
            without = [item for item in current if item != PLUGIN_SERVICE]
            first = "settings put secure enabled_accessibility_services '" + ":".join(without) + "'"
            second = "settings put secure enabled_accessibility_services '" + ":".join(without + [PLUGIN_SERVICE]) + "'"
            if args.writer == "shell":
                gap = ("sleep " + str(args.gap_ms / 1000.0) + "; ") if args.gap_ms > 0 else ""
                sh(serial, first + "; " + gap + second)
            else:
                record["writer"] = host_rewrite(serial, ":".join(without), ":".join(without + [PLUGIN_SERVICE]),
                                                args.gap_ms, work)
            seconds, final = wait_until(serial, lambda s: s["bound"], args.timeout)
    else:
        stopped_at = time.time()
        record["stop"] = stop_plugin(serial, args.stop)
        if args.scenario == "open-plugin":
            time.sleep(5)
        after = plugin_state(serial)
        record.update({"after_stop_listed": after["listed"], "after_stop_crashed": after["crashed"],
                       "after_stop_bound": after["bound"], "after_stop_stopped": after["stopped"]})
        if args.scenario == "open-plugin":
            adb(serial, "shell", "am", "start", "-n", PLUGIN_MAIN)
        # host-recover counts from the stop: AutoJs6 acts at once, there is nothing to wait for before.
        seconds, final = wait_until(serial, lambda s: s["bound"], args.timeout,
                                    start=stopped_at if args.scenario == "host-recover" else None)
        if args.screencap and args.scenario == "open-plugin":
            time.sleep(1)
            target = pathlib.Path(args.screencap) / ("p23_" + args.scenario + "_" + str(index) + ".png")
            with open(target, "wb") as handle:
                subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], stdout=handle, timeout=60)
            record["screencap"] = str(target)
    record.update({"recovered_s": seconds, "final_listed": final["listed"], "final_bound": final["bound"],
                   "final_crashed": final["crashed"], "final_stopped": final["stopped"]})
    record["log"] = summarize_log(log_since(serial, since), args.log_lines)
    return record


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--scenario", choices=["writeback", "rewrite", "open-plugin", "host-recover"], required=True)
    parser.add_argument("--stop", choices=["force-stop", "kill"], default="force-stop")
    parser.add_argument("--gap-ms", type=int, default=0)
    parser.add_argument("--writer", choices=["shell", "host"], default="shell",
                        help="rewrite: two settings put in one adb shell command, or two putString calls in AutoJs6")
    parser.add_argument("--plugin-wss", choices=["on", "off", "keep"], default="keep")
    parser.add_argument("--host-wss", choices=["on", "off", "keep"], default="keep")
    parser.add_argument("--repeat", type=int, default=1)
    parser.add_argument("--timeout", type=float, default=30)
    parser.add_argument("--log-lines", type=int, default=3)
    parser.add_argument("--screencap")
    parser.add_argument("--json", type=pathlib.Path)
    parser.add_argument("--work", type=pathlib.Path, default=pathlib.Path.cwd())
    args = parser.parse_args()
    serial = args.serial
    wanted = {"on": True, "off": False, "keep": None}

    def state():
        p = p18.probe(serial)
        return {"enabled": p["enabled"], "accessibility_enabled": p["accessibility_enabled"],
                "plugin_wss": granted(serial, PLUGIN), "host_wss": granted(serial, HOST), "stopped": p["stopped"]}

    original = state()
    report = {"serial": serial, "args": {k: v for k, v in vars(args).items() if k not in ("json", "work")},
              "original": original, "rounds": []}
    print("original: " + json.dumps(original), flush=True)
    exit_code = 0
    try:
        set_grant(serial, PLUGIN, wanted[args.plugin_wss])
        set_grant(serial, HOST, wanted[args.host_wss])
        report["grants"] = {"plugin_wss": granted(serial, PLUGIN), "host_wss": granted(serial, HOST)}
        print("grants: " + json.dumps(report["grants"]), flush=True)
        others = [item for item in items_of(original["enabled"]) if item not in (HOST_SERVICE, PLUGIN_SERVICE)]
        if args.scenario == "host-recover":
            adb(serial, "shell", "am", "start", "-n", HOST_MAIN)
            time.sleep(2)
            adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
        for index in range(1, args.repeat + 1):
            record = one_round(args, serial, others, index, args.work)
            report["rounds"].append(record)
            log = record.get("log", {})
            keys = ["setup_bound", "stop", "after_stop_listed", "after_stop_crashed", "after_stop_stopped",
                    "recovered_s", "final_listed", "final_bound", "final_crashed", "final_stopped"]
            print("round " + str(index) + ": " + " ".join(k + "=" + str(record[k]) for k in keys if k in record)
                  + " log(prevent=" + str(log.get("prevent_start")) + " host=" + str(log.get("host_lines"))
                  + " plugin=" + str(log.get("plugin_lines")) + ")", flush=True)
            for line in log.get("shown", []):
                print("  | " + line, flush=True)
            if record.get("note"):
                print("  note: " + record["note"], flush=True)
    except p18.AdbUnavailable as e:
        report["aborted"] = str(e)
        print("ABORTED: " + str(e), flush=True)
        exit_code = 1
    finally:
        try:
            if original["enabled"] in ("", "null"):
                adb(serial, "shell", "settings", "delete", "secure", "enabled_accessibility_services")
            else:
                adb(serial, "shell", "settings", "put", "secure", "enabled_accessibility_services", original["enabled"])
            time.sleep(2)
            if original["accessibility_enabled"] not in ("", "null"):
                adb(serial, "shell", "settings", "put", "secure", "accessibility_enabled",
                    original["accessibility_enabled"])
            set_grant(serial, PLUGIN, original["plugin_wss"])
            set_grant(serial, HOST, original["host_wss"])
            if original["stopped"]:
                adb(serial, "shell", "am", "force-stop", PLUGIN)
            adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c",
                "android.intent.category.HOME")
            restored = state()
            report["restored"] = restored
            same = all(restored[k] == original[k] for k in original)
            print("restore: " + ("PASS" if same else "FAIL") + " " + json.dumps(restored), flush=True)
            if not same:
                exit_code = 1
        except p18.AdbUnavailable as e:
            report["restored"] = None
            print("restore: NOT DONE (" + str(e) + "); restore by hand: " + json.dumps(original), flush=True)
            exit_code = 1
        if args.json:
            args.json.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    return exit_code


if __name__ == "__main__":
    sys.exit(main())
