"""Checks the microphone permission request of audio.record on a device (3-Slate Studio roadmap appendix D Q123 (b)).

Usage: py -3.12 -I tools/mediastudio/device_microphone_permission_check.py -s SERIAL --state DIR status
       py -3.12 -I tools/mediastudio/device_microphone_permission_check.py -s SERIAL --state DIR revoke
       py -3.12 -I tools/mediastudio/device_microphone_permission_check.py -s SERIAL --state DIR run --runtime rhino|node|bun --expect allow|deny|granted [--method video]
       py -3.12 -I tools/mediastudio/device_microphone_permission_check.py -s SERIAL --state DIR restore

- status: whether AutoJs6 (user 0) holds RECORD_AUDIO, with its permission flags.
- revoke: saves the state of RECORD_AUDIO into --state (once, so a second revoke keeps the original), revokes it and
  clears the user-set / user-fixed flags, so that Android shows its dialog again (revoking kills the host process).
- run: records 2 s from the microphone with audio.record (Rhino; or the Node.js facade autojs6:audio in a project that
  declares media and media.recording; or Bun's host.audio with the grants mediastudio.control and
  screen.record.microphone, set for the run and restored afterwards) with the host launcher activity in the foreground.
  Without the permission AutoJs6 shows the Android permission dialog, which the person running the check answers on the
  device: --expect allow (PASS when the recording is saved and the permission is granted afterwards), --expect deny
  (PASS when the call fails with PERMISSION_DENIED, the message points to Android settings and the permission stays
  denied); --expect granted runs with the permission already held (PASS when the recording is saved, no dialog).
  --method video (Rhino only, Q130 (a)) calls images.requestScreenCapture first (Android's screen capture dialog, also
  confirmed on the device) and records with video.record({audio: 'microphone'}); allow also needs an audio track.
- restore: puts RECORD_AUDIO and its user-set / user-fixed flags back as saved, deletes the recordings with their
  MediaStore rows and the pushed scripts.

Nothing here answers a dialog or taps the screen. Output: PASS / FAIL / INFO per check with the key values. Host APK
installs and their restore are left to the caller (for example the 3-Slate Studio plugin's device_samples_check.py).

zh-CN: 在设备上检查 audio.record 的麦克风权限申请 (3-Slate Studio 路线图附录 D Q123 (b)).

- status: AutoJs6 (用户 0) 是否持有 RECORD_AUDIO 及其权限标志.
- revoke: 把 RECORD_AUDIO 的状态存入 --state (只存一次, 第二次 revoke 保留原状态), 撤销该权限并清除 user-set / user-fixed 标志, 使
  Android 再次显示对话框 (撤销会结束宿主进程).
- run: 在宿主启动器活动位于前台时用 audio.record 录 2 秒麦克风 (Rhino; 或在声明 media 与 media.recording 的项目中用 Node.js 门面
  autojs6:audio; 或 Bun 的 host.audio, 授权 mediastudio.control 与 screen.record.microphone 只在本次运行时设置, 之后还原). 缺少权限时
  AutoJs6 弹出 Android 权限对话框, 由运行检查的人在设备上作答: --expect allow (录音已保存且之后已获得权限为 PASS), --expect deny
  (调用失败于 PERMISSION_DENIED, 消息指引到系统设置且权限仍未授予为 PASS); --expect granted 在已持有权限时运行 (录音已保存且无对话框为 PASS).
  --method video (仅 Rhino, Q130 (a)) 先调用 images.requestScreenCapture (Android 的屏幕捕获对话框, 同样在设备上确认), 再用
  video.record({audio: 'microphone'}) 录制; allow 还要求有音轨.
- restore: 按保存的状态还原 RECORD_AUDIO 及其 user-set / user-fixed 标志, 删除录音 (连同 MediaStore 记录) 与推送的脚本.

本脚本不回答任何对话框, 也不点按屏幕. 输出: 每项 PASS / FAIL / INFO 与关键数值. 宿主 APK 的安装与还原由调用方负责 (例如 3-Slate Studio
插件的 device_samples_check.py).
"""

import argparse
import json
import re
import sys
import time
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import device_mediastudio_check as base  # noqa: E402

