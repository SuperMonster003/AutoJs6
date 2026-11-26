"""Automatic screen capture requests after a refusal and the capturers in the screen capture notification on an emulator
(docs/issues/ROADMAP.md P23, D22 / D23, issue #601).

    py -3.12 -I tools/screen-capture/device_auto_request_check.py -s emulator-PORT [--package org.autojs.autojs6] [--verbose]

Steps (one Rhino probe, tools/screen-capture/auto_request_probe_rhino.js, run through RunIntentActivity):
  deny     run 1: captureScreen() requests screen capture automatically, the runner dismisses the system consent dialog
           with the back key (the user cancels it), captureScreen() throws the "denied" text of D22; the second
           captureScreen() of the same execution throws the same text at once (< 1 s) and no consent activity starts.
  again    run 2 of the same script (a new execution): its first captureScreen() asks again (a second consent activity),
           is dismissed the same way, and its second call fails at once again.
  explicit the runner allows PROJECT_MEDIA (the consent activity then answers at once without a dialog), the script calls
           requestScreenCapture() (true) and captures; then, after stopScreenCapture(), captureScreen() requests
           automatically again and captures (the granted explicit request forgot the refusal).
  notice   (D23) while the script holds the session, the host's notification 0xCF reads "Capturing for: auto_request.js";
           a second script that joins the session makes it "Capturing for: auto_request.js and others (2 in total)", and
           it reads the first text again once that script ended; the notification keeps FLAG_ONLY_ALERT_ONCE.

Only for emulators (the back key stands in for the user cancelling the dialog; on a phone the maintainer does that by
hand). Needs a debuggable host (the probes are written through run-as). The runner sets PROJECT_MEDIA, all files access
(RunIntentActivity refuses script paths without it) and POST_NOTIFICATIONS (API 33+) for the run and restores what it read
before; the probe directory is removed afterwards. Texts are expected in English (values/strings.xml): the emulator locale.
Output: one PASS / FAIL line per step with the key values; --verbose adds the probe lines.
"""

import argparse
import json
import pathlib
import re
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from device_shared_capture_check import Device, adb, appops_mode, shell  # noqa: E402

PRIVATE_DIR = "files/aj6-auto-request"
NOTIFICATION_ID = 0xCF
FLAG_ONLY_ALERT_ONCE = 0x08
DENIED = "Screen capture was denied, so this execution does not request it automatically again"
FAST_MS = 1000


def probe_source(config):
    return f"var CFG = {json.dumps(config)};\n" + (HERE / "auto_request_probe_rhino.js").read_text(encoding="utf-8")


def resumed_activity(serial):
    out = shell(serial, "dumpsys activity activities")
    for key in ("topResumedActivity", "mResumedActivity", "ResumedActivity"):
        for line in out.splitlines():
            if key in line:
                return line.strip()
    return ""


def dismiss_consent(serial, timeout=60):
    """Waits for the system consent activity to be resumed and cancels it with the back key; True when it was dismissed."""
    deadline = time.time() + timeout
    while time.time() < deadline:
        if "MediaProjectionPermissionActivity" in resumed_activity(serial):
            time.sleep(1)
            shell(serial, "input keyevent KEYCODE_BACK")
            end = time.time() + 10
            while time.time() < end:
                time.sleep(0.5)
                if "MediaProjectionPermissionActivity" not in resumed_activity(serial):
                    return True
            return False
        time.sleep(0.5)
    return False


def wait_line(device, since, label, prefix, timeout):
    """Probe lines of [label] once one starts with [prefix] or "end", or the timeout passed."""
    deadline = time.time() + timeout
    lines = []
    while time.time() < deadline:
        lines = device.probe_lines(since).get(label, [])
        if any(line.startswith(prefix) for line in lines) or "end" in lines:
            break
        time.sleep(0.5)
    return lines


def find(lines, prefix):
    return next((line for line in lines if line.startswith(prefix)), None)


def threw(line):
    """(ms, message) of an "<tag> threw ms=<ms> <message>" line, or None."""
    m = re.match(r"\S+ threw ms=(\d+) (.*)", line or "")
    return (int(m.group(1)), m.group(2)) if m else None


