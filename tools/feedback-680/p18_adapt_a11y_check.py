"""P18.2 (feedback-680 F36): what happens to the 3-Adapt A11y compatibility service after the plugin is stopped.

Usage: py -3.12 -I tools/feedback-680/p18_adapt_a11y_check.py -s SERIAL --scenario force-stop|kill
       --capability none|secure-settings [--target com.android.settings] [--json OUT] [--verbose]

The device needs the plugin (io.github.supermonster003.autojs6.plugin.three.adapt.a11y, policy "follow AutoJs6" as
installed) and AutoJs6. The script enables the AutoJs6 service and the compatibility service by writing
enabled_accessibility_services (adb shell settings put, no screen is touched), then runs these phases and records for
each one the setting, the bound / binding / crashed services of dumpsys accessibility, the plugin process, its stopped
flag and its settings watcher job, and a sample taken by a script running in AutoJs6 (RunIntentActivity): the services
the accessibility manager reports to an app process (what a target app sees) and the number of nodes the AutoJs6
service gets from the active window of the target app (an ordinary app, Settings by default):

  baseline        both services enabled and bound
  stopped         the plugin is stopped: "force-stop" runs am force-stop (what a cleaner or the system's force stop
                  does), "kill" sends SIGKILL to its process through run-as (what the low memory killer does; needs
                  the debuggable build, otherwise am crash); sampled about 5 s and 30 s later
  plugin-restart  the plugin is opened (its main activity, which runs its sync like a user opening it)
  manual-enable   only when the compatibility service is still not listed: the setting is written the way the
                  system settings switch would, to see whether the system binds it again
  target-restart  the target app is force-stopped and started again

"--capability none" makes sure the plugin does not hold WRITE_SECURE_SETTINGS, "secure-settings" grants it; root is
not available on the test devices and Shizuku needs a confirmation on the phone, so neither is driven here. Every
change is undone at the end, also after an error: the setting and accessibility_enabled get their old values, the
permission its old state, the plugin is force-stopped again when it was stopped before, and the pushed files are
removed. uiautomator dump is not used on purpose: its UiAutomation connection unbinds the other accessibility services
while it runs. The output keeps one line per phase with PASS / FAIL style facts only.
"""
import argparse
import json
import pathlib
import subprocess
import sys
import time
import urllib.parse
import uuid

PLUGIN = "io.github.supermonster003.autojs6.plugin.three.adapt.a11y"
PLUGIN_CLASS = "com.google.android.accessibility.selecttospeak.SelectToSpeakService"
PLUGIN_SERVICE = PLUGIN + "/" + PLUGIN_CLASS
PLUGIN_MAIN = PLUGIN + "/.MainActivity"
HOST = "org.autojs.autojs6"
HOST_CLASS = "org.autojs.autojs.core.accessibility.AccessibilityServiceUsher"
HOST_SERVICE = HOST + "/" + HOST_CLASS
HOST_MAIN = HOST + "/org.autojs.autojs.ui.main.MainActivity"
RUN_ACTIVITY = HOST + "/org.autojs.autojs.external.open.RunIntentActivity"
WSS = "android.permission.WRITE_SECURE_SETTINGS"
WATCH_JOB_ID = "2577"  # CompatServiceSync.WATCH_JOB_ID = 0x0A11
DEVICE_DIR = "/sdcard/Download/aj6-p18"
MARK = "AJ6P18"
NL = chr(10)

SAMPLER_JS = """
var RUN = '@RUN@';
var OUT = '@OUT@';
var TARGETS = '@TARGET@'.split(',');
var WAIT_MS = @WAIT@;
var NL = String.fromCharCode(10);
function emit(key, value) {
    var line = '@MARK@ ' + RUN + ' ' + key + ' ' + encodeURIComponent(String(value));
    try { files.append(OUT, line + NL); } catch (e) { console.log(line); }
}
function hostService() {
    var s = null;
    try { s = auto.service; } catch (e) {}
    if (!s) {
        try { s = Packages.org.autojs.autojs.core.accessibility.AccessibilityService.Companion.getInstance(); } catch (e) {}
    }
    return s;
}
function count(root) {
    var nodes = 0, texts = 0, stack = [root];
    while (stack.length && nodes < 20000) {
        var node = stack.pop();
        if (node == null) continue;
        nodes++;
        var t = node.getText();
        if (t != null && String(t).length > 0) texts++;
        var n = node.getChildCount();
        for (var i = 0; i < n; i++) stack.push(node.getChild(i));
    }
    return nodes + '/' + texts;
}
try {
    var am = context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
    emit('a11yEnabled', am.isEnabled());
    var ids = [];
    var list = am.getEnabledAccessibilityServiceList(-1);
    for (var i = 0; i < list.size(); i++) ids.push(String(list.get(i).getId()));
    emit('appView', ids.join(','));
    var svc = hostService();
    emit('service', svc != null);
    if (svc != null) {
        var deadline = Date.now() + WAIT_MS, pkg = '';
        while (Date.now() < deadline) {
            var root = svc.getRootInActiveWindow();
            pkg = root == null ? '' : String(root.getPackageName());
            if (TARGETS.indexOf(pkg) >= 0) break;
            sleep(300);
        }
        emit('rootPackage', pkg);
        if (TARGETS.indexOf(pkg) >= 0) {
            sleep(1500);
            for (var k = 0; k < 3; k++) {
                var r = svc.getRootInActiveWindow();
                emit('sample' + k, r == null ? 'null' : String(r.getPackageName()) + ':' + count(r));
                sleep(500);
            }
        }
    }
} catch (e) {
    emit('error', e);
}
emit('done', 1);
"""


