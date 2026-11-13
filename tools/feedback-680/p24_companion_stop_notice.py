"""P24 (feedback-680 F36, Q128): the notice AutoJs6 shows when a follow-host companion (3-Adapt A11y) stays stopped
after AutoJs6 could only broadcast to it, and the regressions around it.

Usage: py -3.12 -I tools/feedback-680/p24_companion_stop_notice.py -s SERIAL --scenario SCENARIO
       [--stop force-stop|kill] [--repeat N] [--plugin-wss on|off|keep] [--host-wss on|off|keep]
       [--host-notify on|off|keep] [--expect notice|none|logged|restored] [--open | --await-tap S | --send-intent]
       [--fresh-host]
       [--window S]
       [--timeout S] [--json OUT]

Scenarios (each round starts with both services enabled and bound, AutoJs6 keeps running with its own service):

  notice      the plugin is stopped (--stop) and nothing else is done; samples every second for --window seconds
              whether the plugin service runs again and whether the notice (tag = plugin package, id 0x6805002) is
              posted, reports seconds from the stop to the notice; expect a notice after about 10 s when AutoJs6
              cannot write the setting and the broadcast does not bring the plugin back (ColorOS), no notice when it
              comes back in time. --open then starts the plugin's launcher activity (what tapping the notice starts)
              and reports when the service runs again and when the notice is gone; --await-tap S instead waits up
              to S seconds for the maintainer to tap the notice on the device and reports the plugin activity that
              came to the foreground, when the service runs again and when the notice is gone; --send-intent does
              what the tap does without the maintainer: a script run by AutoJs6 (RunIntentActivity) takes this notice
              from NotificationManager.getActiveNotifications and sends its own contentIntent (the PendingIntent
              AutoJs6 posted), then the same is reported as for --await-tap (the script and its result file under
              /sdcard/Download/aj6-p24 are removed afterwards)
  user-off    the plugin service is taken out of the list while its package runs (what switching it off in the
              system settings does, Q127); expect no notice and no write-back

--expect restored is the regression where AutoJs6 can write the setting itself (--host-wss on): the service must run
again and no notice may be shown. AutoJs6 restores a companion at most 5 times in 10 minutes per process (Q107; refused
restores are logged as "left alone" and counted as limited=N); --fresh-host force-stops AutoJs6 before every round so
that each round starts with an empty budget (its setup enables the services again).

A round where the system binds a killed plugin again on its own (it is not kept as crashed) is reported as
"system reconnected" and expects no notice. The notice is read with dumpsys notification (current list only); its
title, channel and the activity its tap starts (the requestIntent of its PendingIntentRecord in dumpsys activity intents,
owned by AutoJs6, compared with the plugin's launcher activity) are printed shortened. --host-notify grants or revokes POST_NOTIFICATIONS of AutoJs6 for the run (off: the notice must be
logged only, "posted=false"). Every change is undone at the end, also after an error (the setting,
accessibility_enabled, the three permissions, a stopped plugin is force-stopped again). The device dialog for tapping
the notice is left to the maintainer; nothing is tapped and uiautomator dump is not used.
"""
import argparse
import json
import pathlib
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import p18_adapt_a11y_check as p18  # noqa: E402
import p23_adapt_a11y_recovery as p23  # noqa: E402

PLUGIN = p18.PLUGIN
PLUGIN_SERVICE = p18.PLUGIN_SERVICE
HOST = p18.HOST
HOST_SERVICE = p18.HOST_SERVICE
HOST_MAIN = p18.HOST_MAIN
WSS = p18.WSS
POST = "android.permission.POST_NOTIFICATIONS"
NOTICE_ID = 0x6805002
NOTICE_KEY = "|" + HOST + "|" + str(NOTICE_ID) + "|" + PLUGIN + "|"

adb = p18.adb
sh = p18.sh


def runs(state):
    return state["listed"] and state["bound"]


