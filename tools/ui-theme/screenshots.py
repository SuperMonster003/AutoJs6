"""Screenshot regression of the host pages (docs/ui-theme/ROADMAP.md P0.5, T13).

`capture` puts one device (an emulator started by the caller, for example with avd.sh) into a fixed state, runs
`org.autojs.autojs.ui.theme.UiThemeScreenshotDeviceTest` once per style x language x mode with the pages of
`tools/ui-theme/pages.json`, pulls the pictures into `<out>/<style>/<language>/<mode>/<page>.png` and writes
`<out>/manifest.json` (device, rendering, APKs, page results) and `<out>/SHA256SUMS`. By default a picture is the window
buffer of the page (PixelCopy, before composition); --capture screen takes the whole display instead (UiAutomation, with the
status bar in demo mode), for separate windows such as dialogs or when the system bars matter. Either way the test has the
window draw a frame again before each capture (otherwise a capture now and then gets a stale buffer scaled to the window, and
every edge of the page differs by a few levels), so both reach 0 differences between runs. The device state is put back
afterwards: animations, font scale, stay awake, time zone, Wi-Fi / mobile data, status bar demo mode, hidden error
dialogs (the emulator's Bluetooth app crashes now and then), system dark mode, the app language of the host (per-app locale,
API 33+, set before each run since a language set from inside the process does not reach the pages opened afterwards), the
notification permission and the all files access of the host. Prints one PASS / FAIL line per page.

`compare` compares two capture directories pixel by pixel and prints one PASS / FAIL line per picture with the share of
pixels that differ; with --diff-out it writes a difference picture for each picture that differs (the new picture dimmed,
differing pixels in magenta) and compare.json. A picture passes when the share is not above --threshold (default 0).

`hash` prints the combined SHA-256 of a capture directory: the SHA-256 of its sorted `sha256  path` lines, which is also
the SHA-256 of the SHA256SUMS file that `capture` writes (LF line endings, `sha256sum -c SHA256SUMS` checks the pictures).

Usage:
  py -3.12 -I tools/ui-theme/screenshots.py capture -s SERIAL --out NEW_DIR [--set core | --pages a,b]
      [--styles classic] [--languages zh-CN,en,ar] [--modes light,dark] [--app-apk APK --test-apk APK] [--keep-network]
  py -3.12 -I tools/ui-theme/screenshots.py compare BASE_DIR NEW_DIR [--diff-out NEW_DIR] [--threshold 0]
  py -3.12 -I tools/ui-theme/screenshots.py hash DIR

zh-CN: 宿主页面的截图回归 (docs/ui-theme/ROADMAP.md P0.5, T13).
`capture` 把一台设备 (由调用者启动的模拟器, 例如用 avd.sh) 置于固定状态, 按 `tools/ui-theme/pages.json` 的页面, 对每种 风格 x 语言 x 明暗
运行一次 `org.autojs.autojs.ui.theme.UiThemeScreenshotDeviceTest`, 把图片拉到 `<out>/<风格>/<语言>/<明暗>/<页面>.png`, 并写出
`<out>/manifest.json` (设备, 渲染方式, APK, 每页结果) 与 `<out>/SHA256SUMS`. 图片默认是页面的窗口缓冲区 (PixelCopy, 合成之前);
--capture screen 改为截取整个屏幕 (UiAutomation, 状态栏处于演示模式), 用于对话框等独立窗口或需要看系统栏时. 两种方式在每次截取前都让窗口
重绘一帧 (否则偶尔截到被缩放到窗口大小的旧缓冲区, 页面每条边缘相差几个色阶), 所以两次运行之间都能做到 0 差异. 结束后恢复设备状态: 动画, 字体缩放, 保持唤醒, 时区,
Wi-Fi / 移动数据, 状态栏演示模式, 隐藏错误对话框 (模拟器的蓝牙应用不时崩溃), 系统深色模式, 宿主的应用语言 (API 33 起的分应用语言, 每次运行前设置,
因为在进程内设置的语言到不了之后打开的页面), 宿主的通知权限与全部文件访问权限. 每页输出一行 PASS / FAIL.
`compare` 逐像素比较两个截图目录, 每张图输出一行 PASS / FAIL 与差异像素的占比; 带 --diff-out 时为每张有差异的图写出差异图 (新图调暗,
差异像素为品红) 与 compare.json. 占比不超过 --threshold (默认 0) 即通过.
`hash` 输出截图目录的合并 SHA-256: 按 `sha256  路径` 排序的各行的 SHA-256, 也就是 `capture` 写出的 SHA256SUMS 文件的 SHA-256
(换行符为 LF, 可用 `sha256sum -c SHA256SUMS` 校验图片).
"""
from __future__ import annotations

