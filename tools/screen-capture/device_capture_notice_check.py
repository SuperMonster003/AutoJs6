"""Notices and sharing state of the shared screen capture session on a device: a script and a Node execution whose options
do not match (screen-capture roadmap P4.2 / P4.4, appendix B Q9 (a)).

    py -3.12 -I tools/screen-capture/device_capture_notice_check.py -s SERIAL [--grant] [--locale zh-CN] [--scenarios EF]
        [--verbose]

Scenarios (the first participant captures 30 times 500 ms apart, the second starts 3 s after the first got consent and
captures 10 times):
  E  a Rhino script requests screen capture with the default options, then a Node execution requests orientation
     "landscape". The Node request does not match the session (D2), so it creates a session of its own: the console of the
     Node execution shows the reason (Q9 (a)) and the console of the script shows that its session was replaced. The next
     captureScreen of the script requests again with the default options and joins the landscape session (Q1 / Q2 / Q7 (a)).
  F  the roles swapped: a Node execution holds a default session and a script requests "landscape"; the script's console shows
     the reason and the console of the Node execution shows the replaced notice (Q9 (a)); the Node probe requests again after
     its next capture is refused and joins the script's session.

A scenario passes with 2 consents (two sessions; counted like device_shared_capture_check.py), the separate-session notice
and the replaced notice each exactly once among the console lines (the English lines of the logcat tag ScreenCaptureSessions
are not counted), both participants reporting images.getScreenCaptureOptions() with shared true and participants 2 at some
point (the Rhino probe also checks that the bean property shared is a boolean), no failed Rhino capture, at most one refused
Node capture per re-request and no host crash. The notices are expected in the language of the host: English by default,
--locale zh-CN sets the app locale with `cmd locale set-app-locales` (API 33+) for the run and expects the simplified Chinese
resources. Needs AutoJs6-Plugin-NodeJs-Runtime on the device and a debuggable host (probes go through run-as); --grant allows
PROJECT_MEDIA with appops (emulators only), on a phone the consent dialogs are confirmed by hand. Output: one PASS / FAIL line
per scenario with the key values; --verbose adds the probe and notice lines.
"""

import argparse
import pathlib
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from device_shared_capture_check import Device, NODE_PLUGIN, adb, shell  # noqa: E402

PRIVATE_DIR = "files/aj6-capture-notice"
FIRST_SHOTS, SECOND_SHOTS, INTERVAL_MS, SECOND_DELAY_S = 30, 10, 500, 3
TABLE_TAG = "ScreenCaptureSessions"

# The texts of values/strings.xml and values-zh/strings.xml for an orientation request "landscape" against an "auto" session.
TEXTS = {
    "en": ("Another screen capture session is created and the current one will stop: orientation landscape differs from auto of the current session",
           "The screen capture session was replaced by a newer request, the next capture requests screen capture again"),
    "zh-CN": ("另建屏幕捕获会话, 当前会话将被停止: 方向 landscape 与当前会话的 auto 不同",
              "屏幕捕获会话已被新的申请替换, 下次截图时将重新申请"),
}


def rhino_source(config):
    import json
    return f"var CFG = {json.dumps(config)};\n" + (HERE / "notice_probe_rhino.js").read_text(encoding="utf-8")


def node_files(config):
    import json
    main = '"nodejs";\n' + f"const CFG = {json.dumps(config)};\n" + (HERE / "notice_probe_node.js").read_text(encoding="utf-8")
    project = {"name": "aj6-capture-notice-node", "type": "node", "main": "main.js",
               "node": {"backend": "embedded", "timeoutMs": 300000, "permissions": ["image", "screen_capture"]}}
    return main, json.dumps(project, indent=2)


def config(label, shots, orientation=None):
    value = {"label": label, "shots": shots, "intervalMs": INTERVAL_MS, "consentTimeoutMs": 120000}
    if orientation:
        value["orientation"] = orientation
    return value


def console_lines(device, since, texts):
    """Lines of the log holding one of [texts], except those of the session table (its English logcat lines)."""
    out = adb(device.serial, "logcat", "-d", "-v", "tag", "-T", since)
    found = []
    for line in out.splitlines():
        tag = line.split(":", 1)[0].split("/", 1)[-1].strip()
        if tag != TABLE_TAG and any(text in line for text in texts):
            found.append(line)
    return found


def wait_for(device, since, labels, timeout, on_lines):
    deadline = time.time() + timeout
    lines = {}
    rounds = 0
    while time.time() < deadline:
        time.sleep(1)
        rounds += 1
        lines = device.probe_lines(since)
        on_lines(lines)
        if all("end" in lines.get(label, []) for label in labels):
            break
        if rounds % 5 == 0 and device.crashes(since):
            time.sleep(2)
            lines = device.probe_lines(since)
            break
    return lines