def notice_state(serial):
    """Whether the notice is in the current notification list, with its title, channel and tap record (shortened)."""
    out = adb(serial, "shell", "dumpsys", "notification", "--noredact", timeout=60).stdout
    # Only the current list: what follows it (rate limits, the archive of removed notifications) is cut off.
    for marker in ("\n  mMaxPackageEnqueueRate", "\n  mArchive", "\n  Archive"):
        cut = out.find(marker)
        if cut > 0:
            out = out[:cut]
    index = out.find(NOTICE_KEY)
    if index < 0:
        return {"shown": False}
    block = out[index:]
    following = block.find("NotificationRecord(", 1)
    block = block[:following] if following > 0 else block
    title = re.search(r"android\.title=String \((.*?)\)\s*$", block, re.M)
    channel = re.search(r"Notification\(channel=([A-Za-z0-9_.-]+)", block)
    record = re.search(r"contentIntent=PendingIntent\{\w+: PendingIntentRecord\{(\w+) ", block)
    return {"shown": True, "title": title.group(1)[:80] if title else None,
            "channel": channel.group(1) if channel else None, "record": record.group(1) if record else None}


def launcher_of(serial, package):
    """The launcher activity of a package (what getLaunchIntentForPackage resolves to)."""
    out = adb(serial, "shell", "cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN",
              "-c", "android.intent.category.LAUNCHER", package).stdout.strip().splitlines()
    return out[-1].strip() if out and "/" in out[-1] else None


def tap_target(serial, record):
    """The activity the notice's tap starts: the requestIntent of its PendingIntentRecord, owned by AutoJs6."""
    if not record:
        return None
    out = adb(serial, "shell", "dumpsys", "activity", "intents", timeout=60).stdout
    index = out.find("PendingIntentRecord{" + record + " ")
    if index < 0:
        return None
    chunk = out[index:index + 1500]
    head = chunk.splitlines()[0]
    if HOST not in head or "startActivity" not in head:
        return "not an activity of AutoJs6: " + head[:80]
    match = re.search(r"cmp=([\w.]+/[\w.$]+)", chunk)
    return match.group(1) if match else None


def resumed_activity(serial):
    """The resumed (foreground) activity as package/class, or None."""
    out = adb(serial, "shell", "dumpsys", "activity", "activities", timeout=60).stdout
    match = re.search(r"(?:topResumedActivity|mResumedActivity|ResumedActivity)[:=].*?\{\w+ \w+ ([\w.]+/[\w.$]+)", out)
    if not match:
        return None
    component = match.group(1)
    package, cls = component.split("/", 1)
    return package + "/" + (package + cls if cls.startswith(".") else cls)


RUN_ACTIVITY = HOST + "/org.autojs.autojs.external.open.RunIntentActivity"
SEND_DIR = "/sdcard/Download/aj6-p24"
SEND_JS = """
var out = '__DIR__/send.out';
var result;
try {
    var list = context.getSystemService(android.app.NotificationManager).getActiveNotifications();
    var found = null;
    for (var i = 0; i < list.length; i++) {
        if (list[i].getId() == __ID__ && String(list[i].getTag()) == '__TAG__') found = list[i];
    }
    var intent = found ? found.getNotification().contentIntent : null;
    if (!found) {
        result = 'missing (' + list.length + ' active)';
    } else if (!intent) {
        result = 'no contentIntent';
    } else {
        var options = android.app.ActivityOptions.makeBasic();
        // The tap is sent by the system; a PendingIntent sent by an app only carries its own background activity
        // start privileges when it opts in (targetSdk 34 and later).
        try { options.setPendingIntentBackgroundActivityStartMode(1); } catch (e) { /* before API 33 */ }
        intent.send(context, 0, null, null, null, null, options.toBundle());
        result = 'sent (creator ' + intent.getCreatorPackage() + ')';
    }
} catch (e) {
    result = 'error ' + e;
}
files.write(out, result + String.fromCharCode(10));
"""


