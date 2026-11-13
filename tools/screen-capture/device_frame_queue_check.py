"""How the ImageReader of the capture session queues frames while nobody captures (screen-capture roadmap P7.1, Q16).

    py -3.12 -I tools/screen-capture/device_frame_queue_check.py -s SERIAL [--grant | --appops-allow] [--ui flowing,still]
        [--gaps 0,33,100,300,1000] [--samples 30] [--verbose]

The probe (frame_queue_probe_rhino.js) shows a spinning progress bar ("flowing", the display keeps producing frames) or a
still text ("still"), takes a few captures, then reads the ImageReader and the onImageAvailable counter of the
ScreenCapturer through reflection and, per gap, drains the reader and calls acquireLatestImage (non-blocking) --samples
times that gap apart while the host captures nothing. Per gap it prints the hits, the callbacks per sample, the age of
the image it got (now - Image.getTimestamp()), the gap between consecutive image timestamps and the time of the call.

Verdict (flowing only), the assumption of P7.1 (Q16 a): once a frame is queued, later frames replace the queued buffer
without another onImageAvailable, so a non-blocking acquireLatestImage answers the newest frame at once. It holds when
for every gap >= 100 ms at least 90 % of the calls got an image, the median age is below 50 ms (a queue that kept the
first frame would age with the gap) and there was at most 1.5 callbacks per call although more frames than that were
produced in the gap. The still screen is printed for reference (a still display produces no frames, so hits stay low).

--grant allows PROJECT_MEDIA with appops (emulators only, reset to default afterwards) and MANAGE_EXTERNAL_STORAGE;
--appops-allow reads the PROJECT_MEDIA mode, allows it and restores the mode it read (D8 / T25). Only PROJECT_MEDIA is
touched on a phone. The probe runs from the private files directory of a debuggable host through run-as and is removed
afterwards.
"""

import argparse
import json
import pathlib
import re
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from device_shared_capture_check import Device, appops_mode, shell, wait_for  # noqa: E402

PRIVATE_DIR = "files/aj6-frame-queue"
LONG_GAP_MS = 100
MAX_AGE_MS = 50
MIN_HIT_RATE = 0.9
MAX_CALLBACKS_PER_SAMPLE = 1.5


def parse_gap(line):
    head, _, rest = line.partition(" ")
    values = dict(token.split("=", 1) for token in rest.split() if "=" in token)
    values["gap"] = int(rest.split()[0])
    return {k: float(v) if re.match(r"^-?[\d.]+$", str(v)) else v for k, v in values.items()}


