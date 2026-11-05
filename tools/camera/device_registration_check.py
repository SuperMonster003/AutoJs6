"""Checks the 3-Prism Camera registration of the host (3-Prism Camera roadmap P1.3) on a device.

Usage: py -3.12 -I tools/camera/device_registration_check.py -s SERIAL [--host-apk APK [--install-host]]
       [--plugin-apk APK] [--screenshot DIR] [--keep]

1. host: the installed AutoJs6 versionCode, and with --host-apk whether the installed base.apk is that file (SHA-256);
   --install-host installs it first (adb install -r).
2. plugin: the installed 3-Prism Camera versionCode; --plugin-apk installs it first. The shell resolves the INFO and
   the CAMERA service (cmd package query-services).
3. in host: a script (RunIntentActivity, after bringing the host launcher activity to the front) reads the host's
   versionCode, the CAMERA services the host sees (CameraPluginHost.queryServiceCount; from API 30 this needs the
   CAMERA intent of the manifest queries), whether the host sees the plugin package, and the install wizard entry of the
   package; then it opens the Plugin Center filtered by "Prism".
4. Plugin Center: a uiautomator dump finds the row that shows "3-Prism Camera" and prints its texts (name, version,
   status).
5. wizard: a second script opens the Plugin Center with the install wizard preselecting the package; the dumps scroll
   through the list, collect the category headers and look for the row of the package and the header above it ("Images"
   in English). The wizard lists a catalog package only once the official plugin index lists it, so before the plugin is
   published a missing row is INFO; --expect-wizard-row makes it a failure (plugin roadmap appendix D Q10).

Screenshots go to --screenshot (not committed). Nothing here answers a dialog; the dumps are only read. Output: PASS /
FAIL / INFO per check with the key values. The pushed files are removed afterwards unless --keep is given.

zh-CN: 在设备上检查宿主对 3-Prism Camera 的注册 (3-Prism Camera 路线图 P1.3). 1. 宿主: 已装 AutoJs6 的 versionCode, 给出 --host-apk 时比对
base.apk 的 SHA-256, --install-host 先安装. 2. 插件: 已装版本, --plugin-apk 先安装; shell 解析 INFO 与 CAMERA 服务. 3. 宿主内: 经
RunIntentActivity 运行脚本 (先把宿主启动器活动切到前台), 读取宿主 versionCode, 宿主可见的 CAMERA 服务数 (API 30 起依赖清单 queries 中的 CAMERA
intent), 宿主能否看到插件包, 安装向导中该包的条目, 然后打开按 "Prism" 过滤的插件中心. 4. 插件中心: 用 uiautomator dump 找到显示
"3-Prism Camera" 的行并打印其文字 (名称, 版本, 状态). 5. 向导: 第二个脚本打开插件中心并在其上打开预选该包的安装向导, 逐屏 dump 并滚动列表,
收集分类标题, 查找该包的行及其上方的分类标题 (英文为 "Images"). 向导只列出官方插件索引已收录的目录条目, 插件发布前缺少该行记为 INFO,
--expect-wizard-row 时记为失败 (插件路线图附录 D Q10). 截图存到 --screenshot (不入库). 不应答任何对话框, dump 只用于读取.
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

HOST = "org.autojs.autojs6"
PLUGIN = "io.github.supermonster003.autojs6.plugin.three.prism.camera"
PLUGIN_NAME = "3-Prism Camera"
WIZARD_TITLES = ("3-Prism Camera", "Three Prism Camera")
REMOTE = "/sdcard/Download/autojs6-camera-registration"
ROOT = Path(__file__).resolve().parents[2]
CENTER_CLASS = "org.autojs.autojs.core.plugin.center.PluginCenterActivity"
SERVICES = (("org.autojs.plugin.INFO", "three-prism-camera"), ("org.autojs.plugin.CAMERA", "camera"))

SCRIPT = """
var out = "%(out)s";
var pkg = "%(pkg)s";
var r = { steps: {}, errors: [] };
function attempt(name, fn) {
    try { r.steps[name] = fn(); } catch (e) { r.steps[name] = { error: String(e.message || e) }; }
}
var Intent = android.content.Intent;
if (%(probe)s) {
    attempt("host", function () {
        var info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        return { versionCode: Number(info.versionCode), sdk: Number(android.os.Build.VERSION.SDK_INT) };
    });
    attempt("cameraServices", function () {
        return { count: Number(Packages.org.autojs.autojs.core.plugin.camera.CameraPluginHost.INSTANCE.queryServiceCount(context)) };
    });
    attempt("packageVisible", function () {
        var info = context.getPackageManager().getPackageInfo(pkg, 0);
        return { visible: true, versionCode: Number(info.versionCode) };
    });
    attempt("wizardEntry", function () {
        var entry = Packages.org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog.INSTANCE.find(pkg);
        if (entry == null) return { found: false };
        return { found: true, category: String(entry.getCategory().name()), title: String(entry.getFallbackTitle()) };
    });
}
attempt("open", function () {
    var intent = new Intent().setClassName(context.getPackageName(), "%(center)s").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    if (%(wizard)s) {
        var arr = java.lang.reflect.Array.newInstance(java.lang.String, 1);
        arr[0] = pkg;
        intent.putExtra("extra_wizard_preselect", arr);
    } else {
        intent.putExtra("extra_initial_query", "Prism");
    }
    context.startActivity(intent);
    return { started: true };
});
files.write(out, JSON.stringify(r));
"""


def adb(serial, *args, check=True, timeout=120):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace",
                          check=check, timeout=timeout).stdout.strip()


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as stream:
        while chunk := stream.read(1024 * 1024):
            digest.update(chunk)
    return digest.hexdigest()


def installed_version(serial, package):
    match = re.search(r"versionCode=(\d+)", adb(serial, "shell", "dumpsys", "package", package, check=False))
    return int(match.group(1)) if match else None


def installed_sha256(serial, package):
    path = next((line[len("package:"):] for line in adb(serial, "shell", "pm", "path", package, check=False).splitlines()
                 if line.startswith("package:") and line.endswith("/base.apk")), None)
    if not path:
        return None
    return adb(serial, "shell", "sha256sum", path, check=False).split(" ")[0] or None


def install(serial, apk):
    started = time.time()
    try:
        out = subprocess.run(["adb", "-s", serial, "install", "-r", str(apk)], capture_output=True, text=True, timeout=600)
        ok = out.returncode == 0 and "Success" in out.stdout
        detail = "Success" if ok else ((out.stdout + out.stderr).strip().splitlines() or ["no output"])[-1]
    except subprocess.TimeoutExpired:
        ok, detail = False, "timed out (a confirmation screen on the phone?)"
    return ok, detail, time.time() - started


def launcher(serial):
    listed = adb(serial, "shell", "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
                 "-c", "android.intent.category.LAUNCHER", HOST)
    own = [line.strip() for line in listed.splitlines() if line.strip().startswith(HOST + "/") and "leakcanary" not in line]
    return own[0] if own else f"{HOST}/org.autojs.autojs.ui.splash.SplashActivity"


def query_services(serial, action, category):
    listed = adb(serial, "shell", "cmd", "package", "query-services", "--brief", "-a", action, "-c", category, check=False)
    return sorted({line.strip() for line in listed.splitlines() if line.strip().startswith(PLUGIN + "/")})


def run_script(serial, name, probe, wizard):
    values = {"out": f"{REMOTE}/{name}.json", "pkg": PLUGIN, "center": CENTER_CLASS,
              "probe": "true" if probe else "false", "wizard": "true" if wizard else "false"}
    local = Path(tempfile.gettempdir()) / f"camera-registration-{serial.replace(':', '_')}-{name}.js"
    local.write_text(SCRIPT % values, encoding="utf-8")
    adb(serial, "shell", "mkdir", "-p", REMOTE)
    adb(serial, "push", str(local), f"{REMOTE}/{name}.js")
    local.unlink(missing_ok=True)
    adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb(serial, "shell", "am", "start", "-n", launcher(serial))
    time.sleep(2)
    adb(serial, "shell", "am", "start", "-a", "android.intent.action.VIEW", "-t", "application/x-javascript",
        "-d", f"file://{REMOTE}/{name}.js", "-n", f"{HOST}/org.autojs.autojs.external.open.RunIntentActivity")
    deadline = time.time() + 60
    while time.time() < deadline:
        raw = adb(serial, "shell", "cat", f"{REMOTE}/{name}.json", check=False)
        if raw.startswith("{"):
            return json.loads(raw)
        time.sleep(1)
    return None


def dump(serial):
    adb(serial, "shell", "uiautomator", "dump", f"{REMOTE}/window.xml", check=False, timeout=60)
    raw = adb(serial, "exec-out", "cat", f"{REMOTE}/window.xml", check=False)
    start = raw.find("<?xml")
    if start < 0:
        return None
    try:
        return ET.fromstring(raw[start:raw.rfind(">") + 1])
    except ET.ParseError:
        return None


def texts(node):
    found = []
    for item in node.iter("node"):
        for key in ("text", "content-desc"):
            value = (item.get(key) or "").strip()
            if value and value not in found:
                found.append(value)
    return found


def row_of(root, matches):
    """The texts of the smallest ancestor of the first node matching [matches] that holds at least three texts."""
    parents = {child: parent for parent in root.iter() for child in parent}
    for item in root.iter("node"):
        if matches((item.get("text") or "").strip()):
            node = item
            while node in parents and len(texts(node)) < 3:
                node = parents[node]
            return item, texts(node)
    return None, []


def category_labels():
    labels = {}
    for path in (ROOT / "app" / "src" / "main" / "res").glob("values*/strings*.xml"):
        for match in re.finditer(r'<string name="text_plugin_install_wizard_category_(\w+)">([^<]+)</string>',
                                 path.read_text(encoding="utf-8")):
            labels[match.group(2).strip()] = match.group(1)
    return labels


def header_above(root, target, labels):
    header = None
    for item in root.iter("node"):
        if item is target:
            return header
        value = (item.get("text") or "").strip()
        if value in labels:
            header = value
    return header


def screenshot(serial, folder, name):
    if not folder:
        return None
    target = Path(folder) / f"{name}-{serial.replace(':', '_')}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    with open(target, "wb") as stream:
        subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], stdout=stream, check=False, timeout=60)
    return target


def short(values, limit=10):
    return [value if len(value) <= 60 else value[:57] + "..." for value in values[:limit]]


def run(serial, args):
    ok = True

    def report(step, passed, text):
        nonlocal ok
        if passed is False:
            ok = False
        state = "INFO" if passed is None else ("PASS" if passed else "FAIL")
        print(f"    {step}: {state} {text}")

    model = adb(serial, "shell", "getprop", "ro.product.model")
    sdk = adb(serial, "shell", "getprop", "ro.build.version.sdk")
    print(f"{model} ({serial}, API {sdk})")
    if args.host_apk and args.install_host:
        passed, detail, seconds = install(serial, args.host_apk)
        report("install host", passed, f"{Path(args.host_apk).name} in {seconds:.1f} s; {detail}")
        if not passed:
            return False
    host = installed_version(serial, HOST)
    if args.host_apk:
        same = installed_sha256(serial, HOST) == sha256(args.host_apk)
        report("host build", same, f"versionCode {host}, base.apk {'equals' if same else 'differs from'} {Path(args.host_apk).name}")
        if not same:
            return False
    else:
        report("host build", None, f"versionCode {host} (no --host-apk to compare)")
    if args.plugin_apk:
        passed, detail, seconds = install(serial, args.plugin_apk)
        report("install plugin", passed, f"{Path(args.plugin_apk).name} in {seconds:.1f} s; {detail}")
        if not passed:
            return False
    plugin = installed_version(serial, PLUGIN)
    report("plugin installed", plugin is not None, f"versionCode {plugin}")
    if plugin is None:
        return False
    for action, category in SERVICES:
        found = query_services(serial, action, category)
        report(f"shell query {action.rsplit('.', 1)[-1]}", len(found) == 1, f"{category}: {found}")

    adb(serial, "shell", "rm", "-rf", REMOTE, check=False)
    try:
        r = run_script(serial, "center", probe=True, wizard=False)
        if r is None:
            report("script", False, "no result (unlock the device; AutoJs6 needs all-files access)")
            return False
        steps = r.get("steps", {})
        host_step = steps.get("host", {})
        report("host versionCode", host_step.get("versionCode") == host, f"{host_step}")
        services = steps.get("cameraServices", {})
        report("host sees CAMERA services", services.get("count") == 1, f"{services}")
        visible = steps.get("packageVisible", {})
        report("host sees the package", visible.get("visible") is True, f"{visible}")
        entry = steps.get("wizardEntry", {})
        report("wizard catalog entry", entry.get("category") == "IMAGE" and entry.get("title") == "Three Prism Camera", f"{entry}")
        report("open Plugin Center", steps.get("open", {}).get("started") is True, f"{steps.get('open')}")

        time.sleep(args.settle)
        root = dump(serial)
        node, row = row_of(root, lambda value: value == PLUGIN_NAME) if root is not None else (None, [])
        shot = screenshot(serial, args.screenshot, "p1.3-plugin-center")
        report("Plugin Center row", node is not None, f"texts {short(row)}" + (f", screenshot {shot.name}" if shot else ""))

        adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1)
        r = run_script(serial, "wizard", probe=False, wizard=True)
        report("open wizard", r is not None and r.get("steps", {}).get("open", {}).get("started") is True,
               f"{(r or {}).get('steps', {}).get('open')}")
        labels = category_labels()
        time.sleep(args.settle)
        width, height = (int(v) for v in re.findall(r"(\d+)x(\d+)", adb(serial, "shell", "wm", "size"))[-1])
        middle, upper, lower = str(width // 2), str(height // 3), str(height * 3 // 4)
        for _ in range(8):
            adb(serial, "shell", "input", "swipe", middle, upper, middle, lower, "200")
        time.sleep(1)
        node, row, header, headers, previous = None, [], None, [], None
        for _ in range(16):
            root = dump(serial)
            if root is None:
                break
            seen = texts(root)
            headers += [value for value in seen if value in labels and value not in headers]
            node, row = row_of(root, lambda value: value in WIZARD_TITLES)
            if node is not None:
                header = header_above(root, node, labels)
                if header is not None:
                    break
                adb(serial, "shell", "input", "swipe", middle, str(height * 2 // 5), middle, str(height * 3 // 5), "300")
            elif seen == previous:
                break
            else:
                adb(serial, "shell", "input", "swipe", middle, lower, middle, upper, "300")
            previous = seen
            time.sleep(1)
        shot = screenshot(serial, args.screenshot, "p1.3-install-wizard")
        report("wizard list", len(headers) > 0, f"categories seen {headers}" + (f", screenshot {shot.name}" if shot else ""))
        if node is None and not args.expect_wizard_row:
            report("wizard row", None, "no row; the wizard lists a catalog package only once the official index lists it (plugin roadmap appendix D Q10)")
        else:
            report("wizard row", node is not None, f"texts {short(row)}")
            report("wizard category", header is not None and labels.get(header) == "image", f"header above: {header!r}")
        adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1)
        adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK")
    finally:
        if not args.keep:
            adb(serial, "shell", "rm", "-rf", REMOTE, check=False)
    print(f"{model} ({serial}): REGISTRATION {'PASS' if ok else 'FAIL'}")
    return ok


def main(argv=None):
    parser = argparse.ArgumentParser(description="Checks the 3-Prism Camera registration of the host on a device")
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--host-apk")
    parser.add_argument("--install-host", action="store_true")
    parser.add_argument("--plugin-apk")
    parser.add_argument("--screenshot")
    parser.add_argument("--settle", type=float, default=5.0)
    parser.add_argument("--expect-wizard-row", action="store_true",
                        help="fail when the wizard has no row (once the official index lists the plugin)")
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args(argv)
    if args.install_host and not args.host_apk:
        parser.error("--install-host needs --host-apk")
    return 0 if run(args.serial, args) else 1


if __name__ == "__main__":
    sys.exit(main())