def send_notice_intent(serial, wait=20):
    """Has AutoJs6 send the contentIntent of the notice it posted for the plugin; returns the script's result line."""
    script = SEND_JS.replace("__DIR__", SEND_DIR).replace("__ID__", str(NOTICE_ID)).replace("__TAG__", PLUGIN)
    local = pathlib.Path(__file__).with_name("p24_send.tmp.js")
    local.write_text(script, encoding="utf-8")
    try:
        adb(serial, "shell", "rm", "-rf", SEND_DIR)
        adb(serial, "shell", "mkdir", "-p", SEND_DIR)
        adb(serial, "push", str(local), SEND_DIR + "/p24_send.js")
    finally:
        local.unlink(missing_ok=True)
    try:
        # RunIntentActivity runs reliably only with AutoJs6 in the foreground (API 35 freezes cached apps).
        adb(serial, "shell", "am", "start", "-n", HOST_MAIN)
        time.sleep(2)
        adb(serial, "shell", "am", "start", "-n", RUN_ACTIVITY, "-e", "path", SEND_DIR + "/p24_send.js")
        deadline = time.time() + wait
        while time.time() < deadline:
            out = adb(serial, "shell", "cat", SEND_DIR + "/send.out").stdout.strip()
            if out and "No such file" not in out:
                return out
            time.sleep(0.5)
        return "no result in " + str(wait) + " s"
    finally:
        adb(serial, "shell", "rm", "-rf", SEND_DIR)


def granted(serial, package, permission):
    return (permission + ": granted=true") in adb(serial, "shell", "dumpsys", "package", package).stdout


def set_grant(serial, package, permission, want):
    if want is None or granted(serial, package, permission) == want:
        return
    adb(serial, "shell", "pm", "grant" if want else "revoke", package, permission)


def host_log(serial, since):
    lines = [line for line in p23.log_since(serial, since) if "A11yCompanionSync" in line or "prevent start" in line]
    pick = lambda word: [line for line in lines if word in line]  # noqa: E731
    shown = pick("notice=SHOW")
    return {"prevent_start": len([line for line in lines if "prevent start" in line and PLUGIN in line]),
            "checks": len(pick("notice check in")), "show": len(shown), "clear": len(pick("notice=CLEAR")),
            "limited": len(pick("left alone")),
            "posted": [("posted=true" in line) for line in shown],
            "shown_lines": [line[:200] for line in (pick("decision=")[:2] + shown[:1] + pick("notice=CLEAR")[:1])]}


def sample(serial, start, window, stop_when=None):
    """Samples the plugin and the notice every second; returns the first times of interest and the last sample."""
    first_run = first_notice = None
    plugin, notice = p23.plugin_state(serial), notice_state(serial)
    while True:
        elapsed = round(time.time() - start, 1)
        if first_run is None and runs(plugin):
            first_run = elapsed
        if first_notice is None and notice["shown"]:
            first_notice = elapsed
        if (stop_when and stop_when(plugin, notice)) or elapsed >= window:
            return first_run, first_notice, plugin, notice
        time.sleep(1.0)
        plugin, notice = p23.plugin_state(serial), notice_state(serial)


def one_round(args, serial, others, index):
    record = {"round": index}
    if args.fresh_host:
        adb(serial, "shell", "am", "force-stop", HOST)
        adb(serial, "shell", "am", "start", "-n", HOST_MAIN)
        time.sleep(2)
        adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
    ok, state = p23.setup_both(serial, others)
    record["setup_bound"] = ok
    if not ok:
        record["verdict"] = "FAIL setup"
        return record
    if notice_state(serial)["shown"]:
        record["verdict"] = "FAIL notice already shown before the stop"
        return record
    since = p23.device_time(serial)
    start = time.time()
    if args.scenario == "user-off":
        p23.put_list(serial, [item for item in p23.items_of(state["enabled"]) if item != PLUGIN_SERVICE])
        record["stop"] = "removed from the list (package running)"
    else:
        record["stop"] = p23.stop_plugin(serial, args.stop)
    after = p23.plugin_state(serial)
    record.update({"after_listed": after["listed"], "after_crashed": after["crashed"], "after_stopped": after["stopped"]})
    first_run, first_notice, plugin, notice = sample(serial, start, args.window)
    record.update({"runs_again_s": first_run, "notice_s": first_notice, "notice": notice})
    if first_notice is not None:
        record["tap_target"] = tap_target(serial, notice.get("record"))
    system_reconnected = args.scenario == "notice" and args.stop == "kill" and first_run is not None and first_run < 5
    record["system_reconnected"] = system_reconnected
    if args.open and first_notice is not None:
        opened = time.time()
        # What tapping the notice starts (the plugin's launcher activity); the tap itself is left to the maintainer.
        adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c",
            "android.intent.category.LAUNCHER", "-f", "0x10000000", "-n", args.launcher)
        recovered, _, plugin, notice = sample(serial, opened, args.timeout,
                                              stop_when=lambda p, n: runs(p) and not n["shown"])
        cleared = None if notice["shown"] else round(time.time() - opened, 1)
        record.update({"opened_runs_s": recovered, "opened_cleared_s": cleared})
        adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
    elif (args.await_tap or args.send_intent) and first_notice is not None:
        waited = time.time()
        foreground = []

        def tapped(p, n):
            top = resumed_activity(serial)
            if top and top.split("/")[0] == PLUGIN and top not in foreground:
                foreground.append(top)
            return runs(p) and not n["shown"]

        if args.send_intent:
            record["sent"] = send_notice_intent(serial)
            print(f"round {index}: notice intent sent from AutoJs6: {record['sent']}", flush=True)
        else:
            print(f"round {index}: notice shown, waiting up to {args.await_tap:.0f} s for the maintainer to tap it",
                  flush=True)
        recovered, _, plugin, notice = sample(serial, waited, args.timeout if args.send_intent else args.await_tap,
                                              stop_when=tapped)
        cleared = None if notice["shown"] else round(time.time() - waited, 1)
        record.update({"tapped_foreground": foreground[:2], "tapped_runs_s": recovered, "tapped_cleared_s": cleared})
        if args.send_intent:
            adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
    record.update({"final_listed": plugin["listed"], "final_bound": plugin["bound"], "final_notice": notice["shown"]})
    record["log"] = host_log(serial, since)
    record["verdict"] = verdict(args, record)
    return record