def run(device, args, key, texts):
    first, second = f"{key.lower()}1", f"{key.lower()}2"
    base = f"{PRIVATE_DIR}/{key.lower()}"
    device.run_as(f"rm -rf {base}")
    script_first = key == "E"
    script_label, node_label = (first, second) if script_first else (second, first)
    device.write(f"{base}/probe.js", rhino_source(config(script_label, FIRST_SHOTS if script_first else SECOND_SHOTS,
                                                         None if script_first else "landscape")))
    main, project = node_files(config(node_label, SECOND_SHOTS if script_first else FIRST_SHOTS,
                                      "landscape" if script_first else None))
    device.write(f"{base}/node/main.js", main)
    device.write(f"{base}/node/project.json", project)
    script_path, node_path = f"{base}/probe.js", f"{base}/node/main.js"

    device.bring_to_front()
    since = device.now()
    if not args.grant:
        print(f"  {key}: confirm 2 consent dialogs on the device (entire screen)", flush=True)
    device.run(script_path if script_first else node_path)
    started = {"second": False}

    def start_second(lines):
        if started["second"]:
            return
        if any(l.startswith("request true") for l in lines.get(first, [])):
            started["second"] = True
            time.sleep(SECOND_DELAY_S)
            device.run(node_path if script_first else script_path)

    lines = wait_for(device, since, [first, second], args.timeout, start_second)
    timed_out = not all("end" in lines.get(label, []) for label in (first, second))
    if timed_out:
        shell(device.serial, f"am force-stop {device.package}")
    consents, crashes = device.consents(since), device.crashes(since)
    separate, replaced = (console_lines(device, since, [text]) for text in texts)
    device.run_as(f"rm -rf {base}")
    if args.verbose:
        for label in (first, second):
            for line in lines.get(label, []):
                print(f"      {label} {line}")
        for line in separate + replaced:
            print(f"      console {line[:200]}")
    return evaluate(key, lines, script_label, node_label, consents, crashes, separate, replaced, timed_out)


def evaluate(key, lines, script_label, node_label, consents, crashes, separate, replaced, timed_out):
    def summary(label):
        for line in lines.get(label, []):
            if line.startswith("summary "):
                return dict(token.split("=", 1) for token in line[len("summary "):].split())
        return None

    def joined(label):
        return any(l.startswith("options ") and "shared=true" in l and "participants=2" in l for l in lines.get(label, []))

    script, node = summary(script_label), summary(node_label)
    errors = [f"{label} {l}" for label in (script_label, node_label) for l in lines.get(label, []) if l.startswith("error ")]
    bean = all("sharedType=boolean" in l for l in lines.get(script_label, []) if l.startswith("options ") and "null" not in l)
    problems = []
    if script is None or node is None:
        problems.append("no summary from " + ", ".join(l for l, v in ((script_label, script), (node_label, node)) if v is None))
    else:
        if int(script["fail"]) != 0:
            problems.append(f"script fail {script['fail']}")
        if int(node["fail"]) > int(node["rerequests"]):
            problems.append(f"node fail {node['fail']} > rerequests {node['rerequests']}")
    if len(consents) != 2:
        problems.append(f"consent {len(consents)}")
    if len(separate) != 1 or len(replaced) != 1:
        problems.append(f"notices separate {len(separate)} replaced {len(replaced)}")
    for label in (script_label, node_label):
        if not joined(label):
            problems.append(f"{label} never shared with 2 participants")
    if not bean:
        problems.append("Rhino options.shared is not a boolean")
    if crashes:
        problems.append(f"host crashed: {crashes[0]}")
    if timed_out:
        problems.append("timed out, host force-stopped")
    problems += errors[:1]
    names = {"E": "script, then Node landscape", "F": "Node, then script landscape"}
    shots = (f"script ok {script['ok'] if script else '-'}, node ok {node['ok'] if node else '-'}"
             f" (rerequests {node['rerequests'] if node else '-'})")
    head = f"{key} {names[key]}: {'PASS' if not problems else 'FAIL'} consent {len(consents)}, notices {len(separate)} + {len(replaced)}, {shots}"
    return head + ("" if not problems else "; " + "; ".join(problems))


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--scenarios", default="EF")
    parser.add_argument("--locale", choices=sorted(TEXTS), default="en")
    parser.add_argument("--grant", action="store_true")
    parser.add_argument("--timeout", type=int, default=240, help="seconds per scenario")
    parser.add_argument("--verbose", action="store_true")
    args = parser.parse_args()

    serial = args.serial
    device = Device(serial, args.package)
    sdk = int(shell(serial, "getprop ro.build.version.sdk") or 0)
    emulator = shell(serial, "getprop ro.kernel.qemu") == "1" or serial.startswith("emulator-")
    if args.grant and not emulator:
        sys.exit("--grant is for emulators; confirm the consent dialogs on a phone instead")
    if "DEBUGGABLE" not in shell(serial, f"dumpsys package {args.package} | grep -m1 pkgFlags").upper():
        sys.exit(f"{args.package} is not debuggable; the probes are written through run-as")
    if not shell(serial, f"pm path {NODE_PLUGIN}"):
        sys.exit(f"{NODE_PLUGIN} is not installed")
    if args.locale != "en" and sdk < 33:
        sys.exit("--locale needs API 33+ (cmd locale set-app-locales)")
    version = shell(serial, f"dumpsys package {args.package} | grep -m1 versionCode").split()[0]
    print(f"{serial} (API {sdk}), {args.package} {version}, locale {args.locale}" + (", PROJECT_MEDIA allowed" if args.grant else ""), flush=True)
    if args.grant:
        for op in ("PROJECT_MEDIA", "MANAGE_EXTERNAL_STORAGE"):
            shell(serial, f"appops set {args.package} {op} allow")
    if args.locale != "en":
        shell(serial, f"am force-stop {args.package}")
        shell(serial, f"cmd locale set-app-locales {args.package} --locales {args.locale}")
    results = []
    try:
        for key in args.scenarios.upper():
            if key not in "EF":
                continue
            line = run(device, args, key, TEXTS[args.locale])
            results.append(line)
            print(f"  {line}", flush=True)
            time.sleep(2)
    finally:
        device.run_as(f"rm -rf {PRIVATE_DIR}")
        if args.locale != "en":
            shell(serial, f"cmd locale set-app-locales {args.package} --locales \"\"")
        if args.grant:
            shell(serial, f"appops set {args.package} PROJECT_MEDIA default")
    sys.exit(0 if results and all(": PASS" in line for line in results) else 1)


if __name__ == "__main__":
    main()