def notification(serial, package):
    """(text, flags) of the host's screen capture notification, or (None, None) while it is not posted."""
    out = shell(serial, "dumpsys notification --noredact")
    block = None
    for line in out.splitlines():
        if "NotificationRecord(" in line:
            if block is not None:
                break
            if f"pkg={package} " in line and f"id={NOTIFICATION_ID} " in line:
                block = [line]
        elif block is not None:
            block.append(line)
    if block is None:
        return None, None
    text = next((m.group(1) for m in (re.search(r"android\.text=\w+ \((.*)\)$", l.strip()) for l in block) if m), None)
    flags = next((int(m.group(1), 16) for m in (re.search(r"flags=0x([0-9a-f]+)", l) for l in block) if m), None)
    return text, flags


def wait_notification(serial, package, expected, timeout=15):
    deadline = time.time() + timeout
    text = flags = None
    while time.time() < deadline:
        text, flags = notification(serial, package)
        if text == expected:
            break
        time.sleep(0.5)
    return text, flags


def verdict(name, ok, detail):
    line = f"{name}: {'PASS' if ok else 'FAIL'} {detail}"
    print(f"  {line}", flush=True)
    return ok


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--timeout", type=int, default=90, help="seconds per probe step")
    parser.add_argument("--verbose", action="store_true")
    args = parser.parse_args()
    serial, package = args.serial, args.package
    device = Device(serial, package)
    sdk = int(shell(serial, "getprop ro.build.version.sdk") or 0)
    if not (shell(serial, "getprop ro.kernel.qemu") == "1" or serial.startswith("emulator-")):
        sys.exit("emulators only: on a phone the maintainer cancels the consent dialog by hand")
    if "DEBUGGABLE" not in shell(serial, f"dumpsys package {package} | grep -m1 pkgFlags").upper():
        sys.exit(f"{package} is not debuggable; the probes are written through run-as")
    version = shell(serial, f"dumpsys package {package} | grep -m1 versionCode").split()[0]
    print(f"{serial} (API {sdk}), {package} {version}", flush=True)

    restore = {op: appops_mode(serial, package, op) for op in ("PROJECT_MEDIA", "MANAGE_EXTERNAL_STORAGE")}
    notifications_granted = sdk >= 33 and "POST_NOTIFICATIONS: granted=true" not in shell(serial, f"dumpsys package {package} | grep POST_NOTIFICATIONS")
    results = []
    lines_seen = {}
    try:
        shell(serial, f"appops set {package} PROJECT_MEDIA default")
        shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE allow")
        if notifications_granted:
            shell(serial, f"pm grant {package} android.permission.POST_NOTIFICATIONS")
        device.run_as(f"rm -rf {PRIVATE_DIR} && mkdir -p {PRIVATE_DIR}")
        directory = f"{device.data_dir}/{PRIVATE_DIR}"
        config = {"dir": directory, "flagTimeoutMs": args.timeout * 1000}
        script = f"{PRIVATE_DIR}/auto_request.js"
        device.bring_to_front()
        since = device.now()
        time.sleep(1)

        # deny: run 1. zh-CN: 第一次运行.
        device.write(script, probe_source({**config, "label": "A1", "role": "denier", "full": False}))
        device.run(script)
        dismissed = dismiss_consent(serial, args.timeout)
        lines = wait_line(device, since, "A1", "end", args.timeout)
        lines_seen["A1"] = lines
        first, second = threw(find(lines, "first ")), threw(find(lines, "second "))
        consents = len(device.consents(since))
        results.append(verdict("deny", dismissed and first and DENIED in first[1] and second and DENIED in second[1] and second[0] < FAST_MS and consents == 1,
                               f"dismissed={dismissed} first={first and (first[0], DENIED in first[1])} second={second and (second[0], DENIED in second[1])} consents={consents}"))

        # again: run 2 of the same script, a new execution. zh-CN: 同一脚本的第二次运行, 新的一次执行.
        time.sleep(2)
        device.bring_to_front()
        device.write(script, probe_source({**config, "label": "A2", "role": "denier", "full": True}))
        device.run(script)
        dismissed = dismiss_consent(serial, args.timeout)
        lines = wait_line(device, since, "A2", "waiting go", args.timeout)
        first, second = threw(find(lines, "first ")), threw(find(lines, "second "))
        consents = len(device.consents(since))
        results.append(verdict("again", dismissed and first and DENIED in first[1] and second and DENIED in second[1] and second[0] < FAST_MS and consents == 2,
                               f"dismissed={dismissed} first={first and (first[0], DENIED in first[1])} second={second and (second[0], DENIED in second[1])} consents={consents}"))

        # explicit: PROJECT_MEDIA allowed, requestScreenCapture() and a capture. zh-CN: 允许 PROJECT_MEDIA 后显式申请并截图.
        shell(serial, f"appops set {package} PROJECT_MEDIA allow")
        device.run_as(f"touch {PRIVATE_DIR}/go")
        lines = wait_line(device, since, "A2", "waiting resume", args.timeout)
        request, capture = find(lines, "request "), find(lines, "capture ")
        explicit_ok = request == "request true" and bool(capture and capture.startswith("capture ok"))

        # notice: one capturer, a second one joining, back to one. zh-CN: 一个捕获者, 第二个加入, 再回到一个.
        single = "Capturing for: auto_request.js"
        both = "Capturing for: auto_request.js and others (2 in total)"
        text1, flags1 = wait_notification(serial, package, single)
        joiner = f"{PRIVATE_DIR}/joiner.js"
        device.write(joiner, probe_source({**config, "label": "B", "role": "joiner"}))
        device.run(joiner)
        b_lines = wait_line(device, since, "B", "waiting b-exit", args.timeout)
        lines_seen["B"] = b_lines
        joined = find(b_lines, "request ") == "request true" and bool((find(b_lines, "capture ") or "").startswith("capture ok"))
        text2, flags2 = wait_notification(serial, package, both)
        device.run_as(f"touch {PRIVATE_DIR}/b-exit")
        b_lines = wait_line(device, since, "B", "end", args.timeout)
        text3, flags3 = wait_notification(serial, package, single)
        consents_joined = len(device.consents(since))

        # explicit (continued): stopScreenCapture(), then captureScreen() requests automatically again. zh-CN: 停止后自动申请恢复.
        device.run_as(f"touch {PRIVATE_DIR}/resume")
        lines = wait_line(device, since, "A2", "waiting a-exit", args.timeout)
        resumed = find(lines, "resumed ")
        device.run_as(f"touch {PRIVATE_DIR}/a-exit")
        lines = wait_line(device, since, "A2", "end", args.timeout)
        lines_seen["A2"] = lines
        resumed_ok = bool(resumed and resumed.startswith("resumed ok"))
        results.append(verdict("explicit", explicit_ok and resumed_ok,
                               f"request={request} capture={(capture or '').split(' size=')[0]} resumed={(resumed or '').split(' size=')[0]}"))

        once = all(f is not None and f & FLAG_ONLY_ALERT_ONCE for f in (flags1, flags2, flags3))
        results.append(verdict("notice", joined and text1 == single and text2 == both and text3 == single and once,
                               f"joined={joined} one={text1!r} two={text2!r} back={text3!r} onlyAlertOnce={once} consents={consents_joined}"))

        crashes = device.crashes(since)
        results.append(verdict("crash", not crashes, f"{len(crashes)} {'; '.join(crashes)[:120]}"))
        if args.verbose:
            for label, probe in lines_seen.items():
                for line in probe:
                    print(f"    {label} {line}")
    finally:
        device.run_as(f"rm -rf {PRIVATE_DIR}")
        for op, mode in restore.items():
            shell(serial, f"appops set {package} {op} {mode}")
        if notifications_granted:
            shell(serial, f"pm revoke {package} android.permission.POST_NOTIFICATIONS")
    sys.exit(0 if results and all(results) else 1)


if __name__ == "__main__":
    main()
