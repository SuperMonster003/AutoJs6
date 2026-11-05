"""Reruns the Node bridge recording suite and the core/record kernel stereo check on a device (3-Slate Studio P1.2).

Usage: py -3.12 -I tools/record/device_recording_check.py -s SERIAL [--suite all|node|kernel] [--app APK] [--test APK]
       [--auto-consent] [--timeout 900]

Runs the instrumentation classes of docs/dev/runtime-node-recording-2026-10-17.md (NodeScreenRecordingDeviceTest with
RECORD_AUDIO granted, NodeScreenRecordingPermissionDeviceTest with it revoked) and RecordingKernelDeviceTest (stereo
playback AAC 48 kHz in MP4 / M4A, stereo WAV, maxDuration auto stop with onStop, capture() during a recording), then
prints one line per test (PASS / FAIL / SKIP and seconds) and the key numbers of the kernel check.

- Consent: by default the instrumentation gets manualConsent=true, so the person at the device taps "Start now" in
  every screen capture dialog (7 dialogs for --suite all, each within about 25 s of it appearing); the harness only
  waits for the dialog to close. --auto-consent lets the harness click the dialog itself: for emulators only.
- --app / --test install the host and androidTest APKs first (install -r -d -t). The Node runtime plugin must already
  be installed. Restoring the previous host build is left to the caller.
- The RECORD_AUDIO grant of the host is restored afterwards. Evidence files that the tests write into the host's
  external files directory during this run are removed after the key numbers are read.

zh-CN: 在设备上重跑 Node 桥接录制套件与 core/record 内核立体声检查 (3-Slate Studio P1.2). 运行 docs/dev/runtime-node-recording-2026-10-17.md
中的插桩类 (授予 RECORD_AUDIO 时跑 NodeScreenRecordingDeviceTest, 撤销后跑 NodeScreenRecordingPermissionDeviceTest) 以及 RecordingKernelDeviceTest
(MP4 / M4A 中 48 kHz 立体声播放 AAC, 立体声 WAV, maxDuration 自动停止与 onStop, 录制中的 capture()), 每个测试打印一行 (PASS / FAIL / SKIP 与秒数),
并打印内核检查的关键数值.
- 授权: 默认给插桩传 manualConsent=true, 每个录屏授权框都由设备旁的人点 "立即开始" (--suite all 共 7 次, 每次在弹出后约 25 s 内), 测试框架只等待它关闭.
  --auto-consent 让测试框架自己点击, 只用于模拟器.
- --app / --test 先安装宿主与 androidTest APK (install -r -d -t). Node 运行时插件须已安装. 恢复原先的宿主构建由调用方负责.
- 结束后恢复宿主的 RECORD_AUDIO 授予状态. 本次运行期间测试写进宿主外部文件目录的证据文件在读出关键数值后删除.
"""
import argparse
import json
import subprocess
import sys
import time

PACKAGE = "org.autojs.autojs6"
RUNNER = PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner"
NODE_PACKAGE = "io.github.supermonster003.autojs6.plugin.nodejs"
PERMISSION = "android.permission.RECORD_AUDIO"
FILES_DIR = "/sdcard/Android/data/" + PACKAGE + "/files"
KERNEL_EVIDENCE = "record-kernel-stereo.json"
NODE_CLASS = "org.autojs.autojs.engine.NodeScreenRecordingDeviceTest"
DENIED_CLASS = "org.autojs.autojs.engine.NodeScreenRecordingPermissionDeviceTest"
KERNEL_CLASS = "org.autojs.autojs.core.record.RecordingKernelDeviceTest"
CONSENTS = {NODE_CLASS: 5, DENIED_CLASS: 1, KERNEL_CLASS: 1}


def adb(serial, *args, timeout=120, check=False):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                            errors="replace", timeout=timeout)
    if check and result.returncode != 0:
        raise RuntimeError("adb %s failed: %s" % (" ".join(args[:2]), (result.stderr or result.stdout).strip()[:300]))
    return result.stdout