class AdbUnavailable(RuntimeError):
    pass


def adb(serial, *args, timeout=60):
    """Runs one adb command. Stops the run at once when the adb server is gone or wedged (it is shared with other
    sessions; do not restart it from here)."""
    try:
        result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                                errors="replace", timeout=timeout)
    except subprocess.TimeoutExpired as e:
        raise AdbUnavailable("adb timed out after " + str(timeout) + " s: " + " ".join(args[:3])) from e
    if "daemon" in result.stderr and ("cannot connect" in result.stderr or "failed to start" in result.stderr):
        raise AdbUnavailable("adb server unavailable: " + result.stderr.strip().splitlines()[-1])
    return result


def sh(serial, command):
    return adb(serial, "shell", command).stdout.strip()


def enabled_raw(serial):
    return sh(serial, "settings get secure enabled_accessibility_services")


def listed(raw, service):
    return service in [item.strip() for item in raw.split(":")]


# One adb call per snapshot. Bound services are printed with their label only (Service[label=...]); the enabled,
# binding and crashed sets are printed as component names.
PROBE = ("echo @@enabled; settings get secure enabled_accessibility_services; "
         "echo @@a11yen; settings get secure accessibility_enabled; "
         "echo @@pid; pidof " + PLUGIN + "; "
         "echo @@stopped; dumpsys package " + PLUGIN + " | grep -c stopped=true; "
         "echo @@job; dumpsys jobscheduler " + PLUGIN + " | grep -E 'JOB #u[0-9]+a[0-9]+/" + WATCH_JOB_ID + ":'; "
         "echo @@a11y; dumpsys accessibility | grep -E 'Bound services|Enabled services|Binding services|"
         "Crashed services|label='")
HOST_LABEL = "label=AutoJs6,"
PLUGIN_LABEL = "label=3-Adapt A11y,"


def probe(serial):
    sections, name = {}, None
    for line in adb(serial, "shell", PROBE).stdout.splitlines():
        if line.startswith("@@"):
            name = line[2:].strip()
            sections[name] = []
        elif name:
            sections[name].append(line.strip())
    a11y = " ".join(sections.get("a11y", []))

    def segment(key, following):
        start = a11y.find(key)
        if start < 0:
            return ""
        end = a11y.find(following, start) if following else -1
        return a11y[start + len(key):end if end > start else len(a11y)]

    return {
        "enabled": (sections.get("enabled") or [""])[0],
        "accessibility_enabled": (sections.get("a11yen") or [""])[0],
        "pid": " ".join(sections.get("pid", [])).strip() or "-",
        "stopped": (sections.get("stopped") or ["0"])[0] not in ("", "0"),
        "job_lines": [line for line in sections.get("job", []) if line],
        "bound": segment("Bound services:", "Enabled services:"),
        "binding": segment("Binding services:", "Crashed services:"),
        "crashed": segment("Crashed services:", None).split("}}", 1)[0],
    }


def in_component_set(segment, package, cls):
    return (package + "/" + cls) in segment