import argparse
import base64
import datetime
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
PAGES_FILE = HERE / "pages.json"

HOST = "org.autojs.autojs6"
TEST = f"{HOST}.test"
RUNNER = f"{TEST}/androidx.test.runner.AndroidJUnitRunner"
TEST_CLASS = "org.autojs.autojs.ui.theme.UiThemeScreenshotDeviceTest"
REMOTE_ROOT = f"/sdcard/Android/data/{HOST}/files/ui-theme-shots"
NAME = re.compile(r"[A-Za-z0-9._-]+")

DEMO = "com.android.systemui.demo"
DEMO_COMMANDS = [
    ["-e", "command", "clock", "-e", "hhmm", "1200"],
    ["-e", "command", "battery", "-e", "level", "100", "-e", "plugged", "false", "-e", "powersave", "false"],
    ["-e", "command", "network", "-e", "wifi", "show", "-e", "level", "4", "-e", "fully", "true"],
    ["-e", "command", "network", "-e", "mobile", "show", "-e", "datatype", "none", "-e", "level", "4", "-e", "fully", "true"],
    ["-e", "command", "network", "-e", "airplane", "hide", "-e", "nosim", "hide"],
    ["-e", "command", "notifications", "-e", "visible", "false"],
    ["-e", "command", "status", "-e", "volume", "hide", "-e", "bluetooth", "hide", "-e", "location", "hide",
     "-e", "alarm", "hide", "-e", "sync", "hide", "-e", "tty", "hide", "-e", "eri", "hide", "-e", "mute", "hide",
     "-e", "speakerphone", "hide", "-e", "zen", "hide"],
]


class Device:

    def __init__(self, serial):
        self.serial = serial

    def run(self, *args, timeout=120, binary=False):
        result = subprocess.run(["adb", "-s", self.serial, *args], capture_output=True, timeout=timeout,
                                **({} if binary else {"text": True, "encoding": "utf-8", "errors": "replace"}))
        return result

    def shell(self, command, timeout=120):
        return self.run("shell", command, timeout=timeout).stdout.strip()

    def prop(self, name):
        return self.shell(f"getprop {name}")

    def setting(self, namespace, key):
        value = self.shell(f"settings get {namespace} {key}")
        return None if value in ("", "null") else value

    def put_setting(self, namespace, key, value):
        if value is None:
            self.shell(f"settings delete {namespace} {key}")
        else:
            self.shell(f"settings put {namespace} {key} {value}")


