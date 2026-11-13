"""Screen recording, asynchronous frames and an outside stop with the shared screen capture session on a device
(screen-capture roadmap P5.2, T5 / T7 / T8, D2 / D4; P7.3, T19).

    py -3.12 -I tools/screen-capture/device_capture_cases_check.py -s SERIAL [--scenarios R,Y,Y2,S,C] [--grant] [--verbose]

Scenarios (the second participant starts 3 s after the first one is ready; both are Rhino scripts; C has one participant):
  R   recording and capturing at once (T7, D4): the first script records the screen with video.record for 15 s and captures
      once a second meanwhile, the second captures 10 times 500 ms apart and also tries a video.record of its own. Passes
      with 1 consent, a saved recording, every capture of both taken (they read the frames of the recording), the second
      recording refused with a message naming the recorder ("runtime@...") and no session stopped.
  Y   an asynchronous session is exclusive (T8): the first script requests {isAsync: true} and counts its screen_capture
      events for 10 s, the second requests with the default options. Passes with 2 consents (the second gets a session of
      its own, D2), events before the second started, the asynchronous session stopped, every capture of the second taken
      and the reason "the current session is asynchronous" in the log of the session table.
  Y2  an asynchronous request does not join (T8): the first script captures 20 times, the second requests {isAsync: true}
      for 4 s. Passes with the second granted, at least 2 consents (with appendix B Q6 (a) the next capture of the first
      requests again and replaces the asynchronous session, so 3 are usual), every capture of the first taken and the reason
      "an asynchronous request (isAsync) does not share a session" in the log of the session table.
  S   a stop from outside (T5): both scripts capture once a second until a person stops the screen capture with the "stop"
      of the system notification or status bar (the runner says when); then each captures 5 times. Passes with 1 consent
      before the stop, both sessions seen stopped, every capture after the stop taken (the scripts request again by
      themselves, 1 or 2 more consents) and no failed capture.
  C   the frame slot around a recording (P7.3, T19): one script captures a still screen until the session holds a frame,
      then captures right before and right after video.record, and right before and right after stop() 3 s later. Passes
      with 1 consent, a saved recording, the slot void right after the start and right after the stop, both captures during
      the recording taken (they read the recording), and the capture after the stop answering a new frame of the session
      composed after stop() was called (not the frame cached before the recording).

Consents and host crashes are counted as in device_shared_capture_check.py. Needs a debuggable host (the probes and the
recordings live in its private files directory through run-as and are removed afterwards). --grant allows PROJECT_MEDIA and
MANAGE_EXTERNAL_STORAGE with appops so no dialog shows (emulators only, PROJECT_MEDIA reset to default afterwards); on a phone
the consent dialogs are confirmed by hand, or PROJECT_MEDIA is already allowed. Output: one PASS / FAIL line per scenario with
the key values; --verbose adds the probe lines and the lines of the session table.
"""

import argparse
import json
import pathlib
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from device_shared_capture_check import Device, adb, shell  # noqa: E402

PRIVATE_DIR = "files/aj6-capture-cases"
TABLE_TAG = "ScreenCaptureSessions"
SECOND_DELAY_S = 3
STOP_WAIT_MS = 600000


def source(config):
    return f"var CFG = {json.dumps(config)};\n" + (HERE / "cases_probe_rhino.js").read_text(encoding="utf-8")


def summary(lines):
    for line in lines:
        if line.startswith("summary "):
            body, _, first_fail = line[len("summary "):].partition(" firstFail=")
            values = dict(token.split("=", 1) for token in body.split())
            values["firstFail"] = first_fail
            return values
    return {}


def table_lines(device, since):
    out = adb(device.serial, "logcat", "-d", "-v", "tag", "-s", f"{TABLE_TAG}:*", "-T", since)
    return [line for line in out.splitlines() if TABLE_TAG in line]


def ready(lines, label, marker):
    return any(line.startswith(marker) for line in lines.get(label, []))