def host_sample(serial, target, accept, work):
    """Runs the sampler in AutoJs6 while the target app is in front; returns the keys the script reported."""
    run = uuid.uuid4().hex[:8]
    out = DEVICE_DIR + "/out_" + run + ".txt"
    remote = DEVICE_DIR + "/p18_sample_" + run + ".js"
    local = work / ("p18_sample_" + run + ".js")
    script = (SAMPLER_JS.replace("@RUN@", run).replace("@OUT@", out).replace("@TARGET@", ",".join([target] + accept))
              .replace("@WAIT@", "15000").replace("@MARK@", MARK))
    local.write_text(script, encoding="utf-8")
    adb(serial, "push", str(local), remote)
    local.unlink()
    # RunIntentActivity runs reliably only with AutoJs6 in front first (API 35 freezing, see tools/augment).
    adb(serial, "shell", "am", "start", "-n", HOST_MAIN)
    time.sleep(1.5)
    adb(serial, "shell", "am", "start", "-n", RUN_ACTIVITY, "-e", "path", remote)
    time.sleep(1.5)
    if target == "com.android.settings":
        adb(serial, "shell", "am", "start", "-a", "android.settings.SETTINGS")
    else:
        adb(serial, "shell", "monkey", "-p", target, "-c", "android.intent.category.LAUNCHER", "1")
    result = {}
    deadline = time.time() + 45
    while time.time() < deadline and "done" not in result:
        time.sleep(2)
        for line in adb(serial, "shell", "cat", out).stdout.splitlines():
            parts = line.strip().split(" ")
            if len(parts) == 4 and parts[0] == MARK and parts[1] == run:
                result[parts[2]] = urllib.parse.unquote(parts[3])
    adb(serial, "shell", "rm", "-f", out, remote)
    return result


def summarize_sample(sample, packages):
    view = sample.get("appView", "")
    nodes = [sample[k].split(":", 1)[-1] for k in ("sample0", "sample1", "sample2") if k in sample]
    return {
        "app_view_plugin": PLUGIN_CLASS in view and PLUGIN in view,
        "app_view_host": HOST_CLASS in view,
        "host_service": sample.get("service") == "true",
        "root_package": sample.get("rootPackage", "-"),
        "nodes_texts": nodes,
        "tree_ok": len(nodes) == 3 and all(int(n.split("/")[0]) > 1 for n in nodes)
        and sample.get("rootPackage") in packages,
        "error": sample.get("error", ""),
        "complete": "done" in sample,
    }


def snapshot(serial, label, target, accept, work, sample=True):
    p = probe(serial)
    record = {
        "phase": label,
        "time": time.strftime("%H:%M:%S"),
        "listed_plugin": listed(p["enabled"], PLUGIN_SERVICE),
        "listed_host": listed(p["enabled"], HOST_SERVICE),
        "bound_plugin": PLUGIN_LABEL in p["bound"],
        "bound_host": HOST_LABEL in p["bound"],
        "binding_plugin": in_component_set(p["binding"], PLUGIN, PLUGIN_CLASS),
        "crashed_plugin": in_component_set(p["crashed"], PLUGIN, PLUGIN_CLASS),
        "plugin_pid": p["pid"],
        "plugin_stopped": p["stopped"],
        "watch_job": bool(p["job_lines"]),
        "accessibility_enabled": p["accessibility_enabled"],
        "enabled_raw": p["enabled"],
    }
    if sample:
        record.update(summarize_sample(host_sample(serial, target, accept, work), [target] + accept))
    keys = ["listed_plugin", "bound_plugin", "binding_plugin", "crashed_plugin", "listed_host", "bound_host",
            "plugin_pid", "plugin_stopped", "watch_job", "app_view_plugin", "app_view_host", "root_package", "tree_ok", "nodes_texts"]
    print(label.ljust(16) + " " + " ".join(k + "=" + str(record.get(k, "-")) for k in keys), flush=True)
    if record.get("error"):
        print("  sampler error: " + record["error"], flush=True)
    return record


def wait_for(serial, predicate, timeout):
    deadline = time.time() + timeout
    while time.time() < deadline:
        if predicate():
            return True
        time.sleep(2)
    return predicate()


def bound(serial):
    text = probe(serial)["bound"]
    return HOST_LABEL in text, PLUGIN_LABEL in text


