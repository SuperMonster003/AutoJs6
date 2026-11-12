"""Concurrent screen capture consumers on a device: consent dialogs, MediaProjection stops, failed captures and capture
times (screen-capture roadmap T11; P1 records the baseline before the shared capture session, P5 runs it again after).

    py -3.12 -I tools/screen-capture/device_shared_capture_check.py -s SERIAL [--scenarios ABCD] [--expect before|after]
        [--grant] [--rerequests 1] [--baseline-p50 MS] [--verbose]

Scenarios (script 1 captures 40 times 500 ms apart; script 2 starts 3 s after script 1 got consent and captures 10 times
500 ms apart):
  A  two scripts started separately (RunIntentActivity twice).
  B  a script and the child it starts with engines.execScript.
  C  a script and a Node execution; skipped when AutoJs6-Plugin-NodeJs-Runtime is not installed.
  D  one script captures 100 times untimed (warm-up), then 100 times timed while a progress bar spins on its own activity
     (the display keeps producing frames); prints p50 / p95 and the scheduling policy (ps PCY) of the host process,
     sampled when the timed captures start and end.

Measures:
  consent  launches of the system consent activity (a component name containing "MediaProjectionPermissionActivity",
           AOSP Android 13 com.android.systemui/.media.MediaProjectionPermissionActivity, Android 14+
           com.android.systemui/.mediaprojection.permission.MediaProjectionPermissionActivity), counted from the
           wm_create_activity entries of the events log since the scenario started (one per launch; wm_restart_activity
           follows each of them and is not counted). The activity also starts when PROJECT_MEDIA is allowed (--grant);
           it then answers at once without showing a dialog. --verbose also prints the "ActivityTaskManager: START"
           lines of that activity and the system's "Stopped active MediaProjection" lines (AOSP 14+) as a cross-check.
  onStop   capture sessions stopped while their script was still running: a Rhino probe watches
           runtime.images.getScreenCapturer() and counts the capturers released before it ends (it never calls
           stopScreenCapture itself, so a release means MediaProjection.Callback.onStop); the Node probe counts captures
           rejected for missing permission after a grant.
  crash    fatal signals or uncaught exceptions of the host process in the crash log (the scenario stops early and fails).
  fail     captureScreen calls that threw or returned null (a Rhino script whose capturer was stopped requests consent
           again inside captureScreen, so preemption shows up as consent and onStop rather than as fail).
  skip     shots left out after a participant used up --rerequests re-requests (keeps the number of dialogs a person
           confirms on a phone bounded: at most 2 + 2 x rerequests per scenario) or after 5 stale captures in a row.
  stale    captures that took >= 5 s: ScreenCapturer.capture found no frame within its 1200 ms budget in any of the
           retries of Images.captureScreen, which then answered a copy of the previous frame. Before the fix the Xiaomi
           Pad 968e9f18 (HyperOS, Android 15) keeps the projection of the earlier participant alive when the later one
           starts its own (no onStop), but its VirtualDisplay gets no frame any more, so every later capture of the
           earlier participant is stale (about 10 s each) until it ends.
  ms       time of each capture; shots that waited for a consent dialog are not timed.

--expect before: A / B / C pass with consent >= 2 and onStop >= 1 or stale >= 1 (the later participant takes the frames
of the earlier one), D passes when all timed captures succeed. --expect after (default): A / B / C pass with consent 1,
onStop 0, stale 0, fail 0, skip 0 and every shot of both participants taken (a participant whose request answered false or threw takes none); D also needs
p50 <= 1.1 x --baseline-p50 when given. A host crash fails every scenario. On Android 12 (XQ-AT72, 2026-11-12) the later
participant of A / B / C took no shot at all before the fix: its own fresh capturer was stopped together with the earlier
one ("request false", "No screen capture permission", Node "No screen frame is available").

--grant allows PROJECT_MEDIA with appops so no dialog shows (emulators only, reset to default afterwards), and
MANAGE_EXTERNAL_STORAGE (RunIntentActivity refuses script paths without storage access; a phone needs it already). On a
phone the consent dialogs are confirmed by hand (choose the entire screen). The probes run from the private files
directory of the host through run-as (a debuggable host is required) and are removed afterwards. Output: one PASS / FAIL /
SKIP line per scenario with the key values; --verbose adds the probe lines.
"""