def shell(serial, command, timeout=120):
    return adb(serial, "shell", command, timeout=timeout)


def granted(serial):
    dump = shell(serial, "dumpsys package " + PACKAGE)
    for line in dump.splitlines():
        line = line.strip()
        if line.startswith(PERMISSION + ":") and "granted=" in line:
            return "granted=true" in line
    return False


def set_permission(serial, grant):
    shell(serial, "pm %s %s %s" % ("grant" if grant else "revoke", PACKAGE, PERMISSION))
    if granted(serial) != grant:
        raise RuntimeError("RECORD_AUDIO could not be %s" % ("granted" if grant else "revoked"))


def list_files(serial):
    return set(name for name in shell(serial, "ls " + FILES_DIR).split() if name.endswith(".json"))


def instrument(serial, classes, manual, timeout):
    """Streams am instrument -r and returns [(status, test, seconds, message)]."""
    command = ["adb", "-s", serial, "shell", "am", "instrument", "-w", "-r"]
    if manual:
        command += ["-e", "manualConsent", "true"]
    command += ["-e", "class", ",".join(classes), RUNNER]
    process = subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                               encoding="utf-8", errors="replace")
    results, fields, key, started = [], {}, None, {}
    deadline = time.monotonic() + timeout
    try:
        for raw in process.stdout:
            if time.monotonic() > deadline:
                raise TimeoutError("instrumentation exceeded %d s" % timeout)
            line = raw.rstrip("\r\n")
            if line.startswith("INSTRUMENTATION_STATUS: "):
                key, _, value = line[len("INSTRUMENTATION_STATUS: "):].partition("=")
                fields[key] = value
            elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
                code = int(line.split(":", 1)[1])
                name = "%s#%s" % (fields.get("class", "?").rsplit(".", 1)[-1], fields.get("test", "?"))
                if code == 1:
                    started[name] = time.monotonic()
                    print("RUN  %s" % name, flush=True)
                else:
                    seconds = time.monotonic() - started.get(name, time.monotonic())
                    status = "PASS" if code == 0 else "SKIP" if code in (-3, -4) else "FAIL"
                    stack = fields.get("stack", "").strip().splitlines()
                    message = stack[0][:300] if stack and status == "FAIL" else ""
                    results.append((status, name, seconds, message))
                    print("%s %s %.1f s%s" % (status, name, seconds, (" | " + message) if message else ""), flush=True)
                fields, key = {}, None
            elif line.startswith("INSTRUMENTATION_RESULT: ") or line.startswith("INSTRUMENTATION_CODE: "):
                if "shortMsg=" in line or "longMsg=" in line:
                    results.append(("FAIL", "instrumentation", 0.0, line[:300]))
                    print("FAIL instrumentation | %s" % line[:300], flush=True)
                key = None
            elif key is not None:
                fields[key] += "\n" + line
        process.wait(timeout=30)
    finally:
        if process.poll() is None:
            process.kill()
    if not results:
        results.append(("FAIL", "instrumentation", 0.0, "no test results (is %s installed?)" % RUNNER))
        print("FAIL instrumentation | no test results", flush=True)
    return results