class DeviceState:
    """Puts the device into the fixed state step by step and keeps how to undo each step (in reverse order)."""

    def __init__(self, device: Device):
        self.device = device
        self.undo = []
        self.notes = []

    def restore(self):
        while self.undo:
            name, action = self.undo.pop()
            try:
                action()
            except Exception as error:  # noqa: BLE001 - every other step is still put back
                self.notes.append(f"restoring {name} failed: {error}")

    def setting(self, namespace, key, value):
        original = self.device.setting(namespace, key)
        self.device.put_setting(namespace, key, value)
        self.undo.append((f"{namespace}/{key}", lambda: self.device.put_setting(namespace, key, original)))

    def apply(self, time_zone, offline):
        d = self.device
        for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
            self.setting("global", key, "0")
        self.setting("system", "font_scale", "1.0")
        self.setting("global", "stay_on_while_plugged_in", "7")
        self.setting("global", "hide_error_dialogs", "1")
        d.shell("input keyevent KEYCODE_WAKEUP")
        d.shell("wm dismiss-keyguard")
        self.time_zone(time_zone)
        if offline:
            self.network()
        self.permissions()
        self.demo_mode()
        original_night = d.shell("cmd uimode night")
        self.undo.append(("dark mode", lambda: d.shell(f"cmd uimode night {night_value(original_night)}")))
        if int(d.prop("ro.build.version.sdk") or 0) >= 33:
            locales = re.search(r"are \[(.*)\]", d.shell(f"cmd locale get-app-locales {HOST}"))
            original_locales = locales[1].replace(" ", "") if locales else ""
            self.undo.append(("app language", lambda: set_app_locales(d, original_locales)))

    def time_zone(self, zone):
        d = self.device
        original = d.prop("persist.sys.timezone")
        if original == zone:
            return
        self.setting("global", "auto_time_zone", "0")
        set_time_zone(d, zone)
        if d.prop("persist.sys.timezone") != zone:
            sys.exit(f"cannot set the time zone of {d.serial} to {zone} (it is {d.prop('persist.sys.timezone')}); "
                     f"start the emulator with -timezone {zone}")
        self.undo.append(("time zone", lambda: set_time_zone(d, original)))

    def network(self):
        d = self.device
        wifi = d.setting("global", "wifi_on")
        data = d.setting("global", "mobile_data")
        d.shell("svc wifi disable")
        d.shell("svc data disable")
        self.undo.append(("Wi-Fi", lambda: d.shell("svc wifi enable") if wifi not in (None, "0") else None))
        self.undo.append(("mobile data", lambda: d.shell("svc data enable") if data not in (None, "0") else None))

    def permissions(self):
        d = self.device
        sdk = int(d.prop("ro.build.version.sdk") or 0)
        notifications = "android.permission.POST_NOTIFICATIONS"
        if sdk >= 33 and f"{notifications}: granted=true" not in d.shell(f"dumpsys package {HOST}"):
            d.shell(f"pm grant {HOST} {notifications}")
            self.undo.append(("notification permission", lambda: d.shell(f"pm revoke {HOST} {notifications}")))
        if sdk >= 30:
            original = d.shell(f"appops get --uid {HOST} MANAGE_EXTERNAL_STORAGE")
            mode = re.search(r"MANAGE_EXTERNAL_STORAGE: (\w+)", original)
            d.shell(f"appops set --uid {HOST} MANAGE_EXTERNAL_STORAGE allow")
            previous = mode[1] if mode else "default"
            self.undo.append(("all files access", lambda: d.shell(f"appops set --uid {HOST} MANAGE_EXTERNAL_STORAGE {previous}")))

    def demo_mode(self):
        d = self.device
        self.setting("global", "sysui_demo_allowed", "1")
        d.shell(f"am broadcast -a {DEMO} -e command enter")
        for command in DEMO_COMMANDS:
            d.shell(" ".join(["am", "broadcast", "-a", DEMO, *command]))
        self.undo.append(("status bar demo mode", lambda: d.shell(f"am broadcast -a {DEMO} -e command exit")))


def set_app_locales(device: Device, tags):
    device.shell(f'cmd locale set-app-locales {HOST} --locales "{tags}"')


def night_value(output):
    match = re.search(r"Night mode: (\w+)", output)
    return match[1] if match and match[1] in ("yes", "no", "auto", "custom") else "no"


def set_time_zone(device: Device, zone):
    """Tries the shell commands that set the system time zone on API 31+ and older releases, in this order."""
    attempts = [
        f"cmd time_zone_detector suggest_manual_time_zone --zone_id {zone}",
        f"service call alarm 3 s16 {zone}",
    ]
    for command in attempts:
        device.shell(command)
        if device.prop("persist.sys.timezone") == zone:
            return


def load_pages(pages_file, selected_set, selected_pages):
    data = json.loads(pages_file.read_text(encoding="utf-8"))
    by_id = {page["id"]: page for page in data["pages"]}
    if selected_pages:
        ids = selected_pages
    else:
        ids = data["sets"].get(selected_set)
        if ids is None:
            sys.exit(f"unknown set {selected_set}; sets: {', '.join(data['sets'])}")
    unknown = [page for page in ids if page not in by_id]
    if unknown:
        sys.exit(f"unknown pages: {', '.join(unknown)}")
    pages = [{key: by_id[page][key] for key in ("id", "activity", "steps", "extras", "fixtures", "guards", "capture")
              if key in by_id[page]}
             for page in ids]
    return data["defaults"], pages