import argparse
import json
import pathlib
import re
import statistics
import subprocess
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
NODE_PLUGIN = "io.github.supermonster003.autojs6.plugin.nodejs"
PRIVATE_DIR = "files/aj6-shared-capture"
CONSENT_RE = re.compile(r"wm_create_activity.*?([\w.]+/[\w.$]*MediaProjectionPermissionActivity)")
SHOTS, INTERVAL_MS, SECOND_SHOTS, SECOND_DELAY_S = 40, 500, 10, 3
# A capture this slow got no frame in any retry and answered a copy of the previous frame (Images.captureScreen).
STALE_MS = 5000
# After this many stale captures in a row a participant skips its remaining shots (bounds the scenario time).
MAX_STALE = 5


def adb(serial, *args, check=False, stdin=None, timeout=120):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, input=stdin, timeout=timeout)
    out = (result.stdout or b"").decode("utf-8", "replace").replace("\r", "")
    if check and result.returncode != 0:
        err = (result.stderr or b"").decode("utf-8", "replace")
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command):
    return adb(serial, "shell", command).strip()


class Device:
    def __init__(self, serial, package):
        self.serial, self.package = serial, package
        self.data_dir = f"/data/user/0/{package}"

    def write(self, relative, text):
        self.run_as(f'mkdir -p $(dirname {relative}) && cat > {relative}', stdin=text.encode("utf-8"))

    def run_as(self, command, stdin=None):
        return adb(self.serial, "shell", f"run-as {self.package} sh -c '{command}'", stdin=stdin)

    def run(self, relative):
        adb(self.serial, "shell", "am", "start", "-n", f"{self.package}/{RUN_ACTIVITY}", "-e", "path",
            f"{self.data_dir}/{relative}", check=True)

    def now(self):
        return shell(self.serial, "date +'%m-%d %H:%M:%S.000'")

    def probe_lines(self, since):
        out = adb(self.serial, "logcat", "-d", "-v", "raw", "-T", since)
        lines = {}
        for line in out.splitlines():
            if "AJ6CAP " in line:
                label, _, rest = line.split("AJ6CAP ", 1)[1].strip().partition(" ")
                lines.setdefault(label, []).append(rest)
        return lines

    def consents(self, since):
        out = adb(self.serial, "logcat", "-d", "-b", "events", "-v", "tag", "-T", since)
        return [m.group(1) for m in map(CONSENT_RE.search, out.splitlines()) if m]

    def crashes(self, since):
        """Fatal signals and uncaught exceptions of the host process in the crash log, shortened."""
        out = adb(self.serial, "logcat", "-d", "-b", "crash", "-v", "raw", "-T", since)
        found = []
        for line in out.splitlines():
            m = re.search(r"Fatal signal \d+ \((\w+)\).*?in tid \d+ \(([^)]*)\), pid \d+ \(([^)]*)\)", line)
            if m and self.package.endswith(m.group(3).lstrip(".")):
                found.append(f"{m.group(1)} in thread '{m.group(2)}'")
            elif line.startswith("Process: " + self.package + ","):
                found.append("uncaught exception")
        return found

    def system_counts(self, since):
        out = adb(self.serial, "logcat", "-d", "-v", "raw", "-T", since)
        starts = sum(1 for l in out.splitlines() if "START u0" in l and "MediaProjectionPermissionActivity" in l)
        stops = sum(1 for l in out.splitlines() if "Stopped active MediaProjection" in l)
        return starts, stops

    def policy(self):
        for line in shell(self.serial, "ps -A -o PID,PCY,NAME").splitlines():
            parts = line.split()
            if len(parts) == 3 and parts[2] == self.package:
                return parts[1]
        return "?"

    def bring_to_front(self):
        # A debug host also has the LeakCanary launcher activity, so monkey may open that one.
        out = shell(self.serial, "cmd package query-activities --brief -a android.intent.action.MAIN "
                                 f"-c android.intent.category.LAUNCHER {self.package}")
        components = [l.strip() for l in out.splitlines() if l.strip().startswith(self.package + "/")]
        components.sort(key=lambda c: "leakcanary" in c)
        if components:
            shell(self.serial, f"am start -W -n {components[0]}")
        else:
            shell(self.serial, f"monkey -p {self.package} -c android.intent.category.LAUNCHER 1")
        time.sleep(2)