PERMISSION = "android.permission.RECORD_AUDIO"
RESTORED_FLAGS = ("user-set", "user-fixed")
FLAG_NAMES = {"USER_SET": "user-set", "USER_FIXED": "user-fixed"}
RECORD_MILLIS = 2000
SETTINGS_HINT = "in Android settings"
STATE_FILE = "microphone-permission-state.json"

RHINO_JS = """
var OUT = "@@OUT@@", PATH = "@@PATH@@", MILLIS = @@MILLIS@@;
var r = {};
var started = Date.now();
try {
    var recording = audio.record(PATH, { overwrite: true });
    r.startedMillis = Date.now() - started;
    sleep(MILLIS);
    var result = recording.stop();
    r.ok = true;
    r.durationMillis = result.durationMillis;
    r.sizeBytes = result.sizeBytes;
} catch (e) {
    r.ok = false;
    r.code = e.code === undefined || e.code === null ? null : String(e.code);
    r.name = String(e.name);
    r.isMediaStudioError = e instanceof audio.MediaStudioError;
    r.message = String(e.message || e).slice(0, 400);
}
r.millis = Date.now() - started;
files.write(OUT, JSON.stringify(r));
"""

# video.record with microphone sound (Q130 (a)): the screen capture dialog first, then the microphone permission dialog.
# zh-CN: 带麦克风声音的 video.record (Q130 (a)): 先是屏幕捕获对话框, 然后是麦克风权限对话框.
RHINO_VIDEO_JS = """
var OUT = "@@OUT@@", PATH = "@@PATH@@", MILLIS = @@MILLIS@@;
var r = {};
try {
    r.capture = Boolean(images.requestScreenCapture());
} catch (e) {
    r.capture = false;
    r.captureError = String(e.message || e).slice(0, 200);
}
var started = Date.now();
try {
    var recording = video.record(PATH, { audio: 'microphone' });
    r.startedMillis = Date.now() - started;
    sleep(MILLIS);
    var result = recording.stop();
    r.ok = true;
    r.durationMillis = result.durationMillis;
    r.sizeBytes = result.sizeBytes;
    r.hasAudio = Boolean(result.audio);
} catch (e) {
    r.ok = false;
    r.code = e.code === undefined || e.code === null ? null : String(e.code);
    r.name = String(e.name);
    r.isMediaStudioError = e instanceof video.MediaStudioError;
    r.message = String(e.message || e).slice(0, 400);
}
r.millis = Date.now() - started;
files.write(OUT, JSON.stringify(r));
"""

RUNTIME_JS = """
const TOKEN = "@@TOKEN@@", PATH = "@@PATH@@", MILLIS = @@MILLIS@@;
let video = null, audio = null, images = null;
function out(name, value) { console.log("MSCHECK " + TOKEN + " " + name + " " + JSON.stringify(value)); }
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
async function main() {
@@PRELUDE@@
    const started = Date.now();
    try {
        const recording = await audio.record(PATH, { overwrite: true });
        const startedMillis = Date.now() - started;
        await pause(MILLIS);
        const result = await recording.stop();
        out("record", { ok: true, startedMillis, durationMillis: result.durationMillis, sizeBytes: result.sizeBytes, millis: Date.now() - started });
    } catch (e) {
        out("record", {
            ok: false,
            code: e && e.code !== undefined && e.code !== null ? String(e.code) : null,
            name: e && e.name ? String(e.name) : null,
            isMediaStudioError: Boolean(audio && audio.MediaStudioError && e instanceof audio.MediaStudioError),
            message: String((e && e.message) || e).slice(0, 400),
            millis: Date.now() - started,
        });
    }
}
"""


def permission_state(serial):
    """(granted, flags) of RECORD_AUDIO for user 0, from dumpsys package. zh-CN: 用户 0 的 RECORD_AUDIO (是否授予, 标志)."""
    dump = base.adb(serial, "shell", "dumpsys", "package", base.HOST, check=False)
    user0 = dump.split("    User 0:", 1)[1] if "    User 0:" in dump else dump
    user0 = re.split(r"\n    User \d+:", user0, maxsplit=1)[0]
    match = re.search(re.escape(PERMISSION) + r": granted=(true|false)(?:, flags=\[ ?([^\]]*)\])?", user0)
    if not match:
        return None, []
    flags = [flag.strip() for flag in (match.group(2) or "").split("|") if flag.strip()]
    return match.group(1) == "true", flags