def run(device, args, key):
    first, second = f"{key.lower()}1", f"{key.lower()}2"
    base = f"{PRIVATE_DIR}/{key.lower()}"
    root = f"{device.data_dir}/{base}"
    device.run_as(f"rm -rf {base}")
    if key == "R":
        configs = ({"label": first, "mode": "record", "recordMs": 15000, "recordPath": f"{root}/rec1.mp4"},
                   {"label": second, "mode": "shots", "shots": 10, "intervalMs": 500, "tryRecord": True,
                    "recordPath": f"{root}/rec2.mp4"})
        marker = "recording"
    elif key == "Y":
        configs = ({"label": first, "mode": "async", "isAsync": True, "asyncMs": 10000},
                   {"label": second, "mode": "shots", "shots": 10, "intervalMs": 500})
        marker = "request true"
    elif key == "Y2":
        configs = ({"label": first, "mode": "shots", "shots": 20, "intervalMs": 500},
                   {"label": second, "mode": "async", "isAsync": True, "asyncMs": 4000})
        marker = "request true"
    elif key == "C":
        configs = ({"label": first, "mode": "cache", "recordMs": 3000, "recordPath": f"{root}/rec.mp4"},)
        marker = "recording"
    else:
        configs = ({"label": first, "mode": "stop", "waitMs": STOP_WAIT_MS, "after": 5},
                   {"label": second, "mode": "stop", "waitMs": STOP_WAIT_MS, "after": 5})
        marker = "request true"
    labels = [config["label"] for config in configs]
    for name, config in zip(("first", "second"), configs):
        device.write(f"{base}/{name}.js", source(config))

    device.bring_to_front()
    since = device.now()
    if not args.grant:
        print(f"  {key}: confirm the consent dialogs on the device (entire screen) unless PROJECT_MEDIA is allowed", flush=True)
    device.run(f"{base}/first.js")
    state = {"second": False, "told": False, "events": -1}
    timeout = args.timeout + (STOP_WAIT_MS // 1000 if key == "S" else 0)
    deadline = time.time() + timeout
    lines = {}
    rounds = 0
    while time.time() < deadline:
        time.sleep(1)
        rounds += 1
        lines = device.probe_lines(since)
        if not state["second"] and len(configs) > 1 and ready(lines, first, marker):
            state["second"] = True
            time.sleep(SECOND_DELAY_S)
            lines = device.probe_lines(since)
            # The events of the asynchronous session before the second participant starts.
            counts = [int(l.split()[1]) for l in lines.get(first, []) if l.startswith("events ")]
            state["events"] = counts[-1] if counts else 0
            device.run(f"{base}/second.js")
        if key == "S" and not state["told"] and ready(lines, second, "capturer 1"):
            state["told"] = True
            print("  S: both scripts share the session now; stop the screen capture with the system notification or "
                  f"status bar \"stop\" within {STOP_WAIT_MS // 60000} minutes", flush=True)
        if all("end" in lines.get(label, []) for label in labels):
            break
        if rounds % 5 == 0 and device.crashes(since):
            time.sleep(2)
            lines = device.probe_lines(since)
            break
    timed_out = not all("end" in lines.get(label, []) for label in labels)
    if timed_out:
        shell(device.serial, f"am force-stop {device.package}")
    consents, crashes, table = device.consents(since), device.crashes(since), table_lines(device, since)
    device.run_as(f"rm -rf {base}")
    if args.verbose:
        for label in labels:
            for line in lines.get(label, []):
                print(f"      {label} {line}")
        for line in table:
            print(f"      {line[:200]}")
    line = evaluate(key, lines, first, second, consents, crashes, table, state)
    return line + ("; timed out, host force-stopped" if timed_out else "")


def evaluate(key, lines, first, second, consents, crashes, table, state):
    one, two = summary(lines.get(first, [])), summary(lines.get(second, []))
    num = lambda values, name: int(values.get(name, -1))  # noqa: E731
    checks = []
    if key == "R":
        refused = next((l[len("record-refused "):] for l in lines.get(second, []) if l.startswith("record-refused ")), "")
        checks += [("consent 1", len(consents) == 1), ("recorded", num(one, "recorded") > 0),
                   ("recorder captures", num(one, "ok") >= 5 and num(one, "fail") == 0),
                   ("second captures 10/10", num(two, "ok") == 10 and num(two, "fail") == 0),
                   ("second recording refused naming the recorder", "runtime@" in refused),
                   ("no session stopped", num(one, "stops") == 0 and num(two, "stops") == 0)]
        detail = f"consent {len(consents)}, recorded {one.get('recorded')} bytes, r1 ok {one.get('ok')} fail {one.get('fail')}, " \
                 f"r2 ok {two.get('ok')} fail {two.get('fail')}, refused \"{refused[:90]}\""
    elif key == "C":
        cache = next((l[len("cache "):] for l in lines.get(first, []) if l.startswith("cache ")), "")
        values = dict(token.split("=", 1) for token in cache.split() if "=" in token)
        flag = lambda name: values.get(name) == "true"  # noqa: E731
        checks += [("consent 1", len(consents) == 1), ("recorded", num(one, "recorded") > 0),
                   ("slot held a frame before the recording", flag("heldBefore")),
                   ("slot void at the start", flag("voidAtStart")),
                   ("captures during the recording 2/2", values.get("recordedShots") == "2"),
                   ("slot void at the stop", flag("voidAtStop")),
                   ("new frame after the stop", flag("newFrameAfterStop")),
                   ("composed after stop() was called", flag("composedAfterStop")),
                   ("no failed capture", num(one, "fail") == 0)]
        detail = f"consent {len(consents)}, recorded {one.get('recorded')} bytes, held {values.get('heldBefore')}, void at start " \
                 f"{values.get('voidAtStart')} / stop {values.get('voidAtStop')}, recording shots {values.get('recordedShots')}, " \
                 f"new frame after stop {values.get('newFrameAfterStop')} (composed after stop {values.get('composedAfterStop')}, " \
                 f"age {values.get('afterStopAgeMs')} ms, sequence {values.get('sequence')}), fail {one.get('fail')}"
    elif key == "Y":
        reason = any("asynchronous (isAsync) and is not shared" in l for l in table)
        checks += [("consent 2", len(consents) == 2), ("events before the second", state["events"] > 0),
                   ("asynchronous session stopped", num(one, "stops") >= 1),
                   ("second captures 10/10", num(two, "ok") == 10 and num(two, "fail") == 0), ("reason logged", reason)]
        detail = f"consent {len(consents)}, events {state['events']} before / {one.get('events')} in all, y1 stops " \
                 f"{one.get('stops')}, y2 ok {two.get('ok')} fail {two.get('fail')}, reason {'yes' if reason else 'no'}"
    elif key == "Y2":
        reason = any("an asynchronous request (isAsync) does not share a session" in l for l in table)
        granted = any(l.startswith("request true") for l in lines.get(second, []))
        checks += [("consent >= 2", len(consents) >= 2), ("asynchronous request granted", granted),
                   ("first captures 20/20", num(one, "ok") == 20 and num(one, "fail") == 0), ("reason logged", reason)]
        detail = f"consent {len(consents)}, y1 ok {one.get('ok')} fail {one.get('fail')} stops {one.get('stops')}, y2 granted " \
                 f"{'yes' if granted else 'no'} events {two.get('events')} stops {two.get('stops')}, reason {'yes' if reason else 'no'}"
    else:
        checks += [("consent 2 or 3", len(consents) in (2, 3)),
                   ("both stopped", num(one, "stops") >= 1 and num(two, "stops") >= 1),
                   ("captures after the stop 5/5", num(one, "after") == 5 and num(two, "after") == 5),
                   ("no failed capture", num(one, "fail") == 0 and num(two, "fail") == 0)]
        detail = f"consent {len(consents)}, s1 before {one.get('before')} after {one.get('after')} stops {one.get('stops')}, " \
                 f"s2 before {two.get('before')} after {two.get('after')} stops {two.get('stops')}, fail {one.get('fail')} / {two.get('fail')}"
    checks.append(("no host crash", not crashes))
    failed = [name for name, ok in checks if not ok]
    first_fail = one.get("firstFail") or two.get("firstFail")
    status = "FAIL" if failed else "PASS"
    return f"  {key}: {status} {detail}" + (f"; crash {crashes[0]}" if crashes else "") + \
        (f"; failed: {', '.join(failed)}" if failed else "") + (f"; first fail {first_fail[:80]}" if failed and first_fail else "")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--scenarios", default="R,Y,Y2", help="comma separated, from R, Y, Y2, S, C (S needs a person)")
    parser.add_argument("--grant", action="store_true")
    parser.add_argument("--timeout", type=int, default=120, help="seconds per scenario (S adds 10 minutes)")
    parser.add_argument("--verbose", action="store_true")
    args = parser.parse_args()
    device = Device(args.serial, args.package)
    sdk = shell(args.serial, "getprop ro.build.version.sdk")
    print(f"{args.serial} (API {sdk})", flush=True)
    if args.grant:
        for op in ("PROJECT_MEDIA", "MANAGE_EXTERNAL_STORAGE"):
            shell(args.serial, f"appops set {args.package} {op} allow")
    results = []
    try:
        for key in [k.strip().upper() for k in args.scenarios.split(",") if k.strip()]:
            if key not in ("R", "Y", "Y2", "S", "C"):
                raise SystemExit(f"unknown scenario {key}")
            line = run(device, args, key)
            print(line, flush=True)
            results.append(line)
    finally:
        device.run_as(f"rm -rf {PRIVATE_DIR}")
        if args.grant:
            shell(args.serial, f"appops set {args.package} PROJECT_MEDIA default")
    sys.exit(0 if results and all(": PASS " in r for r in results) else 1)


if __name__ == "__main__":
    main()