def run_ui(device, args, ui):
    base = f"{PRIVATE_DIR}/{ui}"
    device.run_as(f"rm -rf {base}")
    config = {"label": ui, "ui": ui, "gaps": args.gaps, "samples": args.samples, "longSamples": max(5, args.samples // 3),
              "warmup": 5, "settleMs": 1000}
    device.write(f"{base}/probe.js", '"ui";\n' + f"var CFG = {json.dumps(config)};\n"
                 + (HERE / "frame_queue_probe_rhino.js").read_text(encoding="utf-8"))
    device.bring_to_front()
    since = device.now()
    device.run(f"{base}/probe.js")
    lines = wait_for(device, since, [ui], args.timeout).get(ui, [])
    if "end" not in lines:
        shell(device.serial, f"am force-stop {device.package}")
    device.run_as(f"rm -rf {base}")
    crashes = device.crashes(since)
    if args.verbose:
        for line in lines:
            print(f"      {ui} {line[:220]}")
    errors = [l for l in lines if l.startswith("error ")]
    gaps = [parse_gap(l) for l in lines if l.startswith("gap ")]
    display = next((l[len("display "):] for l in lines if l.startswith("display ")), "?")
    if errors or not gaps or crashes:
        reason = errors[0] if errors else (f"host crashed: {crashes[0]}" if crashes else "no gap lines")
        return f"{ui}: FAIL {reason}", False
    # The shortest median gap between image timestamps bounds the frame interval from above (a slow emulator draws far below
    # the refresh rate), so gap / frame_ms is a lower bound of the frames produced in a gap.
    frame_ms = min((g["stampGapP50"] for g in gaps if g["stampGapP50"] > 0), default=None)
    parts = []
    for g in gaps:
        produced = g["gap"] / frame_ms if frame_ms and g["gap"] else None
        parts.append(f"gap {g['gap']}: hits {int(g['hits'])}/{int(g['samples'])}, cb/call {g['callbacksPerSample']:.1f}"
                     + (f" (frames ~{produced:.1f})" if produced else "")
                     + f", age p50 {g['ageP50']:.1f} max {g['ageMax']:.1f}, stamp gap {g['stampGapP50']:.1f}, "
                     f"call p50 {g['costP50']:.2f} max {g['costMax']:.2f} ms")
    after = next((l for l in lines if l.startswith("after ")), "after ?")
    head = f"{ui} ({display}; frame interval {frame_ms:.1f} ms; {after})" if frame_ms else f"{ui} ({display}; {after})"
    if ui != "flowing":
        return f"{head}: INFO " + "; ".join(parts), True
    failures = []
    for g in gaps:
        if g["gap"] < LONG_GAP_MS:
            continue
        if g["hits"] < MIN_HIT_RATE * g["samples"]:
            failures.append(f"gap {g['gap']} hits {int(g['hits'])}/{int(g['samples'])}")
        if g["ageP50"] < 0 or g["ageP50"] >= MAX_AGE_MS:
            failures.append(f"gap {g['gap']} age p50 {g['ageP50']:.1f} ms")
        produced = g["gap"] / frame_ms if frame_ms else 0
        if g["callbacksPerSample"] > MAX_CALLBACKS_PER_SAMPLE and produced > MAX_CALLBACKS_PER_SAMPLE:
            failures.append(f"gap {g['gap']} {g['callbacksPerSample']:.1f} callbacks per call")
    if "after true" not in after:
        failures.append("no capture after the probe")
    verdict = "PASS assumption holds" if not failures else "FAIL " + ", ".join(failures)
    return f"{head}: {verdict}; " + "; ".join(parts), not failures


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--ui", default="flowing,still")
    parser.add_argument("--gaps", default="0,33,100,300,1000")
    parser.add_argument("--samples", type=int, default=30)
    parser.add_argument("--grant", action="store_true")
    parser.add_argument("--appops-allow", action="store_true")
    parser.add_argument("--timeout", type=int, default=180)
    parser.add_argument("--verbose", action="store_true")
    args = parser.parse_args()
    args.gaps = [int(g) for g in args.gaps.split(",") if g.strip()]
    serial = args.serial
    device = Device(serial, args.package)
    emulator = shell(serial, "getprop ro.kernel.qemu") == "1" or serial.startswith("emulator-")
    if args.grant and not emulator:
        sys.exit("--grant is for emulators; use --appops-allow on a phone")
    if "DEBUGGABLE" not in shell(serial, f"dumpsys package {args.package} | grep -m1 pkgFlags").upper():
        sys.exit(f"{args.package} is not debuggable; the probe is written through run-as")
    version = shell(serial, f"dumpsys package {args.package} | grep -m1 versionCode").split()[0]
    sdk = shell(serial, "getprop ro.build.version.sdk")
    print(f"{serial} (API {sdk}), {args.package} {version}", flush=True)
    restore = None
    results = []
    try:
        if args.grant:
            for op in ("PROJECT_MEDIA", "MANAGE_EXTERNAL_STORAGE"):
                shell(serial, f"appops set {args.package} {op} allow")
        elif args.appops_allow:
            original = appops_mode(serial, args.package)
            if original != "allow":
                restore = original
                shell(serial, f"appops set {args.package} PROJECT_MEDIA allow")
                print(f"  PROJECT_MEDIA {original} -> {appops_mode(serial, args.package)}", flush=True)
        for ui in [u.strip() for u in args.ui.split(",") if u.strip()]:
            line, ok = run_ui(device, args, ui)
            results.append(ok)
            print(f"  {line}", flush=True)
            time.sleep(2)
    finally:
        device.run_as(f"rm -rf {PRIVATE_DIR}")
        if args.grant:
            shell(serial, f"appops set {args.package} PROJECT_MEDIA default")
        if restore is not None:
            shell(serial, f"appops set {args.package} PROJECT_MEDIA {restore}")
            print(f"  PROJECT_MEDIA restored to {appops_mode(serial, args.package)}", flush=True)
    sys.exit(0 if all(results) else 1)


if __name__ == "__main__":
    main()