def load_state(directory):
    path = Path(directory) / STATE_FILE
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else None


def cmd_status(args):
    granted, flags = permission_state(args.serial)
    base.report("INFO", "permission", f"granted {granted}, flags {flags}")


def cmd_revoke(args):
    directory = Path(args.state)
    directory.mkdir(parents=True, exist_ok=True)
    granted, flags = permission_state(args.serial)
    if load_state(directory) is None:
        existed = bool(base.adb(args.serial, "shell", f"[ -d '{base.REMOTE}' ] && echo yes", check=False))
        (directory / STATE_FILE).write_text(json.dumps({"granted": granted, "flags": flags, "remoteExisted": existed}), encoding="utf-8")
        base.report("INFO", "saved", f"granted {granted}, flags {flags}")
    base.adb(args.serial, "shell", "pm", "revoke", base.HOST, PERMISSION, check=False)
    base.adb(args.serial, "shell", "pm", "clear-permission-flags", base.HOST, PERMISSION, *RESTORED_FLAGS, check=False)
    now, now_flags = permission_state(args.serial)
    base.report("PASS" if now is False else "FAIL", "revoke", f"granted {now}, flags {now_flags}")


def run_rhino(serial, path, method):
    out = f"{base.REMOTE}/micperm-rhino.json"
    source = base.fill(RHINO_VIDEO_JS if method == "video" else RHINO_JS, OUT=out, PATH=path, MILLIS=RECORD_MILLIS)
    return base.run_script(serial, "micperm-rhino", source, timeout=240)


def run_runtime(serial, runtime, path):
    token = uuid.uuid4().hex[:8]
    body = base.fill(RUNTIME_JS, TOKEN=token, PATH=path, MILLIS=RECORD_MILLIS)
    if runtime == "node":
        project = {"name": "micperm-check", "type": "node", "main": "main.cjs",
                   "node": {"timeoutMs": 300000, "permissions": ["media", "media.recording"]}}
        files = {"project.json": json.dumps(project, indent=2), "main.cjs": body.replace("@@PRELUDE@@", base.NODE_PRELUDE) + base.NODE_TAIL}
        main = "main.cjs"
    else:
        files = {"micperm-check.js": '"bun";' + body.replace("@@PRELUDE@@", base.BUN_PRELUDE) + base.BUN_TAIL}
        main = "micperm-check.js"
    steps = base.run_runtime(serial, runtime, files, main, token, wait=240)
    if "fatal" in steps:
        base.report("FAIL", f"{runtime}.fatal", json.dumps(steps["fatal"])[:300])
    return steps.get("record")


def cmd_run(args):
    serial, runtime, expect, method = args.serial, args.runtime, args.expect, args.method
    if method == "video" and runtime != "rhino":
        base.report("FAIL", "precondition", "--method video runs on Rhino only")
        return
    granted, flags = permission_state(serial)
    base.report("INFO", "before", f"granted {granted}, flags {flags}")
    if expect == "granted" and not granted:
        base.report("FAIL", "precondition", "--expect granted needs RECORD_AUDIO granted")
        return
    if expect != "granted" and granted:
        base.report("FAIL", "precondition", "run revoke first")
        return
    if runtime != "rhino" and base.installed_version(serial, base.RUNTIMES[runtime]) is None:
        base.report("FAIL", f"{runtime}.runtime", "not installed")
        return
    extension = "mp4" if method == "video" else "m4a"
    path = f"{base.REMOTE}/micperm-{runtime}-{method}-{time.strftime('%Y%m%d%H%M%S')}.{extension}"
    base.adb(serial, "shell", "mkdir", "-p", base.REMOTE, check=False)
    if method == "video":
        print(f"WAIT {runtime}: confirm the screen capture dialog on {serial} first", flush=True)
    if expect != "granted":
        answer = "Allow (While using the app)" if expect == "allow" else "Deny (Don't allow)"
        print(f"WAIT {runtime}: answer the microphone permission dialog of AutoJs6 on {serial} with {answer}", flush=True)
    saved = None
    try:
        if runtime == "bun":
            saved = base.set_bun_grants(serial, {"mediastudio.control": "true", "screen.record.microphone": "true"})
            if saved is None:
                return
        result = run_rhino(serial, path, method) if runtime == "rhino" else run_runtime(serial, runtime, path)
    finally:
        if saved is not None:
            base.set_bun_grants(serial, saved)
    after, after_flags = permission_state(serial)
    if not result:
        base.report("FAIL", f"{runtime}.record", f"no answer from the script; permission now granted {after}")
        return
    if method == "video":
        base.report("PASS" if result.get("capture") else "FAIL", "rhino.video.capture",
                    "screen capture granted" if result.get("capture") else f"no capture session {result.get('captureError')}")
    detail = (f"ok {result.get('ok')}, code {result.get('code')}, startedMillis {result.get('startedMillis')}, "
              f"durationMillis {result.get('durationMillis')}, sizeBytes {result.get('sizeBytes')}, millis {result.get('millis')}, "
              f"granted after {after}, flags {after_flags}")
    if method == "video":
        detail += f", hasAudio {result.get('hasAudio')}"
    if expect in ("allow", "granted"):
        ok = bool(result.get("ok")) and (result.get("durationMillis") or 0) >= RECORD_MILLIS * 3 // 4 and after is True \
            and (method != "video" or result.get("hasAudio") is True)
    else:
        message = result.get("message") or ""
        ok = (not result.get("ok")) and result.get("code") == "PERMISSION_DENIED" and SETTINGS_HINT in message \
            and result.get("isMediaStudioError") is True and after is False
        detail += f", message {message[:240]!r}"
    base.report("PASS" if ok else "FAIL", f"{runtime}.{method}.{expect}", detail)