def rhino_source(config):
    head = ('"ui";\n' if config.get("mode") == "timing" else "") + f"var CFG = {json.dumps(config)};\n"
    return head + (HERE / "shared_capture_probe_rhino.js").read_text(encoding="utf-8")


def node_files(config):
    main = '"nodejs";\n' + f"const CFG = {json.dumps(config)};\n" + (HERE / "shared_capture_probe_node.js").read_text(encoding="utf-8")
    project = {"name": "aj6-shared-capture-node", "type": "node", "main": "main.js",
               "node": {"backend": "embedded", "timeoutMs": 600000, "permissions": ["image", "screen_capture"]}}
    return main, json.dumps(project, indent=2)


def shots_config(label, shots, rerequests, **extra):
    return {"label": label, "mode": "shots", "shots": shots, "intervalMs": INTERVAL_MS, "rerequests": rerequests,
            "consentTimeoutMs": 120000, "staleMs": STALE_MS, "maxStale": MAX_STALE, **extra}


def summary(lines):
    for line in lines:
        if line.startswith("summary "):
            body, _, first_fail = line[len("summary "):].partition(" firstFail=")
            values = dict(token.split("=", 1) for token in body.split())
            values["firstFail"] = first_fail
            return values
    return None


def times(lines):
    for line in lines:
        if line.startswith("times "):
            return [float(v) for v in line[len("times "):].split(",") if v]
    return []


def wait_for(device, since, labels, timeout, on_lines=None):
    """Probe lines until every label has ended, the host process crashed or the timeout passed."""
    deadline = time.time() + timeout
    lines = {}
    rounds = 0
    while time.time() < deadline:
        time.sleep(1)
        rounds += 1
        lines = device.probe_lines(since)
        if on_lines:
            on_lines(lines)
        if all("end" in lines.get(label, []) for label in labels):
            break
        if rounds % 5 == 0 and device.crashes(since):
            time.sleep(2)
            lines = device.probe_lines(since)
            break
    return lines


def percentile(values, q):
    ordered = sorted(values)
    return ordered[min(len(ordered) - 1, max(0, round(q * (len(ordered) - 1))))]


def run_pair(device, args, key):
    """Script 1 plus a second participant started 3 s after script 1 got consent; returns the result line."""
    first, second = f"{key.lower()}1", f"{key.lower()}2"
    base = f"{PRIVATE_DIR}/{key.lower()}"
    device.run_as(f"rm -rf {base}")
    child = None
    if key == "B":
        device.write(f"{base}/child.js", rhino_source(shots_config(second, SECOND_SHOTS, args.rerequests)))
        child = {"path": f"{device.data_dir}/{base}/child.js", "label": second, "delayMs": SECOND_DELAY_S * 1000}
    device.write(f"{base}/first.js", rhino_source(shots_config(first, SHOTS, args.rerequests,
                                                                **({"child": child} if child else {}))))
    if key == "A":
        device.write(f"{base}/second.js", rhino_source(shots_config(second, SECOND_SHOTS, args.rerequests)))
    if key == "C":
        main, project = node_files(shots_config(second, SECOND_SHOTS, args.rerequests))
        device.write(f"{base}/node/main.js", main)
        device.write(f"{base}/node/project.json", project)

    device.bring_to_front()
    since = device.now()
    if not args.grant:
        print(f"  {key}: confirm up to {2 + 2 * args.rerequests} consent dialogs on the device (entire screen)", flush=True)
    device.run(f"{base}/first.js")
    started = {"second": key == "B"}

    def start_second(lines):
        if started["second"]:
            return
        granted = next((l for l in lines.get(first, []) if l.startswith("request true")), None)
        if granted:
            started["second"] = True
            time.sleep(SECOND_DELAY_S)
            device.run(f"{base}/second.js" if key == "A" else f"{base}/node/main.js")

    lines = wait_for(device, since, [first, second], args.timeout, start_second)
    timed_out = not all("end" in lines.get(label, []) for label in (first, second))
    if timed_out:
        # A participant still waiting for consent or capturing would run into the next scenario.
        shell(device.serial, f"am force-stop {device.package}")
    consents, crashes = device.consents(since), device.crashes(since)
    if args.verbose:
        print("      system log: consent activity START %d, Stopped active MediaProjection %d" % device.system_counts(since))
    device.run_as(f"rm -rf {base}")
    line = evaluate_pair(key, args, lines, first, second, consents, crashes)
    return line + ("; timed out, host force-stopped" if timed_out else "")