def granted(serial):
    return (WSS + ": granted=true") in adb(serial, "shell", "dumpsys", "package", PLUGIN).stdout


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--scenario", choices=["force-stop", "kill"], required=True)
    parser.add_argument("--capability", choices=["none", "secure-settings"], required=True)
    parser.add_argument("--target", default="com.android.settings")
    parser.add_argument("--accept", default="com.oplus.wirelesssettings",
                        help="comma separated packages whose windows also count as the target (ColorOS Settings "
                             "shows its network pages from com.oplus.wirelesssettings)")
    parser.add_argument("--json", type=pathlib.Path)
    parser.add_argument("--work", type=pathlib.Path, default=pathlib.Path.cwd())
    parser.add_argument("--verbose", action="store_true", help="print the raw dumpsys segments of the baseline")
    args = parser.parse_args()
    serial, target = args.serial, args.target
    accept = [item for item in args.accept.split(",") if item]
    args.work.mkdir(parents=True, exist_ok=True)

    def state():
        p = probe(serial)
        return {"enabled": p["enabled"], "accessibility_enabled": p["accessibility_enabled"],
                "granted": granted(serial), "stopped": p["stopped"]}

    original = state()
    want_grant = args.capability == "secure-settings"
    report = {"serial": serial, "scenario": args.scenario, "capability": args.capability, "target": target,
              "original": original, "phases": [], "kill_method": None}
    print("original: " + json.dumps(original), flush=True)
    sh(serial, "mkdir -p " + DEVICE_DIR)
    try:
        if want_grant != original["granted"]:
            changed = adb(serial, "shell", "pm", "grant" if want_grant else "revoke", PLUGIN, WSS)
            if changed.returncode != 0:
                print("capability: pm failed: " + (changed.stderr.strip() or changed.stdout.strip()), flush=True)
        report["granted"] = granted(serial)
        print("capability: WRITE_SECURE_SETTINGS granted=" + str(report["granted"]), flush=True)

        others = [item for item in original["enabled"].split(":")
                  if item and item != "null" and item not in (HOST_SERVICE, PLUGIN_SERVICE)]
        adb(serial, "shell", "settings", "put", "secure", "enabled_accessibility_services",
            ":".join(others + [HOST_SERVICE, PLUGIN_SERVICE]))
        both_bound = wait_for(serial, lambda: all(bound(serial)), 30)
        print("setup: both services bound=" + str(both_bound), flush=True)
        time.sleep(3)  # let the plugin's service-connected sync and the watcher registration finish
        if args.verbose:
            p = probe(serial)
            print("  bound: " + p["bound"][:300] + NL + "  job: " + " | ".join(p["job_lines"])[:300], flush=True)
        report["phases"].append(snapshot(serial, "baseline", target, accept, args.work))

        if args.scenario == "force-stop":
            adb(serial, "shell", "am", "force-stop", PLUGIN)
            report["kill_method"] = "am force-stop"
        else:
            pid = probe(serial)["pid"]
            killed = adb(serial, "shell", "run-as", PLUGIN, "kill", "-9", pid)
            if pid != "-" and killed.returncode == 0:
                report["kill_method"] = "run-as kill -9 " + pid
            else:
                adb(serial, "shell", "am", "crash", PLUGIN)
                report["kill_method"] = "am crash (run-as kill failed: " + (killed.stderr.strip() or "no pid") + ")"
        print("stop: " + report["kill_method"], flush=True)
        time.sleep(5)
        report["phases"].append(snapshot(serial, "stopped+5s", target, accept, args.work, sample=False))
        time.sleep(20)
        report["phases"].append(snapshot(serial, "stopped+30s", target, accept, args.work))

        adb(serial, "shell", "am", "start", "-n", PLUGIN_MAIN)
        time.sleep(8)
        report["phases"].append(snapshot(serial, "plugin-restart", target, accept, args.work))

        last = report["phases"][-1]
        if not last["listed_plugin"]:
            current = enabled_raw(serial)
            items = [item for item in current.split(":") if item and item != "null"]
            adb(serial, "shell", "settings", "put", "secure", "enabled_accessibility_services",
                ":".join(items + [PLUGIN_SERVICE]))
            wait_for(serial, lambda: bound(serial)[1], 20)
            time.sleep(2)
            report["phases"].append(snapshot(serial, "manual-enable", target, accept, args.work))

        adb(serial, "shell", "am", "force-stop", target)
        time.sleep(1)
        report["phases"].append(snapshot(serial, "target-restart", target, accept, args.work))
    except AdbUnavailable as e:
        report["aborted"] = str(e)
        print("ABORTED: " + str(e), flush=True)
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
            if granted(serial) != original["granted"]:
                adb(serial, "shell", "pm", "grant" if original["granted"] else "revoke", PLUGIN, WSS)
            if original["stopped"]:
                adb(serial, "shell", "am", "force-stop", PLUGIN)
            adb(serial, "shell", "rm", "-rf", DEVICE_DIR)
            adb(serial, "shell", "am", "start", "-a", "android.intent.action.MAIN", "-c",
                "android.intent.category.HOME")
            restored = state()
            report["restored"] = restored
            same = all(restored[k] == original[k] for k in original)
            print("restore: " + ("PASS" if same else "FAIL") + " " + json.dumps(restored), flush=True)
        except AdbUnavailable as e:
            report["restored"] = None
            print("restore: NOT DONE (" + str(e) + "); restore by hand: " + json.dumps(original), flush=True)
        if args.json:
            args.json.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    return 0 if "aborted" not in report and report.get("restored") == original else 1


if __name__ == "__main__":
    sys.exit(main())