def cmd_restore(args):
    serial = args.serial
    state = load_state(args.state)
    if state is None:
        base.report("FAIL", "restore", f"no {STATE_FILE} in {args.state}")
        return
    base.adb(serial, "shell", "pm", "grant" if state["granted"] else "revoke", base.HOST, PERMISSION, check=False)
    keep = [FLAG_NAMES[flag] for flag in state["flags"] if flag in FLAG_NAMES]
    clear = [flag for flag in RESTORED_FLAGS if flag not in keep]
    if clear:
        base.adb(serial, "shell", "pm", "clear-permission-flags", base.HOST, PERMISSION, *clear, check=False)
    if keep:
        base.adb(serial, "shell", "pm", "set-permission-flags", base.HOST, PERMISSION, *keep, check=False)
    granted, flags = permission_state(serial)
    ok = granted == state["granted"] and sorted(flags) == sorted(state["flags"])
    base.report("PASS" if ok else "FAIL", "restore.permission", f"granted {granted}, flags {flags} (saved {state['granted']}, {state['flags']})")
    for prefix in ("/storage/emulated/0", "/sdcard"):
        base.adb(serial, "shell", "content", "delete", "--uri", "content://media/external/file",
                 "--where", f"\"_data LIKE '{prefix}{base.REMOTE[len('/sdcard'):]}/micperm-%'\"", check=False)
    if state.get("remoteExisted"):
        base.adb(serial, "shell", f"rm -rf '{base.REMOTE}'/micperm-* '{base.REMOTE}/node' '{base.REMOTE}/bun'", check=False)
    else:
        base.adb(serial, "shell", f"rm -rf '{base.REMOTE}'", check=False)
    left = base.adb(serial, "shell", f"ls '{base.REMOTE}' 2>/dev/null | grep micperm", check=False)
    base.report("PASS" if not left else "FAIL", "restore.files", left or "no micperm files left")
    (Path(args.state) / STATE_FILE).unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--state", required=True, help="a directory on the PC for the saved permission state")
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("status")
    commands.add_parser("revoke")
    run = commands.add_parser("run")
    run.add_argument("--runtime", choices=("rhino", "node", "bun"), default="rhino")
    run.add_argument("--expect", choices=("allow", "deny", "granted"), required=True)
    run.add_argument("--method", choices=("audio", "video"), default="audio",
                     help="video: Rhino video.record with microphone sound after images.requestScreenCapture (Q130 (a))")
    commands.add_parser("restore")
    args = parser.parse_args()
    {"status": cmd_status, "revoke": cmd_revoke, "run": cmd_run, "restore": cmd_restore}[args.command](args)
    return 1 if "FAIL" in base.results else 0


if __name__ == "__main__":
    sys.exit(main())