def evaluate_pair(key, args, lines, first, second, consents, crashes):
    names = {"A": "two scripts", "B": "script + execScript child", "C": "script + Node execution"}
    if args.verbose:
        for label in (first, second):
            for line in lines.get(label, []):
                print(f"      {label} {line}")
        for component in consents:
            print(f"      consent {component}")
    results = {label: summary(lines.get(label, [])) for label in (first, second)}
    missing = [label for label, value in results.items() if value is None]
    errors = [f"{label} {l}" for label in (first, second) for l in lines.get(label, []) if l.startswith("error ")]
    crash = f"; host crashed: {crashes[0]}" if crashes else ""
    if missing:
        stops = sum(1 for label in (first, second) for l in lines.get(label, []) if l.startswith("stopped "))
        detail = f"no summary from {', '.join(missing)}" + (f"; {errors[0]}" if errors else "")
        return f"{key} {names[key]}: FAIL {detail}; consent {len(consents)}, onStop {stops} (until then){crash}"
    total = lambda field: sum(int(v[field]) for v in results.values())
    consent, stops, fail, skip = len(consents), total("stops"), total("fail"), total("skip")
    ms = times(lines.get(first, [])) + times(lines.get(second, []))
    expected = {first: SHOTS, second: SECOND_SHOTS}
    full = all(int(v["ok"]) == expected[label] for label, v in results.items())
    stale = sum(1 for v in ms if v >= STALE_MS)
    if args.expect == "before":
        ok = consent >= 2 and (stops >= 1 or stale >= 1)
    else:
        ok = consent == 1 and stops == 0 and stale == 0 and fail == 0 and skip == 0 and full
    ok = ok and not crashes
    shots = ", ".join(f"{label} {v['ok']}/{expected[label]}" for label, v in results.items())
    denied = [label for label in (first, second) if any(l.startswith("request false") for l in lines.get(label, []))]
    first_fail = next((f"{label} {v['firstFail']}" for label, v in results.items() if v["firstFail"] != "-"), "")
    timing = f"ms p50 {statistics.median(ms):.0f} max {max(ms):.0f}" if ms else "ms -"
    return (f"{key} {names[key]}: {'PASS' if ok else 'FAIL'} consent {consent}, onStop {stops}, stale {stale}, fail {fail}, "
            f"skip {skip}; ok {shots}; {timing}" + (f"; request false: {', '.join(denied)}" if denied else "")
            + (f"; first failure {first_fail}" if first_fail else "")
            + ("; " + errors[0] if errors else "") + crash)