def device_info(device: Device):
    sf = device.shell("dumpsys SurfaceFlinger")
    gles = next((line.strip() for line in sf.splitlines() if line.strip().startswith("GLES:")), "")
    info = {
        "serial": device.serial,
        "avd": device.prop("ro.boot.qemu.avd_name") or device.prop("ro.kernel.qemu.avd_name"),
        "model": device.prop("ro.product.model"),
        "fingerprint": device.prop("ro.build.fingerprint"),
        "release": device.prop("ro.build.version.release"),
        "sdk": device.prop("ro.build.version.sdk"),
        "incremental": device.prop("ro.build.version.incremental"),
        "abi": device.prop("ro.product.cpu.abi"),
        "emulator": device.prop("ro.kernel.qemu") == "1" or device.prop("ro.boot.qemu") == "1",
        "egl": device.prop("ro.hardware.egl"),
        "glesRenderer": gles,
        "wmSize": device.shell("wm size"),
        "wmDensity": device.shell("wm density"),
        "timeZone": device.prop("persist.sys.timezone"),
        "systemLocale": device.prop("persist.sys.locale") or device.prop("ro.product.locale"),
        "time12_24": device.setting("system", "time_12_24"),
        "navigationMode": device.setting("secure", "navigation_mode"),
        "fontScale": device.setting("system", "font_scale"),
    }
    return info


def package_info(device: Device, package):
    dump = device.shell(f"dumpsys package {package}")
    version = re.search(r"versionName=(\S+)", dump)
    code = re.search(r"versionCode=(\d+)", dump)
    updated = re.search(r"lastUpdateTime=(.+)", dump)
    paths = [line.removeprefix("package:").strip() for line in device.shell(f"pm path {package}").splitlines()
             if line.startswith("package:")]
    sha = [device.shell(f"sha256sum {path}").split(" ")[0] for path in paths]
    return {"package": package, "versionName": version[1] if version else None, "versionCode": code[1] if code else None,
            "lastUpdateTime": updated[1].strip() if updated else None, "apkSha256": sha}


def install(device: Device, apk):
    result = device.run("install", "-r", "-t", str(apk), timeout=600)
    output = result.stdout + result.stderr
    if "Success" not in output:
        sys.exit(f"install {Path(apk).name}: {output.strip()[-300:]}")


def instrument(device: Device, extras, timeout):
    args = ["shell", "am", "instrument", "-w", "-r", "-e", "class", TEST_CLASS]
    for key, value in extras.items():
        args += ["-e", key, value]
    args.append(RUNNER)
    result = device.run(*args, timeout=timeout)
    output = result.stdout
    finished = re.search(r"^OK \(\d+ tests?\)", output, re.M) is not None
    crashed = re.search(r"INSTRUMENTATION_RESULT: shortMsg=(.*)", output)
    return finished, crashed[1].strip() if crashed else None, output