def verdict(args, record):
    expect = args.expect
    if args.scenario == "user-off":
        expect = "none"
    if record.get("system_reconnected"):
        return "SKIP system reconnected (no notice expected)" if record["notice_s"] is None else "FAIL notice after reconnect"
    if expect == "none":
        return "PASS" if record["notice_s"] is None else "FAIL unexpected notice"
    if expect == "restored":
        if record["notice_s"] is not None:
            return "FAIL unexpected notice"
        if record["runs_again_s"] is None or not (record["final_listed"] and record["final_bound"]):
            return "FAIL not written back (limited=" + str(record["log"]["limited"]) + ")"
        return "PASS"
    if expect == "logged":
        posted = record["log"]["posted"]
        return "PASS" if record["notice_s"] is None and posted == [False] else "FAIL expected only a log line"
    if record["notice_s"] is None:
        return "FAIL no notice"
    if record["runs_again_s"] is not None and record["runs_again_s"] < record["notice_s"]:
        return "FAIL notice although the service ran again"
    if not 9 <= record["notice_s"] <= 20:
        return "FAIL notice at " + str(record["notice_s"]) + " s"
    if record.get("tap_target") != args.launcher:
        return "FAIL tap target " + str(record.get("tap_target"))
    if args.open and (record.get("opened_runs_s") is None or record.get("opened_cleared_s") is None):
        return "FAIL not restored or notice not cleared after opening the plugin"
    if args.send_intent and not str(record.get("sent")).startswith("sent"):
        return "FAIL notice intent not sent: " + str(record.get("sent"))
    if args.await_tap or args.send_intent:
        if not record.get("tapped_foreground"):
            return "FAIL the plugin was not brought to the foreground (notice not tapped in time?)"
        if record.get("tapped_runs_s") is None or record.get("tapped_cleared_s") is None:
            return "FAIL not restored or notice not cleared after the tap"
    return "PASS"


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--scenario", choices=["notice", "user-off"], required=True)
    parser.add_argument("--stop", choices=["force-stop", "kill"], default="force-stop")
    parser.add_argument("--expect", choices=["notice", "none", "logged", "restored"], default="notice",
                        help="notice: shown after about 10 s; none: never shown; logged: only a log line (no permission); "
                             "restored: written back by AutoJs6 and never shown")
    parser.add_argument("--plugin-wss", choices=["on", "off", "keep"], default="keep")
    parser.add_argument("--host-wss", choices=["on", "off", "keep"], default="keep")
    parser.add_argument("--host-notify", choices=["on", "off", "keep"], default="keep")
    parser.add_argument("--open", action="store_true", help="start the plugin after the notice and wait for the clear")
    parser.add_argument("--await-tap", type=float, default=0,
                        help="seconds to wait for the maintainer to tap the notice (instead of --open)")
    parser.add_argument("--send-intent", action="store_true",
                        help="send the notice's own contentIntent from a script run by AutoJs6 (instead of --open)")
    parser.add_argument("--fresh-host", action="store_true",
                        help="force-stop AutoJs6 before every round (empty restore budget, Q107)")
    parser.add_argument("--repeat", type=int, default=1)
    parser.add_argument("--window", type=float, default=25, help="seconds sampled after the stop")
    parser.add_argument("--timeout", type=float, default=30, help="seconds to wait after opening the plugin")
    parser.add_argument("--json", type=pathlib.Path)
    args = parser.parse_args()
    serial = args.serial
    wanted = {"on": True, "off": False, "keep": None}

    def state():
        p = p18.probe(serial)
        return {"enabled": p["enabled"], "accessibility_enabled": p["accessibility_enabled"],
                "plugin_wss": granted(serial, PLUGIN, WSS), "host_wss": granted(serial, HOST, WSS),
                "host_notify": granted(serial, HOST, POST), "stopped": p["stopped"]}

    original = state()
    args.launcher = launcher_of(serial, PLUGIN)
    report = {"serial": serial, "args": {k: v for k, v in vars(args).items() if k != "json"}, "original": original,
              "rounds": []}
    print("original: " + json.dumps(original) + " launcher=" + str(args.launcher), flush=True)
    exit_code = 0
    try:
        set_grant(serial, PLUGIN, WSS, wanted[args.plugin_wss])
        set_grant(serial, HOST, WSS, wanted[args.host_wss])
        set_grant(serial, HOST, POST, wanted[args.host_notify])
        report["grants"] = {"plugin_wss": granted(serial, PLUGIN, WSS), "host_wss": granted(serial, HOST, WSS),
                            "host_notify": granted(serial, HOST, POST)}
        print("grants: " + json.dumps(report["grants"]), flush=True)
        others = [item for item in p23.items_of(original["enabled"]) if item not in (HOST_SERVICE, PLUGIN_SERVICE)]
        adb(serial, "shell", "am", "start", "-n", HOST_MAIN)
        time.sleep(2)
        adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
        for index in range(1, args.repeat + 1):
            record = one_round(args, serial, others, index)
            report["rounds"].append(record)
            if record["verdict"].startswith("FAIL"):
                exit_code = 1
            keys = ["stop", "after_listed", "after_crashed", "after_stopped", "runs_again_s", "notice_s",
                    "tap_target", "opened_runs_s", "opened_cleared_s", "sent", "tapped_foreground", "tapped_runs_s",
                    "tapped_cleared_s", "final_listed", "final_bound", "final_notice"]
            log = record.get("log", {})
            notice = record.get("notice", {})
            print("round " + str(index) + ": " + record["verdict"] + " | "
                  + " ".join(k + "=" + str(record[k]) for k in keys if k in record)
                  + " title=" + str(notice.get("title")) + " channel=" + str(notice.get("channel"))
                  + " log(prevent=" + str(log.get("prevent_start")) + " checks=" + str(log.get("checks"))
                  + " show=" + str(log.get("show")) + " posted=" + str(log.get("posted"))
                  + " clear=" + str(log.get("clear")) + " limited=" + str(log.get("limited")) + ")", flush=True)
            for line in log.get("shown_lines", []):
                print("  | " + line, flush=True)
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
            set_grant(serial, PLUGIN, WSS, original["plugin_wss"])
            set_grant(serial, HOST, WSS, original["host_wss"])
            set_grant(serial, HOST, POST, original["host_notify"])
            if original["stopped"]:
                adb(serial, "shell", "am", "force-stop", PLUGIN)
            adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c",
                "android.intent.category.HOME")
            time.sleep(2)
            restored = state()
            report["restored"] = restored
            left = notice_state(serial)["shown"]
            same = all(restored[k] == original[k] for k in original)
            print("restore: " + ("PASS" if same else "FAIL") + " notice_left=" + str(left) + " "
                  + json.dumps(restored), flush=True)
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