def run_timing(device, args):
    base = f"{PRIVATE_DIR}/d"
    device.run_as(f"rm -rf {base}")
    device.write(f"{base}/timing.js", rhino_source({"label": "d", "mode": "timing", "warmup": args.warmup,
                                                    "count": args.count, "settleMs": 1000}))
    device.bring_to_front()
    since = device.now()
    if not args.grant:
        print("  D: confirm 1 consent dialog on the device (entire screen)", flush=True)
    device.run(f"{base}/timing.js")
    policies = {}

    def sample(lines):
        got = lines.get("d", [])
        if "timing-start" in got and "start" not in policies:
            policies["start"] = device.policy()
        if "timing-end" in got and "end" not in policies:
            policies["end"] = device.policy()

    lines = wait_for(device, since, ["d"], args.timeout, sample)
    if "end" not in lines.get("d", []):
        shell(device.serial, f"am force-stop {device.package}")
    consents, crashes = device.consents(since), device.crashes(since)
    crash = f"; host crashed: {crashes[0]}" if crashes else ""
    device.run_as(f"rm -rf {base}")
    if args.verbose:
        for line in lines.get("d", []):
            print(f"      d {line[:200]}")
        print("      system log: consent activity START %d, Stopped active MediaProjection %d" % device.system_counts(since))
    result = summary(lines.get("d", []))
    pcy = f"PCY {policies.get('start', '?')}/{policies.get('end', '?')}"
    if result is None:
        errors = [l for l in lines.get("d", []) if l.startswith("error ")]
        return f"D single participant x{args.count}: FAIL no summary" + (f"; {errors[0]}" if errors else "") + f"; {pcy}{crash}"
    ms = times(lines.get("d", []))
    stale = sum(1 for v in ms if v >= STALE_MS)
    ok = int(result["ok"]) == args.count and not crashes and (stale == 0 or args.expect == "before")
    p50 = percentile(ms, 0.5) if ms else None
    if ok and args.expect == "after" and args.baseline_p50 and p50 is not None:
        ok = p50 <= args.baseline_p50 * 1.1
    timing = f"p50 {p50:.1f} ms, p95 {percentile(ms, 0.95):.1f} ms, max {max(ms):.1f} ms" if ms else "no timed capture"
    return (f"D single participant x{args.count}: {'PASS' if ok else 'FAIL'} {timing}; ok {result['ok']}, "
            f"fail {result['fail']}" + (f", stale {stale}" if stale else "") + f"; consent {len(consents)}; {pcy}"
            + (f"; baseline p50 {args.baseline_p50} ms" if args.baseline_p50 else "")
            + (f"; first failure {result['firstFail']}" if result["firstFail"] != "-" else "") + crash)


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--scenarios", default="ABCD")
    parser.add_argument("--expect", default="after", choices=["before", "after"])
    parser.add_argument("--rerequests", type=int, default=1)
    parser.add_argument("--warmup", type=int, default=100)
    parser.add_argument("--count", type=int, default=100)
    parser.add_argument("--baseline-p50", type=float)
    parser.add_argument("--grant", action="store_true")
    parser.add_argument("--timeout", type=int, default=420, help="seconds per scenario")
    parser.add_argument("--verbose", action="store_true", help="also print the probe lines")
    args = parser.parse_args()

    serial = args.serial
    device = Device(serial, args.package)
    sdk = shell(serial, "getprop ro.build.version.sdk")
    emulator = shell(serial, "getprop ro.kernel.qemu") == "1" or serial.startswith("emulator-")
    if args.grant and not emulator:
        sys.exit("--grant is for emulators; confirm the consent dialogs on a phone instead")
    if "DEBUGGABLE" not in shell(serial, f"dumpsys package {args.package} | grep -m1 pkgFlags").upper():
        sys.exit(f"{args.package} is not debuggable; the probes are written through run-as")
    version = shell(serial, f"dumpsys package {args.package} | grep -m1 versionCode").split()[0]
    print(f"{serial} (API {sdk}), {args.package} {version}, expect {args.expect}"
          + (", PROJECT_MEDIA allowed" if args.grant else ""), flush=True)
    if args.grant:
        # RunIntentActivity refuses script paths while the host lacks storage access (PathChecker).
        for op in ("PROJECT_MEDIA", "MANAGE_EXTERNAL_STORAGE"):
            shell(serial, f"appops set {args.package} {op} allow")
    elif int(sdk or 0) >= 30 and "allow" not in shell(serial, f"appops get {args.package} MANAGE_EXTERNAL_STORAGE"):
        sys.exit(f"{args.package} has no all files access; RunIntentActivity would refuse the probe paths")
    results = []
    try:
        for key in args.scenarios.upper():
            if key == "C" and not shell(serial, f"pm path {NODE_PLUGIN}"):
                line = f"C script + Node execution: SKIP {NODE_PLUGIN} is not installed"
            elif key in "ABC":
                line = run_pair(device, args, key)
            elif key == "D":
                line = run_timing(device, args)
            else:
                continue
            results.append(line)
            print(f"  {line}", flush=True)
            time.sleep(2)
    finally:
        device.run_as(f"rm -rf {PRIVATE_DIR}")
        if args.grant:
            shell(serial, f"appops set {args.package} PROJECT_MEDIA default")
    sys.exit(0 if all(": PASS" in line or ": SKIP" in line for line in results) else 1)


if __name__ == "__main__":
    main()