def sha256(path: Path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write_sums(out: Path):
    lines = sorted(f"{sha256(path)}  {path.relative_to(out).as_posix()}" for path in out.rglob("*.png"))
    (out / "SHA256SUMS").write_text("".join(line + "\n" for line in lines), encoding="utf-8", newline="\n")
    return lines


def combined_hash(lines):
    return hashlib.sha256("".join(line + "\n" for line in sorted(lines)).encode("utf-8")).hexdigest()


def capture(args):
    out = Path(args.out)
    if out.exists():
        sys.exit(f"{out} exists already")
    pages_file = Path(args.pages_file) if args.pages_file else PAGES_FILE
    defaults, pages = load_pages(pages_file, args.set, args.pages.split(",") if args.pages else None)
    styles = args.styles.split(",") if args.styles else defaults["styles"]
    languages = args.languages.split(",") if args.languages else defaults["languages"]
    modes = args.modes.split(",") if args.modes else defaults["modes"]
    time_zone = args.timezone or defaults["timeZone"]
    for value in styles + languages + modes:
        if not NAME.fullmatch(value):
            sys.exit(f"unexpected value {value!r}")
    device = Device(args.serial)
    if device.run("get-state").stdout.strip() != "device":
        sys.exit(f"{args.serial} is not online")
    if bool(args.app_apk) != bool(args.test_apk):
        sys.exit("--app-apk and --test-apk go together")
    if args.app_apk:
        install(device, args.app_apk)
        install(device, args.test_apk)
    for package in (HOST, TEST):
        if f"package:{package}" not in device.shell(f"pm list packages {package}").split():
            sys.exit(f"{package} is not installed")
    encoded = base64.urlsafe_b64encode(json.dumps(pages, separators=(",", ":")).encode("utf-8")).decode("ascii")
    out.mkdir(parents=True)
    state = DeviceState(device)
    runs = []
    failures = 0
    started = datetime.datetime.now(datetime.timezone.utc)
    try:
        device.shell(f"am force-stop {HOST}")
        state.apply(time_zone, offline=not args.keep_network)
        environment = device_info(device)
        for style in styles:
            for language in languages:
                for mode in modes:
                    failures += run_one(device, out, encoded, style, language, mode, time_zone, args.capture,
                                        args.timeout, runs)
    finally:
        device.shell(f"am force-stop {HOST}")
        device.shell(f"rm -rf {REMOTE_ROOT}")
        state.restore()
    for note in state.notes:
        print(f"note: {note}")
    lines = write_sums(out)
    manifest = {
        "tool": "tools/ui-theme/screenshots.py",
        "startedAt": started.isoformat(timespec="seconds"),
        "pagesFile": pages_file.name,
        "pagesFileSha256": sha256(pages_file),
        "pages": [page["id"] for page in pages],
        "styles": styles, "languages": languages, "modes": modes, "timeZone": time_zone,
        "offline": not args.keep_network,
        "capture": args.capture,
        "device": environment,
        "host": package_info(device, HOST),
        "test": package_info(device, TEST),
        "runs": runs,
        "pictures": len(lines),
        "combinedSha256": combined_hash(lines),
    }
    (out / "manifest.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
    total = sum(len(run["pages"]) for run in runs)
    print(f"{'PASS' if not failures else 'FAIL'} capture: {total - failures} / {total} pages, {len(lines)} pictures, "
          f"combined sha256 {manifest['combinedSha256'][:16]}")
    return 1 if failures else 0


def run_one(device, out, encoded, style, language, mode, time_zone, capture_mode, timeout, runs):
    name = f"{style}_{language}_{mode}"
    target = out / style / language / mode
    target.mkdir(parents=True)
    device.shell(f"cmd uimode night {'yes' if mode == 'dark' else 'no'}")
    device.shell(f"am force-stop {HOST}")
    if int(device.prop("ro.build.version.sdk") or 0) >= 33:
        set_app_locales(device, language)
    device.shell("input keyevent KEYCODE_WAKEUP")
    finished, crash, output = instrument(device, {"pages": encoded, "style": style, "mode": mode, "lang": language,
                                                  "timezone": time_zone, "capture": capture_mode, "out": name}, timeout)
    remote = f"{REMOTE_ROOT}/{name}"
    pulled = device.run("pull", f"{remote}/.", str(target), timeout=600)
    device.shell(f"rm -rf {remote}")
    result_file = target / "result.json"
    result = json.loads(result_file.read_text(encoding="utf-8")) if result_file.exists() else {}
    if result_file.exists():
        result_file.unlink()
    pages = result.get("pages", [])
    failures = 0
    label = f"{style}/{language}/{mode}"
    for page in pages:
        ok = page.get("ok") is True and (target / f"{page['id']}.png").exists()
        failures += not ok
        detail = f"{page.get('captures', '-')} captures, {page.get('settleMs', '-')} ms to settle"
        if page.get("repaired"):
            detail += f", repaired: {page['repaired']}"
        if page.get("guardHits"):
            detail += f", opened again after {len(page['guardHits'])} guard hit(s): {page['guardHits'][-1]}"
        if not ok:
            detail += f", {page.get('error', 'no picture')}"
        print(f"{'PASS' if ok else 'FAIL'} {label}/{page['id']}: {detail}")
    if not pages or result.get("error") or not finished:
        failures += 1
        reason = result.get("error") or crash or (pulled.stderr.strip() if pulled.returncode else "") or output.strip()[-300:]
        print(f"FAIL {label}: {reason}")
    runs.append({"style": style, "language": language, "mode": mode, "finished": finished,
                 "error": result.get("error"), "environment": result.get("environment"), "pages": pages})
    return failures


def load_rgba(path: Path):
    from PIL import Image  # noqa: PLC0415 - only compare needs Pillow
    import numpy  # noqa: PLC0415
    with Image.open(path) as image:
        return numpy.asarray(image.convert("RGBA"))


def compare(args):
    import numpy  # noqa: PLC0415
    from PIL import Image  # noqa: PLC0415
    base, new = Path(args.base), Path(args.new)
    diff_out = Path(args.diff_out) if args.diff_out else None
    if diff_out:
        if diff_out.exists():
            sys.exit(f"{diff_out} exists already")
        diff_out.mkdir(parents=True)
    names = sorted({p.relative_to(base).as_posix() for p in base.rglob("*.png")} |
                   {p.relative_to(new).as_posix() for p in new.rglob("*.png")})
    if not names:
        sys.exit("no pictures to compare")
    results = []
    failures = 0
    for name in names:
        a, b = base / name, new / name
        if not a.exists() or not b.exists():
            results.append({"picture": name, "ratio": 1.0, "pixels": None, "error": f"missing in {'base' if not a.exists() else 'new'}"})
        else:
            pa, pb = load_rgba(a), load_rgba(b)
            if pa.shape != pb.shape:
                results.append({"picture": name, "ratio": 1.0, "pixels": None,
                                "error": f"size {pa.shape[1]}x{pa.shape[0]} -> {pb.shape[1]}x{pb.shape[0]}"})
            else:
                mask = numpy.any(pa != pb, axis=2)
                count = int(mask.sum())
                entry = {"picture": name, "ratio": count / mask.size, "pixels": count}
                if count:
                    ys, xs = numpy.nonzero(mask)
                    entry["bounds"] = [int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1]
                    if diff_out:
                        dimmed = (pb[:, :, :3].astype(numpy.uint16) // 3 + 170).astype(numpy.uint8)
                        dimmed[mask] = (255, 0, 255)
                        target = diff_out / name
                        target.parent.mkdir(parents=True, exist_ok=True)
                        Image.fromarray(dimmed, "RGB").save(target)
                        entry["diff"] = target.as_posix()
                results.append(entry)
        entry = results[-1]
        ok = "error" not in entry and entry["ratio"] <= args.threshold
        failures += not ok
        detail = entry.get("error") or f"{entry['ratio'] * 100:.4f}% ({entry['pixels']} px" + (
            f" in {entry['bounds']})" if entry.get("bounds") else ")")
        print(f"{'PASS' if ok else 'FAIL'} {name}: {detail}")
    if diff_out:
        (diff_out / "compare.json").write_text(json.dumps({"base": str(base), "new": str(new), "threshold": args.threshold,
                                                           "results": results}, indent=2) + "\n", encoding="utf-8", newline="\n")
    worst = max(entry["ratio"] for entry in results)
    print(f"{'PASS' if not failures else 'FAIL'} compare: {len(names) - failures} / {len(names)} pictures within "
          f"{args.threshold * 100:.4f}%, largest difference {worst * 100:.4f}%")
    return 1 if failures else 0


def hash_dir(args):
    folder = Path(args.dir)
    lines = sorted(f"{sha256(path)}  {path.relative_to(folder).as_posix()}" for path in folder.rglob("*.png"))
    size = sum(path.stat().st_size for path in folder.rglob("*") if path.is_file())
    print(f"{len(lines)} pictures, {size} bytes in total, combined sha256 {combined_hash(lines)}")
    return 0


def main():
    sys.stdout.reconfigure(line_buffering=True)
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = parser.add_subparsers(dest="command", required=True)
    c = sub.add_parser("capture", help="capture the pages on one device")
    c.add_argument("-s", "--serial", required=True)
    c.add_argument("--out", required=True, help="a new directory for the pictures")
    c.add_argument("--pages-file", help="another page list in the format of pages.json")
    c.add_argument("--set", default="core", help="a page set of pages.json (default core)")
    c.add_argument("--pages", help="comma-separated page ids instead of --set")
    c.add_argument("--styles", help="comma-separated styles (default from pages.json)")
    c.add_argument("--languages", help="comma-separated language tags (default from pages.json)")
    c.add_argument("--modes", help="comma-separated modes: light, dark (default both)")
    c.add_argument("--timezone", help="system time zone during the run (default from pages.json)")
    c.add_argument("--app-apk", help="install this host APK first")
    c.add_argument("--test-apk", help="install this test APK first")
    c.add_argument("--capture", choices=["window", "screen"], default="window",
                   help="window: the window buffer of the page (PixelCopy, default); screen: the whole display (UiAutomation)")
    c.add_argument("--keep-network", action="store_true", help="leave Wi-Fi and mobile data as they are")
    c.add_argument("--timeout", type=int, default=900, help="seconds one instrumentation run may take")
    c.set_defaults(handler=capture)
    m = sub.add_parser("compare", help="compare two capture directories")
    m.add_argument("base")
    m.add_argument("new")
    m.add_argument("--diff-out", help="a new directory for the difference pictures and compare.json")
    m.add_argument("--threshold", type=float, default=0.0, help="largest share of differing pixels that passes (0..1)")
    m.set_defaults(handler=compare)
    h = sub.add_parser("hash", help="combined SHA-256 of a capture directory")
    h.add_argument("dir")
    h.set_defaults(handler=hash_dir)
    args = parser.parse_args()
    sys.exit(args.handler(args))


if __name__ == "__main__":
    main()