def kernel_numbers(serial):
    text = shell(serial, "cat %s/%s" % (FILES_DIR, KERNEL_EVIDENCE))
    try:
        data = json.loads(text)
    except ValueError:
        print("FAIL kernel evidence | %s" % text.strip()[:200])
        return False
    screen, limited = data.get("screen", {}), data.get("maxDuration", {})
    capture = screen.get("capture", {})
    print("INFO kernel device | sdk=%s model=%s result=%s%s" % (data.get("sdk"), data.get("model"), data.get("result"),
          (" error=" + data["error"]) if "error" in data else ""))
    if screen:
        print("INFO kernel mp4 | channels=%s sampleRate=%s decodedChannels=%s peak660=%s/%s durationMs=%s capture=%sx%s fixture=%s"
              % (screen.get("channels"), screen.get("sampleRate"), screen.get("decodedChannels"), screen.get("peak660Left"),
                 screen.get("peak660Right"), screen.get("durationMs"), capture.get("width"), capture.get("height"),
                 capture.get("centerMatchesFixture")))
    if limited:
        print("INFO kernel maxDuration | reason=%s stoppedAfterMs=%s durationMs=%s"
              % (limited.get("reason"), limited.get("stoppedAfterMs"), limited.get("durationMs")))
    for name in ("m4a", "wav"):
        part = data.get(name)
        if part:
            print("INFO kernel %s | channels=%s sampleRate=%s peak660=%s/%s durationMs=%s size=%s"
                  % (name, part.get("channels"), part.get("sampleRate"), part.get("peak660Left"),
                     part.get("peak660Right"), part.get("durationMs"), part.get("sizeBytes")))
    return data.get("result") == "pass"


def main():
    parser = argparse.ArgumentParser(description="Node recording suite and core/record kernel stereo check.")
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--suite", choices=("all", "node", "kernel"), default="all")
    parser.add_argument("--app")
    parser.add_argument("--test")
    parser.add_argument("--auto-consent", action="store_true", help="the harness clicks consent (emulators only)")
    parser.add_argument("--timeout", type=int, default=900)
    args = parser.parse_args()
    serial = args.serial
    for apk in (args.app, args.test):
        if apk:
            out = adb(serial, "install", "-r", "-d", "-t", apk, timeout=300)
            print("%s install %s" % ("PASS" if "Success" in out else "FAIL", apk.replace("\\", "/").rsplit("/", 1)[-1]))
            if "Success" not in out:
                return 1
    packages = shell(serial, "pm list packages")
    for package in (PACKAGE, PACKAGE + ".test", NODE_PACKAGE):
        if "package:%s\n" % package not in packages.replace("\r", "") + "\n":
            print("FAIL package %s is not installed" % package)
            return 1
    version = [l.strip() for l in shell(serial, "dumpsys package " + PACKAGE).splitlines() if "versionCode=" in l][:1]
    print("INFO host %s" % (version[0].split()[0] if version else "?"))
    first = [c for c in (NODE_CLASS, KERNEL_CLASS) if args.suite in ("all", "node" if c == NODE_CLASS else "kernel")]
    manual = not args.auto_consent
    if manual:
        count = sum(CONSENTS[c] for c in first) + (CONSENTS[DENIED_CLASS] if args.suite in ("all", "node") else 0)
        print("WAITING tap 'Start now' on %s for each screen capture dialog (%d dialogs)" % (serial, count), flush=True)
    previous = granted(serial)
    before = list_files(serial)
    results = []
    try:
        set_permission(serial, True)
        results += instrument(serial, first, manual, args.timeout)
        if args.suite in ("all", "node"):
            set_permission(serial, False)
            results += instrument(serial, [DENIED_CLASS], manual, args.timeout)
    finally:
        try:
            set_permission(serial, previous)
            print("PASS restore RECORD_AUDIO granted=%s" % str(previous).lower())
        except Exception as error:
            print("FAIL restore RECORD_AUDIO | %s" % error)
        kernel_ok = kernel_numbers(serial) if KERNEL_CLASS in first else True
        created = sorted(list_files(serial) - before)
        for name in created:
            shell(serial, "rm -f '%s/%s'" % (FILES_DIR, name))
        print("INFO removed %d evidence files" % len(created))
    passed = sum(1 for r in results if r[0] == "PASS")
    failed = sum(1 for r in results if r[0] == "FAIL")
    print("%s summary | passed=%d failed=%d skipped=%d" % ("PASS" if failed == 0 and kernel_ok else "FAIL", passed, failed,
                                                          len(results) - passed - failed))
    return 0 if failed == 0 and kernel_ok else 1


if __name__ == "__main__":
    sys.exit(main())
